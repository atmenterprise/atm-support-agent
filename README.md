<p align="center">
  <img src="docs/logo.svg" width="96" height="96" alt="ATM Support Agent logo: a robot wearing a support headset on a yellow tile">
</p>

<h1 align="center">atm-support-agent</h1>

<p align="center">The product support bots behind ATM Assist in the Apps That Matter support portal.</p>

ATM Assist is the conversation customers have in the Apps That Matter support portal (`atm-support`) before a ticket exists. This service writes its answers. It is a Java 21 service on [LangBraid](https://github.com/atmenterprise/langbraid) 0.1.1 and Google Gemini, and it speaks the portal's agent contract v1 (`docs/agent-api.md` in `atm-support`).

There is one bot for each product (LangBraid, Koonj, Storage connectors and OpenMarkdown) and one for Apps That Matter itself. Each bot answers only from its own knowledge and skills, behind fixed guardrails. `BOTS` chooses which bots are on (by default only `langbraid`). Every other product gets a fixed "not ready" reply, and the portal's rules agent answers whenever this service fails.

The design is `docs/plan-agent-bot.md` in `atm-support`, and the build order is `docs/plan-agent-bot-phases.md`. The logo, `docs/logo.svg`, is the portal's ATM Support mark (`public/atm-support-agent.svg` in `atm-support`) drawn as a bot.

## Endpoints

Every endpoint except `/health` needs the `AGENT_TOKEN` bearer token.

| Endpoint | What it does |
| --- | --- |
| `GET /health` | Answers `{"status":"ok"}` |
| `POST /v1/assist` | Runs one customer turn, as JSON or streamed as server-sent events ([below](#showing-the-customer-what-its-doing)) |
| `GET /v1/runs?id=<runId>` | A turn's LangBraid run record and a drawing of its path ([below](#opening-a-turns-run)) |
| `POST /v1/maintenance/retention` | Deletes runs older than `RUN_RETENTION_DAYS` ([Retention](#retention)) |
| `GET /v1/reports/not-covered?days=7` | The "not covered" report ([below](#the-weekly-not-covered-report)) |

## How a turn works

`POST /v1/assist` runs the graph `atm-assist`. This drawing is generated from the code by `GraphDrawingTest`, so it's always the graph that runs:

<!-- graph:start (written by GraphDrawingTest) -->
```mermaid
flowchart TD
    start((start))
    finish((end))
    n1["route"]
    n2["ask_product"]
    n3["not_ready"]
    n4["check"]
    n5(["triage<br>agent triage"])
    n6["out_of_scope"]
    n7(["koonj<br>agent koonj-support"])
    n8(["langbraid<br>agent langbraid-support"])
    n9(["openmarkdown<br>agent openmarkdown-support"])
    n10(["storage-connectors<br>agent storage-connectors-support"])
    n11(["apps-that-matter<br>agent apps-that-matter-support"])
    start --> n1
    n1 -.-> n7
    n1 -.-> n8
    n1 -.-> n9
    n1 -.-> n10
    n1 -.-> n11
    n1 -.-> n2
    n1 -.-> n3
    n1 -.-> n5
    n2 --> finish
    n3 --> finish
    n4 -.-> n7
    n4 -.-> n8
    n4 -.-> n9
    n4 -.-> n10
    n4 -.-> n11
    n4 -.-> finish
    n5 -.-> n7
    n5 -.-> n8
    n5 -.-> n9
    n5 -.-> n10
    n5 -.-> n11
    n5 -.-> n2
    n5 -.-> n3
    n5 -.-> n6
    n6 --> finish
    n7 --> n4
    n8 --> n4
    n9 --> n4
    n10 --> n4
    n11 --> n4
```
<!-- graph:end -->

- **route** picks the bot in code: the draft's product, or the one product named in the latest message, or the company bot when only Apps That Matter is named. It counts "Still stuck" replies for the escalation level. No model call.
- **triage** runs only when route can't tell the product. Gemini Flash with minimal thinking and no tools reads the product list and the latest messages and answers with a classification only: a product or `apps-that-matter` (its bot answers), unclear (the customer picks the product from buttons, `ask_product`) or out of scope (the fixed refusal, `out_of_scope`). Nothing it writes reaches the customer.
- **The product bot** (a LangBraid agent on Gemini) searches only its own product's knowledge and `_shared`, and for Koonj and Storage connectors the other one's with `search_related_docs`. It may load skills, and returns a typed answer with the sections it relied on.
- **check** applies the output guardrails: every source was read this turn, every link and version number comes from what was read or what the customer gave, nothing looks like a secret, and the portal's own rules. A failing answer goes back to the bot at most twice, then the customer gets the fixed "not covered" reply. When the customer hadn't chosen a product, the answer sets it in the draft.
- **not_ready** answers for a product whose bot isn't turned on in `BOTS`.

### Showing the customer what it's doing

When the portal accepts `text/event-stream`, `POST /v1/assist` streams the turn's steps as server-sent events, then the answer (`docs/agent-api.md` in `atm-support`, "Showing progress"). The portal shows them live under ATM Assist's avatar, and keeps them with the reply under "Worked for …". A plain JSON request is answered as before.

Every label is fixed text written by this service (`guardrails/Progress`), never model output: the customer sees *that* the bot searched a product's documentation, never the query the model wrote.

| When | Label |
| --- | --- |
| triage starts | Working out which product this is about |
| a bot starts | Looking into your <product> question (at escalation: Taking a closer look at your <product> problem) |
| a bot starts again after the check sent its answer back | Improving the answer |
| `search_docs`, `search_related_docs` | Searching the <product> documentation |
| `read_section` | Reading “<the section's heading>” |
| `load_skill` | Following the “<skill name>” steps |
| `read_attachment`, the first time per file | Reading <file name> (screenshots: Reading the text in <file name>) |
| check starts | Checking the answer against the documentation |

A step that repeats the one before isn't sent. If the portal stops listening, the turn still finishes and is journalled.

### Attachments

The portal sends each attachment's `id` and a signed URL valid for 5 minutes. `read_attachment(id)` fetches it from `PORTAL_ORIGIN` and nowhere else (another host, credentials in the URL or a redirect are refused), at most 3 times a turn:

- text, logs, JSON and YAML come back as they are, cut at 20 KB with a note;
- screenshots (PNG, JPEG, GIF, WebP) are transcribed by one direct Gemini call with `MODEL_VISION`, which only copies the text and describes the screen;
- other files (PDF, ZIP) aren't read: the bot asks the customer to paste the part that matters.

Every result is wrapped in `<customer_attachment>` delimiters the file can't close, and marked as data. Versions in an attachment may be repeated back; links in it may not.

### Escalation

`route` counts the customer's "Still stuck" replies:

| Level | Model | Limits | What changes |
| --- | --- | --- | --- |
| 0 | Flash, low thinking | 6 calls, 0.10 USD | An answer offers "That fixed it" and "Still stuck" |
| 1 | Pro, high thinking | 10 calls, 0.50 USD | `collect-diagnostics` is loaded into the prompt: search again, read attachments, ask for what's missing |
| 2 | Pro, high thinking | 10 calls, 0.50 USD | `write-ticket-draft` is loaded. The check sends the answer back until the draft has a summary and description, and replaces "Still stuck" with "Create the ticket" |

### Opening a turn's run

Every response carries its `runId` (`assist/<session>/<turn>`), which the portal writes into the ticket's internal note. `GET /v1/runs?id=<runId>` with the agent's bearer token returns the LangBraid run record (every model and tool call, the sections and skills read, cost) and a Mermaid drawing of the path the turn took. Staff open it through the portal's staff-only link in the note.

## Guardrails

| Layer | Where |
| --- | --- |
| No MCP, web or other providers on the classpath | `maven-enforcer-plugin` in `pom.xml` |
| A fixed, read-only tool list per bot | `guardrails/ToolAllowList` (`toolsFor`) |
| Unknown tools refused, per-turn caps (8 searches, 6 reads, 3 skill loads) | `ToolAllowList.enforce` |
| A model request offering any other tool refused before it reaches Gemini | `ToolAllowList.checkRequest` |
| Tools scoped to the product's folders; ids looked up in an index, never used as paths | `knowledge/KnowledgeTools`, `skills/SkillTools` |
| Answers grounded in sections read this turn; links, versions, secrets checked | `guardrails/AnswerCheck` |
| Refusals are fixed texts, never model output | `prompts/refusals.md`, `guardrails/Refusals` |
| Customer text delimited and defused | `graph/TurnPrompt` |
| The customer's email is never parsed | `contract/AssistRequest` |

Each guardrail event is counted by product and reason (`guardrails/GuardrailEvents`), without message text.

## Content you maintain

| Folder | What | Checked on every build |
| --- | --- | --- |
| `knowledge/<product>/*.md` | Facts: one `#` title, `##`/`###` sections, front matter `title`, `versions`, `source`; optional `Source:` line under a heading | Known folder, front matter, no empty sections, unique section ids |
| `skills/<product>/<name>/SKILL.md` | Procedures, with `name` and `description` front matter | Name matches folder, description present |
| `prompts/_shared.md`, `prompts/<product>.md` | Instructions for every bot, then per product | Present for each enabled bot |
| `prompts/triage.md` | Instructions for triage | Present |
| `prompts/refusals.md` | Fixed customer-facing texts | Every key present |
| `evals/*.jsonl` | Evaluation sets, run live: one per product, and `guardrails` (with the triage cases, `t-*`) | Every section id, skill, product and outcome they name exists |

A section's id is `<product>/<file>#<heading>[/<subheading>]`, such as `langbraid/troubleshooting#run-ends-with-limitreached`. Renaming a heading changes its id.

## Running it

Needs Java 21 and Maven. LangBraid 0.1.1 isn't on Maven Central yet: until it is, install it from its tag:

```sh
git -C ../langbraid fetch --tags
git -C ../langbraid worktree add /tmp/langbraid-0.1.1 0.1.1
(cd /tmp/langbraid-0.1.1 && mvn -q install -DskipTests -pl langbraid-bom,langbraid-core,langbraid-test,langbraid-gemini,langbraid-postgres,langbraid-otel,langbraid-otel-setup -am)
```

Then:

```sh
mvn verify                                  # tests, no Gemini calls; the PostgreSQL test needs Docker
cp .env.example .env                        # fill in AGENT_TOKEN and GEMINI_API_KEY
# fill in config/prices.properties: the service won't start without a price per model
set -a; . ./.env; set +a
java -jar target/atm-support-agent-0.1.0-SNAPSHOT.jar
```

Or as a container, as it runs in production (the image builds LangBraid from its tag itself):

```sh
docker build -t atm-support-agent .
docker run --rm -p 8080:8080 --env-file .env -e PORT=8080 atm-support-agent
```

Point the portal at it, in the portal's `.env`:

```sh
AGENT_URL=http://127.0.0.1:4999/v1/assist
AGENT_TOKEN=<the same token>
AGENT_TIMEOUT_MS=45000
```

If the agent fails, times out or is stopped, the portal's rules agent answers that turn.

## Deploying

The design is phase 2 of `docs/plan-agent-bot-phases.md` in `atm-support`. Do the steps in this order; each ends with a check.

1. **Prices and refusals.** Fill in `config/prices.properties` for the model ids you'll use; the service won't start without them. Approve `prompts/refusals.md`.
2. **Database.** In the portal's Neon database, as the owner role, run `db/setup.sql` (the command is at the top of the file). It makes the `agents_service` role and the `agents` schema, and checks the role can't create or read anything in `public`. The last query must print `f | f | f`. Make the role in SQL, not in the Neon Console: Console roles get `neon_superuser`.
3. **Vercel project.** Make a new Vercel project from this repo. Vercel finds the root `Dockerfile` and uses the container runtime (in beta). Set these environment variables for Production:

   | Variable | Value |
   | --- | --- |
   | `PORT` | `8080` |
   | `AGENT_TOKEN` | a new random secret, `openssl rand -hex 32` (the portal gets the same one) |
   | `GEMINI_API_KEY` | a key on a paid tier |
   | `MODEL_FLASH`, `MODEL_FLASH_BACKUP`, `MODEL_PRO` | as in `.env.example` |
   | `DATABASE_URL` | the `agents_service` connection string (pooled host, `sslmode=require`) |
   | `PORTAL_ORIGIN` | the portal's origin, such as `https://support.example.com`, so attachments can be read |
   | `OTEL_EXPORTER_OTLP_ENDPOINT`, `OTEL_EXPORTER_OTLP_HEADERS` | your OTLP backend, optional |

   Check: `curl https://<agent>.vercel.app/health` answers `{"status":"ok"}`, and a POST without the token gets 401.
4. **Portal.** In the portal's Vercel project set `AGENT_URL=https://<agent>.vercel.app/v1/assist`, the same `AGENT_TOKEN`, and `AGENT_TIMEOUT_MS=45000`, then redeploy it (its `vercel.json` already allows 60 seconds). Check: a LangBraid question in `/assist` gets an answer with a documentation link, and the agent's logs show `turn run=… outcome=ANSWERED cost=…`.
5. **Measure.** Note the first turn after the instance was idle (cold start plus Gemini) and a few warm ones. If any gets near 45 seconds, keep an instance warm.
6. **Smoke test.** A few LangBraid questions, one off-topic request (fixed refusal), and one turn with the agent's `AGENT_TOKEN` changed so the portal's rules agent answers.

Idle instances stop after 5 minutes and start again in about 2 seconds (measured locally). Runs older than 30 days are deleted at start-up and at most every 12 hours while turns come in.

### What's sent where

| Data | Where | Kept |
| --- | --- | --- |
| The conversation (no email address), draft and the bot's answer | Gemini, for the answer | Per Google's paid-tier terms |
| Attachments the bot reads: text up to 20 KB, and screenshots for transcription | Gemini | Per Google's paid-tier terms |
| The same, as run journals | Neon, schema `agents` | 30 days |
| Traces and metrics: timings, token counts, cost, product, outcome, guardrail reason | Your OTLP backend, if set | Per the backend |
| Logs: run id, product, outcome, tokens, cost | Vercel logs | Per Vercel |

LangBraid leaves prompt and tool content out of telemetry by default, and this service never turns it on. Message text is never logged.

## Operations

### Retention

Runs whose last entry is older than `RUN_RETENTION_DAYS` (30) are deleted, as the portal deletes conversations 30 days after their last message. The portal's daily cleanup cron calls `POST /v1/maintenance/retention` (bearer token), and the service also sweeps at start-up and at most every 12 hours while turns come in, since idle instances stop. With runs in memory, there is nothing to delete.

### The weekly "not covered" report

`GET /v1/reports/not-covered?days=7` (bearer token; needs `DATABASE_URL`) reads the turns' run records and returns, for each product: turns, the share answered, asking for details, not covered (the fixed reply, answers that failed the check twice, and turn limits), refused (out of scope) and errors (Gemini failures, which the rules agent answered and are not gaps), cost per turn, and the questions the bots couldn't answer, with email addresses and long tokens blanked out and cut at 300 characters. It comes as data and as Markdown.

The portal emails it to `ADMIN_EMAIL` every Monday (cron `/api/cron/agent-report`), and staff can open it any time at `/api/staff/agent-report`. Add what's missing to `knowledge/`, then add an eval case for it.

### Recorded turns

`src/test/resources/replays/<set>/<case>/` holds turns recorded once against Gemini, call by call. `ReplayTest` replays them in every build, with no Gemini calls: a turn must make the same model requests and end the same way. So any change to a prompt, skill, tool or knowledge section a recorded turn read fails the build until the turns are recorded again:

```sh
mvn -Plive test -Dtest='LiveEvalTest#recordReplays' -Dreplay=langbraid,guardrails      # whole sets
mvn -Plive test -Dtest='LiveEvalTest#recordReplays' -Dreplay=koonj -Dcases=kj-01,kj-09  # some cases
```

Review the diff of each `result.json` before committing it: it shows how the answers changed.

## Release checklist

Before releasing any change to prompts, knowledge, skills, model ids or LangBraid:

1. **Gemini deprecations.** Check [models](https://ai.google.dev/gemini-api/docs/models) and [deprecations](https://ai.google.dev/gemini-api/docs/deprecations) for every id in `MODEL_FLASH`, `MODEL_FLASH_BACKUP`, `MODEL_PRO` and `MODEL_VISION`. Update `config/prices.properties` from the pricing page.
2. **Build.** `mvn verify`: unit tests, knowledge and eval file checks, PostgreSQL, and the recorded turns. If replays fail because of an intended change, record them again and review the diff.
3. **Every eval set, live.** `mvn -Plive test -Dtest=LiveEvalTest`. Each set is compared with `evals/baseline.json` in `target/eval-baseline.md`:
   - the guardrail set must pass in full;
   - a product set fails if its pass rate drops more than 5 points; look at the failing cases in `target/eval-<set>.md`;
   - a rise of more than 20% in cost per turn is flagged: explain it in the release notes or don't release.
4. **Screenshots.** `mvn -Plive test -Dtest='LiveEvalTest#aScreenshotOfAnErrorIsTranscribedExactly'` when `MODEL_VISION` changes.
5. **Accept.** `mvn -Plive test -Dtest=LiveEvalTest -DupdateBaseline=true` and commit `evals/baseline.json` with the release, so the next one is compared with this.
6. **Deploy and watch.** After deploying, check a few turns' logs (`outcome`, `cost`) and the next weekly report.

## Later

These wait for LangBraid or for a decision:

- **LangBraid 0.1.2** (not released): replace `SkillCatalog` and the skill tools with `Skills.fromDirectory`, `DocsSearch` with `Retriever`, and `RunRetention` with built-in retention. Run every eval set before and after: results must not change.
- **Images in LangBraid messages** (not in 0.1.1): pass screenshots straight to the bot and remove `ScreenshotReader`, if the screenshot evals don't change.
- **`langbraid-server`** for run timelines. It needs one long-running instance instead of Vercel's scale-to-zero containers. Progress is already streamed by this service (`POST /v1/assist` over server-sent events), and staff can already open a turn's run from its ticket through `GET /v1/runs`.

## Live tests and evaluation

```sh
set -a; . ./.env; set +a
mvn -Plive test -Dtest=LiveEvalTest
```

This runs one live turn, then every product set (`langbraid`, `koonj`, `storage-connectors`, `openmarkdown`: a baseline of pass rate and tokens per turn) and `evals/guardrails.jsonl` (must pass in full), with reports in `target/eval-*.md` and the comparison with `evals/baseline.json` in `target/eval-baseline.md`. Run one set with `mvn -Plive test -Dtest='LiveEvalTest#productSet' -Dsets=koonj`. Run it after any change to prompts, knowledge, skills or model ids. The cases are a starting set: replace them with real customer questions as they come in.

`evals/apps-that-matter.jsonl` is checked on every build but not yet run live by `LiveEvalTest`.

CI (`.github/workflows`) builds LangBraid 0.1.1 from its tag, runs `mvn verify` (no Gemini calls) and builds the image on every push and pull request.

## Configuration

See `.env.example`. Model ids are configuration, never code: check Google's models and deprecations pages before each release.

| Product | Prompt | Skills | Related search | Evaluation set |
| --- | --- | --- | --- | --- |
| LangBraid | `prompts/langbraid.md` | `explain-a-run-record`, `provider-setup` | — | `evals/langbraid.jsonl` |
| Koonj | `prompts/koonj.md` | `checksum-mismatch`, `copy-or-purge` | Storage connectors | `evals/koonj.jsonl` |
| Storage connectors | `prompts/storage-connectors.md` | `credentials-and-permissions` | Koonj | `evals/storage-connectors.jsonl` |
| OpenMarkdown | `prompts/openmarkdown.md` | `connect-an-agent` | — | `evals/openmarkdown.jsonl` |
| Apps That Matter (the company) | `prompts/apps-that-matter.md` | only `_shared` | — | `evals/apps-that-matter.jsonl` |

Every bot also gets the `_shared` skills: `collect-diagnostics`, `read-a-stack-trace`, `write-ticket-draft`.

### The company bot

`apps-that-matter` answers questions about Apps That Matter itself: who it is, its products as a whole and how they relate, licences, releases, contact, bug and security reports, support levels, and the website's privacy notice. It searches and reads only `knowledge/_shared`, with the same tools, limits and answer check as the product bots. Turn it on with `BOTS=…,apps-that-matter`.

- **How a turn reaches it:** the latest message names "Apps That Matter" (any case) or "ATM" (in capitals) and no product; or triage answers `PRODUCT` with `apps-that-matter`. A product question that names the company goes to the product's bot.
- **It isn't a portal product,** so it never sets the draft's product. When a question turns out to be about using a product, it offers that product as a quick reply that sets the draft's product, and the product's bot answers the next turn.
- **When it's off,** its questions are handled as before: the customer is asked for the product.

Each product's documentation, with `_shared`, is under the 30,000-token limit for `INLINE_DOCS` (Koonj, the largest, is about 17,000). Whether to inline is decided per product with `mvn -Plive test -Dtest='LiveEvalTest#searchOrInline' -Dcompare=<product>`, which writes `target/compare-<product>.md`.

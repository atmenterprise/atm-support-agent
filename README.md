# atm-support-agent

The product support bots behind ATM Assist, the conversation customers have in the Apps That Matter support portal (`atm-support`) before a ticket exists. A Java 21 service on [LangBraid](https://github.com/atmenterprise/langbraid) 0.1.1 and Google Gemini. It speaks the portal's agent contract v1 (`docs/agent-api.md` in `atm-support`).

The design is `docs/plan-agent-bot.md` in `atm-support`, and the build order is `docs/plan-agent-bot-phases.md`. This is phase 1: the LangBraid bot, with every guardrail. The other products get a fixed "not ready" reply until their bots are added in phase 3.

## How a turn works

```text
POST /v1/assist ─► graph "atm-assist"
  route ─► ask_product | not_ready | langbraid ─► check ─► END
                                       ▲            │
                                       └─ ≤ 2 ──────┘  (answer sent back with the problems)
```

- **route** picks the bot in code: the draft's product, or the one product named in the latest message. It counts "Still stuck" replies for the escalation level. No model call.
- **The product bot** (a LangBraid agent on Gemini) searches only its own product's knowledge and `_shared`, may load skills, and returns a typed answer with the sections it relied on.
- **check** applies the output guardrails: every source was read this turn, every link and version number comes from what was read or what the customer gave, nothing looks like a secret, and the portal's own rules. A failing answer goes back to the bot at most twice, then the customer gets the fixed "not covered" reply.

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
| `prompts/refusals.md` | Fixed customer-facing texts | Every key present |
| `evals/*.jsonl` | Evaluation sets, run live | — |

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
| The same, as run journals | Neon, schema `agents` | 30 days |
| Traces and metrics: timings, token counts, cost, product, outcome, guardrail reason | Your OTLP backend, if set | Per the backend |
| Logs: run id, product, outcome, tokens, cost | Vercel logs | Per Vercel |

LangBraid leaves prompt and tool content out of telemetry by default, and this service never turns it on. Message text is never logged.

## Live tests and evaluation

```sh
set -a; . ./.env; set +a
mvn -Plive test -Dtest=LiveEvalTest
```

This runs one live turn, then `evals/langbraid.jsonl` (a baseline: pass rate and tokens per turn) and `evals/guardrails.jsonl` (must pass in full), with reports in `target/eval-*.md`. Run it after any change to prompts, knowledge, skills or model ids. The cases are a starting set: replace them with real customer questions as they come in.

## Configuration

See `.env.example`. Model ids are configuration, never code: check Google's models and deprecations pages before each release.

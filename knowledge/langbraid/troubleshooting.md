---
title: LangBraid errors and troubleshooting
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/reference/results-and-errors
---

# LangBraid errors and troubleshooting

## Exceptions and what they mean

Source: https://langbraid-docs.appsthatmatter.uk/reference/results-and-errors

| Exception | Thrown when | What to suggest |
| --- | --- | --- |
| `AgentException` | A run failed: a model error after every retry, a `FatalToolException`, or an interceptor that threw | Read the run record or timeline for the failing step |
| `IncompleteRunException` | `call(...)` returned without an answer (for example a limit or a pause) | Use `run(...)` and handle every `RunResult` case |
| `InvalidOutputException` | The answer was still the wrong type after every repair | Simplify the output record, describe fields with `@Description`, or allow more repairs |
| `ChangedAgentException` | `resume` found the agent's instructions, tools or output schema changed | Resume with the original agent, or pass `allowingChangedAgent()` deliberately |
| `ConflictException` | Another process wrote to the same run | Only one process should resume a run |
| `RunStoreException` | The run store failed (for example a database error) | Check the database connection and permissions |
| `ModelException` | A model call failed. Retried automatically if `retryable()`. | Non-retryable usually means bad credentials or a bad request |
| `FatalToolException` | A tool stopped the whole run on purpose | Check the tool's own error |

## Agent fails to build: "does not support them"

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

The agent has tools, or a typed output that needs the answer tool, and the model doesn't report tool support. Choose a model that supports tools. For Hugging Face, turn `tools(true)` on if the model really supports them.

## Run ends with LimitReached

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/limits-retries-cancellation

The result names the limit: `MODEL_CALLS` (default 20), `TOKENS`, `DURATION` (default 10 minutes), `DEPTH` (default 3) or `COST`. Raise the limit with `.limits(...)` if the task really needs more, or check the timeline for a loop, such as a tool that keeps failing.

## Errors the model sees (not exceptions)

Source: https://langbraid-docs.appsthatmatter.uk/reference/results-and-errors

Some problems are sent back to the model so it can correct itself, rather than failing the run: an unknown tool, arguments that don't match the schema, a tool that threw, a call a person rejected, a side effect not repeated after a crash, and an answer that didn't match the output type. They appear in the run record as error tool results. Their texts can be replaced through `Prompts`.

## No log output from LangBraid

Source: https://langbraid-docs.appsthatmatter.uk/installation

LangBraid logs through SLF4J. Without a binding such as Logback, SLF4J prints a warning and discards messages. Prompts and tool content are never logged.

## Reflection errors on the module path

Source: https://langbraid-docs.appsthatmatter.uk/installation

If tool input or output records are in a named Java module, open their package to `uk.appsthatmatter.langbraid.core` in `module-info.java`.

## Dependency or version mismatches

Source: https://langbraid-docs.appsthatmatter.uk/reference/stability

All LangBraid modules share one version. Mixing versions causes errors: import `langbraid-bom` and add modules without versions. LangBraid needs Java 21 or later.

## Server returns 4xx

Source: https://langbraid-docs.appsthatmatter.uk/integrations/server/http-server

| Code | Likely cause |
| --- | --- |
| 401 | Missing or wrong token for the configured authenticator |
| 403 | The user can read the run but isn't allowed to act on it |
| 404 | The run doesn't exist, or the user isn't allowed to read it |
| 409 | A decision about a call that isn't waiting, or a second decision about the same call |
| 413 | Request body over 1 MiB |
| 415 | The POST isn't `application/json` |
| 422 | An `Idempotency-Key` reused for a different request |
| 429 | Too many runs running at once |

## What to collect before escalating

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

- LangBraid version (from the BOM), Java version, and the provider and model.
- The agent builder code, with keys removed.
- The exception and stack trace, or the `RunResult` received.
- The run's timeline or run record, redacted of sensitive data.

Bugs and feature requests go to https://github.com/atmenterprise/langbraid/issues. Security vulnerabilities must be reported privately to Apps That Matter, never in a public issue.

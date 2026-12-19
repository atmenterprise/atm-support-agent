---
title: LangBraid FAQ, releases and versioning
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/reference/faq
---

# LangBraid FAQ, releases and versioning

## Which Java version does it need?

Source: https://langbraid-docs.appsthatmatter.uk/installation

Java 21 or later. It's built and tested on Java 21 and 25.

## Which models can I use?

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

Claude, OpenAI, Gemini, any model Ollama serves, and models on Hugging Face Inference Providers or any OpenAI-compatible server. Each agent has one model (or one `FallbackModel`).

## Can I use it from Python or another language?

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

Yes, from 0.1.1. Agents and graphs run in Java and `langbraid-server` serves them over HTTP. The Python client starts, streams, approves and inspects runs; other languages can use the OpenAPI description. Tools in Python, Go or other languages can be served from an MCP server and added with `langbraid-mcp`.

## Does LangBraid send my prompts anywhere?

Source: https://www.appsthatmatter.uk/langbraid/

Only to the model provider the customer chooses. Logs and telemetry leave prompts and tool data out unless turned on. Nothing is sent to Apps That Matter. The journal does keep prompts, because resuming needs them, so the run store should be protected like other application data.

## How do I delete old runs?

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

The in-memory store keeps the latest 1,000 runs. For PostgreSQL, delete finished runs from the journal table on your own schedule, after exporting any run records you want to keep.

## What licence is it under?

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

Apache License 2.0, from 0.1.1. Version 0.1.0 was released under the GNU GPL v3.0. Version 0.1.1 and later are under Apache 2.0.

## Releases

Source: https://langbraid-docs.appsthatmatter.uk/reference/release-notes

| Version | Date | Highlights |
| --- | --- | --- |
| 0.1.1 | December 2026 | Graphs; nested approval; fallback models; costs and cost limits; MCP tools; HTTP server and Python client; OTLP setup and tested collectors; Apache 2.0 licence |
| 0.1.0 | 16 December 2026 | First release on Maven Central: agents, typed tools, structured output, streaming, approvals, durable runs in memory or PostgreSQL, run records, OpenTelemetry, five providers, offline testing |

Add 0.1.1 with `uk.appsthatmatter.langbraid:langbraid-bom:0.1.1`. Source is tagged on GitHub at https://github.com/atmenterprise/langbraid/releases.

## Upgrading from 0.1.0 to 0.1.1

Source: https://langbraid-docs.appsthatmatter.uk/reference/release-notes

Change the BOM version to `0.1.1`. Nothing else is needed:

- Every 0.1.0 API still works.
- Runs paused or interrupted under 0.1.0 resume under 0.1.1.
- Readers of 0.1.0 run records, events and run graphs keep working.

One deliberate change: `agent.asTool(...)` no longer throws for an agent that requires approval.

## Known limitations in 0.1.1

Source: https://langbraid-docs.appsthatmatter.uk/reference/release-notes

- The Claude, OpenAI, Gemini and Hugging Face contract tests still replay responses written from each API's documentation, not recorded live.
- The server has had an internal security review but not an independent one yet.
- Only one server process can use a run store at a time.
- The Python client isn't on PyPI yet.
- Conversations aren't compacted: long runs are bounded by the model's context window and the run's limits.

## Versioning and stability

Source: https://langbraid-docs.appsthatmatter.uk/reference/stability

- LangBraid is pre-1.0. **Patch** releases fix bugs without changing the public API; **minor** releases can change it, with migration notes.
- Public API: classes in packages without `internal` in their name; the run record, event, run graph and graph JSON formats; the server's OpenAPI description. Not public: `internal` packages, journal contents, log and exception message text, and the exact wording of default prompts.
- JSON formats are still versioned `0.1-draft`. New fields and event types can be added in any version, so readers must ignore what they don't know.
- Provider modules follow their provider's API: when a provider retires a model or changes its API, the module can change in a minor release.

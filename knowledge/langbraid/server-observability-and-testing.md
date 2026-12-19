---
title: LangBraid server, observability and testing
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/integrations/server/http-server
---

# LangBraid server, observability and testing

## HTTP server

Source: https://langbraid-docs.appsthatmatter.uk/integrations/server/http-server

`langbraid-server` (0.1.1) serves an application's agents and graphs over HTTP, so programs in any language can start runs, stream them, decide on approvals and read run records. Agents still run in the Java application. The API is described in OpenAPI, served at `/v1/openapi.json`.

| Builder method | Default | Notes |
| --- | --- | --- |
| `agent(...)`, `graph(...)` | | What clients may run, by name |
| `authenticator(...)` | None | Required unless bound to the local machine |
| `access(...)` | Owner only | Who may do what with each run |
| `store(...)` | In memory | Use a durable store so runs, keys and events survive a restart |
| `maxRunningRuns(int)` | 100 | Run segments that may run at once |
| `bind(host, port)` | | Where to listen |

- Authentication is the application's: `Authenticator.bearer(...)` checks a bearer token; `Authenticator.tokens(...)` accepts fixed tokens for tests and small deployments.
- POSTs must be JSON (`Content-Type: application/json`), or they get 415.
- By default only the user who started a run can act on it. A user who can't read a run gets 404; one who can read but not act gets 403.

## Server run statuses and endpoints

Source: https://langbraid-docs.appsthatmatter.uk/integrations/server/http-server

| Status | Means |
| --- | --- |
| `running` | Running in this server |
| `awaiting_decision` | Paused; `pending` lists the calls waiting |
| `completed`, `limit_reached`, `failed`, `cancelled` | Finished |
| `interrupted` | The server stopped while the run ran; `POST /v1/runs/{runId}/resume` continues it |

- Start: `POST /v1/runs`, with an `Idempotency-Key` header to retry safely.
- Stream: `GET /v1/runs/{runId}/events` (server-sent events). Reconnect with `Last-Event-ID`; nothing is repeated or lost. Disconnecting never cancels a run; `POST /v1/runs/{runId}/cancel` does.
- Decide: `POST /v1/runs/{runId}/decisions` with `approve`, `reject` or `replace_arguments`.
- Records: `/record`, `/timeline`, `/graph` under the run.

## Server limits

Source: https://langbraid-docs.appsthatmatter.uk/integrations/server/http-server

| Limit | Behaviour |
| --- | --- |
| Running runs | At most 100 at once by default; more get HTTP 429 |
| Request size | Bodies over 1 MiB get HTTP 413 |
| Server processes | **One server process per run store.** Two servers on one store aren't supported. |

Put a reverse proxy in front for TLS, timeouts and rate limits.

## Python client

Source: https://langbraid-docs.appsthatmatter.uk/integrations/server/python-client

A Python client (0.1.1) starts, streams, approves and inspects runs on a LangBraid server, with sync, async and streaming use and only the standard library. It isn't on PyPI yet. Other languages can use the OpenAPI description.

## MCP tools

Source: https://langbraid-docs.appsthatmatter.uk/integrations/tools/mcp

`langbraid-mcp` (0.1.1) lets agents call tools from MCP servers written in any language. Only tools the application allows are offered, and each is treated as a `SIDE_EFFECT` unless the application rates it otherwise. It speaks MCP `2026-07-28` and older revisions such as `2025-11-25`. Each request to an MCP server may take 60 seconds by default.

## Run records and timelines

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/run-records

`agent.runRecord(runId)` exports a run as versioned JSON; `RunTimeline.render(record)` prints it as text. Records can be redacted on export without affecting resume. A failed run is recorded before the exception is thrown, so its record shows what happened. Asking a customer for the timeline is the fastest way to understand a misbehaving agent; ask them to redact sensitive data first.

## OpenTelemetry

Source: https://langbraid-docs.appsthatmatter.uk/integrations/observability/opentelemetry

`langbraid-otel` reports traces and metrics following the GenAI semantic conventions, to any collector or backend. `langbraid-otel-setup` (0.1.1) sets up OTLP over gRPC or HTTP in a few lines; the standard `OTEL_*` settings take precedence. Prompt and tool content are left out of telemetry unless `withContent()` is turned on. Tested collector setups exist for Jaeger, Grafana Tempo with Prometheus and Grafana Cloud.

## Testing agents offline

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/testing

| Tool | Use it to |
| --- | --- |
| `ScriptedModel` | Give prepared replies and check every request the agent sent |
| `RecordingModel` and `ReplayModel` | Record a real run once, then replay it in tests |

Scripted replies include text, tool calls, failures (retryable or not) and a model that never answers (to test cancellation). These are in `langbraid-test`.

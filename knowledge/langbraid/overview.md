---
title: LangBraid overview and core concepts
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/
---

# LangBraid overview and core concepts

## What LangBraid is

Source: https://langbraid-docs.appsthatmatter.uk/

LangBraid is a Java 21 framework for building agents on large language models (LLMs). An agent is a model, some instructions, the tools it may call and, optionally, a typed answer. LangBraid runs the loop between the model and the tools, and records every step, so a run can wait for a person, survive a crash and be explained afterwards.

It's made by Apps That Matter. Since 0.1.1 it is licensed under the **Apache License 2.0**; version 0.1.0 was released under the GNU GPL v3.0.

## What it includes

Source: https://langbraid-docs.appsthatmatter.uk/

- One agent loop, built with a builder. No chains or hidden prompts.
- **Graphs** that combine agents and steps with routes, loops and parallel branches (0.1.1).
- **Typed tools** from Java records, with the arguments checked against a JSON Schema.
- **Durable runs:** a run can pause, survive a crash and resume in another process.
- **Approvals:** require a person to approve, reject or change risky tool calls.
- **Streaming** of text, reasoning, tool and approval events.
- **Run records** as versioned JSON, a readable timeline or a run graph.
- **OpenTelemetry** traces and metrics.
- **MCP tools** in any language, an **HTTP server** and a **Python client** (0.1.1).
- **Model fallback, costs and cost limits** (0.1.1).
- **Offline testing** with a scripted model, and record and replay.

## When LangBraid is a good fit

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

LangBraid does less than LangChain4j or Spring AI, on purpose: one agent loop instead of chains, no hidden prompts, and no retrieval pipeline or vector stores. In return, every run is journaled so it can pause and resume safely, every step is recorded in a documented format, and agents can be tested offline. If a team needs many ready-made integrations, one of those frameworks may suit them better; LangBraid tools can call into them.

## Is it production-ready?

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

Not yet. LangBraid is pre-1.0, so the API can still change between minor releases. Most providers' contract tests still need recording against the live services. People can try it and report what they find at https://github.com/atmenterprise/langbraid/issues.

## Agent

Source: https://langbraid-docs.appsthatmatter.uk/concepts

An **agent** is a model, instructions, tools and an answer type, built once with `Agent.builder(name)` and reused for many runs. It's immutable and safe to share between threads. `Agent<T>` answers with `T`: `String` by default, or a Java record with `.output(MyRecord.class)`.

## Graph

Source: https://langbraid-docs.appsthatmatter.uk/concepts

A **graph** combines agents and steps in a declared order (edges, routes, loops and parallel branches) over a state record. It runs, pauses and resumes like an agent. Use a graph when the order of work is known in advance (for example draft, review, publish); use an agent with tools when the model should decide what to do next.

## Run and its results

Source: https://langbraid-docs.appsthatmatter.uk/concepts

A **run** is one task given to an agent, with a `RunId`. It starts with `agent.run(input)` or `agent.call(input)` and can continue with `agent.resume(...)`. It ends in one of four ways:

| Result | Meaning |
| --- | --- |
| `Completed` | The agent answered |
| `AwaitingDecision` | A tool call needs a person's decision. The run is saved and paused. |
| `LimitReached` | A limit, such as model calls or cost, stopped the run |
| `Cancelled` | The run was cancelled |

Failures, such as a model that keeps failing, are exceptions instead.

## The agent loop

Source: https://langbraid-docs.appsthatmatter.uk/concepts

Each turn: build the request from instructions, conversation and tools; check limits; call the model; if it answers, check the answer and finish; if it asks for tools, pause for any that need approval, otherwise check the arguments and run the tools (in parallel), then loop. The conversation is only ever appended to.

## Tools and tool effects

Source: https://langbraid-docs.appsthatmatter.uk/concepts

A **tool** is something the model can ask to run: a name, a description, a JSON Schema for its input, and code. Most are made with `Tools.of` from a record and a function. Another agent or a graph can be a tool too.

Every tool declares its **effect**, which decides what happens after a crash:

| Effect | Meaning | After a crash |
| --- | --- | --- |
| `READ_ONLY` | Changes nothing | Runs again |
| `IDEMPOTENT` | Same effect if run twice with the same idempotency key | Runs again with the same key |
| `SIDE_EFFECT` | Running twice could do something twice | Never repeated automatically; a person is asked |

## Decisions, journal and run store

Source: https://langbraid-docs.appsthatmatter.uk/concepts

- When a tool or graph step needs approval, the run pauses with a `PendingDecision` per call. A person approves, rejects with a reason the model sees, or replaces the arguments.
- Every run writes an append-only **journal**. A **run store** keeps journals: in memory by default (the latest 1,000 runs), or in PostgreSQL with `PostgresRunStore` so another process can resume them.

## Run records, events and observers

Source: https://langbraid-docs.appsthatmatter.uk/concepts

- A **run record** is the documented, versioned JSON export of a run: what was sent to the model, the tools, what each tool received and returned, decisions, retries and limits. It can be rendered as a **timeline** or a **run graph**, and redacted on export.
- **Events** stream progress while a run is in progress. The returned `RunResult` is the authoritative answer.
- A **run observer** hears about each model and tool call; `langbraid-otel` reports them as OpenTelemetry traces and metrics.

## High-level architecture

Source: https://langbraid-docs.appsthatmatter.uk/

LangBraid is a plain Java library made of modules: a core (agents, graphs, tools, approvals, run records), one module per model provider, a PostgreSQL run store, OpenTelemetry support, MCP tools, an HTTP server and a testing module. Agents always run inside the customer's Java application. Changing provider means changing the model line; nothing is sent to Apps That Matter.

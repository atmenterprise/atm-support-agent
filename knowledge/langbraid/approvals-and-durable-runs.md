---
title: LangBraid approvals and durable runs
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/tutorials/approvals
---

# LangBraid approvals and durable runs

## Require approval

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/approvals

`requireApproval("toolName", ...)` on the agent builder pauses the run before those tools run. The run returns `AwaitingDecision` with one `PendingDecision` per call:

| Field | Meaning |
| --- | --- |
| `callId()` | The tool call's ID |
| `toolName()` | The tool the model wants to call |
| `argumentsJson()` | The exact arguments the tool would receive |
| `reason()` | `APPROVAL_REQUIRED`, or `OUTCOME_UNKNOWN` after a crash |

A person **approves**, **rejects** with a reason (which the model sees), or **replaces the arguments**. The run is then resumed with those decisions.

## Approving later, from another process

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

With a durable store such as `PostgresRunStore`, a person can approve days later. Nothing is held in memory while the run waits. Resume it from any process that uses the same store.

## Durable runs and crashes

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/durable-runs

Every run writes an append-only journal. After a crash, a run resumes without repeating finished work:

| Tool effect | On resume |
| --- | --- |
| `READ_ONLY` | Runs again |
| `IDEMPOTENT` | Runs again, with the same idempotency key |
| `SIDE_EFFECT` | Never repeated automatically. The run returns `AwaitingDecision` with reason `OUTCOME_UNKNOWN`, because nobody knows whether it took effect. |

If two processes try to resume the same run, one wins and the other gets a `ConflictException`.

## PostgreSQL run store

Source: https://langbraid-docs.appsthatmatter.uk/integrations/stores/postgres

`langbraid-postgres` keeps journals in PostgreSQL with plain JDBC, so runs can pause in one process and resume in another. The application supplies the JDBC driver and `DataSource`.

- **Retention:** finished runs aren't deleted automatically. Delete old runs on a schedule, after exporting any run records worth keeping.
- **Access:** the table holds prompts, answers and tool data. Restrict who can read it and consider encryption at rest.
- **Failures:** a database error is thrown as `RunStoreException`.

The in-memory store keeps only the latest 1,000 runs and loses them on restart.

## Changed agents

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

A paused or crashed run can be resumed by an agent built with a different model. If the change also changes what's sent to the model (instructions, tools or output schema), resuming throws `ChangedAgentException` unless `RunOptions.defaults().allowingChangedAgent()` is passed.

## Upgrading with paused runs

Source: https://langbraid-docs.appsthatmatter.uk/reference/stability

Runs paused or interrupted under 0.1.0 resume under 0.1.1 unchanged. Downgrading isn't supported.

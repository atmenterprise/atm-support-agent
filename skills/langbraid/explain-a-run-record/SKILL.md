---
name: explain-a-run-record
description: Read a LangBraid run timeline, run record or RunResult the customer shares, to find the step that failed or stopped the run.
---
1. Search the LangBraid documentation for run records and timelines, so your explanation uses its terms. Cite what you read.
2. Find how the run ended: completed, waiting for a decision, a limit reached (which limit), cancelled, or failed with an exception.
3. Walk the steps in order. For each model call and tool call, note errors sent back to the model, repeated identical tool calls, and retries.
4. Name the first step where things went wrong, not the last one. A loop of failing tool calls usually ends in a model-call limit.
5. Search for the limit, exception or error you found, and answer from that section.
6. If the customer shared only part of the record, ask for the timeline from the start of the run, with prompts and tool data redacted if they are sensitive.
7. Never ask for the run store's database credentials or contents.

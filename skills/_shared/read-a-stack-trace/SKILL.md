---
name: read-a-stack-trace
description: Read a Java stack trace or exception the customer pasted, to find the error worth searching for.
---
1. Find the first line of the trace: the exception class and message, such as `uk.appsthatmatter.langbraid.core.run.AgentException: Step check failed: …`.
2. Look for `Caused by:` lines. The last `Caused by:` is usually the root cause; search for it first.
3. Note which frames belong to the product (package names such as `uk.appsthatmatter.`) and which to the customer's own code or other libraries. A trace that never enters the product's packages may not be a product problem.
4. Search the documentation with the exception's simple class name, then with its exact message in quotes. Leave out ids, paths, hostnames and numbers that are specific to the customer.
5. If a section matches, answer from it and cite it. Quote only the lines of the trace that matter.
6. If the trace is cut off before the root cause, ask for the full trace, including every `Caused by:` section.
7. Put the exception class and message in the draft's `description`, not the whole trace.

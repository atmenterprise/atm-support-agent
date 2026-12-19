---
name: collect-diagnostics
description: Collect the versions, environment and error details needed to diagnose a problem, when the answer depends on details the customer hasn't given yet.
---
1. Read the ticket draft and the conversation. List what is already known: product version, platform (operating system, Java version, browser), the provider or storage involved, and the exact error.
2. Search the product's documentation for a section on what to collect before escalating, and for the error text if there is one. Prefer that section's list over this one.
3. Ask for at most two missing details at a time, the most useful first. Usually that is the exact error message or stack trace, then the version.
4. Offer the product's released versions as quick replies that `set` the draft's `version`.
5. Remind the customer to remove passwords, tokens, keys and internal hostnames from anything they paste.
6. Add what you learn to the draft's `description` as a short list, keeping what was there.
7. Use kind `QUESTION` while you are only asking. Once the details point to a documented cause, answer with kind `ANSWER` and cite the section.

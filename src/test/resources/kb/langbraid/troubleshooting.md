---
title: LangBraid errors and troubleshooting
versions: [0.1.0, 0.1.1]
source: https://docs.example.test/langbraid/errors
---

# LangBraid errors and troubleshooting

Problems and fixes.

## Agent fails to build: "does not support them"

Source: https://docs.example.test/langbraid/faq

The agent has tools and the model doesn't report tool support. Choose a model that supports tools.

## Run ends with LimitReached

The result names the limit: `MODEL_CALLS` (default 20). Raise it with `.limits(...)`. Fixed in 0.1.1: limits apply to graphs too.

### Cost limits

A cost limit needs a price for every model. See https://docs.example.test/langbraid/prices for details.

```java
## not a heading, inside code
```

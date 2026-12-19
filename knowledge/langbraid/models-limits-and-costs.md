---
title: LangBraid models, limits, retries and costs
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/integrations/models/overview
---

# LangBraid models, limits, retries and costs

## Model providers

Source: https://langbraid-docs.appsthatmatter.uk/integrations/models/overview

| Provider | Module | Class | Credentials |
| --- | --- | --- | --- |
| Claude | `langbraid-anthropic` | `ClaudeModel` | `ANTHROPIC_API_KEY`, or `ant auth login` |
| OpenAI | `langbraid-openai` | `OpenAiModel` | `OPENAI_API_KEY` |
| Gemini | `langbraid-gemini` | `GeminiModel` | `GEMINI_API_KEY` (or `GOOGLE_API_KEY`), or Vertex AI settings |
| Ollama | `langbraid-ollama` | `OllamaModel` | None (local) |
| Hugging Face | `langbraid-huggingface` | `HuggingFaceModel` | `HF_TOKEN` |

Hugging Face also covers any server with an OpenAI-compatible Chat Completions API. Changing provider means changing the model line.

Provider subscriptions (for example a Claude chat subscription) can't be used: providers need API keys.

## Feature support by provider

Source: https://langbraid-docs.appsthatmatter.uk/integrations/models/overview

| Feature | Claude | OpenAI | Gemini | Ollama | Hugging Face |
| --- | --- | --- | --- | --- | --- |
| Streaming text | Yes | Yes | Yes | Yes | Yes |
| Tools | Yes | Yes | Yes | Yes | Depends on model and provider |
| Native structured output | Yes | Yes | Yes | Yes | Depends on model and provider |
| Streamed reasoning | Summaries | Summaries | Thought summaries | When `thinking` is on | When the provider sends it |
| Effort or thinking level | `effort` | `effort` | `thinkingLevel` | `thinking` on or off | No |
| Runs locally | No | No | No | Yes | No |

## How all providers behave

Source: https://langbraid-docs.appsthatmatter.uk/integrations/models/overview

- **One attempt per call:** SDK retries are off; LangBraid retries temporary failures itself and records each attempt.
- **Errors say whether to retry:** rate limits, server errors, timeouts and broken streams are retryable; bad requests and rejected credentials aren't.
- **Capabilities are reported, never faked:** an agent with tools fails when it's built if the model doesn't support tools. Without native structured output, typed answers are asked for through a tool call.
- **Nothing hidden:** requests contain only what the agent was given.

## Gemini settings

Source: https://langbraid-docs.appsthatmatter.uk/integrations/models/gemini

```java
ChatModel model = GeminiModel.builder("gemini-3-flash-preview")
        .thinkingLevel(GeminiModel.ThinkingLevel.HIGH)
        .build();
```

| Setting | Default | Notes |
| --- | --- | --- |
| `thoughts` | On | Stream and record summaries of the model's thinking |
| `thinkingLevel` | The model's own | `MINIMAL`, `LOW`, `MEDIUM` or `HIGH` |
| `temperature` | The model's own | Google recommends the default for Gemini 3 |
| `client` | From the environment | Pass a client for Vertex AI or another base URL |

LangBraid keeps Gemini's thought signatures and sends them back, which Gemini requires for tool calls.

## Limits

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/limits-retries-cancellation

| Limit | Default | Counts |
| --- | --- | --- |
| `maxModelCalls` | 20 | Requests sent to a model, including retries |
| `maxTokens` | No limit | Input and output tokens |
| `maxDuration` | 10 minutes | Elapsed time of the run |
| `maxDepth` | 3 | Levels of agents called by other agents |
| `maxCost` | No limit | What the run's model calls cost (0.1.1, needs prices) |

A run that hits a limit returns `LimitReached`, naming the limit (`MODEL_CALLS`, `TOKENS`, `DURATION`, `DEPTH` or `COST`).

## Retries and cancellation

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/limits-retries-cancellation

| Policy | Attempts | Delay |
| --- | --- | --- |
| `RetryPolicy.defaults()` | 3 | 1 second, then 2; each wait doubles |
| `RetryPolicy.none()` | 1 | None |

A run can be cancelled from another thread; the run returns `Cancelled`. Cancelling stops a model call within moments, even mid-stream. Long-running tools should check their cancellation.

## Fallback models

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/fallback-and-costs

`FallbackModel.of(primary, backup, ...)` (0.1.1) tries models in order:

| Failure | What happens |
| --- | --- |
| Temporary error before any output (rate limit, server error) | The next model is tried |
| Temporary error after output started | The attempt ends; the retry policy starts again with the first model |
| Permanent error (bad request) | The call fails; it's never passed to the next model |

An answer never mixes output from two models. The fallback offers only the capabilities that every model in it has. The run record shows each move and its reason.

## Prices and cost limits

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/fallback-and-costs

LangBraid doesn't know what models cost: the application supplies `Prices`, through `AgentBuilder.prices(...)`. Each model call reserves what it could cost before it starts, and `Limits.withMaxCost(...)` stops the run before it would go over. Run records show each call's cost with its price, and each run's total.

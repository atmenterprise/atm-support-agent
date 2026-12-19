---
title: Building agents with LangBraid
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/quickstart
---

# Building agents with LangBraid

## Quickstart prerequisites

Source: https://langbraid-docs.appsthatmatter.uk/quickstart

Java 21+, Maven 3.9+ or Gradle, and one model:

| Model | What's needed |
| --- | --- |
| Ollama (free, local) | Ollama running, and `ollama pull qwen3:1.7b` |
| Claude | `ANTHROPIC_API_KEY`, or `ant auth login` |
| OpenAI | `OPENAI_API_KEY` |
| Gemini | `GEMINI_API_KEY` |
| Hugging Face | `HF_TOKEN` allowed to call Inference Providers |

## A first agent

Source: https://langbraid-docs.appsthatmatter.uk/quickstart

```java
ChatModel model = OllamaModel.builder("qwen3:1.7b").build();

record City(String name) {}

Tool weather = Tools.of("get_weather", "Today's weather in a city.", City.class,
        ToolEffect.READ_ONLY, (city, context) -> "Sunny and 21°C in " + city.name());

Agent<String> agent = Agent.builder("forecaster")
        .model(model)
        .instructions("Use the tools. Answer in one sentence.")
        .tools(weather)
        .build();

String answer = agent.call("What is the weather in Leeds?");
```

Other models: `ClaudeModel.builder("claude-opus-5-5")`, `OpenAiModel.builder("gpt-5.2")`, `GeminiModel.builder("gemini-3-flash-preview")`, `HuggingFaceModel.builder("openai/gpt-oss-120b")`. Each reads its credentials from the environment.

The same code is `QuickstartExample` in the repository's `examples` folder: https://github.com/atmenterprise/langbraid/tree/main/examples.

## Streaming and seeing what happened

Source: https://langbraid-docs.appsthatmatter.uk/quickstart

```java
RunResult<String> result = agent.run("What is the weather in Leeds?", event -> {
    switch (event) {
        case RunEvent.TextDelta text -> System.out.print(text.text());
        case RunEvent.ToolStarted tool -> System.out.println("[" + tool.toolName() + "]");
        default -> { }
    }
});
System.out.println(RunTimeline.render(agent.runRecord(result.run())));
```

Always keep a `default` branch: new event types can be added in any release. The timeline lists each model call, tool call and result, tokens and timings.

## Tools

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/tools

- **Name:** up to 64 letters, digits, underscores or hyphens; unique within an agent.
- **Description:** tells the model when to use the tool and what it returns. It's the main thing the model reads.
- `@Description` on a record component explains that field. `Optional` components are optional; every other component is required.
- A tool can return a `String` (sent as is), a `ToolOutput` (content, error flag and sources) or anything else (sent as JSON).

| To | Do this |
| --- | --- |
| Let the model try again after a problem | Throw any exception, or return `ToolOutput.error(...)` |
| Stop the whole run | Throw `FatalToolException` |

The tool context gives `idempotencyKey()`, `callId()`, `runId()`, `agentName()` and `cancellation()` (check it in long-running tools).

**Warning:** the exception message of a failing tool is sent to the model. Don't put secrets in tool exception messages.

## Choosing a tool effect

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

Use `READ_ONLY` if the tool changes nothing, `IDEMPOTENT` if running it twice with the same idempotency key has the same effect as once (and the key is passed on), and otherwise `SIDE_EFFECT`, which is the safe choice. Describe effects truthfully: they decide what happens after a crash.

## Typed answers (structured output)

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/structured-output

Call `.output(MyRecord.class)` to get a Java record back. If the model supports native structured output, LangBraid uses it (Claude structured output, OpenAI `text.format`, Gemini `responseJsonSchema`, Ollama `format`, Hugging Face `response_format`). Otherwise it asks through an answer tool, which needs a model with tool support. A wrong answer is sent back for repair; if it's still wrong after every repair, the run throws `InvalidOutputException`.

## Graphs

Source: https://langbraid-docs.appsthatmatter.uk/concepts

A graph (0.1.1) is built with `Graph.builder(name, State.class)`, adding steps and agent nodes, edges and routes. `build()` checks that every target exists, every node can be reached and has a way out, and every loop has a `maxSteps` limit. Graphs pause for approval, resume after a crash without repeating finished steps, stream `StepStarted` and `StepFinished` events, draw themselves as Mermaid, and can be used as tools.

## Multi-agent

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

An agent can be used as another agent's tool with `asTool(...)`. From 0.1.1 an agent that requires approval can be used as a tool: its pause pauses the calling run, and `PendingDecision.askedBy` names the agent that asked.

## Security guidance for agents

Source: https://langbraid-docs.appsthatmatter.uk/tutorials/security

- Give agents few tools: an agent that can only read can't be tricked into deleting.
- Require approval for consequential tools.
- Split agents by trust: one reads untrusted documents and summarises; another holds the tools that change things.
- Enforce rules that must always hold in code, with a tool interceptor.
- Protect journals, run records and telemetry: they can contain prompts and tool data.

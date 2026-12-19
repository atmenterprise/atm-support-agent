---
title: Installing LangBraid
versions: [0.1.0, 0.1.1]
source: https://langbraid-docs.appsthatmatter.uk/installation
---

# Installing LangBraid

## Requirements

Source: https://langbraid-docs.appsthatmatter.uk/installation

- **Java 21 or later.** LangBraid uses records, sealed types, pattern matching and virtual threads. It's built and tested on Java 21 and 25.
- Maven 3.9 or later, or Gradle.

## Add LangBraid with the BOM

Source: https://langbraid-docs.appsthatmatter.uk/installation

LangBraid is on Maven Central under the group ID `uk.appsthatmatter.langbraid`; no extra repository is needed. Import the bill of materials (BOM) once, then add modules without versions.

Maven:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>uk.appsthatmatter.langbraid</groupId>
            <artifactId>langbraid-bom</artifactId>
            <version>0.1.1</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>uk.appsthatmatter.langbraid</groupId>
        <artifactId>langbraid-core</artifactId>
    </dependency>
    <dependency>
        <groupId>uk.appsthatmatter.langbraid</groupId>
        <artifactId>langbraid-anthropic</artifactId>
    </dependency>
</dependencies>
```

Gradle (Kotlin):

```kotlin
dependencies {
    implementation(platform("uk.appsthatmatter.langbraid:langbraid-bom:0.1.1"))
    implementation("uk.appsthatmatter.langbraid:langbraid-core")
    implementation("uk.appsthatmatter.langbraid:langbraid-anthropic")
    testImplementation("uk.appsthatmatter.langbraid:langbraid-test")
}
```

The BOM has no parent POM, so it doesn't change the versions of other dependencies. All modules share one version: always use the BOM to keep them in step.

A newly published version can take some time to appear in Maven Central's search website, even when the build can already download it.

## Choose modules

Source: https://langbraid-docs.appsthatmatter.uk/installation

`langbraid-core` is always needed. Add one module per model provider, and others as needed.

| Module | Use it to | Extra dependencies |
| --- | --- | --- |
| `langbraid-core` | Agents, graphs, tools, approvals, run records | SLF4J, Jackson |
| `langbraid-anthropic` | Use Claude | Anthropic Java SDK |
| `langbraid-openai` | Use OpenAI | OpenAI Java SDK |
| `langbraid-gemini` | Use Gemini | Google Gen AI Java SDK |
| `langbraid-ollama` | Use Ollama | None |
| `langbraid-huggingface` | Use Hugging Face | None |
| `langbraid-postgres` | Keep runs in PostgreSQL | None; supply the JDBC driver and `DataSource` |
| `langbraid-otel` | Send OpenTelemetry traces and metrics | OpenTelemetry API |
| `langbraid-otel-setup` | Set up OTLP export in a few lines | OpenTelemetry SDK and OTLP exporter |
| `langbraid-mcp` | Use tools from MCP servers | MCP Java SDK |
| `langbraid-server` | Serve agents and graphs over HTTP | None |
| `langbraid-test` | Test agents offline | JUnit |

Graphs, MCP, the server, `langbraid-otel-setup`, fallback models and cost limits arrived in 0.1.1.

## Logging

Source: https://langbraid-docs.appsthatmatter.uk/installation

LangBraid logs through SLF4J and never logs prompt or tool content. Add an SLF4J binding, such as Logback, to see its messages. Without one, SLF4J prints a warning and discards them.

## Java modules (module-info)

Source: https://langbraid-docs.appsthatmatter.uk/installation

Each jar has a stable automatic module name (its root package), such as `uk.appsthatmatter.langbraid.core`. Applications on the module path can `requires` it. LangBraid reads and creates tool input and output records by reflection, so if those records are in a named module, their package must be opened to LangBraid:

```java
module my.app {
    requires uk.appsthatmatter.langbraid.core;
    opens com.example.agents.tools to uk.appsthatmatter.langbraid.core;
}
```

Packages named `internal` aren't public API and can change in any release. Don't use them.

## Spring Boot

Source: https://langbraid-docs.appsthatmatter.uk/reference/faq

LangBraid is a plain library and works with Spring Boot: create agents as beans, pass the application's `DataSource` to `PostgresRunStore` and its `OpenTelemetry` to the observer. There's no Spring Boot starter yet.

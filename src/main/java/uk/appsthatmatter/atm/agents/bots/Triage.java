package uk.appsthatmatter.atm.agents.bots;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.graph.TurnPrompt;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.langbraid.core.agent.Agent;
import uk.appsthatmatter.langbraid.core.interceptor.ModelInterceptor;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.ModelException;
import uk.appsthatmatter.langbraid.core.prompt.Prompts;
import uk.appsthatmatter.langbraid.core.run.Limits;
import uk.appsthatmatter.langbraid.core.tool.ToolSpec;

/**
 * Chooses a product for a turn whose product the router couldn't tell. A fast model with minimal
 * thinking and no tools: it sees only the product list and the latest messages, and its answer is
 * a classification, never text for the customer.
 */
public final class Triage {

    /** The latest messages triage sees: enough for context, little to pay for. */
    static final int MESSAGES = 6;
    static final int MAX_OUTPUT_TOKENS = 512;

    private final ChatModel model;
    private final String instructions;
    private final Models models;
    private final GuardrailEvents events;

    public Triage(ChatModel model, Path promptFile, Models models, GuardrailEvents events) {
        this.model = model;
        this.instructions = read(promptFile);
        this.models = models;
        this.events = events;
    }

    public Agent<TriageAnswer> agent() {
        return Agent.builder("triage")
                .model(model)
                .instructions(instructions)
                .interceptModel(noTools())
                .output(TriageAnswer.class)
                .maxOutputRepairs(1)
                // LangBraid reserves a call's worst-case cost against the limit before making it;
                // the answer is a few tokens, plus minimal thinking.
                .maxOutputTokens(MAX_OUTPUT_TOKENS)
                .prices(models.prices())
                .limits(Limits.defaults()
                        .withMaxModelCalls(3)
                        .withMaxCost("0.01")
                        .withMaxDuration(Duration.ofSeconds(15)))
                .build();
    }

    /** What triage is asked: the products this portal offers, then the latest messages. */
    public static String render(AssistRequest request) {
        StringBuilder out = new StringBuilder("<products>\n");
        for (AssistRequest.ProductInfo info : request.products()) {
            if (Product.find(info.id()).isPresent()) {
                out.append("- ").append(info.id()).append(": ").append(TurnPrompt.defuse(info.name()))
                        .append(" — ").append(TurnPrompt.defuse(info.description())).append('\n');
            }
        }
        out.append("- ").append(Product.COMPANY_ID).append(": Apps That Matter itself — the company,"
                + " its products as a whole, licences, releases, contacting it, support levels,"
                + " security reports, its website and privacy\n");
        out.append("</products>\n\n<conversation>\n");
        List<AssistRequest.ChatMessage> messages = request.messages();
        for (AssistRequest.ChatMessage message
                : messages.subList(Math.max(0, messages.size() - MESSAGES), messages.size())) {
            String tag = message.fromCustomer() ? "customer_message" : "assistant_message";
            out.append('<').append(tag).append(">\n").append(TurnPrompt.defuse(message.content()))
                    .append("\n</").append(tag).append(">\n");
        }
        return out.append("</conversation>\n\nClassify the customer's latest message.").toString();
    }

    /** Triage has no tools: refuses any request that offers one, besides the typed-answer tool. */
    private ModelInterceptor noTools() {
        String output = Prompts.DEFAULTS.outputToolName();
        return (request, context, next) -> {
            List<String> offered = request.tools().stream().map(ToolSpec::name)
                    .filter(name -> !name.equals(output)).toList();
            if (!offered.isEmpty()) {
                events.record("", Reason.BLOCKED_REQUEST, String.join(",", offered));
                throw new ModelException("Refused a triage request that offers tools: " + offered,
                        false, null);
            }
            return next.proceed(request);
        };
    }

    private static String read(Path file) {
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                throw new IllegalStateException(file + " is empty");
            }
            return text.strip();
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read prompt " + file, e);
        }
    }
}

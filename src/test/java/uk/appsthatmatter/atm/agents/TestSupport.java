package uk.appsthatmatter.atm.agents;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import uk.appsthatmatter.atm.agents.bots.Models;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.Price;
import uk.appsthatmatter.langbraid.core.model.Prices;
import uk.appsthatmatter.langbraid.test.ScriptedModel;
import uk.appsthatmatter.langbraid.test.ScriptedReply;

/** Fixtures and scripted models for tests that don't call Gemini. */
public final class TestSupport {

    private TestSupport() {}

    public static Path resource(String name) {
        try {
            return Path.of(TestSupport.class.getResource("/" + name).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String read(String name) {
        try {
            return Files.readString(resource(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static AssistRequest langbraidRequest() {
        return ContractJson.readRequest(read("fixtures/request-langbraid.json"));
    }

    /** The fixture request with these customer messages and draft product. */
    public static AssistRequest request(String product, String... customerMessages) {
        AssistRequest base = langbraidRequest();
        List<AssistRequest.ChatMessage> messages = new java.util.ArrayList<>();
        messages.add(base.messages().getFirst());
        for (String message : customerMessages) {
            if (!messages.isEmpty() && messages.getLast().fromCustomer()) {
                messages.add(new AssistRequest.ChatMessage("assistant", "Earlier answer.", List.of()));
            }
            messages.add(new AssistRequest.ChatMessage("user", message, List.of()));
        }
        AssistRequest.Draft draft = new AssistRequest.Draft(product, "", "problem", "medium", "",
                "", List.of());
        return new AssistRequest(1, base.session(), base.customer(), messages, draft,
                base.lockedFields(), base.products(), base.articles(), 0);
    }

    /** A scripted model, priced so that cost limits apply. */
    public static Models models(ScriptedModel model) {
        return models(model, null);
    }

    /** Scripted bot and triage models; with a null triage model, the customer is asked instead. */
    public static Models models(ScriptedModel model, ScriptedModel triage) {
        return models(model, model, triage);
    }

    /** A model for escalation level 0, another for levels 1 and 2, and triage (or null). */
    public static Models models(ScriptedModel model, ScriptedModel escalated, ScriptedModel triage) {
        return new Models() {
            @Override
            public java.util.Optional<ChatModel> triage() {
                return java.util.Optional.ofNullable(triage);
            }

            @Override
            public ChatModel bot(int escalation) {
                return escalation == 0 ? model : escalated;
            }

            @Override
            public List<ChatModel> all() {
                List<ChatModel> all = new java.util.ArrayList<>(List.of(model));
                if (escalated != model) {
                    all.add(escalated);
                }
                if (triage != null) {
                    all.add(triage);
                }
                return all;
            }

            @Override
            public Prices prices() {
                Prices.Builder prices = Prices.builder("USD");
                for (ChatModel each : all()) {
                    prices.price(each.info().provider(), each.info().model(),
                            Price.perMillionTokens("1", "1"));
                }
                return prices.build();
            }
        };
    }

    /** The service over the test knowledge and skills and the real prompts. */
    public static Assembly assembly(ScriptedModel model) {
        return Assembly.create(resource("kb"), resource("skills-ok"), Path.of("prompts"),
                List.of("langbraid"), models(model));
    }

    public static ScriptedReply call(String id, String tool, String argumentsJson) {
        return ScriptedReply.toolCalls(ScriptedReply.toolCall(id, tool, argumentsJson));
    }

    /** A bot answer as the model would write it. */
    public static ScriptedReply answer(String kind, String reply, List<String> sources) {
        return answer(kind, reply, sources, DraftPatch.EMPTY);
    }

    public static ScriptedReply answer(String kind, String reply, List<String> sources, DraftPatch draft) {
        Map<String, Object> json = new java.util.LinkedHashMap<>();
        json.put("kind", kind);
        json.put("reply", reply);
        if (!draft.changesNothing()) {
            json.put("draft", draft);
        }
        json.put("suggestions", List.of());
        json.put("quickReplies", List.of());
        json.put("sources", sources);
        return ScriptedReply.text(ContractJson.write(json));
    }
}

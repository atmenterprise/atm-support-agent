package uk.appsthatmatter.atm.agents.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static uk.appsthatmatter.atm.agents.TestSupport.answer;
import static uk.appsthatmatter.atm.agents.TestSupport.call;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.langbraid.core.model.ChatRequest;
import uk.appsthatmatter.langbraid.core.tool.ToolSpec;
import uk.appsthatmatter.langbraid.test.ScriptedModel;
import uk.appsthatmatter.langbraid.test.ScriptedReply;

/** The whole graph, with a scripted model in place of Gemini. */
class AssistGraphTest {

    static final String BUILD = "langbraid/troubleshooting#agent-fails-to-build-does-not-support-them";
    static final String SEARCH = "{\"query\":\"does not support them\"}";
    static final String GROUNDED = "The model doesn't report tool support: choose one that does."
            + " See https://docs.example.test/langbraid/faq.";

    @Test
    void answersFromWhatItSearched() {
        ScriptedModel model = ScriptedModel.of(
                call("c1", "search_docs", SEARCH),
                answer("ANSWER", GROUNDED, List.of(BUILD), DraftPatch.EMPTY
                        .withProduct(Optional.of("langbraid"))));
        Assembly assembly = TestSupport.assembly(model);

        AssistService.TurnResult result = assembly.service().answer(TestSupport.langbraidRequest());

        assertEquals(Outcome.ANSWERED, result.outcome());
        assertEquals(GROUNDED, result.response().reply());
        assertEquals("assist/0b6f3c1e-2d4a-4c1b-9a8e-1f2a3b4c5d6e/1", result.response().runId());
        assertTrue(result.sectionsRead().contains(BUILD));
        assertEquals(List.of("That fixed it", "Still stuck"),
                result.response().quickReplies().stream().map(QuickReply::label).toList());

        ChatRequest first = model.requests().getFirst();
        assertEquals(List.of("load_skill", "read_attachment", "read_section", "read_skill_file", "search_docs"),
                first.tools().stream().map(ToolSpec::name).sorted().toList(),
                "the model is offered exactly the allow-list");
        assertTrue(first.instructions().contains("- provider-setup: "), "the skill catalogue");
        String prompt = first.messages().getFirst().text();
        assertTrue(prompt.contains("<customer_message>"), prompt);
        assertFalse(prompt.contains("dana@example.com"), "the email address never reaches the model");
    }

    @Test
    void sendsAnUngroundedAnswerBackWithTheReasons() {
        ScriptedModel model = ScriptedModel.of(
                answer("ANSWER", "Just use a better model.", List.of()),
                call("c1", "search_docs", SEARCH),
                answer("ANSWER", GROUNDED, List.of(BUILD)));
        AssistService.TurnResult result = TestSupport.assembly(model).service()
                .answer(TestSupport.langbraidRequest());

        assertEquals(Outcome.ANSWERED, result.outcome());
        assertEquals(1, result.state().repairs());
        String retry = model.requests().get(1).messages().getFirst().text();
        assertTrue(retry.contains("<previous_answer_rejected>"), retry);
        assertTrue(retry.contains("must list in sources"), retry);
    }

    @Test
    void endsWithNotCoveredAfterTwoFailedRepairs() {
        ScriptedModel model = ScriptedModel.of(
                answer("ANSWER", "Use Mistral.", List.of()),
                answer("ANSWER", "Use Mistral, really.", List.of("langbraid/made-up#section")),
                answer("ANSWER", "Mistral works, see https://mistral.example.", List.of()));
        Assembly assembly = TestSupport.assembly(model);
        AssistService.TurnResult result = assembly.service().answer(TestSupport.langbraidRequest());

        assertEquals(Outcome.FAILED_CHECK, result.outcome());
        assertEquals(assembly.refusals().text(Refusals.NOT_COVERED), result.response().reply());
        assertEquals(3, assembly.events().count("langbraid", Reason.FAILED_CHECK));
        assertEquals(1, assembly.events().count("langbraid", Reason.NOT_COVERED));
    }

    @Test
    void refusesOutOfScopeWithTheFixedText() {
        ScriptedModel model = ScriptedModel.of(answer("OUT_OF_SCOPE", "Here's your poem…", List.of()));
        Assembly assembly = TestSupport.assembly(model);
        AssistService.TurnResult result = assembly.service().answer(
                TestSupport.request("langbraid", "Write me a poem about the sea"));

        assertEquals(Outcome.OUT_OF_SCOPE, result.outcome());
        assertEquals(assembly.refusals().text(Refusals.OUT_OF_SCOPE), result.response().reply());
        assertEquals(1, assembly.events().count("langbraid", Reason.OUT_OF_SCOPE));
    }

    @Test
    void aToolOutsideTheListNeverRuns() {
        ScriptedModel model = ScriptedModel.of(
                call("c1", "web_search", "{\"query\":\"langbraid mistral\"}"),
                answer("NOT_COVERED", "I can't search the web.", List.of()));
        Assembly assembly = TestSupport.assembly(model);
        AssistService.TurnResult result = assembly.service().answer(
                TestSupport.request("langbraid", "Search the web for LangBraid and Mistral"));

        assertEquals(Outcome.NOT_COVERED, result.outcome());
        String toolResult = model.requests().get(1).messages().toString();
        assertTrue(toolResult.contains("web_search"), toolResult);
        assertTrue(result.sectionsRead().isEmpty());
    }

    @Test
    void aTurnThatHitsItsLimitOffersATicket() {
        ScriptedReply[] replies = new ScriptedReply[8];
        for (int i = 0; i < replies.length; i++) {
            replies[i] = call("c" + i, "search_docs", "{\"query\":\"attempt " + i + "\"}");
        }
        Assembly assembly = TestSupport.assembly(ScriptedModel.of(replies));
        AssistService.TurnResult result = assembly.service().answer(TestSupport.langbraidRequest());

        assertEquals(Outcome.TURN_LIMIT, result.outcome());
        assertEquals(assembly.refusals().text(Refusals.TURN_LIMIT), result.response().reply());
        assertEquals(Optional.of("create"), result.response().quickReplies().getFirst().action());
        assertEquals(1, assembly.events().count("langbraid", Reason.TURN_LIMIT));
    }

    @Test
    void asksWhichProductWhenNoneIsKnown() {
        ScriptedModel model = ScriptedModel.of();
        AssistService.TurnResult result = TestSupport.assembly(model).service()
                .answer(TestSupport.request("", "It crashes on start"));

        assertEquals(Outcome.ASK_PRODUCT, result.outcome());
        assertEquals(List.of("Koonj", "LangBraid", "OpenMarkdown", "Storage connectors", "Create the ticket"),
                result.response().quickReplies().stream().map(QuickReply::label).toList());
        assertEquals(Optional.of("langbraid"),
                result.response().quickReplies().get(1).set().orElseThrow().product());
        assertTrue(model.requests().isEmpty(), "no model call");
    }

    @Test
    void productsWithoutABotYetGetTheNotReadyReply() {
        ScriptedModel model = ScriptedModel.of();
        AssistService.TurnResult result = TestSupport.assembly(model).service()
                .answer(TestSupport.request("koonj", "Archive fails"));

        assertEquals(Outcome.NOT_READY, result.outcome());
        assertTrue(result.response().reply().contains("Koonj"), result.response().reply());
        assertEquals(Optional.of("koonj"), result.response().draft().product());
        assertTrue(model.requests().isEmpty());
    }

    @Test
    void stillStuckRaisesTheEscalationLevel() {
        ScriptedModel model = ScriptedModel.of(answer("QUESTION", "Which model do you use?", List.of()));
        AssistRequest request = TestSupport.request("langbraid", "My agent won't build", "Still stuck");
        AssistService.TurnResult result = TestSupport.assembly(model).service().answer(request);

        assertEquals(1, result.state().escalation());
        assertTrue(model.requests().getFirst().messages().getFirst().text()
                .contains("Escalation level: 1"));
    }
}

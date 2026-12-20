package uk.appsthatmatter.atm.agents.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static uk.appsthatmatter.atm.agents.TestSupport.answer;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.langbraid.test.ScriptedModel;

/** "Still stuck" once and twice (step 4.5). */
class EscalationTest {

    static Assembly assembly(ScriptedModel normal, ScriptedModel escalated) {
        return Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(normal, escalated, null));
    }

    @Test
    void levelZeroUsesTheNormalModelWithNoEscalation() {
        ScriptedModel normal = ScriptedModel.of(answer("QUESTION", "Which version are you on?", List.of()));
        ScriptedModel escalated = ScriptedModel.of();

        var result = assembly(normal, escalated).service()
                .answer(TestSupport.request("langbraid", "My run stops early"));

        assertEquals(Outcome.QUESTION, result.outcome());
        assertTrue(escalated.requests().isEmpty());
        assertFalse(normal.requests().getFirst().messages().toString().contains("<escalation"));
    }

    @Test
    void levelOneUsesTheEscalatedModelAndCollectsDiagnostics() {
        ScriptedModel normal = ScriptedModel.of();
        ScriptedModel escalated = ScriptedModel.of(answer("QUESTION",
                "Could you share the full stack trace and your LangBraid version?", List.of()));

        var result = assembly(normal, escalated).service()
                .answer(TestSupport.request("langbraid", "My run stops early", "Still stuck"));

        assertEquals(Outcome.QUESTION, result.outcome());
        assertEquals(1, result.state().escalation());
        assertTrue(normal.requests().isEmpty(), "the Pro model answers at level 1");
        String prompt = escalated.requests().getFirst().messages().toString();
        assertTrue(prompt.contains("<escalation level=\"1\">"), prompt);
        assertTrue(prompt.contains("<skill name=\"collect-diagnostics\">"), prompt);
        assertTrue(result.skillsLoaded().contains("collect-diagnostics"));
        assertTrue(result.response().quickReplies().stream()
                .noneMatch(reply -> reply.action().equals(Optional.of(QuickReply.CREATE))));
    }

    @Test
    void levelTwoCompletesTheDraftAndOffersTheTicket() {
        ScriptedModel escalated = ScriptedModel.of(
                answer("QUESTION", "Sorry this is still not working.", List.of()),
                answer("QUESTION", "I've filled in the ticket for the team. Create it when you're ready.",
                        List.of(), new DraftPatch(Optional.empty(), Optional.empty(),
                                Optional.empty(), Optional.empty(),
                                Optional.of("Run stops early after two attempts"),
                                Optional.of("The run stops early. Tried raising limits."), Optional.empty())));

        var result = assembly(ScriptedModel.of(), escalated).service().answer(TestSupport.request(
                "langbraid", "My run stops early", "Still stuck", "Still stuck"));

        assertEquals(Outcome.QUESTION, result.outcome(), result.response().reply());
        assertEquals(2, result.state().escalation());
        assertEquals(1, result.state().repairs(), "the incomplete draft was sent back once");
        String retry = escalated.requests().get(1).messages().toString();
        assertTrue(retry.contains("needs a summary"), retry);
        assertTrue(escalated.requests().getFirst().messages().toString()
                .contains("<skill name=\"write-ticket-draft\">"));
        assertEquals(Optional.of("Run stops early after two attempts"), result.response().draft().summary());
        List<QuickReply> replies = result.response().quickReplies();
        assertEquals(Optional.of(QuickReply.CREATE), replies.getFirst().action(), replies.toString());
        assertTrue(replies.stream().noneMatch(reply -> reply.label().equals("Still stuck")), replies.toString());
    }
}

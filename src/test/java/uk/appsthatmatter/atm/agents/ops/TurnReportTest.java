package uk.appsthatmatter.atm.agents.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TurnReportTest {

    @Test
    void aRunThatHitALimitIsAGapWithItsQuestion() {
        String record = """
                {"run":{"status":"limit_reached","input":{"value":{"product":"","request":{"messages":[
                {"role":"assistant","content":"Hi"},{"role":"user","content":"Koonj recall hangs"}]}}}}}""";
        TurnReport.Turn turn = TurnReport.turn("assist/s/1", record).orElseThrow();
        assertEquals("TURN_LIMIT", turn.outcome());
        assertEquals("(no product)", turn.product());
        assertEquals("Koonj recall hangs", turn.question());
    }

    @Test
    void aRunThatFailedOnGeminiIsAnErrorNotAGap() {
        String record = """
                {"run":{"status":"failed","error":{"state":"recorded","value":"Step langbraid failed: Gemini returned 400"},
                "input":{"value":{"product":"","request":{"draft":{"product":"langbraid"},
                "messages":[{"role":"user","content":"My agent stops"}]}}}}}""";
        TurnReport.Turn turn = TurnReport.turn("assist/s/2", record).orElseThrow();
        assertEquals("ERROR", turn.outcome());
        assertEquals("langbraid", turn.product(), "the draft's product, when triage didn't set one");
        assertTrue(!TurnReport.GAPS.contains(turn.outcome()));
    }

    @Test
    void questionsAreRedactedAndCut() {
        String text = "key AIzaSyD0123456789abcdefghijklmnopqrstu from bob@corp.example " + "x".repeat(400);
        String out = TurnReport.redact(text);
        assertTrue(out.contains("[token]") && out.contains("[email]"), out);
        assertTrue(out.length() <= TurnReport.QUESTION_CHARS + 1);
    }

    @Test
    void onlyGraphRunsAreTurns() {
        assertTrue("assist/0b6f-3c1e/12".matches(TurnReport.TURN_RUNS));
        assertTrue("assist/0b6f/1-xl2".matches(TurnReport.TURN_RUNS));
        assertTrue(!"assist/0b6f/1/langbraid".matches(TurnReport.TURN_RUNS));
    }
}

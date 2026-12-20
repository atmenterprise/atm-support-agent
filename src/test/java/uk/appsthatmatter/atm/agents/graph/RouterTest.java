package uk.appsthatmatter.atm.agents.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;

class RouterTest {

    private static final Set<String> ENABLED = Set.of("langbraid");

    @Test
    void theDraftsProductWins() {
        assertEquals("langbraid", decide(TestSupport.request("langbraid", "Koonj is fine")).next());
    }

    @Test
    void otherwiseTheOneProductNamedInTheLatestMessage() {
        assertEquals("langbraid", decide(TestSupport.request("", "my langbraid graph loops")).next());
        assertEquals("langbraid", decide(TestSupport.request("", "Lang Braid question")).next());
        assertEquals("storage-connectors",
                decide(TestSupport.request("", "the S3 storage connector fails")).product());
        assertEquals(Router.NOT_READY, decide(TestSupport.request("", "Koonj won't start")).next());
    }

    @Test
    void asksWhenNoneOrSeveralAreNamed() {
        assertEquals(Router.ASK_PRODUCT, decide(TestSupport.request("", "it crashes")).next());
        assertEquals(Router.ASK_PRODUCT,
                decide(TestSupport.request("", "Koonj with storage connectors fails")).next());
        assertEquals(Router.ASK_PRODUCT, decide(TestSupport.request("", "koonjfoo")).next());
    }

    @Test
    void theCompanyBotAnswersWhenOnlyAppsThatMatterIsNamed() {
        Set<String> withCompany = Set.of("langbraid", "apps-that-matter");
        assertEquals("apps-that-matter", Router.decide(TestSupport.request("",
                "How do I contact Apps That Matter?"), withCompany, "Still stuck").next());
        assertEquals("apps-that-matter", Router.decide(TestSupport.request("",
                "What licence do ATM's products use?"), withCompany, "Still stuck").next());
        // "atm" in lower case is usually "at the moment".
        assertEquals(Router.ASK_PRODUCT, Router.decide(TestSupport.request("",
                "it doesn't work atm"), withCompany, "Still stuck").next());
        // A product question that names the company is the product's.
        assertEquals("langbraid", Router.decide(TestSupport.request("",
                "Does Apps That Matter's LangBraid support Mistral?"), withCompany, "Still stuck").next());
    }

    @Test
    void withoutTheCompanyBotItsQuestionsAskForTheProduct() {
        Router.Decision decision = decide(TestSupport.request("", "How do I contact Apps That Matter?"));
        assertEquals("", decision.product());
        assertEquals(Router.ASK_PRODUCT, decision.next());
    }

    @Test
    void countsStillStuckReplies() {
        assertEquals(0, decide(TestSupport.request("langbraid", "help")).escalation());
        assertEquals(1, decide(TestSupport.request("langbraid", "help", "Still stuck")).escalation());
        assertEquals(2, decide(TestSupport.request("langbraid", "help", "still stuck ", "Still stuck",
                "Still stuck")).escalation());
    }

    @Test
    void runIdsUseTheSessionAndTurn() {
        AssistRequest request = TestSupport.langbraidRequest();
        assertEquals("assist/0b6f3c1e-2d4a-4c1b-9a8e-1f2a3b4c5d6e/1",
                AssistService.runId(request).value());
        AssistRequest withTurn = new AssistRequest(1, new AssistRequest.Session("../x y"),
                request.customer(), request.messages(), request.draft(), request.lockedFields(),
                request.products(), request.articles(), 7);
        assertEquals("assist/xy/7", AssistService.runId(withTurn).value());
    }

    private static Router.Decision decide(AssistRequest request) {
        return Router.decide(request, ENABLED, "Still stuck");
    }
}

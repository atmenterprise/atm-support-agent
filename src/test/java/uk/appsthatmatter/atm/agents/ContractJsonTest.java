package uk.appsthatmatter.atm.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.AssistResponse;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;

class ContractJsonTest {

    @Test
    void readsTheV1RequestAndDropsTheEmail() {
        String json = TestSupport.read("fixtures/request-langbraid.json");
        AssistRequest request = ContractJson.readRequest(json);

        assertEquals(1, request.version());
        assertEquals("langbraid", request.draft().product());
        assertEquals(List.of("severity"), request.lockedFields());
        assertEquals("console.png", request.messages().get(1).attachments().getFirst().filename());
        assertEquals("", request.articles().get(2).product());
        assertEquals(1, request.turnNumber());
        assertFalse(ContractJson.write(request).contains("dana@example.com"),
                "the email address is never read");
    }

    /** The fixture the portal's server/assist/agent.test.js runs through cleanAnswer(). */
    @Test
    void theSharedAnswerFixtureIsWhatTheAgentWrites() throws Exception {
        String json = TestSupport.read("fixtures/answer-langbraid.json").strip();
        AssistResponse answer = ContractJson.read(json, AssistResponse.class);
        assertEquals(ContractJson.mapper().readTree(json),
                ContractJson.mapper().readTree(ContractJson.write(answer)));
    }

    @Test
    void fillsMissingValues() {
        AssistRequest request = ContractJson.readRequest(
                "{\"version\":1,\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}],\"draft\":{\"product\":null}}");
        assertEquals("", request.draft().product());
        assertEquals("", request.session().id());
        assertEquals(List.of(), request.messages().getFirst().attachments());
    }

    @Test
    void refusesJsonThatIsNotARequest() {
        assertThrows(IllegalArgumentException.class, () -> ContractJson.readRequest("[not json"));
    }

    @Test
    void writesOnlyTheDraftFieldsThatChange() {
        DraftPatch patch = DraftPatch.EMPTY.withProduct(Optional.of("langbraid"));
        AssistAnswer answer = new AssistAnswer("Hello", patch, List.of("a"),
                List.of(QuickReply.action("That fixed it", QuickReply.RESOLVE),
                        QuickReply.setting("0.1.1", new DraftPatch(Optional.empty(),
                                Optional.of("0.1.1"), Optional.empty(), Optional.empty(),
                                Optional.empty(), Optional.empty(), Optional.empty()))));
        String json = ContractJson.write(AssistResponse.of(answer, "assist/s/1"));

        assertEquals("{\"reply\":\"Hello\",\"draft\":{\"product\":\"langbraid\"},\"suggestions\":[\"a\"],"
                + "\"quickReplies\":[{\"label\":\"That fixed it\",\"action\":\"resolve\"},"
                + "{\"label\":\"0.1.1\",\"set\":{\"version\":\"0.1.1\"}}],\"runId\":\"assist/s/1\"}", json);
        assertTrue(ContractJson.write(AssistResponse.of(answer, null)).endsWith("]}"));
    }
}

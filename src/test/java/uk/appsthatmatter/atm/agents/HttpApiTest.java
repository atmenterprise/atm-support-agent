package uk.appsthatmatter.atm.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.javalin.Javalin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.contract.AssistResponse;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.langbraid.test.ScriptedModel;
import uk.appsthatmatter.langbraid.test.ScriptedReply;

class HttpApiTest {

    static final String TOKEN = "test-token-0123456789";

    private Javalin app;

    @AfterEach
    void stop() {
        if (app != null) {
            app.stop();
        }
    }

    @Test
    void answersAV1RequestWithTheRightToken() throws Exception {
        start(ScriptedModel.of(
                TestSupport.call("c1", "search_docs", "{\"query\":\"does not support them\"}"),
                TestSupport.answer("ANSWER", "Choose a model that supports tools.",
                        List.of("langbraid/troubleshooting#agent-fails-to-build-does-not-support-them"))));

        HttpResponse<String> response = post("Bearer " + TOKEN, TestSupport.read("fixtures/request-langbraid.json"));

        assertEquals(200, response.statusCode(), response.body());
        AssistResponse answer = ContractJson.read(response.body(), AssistResponse.class);
        assertEquals("Choose a model that supports tools.", answer.reply());
        assertTrue(answer.runId().startsWith("assist/"));
        assertTrue(!response.body().contains("\"sources\"") && !response.body().contains("\"kind\""),
                "internal fields never reach the portal: " + response.body());
    }

    @Test
    void refusesAMissingOrWrongToken() throws Exception {
        start(ScriptedModel.of());
        String body = TestSupport.read("fixtures/request-langbraid.json");
        assertEquals(401, post(null, body).statusCode());
        assertEquals(401, post("Bearer wrong", body).statusCode());
        assertEquals(401, post(TOKEN, body).statusCode());
    }

    @Test
    void refusesABadRequest() throws Exception {
        start(ScriptedModel.of());
        assertEquals(400, post("Bearer " + TOKEN, "{nope").statusCode());
        assertEquals(400, post("Bearer " + TOKEN, "{\"version\":2,\"messages\":[]}").statusCode());
    }

    @Test
    void aFailedTurnAnswers502SoThePortalFallsBack() throws Exception {
        start(ScriptedModel.of(ScriptedReply.failure(false, "bad credentials")));
        HttpResponse<String> response = post("Bearer " + TOKEN, TestSupport.read("fixtures/request-langbraid.json"));
        assertEquals(502, response.statusCode());
        assertEquals("{\"error\":\"agent_failed\"}", response.body());
    }

    @Test
    void staffCanOpenATurnsRunByItsId() throws Exception {
        start(ScriptedModel.of(TestSupport.answer("QUESTION", "Which version are you on?", List.of())));
        String runId = ContractJson.read(post("Bearer " + TOKEN,
                TestSupport.read("fixtures/request-langbraid.json")).body(), AssistResponse.class).runId();

        HttpResponse<String> run = get("Bearer " + TOKEN, "/v1/runs?id=" + runId);

        assertEquals(200, run.statusCode(), run.body());
        var json = ContractJson.mapper().readTree(run.body());
        assertEquals(runId, json.get("runId").asText());
        assertEquals("atm-assist", json.at("/record/run/graph/name").asText(), run.body());
        assertTrue(json.get("mermaid").asText().startsWith("flowchart"));
        assertEquals(401, get(null, "/v1/runs?id=" + runId).statusCode());
        assertEquals(404, get("Bearer " + TOKEN, "/v1/runs?id=assist/unknown/1").statusCode());
        assertEquals(404, get("Bearer " + TOKEN, "/v1/runs?id=../etc").statusCode());
    }

    @Test
    void maintenanceNeedsTheTokenAndADatabaseForReports() throws Exception {
        start(ScriptedModel.of());
        HttpRequest.Builder sweep = HttpRequest.newBuilder(
                URI.create("http://localhost:" + app.port() + "/v1/maintenance/retention"))
                .POST(HttpRequest.BodyPublishers.noBody());
        HttpClient http = HttpClient.newHttpClient();
        assertEquals(401, http.send(sweep.build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        HttpResponse<String> swept = http.send(sweep.header("Authorization", "Bearer " + TOKEN).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, swept.statusCode());
        assertTrue(swept.body().contains("\"store\":\"memory\""), swept.body());
        assertEquals(401, get(null, "/v1/reports/not-covered").statusCode());
        assertEquals(409, get("Bearer " + TOKEN, "/v1/reports/not-covered").statusCode());
    }

    private HttpResponse<String> get(String authorization, String path) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + path));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void reportsHealth() throws Exception {
        start(ScriptedModel.of());
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/health")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
    }

    private void start(ScriptedModel model) {
        app = HttpApi.create(TestSupport.assembly(model).service(), TOKEN).start(0);
    }

    private HttpResponse<String> post(String authorization, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + app.port() + "/v1/assist"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

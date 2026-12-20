package uk.appsthatmatter.atm.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.javalin.Javalin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.contract.AssistResponse;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.langbraid.core.model.ChatDelta;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.ChatRequest;
import uk.appsthatmatter.langbraid.core.model.ChatResponse;
import uk.appsthatmatter.langbraid.core.model.ModelException;
import uk.appsthatmatter.langbraid.core.model.ModelInfo;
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
    void streamsTheTurnsStepsThenTheAnswer() throws Exception {
        start(ScriptedModel.of(
                TestSupport.call("c1", "search_docs", "{\"query\":\"does not support them\"}"),
                TestSupport.call("c2", "read_section",
                        "{\"id\":\"langbraid/troubleshooting#agent-fails-to-build-does-not-support-them\"}"),
                TestSupport.answer("ANSWER", "Choose a model that supports tools.",
                        List.of("langbraid/troubleshooting#agent-fails-to-build-does-not-support-them"))));

        HttpResponse<String> response = stream(TestSupport.read("fixtures/request-langbraid.json"));

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream"));
        List<String> steps = events(response.body(), "step");
        assertEquals(List.of(
                "{\"kind\":\"think\",\"label\":\"Looking into your LangBraid question\"}",
                "{\"kind\":\"search\",\"label\":\"Searching the LangBraid documentation\"}",
                "{\"kind\":\"read\",\"label\":\"Reading “Agent fails to build: \\\"does not support them\\\"”\"}",
                "{\"kind\":\"check\",\"label\":\"Checking the answer against the documentation\"}"),
                steps.stream().map(HttpApiTest::sorted).toList(), response.body());
        List<String> answers = events(response.body(), "answer");
        assertEquals(1, answers.size(), response.body());
        AssistResponse answer = ContractJson.read(answers.getFirst(), AssistResponse.class);
        assertEquals("Choose a model that supports tools.", answer.reply());
        assertTrue(answer.runId().startsWith("assist/"));
        assertTrue(!response.body().contains("does not support them\"}"), "the model's query is never shown");
    }

    @Test
    void aStepReachesThePortalBeforeTheTurnEnds() throws Exception {
        CountDownLatch seen = new CountDownLatch(1);
        ScriptedModel scripted = ScriptedModel.of(
                TestSupport.answer("QUESTION", "Which version are you on?", List.of()));
        // The bot waits until the test has read the first step from the socket.
        ChatModel waiting = new ChatModel() {
            @Override
            public ModelInfo info() {
                return scripted.info();
            }

            @Override
            public ChatResponse chat(ChatRequest request, Consumer<ChatDelta> onDelta) throws ModelException {
                try {
                    if (!seen.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("no step was streamed while the turn ran");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return scripted.chat(request, onDelta);
            }
        };
        app = HttpApi.create(Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(waiting, waiting, null))
                .service(), TOKEN).start(0);

        HttpResponse<Stream<String>> response = HttpClient.newHttpClient().send(streamRequest(
                TestSupport.read("fixtures/request-langbraid.json")), HttpResponse.BodyHandlers.ofLines());
        List<String> lines = new ArrayList<>();
        response.body().forEach(line -> {
            if (line.startsWith("event: step")) {
                seen.countDown();
            }
            lines.add(line);
        });
        assertTrue(lines.contains("event: answer"), String.join("\n", lines));
    }

    @Test
    void aFailedStreamedTurnEndsWithAnError() throws Exception {
        start(ScriptedModel.of(ScriptedReply.failure(false, "bad credentials")));
        HttpResponse<String> response = stream(TestSupport.read("fixtures/request-langbraid.json"));
        assertEquals(200, response.statusCode());
        assertEquals(List.of("{\"error\":\"agent_failed\"}"), events(response.body(), "error"));
        assertEquals(List.of(), events(response.body(), "answer"));
    }

    @Test
    void aStreamedRequestStillNeedsTheToken() throws Exception {
        start(ScriptedModel.of());
        HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + app.port() + "/v1/assist"))
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(TestSupport.read("fixtures/request-langbraid.json")))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(401, response.statusCode());
    }

    private HttpResponse<String> stream(String body) throws Exception {
        return HttpClient.newHttpClient().send(streamRequest(body), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest streamRequest(String body) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/v1/assist"))
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .header("Authorization", "Bearer " + TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    /** The data of every event with this name, in order. */
    private static List<String> events(String body, String name) {
        List<String> found = new ArrayList<>();
        for (String block : body.split("\n\n")) {
            List<String> lines = List.of(block.split("\n"));
            if (lines.contains("event: " + name)) {
                lines.stream().filter(line -> line.startsWith("data: "))
                        .forEach(line -> found.add(line.substring("data: ".length())));
            }
        }
        return found;
    }

    /** A step's JSON with kind first, whatever order the writer used. */
    private static String sorted(String json) {
        try {
            var node = ContractJson.mapper().readTree(json);
            return "{\"kind\":" + ContractJson.write(node.get("kind").asText()) + ",\"label\":"
                    + ContractJson.write(node.get("label").asText()) + "}";
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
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

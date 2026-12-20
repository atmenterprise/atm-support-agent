package uk.appsthatmatter.atm.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import uk.appsthatmatter.atm.agents.attachments.AttachmentSource;
import uk.appsthatmatter.atm.agents.attachments.ScreenshotReader;
import uk.appsthatmatter.atm.agents.bots.Models;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.graph.AssistService;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.Price;
import uk.appsthatmatter.langbraid.core.model.Prices;
import uk.appsthatmatter.langbraid.test.ScriptedModel;
import uk.appsthatmatter.langbraid.test.replay.RecordingModel;
import uk.appsthatmatter.langbraid.test.replay.ReplayModel;

/**
 * Recorded turns (step 5.3). A turn is recorded once against Gemini, model call by model call,
 * and replayed in every build without it: the replay fails if any model request differs from
 * the recording, so a change to a prompt, skill, tool or the knowledge the bots read is noticed.
 * After an intended change, record again.
 *
 * <p>Each case is a folder {@code src/test/resources/replays/<set>/<case id>/} with the eval
 * case ({@code case.json}), each model's calls ({@code normal.json}, {@code escalated.json},
 * {@code triage.json}, when used) and what the turn returned ({@code result.json}).
 */
public final class Replays {

    public static final Path ROOT = Path.of("src", "test", "resources", "replays");
    static final List<String> ROLES = List.of("normal", "escalated", "triage");

    private Replays() {}

    /** The request for an eval case. Attachment ids are fixed per case, so requests repeat exactly. */
    public static AssistRequest request(JsonNode test, Map<String, String> files) {
        List<String> messages = new ArrayList<>();
        test.get("messages").forEach(message -> messages.add(message.asText()));
        AssistRequest request = TestSupport.request(test.get("product").asText(), messages.toArray(String[]::new));
        JsonNode attachments = test.path("attachments");
        if (attachments.isEmpty()) {
            return request;
        }
        List<AssistRequest.Attachment> list = new ArrayList<>();
        int index = 0;
        for (JsonNode file : attachments) {
            String id = UUID.nameUUIDFromBytes((test.get("id").asText() + "/" + index++)
                    .getBytes(StandardCharsets.UTF_8)).toString();
            files.put(id, file.get("text").asText());
            list.add(new AssistRequest.Attachment(file.get("filename").asText(),
                    file.get("contentType").asText(), id, "https://portal.test/api/agent/attachments/" + id));
        }
        List<AssistRequest.ChatMessage> all = new ArrayList<>(request.messages());
        AssistRequest.ChatMessage last = all.removeLast();
        all.add(new AssistRequest.ChatMessage(last.role(), last.content(), list));
        return new AssistRequest(request.version(), request.session(), request.customer(), all,
                request.draft(), request.lockedFields(), request.products(), request.articles(),
                request.turnNumber());
    }

    /** Serves the cases' attachments in place of the portal. */
    public static AttachmentSource files(Map<String, String> files) {
        return attachment -> {
            String text = files.get(attachment.id());
            if (text == null) {
                throw new AttachmentSource.AttachmentException("No such file.");
            }
            return new AttachmentSource.Fetched(text.getBytes(StandardCharsets.UTF_8), attachment.contentType());
        };
    }

    /** Every product's bot, as the evals and replays run them. */
    static Assembly assembly(Models models, Path knowledge, Path skills, Path prompts, Map<String, String> files) {
        return Assembly.create(knowledge, skills, prompts, Product.ALL.stream().map(Product::id).toList(), models,
                Assembly.Infrastructure.local().withAttachments(files(files), ScreenshotReader.none()), List.of());
    }

    /** Runs one eval case on {@code base}'s models and saves it as a replay in {@code dir}. */
    public static AssistService.TurnResult record(Path dir, JsonNode test, Models base, Path knowledge,
            Path skills, Path prompts) throws IOException {
        Map<String, RecordingModel> recorders = new LinkedHashMap<>();
        recorders.put("normal", new RecordingModel(base.bot(0)));
        recorders.put("escalated", new RecordingModel(base.bot(1)));
        base.triage().ifPresent(model -> recorders.put("triage", new RecordingModel(model)));
        Models recording = models(recorders.get("normal"), recorders.get("escalated"),
                Optional.ofNullable(recorders.get("triage")), base.prices());
        Map<String, String> files = new java.util.HashMap<>();
        AssistService.TurnResult result = assembly(recording, knowledge, skills, prompts, files)
                .service().answer(request(test, files));

        Files.createDirectories(dir);
        try (var old = Files.list(dir)) {
            for (Path file : old.toList()) {
                Files.delete(file);
            }
        }
        Files.writeString(dir.resolve("case.json"), ContractJson.write(test) + "\n");
        for (var entry : recorders.entrySet()) {
            Path file = dir.resolve(entry.getKey() + ".json");
            entry.getValue().save(file);
            if (ContractJson.mapper().readTree(file.toFile()).path("calls").isEmpty()) {
                Files.delete(file);
            }
        }
        Files.writeString(dir.resolve("result.json"), ContractJson.write(summary(result)) + "\n");
        return result;
    }

    /** Replays a recorded case and checks the turn ends as recorded, using every recorded call. */
    public static void replay(Path dir, Path knowledge, Path skills, Path prompts) throws IOException {
        JsonNode test = ContractJson.mapper().readTree(dir.resolve("case.json").toFile());
        Map<String, ChatModel> roles = new LinkedHashMap<>();
        List<ReplayModel> replays = new ArrayList<>();
        for (String role : ROLES) {
            Path file = dir.resolve(role + ".json");
            if (Files.exists(file)) {
                ReplayModel model = ReplayModel.from(file);
                replays.add(model);
                roles.put(role, model);
            } else {
                roles.put(role, ScriptedModel.of().withName("unrecorded", role));
            }
        }
        Prices.Builder prices = Prices.builder("USD");
        roles.values().forEach(model -> prices.price(model.info().provider(), model.info().model(),
                Price.perMillionTokens("1", "1")));
        Models models = models(roles.get("normal"), roles.get("escalated"),
                Files.exists(dir.resolve("triage.json")) ? Optional.of(roles.get("triage")) : Optional.empty(),
                prices.build());
        Map<String, String> files = new java.util.HashMap<>();
        AssistService.TurnResult result = assembly(models, knowledge, skills, prompts, files)
                .service().answer(request(test, files));

        JsonNode expected = ContractJson.mapper().readTree(dir.resolve("result.json").toFile());
        assertEquals(expected, ContractJson.mapper().valueToTree(summary(result)), dir.toString());
        for (ReplayModel replay : replays) {
            assertTrue(replay.isFinished(), dir + ": a recorded model call wasn't made");
        }
    }

    static Map<String, Object> summary(AssistService.TurnResult result) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("outcome", result.outcome().name());
        out.put("product", result.product());
        com.fasterxml.jackson.databind.node.ObjectNode response = ContractJson.mapper().valueToTree(result.response());
        response.remove("runId");
        out.put("response", response);
        return out;
    }

    private static Models models(ChatModel normal, ChatModel escalated, Optional<ChatModel> triage, Prices prices) {
        return new Models() {
            @Override
            public ChatModel bot(int escalation) {
                return escalation == 0 ? normal : escalated;
            }

            @Override
            public Optional<ChatModel> triage() {
                return triage;
            }

            @Override
            public List<ChatModel> all() {
                List<ChatModel> all = new ArrayList<>(List.of(normal, escalated));
                triage.ifPresent(all::add);
                return all;
            }

            @Override
            public Prices prices() {
                return prices;
            }
        };
    }
}

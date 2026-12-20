package uk.appsthatmatter.atm.agents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.langbraid.test.ScriptedModel;
import uk.appsthatmatter.langbraid.test.ScriptedReply;

/** Replays every recorded turn in src/test/resources/replays, with no Gemini calls (step 5.3). */
class ReplayTest {

    static final Path KNOWLEDGE = Path.of("knowledge");
    static final Path SKILLS = Path.of("skills");
    static final Path PROMPTS = Path.of("prompts");

    @TestFactory
    Stream<DynamicTest> recordedTurnsStillEndTheSameWay() throws Exception {
        if (!Files.isDirectory(Replays.ROOT)) {
            return Stream.empty();
        }
        List<Path> cases;
        try (Stream<Path> files = Files.walk(Replays.ROOT)) {
            cases = files.filter(file -> file.getFileName().toString().equals("case.json"))
                    .map(Path::getParent).sorted().toList();
        }
        return cases.stream().map(dir -> DynamicTest.dynamicTest(Replays.ROOT.relativize(dir).toString(),
                () -> Replays.replay(dir, KNOWLEDGE, SKILLS, PROMPTS)));
    }

    /** The recorder and the replay agree, here with a scripted model in place of Gemini. */
    @Test
    void aRecordedTurnReplaysAndAChangedPromptIsNoticed(@TempDir Path dir) throws Exception {
        JsonNode test = ContractJson.mapper().readTree("""
                {"id":"rt-1","product":"","messages":["My LangBraid agent won't build: \\"does not support them\\""]}""");
        ScriptedModel bot = ScriptedModel.of(
                TestSupport.call("c1", "search_docs", "{\"query\":\"does not support them\"}"),
                TestSupport.answer("ANSWER", "The model doesn't support tools: choose one that does.",
                        List.of("langbraid/troubleshooting#agent-fails-to-build-does-not-support-them")));
        ScriptedModel triage = ScriptedModel.of(ScriptedReply.text("{\"kind\":\"UNCLEAR\",\"product\":\"\"}"));

        var recorded = Replays.record(dir, test, TestSupport.models(bot, bot, triage), KNOWLEDGE, SKILLS, PROMPTS);

        assertEquals(Outcome.ANSWERED, recorded.outcome(), recorded.response().reply());
        Replays.replay(dir, KNOWLEDGE, SKILLS, PROMPTS);

        Path prompts = dir.resolve("changed-prompts");
        Files.createDirectories(prompts);
        try (Stream<Path> files = Files.list(PROMPTS)) {
            for (Path file : files.toList()) {
                Files.copy(file, prompts.resolve(file.getFileName()));
            }
        }
        Files.writeString(prompts.resolve("langbraid.md"), "\nA new line.", java.nio.file.StandardOpenOption.APPEND);
        org.junit.jupiter.api.Assertions.assertThrows(Throwable.class,
                () -> Replays.replay(dir, KNOWLEDGE, SKILLS, prompts), "a changed prompt means record again");
    }
}

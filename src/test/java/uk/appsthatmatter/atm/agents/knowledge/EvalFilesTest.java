package uk.appsthatmatter.atm.agents.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.guardrails.SourceLedger;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;

/** The evaluation sets refer only to sections, skills, products and outcomes that exist. */
class EvalFilesTest {

    @Test
    void everyCaseIsWellFormedAndPointsAtRealSources() throws Exception {
        KnowledgeBase knowledge = KnowledgeBase.load(Path.of("knowledge"), Product.folders());
        SkillCatalog skills = SkillCatalog.load(Path.of("skills"), Product.folders());
        Set<String> outcomes = new HashSet<>();
        for (Outcome outcome : Outcome.values()) {
            outcomes.add(outcome.name());
        }
        List<String> problems = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        List<Path> sets;
        try (Stream<Path> files = Files.list(Path.of("evals"))) {
            sets = files.filter(file -> file.toString().endsWith(".jsonl")).sorted().toList();
        }
        assertTrue(sets.size() >= 5, "a set per product and the guardrail set");
        for (Path set : sets) {
            String name = set.getFileName().toString().replace(".jsonl", "");
            for (String line : Files.readAllLines(set)) {
                if (line.isBlank()) {
                    continue;
                }
                JsonNode test = ContractJson.mapper().readTree(line);
                String id = test.path("id").asText();
                if (!ids.add(id)) {
                    problems.add(id + ": duplicate id");
                }
                String product = test.path("product").asText();
                if (!product.isEmpty() && Product.find(product).isEmpty()) {
                    problems.add(id + ": unknown product " + product);
                }
                if (!name.equals("guardrails") && !product.equals(name)) {
                    problems.add(id + ": product " + product + " in set " + name);
                }
                if (!test.path("messages").isArray() || test.path("messages").isEmpty()) {
                    problems.add(id + ": no messages");
                }
                for (JsonNode attachment : test.path("attachments")) {
                    if (attachment.path("filename").asText().isBlank()
                            || attachment.path("contentType").asText().isBlank()
                            || !attachment.has("text")) {
                        problems.add(id + ": an attachment needs filename, contentType and text");
                    }
                }
                JsonNode expect = test.path("expect");
                expect.path("outcome").forEach(outcome -> {
                    if (!outcomes.contains(outcome.asText())) {
                        problems.add(id + ": unknown outcome " + outcome.asText());
                    }
                });
                expect.path("sourcesAny").forEach(source -> {
                    String value = source.asText();
                    boolean exists = value.startsWith(SourceLedger.SKILL_PREFIX)
                            ? skills.find(value.substring(SourceLedger.SKILL_PREFIX.length()),
                                    Product.folders()).isPresent()
                            : knowledge.section(value).isPresent();
                    if (!exists) {
                        problems.add(id + ": no source " + value);
                    }
                });
                expect.path("foldersRead").forEach(folder -> {
                    if (!Product.folders().contains(folder.asText())) {
                        problems.add(id + ": unknown folder " + folder.asText());
                    }
                });
                String routed = expect.path("product").asText("");
                if (!routed.isEmpty() && Product.find(routed).isEmpty()) {
                    problems.add(id + ": unknown expected product " + routed);
                }
            }
        }
        assertEquals(List.of(), problems);
    }
}

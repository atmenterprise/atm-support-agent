package uk.appsthatmatter.atm.agents.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;

/**
 * Checks the real knowledge/, skills/ and prompts/ on every build, so a bad docs commit fails CI
 * rather than a customer's turn.
 */
class KnowledgeFilesTest {

    @Test
    void theRealKnowledgeFilesLoad() {
        KnowledgeBase knowledge = KnowledgeBase.load(Path.of("knowledge"), Product.folders());
        for (String folder : Product.folders()) {
            assertTrue(knowledge.count(folder) > 0, folder + " has sections");
        }
        assertTrue(knowledge.section("langbraid/troubleshooting#run-ends-with-limitreached").isPresent());
    }

    @Test
    void theRealSkillsAndPromptsLoad() {
        SkillCatalog skills = SkillCatalog.load(Path.of("skills"), Product.folders());
        assertTrue(skills.find("collect-diagnostics", List.of("_shared")).isPresent());
        assertTrue(skills.find("provider-setup", List.of("langbraid")).isPresent());
        Refusals.load(Path.of("prompts/refusals.md"));
    }

    @Test
    void sectionsHaveStableIdsHeadingsAndSources() {
        KnowledgeBase knowledge = KnowledgeBase.load(TestSupport.resource("kb"), Product.folders());

        Section intro = knowledge.section("langbraid/troubleshooting").orElseThrow();
        assertEquals("Problems and fixes.", intro.text());

        Section build = knowledge.section(
                "langbraid/troubleshooting#agent-fails-to-build-does-not-support-them").orElseThrow();
        assertEquals("https://docs.example.test/langbraid/faq", build.source(), "own Source: line");
        assertFalse(build.text().contains("Source:"), "the Source: line is not part of the text");

        Section limit = knowledge.section("langbraid/troubleshooting#run-ends-with-limitreached").orElseThrow();
        assertEquals("https://docs.example.test/langbraid/errors", limit.source(), "the file's source");
        assertEquals(List.of("0.1.0", "0.1.1"), limit.versions());

        Section cost = knowledge.section(
                "langbraid/troubleshooting#run-ends-with-limitreached/cost-limits").orElseThrow();
        assertEquals("LangBraid errors and troubleshooting > Run ends with LimitReached > Cost limits",
                cost.headingPath());
        assertTrue(cost.text().contains("## not a heading"), "headings in code blocks stay text");
        assertEquals(2, knowledge.withSubsections(limit).size());
    }

    @Test
    void refusesAFileOutsideAProductFolder(@TempDir Path root) throws IOException {
        write(root.resolve("koonj/ok.md"), "---\ntitle: Ok\n---\n# Ok\n\n## A\n\nText.\n");
        write(root.resolve("acme/other.md"), "---\ntitle: Other\n---\n# Other\n\nText.\n");
        write(root.resolve("loose.md"), "---\ntitle: Loose\n---\n# Loose\n\nText.\n");
        KnowledgeException error = assertThrows(KnowledgeException.class,
                () -> KnowledgeBase.load(root, Product.folders()));
        assertEquals(2, error.problems().size(), error.getMessage());
    }

    @Test
    void refusesMissingFrontMatterEmptySectionsAndDuplicateIds(@TempDir Path root) throws IOException {
        write(root.resolve("koonj/no-front.md"), "# No front matter\n\n## A\n\nText.\n");
        write(root.resolve("koonj/no-title.md"), "---\nsource: https://x.test\n---\n# T\n\n## A\n\nText.\n");
        write(root.resolve("koonj/empty.md"), "---\ntitle: Empty\n---\n# Empty\n\n## Nothing here\n\n## B\n\nText.\n");
        write(root.resolve("koonj/dupe.md"), "---\ntitle: Dupe\n---\n# Dupe\n\n## Same\n\nOne.\n\n## Same\n\nTwo.\n");
        KnowledgeException error = assertThrows(KnowledgeException.class,
                () -> KnowledgeBase.load(root, Product.folders()));
        String message = error.getMessage();
        assertTrue(message.contains("no-front.md: no front matter"), message);
        assertTrue(message.contains("no-title.md: front matter has no title"), message);
        assertTrue(message.contains("\"Nothing here\" is empty"), message);
        assertTrue(message.contains("koonj/dupe#same: duplicate section id"), message);
    }

    @Test
    void refusesASkillWithoutADescription(@TempDir Path root) throws IOException {
        write(root.resolve("_shared/good/SKILL.md"), "---\nname: good\ndescription: Fine.\n---\n1. Step.\n");
        write(root.resolve("koonj/bad/SKILL.md"), "---\nname: bad\n---\n1. Step.\n");
        write(root.resolve("koonj/misnamed/SKILL.md"), "---\nname: other\ndescription: X.\n---\n1. Step.\n");
        Files.createDirectories(root.resolve("koonj/no-file"));
        KnowledgeException error = assertThrows(KnowledgeException.class,
                () -> SkillCatalog.load(root, Product.folders()));
        String message = error.getMessage();
        assertTrue(message.contains("bad: SKILL.md has no description"), message);
        assertTrue(message.contains("differs from its folder name"), message);
        assertTrue(message.contains("no-file: no SKILL.md"), message);
    }

    private static void write(Path path, String text) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }
}

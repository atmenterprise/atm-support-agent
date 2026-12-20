package uk.appsthatmatter.atm.agents.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;
import uk.appsthatmatter.atm.agents.skills.SkillTools;
import uk.appsthatmatter.langbraid.core.tool.Tool;
import uk.appsthatmatter.langbraid.core.tool.ToolOutput;

class SearchAndToolsTest {

    private final KnowledgeBase knowledge = KnowledgeBase.load(TestSupport.resource("kb"), Product.folders());
    private final KnowledgeTools tools = new KnowledgeTools(knowledge, new Bm25Search(knowledge));
    private final SkillTools skills = new SkillTools(
            SkillCatalog.load(TestSupport.resource("skills-ok"), Product.folders()));

    @Test
    void aPastedErrorFindsItsSectionFirst() {
        Bm25Search search = new Bm25Search(knowledge);
        List<DocsSearch.Hit> hits = search.search(
                "my archive keeps failing: \"checksum mismatch at part 14\"", Product.folders(), 6);
        assertEquals("koonj/errors#checksum-mismatch-on-upload", hits.getFirst().section().id());
    }

    @Test
    void theRealErrorSectionWinsForItsOwnMessage() {
        KnowledgeBase real = KnowledgeBase.load(Path.of("knowledge"), Product.folders());
        List<DocsSearch.Hit> hits = new Bm25Search(real).search(
                "Agent support has tools, but gemma3 does not support them", List.of("langbraid", "_shared"), 6);
        assertEquals("langbraid/troubleshooting#agent-fails-to-build-does-not-support-them",
                hits.getFirst().section().id());
    }

    @Test
    void searchSeesOnlyTheBotsFoldersAndRecordsWhatItReturns() throws Exception {
        Turn turn = turn("langbraid");
        String result = call(tools.searchDocs(turn), "{\"query\":\"checksum mismatch limit bugs\"}").content();
        assertFalse(result.contains("koonj/"), result);
        assertTrue(turn.ledger().contains("langbraid/troubleshooting#run-ends-with-limitreached"));
        assertTrue(turn.ledger().contains("_shared/help#where-to-report-bugs"));
        assertFalse(turn.ledger().contains("koonj/errors#checksum-mismatch-on-upload"));
    }

    @Test
    void theCompanyBotSearchesAndReadsOnlyTheSharedNotes() throws Exception {
        Turn turn = turn("apps-that-matter");
        String result = call(tools.searchDocs(turn), "{\"query\":\"checksum mismatch limit bugs\"}").content();
        assertTrue(result.contains("_shared/help#where-to-report-bugs"), result);
        assertFalse(result.contains("id=\"langbraid/") || result.contains("id=\"koonj/"), result);
        assertTrue(call(tools.readSection(turn),
                "{\"id\":\"langbraid/troubleshooting#run-ends-with-limitreached\"}").error());
        assertEquals(List.of("_shared"), Product.COMPANY.ownFolders());
        assertFalse(Product.folders().contains("apps-that-matter"), "it has no folder of its own");
    }

    @Test
    void relatedSearchSeesOnlyTheRelatedProduct() throws Exception {
        Turn koonj = turn("koonj");
        String fromKoonj = call(tools.searchRelatedDocs(koonj), "{\"query\":\"access denied checksum\"}").content();
        assertTrue(fromKoonj.contains("storage-connectors/s3#access-denied"), fromKoonj);
        assertFalse(fromKoonj.contains("koonj/errors"), fromKoonj);

        Turn connectors = turn("storage-connectors");
        String fromConnectors = call(tools.searchRelatedDocs(connectors), "{\"query\":\"checksum access\"}").content();
        assertTrue(fromConnectors.contains("koonj/errors#checksum-mismatch-on-upload"), fromConnectors);
        assertFalse(fromConnectors.contains("storage-connectors/"), fromConnectors);
    }

    @Test
    void readSectionRefusesOtherProductsAndPaths() throws Exception {
        Turn turn = turn("langbraid");
        Tool read = tools.readSection(turn);

        ToolOutput own = call(read, "{\"id\":\"langbraid/troubleshooting#run-ends-with-limitreached\"}");
        assertFalse(own.error());
        assertTrue(own.content().contains("Cost limits"), "subsections are included");
        assertTrue(turn.ledger().contains("langbraid/troubleshooting#run-ends-with-limitreached/cost-limits"));

        assertTrue(call(read, "{\"id\":\"koonj/errors#checksum-mismatch-on-upload\"}").error());
        assertTrue(call(read, "{\"id\":\"../../pom\"}").error());
        assertTrue(call(read, "{\"id\":\"langbraid/../koonj/errors\"}").error());
        assertFalse(turn.ledger().contains("koonj/errors#checksum-mismatch-on-upload"));

        Turn koonj = turn("koonj");
        assertFalse(call(tools.readSection(koonj), "{\"id\":\"storage-connectors/s3#access-denied\"}").error(),
                "Koonj may read its related product");
    }

    @Test
    void skillsAreScopedToTheBotsProduct() throws Exception {
        Turn turn = turn("langbraid");
        ToolOutput loaded = call(skills.loadSkill(turn), "{\"name\":\"provider-setup\"}");
        assertTrue(loaded.content().contains("Ask which provider"), loaded.content());
        assertTrue(loaded.content().contains("reference.md"));
        assertTrue(turn.ledger().contains("skill:provider-setup"));
        assertFalse(call(skills.loadSkill(turn), "{\"name\":\"write-ticket-draft\"}").error(), "shared");

        assertTrue(call(skills.loadSkill(turn), "{\"name\":\"checksum-mismatch\"}").error(), "Koonj's");
        assertTrue(call(skills.loadSkill(turn), "{\"name\":\"../koonj/checksum-mismatch\"}").error());
        assertFalse(turn.ledger().contains("skill:checksum-mismatch"));

        Tool file = skills.readSkillFile(turn);
        assertTrue(call(file, "{\"name\":\"provider-setup\",\"file\":\"reference.md\"}").content()
                .contains("Provider checklist"));
        assertTrue(call(file, "{\"name\":\"provider-setup\",\"file\":\"../../../pom.xml\"}").error());
        assertTrue(call(file, "{\"name\":\"provider-setup\",\"file\":\"SKILL.md\"}").error());
    }

    @Test
    void theCatalogueListsOnlyTheBotsSkills() {
        SkillCatalog catalog = SkillCatalog.load(TestSupport.resource("skills-ok"), Product.folders());
        String catalogue = catalog.catalogue(Product.get("langbraid").ownFolders());
        assertTrue(catalogue.contains("- provider-setup: Diagnose a provider that fails."));
        assertTrue(catalogue.contains("- write-ticket-draft: Complete the ticket draft."));
        assertFalse(catalogue.contains("checksum-mismatch"));
    }

    static Turn turn(String product) {
        return new Turn(Product.get(product), new GuardrailEvents());
    }

    static ToolOutput call(Tool tool, String json) throws Exception {
        return tool.call(json, null);
    }
}

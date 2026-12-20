package uk.appsthatmatter.atm.agents.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static uk.appsthatmatter.atm.agents.TestSupport.answer;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.langbraid.test.ScriptedModel;

class InlineDocsTest {

    static final String BUILD = "langbraid/troubleshooting#agent-fails-to-build-does-not-support-them";

    @Test
    void anInlinedSectionCanBeCitedWithoutSearching() {
        ScriptedModel model = ScriptedModel.of(answer("ANSWER", "Choose a model that supports tools."
                + " See https://docs.example.test/langbraid/faq.", List.of(BUILD)));
        Assembly assembly = Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(model),
                Assembly.Infrastructure.local(), List.of("langbraid"));

        var result = assembly.service().answer(TestSupport.request("langbraid", "Agent won't build"));

        assertEquals(Outcome.ANSWERED, result.outcome(), result.response().reply());
        String instructions = model.requests().getFirst().messages().toString()
                + model.requests().getFirst().instructions();
        assertTrue(instructions.contains("<section id=\"" + BUILD + "\""), "the docs are in the prompt");
    }

    @Test
    void everyProductsDocumentationFitsTheInlineLimit() {
        KnowledgeBase knowledge = KnowledgeBase.load(Path.of("knowledge"), Product.folders());
        for (Product product : Product.ALL) {
            int tokens = InlineDocs.tokens(knowledge.sectionsIn(product.ownFolders()));
            System.out.println(product.id() + " with _shared: about " + tokens + " tokens");
            assertTrue(tokens <= InlineDocs.MAX_TOKENS, product.id() + ": " + tokens);
        }
        InlineDocs.of(knowledge, Set.of("koonj", "langbraid", "openmarkdown", "storage-connectors"));
    }
}

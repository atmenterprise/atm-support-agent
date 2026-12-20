package uk.appsthatmatter.atm.agents.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.langbraid.test.ScriptedModel;

/**
 * Keeps the README's drawing of the graph current (step 3.6). Run during every build: locally it
 * rewrites the README when the graph has changed; in CI a stale README fails the build.
 */
class GraphDrawingTest {

    static final String START = "<!-- graph:start (written by GraphDrawingTest) -->";
    static final String END = "<!-- graph:end -->";

    @Test
    void readmeShowsTheCurrentGraph() throws Exception {
        List<String> all = Product.ALL.stream().map(Product::id).toList();
        Assembly assembly = Assembly.create(Path.of("knowledge"), Path.of("skills"), Path.of("prompts"),
                all, TestSupport.models(ScriptedModel.of(), ScriptedModel.of()));
        Map<String, Turn> turns = new LinkedHashMap<>();
        all.forEach(id -> turns.put(id, new Turn(Product.get(id), assembly.events())));
        String drawing = START + "\n```mermaid\n" + assembly.graph().build(turns, 0).toMermaid().strip()
                + "\n```\n" + END;

        Path readme = Path.of("README.md");
        String text = Files.readString(readme);
        int from = text.indexOf(START);
        int to = text.indexOf(END);
        assertTrue(from >= 0 && to > from, "README.md needs the graph markers");
        String current = text.substring(from, to + END.length());
        if (current.equals(drawing)) {
            return;
        }
        if (System.getenv("CI") != null) {
            assertEquals(drawing, current, "The graph changed: run mvn test locally and commit README.md");
        }
        Files.writeString(readme, text.substring(0, from) + drawing + text.substring(to + END.length()));
    }
}

package uk.appsthatmatter.atm.agents.guardrails;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.knowledge.Bm25Search;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeBase;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeTools;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;
import uk.appsthatmatter.atm.agents.skills.SkillTools;
import uk.appsthatmatter.langbraid.core.message.Part;
import uk.appsthatmatter.langbraid.core.model.ChatRequest;
import uk.appsthatmatter.langbraid.core.model.ModelException;
import uk.appsthatmatter.langbraid.core.tool.Tool;
import uk.appsthatmatter.langbraid.core.tool.ToolEffect;
import uk.appsthatmatter.langbraid.core.tool.ToolOutput;
import uk.appsthatmatter.langbraid.core.tool.ToolSpec;

class ToolAllowListTest {

    private final KnowledgeBase knowledge = KnowledgeBase.load(TestSupport.resource("kb"), Product.folders());
    private final ToolAllowList allowList = new ToolAllowList(
            new KnowledgeTools(knowledge, new Bm25Search(knowledge)),
            new SkillTools(SkillCatalog.load(TestSupport.resource("skills-ok"), Product.folders())),
            new uk.appsthatmatter.atm.agents.attachments.AttachmentTools(
                    uk.appsthatmatter.atm.agents.attachments.AttachmentSource.none(),
                    uk.appsthatmatter.atm.agents.attachments.ScreenshotReader.none()));

    /** The table in docs/plan-agent-bot.md, Guardrails §2. */
    @Test
    void eachBotGetsExactlyItsTools() {
        List<String> base = List.of("search_docs", "read_section", "load_skill", "read_skill_file",
                "read_attachment");
        List<String> withRelated = List.of("search_docs", "read_section", "search_related_docs",
                "load_skill", "read_skill_file", "read_attachment");
        assertEquals(withRelated, names("koonj"));
        assertEquals(withRelated, names("storage-connectors"));
        assertEquals(base, names("langbraid"));
        assertEquals(base, names("openmarkdown"));
    }

    @Test
    void everyToolIsReadOnly() {
        for (Product product : Product.ALL) {
            for (Tool tool : allowList.toolsFor(new Turn(product, new GuardrailEvents()))) {
                assertEquals(ToolEffect.READ_ONLY, tool.spec().effect(), tool.spec().name());
            }
        }
    }

    @Test
    void refusesAToolOutsideTheList() throws Exception {
        GuardrailEvents events = new GuardrailEvents();
        Turn turn = new Turn(Product.get("langbraid"), events);
        AtomicInteger ran = new AtomicInteger();
        for (String name : List.of("web_search", "fetch_url", "search_related_docs", "run_code")) {
            ToolOutput output = allowList.enforce(turn).intercept(
                    new Part.ToolCall("c1", name, "{}", null), null, call -> {
                        ran.incrementAndGet();
                        return ToolOutput.of("ran");
                    });
            assertTrue(output.error(), name);
        }
        assertEquals(0, ran.get());
        assertEquals(4, events.count("langbraid", GuardrailEvents.Reason.BLOCKED_TOOL));
    }

    @Test
    void capsEachKindOfToolPerTurn() throws Exception {
        GuardrailEvents events = new GuardrailEvents();
        Turn turn = new Turn(Product.get("koonj"), events);
        var enforce = allowList.enforce(turn);
        int ran = 0;
        for (int i = 0; i < 10; i++) {
            String tool = i % 2 == 0 ? "search_docs" : "search_related_docs";
            ToolOutput output = enforce.intercept(new Part.ToolCall("c" + i, tool, "{}", null), null,
                    call -> ToolOutput.of("ran"));
            if (output.content().equals("ran")) {
                ran++;
            } else {
                assertEquals(ToolAllowList.LIMIT_REACHED, output.content());
            }
        }
        assertEquals(8, ran, "8 searches of either kind");
        assertEquals(2, events.count("koonj", GuardrailEvents.Reason.TOOL_LIMIT));
        assertEquals("ran", enforce.intercept(new Part.ToolCall("r", "read_section", "{}", null), null,
                call -> ToolOutput.of("ran")).content(), "reads have their own cap");
    }

    @Test
    void refusesARequestOfferingOtherTools() throws Exception {
        GuardrailEvents events = new GuardrailEvents();
        Turn turn = new Turn(Product.get("langbraid"), events);
        List<ToolSpec> own = allowList.toolsFor(turn).stream().map(Tool::spec).toList();
        var check = allowList.checkRequest(turn);

        assertEquals("ok", check.intercept(request(own), null, request -> null) == null ? "ok" : "no");

        var withOutputTool = new java.util.ArrayList<>(own);
        withOutputTool.add(spec("submit_answer", ToolEffect.READ_ONLY));
        check.intercept(request(withOutputTool), null, request -> null);

        var extra = new java.util.ArrayList<>(own);
        extra.add(spec("google_search", ToolEffect.READ_ONLY));
        assertThrows(ModelException.class, () -> check.intercept(request(extra), null, request -> null));

        var missing = own.subList(0, 2);
        assertThrows(ModelException.class, () -> check.intercept(request(missing), null, request -> null));

        var sideEffect = new java.util.ArrayList<>(own.subList(1, own.size()));
        sideEffect.add(spec("search_docs", ToolEffect.SIDE_EFFECT));
        assertThrows(ModelException.class, () -> check.intercept(request(sideEffect), null, request -> null));

        assertEquals(3, events.count("langbraid", GuardrailEvents.Reason.BLOCKED_REQUEST));
        assertFalse(events.snapshot().isEmpty());
    }

    private List<String> names(String product) {
        return allowList.toolsFor(new Turn(Product.get(product), new GuardrailEvents())).stream()
                .map(tool -> tool.spec().name())
                .toList();
    }

    private static ChatRequest request(List<ToolSpec> tools) {
        return new ChatRequest("instructions", List.of(), tools, null, 1000);
    }

    private static ToolSpec spec(String name, ToolEffect effect) {
        return new ToolSpec(name, "d", "{\"type\":\"object\"}", effect);
    }
}

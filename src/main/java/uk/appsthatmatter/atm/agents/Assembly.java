package uk.appsthatmatter.atm.agents;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import uk.appsthatmatter.atm.agents.bots.BotFactory;
import uk.appsthatmatter.atm.agents.bots.BotPrompts;
import uk.appsthatmatter.atm.agents.bots.Models;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.graph.AssistGraph;
import uk.appsthatmatter.atm.agents.graph.AssistService;
import uk.appsthatmatter.atm.agents.guardrails.AnswerCheck;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.atm.agents.guardrails.ToolAllowList;
import uk.appsthatmatter.atm.agents.knowledge.Bm25Search;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeBase;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeTools;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;
import uk.appsthatmatter.atm.agents.skills.SkillTools;

/** Reads the files, checks them, and wires the service. Fails fast on any problem. */
public record Assembly(
        KnowledgeBase knowledge,
        SkillCatalog skills,
        Refusals refusals,
        GuardrailEvents events,
        ToolAllowList allowList,
        BotFactory bots,
        AssistGraph graph,
        AssistService service) {

    public static Assembly create(
            Path knowledgeDir, Path skillsDir, Path promptsDir, List<String> enabled, Models models) {
        KnowledgeBase knowledge = KnowledgeBase.load(knowledgeDir, Product.folders());
        SkillCatalog skills = SkillCatalog.load(skillsDir, Product.folders());
        Refusals refusals = Refusals.load(promptsDir.resolve("refusals.md"));
        GuardrailEvents events = new GuardrailEvents();
        ToolAllowList allowList = new ToolAllowList(
                new KnowledgeTools(knowledge, new Bm25Search(knowledge)), new SkillTools(skills));
        BotFactory bots = new BotFactory(models, BotPrompts.load(promptsDir, enabled), skills, allowList);
        bots.checkModels();
        AnswerCheck check = new AnswerCheck(knowledge, skills, refusals);
        AssistGraph graph = new AssistGraph(bots, check, refusals, events, enabled);
        AssistService service = new AssistService(graph, check, refusals, events,
                new LinkedHashSet<>(enabled));
        return new Assembly(knowledge, skills, refusals, events, allowList, bots, graph, service);
    }
}

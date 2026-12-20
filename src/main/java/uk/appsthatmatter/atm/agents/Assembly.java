package uk.appsthatmatter.atm.agents;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.attachments.AttachmentSource;
import uk.appsthatmatter.atm.agents.attachments.AttachmentTools;
import uk.appsthatmatter.atm.agents.attachments.ScreenshotReader;
import uk.appsthatmatter.atm.agents.bots.BotFactory;
import uk.appsthatmatter.atm.agents.bots.BotPrompts;
import uk.appsthatmatter.atm.agents.bots.Models;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.bots.Triage;
import uk.appsthatmatter.atm.agents.graph.AssistGraph;
import uk.appsthatmatter.atm.agents.graph.AssistService;
import uk.appsthatmatter.atm.agents.guardrails.AnswerCheck;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.atm.agents.guardrails.ToolAllowList;
import uk.appsthatmatter.atm.agents.knowledge.Bm25Search;
import uk.appsthatmatter.atm.agents.knowledge.InlineDocs;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeBase;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeTools;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;
import uk.appsthatmatter.atm.agents.skills.SkillTools;
import uk.appsthatmatter.atm.agents.ops.RunRetention;
import uk.appsthatmatter.atm.agents.ops.Telemetry;
import uk.appsthatmatter.langbraid.core.journal.InMemoryRunStore;
import uk.appsthatmatter.langbraid.core.journal.RunStore;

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

    /**
     * Where runs are kept and reported.
     *
     * @param retention deletes old runs, when they are kept in PostgreSQL
     */
    public record Infrastructure(RunStore store, Telemetry telemetry, Optional<RunRetention> retention,
            AttachmentSource attachments, ScreenshotReader screenshots) {

        public Infrastructure(RunStore store, Telemetry telemetry, Optional<RunRetention> retention) {
            this(store, telemetry, retention, AttachmentSource.none(), ScreenshotReader.none());
        }

        /**
         * One in-memory store (the latest 1,000 runs), no telemetry and no attachments: local runs
         * and tests.
         */
        public static Infrastructure local() {
            return new Infrastructure(new InMemoryRunStore(), Telemetry.none(), Optional.empty());
        }

        public Infrastructure withAttachments(AttachmentSource source, ScreenshotReader reader) {
            return new Infrastructure(store, telemetry, retention, source, reader);
        }
    }

    public static Assembly create(
            Path knowledgeDir, Path skillsDir, Path promptsDir, List<String> enabled, Models models) {
        return create(knowledgeDir, skillsDir, promptsDir, enabled, models, Infrastructure.local());
    }

    public static Assembly create(Path knowledgeDir, Path skillsDir, Path promptsDir,
            List<String> enabled, Models models, Infrastructure infrastructure) {
        return create(knowledgeDir, skillsDir, promptsDir, enabled, models, infrastructure, List.of());
    }

    /** @param inlineDocs products whose documentation goes in the bot's instructions (INLINE_DOCS) */
    public static Assembly create(Path knowledgeDir, Path skillsDir, Path promptsDir,
            List<String> enabled, Models models, Infrastructure infrastructure, List<String> inlineDocs) {
        KnowledgeBase knowledge = KnowledgeBase.load(knowledgeDir, Product.folders());
        SkillCatalog skills = SkillCatalog.load(skillsDir, Product.folders());
        Refusals refusals = Refusals.load(promptsDir.resolve("refusals.md"));
        Telemetry telemetry = infrastructure.telemetry();
        GuardrailEvents events = new GuardrailEvents(telemetry::guardrail);
        ToolAllowList allowList = new ToolAllowList(
                new KnowledgeTools(knowledge, new Bm25Search(knowledge)), new SkillTools(skills),
                new AttachmentTools(infrastructure.attachments(), infrastructure.screenshots()));
        BotFactory bots = new BotFactory(models, BotPrompts.load(promptsDir, enabled), skills, allowList,
                InlineDocs.of(knowledge, new LinkedHashSet<>(inlineDocs)));
        bots.checkModels();
        AnswerCheck check = new AnswerCheck(knowledge, skills, refusals);
        Optional<Triage> triage = models.triage().map(model ->
                new Triage(model, promptsDir.resolve("triage.md"), models, events));
        AssistGraph graph = new AssistGraph(bots, check, refusals, events, enabled,
                infrastructure.store(), telemetry.observer(), triage);
        AssistService service = new AssistService(graph, check, refusals, events,
                new LinkedHashSet<>(enabled), telemetry, infrastructure.retention());
        return new Assembly(knowledge, skills, refusals, events, allowList, bots, graph, service);
    }
}

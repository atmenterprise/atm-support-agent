package uk.appsthatmatter.atm.agents.bots;

import java.time.Duration;
import uk.appsthatmatter.atm.agents.guardrails.ToolAllowList;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.atm.agents.knowledge.InlineDocs;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;
import uk.appsthatmatter.langbraid.core.agent.Agent;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.ModelInfo;
import uk.appsthatmatter.langbraid.core.run.Limits;

/** Builds every product bot the same way, from its prompt, skills and allow-listed tools. */
public final class BotFactory {

    private final Models models;
    private final BotPrompts prompts;
    private final SkillCatalog skills;
    private final ToolAllowList allowList;
    private final InlineDocs inline;

    public BotFactory(Models models, BotPrompts prompts, SkillCatalog skills, ToolAllowList allowList) {
        this(models, prompts, skills, allowList, InlineDocs.none());
    }

    /** @param inline the products whose documentation goes in the instructions */
    public BotFactory(Models models, BotPrompts prompts, SkillCatalog skills, ToolAllowList allowList,
            InlineDocs inline) {
        this.models = models;
        this.prompts = prompts;
        this.skills = skills;
        this.allowList = allowList;
        this.inline = inline;
    }

    /** Fails if a configured model can't call tools. Run once at start-up. */
    public void checkModels() {
        for (ChatModel model : models.all()) {
            if (!model.info().supports(ModelInfo.Capability.TOOLS)) {
                throw new IllegalStateException("Model " + model.info().model()
                        + " doesn't support tools, which every product bot needs");
            }
        }
    }

    /** The skill each escalation level follows: 1 after one "Still stuck", 2 after two. */
    public static final java.util.Map<Integer, String> ESCALATION_SKILLS =
            java.util.Map.of(1, "collect-diagnostics", 2, "write-ticket-draft");

    /**
     * What a bot is told at an escalation level, with the level's skill in full: loaded for it,
     * so it doesn't depend on the bot choosing to load it. The skill counts as read. "" at level 0.
     */
    public String escalationNote(Product product, int escalation, Turn turn) {
        if (escalation <= 0) {
            return "";
        }
        String name = ESCALATION_SKILLS.get(Math.min(2, escalation));
        StringBuilder out = new StringBuilder("\n\n<escalation level=\"").append(escalation).append("\">\n");
        if (escalation == 1) {
            out.append("The customer said they're still stuck after your earlier answer. Don't repeat it."
                    + " Search again with other words, read whole sections, read their attachments,"
                    + " and ask for the one or two details that would settle it.");
        } else {
            out.append("The customer is still stuck after two attempts, so the team will take over."
                    + " Complete the ticket draft now: a summary, and a description with what"
                    + " happens, what they expected, what they and you already tried, versions and"
                    + " environment. Then offer to create the ticket with a quick reply whose action"
                    + " is `create`. You may still add a last suggestion if you found one.");
        }
        skills.find(name, product.ownFolders()).ifPresent(skill -> {
            turn.ledger().skill(skill.name());
            out.append("\nFollow this skill, already loaded for you (cite it as skill:")
                    .append(skill.name()).append("):\n<skill name=\"").append(skill.name())
                    .append("\">\n").append(skill.body().strip()).append("\n</skill>");
        });
        return out.append("\n</escalation>").toString();
    }

    /** A bot for one turn. Its tools record what they return in the turn's ledger. */
    public Agent<BotAnswer> bot(Product product, int escalation, Turn turn) {
        boolean escalated = escalation > 0;
        inline.ids(product).forEach(turn.ledger()::section);
        return Agent.builder(product.id() + "-support")
                .model(models.bot(escalation))
                .instructions(prompts.forBot(product) + skills.catalogue(product.ownFolders())
                        + inline.render(product))
                .tools(allowList.toolsFor(turn))
                .interceptTools(allowList.enforce(turn))
                .interceptModel(allowList.checkRequest(turn))
                .output(BotAnswer.class)
                .maxOutputRepairs(2)
                .prices(models.prices())
                .limits(Limits.defaults()
                        .withMaxModelCalls(escalated ? 10 : 6)
                        .withMaxCost(escalated ? "0.50" : "0.10")
                        .withMaxDuration(Duration.ofSeconds(40)))
                .build();
    }
}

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

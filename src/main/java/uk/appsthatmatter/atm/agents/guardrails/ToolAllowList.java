package uk.appsthatmatter.atm.agents.guardrails;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import uk.appsthatmatter.atm.agents.attachments.AttachmentTools;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeTools;
import uk.appsthatmatter.atm.agents.skills.SkillTools;
import uk.appsthatmatter.langbraid.core.interceptor.ModelInterceptor;
import uk.appsthatmatter.langbraid.core.interceptor.ToolInterceptor;
import uk.appsthatmatter.langbraid.core.model.ModelException;
import uk.appsthatmatter.langbraid.core.prompt.Prompts;
import uk.appsthatmatter.langbraid.core.tool.Tool;
import uk.appsthatmatter.langbraid.core.tool.ToolEffect;
import uk.appsthatmatter.langbraid.core.tool.ToolOutput;
import uk.appsthatmatter.langbraid.core.tool.ToolSpec;

/**
 * The only place bots get tools. Every tool is read-only and scoped to the bot's product.
 *
 * <p>The list is enforced twice besides: {@link #enforce} refuses any other tool name when the
 * model calls it, and {@link #checkRequest} refuses a model request that offers any other tool,
 * before it reaches Gemini. Neither depends on the prompt.
 */
public final class ToolAllowList {

    /** Tools every product bot gets. */
    static final List<String> BASE = List.of(
            KnowledgeTools.SEARCH_DOCS,
            KnowledgeTools.READ_SECTION,
            SkillTools.LOAD_SKILL,
            SkillTools.READ_SKILL_FILE,
            AttachmentTools.READ_ATTACHMENT);

    /** The most calls of each kind in one turn, across every bot visit. */
    static final Map<String, Integer> CAPS = Map.of("search", 8, "read", 6, "skill", 3,
            "attachment", 3);

    static final String LIMIT_REACHED = "Limit reached for this kind of tool in this turn."
            + " Answer from what you have already read, or offer to create a ticket.";

    private final KnowledgeTools knowledge;
    private final SkillTools skills;
    private final AttachmentTools attachments;

    public ToolAllowList(KnowledgeTools knowledge, SkillTools skills, AttachmentTools attachments) {
        this.knowledge = knowledge;
        this.skills = skills;
        this.attachments = attachments;
    }

    /** The tool names a product's bot gets, in a fixed order. */
    public static List<String> namesFor(Product product) {
        List<String> names = new ArrayList<>(BASE);
        if (product.hasRelated()) {
            names.add(2, KnowledgeTools.SEARCH_RELATED_DOCS);
        }
        return List.copyOf(names);
    }

    /** Builds the bot's tools, bound to this turn. */
    public List<Tool> toolsFor(Turn turn) {
        List<Tool> tools = new ArrayList<>();
        for (String name : namesFor(turn.product())) {
            tools.add(switch (name) {
                case KnowledgeTools.SEARCH_DOCS -> knowledge.searchDocs(turn);
                case KnowledgeTools.SEARCH_RELATED_DOCS -> knowledge.searchRelatedDocs(turn);
                case KnowledgeTools.READ_SECTION -> knowledge.readSection(turn);
                case SkillTools.LOAD_SKILL -> skills.loadSkill(turn);
                case SkillTools.READ_SKILL_FILE -> skills.readSkillFile(turn);
                case AttachmentTools.READ_ATTACHMENT -> attachments.readAttachment(turn);
                default -> throw new IllegalStateException("No tool " + name);
            });
        }
        for (Tool tool : tools) {
            if (tool.spec().effect() != ToolEffect.READ_ONLY) {
                throw new IllegalStateException(tool.spec().name() + " is not read-only");
            }
        }
        return List.copyOf(tools);
    }

    /** Refuses tools outside the list, and applies the per-turn caps. */
    public ToolInterceptor enforce(Turn turn) {
        Set<String> allowed = Set.copyOf(namesFor(turn.product()));
        String product = turn.product().id();
        return (call, context, next) -> {
            if (!allowed.contains(call.name())) {
                turn.events().record(product, Reason.BLOCKED_TOOL, call.name());
                return ToolOutput.error("There is no tool " + call.name() + ". Use only the tools"
                        + " you were given.");
            }
            String kind = kind(call.name());
            if (turn.count(kind) > CAPS.get(kind)) {
                turn.events().record(product, Reason.TOOL_LIMIT, kind);
                return ToolOutput.of(LIMIT_REACHED);
            }
            return next.proceed(call);
        };
    }

    /**
     * Refuses any model request whose tools differ from the allow-list. LangBraid's own
     * {@code submit_answer} tool, used for typed answers on models without structured output, is
     * the only addition allowed.
     */
    public ModelInterceptor checkRequest(Turn turn) {
        Set<String> allowed = new TreeSet<>(namesFor(turn.product()));
        String output = Prompts.DEFAULTS.outputToolName();
        String product = turn.product().id();
        return (request, context, next) -> {
            Set<String> offered = new TreeSet<>();
            for (ToolSpec spec : request.tools()) {
                offered.add(spec.name());
            }
            offered.remove(output);
            boolean readOnly = request.tools().stream()
                    .allMatch(spec -> spec.effect() == ToolEffect.READ_ONLY);
            if (!offered.equals(allowed) || !readOnly) {
                turn.events().record(product, Reason.BLOCKED_REQUEST, String.join(",", offered));
                throw new ModelException("Refused a model request that offers tools outside the"
                        + " allow-list: " + offered, false, null);
            }
            return next.proceed(request);
        };
    }

    static String kind(String tool) {
        return switch (tool) {
            case KnowledgeTools.SEARCH_DOCS, KnowledgeTools.SEARCH_RELATED_DOCS -> "search";
            case SkillTools.LOAD_SKILL -> "skill";
            case AttachmentTools.READ_ATTACHMENT -> "attachment";
            default -> "read";
        };
    }
}

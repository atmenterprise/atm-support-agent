package uk.appsthatmatter.atm.agents.skills;

import java.util.List;
import uk.appsthatmatter.atm.agents.guardrails.Progress;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.langbraid.core.schema.Description;
import uk.appsthatmatter.langbraid.core.tool.Tool;
import uk.appsthatmatter.langbraid.core.tool.ToolEffect;
import uk.appsthatmatter.langbraid.core.tool.ToolOutput;
import uk.appsthatmatter.langbraid.core.tool.Tools;

/**
 * {@code load_skill} and {@code read_skill_file}, until LangBraid 0.1.2 brings its own. Both are
 * read-only and see only the bot's product skills and the shared ones. A loaded skill is a tool
 * call, so the run record shows which procedure the bot followed.
 */
public final class SkillTools {

    public static final String LOAD_SKILL = "load_skill";
    public static final String READ_SKILL_FILE = "read_skill_file";

    private final SkillCatalog catalog;

    public SkillTools(SkillCatalog catalog) {
        this.catalog = catalog;
    }

    public record SkillName(@Description("The skill's name, from the list of skills") String name) {}

    public record SkillFile(
            @Description("The skill's name") String name,
            @Description("A reference file the skill names, such as reference.md") String file) {}

    public Tool loadSkill(Turn turn) {
        List<String> folders = turn.product().ownFolders();
        return Tools.of(LOAD_SKILL,
                "Load a skill's step-by-step instructions by name, then follow them.",
                SkillName.class, ToolEffect.READ_ONLY, (input, context) -> {
                    var skill = catalog.find(input.name(), folders);
                    if (skill.isEmpty()) {
                        return ToolOutput.error("There is no skill " + input.name()
                                + ". Use a name from the list of skills.");
                    }
                    turn.ledger().skill(skill.get().name());
                    turn.progress().step(Progress.Kind.SKILL,
                            "Following the “" + skill.get().name().replace('-', ' ') + "” steps");
                    StringBuilder out = new StringBuilder("<skill name=\"")
                            .append(skill.get().name()).append("\">\n")
                            .append(skill.get().body()).append("\n</skill>");
                    if (!skill.get().files().isEmpty()) {
                        out.append("\n\nReference files (read with read_skill_file): ")
                                .append(String.join(", ", skill.get().files().keySet()));
                    }
                    return out.toString();
                });
    }

    public Tool readSkillFile(Turn turn) {
        List<String> folders = turn.product().ownFolders();
        return Tools.of(READ_SKILL_FILE,
                "Read one of a skill's reference files.",
                SkillFile.class, ToolEffect.READ_ONLY, (input, context) -> {
                    var skill = catalog.find(input.name(), folders);
                    String text = skill.map(found -> found.files().get(input.file())).orElse(null);
                    if (text == null) {
                        return ToolOutput.error("There is no file " + input.file() + " in skill "
                                + input.name() + ".");
                    }
                    turn.ledger().skill(skill.get().name());
                    return text;
                });
    }
}

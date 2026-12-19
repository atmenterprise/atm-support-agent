package uk.appsthatmatter.atm.agents.contract;

import java.util.Optional;
import uk.appsthatmatter.langbraid.core.schema.Description;

/** A button under the reply. Tapping it applies {@code set}, then sends {@code label}. */
public record QuickReply(
        @Description("The button text, up to 60 characters")
        String label,
        @Description("\"resolve\" ends the conversation as solved; \"create\" opens the draft to create the ticket")
        Optional<String> action,
        @Description("Draft fields to set when the button is tapped")
        Optional<DraftPatch> set) {

    public static final String RESOLVE = "resolve";
    public static final String CREATE = "create";

    public QuickReply {
        label = label == null ? "" : label;
        action = action == null ? Optional.empty() : action;
        set = set == null ? Optional.empty() : set;
    }

    public static QuickReply of(String label) {
        return new QuickReply(label, Optional.empty(), Optional.empty());
    }

    public static QuickReply action(String label, String action) {
        return new QuickReply(label, Optional.of(action), Optional.empty());
    }

    public static QuickReply setting(String label, DraftPatch set) {
        return new QuickReply(label, Optional.empty(), Optional.of(set));
    }
}

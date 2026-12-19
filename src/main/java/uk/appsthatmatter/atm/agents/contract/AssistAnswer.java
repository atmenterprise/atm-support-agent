package uk.appsthatmatter.atm.agents.contract;

import java.util.List;

/** The v1 answer, after every check. It serialises straight back to the portal. */
public record AssistAnswer(
        String reply,
        DraftPatch draft,
        List<String> suggestions,
        List<QuickReply> quickReplies) {

    public AssistAnswer {
        reply = reply == null ? "" : reply;
        draft = draft == null ? DraftPatch.EMPTY : draft;
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
        quickReplies = quickReplies == null ? List.of() : List.copyOf(quickReplies);
    }
}

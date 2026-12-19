package uk.appsthatmatter.atm.agents.contract;

import java.util.List;

/** What {@code POST /v1/assist} returns: the v1 answer plus the LangBraid run id. */
public record AssistResponse(
        String reply,
        DraftPatch draft,
        List<String> suggestions,
        List<QuickReply> quickReplies,
        String runId) {

    public static AssistResponse of(AssistAnswer answer, String runId) {
        return new AssistResponse(answer.reply(), answer.draft(), answer.suggestions(),
                answer.quickReplies(), runId);
    }
}

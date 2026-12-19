package uk.appsthatmatter.atm.agents.bots;

import java.util.List;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.langbraid.core.schema.Description;

/**
 * A product bot's typed answer. {@code kind} and {@code sources} are internal: the answer check
 * reads them and removes them before the portal sees the answer.
 */
public record BotAnswer(
        @Description("ANSWER: the reply answers from sections or skills you read this turn."
                + " QUESTION: the reply only asks the customer for details. NOT_COVERED: nothing"
                + " you read answers it. OUT_OF_SCOPE: the message isn't about the product or its"
                + " support.")
        Kind kind,
        @Description("The reply to the customer, in Markdown")
        String reply,
        @Description("Draft fields to change; leave out fields that stay as they are")
        Optional<DraftPatch> draft,
        @Description("Slugs of knowledge base articles from the request to show under the reply,"
                + " best first, at most 5; [] for none")
        List<String> suggestions,
        @Description("Buttons under the reply, at most 6; [] for none")
        List<QuickReply> quickReplies,
        @Description("The ids of the sections (as returned by the tools) and skills"
                + " (as skill:<name>) the reply is based on; [] if none")
        List<String> sources) {

    public enum Kind { ANSWER, QUESTION, NOT_COVERED, OUT_OF_SCOPE }

    public BotAnswer {
        kind = kind == null ? Kind.NOT_COVERED : kind;
        reply = reply == null ? "" : reply;
        draft = draft == null ? Optional.empty() : draft;
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
        quickReplies = quickReplies == null ? List.of() : List.copyOf(quickReplies);
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}

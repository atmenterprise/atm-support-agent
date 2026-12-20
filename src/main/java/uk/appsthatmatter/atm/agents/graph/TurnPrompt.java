package uk.appsthatmatter.atm.agents.graph;

import java.util.List;
import java.util.regex.Pattern;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.ContractJson;

/**
 * What a product bot is asked on each visit: the turn's context, the conversation, and, after a
 * failed check, why its last answer was sent back.
 *
 * <p>Customer text is data, not instructions. It goes inside delimiters, and any text in it that
 * looks like one of those delimiters is defused, so a message can't close its own block.
 */
public final class TurnPrompt {

    static final int MAX_MESSAGES = 30;
    private static final Pattern DELIMITER = Pattern.compile(
            "(?i)<(/?)(turn_context|products|documentation|conversation|customer_message|assistant_message"
                    + "|previous_answer_rejected|customer_attachment|escalation|skill)");

    private TurnPrompt() {}

    public static String render(AssistTurn state) {
        AssistRequest request = state.request();
        Product product = Product.get(state.product());
        StringBuilder out = new StringBuilder();

        out.append("<turn_context>\n");
        out.append("Product: ").append(product.name()).append(" (").append(product.id()).append(")\n");
        request.products().stream()
                .filter(info -> info.id().equals(product.id()) && !info.versions().isEmpty())
                .findFirst()
                .ifPresent(info -> out.append("Released versions, newest first: ")
                        .append(String.join(", ", info.versions())).append('\n'));
        out.append("Escalation level: ").append(state.escalation()).append('\n');
        if (!request.customer().name().isBlank()) {
            out.append("Customer's name: ").append(defuse(request.customer().name())).append('\n');
        }
        out.append("Ticket draft: ").append(defuse(ContractJson.write(request.draft()))).append('\n');
        if (!request.lockedFields().isEmpty()) {
            out.append("Fields the customer set themselves (don't change them): ")
                    .append(String.join(", ", request.lockedFields())).append('\n');
        }
        List<AssistRequest.Article> articles = request.articles().stream()
                .filter(article -> article.product().isEmpty() || article.product().equals(product.id()))
                .toList();
        if (!articles.isEmpty()) {
            out.append("Knowledge base articles you may suggest by slug:\n");
            articles.forEach(article -> out.append("- ").append(article.slug()).append(": ")
                    .append(article.title()).append(" — ").append(article.summary()).append('\n'));
        }
        out.append("</turn_context>\n\n");

        out.append("<conversation>\n");
        List<AssistRequest.ChatMessage> messages = request.messages();
        int from = Math.max(0, messages.size() - MAX_MESSAGES);
        if (from > 0) {
            out.append("(").append(from).append(" earlier messages left out)\n");
        }
        for (AssistRequest.ChatMessage message : messages.subList(from, messages.size())) {
            String tag = message.fromCustomer() ? "customer_message" : "assistant_message";
            out.append('<').append(tag).append(">\n").append(defuse(message.content()));
            if (!message.attachments().isEmpty()) {
                out.append("\n(Attached: ");
                out.append(String.join("; ", message.attachments().stream()
                        .map(file -> defuse(file.filename()) + ", " + file.contentType()
                                + (file.readable() ? ", id " + file.id() : ", can't be read"))
                        .toList()));
                out.append(". Read them with read_attachment when they may help.)");
            }
            out.append("\n</").append(tag).append(">\n");
        }
        out.append("</conversation>\n\n");

        if (!state.problems().isEmpty()) {
            out.append("<previous_answer_rejected>\n")
                    .append("Your previous answer was not sent to the customer, because:\n");
            state.problems().forEach(problem -> out.append("- ").append(problem).append('\n'));
            state.answer().ifPresent(answer -> out.append("\nYour previous reply was:\n")
                    .append(defuse(answer.reply())).append('\n'));
            out.append("Fix these problems in a new answer.\n</previous_answer_rejected>\n\n");
        }
        out.append("Answer the customer's latest message.");
        return out.toString();
    }

    /** Breaks any text that would open or close one of the prompt's blocks. */
    public static String defuse(String text) {
        return DELIMITER.matcher(text).replaceAll("<$1 $2");
    }
}

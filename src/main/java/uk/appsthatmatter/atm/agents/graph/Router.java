package uk.appsthatmatter.atm.agents.graph;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;

/**
 * Chooses the bot in code, with no model call: the draft's product if set; otherwise the one
 * product named in the latest customer message; otherwise the company bot, if the message names
 * Apps That Matter and the bot is on; otherwise none. Works out the escalation level by
 * counting "Still stuck" replies, so the portal needs no new state.
 */
public final class Router {

    public static final String ASK_PRODUCT = "ask_product";
    public static final String NOT_READY = "not_ready";

    private Router() {}

    public record Decision(String product, int escalation, String next) {}

    public static Decision decide(AssistRequest request, Set<String> enabled, String stillStuckLabel) {
        String product = product(request);
        if (product.equals(Product.COMPANY_ID) && !enabled.contains(product)) {
            // Without the company bot, the customer is asked for the product, as before it existed.
            product = "";
        }
        int escalation = escalation(request, stillStuckLabel);
        String next = product.isEmpty() ? ASK_PRODUCT
                : enabled.contains(product) ? product
                : NOT_READY;
        return new Decision(product, escalation, next);
    }

    static String product(AssistRequest request) {
        String fromDraft = request.draft().product();
        if (Product.find(fromDraft).isPresent()) {
            return fromDraft;
        }
        String message = request.lastCustomerMessage();
        List<Product> named = Product.ALL.stream()
                .filter(product -> !product.isCompany())
                .filter(product -> product.mentions().matcher(message).find())
                .toList();
        if (named.size() == 1) {
            return named.getFirst().id();
        }
        // "Does Apps That Matter support Koonj on Windows?" is a Koonj question.
        return named.isEmpty() && Product.COMPANY.mentions().matcher(message).find()
                ? Product.COMPANY_ID : "";
    }

    static int escalation(AssistRequest request, String stillStuckLabel) {
        String label = stillStuckLabel.strip().toLowerCase(Locale.ROOT);
        long count = request.messages().stream()
                .filter(AssistRequest.ChatMessage::fromCustomer)
                .filter(message -> message.content().strip().toLowerCase(Locale.ROOT).equals(label))
                .count();
        return (int) Math.min(2, count);
    }
}

package uk.appsthatmatter.atm.agents.contract;

import java.util.List;
import java.util.Objects;

/**
 * The portal's request for one ATM Assist turn, contract v1 (docs/agent-api.md in atm-support).
 *
 * <p>The customer's email address is never read: {@link Customer} has no field for it, so it is
 * dropped when the JSON is parsed and never reaches the graph, the model or the run store.
 *
 * <p>Missing values become empty ones, so the rest of the service never sees null. The record is
 * also part of the graph's state, which LangBraid stores as JSON.
 */
public record AssistRequest(
        int version,
        Session session,
        Customer customer,
        List<ChatMessage> messages,
        Draft draft,
        List<String> lockedFields,
        List<ProductInfo> products,
        List<Article> articles,
        int turn) {

    public AssistRequest {
        session = session == null ? new Session("") : session;
        customer = customer == null ? new Customer(false, "") : customer;
        messages = nonNull(messages);
        draft = draft == null ? Draft.EMPTY : draft;
        lockedFields = nonNull(lockedFields);
        products = nonNull(products);
        articles = nonNull(articles);
    }

    /** The number of customer messages so far: the portal's {@code turn}, or counted here. */
    public int turnNumber() {
        if (turn > 0) {
            return turn;
        }
        return (int) messages.stream().filter(ChatMessage::fromCustomer).count();
    }

    /** The latest customer message, or "" if there is none. */
    public String lastCustomerMessage() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).fromCustomer()) {
                return messages.get(i).content();
            }
        }
        return "";
    }

    public record Session(String id) {
        public Session {
            id = text(id);
        }
    }

    public record Customer(boolean signedIn, String name) {
        public Customer {
            name = text(name);
        }
    }

    public record ChatMessage(String role, String content, List<Attachment> attachments) {
        public ChatMessage {
            role = text(role);
            content = text(content);
            attachments = nonNull(attachments);
        }

        public boolean fromCustomer() {
            return "user".equals(role);
        }
    }

    /**
     * A file the customer attached.
     *
     * @param id the portal's attachment id, or "" from portals before contract 1.1
     * @param url a signed portal URL for the file, valid for 5 minutes, or ""
     */
    public record Attachment(String filename, String contentType, String id, String url) {
        public Attachment {
            filename = text(filename);
            contentType = text(contentType);
            id = text(id);
            url = text(url);
        }

        public Attachment(String filename, String contentType) {
            this(filename, contentType, "", "");
        }

        public boolean readable() {
            return !id.isEmpty() && !url.isEmpty();
        }
    }

    public record Draft(
            String product,
            String version,
            String type,
            String severity,
            String summary,
            String description,
            List<String> githubLinks) {

        public static final Draft EMPTY = new Draft("", "", "", "", "", "", List.of());

        public Draft {
            product = text(product);
            version = text(version);
            type = text(type);
            severity = text(severity);
            summary = text(summary);
            description = text(description);
            githubLinks = nonNull(githubLinks);
        }
    }

    public record ProductInfo(String id, String name, String description, List<String> versions) {
        public ProductInfo {
            id = text(id);
            name = text(name);
            description = text(description);
            versions = nonNull(versions);
        }
    }

    public record Article(String slug, String title, String summary, String product, String url) {
        public Article {
            slug = text(slug);
            title = text(title);
            summary = text(summary);
            product = text(product);
            url = text(url);
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static <T> List<T> nonNull(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }
}

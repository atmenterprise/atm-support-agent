package uk.appsthatmatter.atm.agents.guardrails;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import uk.appsthatmatter.atm.agents.bots.Product;

/**
 * What the guardrails know about one customer turn: the bot's product, what its tools returned,
 * and how often each kind of tool was called. A new one is made for every request.
 */
public final class Turn {

    private final Product product;
    private final SourceLedger ledger = new SourceLedger();
    private final GuardrailEvents events;
    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final List<AssistRequest.Attachment> attachments;
    private final Map<String, String> attachmentTexts = new ConcurrentHashMap<>();
    private final Progress progress;

    public Turn(Product product, GuardrailEvents events) {
        this(product, events, List.of());
    }

    /** @param attachments every file attached in the conversation, which read_attachment may read */
    public Turn(Product product, GuardrailEvents events, List<AssistRequest.Attachment> attachments) {
        this(product, events, attachments, Progress.NONE);
    }

    /** @param progress told what the bot's tools are doing, for the customer to see */
    public Turn(Product product, GuardrailEvents events, List<AssistRequest.Attachment> attachments,
            Progress progress) {
        this.product = product;
        this.events = events;
        this.attachments = List.copyOf(attachments);
        this.progress = progress;
    }

    public Progress progress() {
        return progress;
    }

    public List<AssistRequest.Attachment> attachments() {
        return attachments;
    }

    /** An attachment's tool result, made once per turn: a repeated read costs nothing. */
    public String attachmentText(String id, Supplier<String> read) {
        return attachmentTexts.computeIfAbsent(id, ignored -> read.get());
    }

    public Product product() {
        return product;
    }

    public SourceLedger ledger() {
        return ledger;
    }

    public GuardrailEvents events() {
        return events;
    }

    /** Counts a call of this kind and returns how many there have been, this one included. */
    int count(String kind) {
        return calls.computeIfAbsent(kind, key -> new AtomicInteger()).incrementAndGet();
    }
}

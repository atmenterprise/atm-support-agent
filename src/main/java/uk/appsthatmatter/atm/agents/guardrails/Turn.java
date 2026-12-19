package uk.appsthatmatter.atm.agents.guardrails;

import java.util.Map;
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

    public Turn(Product product, GuardrailEvents events) {
        this.product = product;
        this.events = events;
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

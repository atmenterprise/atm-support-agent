package uk.appsthatmatter.atm.agents.guardrails;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Counts every refusal, blocked tool, blocked request and failed check, by product and reason.
 * Never records message text. Phase 2 sends these counters to telemetry.
 */
public class GuardrailEvents {

    public enum Reason {
        BLOCKED_TOOL,
        BLOCKED_REQUEST,
        TOOL_LIMIT,
        FAILED_CHECK,
        OUT_OF_SCOPE,
        NOT_COVERED,
        TURN_LIMIT
    }

    private static final Logger LOG = LoggerFactory.getLogger(GuardrailEvents.class);

    /** Receives every event, for example to count it in telemetry. */
    @FunctionalInterface
    public interface Listener {
        void event(String product, String reason);
    }

    private final Map<String, AtomicLong> counts = new ConcurrentHashMap<>();
    private final Listener listener;

    public GuardrailEvents() {
        this((product, reason) -> { });
    }

    public GuardrailEvents(Listener listener) {
        this.listener = listener;
    }

    public void record(String product, Reason reason, String detail) {
        counts.computeIfAbsent(key(product, reason), key -> new AtomicLong()).incrementAndGet();
        listener.event(product, reason.name().toLowerCase(java.util.Locale.ROOT));
        LOG.info("guardrail product={} reason={} detail={}", product, reason, detail);
    }

    public long count(String product, Reason reason) {
        AtomicLong count = counts.get(key(product, reason));
        return count == null ? 0 : count.get();
    }

    public Map<String, Long> snapshot() {
        Map<String, Long> copy = new TreeMap<>();
        counts.forEach((key, value) -> copy.put(key, value.get()));
        return copy;
    }

    private static String key(String product, Reason reason) {
        return product + "/" + reason.name().toLowerCase(java.util.Locale.ROOT);
    }
}

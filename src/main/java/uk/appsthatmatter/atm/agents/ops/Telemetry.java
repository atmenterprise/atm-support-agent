package uk.appsthatmatter.atm.agents.ops;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.Meter;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.langbraid.core.observe.RunObserver;
import uk.appsthatmatter.langbraid.otel.OpenTelemetryObserver;
import uk.appsthatmatter.langbraid.otel.setup.OtlpTelemetry;

/**
 * Traces and metrics over OTLP, when {@code OTEL_EXPORTER_OTLP_ENDPOINT} is set; otherwise
 * nothing is sent. Prompt and tool content is never included (LangBraid's default), and our own
 * metrics carry only product, outcome and reason, never message text or run ids.
 *
 * <p>Send it through the content-removing Collector setup in LangBraid's telemetry/ folder.
 */
public final class Telemetry implements AutoCloseable {

    public static final String SERVICE = "atm-support-agent";
    static final AttributeKey<String> PRODUCT = AttributeKey.stringKey("atm.product");
    static final AttributeKey<String> OUTCOME = AttributeKey.stringKey("atm.outcome");
    static final AttributeKey<String> REASON = AttributeKey.stringKey("atm.reason");

    private final OpenTelemetry openTelemetry;
    private final OtlpTelemetry sdk;
    private final LongCounter guardrails;
    private final LongCounter turns;
    private final DoubleHistogram cost;
    private final DoubleHistogram duration;

    Telemetry(OpenTelemetry openTelemetry, OtlpTelemetry sdk) {
        this.openTelemetry = openTelemetry;
        this.sdk = sdk;
        Meter meter = openTelemetry.getMeter(SERVICE);
        guardrails = meter.counterBuilder("atm.assist.guardrail.events")
                .setDescription("Refusals, blocked tools and requests, failed checks and limits")
                .build();
        turns = meter.counterBuilder("atm.assist.turns")
                .setDescription("Turns answered, by how they ended")
                .build();
        cost = meter.histogramBuilder("atm.assist.turn.cost")
                .setDescription("Model cost of one turn")
                .setUnit("USD")
                .build();
        duration = meter.histogramBuilder("atm.assist.turn.duration")
                .setDescription("Time to answer one turn")
                .setUnit("s")
                .build();
    }

    public static Telemetry fromEnv(Map<String, String> env) {
        if (env.getOrDefault("OTEL_EXPORTER_OTLP_ENDPOINT", "").isBlank()) {
            return none();
        }
        OtlpTelemetry sdk = OtlpTelemetry.builder()
                .serviceName(SERVICE)
                .protocol(OtlpTelemetry.Protocol.HTTP)
                .build();
        return new Telemetry(sdk.openTelemetry(), sdk);
    }

    public static Telemetry none() {
        return new Telemetry(OpenTelemetry.noop(), null);
    }

    /** For tests: report to this OpenTelemetry. */
    public static Telemetry using(OpenTelemetry openTelemetry) {
        return new Telemetry(openTelemetry, null);
    }

    /** LangBraid's run, model-call and tool-call spans and metrics, if telemetry is on. */
    public Optional<RunObserver> observer() {
        return openTelemetry == OpenTelemetry.noop()
                ? Optional.empty()
                : Optional.of(OpenTelemetryObserver.create(openTelemetry));
    }

    public void guardrail(String product, String reason) {
        guardrails.add(1, Attributes.of(PRODUCT, label(product), REASON, reason));
    }

    public void turn(String product, Outcome outcome, Optional<BigDecimal> turnCost, Duration took) {
        Attributes attributes = Attributes.of(PRODUCT, label(product), OUTCOME, outcome.name());
        turns.add(1, attributes);
        turnCost.ifPresent(amount -> cost.record(amount.doubleValue(), Attributes.of(PRODUCT, label(product))));
        duration.record(took.toMillis() / 1000.0, attributes);
    }

    @Override
    public void close() {
        if (sdk != null) {
            sdk.close();
        }
    }

    private static String label(String product) {
        return product == null || product.isEmpty() ? "none" : product;
    }
}

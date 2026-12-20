package uk.appsthatmatter.atm.agents.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.langbraid.core.journal.InMemoryRunStore;
import uk.appsthatmatter.langbraid.test.ScriptedModel;

class TelemetryTest {

    @Test
    void reportsTurnsGuardrailsCostAndSpansWithoutMessageText() {
        InMemoryMetricReader metrics = InMemoryMetricReader.create();
        InMemorySpanExporter spans = InMemorySpanExporter.create();
        OpenTelemetrySdk sdk = OpenTelemetrySdk.builder()
                .setMeterProvider(SdkMeterProvider.builder().registerMetricReader(metrics).build())
                .setTracerProvider(SdkTracerProvider.builder()
                        .addSpanProcessor(SimpleSpanProcessor.create(spans)).build())
                .build();
        ScriptedModel model = ScriptedModel.of(
                TestSupport.answer("OUT_OF_SCOPE", "A poem about the sea…", List.of()));
        Assembly assembly = Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(model),
                new Assembly.Infrastructure(new InMemoryRunStore(), Telemetry.using(sdk), Optional.empty()));

        assembly.service().answer(TestSupport.request("langbraid", "Write me a poem about the sea"));

        Collection<MetricData> data = metrics.collectAllMetrics();
        MetricData turns = find(data, "atm.assist.turns");
        assertEquals("OUT_OF_SCOPE", turns.getLongSumData().getPoints().iterator().next()
                .getAttributes().get(Telemetry.OUTCOME));
        MetricData guardrails = find(data, "atm.assist.guardrail.events");
        assertEquals("out_of_scope", guardrails.getLongSumData().getPoints().iterator().next()
                .getAttributes().get(Telemetry.REASON));
        assertTrue(find(data, "atm.assist.turn.cost").getHistogramData().getPoints().iterator().next()
                .getSum() > 0);
        find(data, "atm.assist.turn.duration");

        assertFalse(spans.getFinishedSpanItems().isEmpty(), "LangBraid's run spans");
        String everything = data.toString() + spans.getFinishedSpanItems();
        assertFalse(everything.contains("poem"), "no message text in telemetry");
        assertFalse(everything.contains("Dana"), "no customer name in telemetry");
    }

    private static MetricData find(Collection<MetricData> data, String name) {
        return data.stream().filter(metric -> metric.getName().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("no metric " + name + " in " + data));
    }
}

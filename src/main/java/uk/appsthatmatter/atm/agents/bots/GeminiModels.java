package uk.appsthatmatter.atm.agents.bots;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import uk.appsthatmatter.atm.agents.Settings;
import uk.appsthatmatter.langbraid.core.model.ChatModel;
import uk.appsthatmatter.langbraid.core.model.FallbackModel;
import uk.appsthatmatter.langbraid.core.model.Price;
import uk.appsthatmatter.langbraid.core.model.Prices;
import uk.appsthatmatter.langbraid.gemini.GeminiModel;
import uk.appsthatmatter.langbraid.gemini.GeminiModel.ThinkingLevel;

/**
 * Gemini through langbraid-gemini. Model ids come from configuration, never code: preview ids
 * change and older ones are shut down.
 *
 * <p>The Google Gen AI client reads {@code GEMINI_API_KEY}, or {@code GOOGLE_GENAI_USE_VERTEXAI}
 * with Google Cloud credentials. Gemini's built-in tools (Search grounding, URL context, code
 * execution) are never turned on: {@code GeminiModel} sends only the agent's own tools.
 */
public final class GeminiModels implements Models {

    private final ChatModel normal;
    private final ChatModel escalated;
    private final ChatModel triage;
    private final List<ChatModel> all;
    private final Prices prices;

    public GeminiModels(Settings settings) {
        Map<String, GeminiModel> built = new LinkedHashMap<>();
        GeminiModel flash = model(built, settings.modelFlash(), ThinkingLevel.LOW, "low");
        GeminiModel flashBackup = model(built, settings.modelFlashBackup(), ThinkingLevel.LOW, "low");
        GeminiModel pro = model(built, settings.modelPro(), ThinkingLevel.HIGH, "high");
        GeminiModel flashHigh = model(built, settings.modelFlash(), ThinkingLevel.HIGH, "high");
        this.normal = FallbackModel.of(flash, flashBackup);
        this.escalated = FallbackModel.of(pro, flashHigh);
        this.triage = FallbackModel.of(
                model(built, settings.modelFlash(), ThinkingLevel.MINIMAL, "minimal"),
                model(built, settings.modelFlashBackup(), ThinkingLevel.MINIMAL, "minimal"));
        this.all = List.copyOf(new ArrayList<>(built.values()));
        this.prices = loadPrices(settings.pricesFile(), all);
    }

    @Override
    public ChatModel bot(int escalation) {
        return escalation == 0 ? normal : escalated;
    }

    @Override
    public java.util.Optional<ChatModel> triage() {
        return java.util.Optional.of(triage);
    }

    @Override
    public List<ChatModel> all() {
        return all;
    }

    @Override
    public Prices prices() {
        return prices;
    }

    private static GeminiModel model(
            Map<String, GeminiModel> built, String id, ThinkingLevel level, String key) {
        return built.computeIfAbsent(id + "/" + key,
                ignored -> GeminiModel.builder(id).thinkingLevel(level).build());
    }

    /**
     * Reads {@code model-id = input, output}: US dollars per million tokens, from Google's pricing
     * page. Thinking tokens are billed as output.
     *
     * @throws IllegalStateException if a configured model has no price, because cost limits
     *     can't apply without one
     */
    static Prices loadPrices(Path file, List<ChatModel> models) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read prices from " + file, e);
        }
        Prices.Builder prices = Prices.builder("USD");
        java.util.Set<String> missing = new java.util.LinkedHashSet<>();
        for (ChatModel model : models) {
            String id = model.info().model();
            String value = properties.getProperty(id, "").trim();
            String[] parts = value.split("\\s*,\\s*");
            if (parts.length != 2 || parts[0].isEmpty()) {
                missing.add(id);
                continue;
            }
            prices.price(model.info().provider(), id, Price.perMillionTokens(parts[0], parts[1]));
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("No price in " + file + " for " + missing
                    + ". Add `<model id> = <input>, <output>` in USD per million tokens.");
        }
        return prices.build();
    }
}

package uk.appsthatmatter.atm.agents.guardrails;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The fixed customer-facing texts in prompts/refusals.md. These are never written by the model,
 * so a refusal always says exactly what was approved.
 *
 * <p>The file has one {@code ## key} heading per text. {@code {product}} is replaced with the
 * product's name.
 */
public final class Refusals {

    public static final String OUT_OF_SCOPE = "out-of-scope";
    public static final String NOT_COVERED = "not-covered";
    public static final String TURN_LIMIT = "turn-limit";
    public static final String ASK_PRODUCT = "ask-product";
    public static final String NOT_READY = "not-ready";
    public static final String CREATE_TICKET = "create-ticket-label";
    public static final String FIXED_IT = "fixed-it-label";
    public static final String STILL_STUCK = "still-stuck-label";

    static final List<String> REQUIRED = List.of(OUT_OF_SCOPE, NOT_COVERED, TURN_LIMIT,
            ASK_PRODUCT, NOT_READY, CREATE_TICKET, FIXED_IT, STILL_STUCK);

    private static final Pattern HEADING = Pattern.compile("(?m)^##\\s+([a-z-]+)\\s*$");

    private final Map<String, String> texts;

    private Refusals(Map<String, String> texts) {
        this.texts = Map.copyOf(texts);
    }

    public static Refusals load(Path file) {
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Refusals parse(String markdown) {
        Map<String, String> texts = new LinkedHashMap<>();
        Matcher heading = HEADING.matcher(markdown);
        String key = null;
        int start = 0;
        while (heading.find()) {
            if (key != null) {
                texts.put(key, markdown.substring(start, heading.start()).strip());
            }
            key = heading.group(1);
            start = heading.end();
        }
        if (key != null) {
            texts.put(key, markdown.substring(start).strip());
        }
        List<String> missing = REQUIRED.stream()
                .filter(required -> texts.getOrDefault(required, "").isEmpty())
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("prompts/refusals.md has no text for " + missing);
        }
        return new Refusals(texts);
    }

    public String text(String key) {
        String text = texts.get(key);
        if (text == null) {
            throw new IllegalArgumentException("No fixed text " + key);
        }
        return text;
    }

    public String text(String key, String productName) {
        return text(key).replace("{product}", productName);
    }
}

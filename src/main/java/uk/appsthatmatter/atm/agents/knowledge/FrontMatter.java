package uk.appsthatmatter.atm.agents.knowledge;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The front matter at the top of a knowledge file or SKILL.md: simple {@code key: value} lines
 * between two {@code ---} lines. Lists are written {@code [a, b]}. Nothing else of YAML is needed.
 */
public record FrontMatter(Map<String, String> fields, String body, boolean present) {

    public static FrontMatter parse(String text) {
        String normalised = text.replace("\r\n", "\n");
        if (!normalised.startsWith("---\n")) {
            return new FrontMatter(Map.of(), normalised, false);
        }
        int end = normalised.indexOf("\n---", 4);
        if (end < 0) {
            return new FrontMatter(Map.of(), normalised, false);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (String line : normalised.substring(4, end).split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0 || line.startsWith(" ") || line.startsWith("#")) {
                continue;
            }
            fields.put(line.substring(0, colon).trim(), unquote(line.substring(colon + 1).trim()));
        }
        int bodyStart = normalised.indexOf('\n', end + 1);
        String body = bodyStart < 0 ? "" : normalised.substring(bodyStart + 1);
        return new FrontMatter(Map.copyOf(fields), body, true);
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(fields.get(key)).filter(value -> !value.isBlank());
    }

    public List<String> list(String key) {
        String value = fields.getOrDefault(key, "").trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .map(FrontMatter::unquote)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && (value.startsWith("\"") && value.endsWith("\"")
                        || value.startsWith("'") && value.endsWith("'"))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}

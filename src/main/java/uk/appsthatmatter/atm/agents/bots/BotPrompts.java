package uk.appsthatmatter.atm.agents.bots;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** The bots' instructions: prompts/_shared.md, then prompts/<product>.md. */
public final class BotPrompts {

    private final String shared;
    private final Map<String, String> products;

    private BotPrompts(String shared, Map<String, String> products) {
        this.shared = shared;
        this.products = Map.copyOf(products);
    }

    public static BotPrompts load(Path dir, Collection<String> enabledProducts) {
        Map<String, String> products = new LinkedHashMap<>();
        for (String id : enabledProducts) {
            products.put(id, read(dir.resolve(id + ".md")));
        }
        return new BotPrompts(read(dir.resolve("_shared.md")), products);
    }

    public String forBot(Product product) {
        String own = products.get(product.id());
        if (own == null) {
            throw new IllegalArgumentException("No prompt for " + product.id());
        }
        return shared.strip() + "\n\n" + own.strip();
    }

    private static String read(Path file) {
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.isBlank()) {
                throw new IllegalStateException(file + " is empty");
            }
            return text;
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read prompt " + file, e);
        }
    }
}

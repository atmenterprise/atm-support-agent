package uk.appsthatmatter.atm.agents.bots;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A product with a support bot. The id is the product id in the portal's data/products.json, and
 * the name of the product's folder under knowledge/, skills/ and prompts/.
 *
 * @param related the product whose documentation this bot may also search, or "" for none
 * @param mentions how customers name the product in a message
 */
public record Product(String id, String name, String related, Pattern mentions) {

    /** The folder that every bot may read, under knowledge/ and skills/. */
    public static final String SHARED = "_shared";

    public static final List<Product> ALL = List.of(
            new Product("koonj", "Koonj", "storage-connectors", words("koonj")),
            new Product("langbraid", "LangBraid", "", words("lang\\s?braid")),
            new Product("openmarkdown", "OpenMarkdown", "", words("open\\s?markdown")),
            new Product("storage-connectors", "Storage connectors", "koonj",
                    words("storage[\\s-]?connectors?")));

    public static Optional<Product> find(String id) {
        return ALL.stream().filter(product -> product.id.equals(id)).findFirst();
    }

    public static Product get(String id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("Unknown product " + id));
    }

    /** Every folder name allowed under knowledge/ and skills/. */
    public static List<String> folders() {
        return Stream.concat(Stream.of(SHARED), ALL.stream().map(Product::id)).toList();
    }

    public boolean hasRelated() {
        return !related.isEmpty();
    }

    /** The folders this bot reads: its own and the shared one. */
    public List<String> ownFolders() {
        return List.of(id, SHARED);
    }

    private static Pattern words(String regex) {
        return Pattern.compile("(?<![\\p{L}\\d])" + regex + "(?![\\p{L}\\d])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}

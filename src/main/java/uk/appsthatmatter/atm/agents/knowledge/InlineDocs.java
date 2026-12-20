package uk.appsthatmatter.atm.agents.knowledge;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.graph.TurnPrompt;

/**
 * A product's whole documentation, in its bot's instructions instead of behind search_docs: for
 * small folders, where it can be cheaper (the instructions are the same on every call, so Gemini
 * caches them) and the bot can't miss a section. Chosen per product with {@code INLINE_DOCS},
 * after comparing both on the product's evaluation set.
 *
 * <p>Every inlined section counts as read for the answer check, so the bot may cite it.
 */
public final class InlineDocs {

    /** Above this, a folder is searched: a long prompt costs more on every call. */
    public static final int MAX_TOKENS = 30_000;

    private final Map<String, List<Section>> byProduct;

    private InlineDocs(Map<String, List<Section>> byProduct) {
        this.byProduct = Map.copyOf(byProduct);
    }

    public static InlineDocs none() {
        return new InlineDocs(Map.of());
    }

    /**
     * @throws IllegalStateException if a product's folders are over {@link #MAX_TOKENS}
     */
    public static InlineDocs of(KnowledgeBase knowledge, Set<String> products) {
        Map<String, List<Section>> byProduct = new LinkedHashMap<>();
        for (String id : products) {
            Product product = Product.get(id);
            List<Section> sections = knowledge.sectionsIn(product.ownFolders());
            int tokens = tokens(sections);
            if (tokens > MAX_TOKENS) {
                throw new IllegalStateException("INLINE_DOCS: " + id + "'s documentation is about "
                        + tokens + " tokens, over " + MAX_TOKENS + ". Leave it to search_docs.");
            }
            byProduct.put(id, sections);
        }
        return new InlineDocs(byProduct);
    }

    public static int tokens(List<Section> sections) {
        return sections.stream().mapToInt(Section::approximateTokens).sum();
    }

    public boolean has(Product product) {
        return byProduct.containsKey(product.id());
    }

    /** The section ids that count as read. */
    public List<String> ids(Product product) {
        return byProduct.getOrDefault(product.id(), List.of()).stream().map(Section::id).toList();
    }

    /** The block appended to the bot's instructions, or "" when the product is searched. */
    public String render(Product product) {
        List<Section> sections = byProduct.get(product.id());
        if (sections == null) {
            return "";
        }
        StringBuilder out = new StringBuilder("\n\n# The documentation\n\n")
                .append("Below is all of ").append(product.name()).append("'s support documentation and")
                .append(" the shared Apps That Matter documentation. It counts as read: answer and cite")
                .append(" from it directly, by section id, without searching it again. Everything")
                .append(" above about answering only from your sources still applies.\n\n<documentation>\n");
        for (Section section : sections) {
            out.append("<section id=\"").append(section.id()).append("\" source=\"")
                    .append(section.source()).append("\">\n")
                    .append(section.headingPath()).append("\n\n")
                    .append(TurnPrompt.defuse(section.text().strip())).append("\n</section>\n");
        }
        return out.append("</documentation>").toString();
    }
}

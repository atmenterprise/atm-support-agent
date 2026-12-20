package uk.appsthatmatter.atm.agents.knowledge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.guardrails.Progress;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.langbraid.core.schema.Description;
import uk.appsthatmatter.langbraid.core.tool.Tool;
import uk.appsthatmatter.langbraid.core.tool.ToolEffect;
import uk.appsthatmatter.langbraid.core.tool.ToolOutput;
import uk.appsthatmatter.langbraid.core.tool.Tools;

/**
 * The read-only tools over the knowledge files. Each is scoped to one bot's folders, and records
 * every section it returns in the turn's ledger.
 */
public final class KnowledgeTools {

    public static final String SEARCH_DOCS = "search_docs";
    public static final String READ_SECTION = "read_section";
    public static final String SEARCH_RELATED_DOCS = "search_related_docs";

    static final int RESULTS = 6;
    static final int SNIPPET_CHARS = 700;
    static final int SECTION_CHARS = 16_000;

    private final KnowledgeBase knowledge;
    private final DocsSearch search;

    public KnowledgeTools(KnowledgeBase knowledge, DocsSearch search) {
        this.knowledge = knowledge;
        this.search = search;
    }

    public record Query(
            @Description("Words to look for. Quote an error message exactly as the customer gave it.")
            String query) {}

    public record SectionId(
            @Description("A section id from a search result, such as langbraid/troubleshooting#run-ends-with-limitreached")
            String id) {}

    public Tool searchDocs(Turn turn) {
        Product product = turn.product();
        return Tools.of(SEARCH_DOCS,
                "Search " + product.name() + "'s support documentation and the shared support"
                        + " notes. Returns the " + RESULTS + " best sections, each with its id,"
                        + " headings, source link and the start of its text.",
                Query.class, ToolEffect.READ_ONLY,
                (input, context) -> results(input.query(), product.ownFolders(), product.name(), turn));
    }

    public Tool searchRelatedDocs(Turn turn) {
        Product related = Product.get(turn.product().related());
        return Tools.of(SEARCH_RELATED_DOCS,
                "Search " + related.name() + "'s documentation, for problems that involve both "
                        + turn.product().name() + " and " + related.name() + ".",
                Query.class, ToolEffect.READ_ONLY,
                (input, context) -> results(input.query(), List.of(related.id()), related.name(), turn));
    }

    public Tool readSection(Turn turn) {
        Product product = turn.product();
        List<String> folders = new ArrayList<>(product.ownFolders());
        if (product.hasRelated()) {
            folders.add(product.related());
        }
        return Tools.of(READ_SECTION,
                "Read a whole section and its subsections by id, when a search result is cut short.",
                SectionId.class, ToolEffect.READ_ONLY,
                (input, context) -> read(input.id(), folders, turn));
    }

    private ToolOutput results(String query, Collection<String> folders, String productName, Turn turn) {
        if (query == null || query.isBlank()) {
            return ToolOutput.error("Give a query.");
        }
        // The query is model output, so the customer sees only what is searched, not for what.
        turn.progress().step(Progress.Kind.SEARCH, "Searching the " + productName + " documentation");
        List<DocsSearch.Hit> hits = search.search(query, folders, RESULTS);
        if (hits.isEmpty()) {
            return ToolOutput.of("No sections match. Try other words, or tell the customer this"
                    + " isn't covered in the documentation.");
        }
        StringBuilder out = new StringBuilder();
        List<ToolOutput.Source> sources = new ArrayList<>();
        for (DocsSearch.Hit hit : hits) {
            Section section = hit.section();
            turn.ledger().section(section.id());
            String text = section.text();
            boolean cut = text.length() > SNIPPET_CHARS;
            out.append("<section id=\"").append(section.id()).append("\">\n")
                    .append("Headings: ").append(section.headingPath()).append('\n')
                    .append("Source: ").append(section.source().isEmpty() ? "none" : section.source())
                    .append('\n');
            if (!section.versions().isEmpty()) {
                out.append("Applies to versions: ").append(String.join(", ", section.versions()))
                        .append('\n');
            }
            out.append('\n').append(cut ? text.substring(0, SNIPPET_CHARS) + " …" : text)
                    .append(cut ? "\n(cut short: use read_section for the rest)" : "")
                    .append("\n</section>\n\n");
            sources.add(new ToolOutput.Source(section.headingPath(), sourceOf(section)));
        }
        return ToolOutput.of(out.toString().strip()).withSources(sources);
    }

    private ToolOutput read(String id, Collection<String> folders, Turn turn) {
        Section section = id == null ? null : knowledge.section(id.trim()).orElse(null);
        if (section == null || !folders.contains(section.folder())) {
            return ToolOutput.error("There is no section " + id + " that this assistant may read."
                    + " Use an id from a search result.");
        }
        String path = section.headingPath();
        int cut = path.lastIndexOf(" > ");
        turn.progress().step(Progress.Kind.READ,
                "Reading “" + (cut < 0 ? path : path.substring(cut + 3)) + "”");
        StringBuilder out = new StringBuilder();
        List<ToolOutput.Source> sources = new ArrayList<>();
        for (Section part : knowledge.withSubsections(section)) {
            turn.ledger().section(part.id());
            out.append("<section id=\"").append(part.id()).append("\">\n")
                    .append("Headings: ").append(part.headingPath()).append('\n')
                    .append("Source: ").append(part.source().isEmpty() ? "none" : part.source())
                    .append("\n\n").append(part.text()).append("\n</section>\n\n");
            sources.add(new ToolOutput.Source(part.headingPath(), sourceOf(part)));
            if (out.length() > SECTION_CHARS) {
                out.setLength(SECTION_CHARS);
                out.append("\n… (cut short)");
                break;
            }
        }
        return ToolOutput.of(out.toString().strip()).withSources(sources);
    }

    private static String sourceOf(Section section) {
        return section.source().isEmpty() ? "knowledge:" + section.id() : section.source();
    }
}

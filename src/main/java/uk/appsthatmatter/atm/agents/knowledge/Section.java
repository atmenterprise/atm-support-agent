package uk.appsthatmatter.atm.agents.knowledge;

import java.util.List;

/**
 * One section of a knowledge file: a {@code ##} or {@code ###} heading and the text under it, up
 * to the next heading. Text before the first {@code ##} is the file's introduction.
 *
 * @param id {@code <folder>/<file>#<heading-path>}, for example
 *     {@code langbraid/troubleshooting#run-ends-with-limitreached}. Stable while the headings are.
 * @param folder the product id, or {@code _shared}
 * @param headings the file's title, then each heading down to this one
 * @param source the link the bot may cite: the section's {@code Source:} line, a parent
 *     section's, or the file's {@code source}. May be "".
 */
public record Section(
        String id,
        String folder,
        String file,
        List<String> headings,
        int level,
        String text,
        String source,
        List<String> versions) {

    public String headingPath() {
        return String.join(" > ", headings);
    }

    public int approximateTokens() {
        return (text.length() + headingPath().length()) / 4;
    }

    /** Whether {@code other} is this section or one of its subsections. */
    public boolean contains(Section other) {
        return other.id.equals(id) || other.id.startsWith(id.contains("#") ? id + "/" : id + "#");
    }
}

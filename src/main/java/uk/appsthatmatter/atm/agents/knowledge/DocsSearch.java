package uk.appsthatmatter.atm.agents.knowledge;

import java.util.Collection;
import java.util.List;

/**
 * Finds sections for a query. Behind an interface so that it can move to LangBraid 0.1.2's
 * {@code Retriever} without changing the bots.
 */
public interface DocsSearch {

    /** The best sections in {@code folders}, best first, at most {@code limit}. */
    List<Hit> search(String query, Collection<String> folders, int limit);

    record Hit(Section section, double score) {}
}

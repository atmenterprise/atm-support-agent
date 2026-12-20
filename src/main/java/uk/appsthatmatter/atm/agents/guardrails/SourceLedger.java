package uk.appsthatmatter.atm.agents.guardrails;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Every section id and skill that a tool returned during one turn. The answer check accepts only
 * sources listed here: a bot can cite only what it actually read.
 */
public final class SourceLedger {

    public static final String SKILL_PREFIX = "skill:";

    private final Set<String> sections = Collections.synchronizedSet(new LinkedHashSet<>());
    private final Set<String> skills = Collections.synchronizedSet(new LinkedHashSet<>());
    private final java.util.Map<String, String> attachments = new java.util.concurrent.ConcurrentHashMap<>();

    public void section(String id) {
        sections.add(id);
    }

    public void skill(String name) {
        skills.add(name);
    }

    /**
     * The text read_attachment returned. Not a source to cite, but versions in it are the
     * customer's own and may be repeated back.
     */
    public void attachment(String id, String text) {
        attachments.put(id, text);
    }

    public java.util.Collection<String> attachmentTexts() {
        return java.util.List.copyOf(attachments.values());
    }

    /** Whether {@code source}, a section id or {@code skill:<name>}, was returned this turn. */
    public boolean contains(String source) {
        return source.startsWith(SKILL_PREFIX)
                ? skills.contains(source.substring(SKILL_PREFIX.length()))
                : sections.contains(source);
    }

    public Set<String> sections() {
        synchronized (sections) {
            return Set.copyOf(sections);
        }
    }

    public Set<String> skills() {
        synchronized (skills) {
            return Set.copyOf(skills);
        }
    }
}

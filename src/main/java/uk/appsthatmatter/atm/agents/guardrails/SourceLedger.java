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

    public void section(String id) {
        sections.add(id);
    }

    public void skill(String name) {
        skills.add(name);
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

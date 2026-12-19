package uk.appsthatmatter.atm.agents.knowledge;

import java.util.List;

/** Problems in the knowledge or skill files. The service refuses to start with any. */
public final class KnowledgeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final List<String> problems;

    public KnowledgeException(List<String> problems) {
        super(problems.size() + " problem(s) in the knowledge or skill files:\n  - "
                + String.join("\n  - ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}

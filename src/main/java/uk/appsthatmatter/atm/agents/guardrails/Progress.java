package uk.appsthatmatter.atm.agents.guardrails;

/**
 * What a turn is doing, as it happens, for the portal to show the customer while they wait.
 *
 * <p>Every label is written by this service from a fixed template, with only the product's name,
 * a knowledge section's headings, a skill's name or the customer's own file name filled in. Model
 * output never becomes a label, as it never reaches the customer unchecked.
 *
 * <p>Steps can come from several threads at once, when tools run in parallel.
 */
@FunctionalInterface
public interface Progress {

    /** For the icon the portal shows next to a step. */
    enum Kind {
        THINK("think"),
        SEARCH("search"),
        READ("read"),
        SKILL("skill"),
        ATTACHMENT("attachment"),
        CHECK("check");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    Progress NONE = (kind, label) -> { };

    void step(Kind kind, String label);

    /** A customer's file name as a label: no control characters, at most 80 characters. */
    static String fileName(String name) {
        String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}", "").strip();
        if (clean.isEmpty()) {
            return "your file";
        }
        return clean.length() > 80 ? clean.substring(0, 79) + "…" : clean;
    }
}

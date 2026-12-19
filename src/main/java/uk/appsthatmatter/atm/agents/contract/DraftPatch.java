package uk.appsthatmatter.atm.agents.contract;

import java.util.List;
import java.util.Optional;
import uk.appsthatmatter.langbraid.core.schema.Description;

/** Draft fields to change. An absent field is left as it is. */
public record DraftPatch(
        @Description("A product id from the request, or \"\" for not known")
        Optional<String> product,
        @Description("The product version the customer uses, up to 40 characters")
        Optional<String> version,
        @Description("question, problem, incident or feature_request")
        Optional<String> type,
        @Description("low, medium, high or critical")
        Optional<String> severity,
        @Description("The ticket subject, up to 160 characters")
        Optional<String> summary,
        @Description("The ticket body in Markdown: what happens, what was tried, versions")
        Optional<String> description,
        @Description("The full list of GitHub issue or pull request links the customer gave")
        Optional<List<String>> githubLinks) {

    public static final DraftPatch EMPTY = new DraftPatch(
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty());

    public DraftPatch {
        product = orEmpty(product);
        version = orEmpty(version);
        type = orEmpty(type);
        severity = orEmpty(severity);
        summary = orEmpty(summary);
        description = orEmpty(description);
        githubLinks = orEmpty(githubLinks);
    }

    public static DraftPatch product(String id) {
        return EMPTY.withProduct(Optional.of(id));
    }

    public DraftPatch withProduct(Optional<String> value) {
        return new DraftPatch(value, version, type, severity, summary, description, githubLinks);
    }

    public boolean changesNothing() {
        return equals(EMPTY);
    }

    private static <T> Optional<T> orEmpty(Optional<T> value) {
        return value == null ? Optional.empty() : value;
    }
}

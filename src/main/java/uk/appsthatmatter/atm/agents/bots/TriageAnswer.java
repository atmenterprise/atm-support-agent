package uk.appsthatmatter.atm.agents.bots;

import uk.appsthatmatter.langbraid.core.schema.Description;

/**
 * The triage node's typed answer: only a classification, never text for the customer, so nothing
 * the model writes here reaches the customer.
 */
public record TriageAnswer(
        @Description("PRODUCT: the latest message is about exactly one of the listed products, or"
                + " about Apps That Matter itself (" + Product.COMPANY_ID + ")."
                + " UNCLEAR: it could be about a product, but you can't tell which one, or it's"
                + " about more than one. OUT_OF_SCOPE: it isn't about any of the products or"
                + " their support.")
        Kind kind,
        @Description("For PRODUCT, the product's id exactly as listed; otherwise \"\"")
        String product) {

    public enum Kind { PRODUCT, UNCLEAR, OUT_OF_SCOPE }

    public TriageAnswer {
        kind = kind == null ? Kind.UNCLEAR : kind;
        product = product == null ? "" : product.strip();
    }

    /** UNCLEAR for a PRODUCT answer whose id isn't a known product. */
    public TriageAnswer checked() {
        if (kind == Kind.PRODUCT && Product.find(product).isEmpty()) {
            return new TriageAnswer(Kind.UNCLEAR, "");
        }
        return kind == Kind.PRODUCT ? this : new TriageAnswer(kind, "");
    }
}

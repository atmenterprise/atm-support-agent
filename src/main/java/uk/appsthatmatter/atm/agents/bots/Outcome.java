package uk.appsthatmatter.atm.agents.bots;

/** How a turn ended. Recorded in the graph state and used by the evaluation sets. */
public enum Outcome {
    /** A grounded answer from the product's sources. */
    ANSWERED,
    /** The bot asked the customer for details. */
    QUESTION,
    /** The fixed "not covered" reply: the bot found nothing that answers it. */
    NOT_COVERED,
    /** The fixed refusal: not about the products or their support. */
    OUT_OF_SCOPE,
    /** The answer failed the check twice and was replaced with the "not covered" reply. */
    FAILED_CHECK,
    /** The turn hit a model-call, cost or time limit. */
    TURN_LIMIT,
    /** No product was known: the customer is asked which one. */
    ASK_PRODUCT,
    /** The product has no bot yet. */
    NOT_READY
}

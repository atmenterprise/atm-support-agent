package uk.appsthatmatter.atm.agents.graph;

import java.util.List;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.bots.BotAnswer;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.TriageAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;

/**
 * The graph's state for one turn. LangBraid stores it as JSON after every step.
 *
 * @param request the v1 request, without the customer's email
 * @param product chosen by {@code route}; "" if unknown
 * @param escalation 0 normal, 1 after one "Still stuck", 2 after two or more
 * @param answer the bot's latest answer, before checks
 * @param problems why {@code check} sent the answer back, for the bot's next attempt
 * @param repairs how many times {@code check} sent the answer back
 * @param result the checked answer for the portal; present once the turn is decided
 * @param outcome how the turn ended; present with {@code result}
 * @param triage what the triage node decided, when the router couldn't tell the product
 */
public record AssistTurn(
        AssistRequest request,
        String product,
        int escalation,
        Optional<BotAnswer> answer,
        List<String> problems,
        int repairs,
        Optional<AssistAnswer> result,
        Optional<Outcome> outcome,
        Optional<TriageAnswer> triage) {

    public AssistTurn {
        product = product == null ? "" : product;
        answer = answer == null ? Optional.empty() : answer;
        problems = problems == null ? List.of() : List.copyOf(problems);
        result = result == null ? Optional.empty() : result;
        outcome = outcome == null ? Optional.empty() : outcome;
        triage = triage == null ? Optional.empty() : triage;
    }

    public static AssistTurn start(AssistRequest request) {
        return new AssistTurn(request, "", 0, Optional.empty(), List.of(), 0,
                Optional.empty(), Optional.empty(), Optional.empty());
    }

    public AssistTurn routed(String newProduct, int newEscalation) {
        return new AssistTurn(request, newProduct, newEscalation, answer, problems, repairs,
                result, outcome, triage);
    }

    public AssistTurn answered(BotAnswer newAnswer) {
        return new AssistTurn(request, product, escalation, Optional.of(newAnswer), problems,
                repairs, result, outcome, triage);
    }

    public AssistTurn rejected(List<String> newProblems) {
        return new AssistTurn(request, product, escalation, answer, newProblems, repairs + 1,
                result, outcome, triage);
    }

    public AssistTurn finished(AssistAnswer newResult, Outcome newOutcome) {
        return new AssistTurn(request, product, escalation, answer, problems, repairs,
                Optional.of(newResult), Optional.of(newOutcome), triage);
    }

    /** Triage's decision; a product it chose becomes the turn's product. */
    public AssistTurn triaged(TriageAnswer decision) {
        TriageAnswer checked = decision.checked();
        String chosen = checked.kind() == TriageAnswer.Kind.PRODUCT ? checked.product() : product;
        return new AssistTurn(request, chosen, escalation, answer, problems, repairs, result,
                outcome, Optional.of(checked));
    }
}

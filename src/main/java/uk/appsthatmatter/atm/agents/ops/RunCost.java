package uk.appsthatmatter.atm.agents.ops;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.langbraid.core.agent.Graph;
import uk.appsthatmatter.langbraid.core.run.RunId;

/** A turn's model cost, from its run record: LangBraid sums the cost of the bots' model calls. */
public final class RunCost {

    private RunCost() {}

    public static Optional<BigDecimal> of(Graph<?> graph, RunId run) {
        try {
            return amount(graph.runRecord(run).toJson());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    static Optional<BigDecimal> amount(String runRecordJson) {
        try {
            JsonNode amount = ContractJson.mapper().readTree(runRecordJson)
                    .path("run").path("cost").path("amount");
            return amount.isNumber() ? Optional.of(amount.decimalValue()) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}

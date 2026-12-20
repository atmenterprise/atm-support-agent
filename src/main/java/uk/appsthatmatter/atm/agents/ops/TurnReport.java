package uk.appsthatmatter.atm.agents.ops;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import uk.appsthatmatter.atm.agents.contract.ContractJson;

/**
 * The weekly "not covered" report (step 5.2): for each product, how turns ended, the refusal and
 * not-covered rates, cost per turn, and the questions the bots couldn't answer from the
 * documentation, so they can be added to {@code knowledge/}.
 *
 * <p>Read from the run store: the turns' run records, through LangBraid, so no other table is
 * needed. Questions are cut short and email addresses and long tokens are blanked out.
 */
public final class TurnReport {

    /** Graph runs only: {@code assist/<session>/<turn>[-<suffix>]}, not the bots' own runs. */
    static final String TURN_RUNS = "^assist/[A-Za-z0-9-]+/[0-9]+(-[a-z0-9]+)?$";
    static final int QUESTION_CHARS = 300;
    static final List<String> GAPS = List.of("NOT_COVERED", "FAILED_CHECK", "TURN_LIMIT");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern TOKEN = Pattern.compile("\\b[A-Za-z0-9_\\-]{32,}\\b");

    private final DataSource dataSource;
    private final String table;
    private final Clock clock;

    public TurnReport(DataSource dataSource, String table, Clock clock) {
        this.dataSource = dataSource;
        this.table = table;
        this.clock = clock;
    }

    /** One turn, as its run record tells it. */
    public record Turn(String runId, String product, String outcome, Optional<BigDecimal> cost,
            String question) {}

    /** Per product: turns by outcome, and the gaps to fill. */
    public record ProductSummary(String product, Map<String, Integer> outcomes, int turns,
            BigDecimal cost, List<Turn> gaps) {

        public double rate(String outcome) {
            return turns == 0 ? 0 : (double) outcomes.getOrDefault(outcome, 0) / turns;
        }
    }

    public record Report(Instant from, Instant to, List<ProductSummary> products) {}

    /** The ids of turn runs with any activity in the last {@code days} days. */
    public List<String> recentTurns(Duration window) throws SQLException {
        String sql = "select run_id from " + table + " where run_id ~ ? group by run_id"
                + " having max(at) >= ? order by min(at)";
        List<String> ids = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, TURN_RUNS);
            query.setObject(2, OffsetDateTime.ofInstant(clock.instant().minus(window), ZoneOffset.UTC));
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    ids.add(rows.getString(1));
                }
            }
        }
        return ids;
    }

    /**
     * @param records a turn run's record as JSON, by run id; empty if it can't be read
     */
    public Report build(Duration window, Function<String, Optional<String>> records) throws SQLException {
        Map<String, List<Turn>> byProduct = new TreeMap<>();
        for (String id : recentTurns(window)) {
            records.apply(id).flatMap(json -> turn(id, json)).ifPresent(turn ->
                    byProduct.computeIfAbsent(turn.product(), key -> new ArrayList<>()).add(turn));
        }
        List<ProductSummary> products = new ArrayList<>();
        byProduct.forEach((product, turns) -> {
            Map<String, Integer> outcomes = new TreeMap<>();
            BigDecimal cost = BigDecimal.ZERO;
            for (Turn turn : turns) {
                outcomes.merge(turn.outcome(), 1, Integer::sum);
                cost = cost.add(turn.cost().orElse(BigDecimal.ZERO));
            }
            products.add(new ProductSummary(product, outcomes, turns.size(), cost,
                    turns.stream().filter(turn -> GAPS.contains(turn.outcome())).toList()));
        });
        Instant now = clock.instant();
        return new Report(now.minus(window), now, products);
    }

    /** Reads a turn from its run record: the final state, or the input if the run stopped. */
    static Optional<Turn> turn(String runId, String recordJson) {
        try {
            JsonNode run = ContractJson.mapper().readTree(recordJson).path("run");
            JsonNode output = run.path("output").path("value");
            JsonNode input = run.path("input").path("value");
            JsonNode state = output.isObject() ? output : input;
            String outcome = output.path("outcome").isTextual() ? output.path("outcome").asText()
                    : stopped(run);
            String product = state.path("product").asText("");
            if (product.isEmpty()) {
                product = state.path("request").path("draft").path("product").asText("");
            }
            JsonNode amount = run.path("cost").path("amount");
            String question = "";
            for (JsonNode message : state.path("request").path("messages")) {
                if ("user".equals(message.path("role").asText())) {
                    question = message.path("content").asText("");
                }
            }
            return Optional.of(new Turn(runId, product.isEmpty() ? "(no product)" : product, outcome,
                    amount.isNumber() ? Optional.of(amount.decimalValue()) : Optional.empty(),
                    redact(question)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Why a run ended without a result: a limit (the bot needed too many steps, which is a gap),
     * or an error such as Gemini being down, which says nothing about the documentation.
     */
    static String stopped(JsonNode run) {
        String status = run.path("status").asText("");
        JsonNode error = run.path("error");
        String text = (error.isObject() ? error.path("value").asText("") : error.asText("")).toLowerCase(java.util.Locale.ROOT);
        if (status.equalsIgnoreCase("limit_reached") || text.contains("limit")) {
            return "TURN_LIMIT";
        }
        return status.equalsIgnoreCase("completed") ? "UNKNOWN" : "ERROR";
    }

    static String redact(String text) {
        String out = TOKEN.matcher(EMAIL.matcher(text).replaceAll("[email]")).replaceAll("[token]")
                .replaceAll("\\s+", " ").strip();
        return out.length() <= QUESTION_CHARS ? out : out.substring(0, QUESTION_CHARS) + "…";
    }

    public static String markdown(Report report) {
        StringBuilder out = new StringBuilder("# ATM Assist: not covered\n\n")
                .append(report.from().toString(), 0, 10).append(" to ")
                .append(report.to().toString(), 0, 10).append("\n\n");
        if (report.products().isEmpty()) {
            return out.append("No turns in this period.\n").toString();
        }
        out.append("| Product | Turns | Answered | Questions | Not covered | Refused | Errors | Cost per turn (USD) |\n")
                .append("| --- | --- | --- | --- | --- | --- | --- | --- |\n");
        for (ProductSummary product : report.products()) {
            double gaps = GAPS.stream().mapToDouble(product::rate).sum();
            out.append("| ").append(product.product()).append(" | ").append(product.turns())
                    .append(" | ").append(percent(product.rate("ANSWERED")))
                    .append(" | ").append(percent(product.rate("QUESTION")))
                    .append(" | ").append(percent(gaps))
                    .append(" | ").append(percent(product.rate("OUT_OF_SCOPE")))
                    .append(" | ").append(percent(product.rate("ERROR")))
                    .append(" | ").append(product.turns() == 0 ? "0" : product.cost()
                            .divide(BigDecimal.valueOf(product.turns()), 4, java.math.RoundingMode.HALF_UP)
                            .toPlainString())
                    .append(" |\n");
        }
        out.append("\nNot covered counts the fixed \"not covered\" reply, answers that failed the check"
                + " twice, and turns that hit a limit. Refused is the fixed out-of-scope reply. Errors are turns that failed, such as when Gemini"
                + " was unavailable: the portal's rules agent answered those, and they are not gaps.\n");
        for (ProductSummary product : report.products()) {
            if (product.gaps().isEmpty()) {
                continue;
            }
            out.append("\n## ").append(product.product()).append(": questions to cover\n\n");
            for (Turn gap : product.gaps()) {
                out.append("- ").append(gap.question().isEmpty() ? "(no text)" : gap.question())
                        .append(" — ").append(gap.outcome()).append(", `").append(gap.runId()).append("`\n");
            }
        }
        return out.toString();
    }

    private static String percent(double rate) {
        return Math.round(rate * 100) + "%";
    }
}

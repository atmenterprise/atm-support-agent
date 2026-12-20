package uk.appsthatmatter.atm.agents.graph;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.AssistResponse;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.guardrails.AnswerCheck;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.atm.agents.guardrails.Progress;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.atm.agents.ops.RunCost;
import uk.appsthatmatter.atm.agents.ops.RunRetention;
import uk.appsthatmatter.atm.agents.ops.Telemetry;
import uk.appsthatmatter.langbraid.core.agent.Graph;
import uk.appsthatmatter.langbraid.core.agent.RunOptions;
import uk.appsthatmatter.langbraid.core.journal.ConflictException;
import uk.appsthatmatter.langbraid.core.run.AgentException;
import uk.appsthatmatter.langbraid.core.run.RunId;
import uk.appsthatmatter.langbraid.core.run.RunResult;
import uk.appsthatmatter.langbraid.core.run.Usage;

/** Answers one ATM Assist turn by running the graph in-process. */
public final class AssistService {

    private static final Logger LOG = LoggerFactory.getLogger(AssistService.class);

    private final AssistGraph graphs;
    private final AnswerCheck answerCheck;
    private final Refusals refusals;
    private final GuardrailEvents events;
    private final Set<String> enabled;
    private final Telemetry telemetry;
    private final Optional<RunRetention> retention;

    public AssistService(AssistGraph graphs, AnswerCheck answerCheck, Refusals refusals,
            GuardrailEvents events, Set<String> enabled, Telemetry telemetry,
            Optional<RunRetention> retention) {
        this.graphs = graphs;
        this.answerCheck = answerCheck;
        this.refusals = refusals;
        this.events = events;
        this.enabled = Set.copyOf(enabled);
        this.telemetry = telemetry;
        this.retention = retention;
    }

    /**
     * What a turn produced: the answer for the portal, and what the evaluation sets look at.
     *
     * @param state the graph's final state, or null if the turn hit a limit
     * @param cost what the turn's model calls cost, if every model has a price
     */
    public record TurnResult(
            AssistResponse response,
            Outcome outcome,
            String product,
            AssistTurn state,
            Set<String> sectionsRead,
            Set<String> skillsLoaded,
            Usage usage,
            Optional<BigDecimal> cost,
            Duration duration) {}

    public TurnResult answer(AssistRequest request) {
        return answer(request, Progress.NONE);
    }

    /** @param progress told what the turn is doing as it happens; a step is never told twice in a row */
    public TurnResult answer(AssistRequest request, Progress progress) {
        Progress steps = distinct(progress);
        retention.ifPresent(RunRetention::sweepIfDue);
        long started = System.nanoTime();
        Router.Decision decision = Router.decide(request, enabled, refusals.text(Refusals.STILL_STUCK));
        Map<String, Turn> turns = new LinkedHashMap<>();
        List<AssistRequest.Attachment> attachments = request.messages().stream()
                .filter(AssistRequest.ChatMessage::fromCustomer)
                .flatMap(message -> message.attachments().stream())
                .filter(attachment -> !attachment.id().isEmpty())
                .toList();
        enabled.forEach(id -> turns.put(id, new Turn(Product.get(id), events, attachments, steps)));
        Graph<AssistTurn> graph = graphs.build(turns, decision.escalation(), steps);
        // The product may change in the graph, when triage chooses one.
        Turn turn = turns.get(decision.product());

        RunId runId = runId(request);
        RunResult<AssistTurn> result;
        try {
            result = run(graph, request, runId);
        } catch (ConflictException e) {
            // The same session and turn number ran before, for example after a portal retry.
            runId = new RunId(runId.value() + "-" + Integer.toString(
                    ThreadLocalRandom.current().nextInt(36 * 36 * 36 * 36), 36));
            result = runOrLimit(graph, request, runId, decision);
        } catch (AgentException e) {
            result = limitOrThrow(e, runId, decision);
        }
        Duration took = Duration.ofNanos(System.nanoTime() - started);
        Optional<BigDecimal> cost = RunCost.of(graph, runId);

        if (result == null) {
            return limitReached(request, decision, runId, turn, Usage.NONE, cost, took);
        }
        RunId id = runId;
        return switch (result) {
            case RunResult.Completed<AssistTurn> done -> {
                AssistTurn state = done.output();
                Outcome outcome = state.outcome().orElseThrow();
                switch (outcome) {
                    case OUT_OF_SCOPE -> events.record(state.product(), Reason.OUT_OF_SCOPE, "");
                    case NOT_COVERED, FAILED_CHECK ->
                            events.record(state.product(), Reason.NOT_COVERED, outcome.name());
                    default -> { }
                }
                finished(id, state.product(), state.escalation(), outcome, done.usage(), cost, took);
                yield new TurnResult(AssistResponse.of(state.result().orElseThrow(), id.value()),
                        outcome, state.product(), state,
                        sections(turns, state.product()), skills(turns, state.product()),
                        done.usage(), cost, took);
            }
            case RunResult.LimitReached<AssistTurn> stopped ->
                    limitReached(request, decision, id, turn, stopped.usage(), cost, took);
            case RunResult.AwaitingDecision<AssistTurn> waiting ->
                    throw new IllegalStateException("The graph has no approvals, but run "
                            + id + " is waiting for one");
            case RunResult.Cancelled<AssistTurn> cancelled ->
                    throw new IllegalStateException("Run " + id + " was cancelled");
        };
    }

    /**
     * A turn's run, for staff: its LangBraid run record (with the bots' runs, the sections and
     * skills they read and every model and tool call) and the graph drawn with the path it took.
     *
     * @param record the run record as JSON
     */
    public record RunView(String runId, String record, String mermaid) {}

    /** Only ids this service makes are looked up: {@code assist/<session>/<turn>[-<suffix>]}. */
    static final java.util.regex.Pattern RUN_ID =
            java.util.regex.Pattern.compile("^assist/[A-Za-z0-9-]{1,64}/\\d{1,6}(-[a-z0-9]{1,8})?$");

    public Optional<RunView> run(String id) {
        if (id == null || !RUN_ID.matcher(id).matches()) {
            return Optional.empty();
        }
        Graph<AssistTurn> graph = readerGraph();
        try {
            var record = graph.runRecord(new RunId(id));
            return Optional.of(new RunView(id, record.toJson(), graph.toMermaid(record)));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Reads run records for many turns with one graph: for reports. */
    public java.util.function.Function<String, Optional<String>> records() {
        Graph<AssistTurn> graph = readerGraph();
        return id -> {
            if (id == null || !RUN_ID.matcher(id).matches()) {
                return Optional.empty();
            }
            try {
                return Optional.of(graph.runRecord(new RunId(id)).toJson());
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        };
    }

    /** A graph that only reads runs from the store. */
    private Graph<AssistTurn> readerGraph() {
        Map<String, Turn> turns = new LinkedHashMap<>();
        enabled.forEach(product -> turns.put(product, new Turn(Product.get(product), events)));
        return graphs.build(turns, 0);
    }

    /** Leaves out a step that repeats the one before, such as a second search in a row. */
    static Progress distinct(Progress progress) {
        if (progress == Progress.NONE) {
            return progress;
        }
        String[] last = {null};
        return (kind, label) -> {
            synchronized (last) {
                if (label.equals(last[0])) {
                    return;
                }
                last[0] = label;
                progress.step(kind, label);
            }
        };
    }

    private static Set<String> sections(Map<String, Turn> turns, String product) {
        Turn turn = turns.get(product);
        return turn == null ? Set.of() : turn.ledger().sections();
    }

    private static Set<String> skills(Map<String, Turn> turns, String product) {
        Turn turn = turns.get(product);
        return turn == null ? Set.of() : turn.ledger().skills();
    }

    private static RunResult<AssistTurn> run(Graph<AssistTurn> graph, AssistRequest request, RunId runId) {
        return graph.run(AssistTurn.start(request), RunOptions.defaults().withRunId(runId));
    }

    private RunResult<AssistTurn> runOrLimit(Graph<AssistTurn> graph, AssistRequest request,
            RunId runId, Router.Decision decision) {
        try {
            return run(graph, request, runId);
        } catch (AgentException e) {
            return limitOrThrow(e, runId, decision);
        }
    }

    /** Null if the run stopped at a limit; otherwise the run failed, and so does the turn. */
    private RunResult<AssistTurn> limitOrThrow(AgentException e, RunId runId, Router.Decision decision) {
        if (reachedLimit(e)) {
            return null;
        }
        LOG.warn("turn run={} product={} failed: {}", runId, decision.product(), e.getMessage());
        throw e;
    }

    private TurnResult limitReached(AssistRequest request, Router.Decision decision, RunId runId,
            Turn turn, Usage usage, Optional<BigDecimal> cost, Duration took) {
        String product = decision.product();
        events.record(product, Reason.TURN_LIMIT, "");
        finished(runId, product, decision.escalation(), Outcome.TURN_LIMIT, usage, cost, took);
        AssistAnswer answer = answerCheck.fixed(Refusals.TURN_LIMIT,
                Product.find(product).orElse(null), request, DraftPatch.EMPTY);
        return new TurnResult(AssistResponse.of(answer, runId.value()), Outcome.TURN_LIMIT,
                product, null,
                turn == null ? Set.of() : turn.ledger().sections(),
                turn == null ? Set.of() : turn.ledger().skills(),
                usage, cost, took);
    }

    private void finished(RunId runId, String product, int escalation, Outcome outcome,
            Usage usage, Optional<BigDecimal> cost, Duration took) {
        telemetry.turn(product, outcome, cost, took);
        LOG.info("turn run={} product={} escalation={} outcome={} tokens={} cost={} ms={}", runId,
                product, escalation, outcome, usage.totalTokens(),
                cost.map(BigDecimal::toPlainString).orElse("unknown"), took.toMillis());
    }

    /** {@code assist/<session id>/<turn>}, so staff can find a turn's run from its ticket. */
    static RunId runId(AssistRequest request) {
        String session = request.session().id().replaceAll("[^A-Za-z0-9-]", "");
        if (session.length() > 64) {
            session = session.substring(0, 64);
        }
        return new RunId("assist/" + (session.isEmpty() ? "anonymous" : session) + "/"
                + request.turnNumber());
    }

    /** An agent node that hits its model-call, cost or time limit fails the graph's step. */
    private static boolean reachedLimit(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message != null && message.contains("reached its limit")) {
                return true;
            }
        }
        return false;
    }
}

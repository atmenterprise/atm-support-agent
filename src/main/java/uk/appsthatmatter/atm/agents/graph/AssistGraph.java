package uk.appsthatmatter.atm.agents.graph;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.bots.BotFactory;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.atm.agents.guardrails.AnswerCheck;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.atm.agents.guardrails.Refusals;
import uk.appsthatmatter.atm.agents.guardrails.Turn;
import uk.appsthatmatter.langbraid.core.agent.Graph;
import uk.appsthatmatter.langbraid.core.agent.GraphBuilder;
import uk.appsthatmatter.langbraid.core.journal.RunStore;
import uk.appsthatmatter.langbraid.core.observe.RunObserver;
import uk.appsthatmatter.langbraid.core.run.Limits;
import uk.appsthatmatter.langbraid.core.tool.ToolEffect;

/**
 * The "atm-assist" graph:
 *
 * <pre>
 * route ─► ask_product | not_ready | &lt;product bot&gt; ─► check ─► END
 *                                        ▲                │
 *                                        └── at most 2 ───┘
 * </pre>
 *
 * Built for each turn, because each bot's tools are bound to the turn's ledger. Every turn's
 * runs go to the same store.
 */
public final class AssistGraph {

    public static final String NAME = "atm-assist";
    static final int MAX_REPAIRS = 2;

    private final BotFactory bots;
    private final AnswerCheck answerCheck;
    private final Refusals refusals;
    private final GuardrailEvents events;
    private final List<String> enabled;
    private final RunStore store;
    private final Optional<RunObserver> observer;

    /**
     * @param store where every graph and bot run is journalled: PostgreSQL in production
     * @param observer reports runs to telemetry, if it's on
     */
    public AssistGraph(BotFactory bots, AnswerCheck answerCheck, Refusals refusals,
            GuardrailEvents events, List<String> enabled, RunStore store,
            Optional<RunObserver> observer) {
        this.bots = bots;
        this.answerCheck = answerCheck;
        this.refusals = refusals;
        this.events = events;
        this.enabled = List.copyOf(enabled);
        this.store = store;
        this.observer = observer;
    }

    /**
     * @param turns one {@link Turn} per enabled product
     * @param escalation the level {@link Router} worked out, which chooses the bots' models
     */
    public Graph<AssistTurn> build(Map<String, Turn> turns, int escalation) {
        List<String> targets = new ArrayList<>(enabled);
        targets.add(Router.ASK_PRODUCT);
        targets.add(Router.NOT_READY);

        GraphBuilder<AssistTurn> graph = Graph.builder(NAME, AssistTurn.class)
                .store(store)
                .step("route", ToolEffect.READ_ONLY, this::route)
                .step(Router.ASK_PRODUCT, ToolEffect.READ_ONLY, this::askProduct)
                .step(Router.NOT_READY, ToolEffect.READ_ONLY, this::notReady)
                .step("check", ToolEffect.READ_ONLY, state -> check(state, turns))
                .start("route")
                .route("route", this::next, targets.toArray(String[]::new))
                .edge(Router.ASK_PRODUCT, Graph.END)
                .edge(Router.NOT_READY, Graph.END);
        for (String id : enabled) {
            graph.agent(id, bots.bot(Product.get(id), escalation, turns.get(id)),
                    TurnPrompt::render, AssistTurn::answered);
            graph.edge(id, "check");
        }
        List<String> checkTargets = new ArrayList<>(enabled);
        checkTargets.add(Graph.END);
        observer.ifPresent(graph::observer);
        return graph
                .route("check", state -> state.result().isPresent() ? Graph.END : state.product(),
                        checkTargets.toArray(String[]::new))
                .maxSteps(8)
                .limits(Limits.defaults()
                        .withMaxModelCalls(escalation > 0 ? 24 : 14)
                        .withMaxDuration(Duration.ofSeconds(42)))
                .build();
    }

    /** The decision {@link Router} made, for the given request. */
    private AssistTurn route(AssistTurn state) {
        Router.Decision decision = Router.decide(state.request(), java.util.Set.copyOf(enabled),
                refusals.text(Refusals.STILL_STUCK));
        return state.routed(decision.product(), decision.escalation());
    }

    private String next(AssistTurn state) {
        if (state.product().isEmpty()) {
            return Router.ASK_PRODUCT;
        }
        return enabled.contains(state.product()) ? state.product() : Router.NOT_READY;
    }

    private AssistTurn askProduct(AssistTurn state) {
        List<QuickReply> replies = new ArrayList<>();
        state.request().products().stream().limit(5).forEach(product -> replies.add(
                QuickReply.setting(product.name(), DraftPatch.product(product.id()))));
        replies.add(QuickReply.action(refusals.text(Refusals.CREATE_TICKET), QuickReply.CREATE));
        AssistAnswer answer = new AssistAnswer(refusals.text(Refusals.ASK_PRODUCT),
                DraftPatch.EMPTY, List.of(), replies);
        return state.finished(answer, Outcome.ASK_PRODUCT);
    }

    private AssistTurn notReady(AssistTurn state) {
        Product product = Product.get(state.product());
        return state.finished(answerCheck.fixed(Refusals.NOT_READY, product, state.request(),
                DraftPatch.product(product.id())), Outcome.NOT_READY);
    }

    private AssistTurn check(AssistTurn state, Map<String, Turn> turns) {
        Product product = Product.get(state.product());
        Turn turn = turns.get(product.id());
        AnswerCheck.Verdict verdict = answerCheck.check(
                state.answer().orElseThrow(), state.request(), product, turn.ledger());
        return switch (verdict) {
            case AnswerCheck.Verdict.Accepted accepted ->
                    state.finished(accepted.answer(), accepted.outcome());
            case AnswerCheck.Verdict.Rejected rejected -> {
                events.record(product.id(), Reason.FAILED_CHECK,
                        rejected.problems().size() + " problem(s)");
                if (state.repairs() < MAX_REPAIRS) {
                    yield state.rejected(rejected.problems());
                }
                yield state.finished(answerCheck.fixed(Refusals.NOT_COVERED, product,
                        state.request(), DraftPatch.EMPTY), Outcome.FAILED_CHECK);
            }
        };
    }
}

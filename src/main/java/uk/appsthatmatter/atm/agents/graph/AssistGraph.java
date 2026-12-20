package uk.appsthatmatter.atm.agents.graph;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.bots.BotFactory;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.bots.Triage;
import uk.appsthatmatter.atm.agents.bots.TriageAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.atm.agents.guardrails.AnswerCheck;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents;
import uk.appsthatmatter.atm.agents.guardrails.GuardrailEvents.Reason;
import uk.appsthatmatter.atm.agents.guardrails.Progress;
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
 *   │                                    ▲                │
 *   │                                    └── at most 2 ───┘
 *   └─► triage ─► &lt;product bot&gt; | ask_product | not_ready | out_of_scope
 * </pre>
 *
 * Triage runs only when the router can't tell the product and a triage model is configured.
 *
 * Built for each turn, because each bot's tools are bound to the turn's ledger. Every turn's
 * runs go to the same store.
 */
public final class AssistGraph {

    public static final String NAME = "atm-assist";
    public static final String TRIAGE = "triage";
    public static final String OUT_OF_SCOPE = "out_of_scope";
    static final int MAX_REPAIRS = 2;

    private final BotFactory bots;
    private final AnswerCheck answerCheck;
    private final Refusals refusals;
    private final GuardrailEvents events;
    private final List<String> enabled;
    private final RunStore store;
    private final Optional<RunObserver> observer;
    private final Optional<Triage> triage;

    /**
     * @param store where every graph and bot run is journalled: PostgreSQL in production
     * @param observer reports runs to telemetry, if it's on
     * @param triage chooses a product when the router can't; without it the customer is asked
     */
    public AssistGraph(BotFactory bots, AnswerCheck answerCheck, Refusals refusals,
            GuardrailEvents events, List<String> enabled, RunStore store,
            Optional<RunObserver> observer, Optional<Triage> triage) {
        this.bots = bots;
        this.answerCheck = answerCheck;
        this.refusals = refusals;
        this.events = events;
        this.enabled = List.copyOf(enabled);
        this.store = store;
        this.observer = observer;
        this.triage = triage;
    }

    /**
     * @param turns one {@link Turn} per enabled product
     * @param escalation the level {@link Router} worked out, which chooses the bots' models
     */
    public Graph<AssistTurn> build(Map<String, Turn> turns, int escalation) {
        return build(turns, escalation, Progress.NONE);
    }

    /**
     * @param turns one {@link Turn} per enabled product
     * @param escalation the level {@link Router} worked out, which chooses the bots' models
     * @param progress told when triage, a bot and the check start, for the customer to see
     */
    public Graph<AssistTurn> build(Map<String, Turn> turns, int escalation, Progress progress) {
        List<String> targets = new ArrayList<>(enabled);
        targets.add(Router.ASK_PRODUCT);
        targets.add(Router.NOT_READY);
        triage.ifPresent(ignored -> targets.add(TRIAGE));

        GraphBuilder<AssistTurn> graph = Graph.builder(NAME, AssistTurn.class)
                .store(store)
                .step("route", ToolEffect.READ_ONLY, this::route)
                .step(Router.ASK_PRODUCT, ToolEffect.READ_ONLY, this::askProduct)
                .step(Router.NOT_READY, ToolEffect.READ_ONLY, this::notReady)
                .step("check", ToolEffect.READ_ONLY, state -> {
                    progress.step(Progress.Kind.CHECK, "Checking the answer against the documentation");
                    return check(state, turns);
                })
                .start("route")
                .route("route", this::next, targets.toArray(String[]::new))
                .edge(Router.ASK_PRODUCT, Graph.END)
                .edge(Router.NOT_READY, Graph.END);
        triage.ifPresent(node -> {
            List<String> afterTriage = new ArrayList<>(enabled);
            afterTriage.addAll(List.of(Router.ASK_PRODUCT, Router.NOT_READY, OUT_OF_SCOPE));
            graph.agent(TRIAGE, node.agent(), state -> {
                        progress.step(Progress.Kind.THINK, "Working out which product this is about");
                        return Triage.render(state.request());
                    },
                            AssistTurn::triaged)
                    .route(TRIAGE, this::afterTriage, afterTriage.toArray(String[]::new))
                    .step(OUT_OF_SCOPE, ToolEffect.READ_ONLY, this::outOfScope)
                    .edge(OUT_OF_SCOPE, Graph.END);
        });
        for (String id : enabled) {
            Product product = Product.get(id);
            Turn turn = turns.get(id);
            graph.agent(id, bots.bot(product, escalation, turn),
                    state -> {
                        progress.step(Progress.Kind.THINK, thinking(product, state));
                        return TurnPrompt.render(state)
                                + bots.escalationNote(product, state.escalation(), turn);
                    },
                    AssistTurn::answered);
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

    /** What the customer sees when a bot starts. */
    static String thinking(Product product, AssistTurn state) {
        if (state.repairs() > 0) {
            return "Improving the answer";
        }
        if (product.isCompany()) {
            return "Looking into your question about Apps That Matter";
        }
        return state.escalation() > 0
                ? "Taking a closer look at your " + product.name() + " problem"
                : "Looking into your " + product.name() + " question";
    }

    /** The decision {@link Router} made, for the given request. */
    private AssistTurn route(AssistTurn state) {
        Router.Decision decision = Router.decide(state.request(), java.util.Set.copyOf(enabled),
                refusals.text(Refusals.STILL_STUCK));
        return state.routed(decision.product(), decision.escalation());
    }

    private String next(AssistTurn state) {
        if (state.product().isEmpty()) {
            return triage.isPresent() ? TRIAGE : Router.ASK_PRODUCT;
        }
        return enabled.contains(state.product()) ? state.product() : Router.NOT_READY;
    }

    private String afterTriage(AssistTurn state) {
        TriageAnswer decision = state.triage().orElseThrow();
        return switch (decision.kind()) {
            case OUT_OF_SCOPE -> OUT_OF_SCOPE;
            case UNCLEAR -> Router.ASK_PRODUCT;
            case PRODUCT -> enabled.contains(state.product()) ? state.product()
                    // Without the company bot, the customer is asked for the product, as before.
                    : state.product().equals(Product.COMPANY_ID) ? Router.ASK_PRODUCT
                    : Router.NOT_READY;
        };
    }

    private AssistTurn outOfScope(AssistTurn state) {
        return state.finished(answerCheck.fixed(Refusals.OUT_OF_SCOPE, null, state.request(),
                DraftPatch.EMPTY), Outcome.OUT_OF_SCOPE);
    }

    /**
     * Sets the draft's product to the one the turn was routed to, when the customer hasn't chosen
     * one, so a ticket made from the conversation lands with the right team.
     */
    private static AssistAnswer withProduct(AssistAnswer answer, AssistTurn state) {
        AssistRequest request = state.request();
        if (!request.draft().product().isBlank() || request.lockedFields().contains("product")
                || answer.draft().product().isPresent()
                || request.products().stream().noneMatch(info -> info.id().equals(state.product()))) {
            return answer;
        }
        return new AssistAnswer(answer.reply(), answer.draft().withProduct(Optional.of(state.product())),
                answer.suggestions(), answer.quickReplies());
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
                state.answer().orElseThrow(), state.request(), product, turn.ledger(),
                state.escalation());
        return switch (verdict) {
            case AnswerCheck.Verdict.Accepted accepted ->
                    state.finished(withProduct(accepted.answer(), state), accepted.outcome());
            case AnswerCheck.Verdict.Rejected rejected -> {
                events.record(product.id(), Reason.FAILED_CHECK,
                        rejected.problems().size() + " problem(s)");
                if (state.repairs() < MAX_REPAIRS) {
                    yield state.rejected(rejected.problems());
                }
                yield state.finished(withProduct(answerCheck.fixed(Refusals.NOT_COVERED, product,
                        state.request(), DraftPatch.EMPTY), state), Outcome.FAILED_CHECK);
            }
        };
    }
}

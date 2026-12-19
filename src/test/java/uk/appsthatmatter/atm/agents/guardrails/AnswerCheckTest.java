package uk.appsthatmatter.atm.agents.guardrails;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.bots.BotAnswer;
import uk.appsthatmatter.atm.agents.bots.BotAnswer.Kind;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeBase;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;

class AnswerCheckTest {

    static final String BUILD = "langbraid/troubleshooting#agent-fails-to-build-does-not-support-them";
    static final String LIMIT = "langbraid/troubleshooting#run-ends-with-limitreached";

    private final Refusals refusals = Refusals.load(Path.of("prompts/refusals.md"));
    private final AnswerCheck check = new AnswerCheck(
            KnowledgeBase.load(TestSupport.resource("kb"), Product.folders()),
            SkillCatalog.load(TestSupport.resource("skills-ok"), Product.folders()),
            refusals);
    private final AssistRequest request = TestSupport.langbraidRequest();
    private final Product langbraid = Product.get("langbraid");

    @Test
    void acceptsAGroundedAnswerAndAddsTheFollowUps() {
        SourceLedger ledger = ledger(BUILD);
        AssistAnswer answer = accepted(new BotAnswer(Kind.ANSWER,
                "Choose a model that supports tools. See https://docs.example.test/langbraid/faq.",
                Optional.empty(), List.of("langbraid-getting-started", "made-up-slug"),
                List.of(QuickReply.of("Which model?")), List.of(BUILD)), ledger, Outcome.ANSWERED);
        assertEquals(List.of("langbraid-getting-started"), answer.suggestions());
        assertEquals(List.of("Which model?", "That fixed it", "Still stuck"),
                answer.quickReplies().stream().map(QuickReply::label).toList());
        assertEquals(Optional.of("resolve"), answer.quickReplies().get(1).action());
    }

    @Test
    void rejectsAnAnswerWithoutSources() {
        assertProblem(answer(Kind.ANSWER, "Use a tools model.", List.of()), ledger(BUILD),
                "must list in sources");
    }

    @Test
    void rejectsASourceTheBotDidNotRead() {
        assertProblem(answer(Kind.ANSWER, "Use a tools model.", List.of(BUILD, LIMIT)), ledger(BUILD),
                "Source " + LIMIT + " was not returned");
        assertProblem(answer(Kind.ANSWER, "Follow the skill.", List.of("skill:provider-setup")),
                ledger(BUILD), "skill:provider-setup was not returned");
    }

    @Test
    void allowsAQuestionWithoutSources() {
        accepted(answer(Kind.QUESTION, "Which LangBraid version are you on?", List.of()),
                ledger(), Outcome.QUESTION);
    }

    @Test
    void allowsOnlyGroundedLinks() {
        SourceLedger ledger = ledger(LIMIT + "/cost-limits", "_shared/help#where-to-report-bugs");
        accepted(answer(Kind.ANSWER, "See https://docs.example.test/langbraid/prices and"
                + " [the guide](https://docs.example.test/langbraid/errors#limits), the article"
                + " https://support.example.com/kb/koonj-copy-or-purge, or report it at"
                + " https://github.com/example/langbraid/issues.",
                List.of(LIMIT + "/cost-limits")), ledger, Outcome.ANSWERED);

        assertProblem(answer(Kind.ANSWER, "Ask on https://stackoverflow.com/questions/1.",
                List.of(LIMIT + "/cost-limits")), ledger, "https://stackoverflow.com/questions/1");
        assertProblem(answer(Kind.QUESTION, "Is it https://github.com/other/repo/issues/9?",
                List.of()), ledger, "https://github.com/other/repo/issues/9");
    }

    @Test
    void allowsGithubLinksTheCustomerGave() {
        AssistRequest withLink = TestSupport.request("langbraid",
                "Same as https://github.com/atmenterprise/langbraid/issues/42 I think");
        var verdict = check.check(answer(Kind.QUESTION,
                "Thanks, I added https://github.com/atmenterprise/langbraid/issues/42 to the ticket.",
                List.of()), withLink, langbraid, ledger());
        assertInstanceOf(AnswerCheck.Verdict.Accepted.class, verdict);
    }

    @Test
    void rejectsVersionsNobodyMentioned() {
        accepted(answer(Kind.ANSWER, "This was fixed in 0.1.1, and 0.1.0 is the release you have.",
                List.of(LIMIT)), ledger(LIMIT), Outcome.ANSWERED);
        assertProblem(answer(Kind.ANSWER, "Upgrade to 0.3.2 to fix it.", List.of(LIMIT)),
                ledger(LIMIT), "Version 0.3.2");
        assertEquals(List.of(), List.copyOf(AnswerCheck.versions("Connect to 127.0.0.1 on port 80.")));
    }

    @Test
    void rejectsSecrets() {
        assertProblem(answer(Kind.QUESTION, "Your key AIzaSyA1234567890abcdefghijklmnopqrstuv is set.",
                List.of()), ledger(), "looks like a key");
        assertProblem(answer(Kind.QUESTION, "Set password: hunter2hunter2 in the config.", List.of()),
                ledger(), "looks like a key");
        accepted(answer(Kind.QUESTION, "Is GEMINI_API_KEY set in the environment? Don't paste it.",
                List.of()), ledger(), Outcome.QUESTION);
    }

    @Test
    void replacesRefusalsWithTheFixedTexts() {
        AssistAnswer out = accepted(answer(Kind.OUT_OF_SCOPE, "Sure, here's a poem!", List.of()),
                ledger(), Outcome.OUT_OF_SCOPE);
        assertEquals(refusals.text(Refusals.OUT_OF_SCOPE), out.reply());
        assertEquals(Optional.of("create"), out.quickReplies().getFirst().action());

        AssistAnswer notCovered = accepted(answer(Kind.NOT_COVERED, "Probably use Mistral.", List.of()),
                ledger(), Outcome.NOT_COVERED);
        assertEquals(refusals.text(Refusals.NOT_COVERED), notCovered.reply());
    }

    @Test
    void appliesThePortalsDraftRulesAndLeavesLockedFieldsAlone() {
        DraftPatch patch = new DraftPatch(Optional.of("acme"), Optional.of("0.1.0"),
                Optional.of("bug"), Optional.of("high"), Optional.of("x".repeat(200)),
                Optional.of("Builds fail."),
                Optional.of(List.of("https://github.com/a/b/issues/1", "https://example.com/1")));
        AssistAnswer out = accepted(new BotAnswer(Kind.QUESTION, "Which model?", Optional.of(patch),
                List.of(), List.of(), List.of()), ledger(), Outcome.QUESTION);
        DraftPatch draft = out.draft();
        assertEquals(Optional.empty(), draft.product(), "not an active product");
        assertEquals(Optional.of("0.1.0"), draft.version());
        assertEquals(Optional.empty(), draft.type(), "not a known type");
        assertEquals(Optional.empty(), draft.severity(), "locked by the customer");
        assertEquals(160, draft.summary().orElseThrow().length());
        assertEquals(Optional.of(List.of("https://github.com/a/b/issues/1")), draft.githubLinks());
    }

    private AssistAnswer accepted(BotAnswer answer, SourceLedger ledger, Outcome outcome) {
        var verdict = check.check(answer, request, langbraid, ledger);
        var accepted = assertInstanceOf(AnswerCheck.Verdict.Accepted.class, verdict,
                () -> verdict.toString());
        assertEquals(outcome, accepted.outcome());
        return accepted.answer();
    }

    private void assertProblem(BotAnswer answer, SourceLedger ledger, String expected) {
        var verdict = check.check(answer, request, langbraid, ledger);
        var rejected = assertInstanceOf(AnswerCheck.Verdict.Rejected.class, verdict);
        assertTrue(rejected.problems().stream().anyMatch(problem -> problem.contains(expected)),
                rejected.problems().toString());
        assertFalse(rejected.problems().isEmpty());
    }

    private static BotAnswer answer(Kind kind, String reply, List<String> sources) {
        return new BotAnswer(kind, reply, Optional.empty(), List.of(), List.of(), sources);
    }

    private static SourceLedger ledger(String... sections) {
        SourceLedger ledger = new SourceLedger();
        for (String section : sections) {
            ledger.section(section);
        }
        return ledger;
    }
}

package uk.appsthatmatter.atm.agents.guardrails;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uk.appsthatmatter.atm.agents.bots.BotAnswer;
import uk.appsthatmatter.atm.agents.bots.Outcome;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.contract.AssistAnswer;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeBase;
import uk.appsthatmatter.atm.agents.knowledge.Section;
import uk.appsthatmatter.atm.agents.skills.SkillCatalog;

/**
 * The output guardrails, run by the graph's {@code check} step on every bot answer.
 *
 * <ul>
 *   <li><b>Grounding.</b> An answer cites at least one source, and every source was returned by a
 *       tool this turn.</li>
 *   <li><b>Links.</b> Every URL is a source link or a link inside a section read this turn, a
 *       knowledge base article, or a GitHub link the customer gave.</li>
 *   <li><b>Versions.</b> Every version number appears in the request or in what the bot read.</li>
 *   <li><b>Secrets.</b> Nothing shaped like a key, token or password.</li>
 *   <li><b>Portal rules.</b> As {@link PortalRules}; locked fields are left alone.</li>
 * </ul>
 *
 * <p>Refusals and "not covered" replies are replaced with fixed texts.
 */
public final class AnswerCheck {

    private static final Pattern URL = Pattern.compile("https?://[^\\s<>()\\[\\]\"'`]+");
    private static final Pattern VERSION =
            Pattern.compile("(?<![\\d.])v?(\\d+\\.\\d+(?:\\.\\d+)?(?:-[A-Za-z0-9.]+)?)(?![\\d.]*\\d)");
    private static final List<Pattern> SECRETS = List.of(
            Pattern.compile("AIza[0-9A-Za-z_-]{35}"),
            Pattern.compile("\\bsk-[A-Za-z0-9_-]{20,}"),
            Pattern.compile("\\b(AKIA|ASIA)[0-9A-Z]{16}\\b"),
            Pattern.compile("\\bgh[pousr]_[A-Za-z0-9]{30,}"),
            Pattern.compile("\\bgithub_pat_[A-Za-z0-9_]{30,}"),
            Pattern.compile("\\bxox[baprs]-[A-Za-z0-9-]{10,}"),
            Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----"),
            Pattern.compile("(?i)\\bbearer\\s+[A-Za-z0-9._~+/-]{24,}"),
            Pattern.compile("(?i)\\b(password|passwd|secret|api[_-]?key|token)\\s*[:=]\\s*"
                    + "[\"']?(?![\"'<{$]|\\*{3}|your|changeme|example|xxx)[^\\s\"']{8,}"));

    private final KnowledgeBase knowledge;
    private final SkillCatalog skills;
    private final Refusals refusals;

    public AnswerCheck(KnowledgeBase knowledge, SkillCatalog skills, Refusals refusals) {
        this.knowledge = knowledge;
        this.skills = skills;
        this.refusals = refusals;
    }

    public sealed interface Verdict {
        record Accepted(AssistAnswer answer, Outcome outcome) implements Verdict {}

        record Rejected(List<String> problems) implements Verdict {}
    }

    public Verdict check(BotAnswer answer, AssistRequest request, Product product, SourceLedger ledger) {
        return check(answer, request, product, ledger, 0);
    }

    /**
     * @param escalation at level 2 the draft must have a summary and description, and the answer
     *     offers "Create the ticket" instead of "Still stuck"
     */
    public Verdict check(BotAnswer answer, AssistRequest request, Product product, SourceLedger ledger,
            int escalation) {
        List<String> problems = new ArrayList<>();
        DraftPatch patch = answer.draft().orElse(DraftPatch.EMPTY);
        secrets(answer.reply(), patch, problems);

        switch (answer.kind()) {
            case OUT_OF_SCOPE, NOT_COVERED -> {
                if (!problems.isEmpty()) {
                    return new Verdict.Rejected(problems);
                }
                boolean outOfScope = answer.kind() == BotAnswer.Kind.OUT_OF_SCOPE;
                return new Verdict.Accepted(fixed(
                        outOfScope ? Refusals.OUT_OF_SCOPE : Refusals.NOT_COVERED,
                        product, request, PortalRules.cleanPatch(patch, request, true)),
                        outOfScope ? Outcome.OUT_OF_SCOPE : Outcome.NOT_COVERED);
            }
            case ANSWER, QUESTION -> { }
        }

        if (answer.reply().isBlank()) {
            problems.add("The reply is empty.");
        } else if (answer.reply().length() > PortalRules.MAX_REPLY) {
            problems.add("The reply is longer than " + PortalRules.MAX_REPLY + " characters.");
        }
        if (answer.kind() == BotAnswer.Kind.ANSWER && answer.sources().isEmpty()) {
            problems.add("An answer must list in sources the section ids or skills it is based on."
                    + " If nothing you read answers the question, use kind NOT_COVERED; to ask the"
                    + " customer for details, use kind QUESTION.");
        }
        for (String source : answer.sources()) {
            if (!ledger.contains(source)) {
                problems.add("Source " + source + " was not returned by a tool in this turn. Cite"
                        + " only ids from search_docs or read_section results, or skill:<name>.");
            }
        }
        Grounding grounding = grounding(request, ledger);
        String text = answer.reply() + "\n" + patch.summary().orElse("") + "\n"
                + patch.description().orElse("");
        for (String url : urls(text)) {
            if (!grounding.allowsLink(url)) {
                problems.add("The link " + url + " is not a source link of a section you read, a"
                        + " knowledge base article or a GitHub link the customer gave. Remove it.");
            }
        }
        for (String version : versions(answer.reply())) {
            if (!grounding.allowsVersion(version)) {
                problems.add("Version " + version + " is not in the request or in anything you"
                        + " read this turn. Don't state versions you haven't read.");
            }
        }
        boolean handOver = escalation >= 2;
        if (handOver) {
            Set<String> locked = Set.copyOf(request.lockedFields());
            if (!locked.contains("summary")
                    && patch.summary().orElse(request.draft().summary()).isBlank()) {
                problems.add("The customer is still stuck, so the ticket draft needs a summary.");
            }
            if (!locked.contains("description")
                    && patch.description().orElse(request.draft().description()).isBlank()) {
                problems.add("The customer is still stuck, so the ticket draft needs a description of"
                        + " what happens, what they expected and what was tried.");
            }
        }
        if (!problems.isEmpty()) {
            return new Verdict.Rejected(problems);
        }

        List<QuickReply> quickReplies = new ArrayList<>(answer.quickReplies());
        if (handOver) {
            quickReplies = withHandOver(quickReplies);
        } else if (answer.kind() == BotAnswer.Kind.ANSWER) {
            quickReplies = withFollowUps(quickReplies);
        }
        return new Verdict.Accepted(new AssistAnswer(
                answer.reply().strip(),
                PortalRules.cleanPatch(patch, request, true),
                PortalRules.cleanSuggestions(answer.suggestions(), request),
                PortalRules.cleanQuickReplies(quickReplies, request)),
                answer.kind() == BotAnswer.Kind.ANSWER ? Outcome.ANSWERED : Outcome.QUESTION);
    }

    /** A fixed reply, with the "Create the ticket" button. */
    public AssistAnswer fixed(String key, Product product, AssistRequest request, DraftPatch patch) {
        String name = product == null ? "" : product.name();
        return new AssistAnswer(refusals.text(key, name), patch, List.of(),
                List.of(QuickReply.action(refusals.text(Refusals.CREATE_TICKET), QuickReply.CREATE)));
    }

    /** At level 2: "Create the ticket" first, then "That fixed it"; no more "Still stuck". */
    private List<QuickReply> withHandOver(List<QuickReply> replies) {
        String stillStuck = refusals.text(Refusals.STILL_STUCK);
        List<QuickReply> own = new ArrayList<>(replies.stream()
                .filter(reply -> reply.action().isEmpty())
                .filter(reply -> !reply.label().equalsIgnoreCase(stillStuck))
                .toList());
        while (own.size() > 4) {
            own.removeLast();
        }
        own.addFirst(QuickReply.action(refusals.text(Refusals.CREATE_TICKET), QuickReply.CREATE));
        own.add(QuickReply.action(refusals.text(Refusals.FIXED_IT), QuickReply.RESOLVE));
        return own;
    }

    /** Adds "That fixed it" and "Still stuck" after an answer, keeping at most 6 buttons. */
    private List<QuickReply> withFollowUps(List<QuickReply> replies) {
        String fixedIt = refusals.text(Refusals.FIXED_IT);
        String stillStuck = refusals.text(Refusals.STILL_STUCK);
        List<QuickReply> own = new ArrayList<>(replies.stream()
                .filter(reply -> !reply.action().filter(QuickReply.RESOLVE::equals).isPresent())
                .filter(reply -> !reply.label().equalsIgnoreCase(stillStuck))
                .toList());
        while (own.size() > 4) {
            own.removeLast();
        }
        own.add(QuickReply.action(fixedIt, QuickReply.RESOLVE));
        own.add(QuickReply.of(stillStuck));
        return own;
    }

    private void secrets(String reply, DraftPatch patch, List<String> problems) {
        String text = reply + "\n" + patch.summary().orElse("") + "\n" + patch.description().orElse("");
        for (Pattern secret : SECRETS) {
            if (secret.matcher(text).find()) {
                problems.add("The answer contains something that looks like a key, token or"
                        + " password. Never repeat secrets; tell the customer to remove and rotate it.");
                return;
            }
        }
    }

    static Set<String> urls(String text) {
        Set<String> urls = new LinkedHashSet<>();
        Matcher matcher = URL.matcher(text);
        while (matcher.find()) {
            urls.add(matcher.group().replaceAll("[.,;:!?*_]+$", ""));
        }
        return urls;
    }

    static Set<String> versions(String text) {
        Set<String> versions = new LinkedHashSet<>();
        Matcher matcher = VERSION.matcher(URL.matcher(text).replaceAll(" "));
        while (matcher.find()) {
            versions.add(matcher.group(1));
        }
        return versions;
    }

    private Grounding grounding(AssistRequest request, SourceLedger ledger) {
        StringBuilder read = new StringBuilder();
        Set<String> links = new LinkedHashSet<>();
        for (String id : ledger.sections()) {
            Optional<Section> section = knowledge.section(id);
            section.ifPresent(found -> {
                read.append(found.text()).append('\n')
                        .append(String.join(" ", found.versions())).append('\n');
                if (!found.source().isEmpty()) {
                    links.add(normalise(found.source()));
                }
            });
        }
        for (String name : ledger.skills()) {
            skills.find(name, Product.folders()).ifPresent(skill -> {
                read.append(skill.body()).append('\n');
                skill.files().values().forEach(file -> read.append(file).append('\n'));
            });
        }
        urls(read.toString()).forEach(url -> links.add(normalise(url)));
        request.articles().forEach(article -> links.add(normalise(article.url())));

        StringBuilder customer = new StringBuilder();
        request.messages().stream()
                .filter(AssistRequest.ChatMessage::fromCustomer)
                .forEach(message -> customer.append(message.content()).append('\n'));
        Set<String> github = new LinkedHashSet<>();
        request.draft().githubLinks().forEach(link -> github.add(normalise(link)));
        urls(customer.toString()).stream()
                .filter(url -> PortalRules.GITHUB.matcher(url).matches())
                .forEach(url -> github.add(normalise(url)));
        links.addAll(github);

        Set<String> versions = new LinkedHashSet<>();
        request.products().forEach(product -> versions.addAll(product.versions()));
        versions.add(request.draft().version());
        versions.addAll(versions(read.toString()));
        versions.addAll(versions(customer.toString()));
        ledger.attachmentTexts().forEach(text -> versions.addAll(versions(text)));
        return new Grounding(links, versions);
    }

    private static String normalise(String url) {
        String out = url.strip();
        int hash = out.indexOf('#');
        if (hash >= 0) {
            out = out.substring(0, hash);
        }
        while (out.endsWith("/")) {
            out = out.substring(0, out.length() - 1);
        }
        return out.toLowerCase(Locale.ROOT);
    }

    private record Grounding(Set<String> links, Set<String> versions) {
        boolean allowsLink(String url) {
            return links.contains(normalise(url));
        }

        boolean allowsVersion(String version) {
            String bare = version.startsWith("v") ? version.substring(1) : version;
            return versions.contains(bare) || versions.contains(version);
        }
    }
}

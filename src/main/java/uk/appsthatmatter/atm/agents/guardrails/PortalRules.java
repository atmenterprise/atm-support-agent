package uk.appsthatmatter.atm.agents.guardrails;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.DraftPatch;
import uk.appsthatmatter.atm.agents.contract.QuickReply;

/**
 * The same rules as {@code cleanAnswer()} in the portal's server/assist/agent.js: invalid values
 * are dropped, as the portal would drop them. Also drops changes to fields the customer locked.
 */
public final class PortalRules {

    public static final int MAX_REPLY = 8_000;
    static final Set<String> TYPES = Set.of("question", "problem", "incident", "feature_request");
    static final Set<String> SEVERITIES = Set.of("low", "medium", "high", "critical");
    public static final Pattern GITHUB = Pattern.compile(
            "^https://github\\.com/[A-Za-z0-9-]+/[A-Za-z0-9._-]+/(issues|pull)/\\d+/?$");

    private PortalRules() {}

    public static DraftPatch cleanPatch(DraftPatch patch, AssistRequest request, boolean dropLocked) {
        Set<String> active = request.products().stream()
                .map(AssistRequest.ProductInfo::id)
                .collect(Collectors.toSet());
        Set<String> locked = dropLocked ? Set.copyOf(request.lockedFields()) : Set.of();
        return new DraftPatch(
                unlocked("product", locked, patch.product()
                        .filter(id -> id.isEmpty() || active.contains(id))),
                unlocked("version", locked, text(patch.version(), 40)),
                unlocked("type", locked, patch.type().filter(TYPES::contains)),
                unlocked("severity", locked, patch.severity().filter(SEVERITIES::contains)),
                unlocked("summary", locked, text(patch.summary(), 160)),
                unlocked("description", locked, text(patch.description(), 10_000)),
                unlocked("githubLinks", locked, patch.githubLinks().map(links -> links.stream()
                        .filter(link -> link != null && GITHUB.matcher(link).matches())
                        .limit(10)
                        .toList())));
    }

    public static List<String> cleanSuggestions(List<String> slugs, AssistRequest request) {
        Set<String> known = request.articles().stream()
                .map(AssistRequest.Article::slug)
                .collect(Collectors.toSet());
        return slugs.stream().filter(known::contains).distinct().limit(5).toList();
    }

    public static List<QuickReply> cleanQuickReplies(List<QuickReply> replies, AssistRequest request) {
        List<QuickReply> out = new ArrayList<>();
        for (QuickReply reply : replies) {
            Optional<String> label = text(Optional.ofNullable(reply.label()), 60);
            if (label.isEmpty() || label.get().isEmpty()) {
                continue;
            }
            Optional<String> action = reply.action()
                    .filter(value -> value.equals(QuickReply.RESOLVE) || value.equals(QuickReply.CREATE));
            Optional<DraftPatch> set = reply.set()
                    .map(patch -> cleanPatch(patch, request, false))
                    .filter(patch -> !patch.changesNothing());
            out.add(new QuickReply(label.get(), action, set));
            if (out.size() == 6) {
                break;
            }
        }
        return List.copyOf(out);
    }

    private static <T> Optional<T> unlocked(String field, Set<String> locked, Optional<T> value) {
        return locked.contains(field) ? Optional.empty() : value;
    }

    private static Optional<String> text(Optional<String> value, int max) {
        return value.filter(text -> !text.contains("\0"))
                .map(String::strip)
                .map(text -> text.length() > max ? text.substring(0, max) : text);
    }
}

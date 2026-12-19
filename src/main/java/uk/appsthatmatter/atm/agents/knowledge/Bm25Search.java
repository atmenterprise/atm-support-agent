package uk.appsthatmatter.atm.agents.knowledge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BM25 over each section's headings and text, in memory.
 *
 * <p>Heading words count three times. An exact phrase from the query, such as a pasted error
 * message, found in a section's text adds a large bonus, so the section that quotes the error
 * comes first.
 */
public final class Bm25Search implements DocsSearch {

    private static final double K1 = 1.2;
    private static final double B = 0.75;
    private static final int HEADING_WEIGHT = 3;
    private static final double PHRASE_BONUS = 8.0;
    private static final int MIN_PHRASE = 12;
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+(?:[._][\\p{L}\\p{N}]+)*");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]{4,})\"|`([^`]{4,})`|'([^']{8,})'");
    private static final Set<String> STOP = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "but", "by", "can", "do", "does", "for",
            "from", "how", "i", "if", "in", "is", "it", "my", "of", "on", "or", "so", "that",
            "the", "this", "to", "was", "we", "what", "when", "where", "which", "why", "with",
            "you", "your", "me", "get", "have", "has", "not", "no", "use", "using");

    private final List<Doc> docs = new ArrayList<>();
    private final Map<String, Integer> documentFrequency = new HashMap<>();
    private final double averageLength;

    public Bm25Search(KnowledgeBase knowledge) {
        long total = 0;
        for (Section section : knowledge.sections()) {
            Map<String, Integer> terms = new HashMap<>();
            int length = 0;
            for (String term : tokens(String.join(" ", section.headings()))) {
                terms.merge(term, HEADING_WEIGHT, Integer::sum);
                length += HEADING_WEIGHT;
            }
            for (String term : tokens(section.text())) {
                terms.merge(term, 1, Integer::sum);
                length++;
            }
            terms.keySet().forEach(term -> documentFrequency.merge(term, 1, Integer::sum));
            docs.add(new Doc(section, terms, length, normalise(section.text())));
            total += length;
        }
        averageLength = docs.isEmpty() ? 1 : (double) total / docs.size();
    }

    @Override
    public List<Hit> search(String query, Collection<String> folders, int limit) {
        Set<String> terms = new LinkedHashSet<>(tokens(query));
        List<String> phrases = phrases(query);
        int n = docs.size();
        List<Hit> hits = new ArrayList<>();
        for (Doc doc : docs) {
            if (!folders.contains(doc.section.folder())) {
                continue;
            }
            double score = 0;
            for (String term : terms) {
                Integer tf = doc.terms.get(term);
                if (tf == null) {
                    continue;
                }
                int df = documentFrequency.getOrDefault(term, 0);
                double idf = Math.log(1 + (n - df + 0.5) / (df + 0.5));
                score += idf * tf * (K1 + 1) / (tf + K1 * (1 - B + B * doc.length / averageLength));
            }
            for (String phrase : phrases) {
                if (doc.text.contains(phrase)) {
                    score += PHRASE_BONUS;
                }
            }
            if (score > 0) {
                hits.add(new Hit(doc.section, score));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed());
        return List.copyOf(hits.subList(0, Math.min(limit, hits.size())));
    }

    static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOP.contains(token)) {
                tokens.add(token);
                if (token.contains(".") || token.contains("_")) {
                    // "LimitReached.limit" and "max_steps" also match their parts.
                    for (String part : token.split("[._]")) {
                        if (part.length() > 1 && !STOP.contains(part)) {
                            tokens.add(part);
                        }
                    }
                }
            }
        }
        return tokens;
    }

    /** Quoted text, and each line of the query that is long enough to be a pasted message. */
    static List<String> phrases(String query) {
        Set<String> phrases = new LinkedHashSet<>();
        Matcher quoted = QUOTED.matcher(query);
        while (quoted.find()) {
            for (int group = 1; group <= 3; group++) {
                if (quoted.group(group) != null) {
                    phrases.add(normalise(quoted.group(group)));
                }
            }
        }
        for (String line : query.split("\n")) {
            String phrase = normalise(line);
            if (phrase.length() >= MIN_PHRASE && phrase.contains(" ")) {
                phrases.add(phrase);
            }
        }
        phrases.removeIf(phrase -> phrase.length() < 4);
        return List.copyOf(phrases);
    }

    private static String normalise(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private record Doc(Section section, Map<String, Integer> terms, int length, String text) {}
}

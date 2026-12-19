package uk.appsthatmatter.atm.agents.knowledge;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Every section of every file under knowledge/, read once at start-up and kept in memory.
 *
 * <p>Bots never name files: tools look sections up by id in this index, so a model can't reach a
 * file outside the folders its tools are scoped to.
 */
public final class KnowledgeBase {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*#*\\s*$");
    private static final Pattern SOURCE = Pattern.compile("^Source:\\s*(\\S+)\\s*$");
    private static final Pattern FENCE = Pattern.compile("^\\s*(```|~~~)");

    private final List<Section> sections;
    private final Map<String, Section> byId;

    private KnowledgeBase(List<Section> sections) {
        this.sections = List.copyOf(sections);
        Map<String, Section> index = new LinkedHashMap<>();
        sections.forEach(section -> index.put(section.id(), section));
        this.byId = Map.copyOf(index);
    }

    /**
     * Reads every Markdown file under {@code root}.
     *
     * @param folders the folder names allowed directly under {@code root}
     * @throws KnowledgeException listing every problem found, if there is any
     */
    public static KnowledgeBase load(Path root, Collection<String> folders) {
        List<String> problems = new ArrayList<>();
        List<Section> sections = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            throw new KnowledgeException(List.of("No knowledge folder at " + root.toAbsolutePath()));
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.filter(Files::isRegularFile).sorted().toList()) {
                Path relative = root.relativize(path);
                String name = relative.getFileName().toString();
                if (name.startsWith(".")) {
                    continue;
                }
                if (!name.endsWith(".md")) {
                    problems.add(relative + ": not a Markdown file");
                    continue;
                }
                if (relative.getNameCount() < 2 || !folders.contains(relative.getName(0).toString())) {
                    problems.add(relative + ": not in a known product folder " + folders);
                    continue;
                }
                String text = Files.readString(path, StandardCharsets.UTF_8);
                sections.addAll(parse(relative, text, problems));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, Section> seen = new LinkedHashMap<>();
        for (Section section : sections) {
            if (seen.putIfAbsent(section.id(), section) != null) {
                problems.add(section.id() + ": duplicate section id; make the headings unique");
            }
        }
        if (!problems.isEmpty()) {
            throw new KnowledgeException(problems);
        }
        return new KnowledgeBase(sections);
    }

    static List<Section> parse(Path relative, String text, List<String> problems) {
        String folder = relative.getName(0).toString();
        String file = relative.subpath(1, relative.getNameCount()).toString()
                .replace('\\', '/')
                .replaceFirst("\\.md$", "");
        String where = relative.toString();

        FrontMatter front = FrontMatter.parse(text);
        if (!front.present()) {
            problems.add(where + ": no front matter (title, versions, source)");
        } else if (front.get("title").isEmpty()) {
            problems.add(where + ": front matter has no title");
        }
        String fileSource = front.get("source").orElse("");
        List<String> versions = front.list("versions");
        String title = front.get("title").orElse(file);

        List<Draft> drafts = new ArrayList<>();
        Draft intro = new Draft(folder + "/" + file, List.of(title), 1, fileSource);
        drafts.add(intro);
        Draft current = intro;
        Draft parent = null;
        boolean inFence = false;
        boolean titleSeen = false;
        for (String line : front.body().split("\n", -1)) {
            if (FENCE.matcher(line).find()) {
                inFence = !inFence;
            }
            Matcher heading = inFence ? null : HEADING.matcher(line);
            if (heading != null && heading.matches() && heading.group(1).length() <= 3) {
                int level = heading.group(1).length();
                String name = heading.group(2).trim();
                if (level == 1) {
                    if (titleSeen) {
                        problems.add(where + ": more than one # title");
                    }
                    titleSeen = true;
                    intro.headings = List.of(name);
                    continue;
                }
                String slug = slug(name);
                if (level == 2 || parent == null) {
                    current = new Draft(folder + "/" + file + "#" + slug,
                            List.of(intro.headings.getFirst(), name), level, fileSource);
                    parent = level == 2 ? current : null;
                } else {
                    current = new Draft(parent.id + "/" + slug,
                            List.of(intro.headings.getFirst(), parent.headings.getLast(), name),
                            level, parent.source);
                }
                drafts.add(current);
                continue;
            }
            if (!current.sourceChecked && !line.isBlank()) {
                current.sourceChecked = true;
                Matcher source = SOURCE.matcher(line.trim());
                if (!inFence && source.matches()) {
                    current.source = source.group(1);
                    continue;
                }
            }
            current.text.append(line).append('\n');
        }
        if (inFence) {
            problems.add(where + ": a code block is never closed");
        }

        List<Section> sections = new ArrayList<>();
        for (Draft draft : drafts) {
            String body = draft.text.toString().strip();
            boolean hasChildren = drafts.stream()
                    .anyMatch(other -> other != draft && other.id.startsWith(draft.id + "/"));
            if (draft == intro) {
                if (!body.isEmpty()) {
                    sections.add(draft.build(folder, file, body, versions));
                }
                continue;
            }
            if (body.isEmpty() && !hasChildren) {
                problems.add(where + ": section \"" + draft.headings.getLast() + "\" is empty");
            }
            sections.add(draft.build(folder, file, body, versions));
        }
        if (drafts.size() == 1 && intro.text.toString().isBlank()) {
            problems.add(where + ": has no text");
        }
        return sections;
    }

    /** A heading as it appears in a section id: lower case, words joined by hyphens. */
    public static String slug(String heading) {
        String slug = heading.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[`*_\"'’()\\[\\]:,.?!]", "")
                .replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "section" : slug;
    }

    public List<Section> sections() {
        return sections;
    }

    public Optional<Section> section(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public List<Section> sectionsIn(Collection<String> folders) {
        return sections.stream().filter(section -> folders.contains(section.folder())).toList();
    }

    /** The section and its subsections, in file order. */
    public List<Section> withSubsections(Section section) {
        return sections.stream().filter(section::contains).toList();
    }

    public long count(String folder) {
        return sections.stream().filter(section -> section.folder().equals(folder)).count();
    }

    /** A section while its file is being read. */
    private static final class Draft {
        final String id;
        List<String> headings;
        final int level;
        String source;
        boolean sourceChecked;
        final StringBuilder text = new StringBuilder();

        Draft(String id, List<String> headings, int level, String source) {
            this.id = id;
            this.headings = headings;
            this.level = level;
            this.source = source;
        }

        Section build(String folder, String file, String body, List<String> versions) {
            return new Section(id, folder, file, headings, level, body, source, versions);
        }
    }
}

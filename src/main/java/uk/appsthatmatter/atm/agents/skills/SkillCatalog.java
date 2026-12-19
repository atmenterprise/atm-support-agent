package uk.appsthatmatter.atm.agents.skills;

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
import java.util.stream.Stream;
import uk.appsthatmatter.atm.agents.knowledge.FrontMatter;
import uk.appsthatmatter.atm.agents.knowledge.KnowledgeException;

/**
 * The skills under skills/, in the Agent Skills layout: {@code skills/<folder>/<name>/SKILL.md},
 * with optional reference files beside it. Read once at start-up.
 *
 * <p>LangBraid 0.1.1 has no built-in skills; 0.1.2's {@code Skills.fromDirectory} reads the same
 * layout, so these folders move over unchanged.
 */
public final class SkillCatalog {

    static final long MAX_FILE_BYTES = 64 * 1024;

    private final Map<String, Skill> skills;

    private SkillCatalog(Map<String, Skill> skills) {
        this.skills = Map.copyOf(skills);
    }

    /**
     * A skill: its name and description, which go into the bot's instructions, and its steps and
     * reference files, which a bot reads only when it loads the skill.
     */
    public record Skill(
            String name, String description, String folder, String body, Map<String, String> files) {}

    /** @throws KnowledgeException listing every problem found, if there is any */
    public static SkillCatalog load(Path root, Collection<String> folders) {
        List<String> problems = new ArrayList<>();
        Map<String, Skill> skills = new LinkedHashMap<>();
        if (!Files.isDirectory(root)) {
            throw new KnowledgeException(List.of("No skills folder at " + root.toAbsolutePath()));
        }
        try (Stream<Path> top = Files.list(root)) {
            for (Path folder : top.sorted().toList()) {
                String folderName = folder.getFileName().toString();
                if (folderName.startsWith(".")) {
                    continue;
                }
                if (!Files.isDirectory(folder) || !folders.contains(folderName)) {
                    problems.add("skills/" + folderName + ": not a known product folder " + folders);
                    continue;
                }
                try (Stream<Path> dirs = Files.list(folder)) {
                    for (Path dir : dirs.filter(Files::isDirectory).sorted().toList()) {
                        read(dir, folderName, problems).ifPresent(skill -> {
                            if (skills.putIfAbsent(skill.name(), skill) != null) {
                                problems.add("skills/" + folderName + "/" + skill.name()
                                        + ": another skill already has this name");
                            }
                        });
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!problems.isEmpty()) {
            throw new KnowledgeException(problems);
        }
        return new SkillCatalog(skills);
    }

    private static Optional<Skill> read(Path dir, String folder, List<String> problems)
            throws IOException {
        String where = "skills/" + folder + "/" + dir.getFileName();
        Path file = dir.resolve("SKILL.md");
        if (!Files.isRegularFile(file)) {
            problems.add(where + ": no SKILL.md");
            return Optional.empty();
        }
        FrontMatter front = FrontMatter.parse(Files.readString(file, StandardCharsets.UTF_8));
        Optional<String> name = front.get("name");
        Optional<String> description = front.get("description");
        if (name.isEmpty()) {
            problems.add(where + ": SKILL.md has no name");
        } else if (!name.get().equals(dir.getFileName().toString())) {
            problems.add(where + ": name " + name.get() + " differs from its folder name");
        }
        if (description.isEmpty()) {
            problems.add(where + ": SKILL.md has no description");
        }
        if (front.body().isBlank()) {
            problems.add(where + ": SKILL.md has no steps");
        }
        Map<String, String> files = new LinkedHashMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path path : walk.filter(Files::isRegularFile).sorted().toList()) {
                String relative = dir.relativize(path).toString().replace('\\', '/');
                if (relative.equals("SKILL.md") || path.getFileName().toString().startsWith(".")) {
                    continue;
                }
                if (Files.size(path) > MAX_FILE_BYTES) {
                    problems.add(where + "/" + relative + ": larger than 64 KB");
                    continue;
                }
                files.put(relative, Files.readString(path, StandardCharsets.UTF_8));
            }
        }
        if (name.isEmpty() || description.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Skill(name.get(), description.get(), folder, front.body().strip(),
                Map.copyOf(files)));
    }

    /** A skill in one of {@code folders}, by name. */
    public Optional<Skill> find(String name, Collection<String> folders) {
        return Optional.ofNullable(name == null ? null : skills.get(name.trim()))
                .filter(skill -> folders.contains(skill.folder()));
    }

    public List<Skill> in(Collection<String> folders) {
        return skills.values().stream()
                .filter(skill -> folders.contains(skill.folder()))
                .sorted(java.util.Comparator.comparing(Skill::name))
                .toList();
    }

    /** The text appended to a bot's instructions: one line per skill it may load. */
    public String catalogue(Collection<String> folders) {
        List<Skill> available = in(folders);
        if (available.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder("\n\n## Skills\n\nSkills are step-by-step procedures."
                + " When one matches the situation, load it with load_skill and follow its steps."
                + " Cite a skill you followed as skill:<name> in sources.\n\n");
        available.forEach(skill -> out.append("- ").append(skill.name()).append(": ")
                .append(skill.description()).append('\n'));
        return out.toString();
    }

    public int size() {
        return skills.size();
    }
}

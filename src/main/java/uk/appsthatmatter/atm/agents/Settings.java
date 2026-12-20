package uk.appsthatmatter.atm.agents;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import uk.appsthatmatter.atm.agents.bots.Product;

/** Configuration from the environment. See .env.example. */
public record Settings(
        int port,
        String agentToken,
        Path knowledgeDir,
        Path skillsDir,
        Path promptsDir,
        Path pricesFile,
        List<String> bots,
        String modelFlash,
        String modelFlashBackup,
        String modelPro,
        Optional<String> databaseUrl,
        String runTable,
        Duration retention,
        List<String> inlineDocs,
        Optional<String> portalOrigin,
        String modelVision) {

    /** The run store's table: in its own schema, which the service's role owns. */
    public static final String DEFAULT_RUN_TABLE = "agents.langbraid_journal";

    public static Settings fromEnv(Map<String, String> env) {
        String token = env.getOrDefault("AGENT_TOKEN", "").trim();
        if (token.length() < 16) {
            throw new IllegalStateException("Set AGENT_TOKEN to a random secret of at least 16"
                    + " characters; the portal sends it as a bearer token.");
        }
        List<String> bots = products(env.getOrDefault("BOTS", "langbraid"));
        List<String> inlineDocs = products(env.getOrDefault("INLINE_DOCS", ""));
        return new Settings(
                Integer.parseInt(env.getOrDefault("PORT", "4999")),
                token,
                Path.of(env.getOrDefault("KNOWLEDGE_DIR", "knowledge")),
                Path.of(env.getOrDefault("SKILLS_DIR", "skills")),
                Path.of(env.getOrDefault("PROMPTS_DIR", "prompts")),
                Path.of(env.getOrDefault("PRICES_FILE", "config/prices.properties")),
                bots,
                required(env, "MODEL_FLASH"),
                required(env, "MODEL_FLASH_BACKUP"),
                required(env, "MODEL_PRO"),
                Optional.ofNullable(env.get("DATABASE_URL")).map(String::trim).filter(url -> !url.isEmpty()),
                env.getOrDefault("RUN_STORE_TABLE", DEFAULT_RUN_TABLE).trim(),
                Duration.ofDays(Integer.parseInt(env.getOrDefault("RUN_RETENTION_DAYS", "30"))),
                inlineDocs,
                Optional.ofNullable(env.get("PORTAL_ORIGIN")).map(String::trim).filter(url -> !url.isEmpty()),
                env.getOrDefault("MODEL_VISION", "").isBlank() ? required(env, "MODEL_FLASH")
                        : env.get("MODEL_VISION").trim());
    }

    /** A comma-separated list of product ids; fails on an unknown one. */
    static List<String> products(String list) {
        List<String> ids = Arrays.stream(list.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();
        ids.forEach(Product::get);
        return ids;
    }

    private static String required(Map<String, String> env, String name) {
        String value = env.getOrDefault(name, "").trim();
        if (value.isEmpty()) {
            throw new IllegalStateException("Set " + name + " to a Gemini model id. See .env.example.");
        }
        return value;
    }
}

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
        Duration retention) {

    /** The run store's table: in its own schema, which the service's role owns. */
    public static final String DEFAULT_RUN_TABLE = "agents.langbraid_journal";

    public static Settings fromEnv(Map<String, String> env) {
        String token = env.getOrDefault("AGENT_TOKEN", "").trim();
        if (token.length() < 16) {
            throw new IllegalStateException("Set AGENT_TOKEN to a random secret of at least 16"
                    + " characters; the portal sends it as a bearer token.");
        }
        List<String> bots = Arrays.stream(env.getOrDefault("BOTS", "langbraid").split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .toList();
        bots.forEach(Product::get);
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
                Duration.ofDays(Integer.parseInt(env.getOrDefault("RUN_RETENTION_DAYS", "30"))));
    }

    private static String required(Map<String, String> env, String name) {
        String value = env.getOrDefault(name, "").trim();
        if (value.isEmpty()) {
            throw new IllegalStateException("Set " + name + " to a Gemini model id. See .env.example.");
        }
        return value;
    }
}

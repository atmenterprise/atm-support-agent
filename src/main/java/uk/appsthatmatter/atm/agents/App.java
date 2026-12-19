package uk.appsthatmatter.atm.agents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.appsthatmatter.atm.agents.bots.GeminiModels;
import uk.appsthatmatter.atm.agents.bots.Product;

/** Starts the support agent. Configuration comes from the environment; see .env.example. */
public final class App {

    private static final Logger LOG = LoggerFactory.getLogger(App.class);

    private App() {}

    public static void main(String[] args) {
        Settings settings = Settings.fromEnv(System.getenv());
        Assembly assembly = Assembly.create(settings.knowledgeDir(), settings.skillsDir(),
                settings.promptsDir(), settings.bots(), new GeminiModels(settings));
        for (String folder : Product.folders()) {
            LOG.info("knowledge {}: {} sections", folder, assembly.knowledge().count(folder));
        }
        LOG.info("skills: {}; bots: {}", assembly.skills().size(), settings.bots());
        HttpApi.create(assembly.service(), settings.agentToken()).start(settings.port());
    }
}

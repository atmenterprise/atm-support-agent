package uk.appsthatmatter.atm.agents;

import com.zaxxer.hikari.HikariDataSource;
import io.javalin.Javalin;
import java.time.Clock;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.appsthatmatter.atm.agents.attachments.AttachmentSource;
import uk.appsthatmatter.atm.agents.attachments.GeminiScreenshotReader;
import uk.appsthatmatter.atm.agents.attachments.PortalAttachments;
import uk.appsthatmatter.atm.agents.bots.GeminiModels;
import uk.appsthatmatter.atm.agents.bots.Product;
import uk.appsthatmatter.atm.agents.ops.Database;
import uk.appsthatmatter.atm.agents.ops.RunRetention;
import uk.appsthatmatter.atm.agents.ops.TurnReport;
import uk.appsthatmatter.atm.agents.ops.Telemetry;
import uk.appsthatmatter.langbraid.core.journal.InMemoryRunStore;
import uk.appsthatmatter.langbraid.core.journal.RunStore;
import uk.appsthatmatter.langbraid.postgres.PostgresRunStore;

/**
 * Starts the support agent. Configuration comes from the environment; see .env.example.
 *
 * <p>With {@code DATABASE_URL}, runs are kept in PostgreSQL and old ones deleted; without it, in
 * memory. With {@code OTEL_EXPORTER_OTLP_ENDPOINT}, traces and metrics go there.
 */
public final class App {

    private static final Logger LOG = LoggerFactory.getLogger(App.class);

    private App() {}

    public static void main(String[] args) {
        Settings settings = Settings.fromEnv(System.getenv());
        Telemetry telemetry = Telemetry.fromEnv(System.getenv());
        Optional<HikariDataSource> database = settings.databaseUrl().map(Database::connect);

        RunStore store;
        Optional<RunRetention> retention = Optional.empty();
        Optional<TurnReport> report = Optional.empty();
        if (database.isPresent()) {
            PostgresRunStore postgres = new PostgresRunStore(database.get(), settings.runTable());
            postgres.createTableIfMissing();
            store = postgres;
            retention = Optional.of(new RunRetention(database.get(), settings.runTable(),
                    settings.retention(), Clock.systemUTC()));
            report = Optional.of(new TurnReport(database.get(), settings.runTable(), Clock.systemUTC()));
            LOG.info("runs are kept in PostgreSQL, table {}, for {} days", settings.runTable(),
                    settings.retention().toDays());
        } else {
            store = new InMemoryRunStore();
            LOG.warn("DATABASE_URL is not set: runs are kept in memory only");
        }

        Assembly assembly = Assembly.create(settings.knowledgeDir(), settings.skillsDir(),
                settings.promptsDir(), settings.bots(), new GeminiModels(settings),
                new Assembly.Infrastructure(store, telemetry, retention).withAttachments(
                        settings.portalOrigin().<AttachmentSource>map(PortalAttachments::new)
                                .orElse(AttachmentSource.none()),
                        new GeminiScreenshotReader(settings.modelVision())),
                settings.inlineDocs());
        if (settings.portalOrigin().isEmpty()) {
            LOG.warn("PORTAL_ORIGIN is not set: attachments can't be read");
        }
        for (String folder : Product.folders()) {
            LOG.info("knowledge {}: {} sections", folder, assembly.knowledge().count(folder));
        }
        LOG.info("skills: {}; bots: {}; documentation in the prompt: {}; triage: on; telemetry: {}",
                assembly.skills().size(), settings.bots(), settings.inlineDocs(),
                telemetry.observer().isPresent() ? "on" : "off");
        retention.ifPresent(RunRetention::sweepIfDue);

        Javalin app = HttpApi.create(assembly.service(), settings.agentToken(),
                new HttpApi.Operations(retention, report)).start(settings.port());
        // The host sends SIGTERM before stopping an idle instance, with 30 seconds' grace.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.info("stopping");
            app.stop();
            telemetry.close();
            database.ifPresent(HikariDataSource::close);
        }, "shutdown"));
    }
}

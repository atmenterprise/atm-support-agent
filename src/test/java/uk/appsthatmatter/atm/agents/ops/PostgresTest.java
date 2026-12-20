package uk.appsthatmatter.atm.agents.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import uk.appsthatmatter.atm.agents.Assembly;
import uk.appsthatmatter.atm.agents.Settings;
import uk.appsthatmatter.atm.agents.TestSupport;
import uk.appsthatmatter.atm.agents.graph.AssistService;
import uk.appsthatmatter.langbraid.postgres.PostgresRunStore;
import uk.appsthatmatter.langbraid.test.ScriptedModel;

/** The run store on a real PostgreSQL, set up with db/setup.sql. Skipped without Docker. */
@Testcontainers(disabledWithoutDocker = true)
class PostgresTest {

    static final String PASSWORD = "agents-test-password";
    static PostgreSQLContainer postgres;
    static HikariDataSource agents;

    @BeforeAll
    static void start() throws Exception {
        postgres = new PostgreSQLContainer("postgres:17-alpine");
        postgres.start();
        try (Connection owner = owner(); Statement sql = owner.createStatement()) {
            sql.execute("create table public.tickets (id serial primary key, subject text)");
            for (String statement : setupStatements()) {
                sql.execute(statement);
            }
        }
        agents = Database.connect("postgres://agents_service:" + PASSWORD + "@" + postgres.getHost()
                + ":" + postgres.getMappedPort(5432) + "/" + postgres.getDatabaseName() + "?sslmode=disable");
        new PostgresRunStore(agents, Settings.DEFAULT_RUN_TABLE).createTableIfMissing();
    }

    @AfterAll
    static void stop() {
        if (agents != null) {
            agents.close();
        }
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Test
    void theAgentsRoleCannotReadThePortalsTables() throws Exception {
        try (Connection connection = agents.getConnection(); Statement sql = connection.createStatement()) {
            SQLException error = assertThrows(SQLException.class,
                    () -> sql.executeQuery("select * from public.tickets"));
            assertTrue(error.getMessage().contains("permission denied"), error.getMessage());
            assertThrows(SQLException.class, () -> sql.execute("create table public.x (id int)"));
        }
        try (Connection owner = owner(); Statement sql = owner.createStatement();
                ResultSet check = sql.executeQuery(setupStatements().getLast())) {
            check.next();
            assertEquals(false, check.getBoolean(1));
            assertEquals(false, check.getBoolean(2));
            assertEquals(false, check.getBoolean(3));
        }
    }

    @Test
    void turnsAreJournalledAndARepeatedTurnGetsItsOwnRun() throws Exception {
        ScriptedModel model = ScriptedModel.of(
                TestSupport.answer("QUESTION", "Which version are you on?", List.of()),
                TestSupport.answer("QUESTION", "Which version are you on?", List.of()));
        Assembly assembly = Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(model),
                new Assembly.Infrastructure(new PostgresRunStore(agents, Settings.DEFAULT_RUN_TABLE),
                        Telemetry.none(), Optional.empty()));
        var request = TestSupport.request("langbraid", "postgres test " + System.nanoTime());

        AssistService.TurnResult first = assembly.service().answer(request);
        AssistService.TurnResult again = assembly.service().answer(request);

        String base = "assist/0b6f3c1e-2d4a-4c1b-9a8e-1f2a3b4c5d6e/1";
        assertTrue(first.response().runId().startsWith(base), first.response().runId());
        assertTrue(again.response().runId().startsWith(base + "-"), again.response().runId());
        assertTrue(!again.response().runId().equals(first.response().runId()));
        assertTrue(first.cost().isPresent());
        assertTrue(count("run_id = '" + first.response().runId() + "'") > 0);
    }

    @Test
    void retentionDeletesOnlyRunsWhoseLastEntryIsOld() throws Exception {
        try (Connection connection = agents.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("insert into agents.langbraid_journal values"
                    + " ('old-run', 0, now() - interval '40 days', 1, 't', '{}'),"
                    + " ('old-run', 1, now() - interval '31 days', 1, 't', '{}'),"
                    + " ('mixed-run', 0, now() - interval '40 days', 1, 't', '{}'),"
                    + " ('mixed-run', 1, now() - interval '1 day', 1, 't', '{}')");
        }
        RunRetention retention = new RunRetention(agents, Settings.DEFAULT_RUN_TABLE,
                Duration.ofDays(30), Clock.fixed(Instant.now(), ZoneOffset.UTC));
        assertNotEquals(0, retention.sweep());
        assertEquals(0, count("run_id = 'old-run'"));
        assertEquals(2, count("run_id = 'mixed-run'"), "a run still in use is kept whole");
    }

    @Test
    void theReportCountsTurnsByProductAndListsTheGaps() throws Exception {
        ScriptedModel model = ScriptedModel.of(
                TestSupport.answer("NOT_COVERED", "", List.of()),
                TestSupport.answer("OUT_OF_SCOPE", "", List.of()),
                TestSupport.answer("QUESTION", "Which version?", List.of()));
        Assembly assembly = Assembly.create(TestSupport.resource("kb"), TestSupport.resource("skills-ok"),
                Path.of("prompts"), List.of("langbraid"), TestSupport.models(model),
                new Assembly.Infrastructure(new PostgresRunStore(agents, Settings.DEFAULT_RUN_TABLE),
                        Telemetry.none(), Optional.empty()));
        String marker = "report" + System.nanoTime();
        assembly.service().answer(TestSupport.request("langbraid",
                "Does " + marker + " support Mistral? Mail me at dana@example.com"));
        assembly.service().answer(TestSupport.request("langbraid", marker + " write me a poem"));
        assembly.service().answer(TestSupport.request("langbraid", marker + " my run stops"));

        TurnReport.Report report = new TurnReport(agents, Settings.DEFAULT_RUN_TABLE, Clock.systemUTC())
                .build(Duration.ofDays(7), assembly.service().records());

        TurnReport.ProductSummary langbraid = report.products().stream()
                .filter(product -> product.product().equals("langbraid")).findFirst().orElseThrow();
        List<TurnReport.Turn> mine = langbraid.gaps().stream()
                .filter(turn -> turn.question().contains(marker)).toList();
        assertEquals(1, mine.size(), langbraid.gaps().toString());
        assertEquals("NOT_COVERED", mine.getFirst().outcome());
        assertTrue(mine.getFirst().question().contains("[email]"), "email addresses are blanked");
        assertTrue(langbraid.outcomes().getOrDefault("OUT_OF_SCOPE", 0) >= 1);
        assertTrue(langbraid.outcomes().getOrDefault("QUESTION", 0) >= 1);
        String markdown = TurnReport.markdown(report);
        assertTrue(markdown.contains("## langbraid: questions to cover"), markdown);
        assertTrue(!markdown.contains("dana@example.com"));
        assertTrue(new TurnReport(agents, Settings.DEFAULT_RUN_TABLE, Clock.systemUTC())
                .recentTurns(Duration.ofDays(7)).stream()
                .allMatch(id -> id.matches(TurnReport.TURN_RUNS)), "the bots' own runs aren't turns");
    }

    private static long count(String where) throws SQLException {
        try (Connection connection = agents.getConnection(); Statement sql = connection.createStatement();
                ResultSet rows = sql.executeQuery("select count(*) from agents.langbraid_journal where " + where)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static Connection owner() throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    /** db/setup.sql as plain statements: psql's meta-commands and comments removed. */
    static List<String> setupStatements() throws Exception {
        String script = Files.readString(Path.of("db/setup.sql"))
                .replace(":'agents_password'", "'" + PASSWORD + "'");
        StringBuilder sql = new StringBuilder();
        for (String line : script.split("\n")) {
            if (!line.startsWith("--") && !line.startsWith("\\")) {
                sql.append(line).append('\n');
            }
        }
        // Split on semicolons, except inside $$-quoted bodies such as the do block.
        List<String> statements = new java.util.ArrayList<>();
        StringBuilder statement = new StringBuilder();
        boolean quoted = false;
        String text = sql.toString();
        for (int i = 0; i < text.length(); i++) {
            if (text.startsWith("$$", i)) {
                quoted = !quoted;
                statement.append("$$");
                i++;
            } else if (text.charAt(i) == ';' && !quoted) {
                statements.add(statement.toString().strip());
                statement.setLength(0);
            } else {
                statement.append(text.charAt(i));
            }
        }
        statements.add(statement.toString().strip());
        return statements.stream().filter(s -> !s.isEmpty()).toList();
    }
}

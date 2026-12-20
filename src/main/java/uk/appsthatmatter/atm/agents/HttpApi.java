package uk.appsthatmatter.atm.agents;

import io.javalin.Javalin;
import io.javalin.http.Context;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.graph.AssistService;
import uk.appsthatmatter.atm.agents.ops.RunRetention;
import uk.appsthatmatter.atm.agents.ops.TurnReport;

/**
 * {@code POST /v1/assist} and {@code GET /health}.
 *
 * <p>Any failure answers with a non-2xx status, so the portal's rules agent answers that turn
 * instead. Logs carry the run id, never message text.
 */
public final class HttpApi {

    private static final Logger LOG = LoggerFactory.getLogger(HttpApi.class);

    private HttpApi() {}

    /**
     * What the maintenance endpoints use; both are empty when runs are kept in memory.
     *
     * @param retention deletes old runs (step 5.1)
     * @param report the weekly not-covered report (step 5.2)
     */
    public record Operations(Optional<RunRetention> retention, Optional<TurnReport> report) {
        public static Operations none() {
            return new Operations(Optional.empty(), Optional.empty());
        }
    }

    public static Javalin create(AssistService service, String token) {
        return create(service, token, Operations.none());
    }

    public static Javalin create(AssistService service, String token, Operations operations) {
        byte[] expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        return Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.http.maxRequestSize = 2_000_000L;
        })
                .get("/health", ctx -> ctx.json(Map.of("status", "ok")))
                .post("/v1/assist", ctx -> assist(ctx, service, expected))
                .get("/v1/runs", ctx -> run(ctx, service, expected))
                .post("/v1/maintenance/retention", ctx -> retention(ctx, operations, expected))
                .get("/v1/reports/not-covered", ctx -> report(ctx, service, operations, expected));
    }

    /** Deletes runs past the retention period now. The portal's daily cleanup calls it. */
    private static void retention(Context ctx, Operations operations, byte[] expected) {
        if (!authorised(ctx, expected)) {
            error(ctx, 401, "unauthorized");
            return;
        }
        if (operations.retention().isEmpty()) {
            ctx.json(Map.of("deleted", 0, "store", "memory"));
            return;
        }
        try {
            ctx.json(Map.of("deleted", operations.retention().get().sweep()));
        } catch (SQLException | RuntimeException e) {
            LOG.error("retention failed: {}", e.toString());
            error(ctx, 502, "retention_failed");
        }
    }

    /** {@code GET /v1/reports/not-covered?days=7}: the weekly report, as Markdown and data. */
    private static void report(Context ctx, AssistService service, Operations operations, byte[] expected) {
        if (!authorised(ctx, expected)) {
            error(ctx, 401, "unauthorized");
            return;
        }
        if (operations.report().isEmpty()) {
            error(ctx, 409, "no_database");
            return;
        }
        int days;
        try {
            days = Integer.parseInt(Optional.ofNullable(ctx.queryParam("days")).orElse("7"));
        } catch (NumberFormatException e) {
            days = -1;
        }
        if (days < 1 || days > 31) {
            error(ctx, 400, "invalid_days");
            return;
        }
        try {
            TurnReport.Report report = operations.report().get().build(Duration.ofDays(days), service.records());
            ctx.contentType("application/json").result(ContractJson.write(Map.of(
                    "from", report.from().toString(), "to", report.to().toString(),
                    "products", report.products(), "markdown", TurnReport.markdown(report))));
        } catch (SQLException | RuntimeException e) {
            LOG.error("report failed: {}", e.toString());
            error(ctx, 502, "report_failed");
        }
    }

    /** {@code GET /v1/runs?id=assist/<session>/<turn>}: a turn's run, for staff through the portal. */
    private static void run(Context ctx, AssistService service, byte[] expected) {
        if (!authorised(ctx, expected)) {
            error(ctx, 401, "unauthorized");
            return;
        }
        service.run(ctx.queryParam("id")).ifPresentOrElse(
                view -> ctx.contentType("application/json").result("{\"runId\":"
                        + ContractJson.write(view.runId()) + ",\"mermaid\":"
                        + ContractJson.write(view.mermaid()) + ",\"record\":" + view.record() + "}"),
                () -> error(ctx, 404, "not_found"));
    }

    private static boolean authorised(Context ctx, byte[] expected) {
        String header = ctx.header("Authorization");
        byte[] given = header == null ? new byte[0] : header.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(given, expected);
    }

    private static void assist(Context ctx, AssistService service, byte[] expected) {
        if (!authorised(ctx, expected)) {
            error(ctx, 401, "unauthorized");
            return;
        }
        AssistRequest request;
        try {
            request = ContractJson.readRequest(ctx.body());
        } catch (IllegalArgumentException e) {
            error(ctx, 400, "invalid_request");
            return;
        }
        if (request.version() != 1 || request.messages().isEmpty()) {
            error(ctx, 400, "unsupported_request");
            return;
        }
        try {
            var result = service.answer(request);
            ctx.contentType("application/json").result(ContractJson.write(result.response()));
        } catch (RuntimeException e) {
            LOG.error("turn failed, the portal's rules agent will answer: {}", e.toString());
            error(ctx, 502, "agent_failed");
        }
    }

    private static void error(Context ctx, int status, String code) {
        ctx.status(status).contentType("application/json")
                .result(ContractJson.write(Map.of("error", code)));
    }
}

package uk.appsthatmatter.atm.agents;

import io.javalin.Javalin;
import io.javalin.http.Context;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.appsthatmatter.atm.agents.contract.AssistRequest;
import uk.appsthatmatter.atm.agents.contract.ContractJson;
import uk.appsthatmatter.atm.agents.graph.AssistService;

/**
 * {@code POST /v1/assist} and {@code GET /health}.
 *
 * <p>Any failure answers with a non-2xx status, so the portal's rules agent answers that turn
 * instead. Logs carry the run id, never message text.
 */
public final class HttpApi {

    private static final Logger LOG = LoggerFactory.getLogger(HttpApi.class);

    private HttpApi() {}

    public static Javalin create(AssistService service, String token) {
        byte[] expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        return Javalin.create(config -> {
            config.showJavalinBanner = false;
            config.http.maxRequestSize = 2_000_000L;
        })
                .get("/health", ctx -> ctx.json(Map.of("status", "ok")))
                .post("/v1/assist", ctx -> assist(ctx, service, expected));
    }

    private static void assist(Context ctx, AssistService service, byte[] expected) {
        String header = ctx.header("Authorization");
        byte[] given = header == null ? new byte[0] : header.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(given, expected)) {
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

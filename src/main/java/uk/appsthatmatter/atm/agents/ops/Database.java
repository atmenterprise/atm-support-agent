package uk.appsthatmatter.atm.agents.ops;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A small connection pool for the run store, from a {@code DATABASE_URL} in the form Neon and
 * Vercel give it: {@code postgres://user:password@host[:port]/database?sslmode=require}.
 */
public final class Database {

    static final int POOL_SIZE = 4;

    private Database() {}

    public static HikariDataSource connect(String databaseUrl) {
        Jdbc jdbc = jdbc(databaseUrl);
        HikariConfig config = new HikariConfig();
        config.setPoolName("agents");
        config.setJdbcUrl(jdbc.url());
        config.setUsername(jdbc.user());
        config.setPassword(jdbc.password());
        config.setMaximumPoolSize(POOL_SIZE);
        config.setMinimumIdle(0);
        // Neon suspends an idle compute; waking it takes a few seconds.
        config.setConnectionTimeout(Duration.ofSeconds(10).toMillis());
        config.setIdleTimeout(Duration.ofMinutes(2).toMillis());
        config.setMaxLifetime(Duration.ofMinutes(10).toMillis());
        // Don't fail start-up if the database is waking: the first turn connects instead.
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }

    record Jdbc(String url, String user, String password) {
        @Override
        public String toString() {
            return "Jdbc[" + url + ", user=" + user + "]";
        }
    }

    /** Turns a {@code postgres://} URL into a JDBC URL with the user and password apart. */
    static Jdbc jdbc(String databaseUrl) {
        String value = databaseUrl.strip();
        if (value.startsWith("jdbc:")) {
            value = value.substring("jdbc:".length());
        }
        URI uri = URI.create(value);
        if (!"postgres".equals(uri.getScheme()) && !"postgresql".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgres://");
        }
        String user = "";
        String password = "";
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            user = decode(parts[0]);
            password = parts.length > 1 ? decode(parts[1]) : "";
        }
        Map<String, String> params = new LinkedHashMap<>();
        if (uri.getRawQuery() != null) {
            for (String pair : uri.getRawQuery().split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                String[] kv = pair.split("=", 2);
                String key = decode(kv[0]);
                String parameter = switch (key) {
                    case "channel_binding" -> "channelBinding";
                    case "user", "password" -> null;
                    default -> key;
                };
                if (parameter != null) {
                    params.put(parameter, kv.length > 1 ? decode(kv[1]) : "");
                }
            }
        }
        params.putIfAbsent("sslmode", "require");
        // Neon's pooled endpoints run PgBouncer in transaction mode: no server-side prepared statements.
        params.putIfAbsent("prepareThreshold", "0");
        params.putIfAbsent("ApplicationName", "atm-support-agent");
        StringBuilder url = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() > 0) {
            url.append(':').append(uri.getPort());
        }
        url.append(uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath());
        String separator = "?";
        for (Map.Entry<String, String> param : params.entrySet()) {
            url.append(separator).append(param.getKey()).append('=').append(param.getValue());
            separator = "&";
        }
        return new Jdbc(url.toString(), user, password);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}

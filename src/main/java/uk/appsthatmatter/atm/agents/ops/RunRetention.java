package uk.appsthatmatter.atm.agents.ops;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Deletes runs whose last entry is older than the retention period, as the portal deletes
 * conversations 30 days after their last message. Until LangBraid 0.1.2 brings retention.
 *
 * <p>Instances stop after a few idle minutes, so there is no timer: a turn starts a sweep in
 * the background when the last one was more than {@link #INTERVAL} ago, and start-up does too.
 * The table holds only this service's runs, so every old run goes, graph and agent runs alike.
 */
public final class RunRetention {

    static final Duration INTERVAL = Duration.ofHours(12);
    private static final Logger LOG = LoggerFactory.getLogger(RunRetention.class);

    private final DataSource dataSource;
    private final String table;
    private final Duration keep;
    private final Clock clock;
    private final AtomicReference<Instant> lastSweep = new AtomicReference<>(Instant.EPOCH);
    private final AtomicBoolean running = new AtomicBoolean();

    public RunRetention(DataSource dataSource, String table, Duration keep, Clock clock) {
        this.dataSource = dataSource;
        this.table = table;
        this.keep = keep;
        this.clock = clock;
    }

    /** Starts a sweep on a virtual thread if one is due and none is running. */
    public void sweepIfDue() {
        Instant now = clock.instant();
        Instant last = lastSweep.get();
        if (Duration.between(last, now).compareTo(INTERVAL) < 0
                || !lastSweep.compareAndSet(last, now)
                || !running.compareAndSet(false, true)) {
            return;
        }
        Thread.ofVirtual().name("run-retention").start(() -> {
            try {
                sweep();
            } catch (SQLException | RuntimeException e) {
                LOG.warn("run retention sweep failed: {}", e.toString());
            } finally {
                running.set(false);
            }
        });
    }

    /** Deletes old runs now and returns how many journal entries went. */
    public int sweep() throws SQLException {
        String sql = "delete from " + table + " where run_id in (select run_id from " + table
                + " group by run_id having max(at) < ?)";
        try (Connection connection = dataSource.getConnection();
                PreparedStatement delete = connection.prepareStatement(sql)) {
            delete.setObject(1, java.time.OffsetDateTime.ofInstant(
                    clock.instant().minus(keep), java.time.ZoneOffset.UTC));
            int deleted = delete.executeUpdate();
            LOG.info("run retention: deleted {} journal entries older than {} days", deleted,
                    keep.toDays());
            return deleted;
        }
    }
}

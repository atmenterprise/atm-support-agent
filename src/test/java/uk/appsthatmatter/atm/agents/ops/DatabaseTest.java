package uk.appsthatmatter.atm.agents.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class DatabaseTest {

    @Test
    void readsANeonUrl() {
        Database.Jdbc jdbc = Database.jdbc("postgresql://agents_service:p%40ss%3Aword@ep-cool-1234-pooler"
                + ".eu-west-2.aws.neon.tech/neondb?sslmode=require&channel_binding=require");
        assertEquals("jdbc:postgresql://ep-cool-1234-pooler.eu-west-2.aws.neon.tech/neondb"
                + "?sslmode=require&channelBinding=require&prepareThreshold=0"
                + "&ApplicationName=atm-support-agent", jdbc.url());
        assertEquals("agents_service", jdbc.user());
        assertEquals("p@ss:word", jdbc.password());
        assertFalse(jdbc.toString().contains("p@ss"), "the password is never logged");
    }

    @Test
    void keepsThePortAndDefaultsToSsl() {
        Database.Jdbc jdbc = Database.jdbc("postgres://u:p@localhost:5433/support");
        assertEquals("jdbc:postgresql://localhost:5433/support?sslmode=require&prepareThreshold=0"
                + "&ApplicationName=atm-support-agent", jdbc.url());
        assertEquals("jdbc:postgresql://localhost:5433/support?sslmode=disable&prepareThreshold=0"
                + "&ApplicationName=atm-support-agent",
                Database.jdbc("postgres://u:p@localhost:5433/support?sslmode=disable").url());
    }

    @Test
    void refusesOtherUrls() {
        assertThrows(IllegalArgumentException.class, () -> Database.jdbc("mysql://u:p@h/db"));
    }

    @Test
    void readsTheCostFromARunRecord() {
        assertEquals(0, new java.math.BigDecimal("0.00003").compareTo(
                RunCost.amount("{\"run\":{\"cost\":{\"currency\":null,\"amount\":0.00003}}}").orElseThrow()));
        assertEquals(Optional.empty(), RunCost.amount("{\"run\":{}}"));
    }
}

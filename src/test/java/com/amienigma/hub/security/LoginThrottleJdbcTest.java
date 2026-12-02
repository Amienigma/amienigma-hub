package com.amienigma.hub.security;

import com.amienigma.hub.TestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginThrottleJdbcTest extends TestSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private static Clock at(Instant t) { return Clock.fixed(t, ZoneOffset.UTC); }

    @Test
    void locksAfterFiveFailuresThenUnlocksAfterTheWindow() {
        var t = new LoginThrottle(jdbc, tx);
        Instant start = Instant.parse("2026-11-22T07:00:00Z");
        t.setClock(at(start));
        for (int i = 0; i < 4; i++) t.failure("Ghost", "10.2.0.1");
        assertThat(t.isLocked("ghost", "10.2.0.9")).isFalse();
        t.failure("ghost", "10.2.0.1");
        assertThat(t.isLocked("GHOST ", "10.2.0.9")).isTrue();

        t.setClock(at(start.plus(LoginThrottle.WINDOW).plusSeconds(1)));
        assertThat(t.isLocked("ghost", "10.2.0.9")).isFalse();
        // the old window expired, so one more failure starts a new count instead of re-locking
        t.failure("ghost", "10.2.0.1");
        assertThat(t.isLocked("ghost", "10.2.0.9")).isFalse();
    }

    @Test
    void ipLockAfterTwentyFailuresAcrossAccountsAndSuccessClearsOnlyTheAccount() {
        var t = new LoginThrottle(jdbc, tx);
        for (int i = 0; i < 20; i++) t.failure("spray" + i, "10.3.0.1");
        assertThat(t.isLocked("someone-else", "10.3.0.1")).isTrue();
        assertThat(t.isLocked("someone-else", "10.3.0.2")).isFalse();

        for (int i = 0; i < 5; i++) t.failure("victim", "10.4.0.1");
        t.success("victim");
        assertThat(t.isLocked("victim", "10.4.0.2")).isFalse();
    }

    @Test
    void sweepRemovesOnlyExpiredBuckets() {
        var t = new LoginThrottle(jdbc, tx);
        Instant start = Instant.parse("2026-11-22T07:00:00Z");
        t.setClock(at(start));
        t.failure("old", "10.5.0.1");
        t.setClock(at(start.plus(Duration.ofHours(1))));
        t.failure("fresh", "10.5.0.2");
        assertThat(t.sweep()).isEqualTo(2); // u:old and ip:10.5.0.1
        assertThat(jdbc.queryForObject("select count(*) from login_bucket", Integer.class)).isEqualTo(2);
    }
}

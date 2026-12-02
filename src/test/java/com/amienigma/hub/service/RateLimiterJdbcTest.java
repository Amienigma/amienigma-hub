package com.amienigma.hub.service;

import com.amienigma.hub.TestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterJdbcTest extends TestSupport {
    @Autowired JdbcTemplate jdbc;

    @Test
    void slidingWindowIsSharedBetweenInstances() {
        var a = new RateLimiter(jdbc);
        var b = new RateLimiter(jdbc);   // a second "instance" on the same database
        Instant t0 = Instant.parse("2026-11-22T07:00:00Z");
        a.setClock(Clock.fixed(t0, ZoneOffset.UTC));
        b.setClock(Clock.fixed(t0.plusSeconds(1), ZoneOffset.UTC));
        a.check("post:7", 3, Duration.ofMinutes(1));
        b.check("post:7", 3, Duration.ofMinutes(1));
        a.check("post:7", 3, Duration.ofMinutes(1));
        assertThatThrownBy(() -> b.check("post:7", 3, Duration.ofMinutes(1))).isInstanceOf(Errors.RateLimited.class);
        b.check("post:8", 3, Duration.ofMinutes(1)); // other keys unaffected

        b.setClock(Clock.fixed(t0.plusSeconds(61), ZoneOffset.UTC));
        b.check("post:7", 3, Duration.ofMinutes(1)); // first two hits slid out of the window
    }

    @Test
    void sweepDropsOldRowsAndDisabledLimiterWritesNothing() {
        var r = new RateLimiter(jdbc);
        Instant t0 = Instant.parse("2026-11-22T07:00:00Z");
        r.setClock(Clock.fixed(t0, ZoneOffset.UTC));
        r.check("wall:1", 10, Duration.ofMinutes(1));
        r.setClock(Clock.fixed(t0.plus(Duration.ofHours(3)), ZoneOffset.UTC));
        r.check("wall:1", 10, Duration.ofMinutes(1));
        assertThat(r.sweep()).isEqualTo(1);

        r.setEnabled(false);
        Integer before = jdbc.queryForObject("select count(*) from rate_event", Integer.class);
        r.check("wall:1", 1, Duration.ofMinutes(1));
        r.check("wall:1", 1, Duration.ofMinutes(1));
        assertThat(jdbc.queryForObject("select count(*) from rate_event", Integer.class)).isEqualTo(before);
    }
}

package com.amienigma.hub.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sliding-window limiter keyed by action + user/IP, stored in the database (table {@code rate_event}) so every
 * instance of a horizontally scaled / serverless deployment shares the same counts.
 */
@Component
public class RateLimiter {
    static final Duration RETAIN = Duration.ofHours(2);

    private final JdbcTemplate jdbc;
    private final AtomicInteger ops = new AtomicInteger();
    private volatile boolean enabled = true;
    private Clock clock = Clock.systemUTC();

    public RateLimiter(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    void setClock(Clock clock) { this.clock = clock; }

    public void check(String key, int max, Duration window) {
        if (!enabled) return;
        String bucket = key.length() > 200 ? key.substring(0, 200) : key;
        long now = clock.millis();
        Integer n = jdbc.queryForObject("select count(*) from rate_event where bucket = ? and at_ms > ?",
                Integer.class, bucket, now - window.toMillis());
        if (n != null && n >= max) throw new Errors.RateLimited();
        jdbc.update("insert into rate_event (bucket, at_ms) values (?, ?)", bucket, now);
        if (ops.incrementAndGet() % 50 == 0) sweep();
    }

    public void reset() { jdbc.update("delete from rate_event"); }
    public int sweep() {
        return jdbc.update("delete from rate_event where at_ms < ?", clock.millis() - RETAIN.toMillis());
    }
}

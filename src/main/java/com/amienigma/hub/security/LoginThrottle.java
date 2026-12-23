package com.amienigma.hub.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Locale;

/**
 * Failed-login throttle. 5 failures for one account (or 20 from one IP) inside 15 minutes
 * locks further attempts for 15 minutes. Stored in the database (table {@code login_bucket}) so the lock holds
 * across every instance of a serverless / multi-instance deployment.
 */
@Component
public class LoginThrottle {
    static final int MAX_PER_ACCOUNT = 5;
    static final int MAX_PER_IP = 20;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private record Bucket(int count, long firstMs, Long lockedUntilMs) {}

    private final JdbcTemplate jdbc;
    private final AtomicInteger ops = new AtomicInteger();
    private final TransactionTemplate tx;
    private Clock clock = Clock.systemUTC();

    public LoginThrottle(JdbcTemplate jdbc, TransactionTemplate tx) { this.jdbc = jdbc; this.tx = tx; }

    void setClock(Clock clock) { this.clock = clock; }

    public boolean isLocked(String username, String ip) {
        return locked("u:" + norm(username)) || locked("ip:" + ip);
    }

    public void failure(String username, String ip) {
        bump("u:" + norm(username), MAX_PER_ACCOUNT);
        bump("ip:" + ip, MAX_PER_IP);
    }

    public void success(String username) {
        jdbc.update("delete from login_bucket where bucket = ?", key("u:" + norm(username)));
    }

    public void reset() { jdbc.update("delete from login_bucket"); }

    private Bucket find(String key, boolean forUpdate) {
        List<Bucket> rows = jdbc.query(
                "select fail_count, first_ms, locked_until_ms from login_bucket where bucket = ?" + (forUpdate ? " for update" : ""),
                (rs, i) -> new Bucket(rs.getInt(1), rs.getLong(2), (Long) rs.getObject(3, Long.class)), key);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean locked(String raw) {
        Bucket b = find(key(raw), false);
        return b != null && b.lockedUntilMs() != null && clock.millis() < b.lockedUntilMs();
    }

    private void bump(String raw, int max) {
        String key = key(raw);
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                tx.executeWithoutResult(s -> {
                    long now = clock.millis();
                    Bucket b = find(key, true);
                    if (b == null) {
                        jdbc.update("insert into login_bucket (bucket, fail_count, first_ms, locked_until_ms) values (?, ?, ?, ?)",
                                key, 1, now, 1 >= max ? now + WINDOW.toMillis() : null);
                        return;
                    }
                    if (now > b.firstMs() + WINDOW.toMillis()) b = new Bucket(0, now, null);
                    int c = b.count() + 1;
                    Long lock = c >= max ? Long.valueOf(now + WINDOW.toMillis()) : b.lockedUntilMs();
                    jdbc.update("update login_bucket set fail_count = ?, first_ms = ?, locked_until_ms = ? where bucket = ?",
                            c, b.firstMs(), lock, key);
                });
                if (ops.incrementAndGet() % 50 == 0) sweep();
                return;
            } catch (DuplicateKeyException race) {
                // another instance inserted the same bucket first; retry as an update
            }
        }
    }

    private static String key(String raw) { return raw.length() > 300 ? raw.substring(0, 300) : raw; }
    private static String norm(String u) { return u == null ? "" : u.trim().toLowerCase(Locale.ROOT); }
    public int sweep() {
        long now = clock.millis();
        return jdbc.update("delete from login_bucket where first_ms < ? and (locked_until_ms is null or locked_until_ms < ?)",
                now - 2 * WINDOW.toMillis(), now);
    }
}

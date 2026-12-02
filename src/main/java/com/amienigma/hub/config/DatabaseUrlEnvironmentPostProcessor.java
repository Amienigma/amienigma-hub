package com.amienigma.hub.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lets the app run on hosts that hand out a libpq-style URL (Vercel Marketplace Neon, Heroku, Render, Railway):
 * {@code postgres://user:pass@host[:port]/db?sslmode=require}. When {@code HUB_DB_URL} isn't set, the first of
 * {@code DATABASE_URL_UNPOOLED}, {@code POSTGRES_URL_NON_POOLING}, {@code DATABASE_URL}, {@code POSTGRES_URL} is converted
 * into {@code spring.datasource.url/username/password}. The direct (unpooled) endpoint is preferred because Flyway
 * and Hibernate use server-side prepared statements; Hikari keeps the per-instance pool small.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {
    static final String[] CANDIDATES = {"DATABASE_URL_UNPOOLED", "POSTGRES_URL_NON_POOLING", "DATABASE_URL", "POSTGRES_URL"};

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        String explicit = env.getProperty("HUB_DB_URL");
        if (explicit != null && !explicit.isBlank()) return;
        for (String name : CANDIDATES) {
            String raw = env.getProperty(name);
            if (raw == null || raw.isBlank()) continue;
            Map<String, Object> props = toJdbc(raw);
            if (props != null) {
                env.getPropertySources().addFirst(new MapPropertySource("hubDatabaseUrl", props));
                return;
            }
        }
    }

    /** Converts a libpq URL into Spring datasource properties, or returns null if it isn't one. */
    static Map<String, Object> toJdbc(String raw) {
        URI u;
        try { u = URI.create(raw.trim()); } catch (IllegalArgumentException e) { return null; }
        if (!"postgres".equals(u.getScheme()) && !"postgresql".equals(u.getScheme())) return null;
        if (u.getHost() == null) return null;
        StringBuilder url = new StringBuilder("jdbc:postgresql://").append(u.getHost());
        if (u.getPort() > 0) url.append(':').append(u.getPort());
        String db = u.getRawPath() == null || u.getRawPath().isEmpty() ? "/postgres" : u.getRawPath();
        url.append(db);
        StringBuilder q = new StringBuilder();
        boolean ssl = false;
        if (u.getRawQuery() != null) {
            for (String part : u.getRawQuery().split("&")) {
                String k = part.contains("=") ? part.substring(0, part.indexOf('=')) : part;
                // libpq-only options pgjdbc rejects or ignores
                if (k.equals("channel_binding") || k.equals("pgbouncer") || k.equals("connect_timeout") || k.isEmpty()) continue;
                if (k.equals("sslmode")) ssl = true;
                q.append(q.isEmpty() ? "" : "&").append(part);
            }
        }
        if (!ssl && !isLocal(u.getHost())) q.append(q.isEmpty() ? "" : "&").append("sslmode=require");
        if (!q.isEmpty()) url.append('?').append(q);

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("spring.datasource.url", url.toString());
        String info = u.getRawUserInfo();
        if (info != null) {
            int c = info.indexOf(':');
            props.put("spring.datasource.username", decode(c < 0 ? info : info.substring(0, c)));
            if (c >= 0) props.put("spring.datasource.password", decode(info.substring(c + 1)));
        }
        return props;
    }

    private static boolean isLocal(String host) { return host.equals("localhost") || host.equals("127.0.0.1") || host.equals("db"); }
    private static String decode(String s) { return URLDecoder.decode(s, StandardCharsets.UTF_8); }

    @Override public int getOrder() { return Ordered.LOWEST_PRECEDENCE; }
}

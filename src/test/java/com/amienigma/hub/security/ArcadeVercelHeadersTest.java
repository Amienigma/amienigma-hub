package com.amienigma.hub.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class ArcadeVercelHeadersTest {
    @Test
    void vercelArcadeRoutesMirrorSpringSecurityHeaders() throws Exception {
        JsonNode config = new ObjectMapper().readTree(Path.of("vercel.json").toFile());
        Map<String, String> expected = Map.of(
                "Content-Security-Policy", SecurityConfig.ARCADE_CSP,
                "X-Frame-Options", "SAMEORIGIN",
                "X-Content-Type-Options", "nosniff",
                "Referrer-Policy", "strict-origin-when-cross-origin",
                "Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()",
                "Strict-Transport-Security", "max-age=31536000 ; includeSubDomains",
                "Cross-Origin-Opener-Policy", "same-origin");

        Set<String> arcadeSources = new HashSet<>();
        for (JsonNode rule : config.path("headers")) {
            String source = rule.path("source").asText();
            Map<String, String> actual = new LinkedHashMap<>();
            for (JsonNode h : rule.path("headers")) {
                String previous = actual.put(h.path("key").asText(), h.path("value").asText());
                assertThat(previous).as(source + " duplicate header").isNull();
            }
            if (source.equals("/arcade") || source.equals("/arcade/:path*")) {
                arcadeSources.add(source);
                assertThat(actual).as(source).containsExactlyInAnyOrderEntriesOf(expected);
            } else {
                // The arcade's relaxed CSP must not be applied to other static assets.
                assertThat(actual.values()).as(source).doesNotContain(SecurityConfig.ARCADE_CSP);
            }
        }
        assertThat(arcadeSources).containsExactlyInAnyOrder("/arcade", "/arcade/:path*");
    }
}

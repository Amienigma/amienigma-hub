package com.amienigma.hub;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Over a real HTTP port (no MockMvc test hooks): anonymous visitors get a CSRF cookie but never a session, so
 * crawlers and drive-by traffic don't write rows to spring_session; static files are CDN-cacheable.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StatelessAnonymousTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<Void> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void anonymousPagesSetOnlyTheCsrfCookieAndStaticFilesAreCacheable() throws Exception {
        Integer before = jdbc.queryForObject("select count(*) from spring_session", Integer.class);
        for (String p : List.of("/", "/forum", "/archive", "/studio", "/wall", "/polls", "/login", "/register")) {
            HttpResponse<Void> r = get(p);
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            List<String> cookies = r.headers().allValues("Set-Cookie");
            assertThat(cookies).as(p).noneMatch(c -> c.startsWith("SESSION=") || c.startsWith("JSESSIONID="));
        }
        assertThat(get("/login").headers().allValues("Set-Cookie")).anyMatch(c -> c.startsWith("XSRF-TOKEN=") && c.contains("HttpOnly"));
        assertThat(jdbc.queryForObject("select count(*) from spring_session", Integer.class)).isEqualTo(before);

        HttpResponse<Void> css = get("/css/app.css");
        assertThat(css.headers().firstValue("Cache-Control").orElse("")).contains("public").contains("s-maxage=86400");
        assertThat(get("/wasm/step808.wasm").headers().firstValue("Content-Type").orElse("")).isEqualTo("application/wasm");
    }
}

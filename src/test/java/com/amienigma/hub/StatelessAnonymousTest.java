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
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    private HttpResponse<String> getBody(String path, String cookie) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (cookie != null) b.header("Cookie", cookie);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void anonymousPublicPagesAreCdnCacheableWithoutCookiesOrCsrfTokens() throws Exception {
        for (String p : List.of("/", "/work", "/consolidations", "/downloads", "/apps", "/topics", "/archive",
                "/studio", "/?bye")) {
            HttpResponse<String> r = getBody(p, null);
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            String cc = r.headers().firstValue("Cache-Control").orElse("");
            assertThat(cc).as(p).contains("public").contains("s-maxage=86400").doesNotContain("no-store");
            assertThat(r.headers().allValues("Pragma")).as(p).isEmpty();
            assertThat(r.headers().allValues("Set-Cookie")).as(p).isEmpty();
            assertThat(r.headers().allValues("Vary")).as(p).noneMatch(v -> v.toLowerCase().contains("cookie"));
            assertThat(r.body()).as(p).doesNotContain("name=\"_csrf\"");
        }
        for (String p : List.of("/forum", "/wall", "/polls")) {
            HttpResponse<String> r = getBody(p, null);
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            String cc = r.headers().firstValue("Cache-Control").orElse("");
            assertThat(cc).as(p).contains("public").contains("s-maxage=3600").doesNotContain("no-store");
            assertThat(r.headers().allValues("Set-Cookie")).as(p).isEmpty();
            assertThat(r.headers().allValues("Vary")).as(p).noneMatch(v -> v.toLowerCase().contains("cookie"));
            assertThat(r.body()).as(p).doesNotContain("name=\"_csrf\"");
        }
        HttpResponse<String> nf = getBody("/no-such-page-probe", null);
        assertThat(nf.statusCode()).isEqualTo(404);
        assertThat(nf.headers().firstValue("Cache-Control").orElse("")).contains("public").contains("s-maxage=86400").doesNotContain("no-store");
    }

    @Test
    void loginRegisterAndPrivateMarkerAreNeverPubliclyCached() throws Exception {
        for (String p : List.of("/login", "/register", "/?__hub_private=1", "/work?__hub_private=1")) {
            HttpResponse<String> r = getBody(p, null);
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            assertThat(r.headers().firstValue("Cache-Control").orElse("")).as(p).isEqualTo("private, no-store");
        }
        // Sign-in still gets its CSRF token and cookie.
        HttpResponse<String> login = getBody("/login", null);
        assertThat(login.body()).contains("name=\"_csrf\"");
        assertThat(login.headers().allValues("Set-Cookie")).anyMatch(c -> c.startsWith("XSRF-TOKEN="));
        // Requests that carry a session cookie are not served as cacheable anonymous pages.
        HttpResponse<String> stale = getBody("/work", "SESSION=deadbeef");
        assertThat(stale.headers().firstValue("Cache-Control").orElse("")).isEqualTo("private, no-store");
        // Non-GET requests are never publicly cached.
        HttpResponse<Void> post = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/login"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding());
        assertThat(post.headers().firstValue("Cache-Control").orElse("")).contains("no-store").doesNotContain("public");
    }

    private static String cookieValue(List<String> setCookies, String name) {
        for (String c : setCookies) if (c.startsWith(name + "=")) return c.substring(name.length() + 1).split(";", 2)[0];
        return null;
    }

    @Test
    void signedInPagesArePrivateAndNeverPubliclyCached() throws Exception {
        HttpClient jar = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        String base = "http://localhost:" + port;
        HttpResponse<String> form = jar.send(HttpRequest.newBuilder(URI.create(base + "/register")).build(), BodyHandlers.ofString());
        String xsrf = cookieValue(form.headers().allValues("Set-Cookie"), "XSRF-TOKEN");
        Matcher m = Pattern.compile("name=\"_csrf\" content=\"([^\"]+)\"").matcher(form.body());
        assertThat(m.find()).isTrue();
        String token = m.group(1);
        if (xsrf == null) xsrf = token;
        String body = "username=cacheowner1&email=cacheowner1@example.com&password=Neon-corridor-808&confirm=Neon-corridor-808&_csrf="
                + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
        HttpResponse<Void> reg = jar.send(HttpRequest.newBuilder(URI.create(base + "/register"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", "XSRF-TOKEN=" + xsrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), BodyHandlers.discarding());
        assertThat(reg.statusCode()).isEqualTo(302);
        String session = cookieValue(reg.headers().allValues("Set-Cookie"), "SESSION");
        assertThat(session).as("session after register").isNotNull();

        for (String p : List.of("/", "/work", "/forum", "/settings", "/messages")) {
            HttpResponse<String> r = jar.send(HttpRequest.newBuilder(URI.create(base + p))
                    .header("Cookie", "SESSION=" + session).build(), BodyHandlers.ofString());
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            assertThat(r.body()).as(p).contains("Sign out");
            assertThat(r.headers().firstValue("Cache-Control").orElse("")).as(p).isEqualTo("private, no-store");
        }
    }
}

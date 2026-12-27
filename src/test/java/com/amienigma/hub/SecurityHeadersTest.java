package com.amienigma.hub;

import com.amienigma.hub.work.WorkCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityHeadersTest extends TestSupport {
    @Autowired WorkCatalog work;

    private static Map<String, String> directives(String csp) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String part : csp.split(";")) {
            String[] pair = part.trim().split("\\s+", 2);
            result.put(pair[0], pair.length > 1 ? pair[1] : "");
        }
        return result;
    }

    @Test
    void mainPagesHaveTightenedCspAndOpenerPolicy() throws Exception {
        for (String path : List.of("/", "/apps", "/login", "/projects/nocturne")) {
            var r = mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().doesNotExist("Pragma"))
                    .andReturn().getResponse();
            var csp = directives(r.getHeader("Content-Security-Policy"));
            assertThat(csp.get("frame-src")).isEqualTo(
                    "https://amienigma.github.io https://amienigma-llm.vercel.app https://108-lock.vercel.app https://flying-valley-e26lew0.vercel.app");
            assertThat(csp.get("form-action")).isEqualTo("'self'");
            assertThat(csp.get("frame-ancestors")).isEqualTo("'none'");
            assertThat(csp.get("object-src")).isEqualTo("'none'");
        }
        Set<String> used = new HashSet<>();
        used.add("https://amienigma.github.io"); // NOCTURNE on its project page
        work.apps().stream().filter(WorkCatalog.App::framed).forEach(a -> {
            URI u = URI.create(a.url());
            used.add(u.getScheme() + "://" + u.getAuthority());
        });
        assertThat(used).containsExactlyInAnyOrderElementsOf(WorkCatalog.EMBED_ORIGINS);
    }

    @Test
    void arcadeHasOpenerPolicyAndKeepsItsScopedCsp() throws Exception {
        mvc.perform(get("/arcade/pink-bunny/index.html").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
        var r = mvc.perform(get("/arcade/pink-bunny/index.html")).andExpect(status().isOk())
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()"))
                .andExpect(header().doesNotExist("Pragma"))
                .andReturn().getResponse();
        var csp = directives(r.getHeader("Content-Security-Policy"));
        assertThat(csp.get("frame-ancestors")).isEqualTo("'self'");
        assertThat(csp.get("form-action")).isEqualTo("'none'");
    }

    @Test
    void embeddedAppsAreSandboxedWithOnlyNeededPermissions() throws Exception {
        Map<String, String> expected = Map.of(
                "amienigma-ai", "allow-scripts allow-same-origin allow-forms allow-popups",
                "108-lock", "allow-scripts allow-same-origin allow-downloads",
                "html-runtime", "allow-scripts allow-same-origin allow-forms allow-popups allow-downloads");
        for (var entry : expected.entrySet()) {
            String html = mvc.perform(get("/apps/" + entry.getKey())).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            var frames = Pattern.compile("<iframe\\b[^>]*>").matcher(html).results().map(m -> m.group()).toList();
            assertThat(frames).hasSize(1);
            assertThat(frames.get(0)).contains("class=\"embed-frame app-frame\"", "sandbox=\"" + entry.getValue() + "\"")
                    .doesNotContain("allow-top-navigation", "allow-popups-to-escape-sandbox");
        }
        mvc.perform(get("/projects/nocturne")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-src=\"https://amienigma.github.io/nocturne/\"")));
        String js;
        try (var in = new ClassPathResource("static/js/app.js").getInputStream()) {
            js = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String sandbox = "f.setAttribute(\"sandbox\", \"allow-scripts allow-same-origin allow-forms allow-popups allow-downloads\");";
        assertThat(js).contains(sandbox);
        assertThat(js.indexOf(sandbox)).isLessThan(js.indexOf("f.src = src"));
    }

    @Test
    void privatePagesRemainUncachedWithoutPragma() throws Exception {
        var u = newUser("headers");
        for (String path : List.of("/login", "/register")) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "private, no-store"))
                    .andExpect(header().doesNotExist("Pragma"));
        }
        mvc.perform(get("/settings").with(as(u))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().doesNotExist("Pragma"));
        mvc.perform(post("/register")).andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().doesNotExist("Pragma"));
        mvc.perform(get("/apps/not-an-app").servletPath("/apps/not-an-app")).andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("Pragma"));
        mvc.perform(get("/apps").servletPath("/apps")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.startsWith("public,")))
                .andExpect(header().doesNotExist("Pragma"));
    }

    @Test
    void githubSignInIsAGetNavigationIndependentOfFormAction() throws Exception {
        var registration = CommonOAuth2Provider.GITHUB.getBuilder("github")
                .clientId("test-client").clientSecret("test-secret").scope("read:user").build();
        var filter = new OAuth2AuthorizationRequestRedirectFilter(
                new InMemoryClientRegistrationRepository(registration));
        var req = new MockHttpServletRequest("GET", "/oauth2/authorization/github");
        req.setServletPath("/oauth2/authorization/github");
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, (request, response) -> { throw new AssertionError("OAuth request was not handled"); });
        assertThat(res.getStatus()).isEqualTo(302);
        URI location = URI.create(res.getRedirectedUrl());
        assertThat(location.getScheme() + "://" + location.getAuthority() + location.getPath())
                .isEqualTo("https://github.com/login/oauth/authorize");

        // The login and register templates link to GitHub sign-in instead of submitting a form.
        for (String name : List.of("login", "register")) {
            try (var in = new ClassPathResource("templates/" + name + ".html").getInputStream()) {
                String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertThat(html).contains("<a th:if=\"${githubEnabled}\" class=\"btn\" th:href=\"@{/oauth2/authorization/github}\">");
            }
        }
    }
}

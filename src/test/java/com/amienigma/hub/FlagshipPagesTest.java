package com.amienigma.hub;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Homepage flagship doors, Work/Projects overhaul, indexable flagship landing pages, sitemap, and brand copy checks. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@ActiveProfiles("test")
class FlagshipPagesTest extends TestSupport {
    @Autowired org.springframework.test.web.servlet.MockMvc mockMvc;
    @LocalServerPort int port;
    final HttpClient http = HttpClient.newHttpClient();

    static final String CANONICAL_LINE = "Dark electronic music, internet-culture videos, and browser AI/music tools from Dallas, TX. Roots in Florida.";

    @Test
    void homepageOpensWithCanonicalLineAndThreeFlagshipDoorsAndHidesDeadForumPreview() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body)
                .contains("<title>amienigma — " + CANONICAL_LINE + "</title>")
                .contains("Dark Romanticism / Contemporary Gothic")
                .contains("Dark electronic music, internet-culture videos, and browser AI/music tools")
                .contains("from Dallas, TX. Roots in Florida.")
                .contains("This is not a portfolio. This is a corridor.")
                .contains("Listen — Aliicide").contains("Play — NOCTURNE × 808 PIT").contains("Build — Amienigma AI")
                .contains("href=\"/aliicide-imago\"").contains("href=\"/nocturne\"").contains("href=\"/amienigma-ai\"")
                .contains("id=\"start-here\"").contains("Start Here / IMAGO Release Alerts")
                .contains("https://aliicideofficial.bandcamp.com")
                .contains("id=\"satellites\"")
                .contains("mailto:theoriginalenigmastudios@gmail.com")
                .contains("/_vercel/insights/script.js")
                .doesNotContain("27 public projects")
                .doesNotContain("11 rooms")
                .doesNotContain("IMAGO pending")
                .doesNotContain("Welcome to the corridor")
                .doesNotContain("Share your NOCTURNE patterns")
                .doesNotContain("0 replies");

        // Canonical plain-English line must appear BEFORE the corridor flavor line.
        assertThat(body.indexOf("Dark electronic music, internet-culture videos, and browser AI/music tools"))
                .isLessThan(body.indexOf("This is not a portfolio. This is a corridor."));
        // Start here 3 flagship doors must appear BEFORE Satellites / The Work.
        assertThat(body.indexOf("id=\"flagships\"")).isLessThan(body.indexOf("id=\"satellites\""));
        assertThat(body.indexOf("flagship-doors")).isLessThan(body.indexOf("The Work"));
    }

    @Test
    void workAndProjectsLeadWithThreeFlagshipsAndSatellitesUnderneath() throws Exception {
        for (String path : new String[]{"/work", "/projects"}) {
            String body = mockMvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(body).as(path)
                    .contains("Start here — 3 Flagships")
                    .contains("href=\"/aliicide-imago\"")
                    .contains("href=\"/nocturne\"")
                    .contains("href=\"/amienigma-ai\"")
                    .contains("id=\"satellites\"")
                    .contains("Dallas, TX. Roots in Florida.")
                    .doesNotContain("27 projects")
                    .doesNotContain("21 live");
            assertThat(body.indexOf("id=\"flagships\"")).as(path).isLessThan(body.indexOf("id=\"satellites\""));
        }
    }

    @Test
    void flagshipLandingPagesHaveSeoMetadataAndCanonicalUrls() throws Exception {
        mockMvc.perform(get("/aliicide-imago")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://amienigma.com/aliicide-imago\"")))
                .andExpect(content().string(containsString("<meta name=\"description\"")))
                .andExpect(content().string(containsString("property=\"og:url\" content=\"https://amienigma.com/aliicide-imago\"")))
                .andExpect(content().string(containsString("property=\"og:title\"")))
                .andExpect(content().string(containsString("witch house")))
                .andExpect(content().string(containsString("Cyroten")))
                .andExpect(content().string(containsString("Dallas")))
                .andExpect(content().string(containsString("https://aliicideofficial.bandcamp.com")))
                .andExpect(content().string(containsString("/_vercel/insights/script.js")));
        mockMvc.perform(get("/nocturne")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://amienigma.com/nocturne\"")))
                .andExpect(content().string(containsString("browser beat maker")))
                .andExpect(content().string(containsString("808 drum machine")))
                .andExpect(content().string(containsString("Web Audio sequencer")))
                .andExpect(content().string(containsString("NOCTURNE × 808 PIT")))
                .andExpect(content().string(containsString("https://amienigma.github.io/nocturne/")));
        mockMvc.perform(get("/amienigma-ai")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://amienigma.com/amienigma-ai\"")))
                .andExpect(content().string(containsString("browser AI studio")))
                .andExpect(content().string(containsString("PINKROOT")))
                .andExpect(content().string(containsString("Attachment Translator")))
                .andExpect(content().string(containsString("https://amienigma-llm.vercel.app")));
    }

    @Test
    void sitemapListsFlagshipsAndIsServed() throws Exception {
        mockMvc.perform(get("/sitemap.xml")).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://amienigma.com/aliicide-imago")))
                .andExpect(content().string(containsString("https://amienigma.com/nocturne")))
                .andExpect(content().string(containsString("https://amienigma.com/amienigma-ai")));
        mockMvc.perform(get("/robots.txt")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sitemap: https://amienigma.com/sitemap.xml")));
    }

    @Test
    void indexNowKeyFileIsServedAnonymously() throws Exception {
        mockMvc.perform(get("/3d80b0d114209f412b982bce986eb86e.txt")).andExpect(status().isOk())
                .andExpect(content().string(containsString("3d80b0d114209f412b982bce986eb86e")));
    }

    @Test
    void lineageIsFirstPersonAndLocationIsUnified() throws Exception {
        mockMvc.perform(get("/consolidations")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Cyroten → Aliicide → amienigma")))
                .andExpect(content().string(containsString("continued by amienigma")));
        for (String p : new String[]{"/", "/work", "/projects", "/projects/studio", "/arcade/pink-bunny/index.html", "/aliicide-imago", "/contact"}) {
            String body = mockMvc.perform(get(p)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(body).as(p)
                    .doesNotContain("+10000000000")
                    .doesNotContain("dixonaaron28")
                    .doesNotContainIgnoringCase("allicid");
            assertThat(body.toLowerCase()).as(p)
                    .doesNotContain("s\u00e3o " + "paulo")
                    .doesNotContain("sao " + "paulo")
                    .doesNotContain("tam" + "pa")
                    .doesNotContain("m\u00e9r" + "ida")
                    .doesNotContain("mer" + "ida");
        }
    }

    @Test
    void anonymousFlagshipAndProjectsPagesAreCdnCacheableWithoutCookies() throws Exception {
        for (String p : new String[]{"/aliicide-imago", "/nocturne", "/amienigma-ai", "/projects", "/work", "/contact", "/"}) {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + p)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(r.statusCode()).as(p).isEqualTo(200);
            String cc = r.headers().firstValue("Cache-Control").orElse("");
            assertThat(cc).as(p).contains("public").contains("s-maxage=86400").doesNotContain("no-store");
            assertThat(r.headers().allValues("Set-Cookie")).as(p).isEmpty();
            assertThat(r.body()).as(p).doesNotContain("name=\"_csrf\"");
        }
        HttpResponse<String> priv = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/nocturne?__hub_private=1")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(priv.headers().firstValue("Cache-Control").orElse("")).isEqualTo("private, no-store");
    }
}

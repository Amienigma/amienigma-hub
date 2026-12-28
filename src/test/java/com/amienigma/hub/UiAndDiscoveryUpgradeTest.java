package com.amienigma.hub;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UiAndDiscoveryUpgradeTest extends TestSupport {

    private static final String TRAGEDIES_SLUG = "2026-global-tragedies-year-end-2026-12-27-1735-cst";

    @Test
    void topicsIndexShowsShelfCountsSortAndTypeFilters() throws Exception {
        mvc.perform(get("/topics"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("All shelves")))
                .andExpect(content().string(containsString("pill-count")))
                .andExpect(content().string(containsString("RSS feed")))
                .andExpect(content().string(containsString("/topics/feed.xml")))
                .andExpect(content().string(containsString("Reading list")));

        // Filter to original only: should include Weather logs / Android 17 and exclude External articles
        String originalHtml = mvc.perform(get("/topics").param("type", "original"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(originalHtml).contains("android-17-vulnerabilities-bugs-privacy");
        assertThat(originalHtml).doesNotContain(TRAGEDIES_SLUG);

        // Filter to external only: should include tragedies roundup and exclude original weather logs
        String externalHtml = mvc.perform(get("/topics").param("type", "external"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(externalHtml).contains(TRAGEDIES_SLUG);
        assertThat(externalHtml).doesNotContain("android-17-vulnerabilities-bugs-privacy");

        // Sort oldest first: Nov 2026 weather log appears before Dec 27, 2026 tragedies roundup
        String oldestHtml = mvc.perform(get("/topics").param("sort", "oldest"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(oldestHtml.indexOf("osint-weather-log-2026-11-08-22-10-07"))
                .isLessThan(oldestHtml.indexOf(TRAGEDIES_SLUG));

        // Sort A-Z by title
        mvc.perform(get("/topics").param("sort", "title"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("A–Z")));
    }

    @Test
    void topicDocHasTocPrevNextCopyButtonsDiscussAndSocialMeta() throws Exception {
        String html = mvc.perform(get("/topics/" + TRAGEDIES_SLUG))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jump to section")))
                .andExpect(content().string(containsString("id=\"sec-1-")))
                .andExpect(content().string(containsString("href=\"#sec-1-")))
                .andExpect(content().string(containsString("Copy link")))
                .andExpect(content().string(containsString("Copy citation")))
                .andExpect(content().string(containsString("Save to reading list")))
                .andExpect(content().string(containsString("Discuss in Forum")))
                .andExpect(content().string(containsString("Back to shelf")))
                .andExpect(content().string(containsString("Next in shelf")))
                .andExpect(content().string(containsString("rel=\"canonical\" href=\"https://amienigma.com/topics/" + TRAGEDIES_SLUG + "\"")))
                .andExpect(content().string(containsString("property=\"og:type\" content=\"article\"")))
                .andExpect(content().string(containsString("property=\"og:url\" content=\"https://amienigma.com/topics/" + TRAGEDIES_SLUG + "\"")))
                .andExpect(content().string(containsString("name=\"twitter:title\"")))
                .andExpect(content().string(containsString("name=\"twitter:description\"")))
                .andReturn().getResponse().getContentAsString();

        // Guest Discuss link goes to board; signed-in Discuss link goes to pre-filled /new form
        assertThat(html).contains("href=\"/forum/c/lounge\"");

        var u = newUser("discuss");
        String authHtml = mvc.perform(get("/topics/" + TRAGEDIES_SLUG).with(as(u)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(authHtml).contains("/forum/c/lounge/new?title=");

        // Pre-filled forum new-thread form renders draft_title and draft_body
        mvc.perform(get("/forum/c/lounge/new")
                        .param("title", "Roundup discussion")
                        .param("body", "Discussing https://amienigma.com/topics/" + TRAGEDIES_SLUG)
                        .with(as(u)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Roundup discussion")))
                .andExpect(content().string(containsString(TRAGEDIES_SLUG)));
    }

    @Test
    void globalSearchApiReturnsCategorizedHitsAcrossSections() throws Exception {
        mvc.perform(get("/api/search").param("q", "tragedies"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.query").value("tragedies"))
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.groups[0].category").value("Topic Archive"))
                .andExpect(jsonPath("$.groups[0].items[0].url").value("/topics/" + TRAGEDIES_SLUG));

        mvc.perform(get("/api/search").param("q", "NOCTURNE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Work & Apps")))
                .andExpect(content().string(containsString("Downloads")));

        mvc.perform(get("/api/search").param("q", "Clearwater"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Downloads")))
                .andExpect(content().string(containsString("/downloads#rose-ball-launcher")));
    }

    @Test
    void dynamicSitemapAndRssFeedAreValidXml() throws Exception {
        String sitemap = mvc.perform(get("/sitemap.xml"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/xml")))
                .andReturn().getResponse().getContentAsString();
        Document smDoc = parseXml(sitemap);
        assertThat(smDoc.getDocumentElement().getTagName()).isEqualTo("urlset");
        assertThat(sitemap).contains("https://amienigma.com/topics/" + TRAGEDIES_SLUG);
        assertThat(sitemap).contains("https://amienigma.com/archive/");
        assertThat(sitemap).doesNotContain("publica");

        String rss = mvc.perform(get("/topics/feed.xml"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/rss+xml")))
                .andReturn().getResponse().getContentAsString();
        Document rssDoc = parseXml(rss);
        assertThat(rssDoc.getDocumentElement().getTagName()).isEqualTo("rss");
        assertThat(rss).contains("<title>Amienigma Hub — Topic Archive</title>");
        assertThat(rss).contains("https://amienigma.com/topics/" + TRAGEDIES_SLUG);
        assertThat(rss).contains("<category>Global News Feed</category>");
    }

    @Test
    void homePageShowsLatestInArchiveStripAndHeaderTools() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Latest in the Archive")))
                .andExpect(content().string(containsString("/topics/" + TRAGEDIES_SLUG)))
                .andExpect(content().string(containsString("id=\"open-quick-search\"")))
                .andExpect(content().string(containsString("id=\"reading-comfort-btn\"")))
                .andExpect(content().string(containsString("id=\"back-to-top\"")))
                .andExpect(content().string(containsString("id=\"qsearch-modal\"")))
                .andExpect(content().string(not(containsString("onclick="))))
                .andExpect(content().string(not(containsString("style=\""))));
    }

    @Test
    void readingListPageAndAccountBookmarksApiWork() throws Exception {
        // Public reading list page works for guests
        mvc.perform(get("/reading-list"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reading List")));

        // /api/bookmarks requires authentication
        mvc.perform(get("/api/bookmarks"))
                .andExpect(status().is3xxRedirection());

        // Signed-in user can save, list, see on /reading-list, and delete bookmarks
        var u = newUser("reader");
        mvc.perform(post("/api/bookmarks")
                        .with(as(u))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slug\":\"" + TRAGEDIES_SLUG + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.slugs[0]").value(TRAGEDIES_SLUG));

        mvc.perform(get("/api/bookmarks").with(as(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signedIn").value(true))
                .andExpect(jsonPath("$.slugs[0]").value(TRAGEDIES_SLUG));

        mvc.perform(get("/reading-list").with(as(u)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TRAGEDIES_SLUG)));

        mvc.perform(delete("/api/bookmarks/" + TRAGEDIES_SLUG)
                        .with(as(u))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.slugs").isEmpty());
    }

    private static Document parseXml(String xml) throws Exception {
        var f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }
}

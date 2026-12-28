package com.amienigma.hub;

import com.amienigma.hub.topics.TopicCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HavanaOriginalArticleTest extends TestSupport {
    @Autowired TopicCatalog topics;
    private static final String SLUG = "havana-port-precision-strikes-2026-12-28-0123-cst";
    private static final String URL = "https://amienigma.com/topics/" + SLUG;

    private String raw(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return HtmlUtils.htmlUnescape(raw(request));
    }

    private String firstTopic(String html) {
        var m = java.util.regex.Pattern.compile("href=\"/topics/([a-z0-9-]+)\"").matcher(html);
        while (m.find()) {
            if (!m.group(1).equals("feed")) return m.group(1);
        }
        return null;
    }

    @Test
    void rendersVerbatimOriginalArticleWithAttributionAndTimestamp() throws Exception {
        String fixture;
        try (var in = new ClassPathResource("topics/havana-port-2026-12-28.txt").getInputStream()) {
            fixture = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String[] lines = fixture.strip().split("\n");
        var d = topics.find(SLUG).orElseThrow();
        assertThat(d.title()).isEqualTo(lines[0]);
        assertThat(d.shelf()).isEqualTo("Global News Feed");
        assertThat(d.kind()).isEqualTo("Original article");
        assertThat(d.externalSource()).isFalse();
        assertThat(topics.external(d)).isEmpty();
        assertThat(d.date()).isEqualTo("2026-12-28");
        assertThat(d.publishedAt()).isEqualTo("2026-12-28T01:23:00-06:00");
        assertThat(d.author()).isEqualTo("amienigma");

        String html = page(get("/topics/" + SLUG));
        int start = html.indexOf("<div id=\"sec-full-text\" class=\"original-body\">");
        assertThat(start).isGreaterThanOrEqualTo(0);
        String body = html.substring(start, html.indexOf("</div>", start));
        int cursor = 0;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.startsWith("* ")) line = line.substring(2);
            int found = body.indexOf(">" + line + "<", cursor);
            assertThat(found).as(line).isGreaterThanOrEqualTo(0);
            cursor = found + line.length();
        }
        assertThat(body.split("<li>", -1)).hasSize(4);
        assertThat(body).contains("<ul>",
                "<h2 class=\"anchor-section\" id=\"sec-1-the-buildup\">The Buildup</h2>",
                "<h2 class=\"anchor-section\" id=\"sec-2-the-fallout\">The Fallout</h2>");
        assertThat(html).contains("<h1 class=\"chrome topic-title\">" + lines[0] + "</h1>",
                "Written by amienigma", "Monday, December 28, 2026", "1:23 AM CST",
                "2026-12-28 01:23 CST", "datetime=\"2026-12-28T01:23:00-06:00\"",
                "Jump to section", "href=\"#sec-1-the-buildup\"", "href=\"#sec-2-the-fallout\"",
                "Copy link", "Copy citation", "Save to reading list", "Discuss in Forum",
                "Next in shelf", "rel=\"canonical\" href=\"" + URL + "\"",
                "property=\"og:title\" content=\"" + lines[0] + " · Amienigma Hub\"",
                "property=\"og:description\" content=\"" + topics.summaryFor(d) + "\"",
                "name=\"twitter:title\" content=\"" + lines[0] + " · Amienigma Hub\"",
                "name=\"twitter:description\" content=\"" + topics.summaryFor(d) + "\"");
        assertThat(html).doesNotContain("class=\"external-banner\"", "External source —");
        assertThat(topics.citationFor(d)).contains("amienigma", "Monday, December 28, 2026", "1:23 AM CST", URL);

        String article = html.substring(html.indexOf("<article"), html.indexOf("</article>"));
        assertThat(article).doesNotContain("<script", "<style", " style=", " onclick=");
    }

    @Test
    void appearsFirstInOriginalArchiveHomepageAndDiscoveryFeeds() throws Exception {
        assertThat(topics.latest(4).get(0).slug()).isEqualTo(SLUG);
        for (var request : List.of(
                get("/topics").param("sort", "newest"),
                get("/topics").param("shelf", "Global News Feed"),
                get("/topics").param("type", "original"),
                get("/topics").param("type", "original").param("shelf", "Global News Feed"))) {
            String html = page(request);
            assertThat(firstTopic(html.substring(html.indexOf("<main")))).isEqualTo(SLUG);
        }
        assertThat(topics.search("", "Global News Feed", "newest", "external"))
                .noneMatch(h -> h.doc().slug().equals(SLUG));
        assertThat(page(get("/topics").param("type", "external").param("shelf", "Global News Feed")))
                .doesNotContain("/topics/" + SLUG);

        String home = page(get("/"));
        assertThat(home).contains("Latest in the Archive");
        assertThat(firstTopic(home.substring(home.indexOf("latest-topics-strip")))).isEqualTo(SLUG);

        assertThat(page(get("/sitemap.xml")))
                .contains("<loc>" + URL + "</loc><lastmod>2026-12-28</lastmod>");
        String feed = raw(get("/topics/feed.xml"));
        String firstItem = feed.substring(feed.indexOf("<item>"), feed.indexOf("</item>"));
        assertThat(firstItem).contains("<link>" + URL + "</link>",
                "<pubDate>Mon, 28 Dec 2026 01:23:00 -0600</pubDate>",
                "<category>Global News Feed</category>");
    }
}

package com.amienigma.hub;

import com.amienigma.hub.topics.TopicCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TopicsTest extends TestSupport {
    @Autowired TopicCatalog topics;

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[a-z]{2,}");

    @Test
    void catalogIsTopicOnly() {
        assertThat(topics.all()).isNotEmpty();
        topics.all().forEach(d -> {
            assertThat(d.slug()).matches("^[a-z0-9-]+$");
            assertThat(EMAIL.matcher(d.text()).find()).as("no email addresses in " + d.slug()).isFalse();
        });
        assertThat(topics.placeCount()).isGreaterThan(0);
    }

    @Test
    void weatherBreakdownIsOnTheWeatherLogsShelf() throws Exception {
        var d = topics.find("north-texas-melissa-atmospheric-breakdown-2026").orElseThrow();
        assertThat(d.shelf()).isEqualTo("Weather logs");
        assertThat(d.text().indexOf("Part 1: Monday, Dec 21")).isLessThan(d.text().indexOf("Part 2: Friday, Dec 25"));
        assertThat(topics.shelves()).contains("Weather logs");
        mvc.perform(get("/topics/north-texas-melissa-atmospheric-breakdown-2026")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Pacific Decadal Oscillation (PDO)")));
    }

    @Test
    void texasRegionalWeatherBreakdownIsOnTheWeatherLogsShelf() throws Exception {
        var d = topics.find("texas-regional-weather-breakdown-2026-12-23").orElseThrow();
        assertThat(d.shelf()).isEqualTo("Weather logs");
        assertThat(d.text()).contains("Segment 9: South Texas & The Rio Grande Valley");
        mvc.perform(get("/topics/texas-regional-weather-breakdown-2026-12-23")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Broadcast Sign-Off")));
    }

    @Test
    void megaspeedIsAnAttributedExternalArticleOnTheGlobalNewsShelf() throws Exception {
        var slug = "megaspeed-singapore-charges-2026-12-24";
        var d = topics.find(slug).orElseThrow();
        assertThat(d.shelf()).isEqualTo("Global News Feed");
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(d.text());
        assertThat(json.get("record_type").asText()).isEqualTo("external_article_grab");
        assertThat(json.get("ownership").asText()).isEqualTo("external_source_not_amienigma");
        assertThat(json.get("publisher").asText()).isEqualTo("Reuters via MSN");
        assertThat(json.get("author").asText()).isEqualTo("Jun Yuan Yong and Eduardo Baptista");
        assertThat(json.get("published_at").asText()).isEqualTo("2026-12-24T17:06:38Z");
        assertThat(json.get("full_text").isNull()).isTrue();

        var html = mvc.perform(get("/topics/" + slug)).andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"external-article\"")))
                .andExpect(content().string(containsString("/css/external-article.css")))
                .andExpect(content().string(containsString("Dec 24, 2026, 11:06 AM CST")))
                .andExpect(content().string(not(containsString("<h2>Full text</h2>"))))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        int banner = html.indexOf("External source — not written by amienigma / Cyroten");
        int source = html.indexOf("Read the original article");
        int summary = html.indexOf("<h2>Summary</h2>");
        assertThat(banner).isGreaterThanOrEqualTo(0);
        assertThat(source).isGreaterThan(banner);
        assertThat(summary).isGreaterThan(source);

        for (var query : java.util.List.of("Megaspeed", "megaspeed")) {
            mvc.perform(get("/topics").param("q", query)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/topics/" + slug)))
                    .andExpect(content().string(containsString("External source — not written by amienigma / Cyroten")));
        }
        mvc.perform(get("/topics").param("shelf", "Global News Feed")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/topics/" + slug)));
    }

    @Test
    void bbcNewsWorldRssSnapshotIsDatedAndTimestampedOnTheGlobalNewsShelf() throws Exception {
        var slug = "bbc-news-world-rss-2026-12-27-1701-cst";
        var d = topics.find(slug).orElseThrow();
        assertThat(d.shelf()).isEqualTo("Global News Feed");
        assertThat(d.date()).isEqualTo("2026-12-27");
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(d.text());
        assertThat(json.get("ownership").asText()).isEqualTo("external_source_not_amienigma");
        assertThat(json.get("publisher").asText()).isEqualTo("BBC News (World RSS feed)");
        assertThat(json.get("source_url").asText()).isEqualTo("https://feeds.bbci.co.uk/news/world/rss.xml");
        assertThat(json.get("captured_at").asText()).isEqualTo("2026-12-27T17:01:00-06:00");
        assertThat(json.get("full_text").isNull()).isTrue();
        var headlines = java.util.List.of(
                "Funeral held for Hezbollah commander killed in Israeli strike",
                "Serbia's student-led movement declares victory in presidential election",
                "US ambassador says Cuba's regime is 'shaky' as military activity draws attention",
                "El Ni\u00f1o-linked heatwave in Bolivia kills 13, president says",
                "Record Himalayan snow and rain raises threat of avalanches and landslides",
                "More than 20 killed in crush at Cameroon stadium before Tiakola concert",
                "Historic Paris BHV department store closes after 170 years",
                "Scores injured as pro-Netanyahu protesters clash with Israeli police",
                "Two women killed by intercepted Houthi missile debris in Riyadh, officials say");
        assertThat(json.get("headlines")).hasSize(9);

        var req = mvc.perform(get("/topics/" + slug)).andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"external-article\"")))
                .andExpect(content().string(containsString("External source — not written by amienigma / Cyroten")))
                .andExpect(content().string(containsString("December 27, 2026")))
                .andExpect(content().string(containsString("5:01 PM CST")))
                .andExpect(content().string(containsString("2026-12-27 17:01 CST")))
                .andExpect(content().string(containsString("datetime=\"2026-12-27T17:01:00-06:00\"")))
                .andExpect(content().string(containsString("href=\"https://feeds.bbci.co.uk/news/world/rss.xml\"")))
                .andExpect(content().string(containsString("class=\"external-headlines\"")));
        for (int i = 0; i < headlines.size(); i++) {
            assertThat(json.get("headlines").get(i).asText()).isEqualTo(headlines.get(i));
            req.andExpect(content().string(containsString("<li>" + headlines.get(i).replace("'", "&#39;") + "</li>")));
        }

        // The Megaspeed article keeps its original Published row and article link.
        mvc.perform(get("/topics/megaspeed-singapore-charges-2026-12-24")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<dt>Published</dt>")))
                .andExpect(content().string(containsString("Read the original article")))
                .andExpect(content().string(not(containsString("external-headlines"))));

        mvc.perform(get("/topics").param("q", "BBC News")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/topics/" + slug)))
                .andExpect(content().string(containsString("External source — not written by amienigma / Cyroten")));
        mvc.perform(get("/topics").param("shelf", "Global News Feed")).andExpect(status().isOk())
                .andExpect(content().string(containsString("/topics/" + slug)));
    }

    @Test
    void topicCardsShowHumanSummaryNotRawJson() throws Exception {
        // Every card snippet (browse + search) is human text; the raw JSON record
        // belongs only on the external-article entry page.
        for (var hit : topics.search("", null)) {
            assertThat(hit.before()).as("card snippet for " + hit.doc().slug())
                    .doesNotContain("{\"").doesNotContain("record_type");
        }
        var megaspeed = topics.search("Megaspeed", null).stream()
                .filter(h -> h.doc().slug().equals("megaspeed-singapore-charges-2026-12-24"))
                .findFirst().orElseThrow();
        assertThat(megaspeed.before() + megaspeed.match() + megaspeed.after())
                .contains("Singapore court records").doesNotContain("{\"");
        mvc.perform(get("/topics")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("record_type"))))
                .andExpect(content().string(not(containsString("{&quot;"))));
    }

    @Test
    void searchFindsWordsAndMarksTheHit() {
        var hits = topics.search("dallas", null);
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).match()).isEqualToIgnoringCase("dallas");
        assertThat(topics.search("dallas zzzznotaword", null)).isEmpty();
        assertThat(topics.search("", null)).hasSize(topics.all().size());
    }

    @Test
    void pagesArePublicWithNoPassphrase() throws Exception {
        mvc.perform(get("/topics")).andExpect(status().isOk())
                .andExpect(content().string(containsString("The Topic Archive")))
                .andExpect(content().string(not(containsString("type=\"password\""))));
        mvc.perform(get("/topics").param("q", "Dallas")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<mark>Dallas</mark>")));
        for (var d : topics.all()) {
            mvc.perform(get("/topics/" + d.slug())).andExpect(status().isOk())
                    .andExpect(content().string(containsString(d.originalArticle() ? "original-body" : "doc-text")))
                    .andExpect(content().string(not(containsString("type=\"password\""))));
        }
        mvc.perform(get("/topics/not-a-file")).andExpect(status().isNotFound());
    }
}

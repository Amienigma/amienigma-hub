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
                    .andExpect(content().string(containsString("doc-text")))
                    .andExpect(content().string(not(containsString("type=\"password\""))));
        }
        mvc.perform(get("/topics/not-a-file")).andExpect(status().isNotFound());
    }
}

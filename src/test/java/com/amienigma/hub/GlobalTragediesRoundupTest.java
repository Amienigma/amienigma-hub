package com.amienigma.hub;

import com.amienigma.hub.topics.TopicCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalTragediesRoundupTest extends TestSupport {
    @Autowired TopicCatalog topics;
    private final ObjectMapper mapper = new ObjectMapper();
    private static final String SLUG = "2026-global-tragedies-year-end-2026-12-27-1735-cst";
    private static final List<String> SECTIONS = List.of(
        "Deadly Wars, Atrocities & Armed Conflict",
        "Catastrophic Earthquakes, Floods & Landslides",
        "Deadly Outbreaks, Heat Extremes & Public Health Crises",
        "Mass-Casualty Accidents, Repression & Grim Headlines");

    private String page(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return HtmlUtils.htmlUnescape(mvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void preservesAllFiftyHeadlinesDescriptionsAndFourSections() throws Exception {
        String fixture;
        try (var in = new ClassPathResource("topics/global-tragedies-2026-12-27.txt").getInputStream()) {
            fixture = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String[] lines = fixture.split("\n");
        var d = topics.find(SLUG).orElseThrow();
        assertThat(d.shelf()).isEqualTo("Global News Feed");
        assertThat(d.kind()).isEqualTo("External article");
        assertThat(d.date()).isEqualTo("2026-12-27");
        var json = mapper.readTree(d.text());
        var external = topics.external(d).orElseThrow();
        assertThat(external.introduction()).isEqualTo(lines[0]);
        assertThat(json.path("item_count").asInt()).isEqualTo(50);
        assertThat(json.path("items")).hasSize(50);
        assertThat(external.items()).hasSize(50);
        assertThat(external.grouped()).isTrue();
        assertThat(external.sections()).extracting(TopicCatalog.RoundupSection::title).containsExactlyElementsOf(SECTIONS);
        assertThat(external.sections()).extracting(s -> s.items().size()).containsExactly(18, 14, 7, 11);

        String html = page(get("/topics/" + SLUG));
        int start = html.indexOf("<section class=\"external-roundup\">");
        assertThat(start).isGreaterThanOrEqualTo(0);
        String visible = html.substring(start, html.indexOf("</section>", start));
        assertThat(visible).contains(lines[0]);
        String[] groups = visible.split("<div class=\"roundup-section\">", -1);
        assertThat(groups).hasSize(5);

        int index = 0;
        int section = -1;
        int inSection = 0;
        String[] rendered = new String[0];
        for (int l = 1; l < lines.length; l++) {
            String line = lines[l];
            if (SECTIONS.contains(line)) {
                if (section >= 0) assertThat(inSection).isEqualTo(rendered.length - 1);
                section++;
                inSection = 0;
                assertThat(groups[section + 1]).contains("<span>" + line + "</span>");
                assertThat(groups[section + 1]).contains("<ol start=\"" + (index + 1) + "\">");
                rendered = groups[section + 1].split("<li class=\"roundup-item\">", -1);
                continue;
            }
            assertThat(line).startsWith(" * ");
            var item = json.path("items").get(index);
            assertThat(item.path("position").asInt()).isEqualTo(index + 1);
            assertThat(item.path("section").asText()).isEqualTo(SECTIONS.get(section));
            String headline = item.path("headline").asText();
            String description = item.path("description").asText();
            assertThat(headline + ": " + description).isEqualTo(line.substring(3));
            assertThat(item.path("source_url").isNull()).isTrue();
            assertThat(rendered[++inSection]).contains("<h3>" + headline + "</h3>", description,
                    item.path("date_label").asText() + ": ", item.path("date").asText());
            index++;
        }
        assertThat(index).isEqualTo(50);
        assertThat(inSection).isEqualTo(rendered.length - 1);
    }

    @Test
    void separatesCoverageDatesFromArchiveTimestampAndAttributesExternalSource() throws Exception {
        var d = topics.find(SLUG).orElseThrow();
        var json = mapper.readTree(d.text());
        assertThat(json.path("record_type").asText()).isEqualTo("external_headline_roundup");
        assertThat(json.path("ownership").asText()).isEqualTo("external_source_not_amienigma");
        assertThat(json.path("attribution_banner").asText()).isEqualTo("External source — not written by amienigma / Cyroten");
        assertThat(json.path("publisher").asText()).isEqualTo("Compiled external headline roundup (multiple sources)");
        assertThat(json.has("full_text")).isTrue();
        assertThat(json.path("full_text").isNull()).isTrue();
        for (String field : List.of("source_url", "canonical_url", "published_at", "author")) {
            assertThat(json.path(field).isNull()).as(field).isTrue();
        }
        assertThat(d.text()).doesNotContain("http://", "https://", "Mérida", "São Paulo", "Tampa",
                "dixonaaron28", "Publica");
        assertThat(json.path("coverage_label").asText()).isEqualTo("Coverage Period");
        assertThat(json.path("coverage_date").asText()).isEqualTo("2026 Year-End Roundup");
        assertThat(json.path("captured_at").asText()).isEqualTo("2026-12-27T17:35:00-06:00");
        assertThat(json.path("retrieved_at").asText()).isEqualTo("2026-12-27T17:35:00-06:00");
        assertThat(json.path("captured_stamp").asText()).isEqualTo("2026-12-27 17:35 CST");

        Map<Integer, String> dates = Map.ofEntries(
            Map.entry(1, "February 28, 2026"), Map.entry(2, "2026"), Map.entry(9, "September 2026"),
            Map.entry(19, "August 2026"), Map.entry(20, "June 2026"), Map.entry(21, "August 10, 2026"),
            Map.entry(22, "August 26, 2026"), Map.entry(23, "January 2026"), Map.entry(30, "April 2026"),
            Map.entry(31, "October 2026"), Map.entry(33, "Since May 15, 2026"), Map.entry(34, "Summer 2026"),
            Map.entry(38, "Starting June 21, 2026"), Map.entry(47, "December 2026"), Map.entry(48, "Year-end 2026"));
        for (int i = 1; i <= 50; i++) {
            var item = json.path("items").get(i - 1);
            assertThat(item.path("date").asText()).isEqualTo(dates.getOrDefault(i, "2026 Year-End Roundup"));
            assertThat(item.path("date_label").asText()).isEqualTo(dates.containsKey(i) ? "Event Date" : "Coverage Period");
            assertThat(item.has("published_date")).isFalse();
        }

        String html = page(get("/topics/" + SLUG));
        assertThat(html).contains("External source — not written by amienigma / Cyroten",
                "Compiled external headline roundup (multiple sources)",
                "<dt>Coverage Period</dt>", "2026 Year-End Roundup", "<dt>Archived / Captured</dt>",
                "datetime=\"2026-12-27T17:35:00-06:00\"", "Sunday, December 27, 2026",
                "5:35 PM CST", "2026-12-27 17:35 CST",
                "No source URLs were supplied with this roundup.", "/css/external-roundup.css")
            .doesNotContain("Read the original article", "Open the source RSS feed");
    }

    @Test
    void appearsInGlobalNewsShelfAndSearch() throws Exception {
        String shelf = page(get("/topics").param("shelf", "Global News Feed"));
        assertThat(shelf).contains("href=\"/topics/" + SLUG + "\"", "Coverage Period: 2026 Year-End Roundup",
                "Archived / Captured: Sunday, December 27, 2026 at 5:35 PM CST",
                "/topics/war-headlines-2026-12-27-1721-cst",
                "/topics/bbc-news-world-rss-2026-12-27-1701-cst",
                "/topics/megaspeed-singapore-charges-2026-12-24");
        assertThat(page(get("/topics").param("shelf", "Pop Culture & Scandals")))
                .doesNotContain("href=\"/topics/" + SLUG + "\"");
        for (String q : List.of("Tragic Global Headlines", "Juiz de Fora", "Might Is Right")) {
            assertThat(page(get("/topics").param("q", q))).contains("href=\"/topics/" + SLUG + "\"");
        }
        for (var other : topics.all()) {
            if (!other.slug().equals(SLUG)) {
                topics.external(other).ifPresent(e -> assertThat(e.grouped()).isFalse());
            }
        }
    }
}

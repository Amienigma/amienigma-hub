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

class HeadlineRoundupsTest extends TestSupport {
    @Autowired TopicCatalog topics;
    private final ObjectMapper mapper = new ObjectMapper();

    private record Expected(String slug, String shelf, int count, String label, String coverage) {}

    private static final String DAY = "Sunday, December 27, 2026";
    private static final String CYCLE = "Sunday, December 27, 2026 & immediate news cycle (2026 year-end)";
    private static final String REPORTED = "Reported / Coverage Date";
    private static final String PERIOD = "Coverage Period";

    private static final List<Expected> ENTRIES = List.of(
        new Expected("war-headlines-2026-12-27-1721-cst", "Global News Feed", 20, REPORTED, DAY),
        new Expected("current-affairs-headlines-2026-12-27-1721-cst", "Global News Feed", 5, REPORTED, DAY),
        new Expected("global-ai-headlines-2026-12-27-1721-cst", "AI & Tech Watch", 5, REPORTED, DAY),
        new Expected("concerning-ai-articles-2026-12-27-1721-cst", "AI & Tech Watch", 4, PERIOD, "December 20–27, 2026"),
        new Expected("cheating-romance-scandals-2026-12-27-1721-cst", "Pop Culture & Scandals", 5, PERIOD, CYCLE),
        new Expected("toxic-tech-digital-harm-2026-12-27-1721-cst", "AI & Tech Watch", 5, PERIOD, CYCLE),
        new Expected("disturbing-government-actions-2026-12-27-1721-cst", "Government & Human Rights", 10, REPORTED, DAY),
        new Expected("2026-romance-scandals-year-end-2026-12-27-1721-cst", "Pop Culture & Scandals", 20, PERIOD, "2026 Year-End Roundup")
    );

    private String page(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mapperDecode(mvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static String mapperDecode(String html) { return HtmlUtils.htmlUnescape(html); }

    @Test
    void allEightRoundupsPreserveEverySuppliedHeadlineDescriptionAndDate() throws Exception {
        String fixture;
        try (var in = new ClassPathResource("topics/headline-roundups-2026-12-27.txt").getInputStream()) {
            fixture = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<List<String>> supplied = new ArrayList<>();
        for (String line : fixture.split("\n")) {
            if (line.startsWith(" * ")) supplied.add(new ArrayList<>(List.of(line.substring(3))));
            else if (line.startsWith("   ")) supplied.get(supplied.size() - 1).add(line.trim());
        }
        assertThat(supplied).hasSize(74);

        int total = 0;
        for (var e : ENTRIES) {
            var d = topics.find(e.slug()).orElseThrow();
            assertThat(d.shelf()).isEqualTo(e.shelf());
            assertThat(topics.shelves()).contains(e.shelf());
            assertThat(d.kind()).isEqualTo("External article");
            var json = mapper.readTree(d.text());
            assertThat(json.path("record_type").asText()).isEqualTo("external_headline_roundup");
            assertThat(json.path("ownership").asText()).isEqualTo("external_source_not_amienigma");
            assertThat(json.path("attribution_banner").asText()).isEqualTo("External source — not written by amienigma / Cyroten");
            assertThat(json.has("full_text")).isTrue();
            assertThat(json.path("full_text").isNull()).isTrue();
            assertThat(json.path("source_url").isNull()).isTrue();
            assertThat(json.path("canonical_url").isNull()).isTrue();
            assertThat(d.text()).doesNotContain("http://", "https://");
            assertThat(json.path("captured_at").asText()).isEqualTo("2026-12-27T17:21:00-06:00");
            assertThat(json.path("captured_stamp").asText()).isEqualTo("2026-12-27 17:21 CST");
            assertThat(json.path("coverage_label").asText()).isEqualTo(e.label());
            assertThat(json.path("coverage_date").asText()).isEqualTo(e.coverage());
            assertThat(json.path("items")).hasSize(e.count());
            assertThat(json.path("item_count").asInt()).isEqualTo(e.count());

            String html = page(get("/topics/" + e.slug()));
            assertThat(html).contains("External source — not written by amienigma / Cyroten",
                    "Sunday, December 27, 2026", "5:21 PM CST", "2026-12-27 17:21 CST",
                    "datetime=\"2026-12-27T17:21:00-06:00\"",
                    "<dt>" + e.label() + "</dt>", e.coverage(), "<dt>Archived / Captured</dt>",
                    "No source URLs were supplied with this roundup.", "/css/external-roundup.css");
            assertThat(html).doesNotContain("Read the original article", "Open the source RSS feed");
            int start = html.indexOf("<section class=\"external-roundup\">");
            assertThat(start).isGreaterThanOrEqualTo(0);
            String visible = html.substring(start, html.indexOf("</section>", start));
            String[] rendered = visible.split("<li class=\"roundup-item\">", -1);
            assertThat(rendered).hasSize(e.count() + 1);

            for (int i = 0; i < e.count(); i++) {
                var item = json.path("items").get(i);
                var original = supplied.get(total++);
                String headline = item.path("headline").asText();
                String description = item.path("description").asText();
                assertThat(headline).isNotBlank();
                assertThat(description).isNotBlank();
                assertThat(item.path("source_url").isNull()).isTrue();
                if (e.slug().startsWith("concerning-ai")) {
                    assertThat(item.path("date").asText() + " — \"" + headline + "\" (" + item.path("outlet").asText() + ")")
                            .isEqualTo(original.get(0));
                    assertThat(description).isEqualTo(original.get(1));
                    assertThat(rendered[i + 1]).contains("Outlet: " + item.path("outlet").asText());
                } else if (original.size() == 2) {
                    assertThat(headline).isEqualTo(original.get(0));
                    assertThat(description).isEqualTo(original.get(1));
                    assertThat(item.path("date").asText()).isEqualTo(e.coverage());
                } else {
                    assertThat(headline + ": " + description).isEqualTo(original.get(0));
                    assertThat(item.path("date").asText()).isEqualTo(e.coverage());
                }
                assertThat(rendered[i + 1]).contains("<h3>" + headline + "</h3>", description,
                        item.path("date_label").asText() + ": ", item.path("date").asText());
            }

            String last = json.path("items").get(e.count() - 1).path("headline").asText();
            String query = last.split(": ")[0];
            if (query.length() > 120) query = query.substring(0, 120);
            // Search uses at most eight words; use the first few words of the final headline.
            String[] words = query.split("\\s+");
            query = String.join(" ", Arrays.copyOf(words, Math.min(4, words.length)));
            assertThat(page(get("/topics").param("q", query))).contains("/topics/" + e.slug());
        }
        assertThat(total).isEqualTo(74);
    }

    @Test
    void individualPublicationDatesAndMentionedTimeframesRemainDistinct() throws Exception {
        var d = topics.find("concerning-ai-articles-2026-12-27-1721-cst").orElseThrow();
        var items = topics.external(d).orElseThrow().items();
        assertThat(items).extracting(TopicCatalog.RoundupItem::date).containsExactly(
                "December 25, 2026", "December 25, 2026", "December 24, 2026",
                "December 22, 2026 (Updated Dec 23, 2026)");
        assertThat(items).extracting(TopicCatalog.RoundupItem::outlet).containsExactly(
                "TechCrunch", "ExplainX, citing Weill Cornell / NPR", "ScienceDaily, citing PNAS Nexus", "CASRAI");
        assertThat(items).extracting(TopicCatalog.RoundupItem::publishedDate).containsExactly(
                "2026-12-25", "2026-12-25", "2026-12-24", "2026-12-22");
        assertThat(mapper.readTree(d.text()).path("items").get(3).path("updated_date").asText()).isEqualTo("2026-12-23");

        String year = page(get("/topics/2026-romance-scandals-year-end-2026-12-27-1721-cst"));
        assertThat(year).contains("September 2025", "May 2026", "September 2026", "November 2026", "December 2026");
    }

    @Test
    void shelfFiltersShowOnlyTheirEntriesAndCardsShowSeparateDates() throws Exception {
        Set<String> shelves = new LinkedHashSet<>();
        ENTRIES.forEach(e -> shelves.add(e.shelf()));
        for (String shelf : shelves) {
            String html = page(get("/topics").param("shelf", shelf));
            for (var e : ENTRIES) {
                if (e.shelf().equals(shelf)) {
                    assertThat(html).contains("href=\"/topics/" + e.slug() + "\"", e.label() + ": " + e.coverage(),
                            "Archived / Captured: Sunday, December 27, 2026 at 5:21 PM CST");
                } else {
                    assertThat(html).doesNotContain("href=\"/topics/" + e.slug() + "\"");
                }
            }
            assertThat(topics.search("", shelf)).allMatch(h -> shelf.equals(h.doc().shelf()));
        }
        topics.all().forEach(d -> assertThat(d.shelf()).isNotBlank());
    }

    @Test
    void existingExternalEntriesStillRender() throws Exception {
        assertThat(page(get("/topics/megaspeed-singapore-charges-2026-12-24")))
                .contains("External source — not written by amienigma / Cyroten", "<dt>Published</dt>",
                        "Dec 24, 2026, 11:06 AM CST", "Read the original article", "Reuters via MSN")
                .doesNotContain("<section class=\"external-roundup\">");
        assertThat(page(get("/topics/bbc-news-world-rss-2026-12-27-1701-cst")))
                .contains("External source — not written by amienigma / Cyroten", "<dt>Captured</dt>",
                        "2026-12-27 17:01 CST", "Open the source RSS feed",
                        "Funeral held for Hezbollah commander killed in Israeli strike")
                .doesNotContain("<section class=\"external-roundup\">");
    }
}

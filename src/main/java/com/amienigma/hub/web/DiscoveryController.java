package com.amienigma.hub.web;

import com.amienigma.hub.service.ArchiveService;
import com.amienigma.hub.topics.TopicCatalog;
import com.amienigma.hub.work.WorkCatalog;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Dynamic sitemap.xml and Topic Archive RSS 2.0 feed. */
@RestController
public class DiscoveryController {
    private static final String BASE = "https://amienigma.com";
    private static final ZoneId STUDIO_ZONE = ZoneId.of("America/Chicago");
    private static final List<String> TOP_LEVEL_PATHS = List.of(
            "/", "/aliicide-imago", "/nocturne", "/amienigma-ai",
            "/apps", "/work", "/consolidations", "/downloads",
            "/archive", "/topics", "/reading-list", "/forum",
            "/studio", "/arcade/pink-bunny/", "/play/amienigma-tetris", "/contact"
    );

    private final TopicCatalog topics;
    private final ArchiveService archive;
    private final WorkCatalog work;

    public DiscoveryController(TopicCatalog topics, ArchiveService archive, WorkCatalog work) {
        this.topics = topics;
        this.archive = archive;
        this.work = work;
    }

    @GetMapping(value = "/sitemap.xml", produces = "application/xml; charset=UTF-8")
    public ResponseEntity<String> sitemap() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        for (String path : TOP_LEVEL_PATHS) {
            appendUrl(sb, BASE + path, null);
        }
        for (var app : work.apps()) {
            appendUrl(sb, BASE + "/apps/" + app.slug(), null);
        }
        for (var doc : topics.all()) {
            String lastmod = isoDateOrNull(doc.date());
            appendUrl(sb, BASE + "/topics/" + doc.slug(), lastmod);
        }
        for (var entry : archive.search(null, null, null, null)) {
            String lastmod = entry.sortDate != null ? entry.sortDate.toString() : null;
            appendUrl(sb, BASE + "/archive/" + entry.slug, lastmod);
        }

        sb.append("</urlset>\n");
        return ResponseEntity.ok()
                .header("Content-Type", "application/xml; charset=UTF-8")
                .body(sb.toString());
    }

    @GetMapping(value = "/topics/feed.xml", produces = "application/rss+xml; charset=UTF-8")
    public ResponseEntity<String> topicsFeed() {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">\n");
        sb.append("  <channel>\n");
        sb.append("    <title>Amienigma Hub — Topic Archive</title>\n");
        sb.append("    <link>").append(BASE).append("/topics</link>\n");
        sb.append("    <atom:link href=\"").append(BASE).append("/topics/feed.xml\" rel=\"self\" type=\"application/rss+xml\"/>\n");
        sb.append("    <description>Places, weather logs, research files, and curated headline roundups from The Original Enigma Studios.</description>\n");
        sb.append("    <language>en-us</language>\n");

        for (var doc : topics.all()) {
            String link = BASE + "/topics/" + doc.slug();
            sb.append("    <item>\n");
            sb.append("      <title>").append(xml(doc.title())).append("</title>\n");
            sb.append("      <link>").append(xml(link)).append("</link>\n");
            sb.append("      <guid isPermaLink=\"true\">").append(xml(link)).append("</guid>\n");
            String pubDate = rfc1123Date(doc);
            if (pubDate != null) {
                sb.append("      <pubDate>").append(xml(pubDate)).append("</pubDate>\n");
            }
            sb.append("      <category>").append(xml(doc.shelf())).append("</category>\n");
            sb.append("      <description>").append(xml(topics.summaryFor(doc))).append("</description>\n");
            sb.append("    </item>\n");
        }

        sb.append("  </channel>\n");
        sb.append("</rss>\n");
        return ResponseEntity.ok()
                .header("Content-Type", "application/rss+xml; charset=UTF-8")
                .body(sb.toString());
    }

    private static void appendUrl(StringBuilder sb, String loc, String lastmod) {
        sb.append("  <url><loc>").append(xml(loc)).append("</loc>");
        if (lastmod != null) sb.append("<lastmod>").append(xml(lastmod)).append("</lastmod>");
        sb.append("</url>\n");
    }

    private String rfc1123Date(TopicCatalog.Doc doc) {
        if (doc.originalArticle() && doc.publishedAt() != null) {
            return DateTimeFormatter.RFC_1123_DATE_TIME.format(OffsetDateTime.parse(doc.publishedAt()));
        }
        var ext = topics.external(doc);
        if (ext.isPresent()) {
            var e = ext.get();
            String ts = e.capturedAt() != null ? e.capturedAt() : e.publishedAt();
            if (ts != null) {
                try {
                    return DateTimeFormatter.RFC_1123_DATE_TIME.format(OffsetDateTime.parse(ts));
                } catch (Exception ignored) {}
            }
        }
        String iso = isoDateOrNull(doc.date());
        if (iso != null) {
            ZonedDateTime zdt = LocalDate.parse(iso).atTime(12, 0).atZone(STUDIO_ZONE);
            return DateTimeFormatter.RFC_1123_DATE_TIME.format(zdt);
        }
        return null;
    }

    private static String isoDateOrNull(String d) {
        if (d == null || d.length() < 10) return null;
        String head = d.substring(0, 10);
        try {
            LocalDate.parse(head);
            return head;
        } catch (Exception e) {
            return null;
        }
    }

    private static String xml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}

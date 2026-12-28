package com.amienigma.hub.web;

import com.amienigma.hub.repo.ForumThreadRepository;
import com.amienigma.hub.service.ArchiveService;
import com.amienigma.hub.topics.TopicCatalog;
import com.amienigma.hub.work.WorkCatalog;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

/**
 * Global quick-search JSON endpoint powering the Cmd/Ctrl+K modal across
 * Topics, Archive, Work, Forum (public threads), and Downloads.
 */
@RestController
public class SearchController {

    public record Item(String title, String subtitle, String snippet, String url) {}
    public record Group(String category, List<Item> items) {}
    public record Response(String query, int total, List<Group> groups) {}

    private record DownloadEntry(String title, String subtitle, String description, String url) {}

    private static final List<DownloadEntry> DOWNLOADS = List.of(
            new DownloadEntry("Rose Ball - Clearwater launcher", "Android APK · 13+",
                    "An Android home screen by amienigma: rose clock, swipeable home pages, folders, app drawer, widgets, and Customize screen.",
                    "/downloads#rose-ball-launcher"),
            new DownloadEntry("Amienigma Hub (Android APK)", "Android & Huawei APK",
                    "The Original Enigma Studios hub — work, forums, topics and messages — as an Android app.",
                    "/downloads#amienigma"),
            new DownloadEntry("NOCTURNE (Android APK)", "Android & Huawei APK",
                    "NOCTURNE × 808 PIT, the browser beat lab, as an Android app.",
                    "/downloads#amienigma"),
            new DownloadEntry("Aliicide (Android APK)", "Android & Huawei APK",
                    "The Aliicide app: aliicide.art in its own Android app.",
                    "/downloads#aliicide"),
            new DownloadEntry("Rose Ball OS", "Android APK · 18+",
                    "Desktop-style Rose Ball OS Android launcher that installs alongside Clearwater.",
                    "/downloads#rose-ball")
    );

    private final TopicCatalog topics;
    private final ArchiveService archive;
    private final WorkCatalog work;
    private final ForumThreadRepository threads;

    public SearchController(TopicCatalog topics, ArchiveService archive, WorkCatalog work, ForumThreadRepository threads) {
        this.topics = topics;
        this.archive = archive;
        this.work = work;
        this.threads = threads;
    }

    @GetMapping(value = "/api/search", produces = MediaType.APPLICATION_JSON_VALUE)
    public Response search(@RequestParam(required = false) String q) {
        String query = q == null ? "" : q.strip();
        if (query.length() > 100) query = query.substring(0, 100);
        if (query.isEmpty()) {
            // Return helpful quick links / latest topics when query is empty
            List<Item> latest = topics.latest(5).stream()
                    .map(d -> new Item(d.title(), d.shelf() + (d.date() != null ? " · " + d.date() : ""),
                            topics.summaryFor(d), "/topics/" + d.slug()))
                    .toList();
            List<Group> groups = latest.isEmpty() ? List.of() : List.of(new Group("Latest in Topic Archive", latest));
            return new Response("", latest.size(), groups);
        }

        String needle = query.toLowerCase(Locale.ROOT);
        List<Group> groups = new ArrayList<>();

        // 1. Topic Archive
        List<Item> topicItems = topics.search(query, null).stream().limit(6)
                .map(h -> {
                    var d = h.doc();
                    String snip = (h.before() + h.match() + h.after()).strip();
                    if (snip.length() > 140) snip = snip.substring(0, 137) + "…";
                    return new Item(d.title(), d.shelf() + (d.date() != null ? " · " + d.date() : ""), snip, "/topics/" + d.slug());
                }).toList();
        if (!topicItems.isEmpty()) groups.add(new Group("Topic Archive", topicItems));

        // 2. Archive
        List<Item> archiveItems = archive.search(query, null, null, null).stream().limit(5)
                .map(e -> new Item(e.title, e.dateLabel + " · " + e.kind, e.summary == null ? "" : e.summary, "/archive/" + e.slug))
                .toList();
        if (!archiveItems.isEmpty()) groups.add(new Group("Archive", archiveItems));

        // 3. Work & Apps
        List<Item> workItems = new ArrayList<>();
        for (var app : work.apps()) {
            String hay = (app.name() + " " + app.kicker() + " " + app.tagline() + " " + app.description()).toLowerCase(Locale.ROOT);
            if (hay.contains(needle)) {
                workItems.add(new Item(app.name(), "App · " + app.kicker(), app.tagline(), "/apps/" + app.slug()));
            }
        }
        for (var g : work.groups()) {
            for (var item : g.items()) {
                if (workItems.size() >= 6) break;
                String hay = (item.name() + " " + item.kind() + " " + item.description() + " " + g.title()).toLowerCase(Locale.ROOT);
                if (hay.contains(needle)) {
                    workItems.add(new Item(item.name(), g.title() + " · " + item.kind(), item.description(), "/work#" + g.slug()));
                }
            }
        }
        if (!workItems.isEmpty()) groups.add(new Group("Work & Apps", workItems));

        // 4. Forum (public non-deleted threads)
        List<Item> forumItems = threads.searchPublic(query, PageRequest.of(0, 5)).stream()
                .map(t -> new Item(t.title, t.category.name + " · " + t.replyCount + " replies", "", "/forum/t/" + t.id))
                .toList();
        if (!forumItems.isEmpty()) groups.add(new Group("Forum", forumItems));

        // 5. Downloads
        List<Item> downloadItems = DOWNLOADS.stream()
                .filter(d -> (d.title() + " " + d.subtitle() + " " + d.description()).toLowerCase(Locale.ROOT).contains(needle))
                .map(d -> new Item(d.title(), d.subtitle(), d.description(), d.url()))
                .toList();
        if (!downloadItems.isEmpty()) groups.add(new Group("Downloads", downloadItems));

        int total = groups.stream().mapToInt(g -> g.items().size()).sum();
        return new Response(query, total, groups);
    }
}

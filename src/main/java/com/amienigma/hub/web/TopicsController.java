package com.amienigma.hub.web;

import com.amienigma.hub.service.Errors;
import com.amienigma.hub.topics.TopicCatalog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** The public Topic Archive: places, logs and research files, searchable, no passphrase. */
@Controller
public class TopicsController {
    private final TopicCatalog topics;

    public TopicsController(TopicCatalog topics) { this.topics = topics; }

    @GetMapping("/topics")
    public String index(@RequestParam(required = false) String q,
                        @RequestParam(required = false) String shelf,
                        @RequestParam(required = false) String sort,
                        @RequestParam(required = false) String type,
                        Model model) {
        String query = q == null ? "" : q.strip();
        if (query.length() > 120) query = query.substring(0, 120);
        String shelfVal = shelf == null ? "" : shelf;
        String sortVal = TopicCatalog.normalizeSort(sort);
        String typeVal = TopicCatalog.normalizeType(type);

        model.addAttribute("q", query);
        model.addAttribute("shelf", shelfVal);
        model.addAttribute("sort", sortVal);
        model.addAttribute("type", typeVal);
        model.addAttribute("shelves", topics.shelves());
        model.addAttribute("shelfCounts", topics.shelfCounts());

        var hits = topics.search(query, shelfVal, sortVal, typeVal);
        model.addAttribute("hits", hits);
        java.util.Map<String, TopicCatalog.ExternalArticle> externalHits = new java.util.LinkedHashMap<>();
        for (var hit : hits) topics.external(hit.doc()).ifPresent(e -> externalHits.put(hit.doc().slug(), e));
        model.addAttribute("externalHits", externalHits);
        model.addAttribute("docCount", topics.all().size());
        model.addAttribute("placeCount", topics.placeCount());

        String desc = shelfVal.isEmpty()
                ? "Open Topic Archive on Amienigma Hub: " + topics.all().size() + " places, weather logs, research files, and curated headline roundups."
                : "Topic Archive shelf: " + shelfVal + " (" + hits.size() + " entries) on Amienigma Hub.";
        model.addAttribute("metaDescription", desc);
        model.addAttribute("canonicalUrl", "https://amienigma.com/topics");
        model.addAttribute("ogType", "website");
        return "topics/index";
    }

    @GetMapping("/topics/{slug}")
    public String doc(@PathVariable String slug, Model model) {
        var doc = topics.find(slug).orElseThrow(Errors.NotFound::new);
        model.addAttribute("doc", doc);
        topics.external(doc).ifPresent(e -> model.addAttribute("external", e));
        topics.original(doc).ifPresent(o -> model.addAttribute("original", o));
        model.addAttribute("toc", topics.toc(doc));
        model.addAttribute("neighbors", topics.neighborsInShelf(doc));
        String canonical = "https://amienigma.com/topics/" + doc.slug();
        model.addAttribute("canonicalUrl", canonical);
        model.addAttribute("citation", topics.citationFor(doc));
        model.addAttribute("metaDescription", topics.summaryFor(doc));
        model.addAttribute("ogType", "article");

        String forumCat = forumCategoryForShelf(doc.shelf());
        String prefillTitle = doc.title().length() > 130 ? doc.title().substring(0, 127) + "…" : doc.title();
        String prefillBody = "Discussing [" + doc.title() + "](" + canonical + ")\n\n";
        model.addAttribute("forumCategory", forumCat);
        model.addAttribute("discussNewUrl", "/forum/c/" + forumCat + "/new?title="
                + URLEncoder.encode(prefillTitle, StandardCharsets.UTF_8)
                + "&body=" + URLEncoder.encode(prefillBody, StandardCharsets.UTF_8));
        model.addAttribute("discussBoardUrl", "/forum/c/" + forumCat);
        return "topics/doc";
    }

    private static String forumCategoryForShelf(String shelf) {
        if ("AI & Tech Watch".equals(shelf)) return "amienigma-ai";
        return "lounge";
    }
}

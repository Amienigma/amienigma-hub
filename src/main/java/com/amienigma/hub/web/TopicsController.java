package com.amienigma.hub.web;

import com.amienigma.hub.service.Errors;
import com.amienigma.hub.topics.TopicCatalog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** The public Topic Archive: places, logs and research files, searchable, no passphrase. */
@Controller
public class TopicsController {
    private final TopicCatalog topics;

    public TopicsController(TopicCatalog topics) { this.topics = topics; }

    @GetMapping("/topics")
    public String index(@RequestParam(required = false) String q, @RequestParam(required = false) String shelf, Model model) {
        String query = q == null ? "" : q.strip();
        if (query.length() > 120) query = query.substring(0, 120);
        model.addAttribute("q", query);
        model.addAttribute("shelf", shelf == null ? "" : shelf);
        model.addAttribute("shelves", topics.shelves());
        var hits = topics.search(query, shelf);
        model.addAttribute("hits", hits);
        java.util.Map<String, TopicCatalog.ExternalArticle> externalHits = new java.util.LinkedHashMap<>();
        for (var hit : hits) topics.external(hit.doc()).ifPresent(e -> externalHits.put(hit.doc().slug(), e));
        model.addAttribute("externalHits", externalHits);
        model.addAttribute("docCount", topics.all().size());
        model.addAttribute("placeCount", topics.placeCount());
        return "topics/index";
    }

    @GetMapping("/topics/{slug}")
    public String doc(@PathVariable String slug, Model model) {
        var doc = topics.find(slug).orElseThrow(Errors.NotFound::new);
        model.addAttribute("doc", doc);
        topics.external(doc).ifPresent(e -> model.addAttribute("external", e));
        return "topics/doc";
    }
}

package com.amienigma.hub.web;

import com.amienigma.hub.domain.UserBookmark;
import com.amienigma.hub.repo.UserBookmarkRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.topics.TopicCatalog;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** Reading List page (guest localStorage + signed-in account persistence) and JSON API. */
@Controller
public class BookmarkController {
    private final UserBookmarkRepository bookmarks;
    private final TopicCatalog topics;

    public BookmarkController(UserBookmarkRepository bookmarks, TopicCatalog topics) {
        this.bookmarks = bookmarks;
        this.topics = topics;
    }

    @GetMapping("/reading-list")
    public String page(@AuthenticationPrincipal HubPrincipal p, Model model) {
        List<TopicCatalog.Doc> saved = new ArrayList<>();
        if (p != null) {
            for (var bm : bookmarks.findByUserIdOrderByCreatedAtDesc(p.getId())) {
                topics.find(bm.topicSlug).ifPresent(saved::add);
            }
        }
        model.addAttribute("savedDocs", saved);
        Map<String, String> summaries = new LinkedHashMap<>();
        for (var d : saved) summaries.put(d.slug(), topics.summaryFor(d));
        model.addAttribute("savedSummaries", summaries);
        model.addAttribute("metaDescription", "Your saved Topic Archive reading list on Amienigma Hub.");
        model.addAttribute("canonicalUrl", "https://amienigma.com/reading-list");
        return "reading-list";
    }

    @GetMapping(value = "/api/bookmarks", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    @Transactional(readOnly = true)
    public Map<String, Object> list(@AuthenticationPrincipal HubPrincipal p) {
        List<String> slugs = bookmarks.findByUserIdOrderByCreatedAtDesc(p.getId()).stream()
                .map(b -> b.topicSlug)
                .filter(s -> topics.find(s).isPresent())
                .toList();
        return Map.of("signedIn", true, "slugs", slugs);
    }

    public record SaveRequest(String slug, List<String> slugs) {}

    @PostMapping(value = "/api/bookmarks", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> save(@AuthenticationPrincipal HubPrincipal p, @RequestBody SaveRequest req) {
        List<String> toSave = new ArrayList<>();
        if (req.slug() != null && !req.slug().isBlank()) toSave.add(req.slug().strip());
        if (req.slugs() != null) {
            for (String s : req.slugs()) {
                if (s != null && !s.isBlank() && toSave.size() < 50) toSave.add(s.strip());
            }
        }
        for (String slug : toSave) {
            if (topics.find(slug).isPresent()) {
                var key = new UserBookmark.Key(p.getId(), slug);
                if (!bookmarks.existsById(key)) {
                    bookmarks.save(new UserBookmark(p.getId(), slug));
                }
            }
        }
        List<String> slugs = bookmarks.findByUserIdOrderByCreatedAtDesc(p.getId()).stream()
                .map(b -> b.topicSlug).toList();
        return ResponseEntity.ok(Map.of("ok", true, "slugs", slugs));
    }

    @DeleteMapping(value = "/api/bookmarks/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, Object>> remove(@AuthenticationPrincipal HubPrincipal p, @PathVariable String slug) {
        bookmarks.deleteByUserIdAndTopicSlug(p.getId(), slug);
        List<String> slugs = bookmarks.findByUserIdOrderByCreatedAtDesc(p.getId()).stream()
                .map(b -> b.topicSlug).toList();
        return ResponseEntity.ok(Map.of("ok", true, "slugs", slugs));
    }
}

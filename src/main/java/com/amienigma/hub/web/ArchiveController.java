package com.amienigma.hub.web;

import com.amienigma.hub.repo.ProjectRepository;
import com.amienigma.hub.service.ArchiveService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ArchiveController {
    private final ArchiveService archive;
    private final ProjectRepository projects;

    public ArchiveController(ArchiveService archive, ProjectRepository projects) {
        this.archive = archive; this.projects = projects;
    }

    @GetMapping("/archive")
    public String list(@RequestParam(required = false) String q, @RequestParam(required = false) String tag,
                       @RequestParam(required = false) String project, @RequestParam(required = false) String era,
                       Model model) {
        if (q != null && q.length() > 100) q = q.substring(0, 100);
        var results = archive.search(q, tag, project, era);
        model.addAttribute("groups", archive.groupByYear(results));
        model.addAttribute("count", results.size());
        model.addAttribute("tags", archive.tags());
        model.addAttribute("eras", archive.eras());
        model.addAttribute("projects", projects.findAllByOrderByPositionAsc());
        model.addAttribute("q", q);
        model.addAttribute("tag", tag);
        model.addAttribute("project", project);
        model.addAttribute("era", era);
        model.addAttribute("metaDescription", "The Amienigma Hub Archive: chronological releases, weather logs, tools, and studio history from Dallas, TX.");
        model.addAttribute("canonicalUrl", "https://amienigma.com/archive");
        return "archive";
    }

    @GetMapping("/archive/{slug}")
    public String entry(@PathVariable String slug, Model model) {
        var e = archive.bySlug(slug);
        model.addAttribute("entry", e);
        model.addAttribute("project", projects.findBySlug(e.projectSlug).orElse(null));
        model.addAttribute("related", archive.forProject(e.projectSlug).stream().filter(x -> !x.id.equals(e.id)).limit(6).toList());
        model.addAttribute("metaDescription", e.summary != null && !e.summary.isBlank() ? e.summary : e.title);
        model.addAttribute("canonicalUrl", "https://amienigma.com/archive/" + e.slug);
        model.addAttribute("ogType", "article");
        return "archive-entry";
    }
}

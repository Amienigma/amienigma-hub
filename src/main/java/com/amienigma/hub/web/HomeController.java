package com.amienigma.hub.web;

import com.amienigma.hub.repo.ProjectRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.*;
import com.amienigma.hub.topics.TopicCatalog;
import com.amienigma.hub.work.WorkCatalog;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class HomeController {
    private final ProjectRepository projects;
    private final ArchiveService archive;
    private final ForumService forum;
    private final WallService wall;
    private final PollService polls;
    private final WorkCatalog work;
    private final TopicCatalog topics;

    public HomeController(ProjectRepository projects, ArchiveService archive, ForumService forum, WallService wall, PollService polls,
                          WorkCatalog work, TopicCatalog topics) {
        this.projects = projects; this.archive = archive; this.forum = forum; this.wall = wall; this.polls = polls;
        this.work = work; this.topics = topics;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal HubPrincipal p, Model model) {
        model.addAttribute("projects", projects.findAllByOrderByPositionAsc());
        model.addAttribute("activeThreads", forum.latest().stream().filter(t -> t.replyCount > 0).toList());
        model.addAttribute("wall", wall.page(0, 4).getContent());
        model.addAttribute("poll", polls.current(p).orElse(null));
        var all = archive.search(null, null, null, null);
        model.addAttribute("recentArchive", all.subList(Math.max(0, all.size() - 4), all.size()).reversed());
        model.addAttribute("archiveCount", all.size());
        model.addAttribute("workCount", work.projectCount());
        model.addAttribute("apps", work.apps());
        var latestTopics = topics.latest(4);
        model.addAttribute("latestTopics", latestTopics);
        java.util.Map<String, String> latestTopicSummaries = new java.util.LinkedHashMap<>();
        for (var d : latestTopics) latestTopicSummaries.put(d.slug(), topics.summaryFor(d));
        model.addAttribute("latestTopicSummaries", latestTopicSummaries);
        model.addAttribute("topicCount", topics.all().size());
        return "home";
    }

    @GetMapping("/projects/{slug}")
    public String project(@PathVariable String slug, Model model) {
        var project = projects.findBySlug(slug).orElseThrow(Errors.NotFound::new);
        model.addAttribute("project", project);
        model.addAttribute("entries", archive.forProject(slug));
        return "project";
    }

    @GetMapping("/studio")
    public String studio() {
        return "studio";
    }
}

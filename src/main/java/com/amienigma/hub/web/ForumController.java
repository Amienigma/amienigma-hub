package com.amienigma.hub.web;

import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.ForumService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ForumController {
    private final ForumService forum;

    public ForumController(ForumService forum) { this.forum = forum; }

    @GetMapping("/forum")
    public String index(Model model) {
        model.addAttribute("categories", forum.categoriesWithCounts());
        model.addAttribute("latestThreads", forum.latest());
        return "forum/index";
    }

    @GetMapping("/forum/c/{slug}")
    public String category(@PathVariable String slug, @RequestParam(defaultValue = "0") int page,
                           @AuthenticationPrincipal HubPrincipal p, Model model) {
        var c = forum.category(slug);
        model.addAttribute("category", c);
        model.addAttribute("threads", forum.threads(c, page));
        model.addAttribute("canPost", forum.canPostIn(c, p));
        return "forum/category";
    }

    @GetMapping("/forum/c/{slug}/new")
    public String newThread(@PathVariable String slug,
                            @RequestParam(required = false) String title,
                            @RequestParam(required = false) String body,
                            @AuthenticationPrincipal HubPrincipal p, Model model) {
        var c = forum.category(slug);
        if (!forum.canPostIn(c, p)) throw new com.amienigma.hub.service.Errors.Forbidden("Only staff can start threads here.");
        model.addAttribute("category", c);
        if (title != null && !title.isBlank()) {
            model.addAttribute("draft_title", title.length() > 140 ? title.substring(0, 140) : title);
        }
        if (body != null && !body.isBlank()) {
            model.addAttribute("draft_body", body.length() > 10000 ? body.substring(0, 10000) : body);
        }
        return "forum/new-thread";
    }

    @PostMapping("/forum/c/{slug}/new")
    public String createThread(@PathVariable String slug, @RequestParam String title, @RequestParam String body,
                               @AuthenticationPrincipal HubPrincipal p) {
        var t = forum.createThread(p, slug, title, body);
        return "redirect:/forum/t/" + t.id;
    }

    @GetMapping("/forum/t/{id}")
    public String thread(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                         @AuthenticationPrincipal HubPrincipal p, Model model) {
        var t = forum.thread(id, p);
        model.addAttribute("thread", t);
        model.addAttribute("posts", forum.posts(t, page));
        model.addAttribute("forum", forum);
        model.addAttribute("principal", p);
        return "forum/thread";
    }

    @PostMapping("/forum/t/{id}/reply")
    public String reply(@PathVariable Long id, @RequestParam String body, @AuthenticationPrincipal HubPrincipal p) {
        var post = forum.reply(p, id, body);
        return "redirect:/forum/t/" + id + "?page=" + forum.pageOf(post) + "#p" + post.id;
    }

    @GetMapping("/forum/p/{id}")
    public String jump(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p) {
        var post = forum.post(id);
        var t = forum.thread(post.thread.id, p);
        return "redirect:/forum/t/" + t.id + "?page=" + forum.pageOf(post) + "#p" + post.id;
    }

    @GetMapping("/forum/p/{id}/edit")
    public String editForm(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p, Model model) {
        var post = forum.post(id);
        if (!forum.canModify(post, p)) throw new com.amienigma.hub.service.Errors.Forbidden("You can only edit your own posts.");
        model.addAttribute("post", post);
        return "forum/edit-post";
    }

    @PostMapping("/forum/p/{id}/edit")
    public String edit(@PathVariable Long id, @RequestParam String body, @AuthenticationPrincipal HubPrincipal p) {
        var post = forum.edit(p, id, body);
        return "redirect:/forum/t/" + post.thread.id + "?page=" + forum.pageOf(post) + "#p" + post.id;
    }

    @PostMapping("/forum/p/{id}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        var post = forum.post(id);
        String cat = post.thread.category.slug;
        Long threadId = forum.delete(p, id);
        ra.addFlashAttribute("notice", "Post deleted.");
        boolean threadGone = forum.post(id).thread.deleted;
        return threadGone ? "redirect:/forum/c/" + cat : "redirect:/forum/t/" + threadId;
    }

    @PostMapping("/forum/p/{id}/report")
    public String report(@PathVariable Long id, @RequestParam(defaultValue = "") String reason,
                         @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        forum.report(p, id, reason);
        var post = forum.post(id);
        ra.addFlashAttribute("notice", "Thanks. A moderator will take a look.");
        return "redirect:/forum/t/" + post.thread.id + "?page=" + forum.pageOf(post) + "#p" + id;
    }
}

package com.amienigma.hub.web;

import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.PollService;
import com.amienigma.hub.service.WallService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.List;

/** The Wall (guestbook) and Polls. */
@Controller
public class CommunityController {
    private final WallService wall;
    private final PollService polls;

    public CommunityController(WallService wall, PollService polls) { this.wall = wall; this.polls = polls; }

    @GetMapping("/wall")
    public String wall(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("notes", wall.page(page, 30));
        return "wall";
    }

    @PostMapping("/wall")
    public String sign(@RequestParam String body, @AuthenticationPrincipal HubPrincipal p) {
        wall.post(p, body);
        return "redirect:/wall";
    }

    @PostMapping("/wall/{id}/hide")
    public String hide(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p) {
        wall.hide(p, id);
        return "redirect:/wall";
    }

    @GetMapping("/polls")
    public String polls(@AuthenticationPrincipal HubPrincipal p, Model model) {
        model.addAttribute("polls", polls.all(p));
        return "polls";
    }

    @GetMapping("/polls/{id}")
    public String poll(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p, Model model) {
        model.addAttribute("polls", List.of(polls.view(id, p)));
        model.addAttribute("single", true);
        return "polls";
    }

    @PostMapping("/polls/{id}/vote")
    public String vote(@PathVariable Long id, @RequestParam(required = false) Long option,
                       @RequestParam(defaultValue = "/polls") String back, @AuthenticationPrincipal HubPrincipal p,
                       RedirectAttributes ra) {
        polls.vote(p, id, option);
        ra.addFlashAttribute("notice", "Vote counted.");
        return "redirect:" + ("/".equals(back) ? "/" : "/polls");
    }

    @PostMapping("/polls")
    public String create(@RequestParam String question, @RequestParam String options, @AuthenticationPrincipal HubPrincipal p) {
        var poll = polls.create(p, question, Arrays.asList(options.split("\\r?\\n")));
        return "redirect:/polls/" + poll.id;
    }

    @PostMapping("/polls/{id}/close")
    public String close(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p) {
        polls.setClosed(p, id, true);
        return "redirect:/polls";
    }
}

package com.amienigma.hub.web;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.ForumService;
import com.amienigma.hub.service.UserService;
import com.amienigma.hub.service.WallService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** /mod/** needs ROLE_MOD (admins have it too); /admin/** needs ROLE_ADMIN. Services re-check roles. */
@Controller
public class ModController {
    private final ForumService forum;
    private final UserService userService;
    private final UserRepository users;
    private final WallService wall;

    public ModController(ForumService forum, UserService userService, UserRepository users, WallService wall) {
        this.forum = forum; this.userService = userService; this.users = users; this.wall = wall;
    }

    @GetMapping("/mod")
    public String dashboard(@AuthenticationPrincipal HubPrincipal p, Model model) {
        model.addAttribute("reports", forum.openReports(p));
        model.addAttribute("users", users.findTop50ByOrderByCreatedAtDesc());
        model.addAttribute("roles", Role.values());
        model.addAttribute("stats", forum.stats());
        return "mod";
    }

    @PostMapping("/mod/thread/{id}/{action}")
    public String threadAction(@PathVariable Long id, @PathVariable String action, @AuthenticationPrincipal HubPrincipal p) {
        switch (action) {
            case "lock" -> forum.setLocked(p, id, true);
            case "unlock" -> forum.setLocked(p, id, false);
            case "pin" -> forum.setPinned(p, id, true);
            case "unpin" -> forum.setPinned(p, id, false);
            case "delete" -> forum.setThreadDeleted(p, id, true);
            case "restore" -> forum.setThreadDeleted(p, id, false);
            default -> throw new com.amienigma.hub.service.Errors.NotFound();
        }
        return "redirect:/forum/t/" + id;
    }

    @PostMapping("/mod/report/{id}/resolve")
    public String resolve(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean deletePost,
                          @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        forum.resolveReport(p, id, deletePost);
        ra.addFlashAttribute("notice", deletePost ? "Post removed and report closed." : "Report dismissed.");
        return "redirect:/mod";
    }

    @PostMapping("/mod/user/{id}/{action}")
    public String userAction(@PathVariable Long id, @PathVariable String action, @AuthenticationPrincipal HubPrincipal p,
                             RedirectAttributes ra) {
        switch (action) {
            case "suspend" -> userService.setEnabled(p, id, false);
            case "restore" -> userService.setEnabled(p, id, true);
            default -> throw new com.amienigma.hub.service.Errors.NotFound();
        }
        ra.addFlashAttribute("notice", "Account updated.");
        return "redirect:/mod";
    }


    @PostMapping("/admin/user/{id}/role")
    public String role(@PathVariable Long id, @RequestParam Role role, @AuthenticationPrincipal HubPrincipal p,
                       RedirectAttributes ra) {
        userService.setRole(p, id, role);
        ra.addFlashAttribute("notice", "Role updated.");
        return "redirect:/mod";
    }
}

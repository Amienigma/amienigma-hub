package com.amienigma.hub.web;

import com.amienigma.hub.repo.UserAvatarRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.MessageService;
import com.amienigma.hub.service.UserService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.Duration;

@Controller
public class ProfileController {
    private final UserService users;
    private final UserAvatarRepository avatars;
    private final MessageService messages;

    public ProfileController(UserService users, UserAvatarRepository avatars, MessageService messages) {
        this.users = users; this.avatars = avatars; this.messages = messages;
    }

    @GetMapping("/u/{username}")
    public String profile(@PathVariable String username, @AuthenticationPrincipal HubPrincipal p, Model model) {
        var u = users.byUsername(username);
        model.addAttribute("profile", u);
        model.addAttribute("blockedByMe", messages.isBlockedByMe(p, u.id));
        model.addAttribute("isMe", p != null && p.getId().equals(u.id));
        return "profile";
    }

    @GetMapping("/avatar/{username}")
    public ResponseEntity<byte[]> avatar(@PathVariable String username) {
        var u = users.byUsername(username);
        var a = u.hasAvatar ? avatars.findById(u.id).orElse(null) : null;
        if (a == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)))
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(a.data);
    }

    @GetMapping("/settings")
    public String settings() { return "settings"; }

    @PostMapping("/settings/profile")
    public String saveProfile(@RequestParam String displayName, @RequestParam(defaultValue = "") String bio,
                              @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        users.updateProfile(p, displayName, bio);
        ra.addFlashAttribute("notice", "Profile saved.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/avatar")
    public String saveAvatar(@RequestParam("avatar") MultipartFile file, @AuthenticationPrincipal HubPrincipal p,
                             RedirectAttributes ra) throws IOException {
        users.setAvatar(p, file.isEmpty() ? null : file.getBytes());
        ra.addFlashAttribute("notice", "Avatar updated.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/avatar/remove")
    public String removeAvatar(@AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        users.removeAvatar(p);
        ra.addFlashAttribute("notice", "Avatar removed.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/password")
    public String password(@RequestParam String current, @RequestParam String next, @RequestParam String confirm,
                           @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        if (!next.equals(confirm)) throw new com.amienigma.hub.service.Errors.Invalid("New passwords don't match.");
        users.changePassword(p, current, next);
        ra.addFlashAttribute("notice", "Password changed.");
        return "redirect:/settings";
    }
}

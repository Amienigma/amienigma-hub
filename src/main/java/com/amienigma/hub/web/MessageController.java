package com.amienigma.hub.web;

import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.MessageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

@Controller
public class MessageController {
    private final MessageService messages;

    public MessageController(MessageService messages) { this.messages = messages; }

    @GetMapping("/messages")
    public String inbox(@AuthenticationPrincipal HubPrincipal p, @RequestParam(required = false) String to, Model model) {
        model.addAttribute("conversations", messages.list(p));
        model.addAttribute("to", to);
        return "messages/inbox";
    }

    @PostMapping("/messages/start")
    public String start(@AuthenticationPrincipal HubPrincipal p, @RequestParam String username) {
        return "redirect:/messages/" + messages.start(p, username).id;
    }

    @GetMapping("/messages/{id}")
    public String conversation(@PathVariable Long id, @AuthenticationPrincipal HubPrincipal p, Model model) {
        var c = messages.conversationFor(p, id);
        var other = c.other(p.getId());
        model.addAttribute("conversation", c);
        model.addAttribute("other", other);
        model.addAttribute("messages", messages.openAndRead(p, id));
        model.addAttribute("blockedByMe", messages.isBlockedByMe(p, other.id));
        model.addAttribute("canSend", !messages.eitherBlocked(p.getId(), other.id));
        model.addAttribute("conversations", messages.list(p));
        return "messages/conversation";
    }

    /** No-JS fallback: plain form post. */
    @PostMapping("/messages/{id}")
    public String sendForm(@PathVariable Long id, @RequestParam String body, @AuthenticationPrincipal HubPrincipal p) {
        messages.send(p, id, body);
        return "redirect:/messages/" + id + "#end";
    }

    @PostMapping("/u/{username}/block")
    public String block(@PathVariable String username, @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        messages.block(p, username);
        ra.addFlashAttribute("notice", "Blocked. They can't message you, and you won't get their messages.");
        return "redirect:/u/" + username;
    }

    @PostMapping("/u/{username}/unblock")
    public String unblock(@PathVariable String username, @AuthenticationPrincipal HubPrincipal p, RedirectAttributes ra) {
        messages.unblock(p, username);
        ra.addFlashAttribute("notice", "Unblocked.");
        return "redirect:/u/" + username;
    }

    // ---- JSON API used by dm.js (CSRF header required for POST) ----

    @PostMapping("/api/messages/{id}")
    @ResponseBody
    public MessageService.MessageView sendApi(@PathVariable Long id, @RequestBody Map<String, String> body,
                                              @AuthenticationPrincipal HubPrincipal p) {
        return messages.send(p, id, body.get("body"));
    }

    @GetMapping("/api/messages/{id}")
    @ResponseBody
    public List<MessageService.MessageView> poll(@PathVariable Long id, @RequestParam(defaultValue = "0") Long after,
                                                 @AuthenticationPrincipal HubPrincipal p) {
        return messages.after(p, id, after);
    }

    @GetMapping("/api/unread")
    @ResponseBody
    public Map<String, Long> unread(@AuthenticationPrincipal HubPrincipal p) {
        return Map.of("unread", messages.unread(p.getId()));
    }
}

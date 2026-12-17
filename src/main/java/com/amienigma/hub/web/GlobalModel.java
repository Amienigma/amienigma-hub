package com.amienigma.hub.web;

import com.amienigma.hub.domain.User;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.security.HubPrincipal;
import com.amienigma.hub.service.ForumService;
import com.amienigma.hub.service.MessageService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Adds the signed-in user, unread DM count and nav state to every page. */
@ControllerAdvice(annotations = org.springframework.stereotype.Controller.class)
public class GlobalModel {
    private final UserRepository users;
    private final MessageService messages;
    private final ForumService forum;
    private final boolean githubEnabled;

    public GlobalModel(UserRepository users, MessageService messages, ForumService forum,
                       ObjectProvider<ClientRegistrationRepository> oauth) {
        this.users = users; this.messages = messages; this.forum = forum;
        this.githubEnabled = oauth.getIfAvailable() != null;
    }

    @ModelAttribute
    public void common(@AuthenticationPrincipal HubPrincipal p, HttpServletRequest req, Model model) {
        fill(p, req, model.asMap());
    }

    /** Same attributes for views built outside normal handlers (exception handlers). */
    public void populate(HttpServletRequest req, java.util.Map<String, Object> model) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        fill(auth != null && auth.getPrincipal() instanceof HubPrincipal hp ? hp : null, req, model);
    }

    private void fill(HubPrincipal p, HttpServletRequest req, java.util.Map<String, Object> model) {
        User me = p == null ? null : users.findById(p.getId()).orElse(null);
        model.put("me", me);
        model.put("unread", me == null ? 0L : messages.unread(me.id));
        model.put("openReports", me != null && me.isMod() ? forum.openReportCount() : 0L);
        model.put("githubEnabled", githubEnabled);
        model.put("path", req.getServletPath());
        // Read by PublicPageCacheFilter: a signed-in render must never be CDN-cached.
        if (me != null) req.setAttribute(PublicPageCacheFilter.SIGNED_IN_ATTR, Boolean.TRUE);
        // Anonymous public pages that are CDN-cached leave out the CSRF meta tags (no POST forms there).
        if (Boolean.FALSE.equals(req.getAttribute(PublicPageCacheFilter.CSRF_META_ATTR))) model.put("csrfMeta", false);
    }
}

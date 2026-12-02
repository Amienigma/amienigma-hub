package com.amienigma.hub.service;

import com.amienigma.hub.domain.User;
import com.amienigma.hub.domain.WallPost;
import com.amienigma.hub.repo.WallPostRepository;
import com.amienigma.hub.security.HubPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

/** The guestbook wall: short plain-text notes (rendered with text escaping, never as HTML). */
@Service
public class WallService {
    private final WallPostRepository wall;
    private final UserService userService;
    private final RateLimiter limiter;

    public WallService(WallPostRepository wall, UserService userService, RateLimiter limiter) {
        this.wall = wall; this.userService = userService; this.limiter = limiter;
    }

    @Transactional(readOnly = true)
    public Page<WallPost> page(int page, int size) {
        return wall.findByHiddenFalseOrderByCreatedAtDesc(PageRequest.of(Math.max(0, page), size));
    }

    @Transactional
    public WallPost post(HubPrincipal p, String body) {
        User u = userService.require(p);
        limiter.check("wall:" + u.id, 3, Duration.ofMinutes(1));
        String text = Text.clean(body);
        if (text.isEmpty()) throw new Errors.Invalid("Write something first.");
        if (text.length() > 280) throw new Errors.Invalid("Wall notes are 280 characters max.");
        WallPost w = new WallPost();
        w.author = u; w.body = text;
        return wall.save(w);
    }

    @Transactional
    public void hide(HubPrincipal p, Long id) {
        User u = userService.require(p);
        WallPost w = wall.findById(id).orElseThrow(Errors.NotFound::new);
        if (!w.author.id.equals(u.id) && !u.isMod()) throw new Errors.Forbidden("Not yours to remove.");
        w.hidden = true;
        wall.save(w);
    }
}

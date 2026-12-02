package com.amienigma.hub.service;

import com.amienigma.hub.domain.*;
import com.amienigma.hub.repo.*;
import com.amienigma.hub.security.HubPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ForumService {
    public static final int PAGE_SIZE = 20;
    public static final String STAFF_ONLY_CATEGORY = "announcements";

    private final ForumCategoryRepository categories;
    private final ForumThreadRepository threads;
    private final ForumPostRepository posts;
    private final PostReportRepository reports;
    private final UserService userService;
    private final MarkdownService markdown;
    private final RateLimiter limiter;

    public ForumService(ForumCategoryRepository categories, ForumThreadRepository threads, ForumPostRepository posts,
                        PostReportRepository reports, UserService userService, MarkdownService markdown, RateLimiter limiter) {
        this.categories = categories; this.threads = threads; this.posts = posts; this.reports = reports;
        this.userService = userService; this.markdown = markdown; this.limiter = limiter;
    }

    public record CategoryView(ForumCategory category, long threadCount) {}

    @Transactional(readOnly = true)
    public List<CategoryView> categoriesWithCounts() {
        return categories.findAllByOrderByPositionAsc().stream()
                .map(c -> new CategoryView(c, threads.countByCategoryAndDeletedFalse(c))).toList();
    }

    public ForumCategory category(String slug) {
        return categories.findBySlug(slug).orElseThrow(Errors.NotFound::new);
    }

    @Transactional(readOnly = true)
    public Page<ForumThread> threads(ForumCategory c, int page) {
        return threads.listCategory(c, PageRequest.of(Math.max(0, page), PAGE_SIZE));
    }

    @Transactional(readOnly = true)
    public ForumThread thread(Long id, HubPrincipal viewer) {
        ForumThread t = threads.findById(id).orElseThrow(Errors.NotFound::new);
        if (t.deleted && (viewer == null || !viewer.isMod())) throw new Errors.NotFound();
        return t;
    }

    @Transactional(readOnly = true)
    public Page<ForumPost> posts(ForumThread t, int page) {
        return posts.listThread(t, PageRequest.of(Math.max(0, page), PAGE_SIZE));
    }

    public List<ForumThread> latest() { return threads.findTop5ByDeletedFalseOrderByLastPostAtDesc(); }

    public boolean canPostIn(ForumCategory c, HubPrincipal p) {
        return p != null && (!STAFF_ONLY_CATEGORY.equals(c.slug) || p.isMod());
    }

    @Transactional
    public ForumThread createThread(HubPrincipal p, String categorySlug, String title, String body) {
        User u = userService.require(p);
        ForumCategory c = category(categorySlug);
        if (STAFF_ONLY_CATEGORY.equals(c.slug) && !u.isMod()) throw new Errors.Forbidden("Only staff can start threads here.");
        limiter.check("thread:" + u.id, 3, Duration.ofMinutes(2));
        limiter.check("thread-h:" + u.id, 20, Duration.ofHours(1));
        title = Text.clean(title);
        if (title.length() < 3 || title.length() > 140) throw new Errors.Invalid("Title: 3–140 characters.");
        String md = checkBody(body);
        ForumThread t = new ForumThread();
        t.category = c; t.author = u; t.title = title;
        t = threads.save(t);
        addPost(t, u, md);
        return t;
    }

    @Transactional
    public ForumPost reply(HubPrincipal p, Long threadId, String body) {
        User u = userService.require(p);
        ForumThread t = thread(threadId, p);
        if (t.deleted) throw new Errors.NotFound();
        if (t.locked && !u.isMod()) throw new Errors.Forbidden("This thread is locked.");
        limiter.check("post:" + u.id, 6, Duration.ofMinutes(1));
        limiter.check("post-h:" + u.id, 60, Duration.ofHours(1));
        ForumPost post = addPost(t, u, checkBody(body));
        t.replyCount += 1;
        t.lastPostAt = post.createdAt;
        threads.save(t);
        return post;
    }

    private ForumPost addPost(ForumThread t, User u, String md) {
        ForumPost post = new ForumPost();
        post.thread = t; post.author = u; post.bodyMd = md; post.bodyHtml = markdown.render(md);
        return posts.save(post);
    }

    private static String checkBody(String body) {
        String md = Text.cleanMultiline(body);
        if (md.isBlank()) throw new Errors.Invalid("Write something first.");
        if (md.length() > 10000) throw new Errors.Invalid("Posts can be up to 10,000 characters.");
        return md;
    }

    public ForumPost post(Long id) {
        return posts.findById(id).orElseThrow(Errors.NotFound::new);
    }

    public boolean canModify(ForumPost post, HubPrincipal p) {
        return p != null && !post.deleted && (post.author.id.equals(p.getId()) || p.isMod());
    }

    @Transactional
    public ForumPost edit(HubPrincipal p, Long postId, String body) {
        User u = userService.require(p);
        ForumPost post = post(postId);
        if (post.deleted || post.thread.deleted) throw new Errors.NotFound();
        if (!post.author.id.equals(u.id) && !u.isMod()) throw new Errors.Forbidden("You can only edit your own posts.");
        if (post.thread.locked && !u.isMod()) throw new Errors.Forbidden("This thread is locked.");
        limiter.check("edit:" + u.id, 10, Duration.ofMinutes(1));
        post.bodyMd = checkBody(body);
        post.bodyHtml = markdown.render(post.bodyMd);
        post.editedAt = Instant.now();
        return posts.save(post);
    }

    /** Deleting the opening post removes the whole thread. Returns the thread id. */
    @Transactional
    public Long delete(HubPrincipal p, Long postId) {
        User u = userService.require(p);
        ForumPost post = post(postId);
        if (post.deleted) throw new Errors.NotFound();
        if (!post.author.id.equals(u.id) && !u.isMod()) throw new Errors.Forbidden("You can only delete your own posts.");
        ForumThread t = post.thread;
        boolean opening = posts.countBefore(t, post.id) == 0;
        post.deleted = true;
        post.bodyMd = "";
        post.bodyHtml = "";
        posts.save(post);
        if (opening) { t.deleted = true; }
        else { t.replyCount = Math.max(0, t.replyCount - 1); }
        threads.save(t);
        return t.id;
    }

    @Transactional
    public void report(HubPrincipal p, Long postId, String reason) {
        User u = userService.require(p);
        ForumPost post = post(postId);
        if (post.deleted) throw new Errors.NotFound();
        limiter.check("report:" + u.id, 10, Duration.ofHours(1));
        reason = Text.clean(reason);
        if (reason.isEmpty()) reason = "No reason given";
        if (reason.length() > 500) reason = reason.substring(0, 500);
        if (reports.existsByPostIdAndReporterId(post.id, u.id)) return;
        PostReport r = new PostReport();
        r.post = post; r.reporter = u; r.reason = reason;
        reports.save(r);
    }

    public int pageOf(ForumPost post) {
        return (int) (posts.countBefore(post.thread, post.id) / PAGE_SIZE);
    }

    // ---- moderation ----
    private User requireMod(HubPrincipal p) {
        User u = userService.require(p);
        if (!u.isMod()) throw new Errors.Forbidden("Moderators only.");
        return u;
    }

    @Transactional
    public void setLocked(HubPrincipal p, Long threadId, boolean locked) {
        requireMod(p);
        ForumThread t = threads.findById(threadId).orElseThrow(Errors.NotFound::new);
        t.locked = locked; threads.save(t);
    }

    @Transactional
    public void setPinned(HubPrincipal p, Long threadId, boolean pinned) {
        requireMod(p);
        ForumThread t = threads.findById(threadId).orElseThrow(Errors.NotFound::new);
        t.pinned = pinned; threads.save(t);
    }

    @Transactional
    public void setThreadDeleted(HubPrincipal p, Long threadId, boolean deleted) {
        requireMod(p);
        ForumThread t = threads.findById(threadId).orElseThrow(Errors.NotFound::new);
        t.deleted = deleted; threads.save(t);
    }

    @Transactional(readOnly = true)
    public List<PostReport> openReports(HubPrincipal p) {
        requireMod(p);
        return reports.findByResolvedFalseOrderByCreatedAtAsc();
    }

    public long openReportCount() { return reports.countByResolvedFalse(); }

    @Transactional
    public void resolveReport(HubPrincipal p, Long reportId, boolean deletePost) {
        requireMod(p);
        PostReport r = reports.findById(reportId).orElseThrow(Errors.NotFound::new);
        if (deletePost && !r.post.deleted) delete(p, r.post.id);
        r.resolved = true;
        reports.save(r);
    }

    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("threads", threads.count());
        m.put("posts", posts.count());
        return m;
    }
}

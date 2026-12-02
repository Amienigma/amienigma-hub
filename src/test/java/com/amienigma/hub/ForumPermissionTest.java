package com.amienigma.hub;

import com.amienigma.hub.repo.ForumPostRepository;
import com.amienigma.hub.repo.ForumThreadRepository;
import com.amienigma.hub.repo.PostReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ForumPermissionTest extends TestSupport {
    @Autowired ForumThreadRepository threads;
    @Autowired ForumPostRepository posts;
    @Autowired PostReportRepository reports;

    private long createThread(com.amienigma.hub.domain.User u, String cat) throws Exception {
        MvcResult r = mvc.perform(post("/forum/c/" + cat + "/new").with(csrf()).with(as(u))
                        .param("title", "Rolling hats thread").param("body", "first post **bold**"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String loc = r.getResponse().getRedirectedUrl();
        return Long.parseLong(loc.substring(loc.lastIndexOf('/') + 1));
    }

    private long openingPostId(long threadId) {
        return posts.findAll().stream().filter(p -> p.thread.id == threadId).mapToLong(p -> p.id).min().orElseThrow();
    }

    @Test
    void anonymousCannotPost() throws Exception {
        mvc.perform(post("/forum/c/lounge/new").with(csrf()).param("title", "hello there").param("body", "x"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void authorCanEditAndDeleteOthersCannot() throws Exception {
        var author = newUser("author");
        var stranger = newUser("stranger");
        long t = createThread(author, "lounge");
        mvc.perform(post("/forum/t/" + t + "/reply").with(csrf()).with(as(author)).param("body", "a reply"))
                .andExpect(status().is3xxRedirection());
        long replyId = posts.findAll().stream().filter(p -> p.thread.id == t).mapToLong(p -> p.id).max().orElseThrow();

        mvc.perform(get("/forum/p/" + replyId + "/edit").with(as(stranger))).andExpect(status().isForbidden());
        mvc.perform(post("/forum/p/" + replyId + "/edit").with(csrf()).with(as(stranger)).param("body", "hijacked"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/forum/p/" + replyId + "/delete").with(csrf()).with(as(stranger)))
                .andExpect(status().isForbidden());
        assertThat(posts.findById(replyId).orElseThrow().bodyMd).isEqualTo("a reply");

        mvc.perform(post("/forum/p/" + replyId + "/edit").with(csrf()).with(as(author)).param("body", "edited reply"))
                .andExpect(status().is3xxRedirection());
        var edited = posts.findById(replyId).orElseThrow();
        assertThat(edited.bodyMd).isEqualTo("edited reply");
        assertThat(edited.editedAt).isNotNull();

        mvc.perform(post("/forum/p/" + replyId + "/delete").with(csrf()).with(as(author))).andExpect(status().is3xxRedirection());
        assertThat(posts.findById(replyId).orElseThrow().deleted).isTrue();
    }

    @Test
    void moderatorCanDeleteAnyPostAndLockThreads() throws Exception {
        var author = newUser("victim");
        var mod = newMod("mod");
        var other = newUser("other");
        long t = createThread(author, "lounge");
        long op = openingPostId(t);

        mvc.perform(post("/mod/thread/" + t + "/lock").with(csrf()).with(as(other))).andExpect(status().isForbidden());
        mvc.perform(post("/mod/thread/" + t + "/lock").with(csrf()).with(as(mod))).andExpect(status().is3xxRedirection());
        mvc.perform(post("/forum/t/" + t + "/reply").with(csrf()).with(as(other)).param("body", "can I?"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/forum/t/" + t + "/reply").with(csrf()).with(as(mod)).param("body", "mods can"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post("/forum/p/" + op + "/delete").with(csrf()).with(as(mod))).andExpect(status().is3xxRedirection());
        assertThat(threads.findById(t).orElseThrow().deleted).isTrue();
        mvc.perform(get("/forum/t/" + t)).andExpect(status().isNotFound());
    }

    @Test
    void staffOnlyCategoryAndModPages() throws Exception {
        var u = newUser("plain");
        mvc.perform(post("/forum/c/announcements/new").with(csrf()).with(as(u)).param("title", "not staff").param("body", "x"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/mod").with(as(u))).andExpect(status().isForbidden());
        mvc.perform(get("/mod").with(as(newMod("mod")))).andExpect(status().isOk());
        mvc.perform(post("/admin/user/1/role").with(csrf()).with(as(newMod("mod"))).param("role", "ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    void reportsReachTheModQueue() throws Exception {
        var a = newUser("rep-a");
        var b = newUser("rep-b");
        long t = createThread(a, "lounge");
        long op = openingPostId(t);
        mvc.perform(post("/forum/p/" + op + "/report").with(csrf()).with(as(b)).param("reason", "spam"))
                .andExpect(status().is3xxRedirection());
        assertThat(reports.findByResolvedFalseOrderByCreatedAtAsc()).anyMatch(r -> r.post.id == op && r.reason.equals("spam"));
    }

    @Test
    void postingIsRateLimited() throws Exception {
        var u = newUser("spammer");
        for (int i = 0; i < 3; i++) createThread(u, "lounge");
        mvc.perform(post("/forum/c/lounge/new").with(csrf()).with(as(u)).param("title", "one more").param("body", "x"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void threadPagesPaginate() throws Exception {
        var u = newUser("pager");
        long t = createThread(u, "lounge");
        limiter.setEnabled(false);
        try {
            for (int i = 0; i < 25; i++)
                mvc.perform(post("/forum/t/" + t + "/reply").with(csrf()).with(as(u)).param("body", "reply " + i));
        } finally {
            limiter.setEnabled(true);
        }
        mvc.perform(get("/forum/t/" + t)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Page 1 of 2")));
        mvc.perform(get("/forum/t/" + t).param("page", "1")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("reply 24")));
    }
}

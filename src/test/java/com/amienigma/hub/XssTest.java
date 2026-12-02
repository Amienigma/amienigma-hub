package com.amienigma.hub;

import com.amienigma.hub.service.MarkdownService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class XssTest extends TestSupport {
    @Autowired MarkdownService md;

    @Test
    void markdownNeverEmitsScriptsHandlersOrJsLinks() {
        String out = md.render("""
                <script>alert(1)</script>

                <img src=x onerror=alert(2)>

                [click](javascript:alert(3)) [ok](https://amienigma.com)

                inline <a href="javascript:alert(4)">raw</a> and <iframe src="https://evil.example"></iframe>

                **bold** `code`
                """);
        assertThat(out).doesNotContain("<script").doesNotContain(" onerror=").doesNotContain("href=\"javascript")
                .doesNotContain("<iframe").doesNotContain("<img");
        assertThat(out).contains("<strong>bold</strong>").contains("<code>code</code>")
                .contains("href=\"https://amienigma.com\"").contains("nofollow");
        assertThat(out).contains("&lt;script&gt;");
    }

    @Test
    void forumPagesShowPayloadsAsText() throws Exception {
        var u = newUser("xss");
        String loc = mvc.perform(post("/forum/c/lounge/new").with(csrf()).with(as(u))
                        .param("title", "<img src=x onerror=alert(1)>")
                        .param("body", "<script>alert('pwn')</script>"))
                .andReturn().getResponse().getRedirectedUrl();
        mvc.perform(get(loc)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert('pwn')"))))
                .andExpect(content().string(not(containsString("<img src=x onerror"))))
                .andExpect(content().string(containsString("&lt;img src=x onerror=alert(1)&gt;")));
    }

    @Test
    void wallAndDmsAreEscaped() throws Exception {
        var a = newUser("wx");
        var b = newUser("wy");
        mvc.perform(post("/wall").with(csrf()).with(as(a)).param("body", "<b onmouseover=alert(1)>hi</b>"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/wall")).andExpect(content().string(not(containsString("<b onmouseover"))))
                .andExpect(content().string(containsString("&lt;b onmouseover=alert(1)&gt;hi&lt;/b&gt;")));

        String loc = mvc.perform(post("/messages/start").with(csrf()).with(as(a)).param("username", b.username))
                .andReturn().getResponse().getRedirectedUrl();
        long id = Long.parseLong(loc.substring(loc.lastIndexOf('/') + 1));
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"<svg onload=alert(1)>\"}")).andExpect(status().isOk());
        mvc.perform(get("/messages/" + id).with(as(b))).andExpect(content().string(not(containsString("<svg onload"))))
                .andExpect(content().string(containsString("&lt;svg onload=alert(1)&gt;")));
    }

    @Test
    void profileFieldsAreEscaped() throws Exception {
        var u = newUser("prof");
        mvc.perform(post("/settings/profile").with(csrf()).with(as(u))
                .param("displayName", "\"><script>x</script>").param("bio", "<iframe src=//evil>"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/u/" + u.username)).andExpect(content().string(not(containsString("<script>x</script>"))))
                .andExpect(content().string(not(containsString("<iframe src=//evil>"))));
    }
}

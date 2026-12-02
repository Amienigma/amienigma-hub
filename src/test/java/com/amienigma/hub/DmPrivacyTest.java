package com.amienigma.hub;

import com.amienigma.hub.service.MessageService;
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

class DmPrivacyTest extends TestSupport {
    @Autowired MessageService messages;

    private long startConversation(com.amienigma.hub.domain.User from, com.amienigma.hub.domain.User to) throws Exception {
        String loc = mvc.perform(post("/messages/start").with(csrf()).with(as(from)).param("username", to.username))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        return Long.parseLong(loc.substring(loc.lastIndexOf('/') + 1));
    }

    @Test
    void outsidersCannotReadOrWriteAConversation() throws Exception {
        var a = newUser("dm-a");
        var b = newUser("dm-b");
        var c = newUser("dm-c");
        long id = startConversation(a, b);
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(a)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"secret beat idea\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mine").value(true));

        // the third user gets 404 everywhere, never the content
        mvc.perform(get("/messages/" + id).with(as(c))).andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("secret beat idea"))));
        mvc.perform(get("/api/messages/" + id).with(as(c))).andExpect(status().isNotFound());
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(c)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"let me in\"}")).andExpect(status().isNotFound());
        mvc.perform(post("/messages/" + id).with(csrf()).with(as(c)).param("body", "form path")).andExpect(status().isNotFound());
        // anonymous is sent to sign in
        mvc.perform(get("/api/messages/" + id)).andExpect(status().is3xxRedirection());

        // the recipient can read it, and their unread count drops after opening
        assertThat(messages.unread(b.id)).isEqualTo(1);
        mvc.perform(get("/messages/" + id).with(as(b))).andExpect(status().isOk())
                .andExpect(content().string(containsString("secret beat idea")));
        assertThat(messages.unread(b.id)).isZero();
        mvc.perform(get("/api/messages/" + id).param("after", "0").with(as(b)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].body").value("secret beat idea"))
                .andExpect(jsonPath("$[0].mine").value(false));
    }

    @Test
    void apiPostRequiresCsrf() throws Exception {
        var a = newUser("csrf-a");
        var b = newUser("csrf-b");
        long id = startConversation(a, b);
        mvc.perform(post("/api/messages/" + id).with(as(a)).contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void blockingStopsMessagesBothWays() throws Exception {
        var a = newUser("blk-a");
        var b = newUser("blk-b");
        long id = startConversation(a, b);
        mvc.perform(post("/u/" + a.username + "/block").with(csrf()).with(as(b))).andExpect(status().is3xxRedirection());
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"hello?\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(b)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"bye\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/u/" + a.username + "/unblock").with(csrf()).with(as(b))).andExpect(status().is3xxRedirection());
        mvc.perform(post("/api/messages/" + id).with(csrf()).with(as(a)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"hello again\"}")).andExpect(status().isOk());
    }

    @Test
    void cannotMessageYourself() throws Exception {
        var a = newUser("self");
        mvc.perform(post("/messages/start").with(csrf()).with(as(a)).param("username", a.username))
                .andExpect(status().isBadRequest());
    }
}

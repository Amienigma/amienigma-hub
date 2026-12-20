package com.amienigma.hub;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RoutingTest extends TestSupport {

    @Test
    void candlelitBoardsLinksToTheLiveSite() throws Exception {
        mvc.perform(get("/archive/candlelit-boards"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("https://aliicide-forum.vercel.app")))
                .andExpect(content().string(not(containsString("github.com/Amienigma/aliicide-forum"))));
    }

    @Test
    void trailingSlashPublicPagesRedirectToTheSlashlessCanonicalUrl() throws Exception {
        mvc.perform(get("/downloads/")).andExpect(status().isPermanentRedirect()).andExpect(redirectedUrl("/downloads"));
        mvc.perform(get("/work/")).andExpect(status().isPermanentRedirect()).andExpect(redirectedUrl("/work"));
        mvc.perform(get("/contact/")).andExpect(status().isPermanentRedirect()).andExpect(redirectedUrl("/contact"));
        mvc.perform(get("/archive/candlelit-boards/").with(req -> {
                    req.setQueryString("q=1");
                    return req;
                }))
                .andExpect(status().isPermanentRedirect())
                .andExpect(redirectedUrl("/archive/candlelit-boards?q=1"));
        mvc.perform(get("/downloads")).andExpect(status().isOk());
    }

    @Test
    void unknownPathsReturnNotFoundInsteadOfLogin() throws Exception {
        mvc.perform(get("/nonexistent-audit-check"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Signal")));
        mvc.perform(head("/nonexistent-audit-check")).andExpect(status().isNotFound());
        mvc.perform(get("/archive/does-not-exist")).andExpect(status().isNotFound());
    }

    @Test
    void protectedPagesStillRequireSignIn() throws Exception {
        mvc.perform(get("/messages")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/settings")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/messages/")).andExpect(status().isPermanentRedirect()).andExpect(redirectedUrl("/messages"));
        mvc.perform(get("/mod")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }
}

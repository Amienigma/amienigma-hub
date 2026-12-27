package com.amienigma.hub.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class CacheHeadersTest {
    @Test
    void preservesDefaultNoStoreAndExpiresWithoutPragma() {
        var req = new MockHttpServletRequest();
        var res = new MockHttpServletResponse();
        SecurityConfig.CACHE_HEADERS.writeHeaders(req, res);
        assertThat(res.getHeader("Cache-Control")).isEqualTo("no-cache, no-store, max-age=0, must-revalidate");
        assertThat(res.getHeader("Expires")).isEqualTo("0");
        assertThat(res.containsHeader("Pragma")).isFalse();

        var existing = new MockHttpServletResponse();
        existing.setHeader("Cache-Control", "private, no-store");
        SecurityConfig.CACHE_HEADERS.writeHeaders(req, existing);
        assertThat(existing.getHeaders("Cache-Control")).containsExactly("private, no-store");
        assertThat(existing.containsHeader("Pragma")).isFalse();
    }
}

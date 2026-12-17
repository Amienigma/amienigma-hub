package com.amienigma.hub.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Public studio contact / trust page. Static, read-only, CDN-cacheable for anonymous visitors. */
@Controller
public class ContactController {
    @GetMapping("/contact")
    public String contact() {
        return "contact";
    }
}

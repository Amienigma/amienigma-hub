package com.amienigma.hub.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Indexable flagship landing pages: plain-language entry points for the three flagships
 * (Listen: Aliicide & IMAGO, Play: NOCTURNE, Build: Amienigma AI). Static, read-only GET pages,
 * so anonymous visitors are served CDN-cacheable HTML by {@link PublicPageCacheFilter}.
 */
@Controller
public class FlagshipController {

    @GetMapping("/aliicide-imago")
    public String aliicideImago() {
        return "flagship/aliicide-imago";
    }

    @GetMapping("/nocturne")
    public String nocturne() {
        return "flagship/nocturne";
    }

    @GetMapping("/amienigma-ai")
    public String amienigmaAi() {
        return "flagship/amienigma-ai";
    }
}

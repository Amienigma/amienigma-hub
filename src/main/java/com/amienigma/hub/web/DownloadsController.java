package com.amienigma.hub.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Android app downloads: every APK hosted on Vercel, grouped by property (Amienigma, Aliicide, Rose Ball 18+). */
@Controller
public class DownloadsController {
    @GetMapping("/downloads")
    public String downloads() {
        return "downloads";
    }
}

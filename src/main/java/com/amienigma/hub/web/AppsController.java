package com.amienigma.hub.web;

import com.amienigma.hub.service.Errors;
import com.amienigma.hub.work.WorkCatalog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Featured studio apps: Amienigma AI, 108 LOCK and HTML Runtime, with optional in-page embeds. */
@Controller
public class AppsController {
    private final WorkCatalog work;

    public AppsController(WorkCatalog work) { this.work = work; }

    @GetMapping("/apps")
    public String index(Model model) {
        model.addAttribute("apps", work.apps());
        return "apps/index";
    }

    @GetMapping("/apps/{slug}")
    public String app(@PathVariable String slug, Model model) {
        model.addAttribute("app", work.findApp(slug).orElseThrow(Errors.NotFound::new));
        return "apps/app";
    }
}

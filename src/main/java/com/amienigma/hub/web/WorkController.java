package com.amienigma.hub.web;

import com.amienigma.hub.work.WorkCatalog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Public portfolio pages: all public work by studio area, and how projects were consolidated. */
@Controller
public class WorkController {
    private final WorkCatalog work;

    public WorkController(WorkCatalog work) { this.work = work; }

    @GetMapping({"/work", "/projects"})
    public String work(Model model) {
        model.addAttribute("groups", work.groups());
        model.addAttribute("projectCount", work.projectCount());
        model.addAttribute("liveCount", work.liveCount());
        return "work";
    }

    @GetMapping("/consolidations")
    public String consolidations(Model model) {
        model.addAttribute("consolidations", work.consolidations());
        return "consolidations";
    }

    /** The Pink Bunny Arcade is a self-contained static page under /arcade/pink-bunny/. */
    @GetMapping({"/arcade/pink-bunny", "/arcade/pink-bunny/"})
    public String pinkBunny() {
        return "forward:/arcade/pink-bunny/index.html";
    }
}

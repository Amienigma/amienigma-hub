package com.amienigma.hub.service;

import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.springframework.stereotype.Service;

/**
 * Markdown → HTML with raw HTML escaped by the renderer, then an allow-list sanitizer
 * (defense in depth). Links are http/https/mailto only and get rel="nofollow noopener noreferrer ugc".
 */
@Service
public class MarkdownService {
    private final Parser parser = Parser.builder().build();
    private final HtmlRenderer renderer = HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).softbreak("<br>").build();

    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements("p", "br", "strong", "em", "b", "i", "code", "pre", "blockquote", "ul", "ol", "li",
                    "h3", "h4", "h5", "h6", "hr", "a", "del")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href").onElements("a")
            .requireRelsOnLinks("nofollow", "noopener", "noreferrer", "ugc")
            .allowAttributes("target").matching(false, "_blank").onElements("a")
            .toFactory()
            // headings h1/h2 are demoted so posts can't out-shout the page
            ;

    public String render(String markdown) {
        if (markdown == null) return "";
        Node doc = parser.parse(markdown.replace("\r\n", "\n"));
        String html = renderer.render(doc)
                .replace("<h1>", "<h3>").replace("</h1>", "</h3>")
                .replace("<h2>", "<h4>").replace("</h2>", "</h4>");
        return sanitize(html);
    }

    public String sanitize(String html) {
        return POLICY.sanitize(html);
    }
}

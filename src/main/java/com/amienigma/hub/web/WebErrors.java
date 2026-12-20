package com.amienigma.hub.web;

import com.amienigma.hub.service.Errors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.FlashMap;

import java.net.URI;
import java.util.Map;
import java.util.Set;

/**
 * Validation/rate-limit errors on form posts bounce back to the same-origin page they came from with a
 * flash message (and the draft text, so nothing typed is lost). API calls get JSON. 403/404 get the error page.
 */
@ControllerAdvice
public class WebErrors {
    private final GlobalModel global;

    public WebErrors(GlobalModel global) { this.global = global; }
    private static final Set<String> DRAFT_FIELDS = Set.of("title", "body", "displayName", "bio", "question", "username", "email");

    @ExceptionHandler({Errors.Invalid.class, Errors.RateLimited.class, MaxUploadSizeExceededException.class})
    public Object userError(Exception e, HttpServletRequest req, HttpServletResponse res) {
        HttpStatus status = e instanceof Errors.RateLimited ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_REQUEST;
        String msg = e instanceof MaxUploadSizeExceededException ? "That file is too large." : e.getMessage();
        if (isApi(req)) return ResponseEntity.status(status).body(Map.of("error", msg));
        String back = sameOriginBack(req);
        if (back != null && "POST".equals(req.getMethod())) {
            FlashMap flash = RequestContextUtils.getOutputFlashMap(req);
            flash.put("error", msg);
            for (String f : DRAFT_FIELDS) {
                String v = req.getParameter(f);
                if (v != null && v.length() <= 10000) flash.put("draft_" + f, v);
            }
            return new ModelAndView("redirect:" + back);
        }
        return page(status, msg, req);
    }

    @ExceptionHandler(Errors.Forbidden.class)
    public Object forbidden(Errors.Forbidden e, HttpServletRequest req) {
        if (isApi(req)) return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
        return page(HttpStatus.FORBIDDEN, e.getMessage(), req);
    }

    @ExceptionHandler({Errors.NotFound.class, NoResourceFoundException.class})
    public Object notFound(HttpServletRequest req) {
        if (isApi(req)) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Not found"));
        return page(HttpStatus.NOT_FOUND, "That page isn't here. It may have been removed, or it never existed.", req);
    }

    private ModelAndView page(HttpStatus status, String msg, HttpServletRequest req) {
        ModelAndView mv = new ModelAndView("error");
        global.populate(req, mv.getModel());
        mv.setStatus(status);
        mv.addObject("status", status.value());
        mv.addObject("message", msg);
        return mv;
    }

    private static boolean isApi(HttpServletRequest req) {
        if (req.getServletPath().startsWith("/api/")) return true;
        // MockMvc leaves servletPath empty; fall back to the request URI (minus context path).
        String uri = req.getRequestURI();
        String ctx = req.getContextPath();
        if (uri != null && ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) uri = uri.substring(ctx.length());
        return uri != null && uri.startsWith("/api/");
    }

    /** Only paths on this host; never an absolute redirect to somewhere else. */
    static String sameOriginBack(HttpServletRequest req) {
        String ref = req.getHeader("Referer");
        if (ref == null) return null;
        try {
            URI u = URI.create(ref);
            if (u.getHost() == null || !u.getHost().equalsIgnoreCase(req.getServerName())) return null;
            String path = u.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//")) return null;
            return u.getRawQuery() == null ? path : path + "?" + u.getRawQuery();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}

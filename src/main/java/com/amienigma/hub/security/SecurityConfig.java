package com.amienigma.hub.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import com.amienigma.hub.repo.UserRepository;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.CacheControlHeadersWriter;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter;
import org.springframework.security.web.header.HeaderWriter;
import jakarta.servlet.http.HttpServletResponseWrapper;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Public read-only pages. Trailing-slash variants are redirected to these slashless paths first. */
    static final String[] PUBLIC_PAGES = {
            "/", "/projects/**", "/archive/**", "/forum", "/forum/c/**",
            "/forum/t/**", "/wall", "/polls", "/polls/*", "/studio", "/u/**", "/avatar/**",
            "/login", "/register", "/work", "/projects", "/consolidations", "/aliicide-imago",
            "/nocturne", "/amienigma-ai", "/contact", "/topics", "/topics/*", "/topics/feed.xml", "/reading-list", "/api/search", "/apps", "/apps/*", "/downloads", "/play/amienigma-tetris"
    };

    static final String CSP = String.join("; ",
            "default-src 'self'",
            // Google Analytics 4 (gtag.js) is served from www.googletagmanager.com.
            "script-src 'self' 'wasm-unsafe-eval' https://www.googletagmanager.com",
            "style-src 'self'",
            "img-src 'self' data: blob: https://*.google-analytics.com https://*.googletagmanager.com",
            "font-src 'self'",
            // GA4 sends hits to *.google-analytics.com / *.analytics.google.com.
            "connect-src 'self' https://*.google-analytics.com https://*.analytics.google.com https://*.googletagmanager.com",
            "frame-src https://amienigma.github.io https://amienigma-llm.vercel.app https://108-lock.vercel.app https://flying-valley-e26lew0.vercel.app",
            "media-src 'self' blob:",
            "object-src 'none'",
            "base-uri 'self'",
            // GitHub sign-in is a plain link that redirects via GET; every form submits to this site.
            "form-action 'self'",
            "frame-ancestors 'none'");

    /** Keep Spring Security's Cache-Control and Expires protections, without the obsolete HTTP/1.0 Pragma header. */
    static final HeaderWriter CACHE_HEADERS = new HeaderWriter() {
        private final CacheControlHeadersWriter delegate = new CacheControlHeadersWriter();

        @Override
        public void writeHeaders(jakarta.servlet.http.HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
            delegate.writeHeaders(req, new HttpServletResponseWrapper(res) {
                @Override
                public void addHeader(String name, String value) {
                    if (!"Pragma".equalsIgnoreCase(name)) super.addHeader(name, value);
                }

                @Override
                public void setHeader(String name, String value) {
                    if (!"Pragma".equalsIgnoreCase(name)) super.setHeader(name, value);
                }
            });
        }
    };

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /** The Pink Bunny Arcade is one self-contained HTML file with inline script and style; its relaxed CSP is scoped here. */
    static final String ARCADE_CSP = String.join("; ",
            "default-src 'self'",
            "script-src 'self' 'unsafe-inline'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data: blob:",
            "font-src 'self' data:",
            "connect-src 'self'",
            "media-src 'self' data: blob:",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'none'",
            "frame-ancestors 'self'");

    public static final String TETRIS_CSP = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self'",
            "img-src 'self' data: blob:",
            "font-src 'self'",
            "connect-src 'none'",
            "media-src 'self' blob:",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'none'",
            "frame-ancestors 'self'");

    @Bean
    @org.springframework.core.annotation.Order(1)
    SecurityFilterChain arcadeChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/arcade/**")
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .csrf(c -> c.disable())
                .requestCache(r -> r.disable())
                .securityContext(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .headers(h -> h
                        .addHeaderWriter((req, res) -> {
                            String path = req.getRequestURI().substring(req.getContextPath().length());
                            boolean tetris = path.startsWith("/arcade/amienigma-tetris/");
                            res.setHeader("Content-Security-Policy", tetris ? TETRIS_CSP : ARCADE_CSP);
                            if (path.equals("/arcade/amienigma-tetris/amienigma-tetris-1.0.0.apk")) {
                                res.setHeader("Content-Type", "application/vnd.android.package-archive");
                                res.setHeader("Content-Disposition", org.springframework.http.ContentDisposition.attachment().filename("amienigma-tetris-1.0.0.apk").build().toString());
                            }
                        })
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .frameOptions(f -> f.sameOrigin())
                        .crossOriginOpenerPolicy(c -> c.policy(CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN))
                        .cacheControl(c -> c.disable())
                        .addHeaderWriter(CACHE_HEADERS)
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()")));
        return http.build();
    }

    @Bean
    @org.springframework.core.annotation.Order(2)
    SecurityFilterChain filterChain(HttpSecurity http, LoginThrottle throttle, UserRepository userRepo,
                                    ObjectProvider<ClientRegistrationRepository> oauthRepo,
                                    ObjectProvider<HubOAuth2UserService> oauthUsers) throws Exception {
        var success = new SavedRequestAwareAuthenticationSuccessHandler();
        success.setDefaultTargetUrl("/");

        http.authorizeHttpRequests(a -> a
                .requestMatchers("/css/**", "/js/**", "/wasm/**", "/icons/**", "/fonts/**", "/vendor/**",
                        "/favicon.ico", "/manifest.webmanifest", "/sw.js", "/offline.html", "/robots.txt", "/sitemap.xml", "/3d80b0d114209f412b982bce986eb86e.txt", "/error").permitAll()
                .requestMatchers(HttpMethod.GET, PUBLIC_PAGES).permitAll()
                .requestMatchers(HttpMethod.HEAD, PUBLIC_PAGES).permitAll()
                .requestMatchers(HttpMethod.POST, "/register", "/api/imago-signup").permitAll()
                .requestMatchers("/ws/**").authenticated()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/mod/**").hasRole("MOD")
                .requestMatchers("/messages", "/messages/**", "/settings", "/settings/**",
                        "/forum/p/**", "/api/messages/**", "/api/unread", "/api/bookmarks", "/api/bookmarks/**").authenticated()
                // Unknown GET/HEAD paths fall through to MVC and return 404 instead of a login redirect.
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                .anyRequest().authenticated());

        http.formLogin(f -> f.loginPage("/login").permitAll()
                .successHandler((req, res, auth) -> {
                    throttle.success(auth.getName());
                    success.onAuthenticationSuccess(req, res, auth);
                })
                .failureHandler((req, res, ex) -> {
                    throttle.failure(req.getParameter("username"), req.getRemoteAddr());
                    res.sendRedirect("/login?error");
                }));
        http.addFilterBefore(new LoginThrottleFilter(throttle), UsernamePasswordAuthenticationFilter.class);

        http.addFilterAfter(new AccountStateFilter(userRepo), AuthorizationFilter.class);

        http.logout(l -> l.logoutUrl("/logout").logoutSuccessUrl("/?bye").deleteCookies("SESSION", "JSESSIONID"));

        http.sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()));

        // CSRF token in a cookie (double-submit) instead of the session: anonymous page views then never create a
        // session row, which matters now that sessions live in the database (Spring Session JDBC).
        // /api/imago-signup is posted from CDN-cached anonymous pages, which carry no CSRF token. It only appends an
        // email to a write-only list, so it is exempt; per-IP rate limiting and validation guard it instead.
        http.csrf(c -> c.csrfTokenRepository(new CookieCsrfTokenRepository()).ignoringRequestMatchers("/api/imago-signup"));

        http.headers(h -> h
                .contentSecurityPolicy(c -> c.policyDirectives(CSP))
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .frameOptions(f -> f.deny())
                .crossOriginOpenerPolicy(c -> c.policy(CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN))
                .cacheControl(c -> c.disable())
                .addHeaderWriter(CACHE_HEADERS)
                .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()")));

        // GitHub sign-in is wired but stays off unless GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET are set.
        ClientRegistrationRepository repo = oauthRepo.getIfAvailable();
        HubOAuth2UserService users = oauthUsers.getIfAvailable();
        if (repo != null && users != null) {
            http.oauth2Login(o -> o.loginPage("/login")
                    .clientRegistrationRepository(repo)
                    .userInfoEndpoint(u -> u.userService(users))
                    .defaultSuccessUrl("/", false));
        }
        return http.build();
    }
}

# Security notes

- Sessions are Spring Session JDBC rows in Postgres (`SESSION` cookie: HttpOnly, SameSite=Lax, `Secure` in prod),
  session id rotated on sign-in. CSRF on every form, JSON call and the STOMP CONNECT frame; the CSRF token lives in an
  HttpOnly `XSRF-TOKEN` cookie (double submit), so anonymous visitors never create a session row.
- BCrypt (cost 12). Passwords: ≥ 10 chars with a letter and a number/symbol, or any 16+ chars; common and
  username-containing passwords rejected.
- Login throttle (5 per account / 20 per IP per 15 min) and per-user rate limits on threads, replies, edits, DMs,
  wall notes, votes, reports, avatar uploads and registrations (per IP).
- Forum Markdown is rendered with raw HTML escaped, then passed through the OWASP Java HTML Sanitizer allow-list.
  Everything else is escaped by Thymeleaf or inserted with `textContent`.
- Strict CSP: `script-src 'self' 'wasm-unsafe-eval'`, `style-src 'self'`, no inline script or style,
  `frame-ancestors 'none'`; only `amienigma.github.io` may be framed (NOCTURNE).
- DMs: every read checks participation and answers 404 otherwise; WebSocket clients may only subscribe to their own
  `/user/queue/**` and can't SEND (messages go through the validated HTTP endpoint).
- Avatars: magic-byte check, header-size check before decoding, crop and re-encode to PNG (strips metadata).
- GitHub OAuth is wired but **off** unless `GITHUB_CLIENT_ID` and `GITHUB_CLIENT_SECRET` are set. GitHub logins
  never auto-link to an existing email account.
- Sessions, the login throttle and rate limits are in the database (`V2__shared_state.sql`), so any number of
  instances agree on them. Expired rows are swept every 5–10 minutes.
- `X-Forwarded-*` headers are honored (`server.forward-headers-strategy=framework`). Only run it behind a proxy
  that overwrites them (Vercel, Render, Fly, Railway, Caddy, nginx), or set the strategy to `none`.

Report vulnerabilities privately via GitHub Security Advisories on this repository.

- The Pink Bunny Arcade (`/arcade/**`) is a single self-contained HTML file with inline script and style. It has its own
  stateless security chain with a relaxed CSP (`'unsafe-inline'` for script/style, `frame-ancestors 'self'`); every
  other path keeps the strict policy above.

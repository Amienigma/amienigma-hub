# Testing

```bash
./mvnw test                                   # 39 unit + integration tests (MockMvc, H2, one real-port test)
cd e2e && npm ci && node smoke.mjs     # browser smoke test against a running server (BASE=http://localhost:8080)
# against a protected Vercel preview (sends your short-lived Vercel OIDC token; never printed):
vercel env run -- sh -c 'cd e2e && VERCEL_BYPASS=1 BASE=https://<deployment>.vercel.app node smoke.mjs'
```

- **Auth:** registration signs you in, BCrypt hashing, CSRF required, password rules, reserved names, login by
  username or email, throttling after 5 failures, admin bootstrap, suspended accounts signed out, security headers.
- **Forum permissions:** anonymous can't post; only authors edit/delete their posts; mods delete anything and lock
  threads; staff-only board; `/mod` and `/admin` role gates; reports reach the queue; rate limiting; pagination.
- **DM privacy:** a third user gets 404 on another pair's conversation (page, poll API and send API); CSRF on the
  JSON API; blocking stops both directions; unread counts.
- **XSS:** Markdown never emits script, event handlers, `javascript:` links, iframes or images; forum, wall, DM and
  profile payloads render as text.
- **Archive/media:** seeding, search, filters, ordering; avatar upload validation and 256×256 PNG re-encode; polls.
- **Shared state (serverless):** sign-in is stored in `spring_session` and works from the cookie alone; logout deletes
  the row; anonymous pages never create a session (real HTTP port); login locks and rate limits are visible to a
  second instance on the same DB, slide/expire correctly and are swept; `DATABASE_URL` → JDBC conversion.
- **E2E (puppeteer-core + Chrome):** two users register, post a thread, reply, DM each other live over WebSocket,
  a third user is refused, polling fallback works with WebSocket disabled, archive filters, WASM toy plays and
  draws, wall and poll. Fails on any CSP violation or 5xx. Screenshots at 390 px and 1280 px.

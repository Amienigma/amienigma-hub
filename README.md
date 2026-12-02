# Amienigma Hub

The community hub for **The Original Enigma Studios / AmiEnigma Studios**: every project in one place
(Aliicide, DJ Amienigma, Cyroten, NOCTURNE × 808 PIT, Amienigma AI, 108 LOCK and the satellites), a searchable
archive from 2015 to now, forums, direct messages, profiles, a guestbook wall, polls, and an 808 step toy whose
engine is **C++ compiled to WebAssembly**.

- **Backend:** Java 21 · Spring Boot 3.5 · Spring Security · Spring Data JPA · Flyway · WebSocket/STOMP
- **Database:** H2 file DB for dev, PostgreSQL for prod (same Flyway migrations run on both)
- **Hosting:** Vercel — the unchanged Spring Boot app runs as a Vercel Function container image, static files are
  served by Vercel's CDN (see [Deploy on Vercel](#deploy-on-vercel))
- **Views:** server-rendered Thymeleaf, ~13 KB of hand-written JS, no framework, no build step
- **Interactive:** `wasm/step808.cpp` → Emscripten → `static/wasm/step808.{js,wasm}` (~18 KB)

Content comes from [`docs/content-map.md`](docs/content-map.md) and is seeded from `src/main/resources/seed/*.json`.

## Site map

| Path | What | Who |
|---|---|---|
| `/` | Hub: hero, project cards, latest threads, archive picks, current poll, wall | everyone |
| `/projects/{slug}` | One project with its timeline; NOCTURNE embeds on tap | everyone |
| `/archive` | Timeline grouped by year; search, project, era and tag filters | everyone |
| `/archive/{slug}` | One entry with source link and related entries | everyone |
| `/forum`, `/forum/c/{slug}`, `/forum/t/{id}` | Boards, paginated threads and posts (Markdown, sanitized) | read: everyone |
| `/forum/c/{slug}/new`, reply, edit, delete, report | Posting; edit/delete your own posts; report others | signed in |
| `/messages`, `/messages/{id}` | 1:1 DMs, unread counts, live over WebSocket, polling fallback | signed in, participants only |
| `/u/{username}` | Profile, avatar, Message / Block buttons | everyone |
| `/settings` | Display name, bio, avatar upload (≤ 512 KB), password | signed in |
| `/studio` | 808 Corridor: C++/WASM step sequencer + neon visualiser | everyone |
| `/wall` | Guestbook (280 chars, plain text) | read: everyone |
| `/polls` | Polls, one vote per user (changeable); mods create/close | read: everyone |
| `/mod` | Report queue, suspend/restore accounts; admins set roles | MOD / ADMIN |
| `/login`, `/register`, `/logout` | Email+password sign-in (GitHub optional) | — |

Forum boards: Studio Signal (staff-only threads), Aliicide & Pink Bunny, NOCTURNE × 808 PIT, Amienigma AI,
Neglect Archive, The Corridor.

## Run it locally

Needs Java 21 and Maven 3.9 (the WASM files are committed, so Emscripten is optional).

```bash
mvn spring-boot:run                     # http://localhost:8080  (H2 file DB in ./data)
# or
mvn -DskipTests package && java -jar target/amienigma-hub-0.1.0.jar
```

Make yourself admin: start with `HUB_ADMIN_EMAIL=you@example.com` and register with that email
(or also set `HUB_ADMIN_USERNAME` + `HUB_ADMIN_PASSWORD` to create the account at startup).
All settings are in [`.env.example`](.env.example). Never commit a real `.env`.

Live template/CSS editing: `HUB_TEMPLATE_CACHE=false java -jar target/*.jar --spring.thymeleaf.prefix=file:src/main/resources/templates/ --spring.web.resources.static-locations=file:src/main/resources/static/`

### Rebuild the C++ toy

```bash
source ~/emsdk/emsdk_env.sh   # install: git clone https://github.com/emscripten-core/emsdk && ./emsdk install latest && ./emsdk activate latest
wasm/build.sh
```

### Production-like stack (Postgres)

```bash
cp .env.example .env    # set POSTGRES_PASSWORD, HUB_ADMIN_EMAIL, ...
docker compose up --build
```

Or without Docker: `SPRING_PROFILES_ACTIVE=prod HUB_DB_URL=jdbc:postgresql://host:5432/hub HUB_DB_USER=hub HUB_DB_PASSWORD=... java -jar target/*.jar`

## Tests

```bash
mvn test                                    # 39 unit + integration tests (MockMvc, H2, one real-port test)
cd e2e && npm install && node smoke.mjs     # browser smoke test against a running server (BASE=http://localhost:8080)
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

## Security notes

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

## Deploy on Vercel

Vercel Functions can run OCI container images (Container Runtime, beta on all plans incl. Hobby), so the Spring Boot
server runs on Vercel **unchanged** — no port to Node, no rewrite. `vercel.json` uses Vercel Services (beta):

| Service | What | Routes |
|---|---|---|
| `app` | `Dockerfile.vercel` → Spring Boot jar on JDK 25 with an AOT cache, as a Vercel Function (Fluid compute, 1 vCPU / 2 GB on Hobby) | everything else, incl. the `/ws` WebSocket |
| `assets` | `src/main/resources/static` served straight from Vercel's CDN | `/css /js /wasm /fonts /icons /vendor /manifest.webmanifest` |

Serving static files from the CDN means a page view wakes the JVM once, not once per asset.

What changed for serverless (instances are stateless, scale to zero after 5 min idle in production / 30 s in preview):

- **Sessions** → Spring Session JDBC in Postgres; **login throttle + rate limits** → Postgres tables.
- **Avatars** were already Postgres `bytea` (≤ 512 KB, well under Vercel's 4.5 MB body limit).
- **Database** → Neon Postgres from the Vercel Marketplace. The app reads Neon's `DATABASE_URL_UNPOOLED`
  (or `DATABASE_URL`) and converts it to JDBC itself; Hikari keeps a small per-instance pool (`HUB_DB_POOL_MAX`, 4).
- **WebSocket DMs** work on Vercel Functions. A socket is pinned to one instance and is closed at the function's max
  duration (300 s on Hobby); the STOMP client reconnects. Because a sender can hit a different instance than the
  recipient's socket, the DM page also runs a 15 s safety-net poll while live, and the 4 s polling fallback still takes
  over whenever the socket is down.
- **Cold start**: JDK 25 AOT cache (recorded during the image build), SerialGC, C1-only JIT. Measured on Vercel:
  Spring context ~4.5 s, first request ~7 s; warm pages ~0.5 s round trip from the test box.
  `SPRING_MAIN_LAZY_INITIALIZATION=true` shaves another ~0.9 s if you want it.

### Set up (CLI)

```bash
vercel link --project amienigma-hub --scope the-original-enigma-studios
vercel project update --framework container --yes          # project preset: Container
vercel env add PORT production --type config   < <(printf 8080)   # Vercel routes to $PORT (default 80)
vercel env add PORT preview    --type config   < <(printf 8080)
# Neon free plan, same region as the functions (iad1). Accept Neon's Marketplace terms once in the dashboard first.
vercel integration add neon --plan free_v3 -m region=iad1 -m auth=false -n amienigma-hub-db --no-env-pull
vercel deploy            # preview (protected by Vercel Authentication)
vercel deploy --prod     # https://amienigma-hub.vercel.app
```

Live: **https://amienigma-hub.vercel.app** (production domain is public; per-deployment URLs stay behind Vercel
Authentication). Database: Neon free plan `amienigma-hub-db` (iad1), connected to Production and Preview — so
previews share the production database. `HUB_DEMO_SEED=true` seeds the welcome threads, poll and wall note once.

After running the smoke test against a deployment, remove its accounts and posts over Neon's HTTPS endpoint
(outbound port 5432 isn't needed): `(cd ops && npm i) && vercel env run -e production -- node ops/cleanup-smoke.mjs`.

Optional env vars: `HUB_ADMIN_EMAIL` (that email becomes ADMIN when it registers), `GITHUB_CLIENT_ID` /
`GITHUB_CLIENT_SECRET` (callback `https://<host>/login/oauth2/code/github`), `HUB_DEMO_SEED=true` for starter posts.
No app secret is needed: sessions are random ids stored server-side.

Hobby-plan limits to watch: 4 Active-CPU hours/month (a JVM cold start costs a few CPU-seconds, so a site that goes
idle and wakes often spends most of its CPU on startup), 300 s max function duration, single region.

### Other hosts

`./Dockerfile` (rebuilds the C++/WASM too) or `docker compose up` runs anywhere that runs a container — Render, Fly.io,
Railway or a small VPS with Caddy — with `SPRING_PROFILES_ACTIVE=prod` and `HUB_DB_URL`/`DATABASE_URL`.

## Layout

```
docs/content-map.md              analysis of everything Amienigma → seed data
wasm/step808.cpp, build.sh       C++ engine for the studio toy
src/main/java/com/amienigma/hub  domain, repo, security, service, web, ws
src/main/resources/db/migration  Flyway SQL (H2 + Postgres)
src/main/resources/seed          projects.json, archive.json
src/main/resources/templates     Thymeleaf views
src/main/resources/static        css, js, wasm, icons (NOCTURNE neon portrait), fonts (OFL), vendor/stompjs (Apache-2.0)
e2e/smoke.mjs                    browser smoke test + screenshots
Dockerfile.vercel, vercel.json   Vercel container image + services (CDN static files, container app)
Dockerfile, docker-compose.yml   self-hosting
```

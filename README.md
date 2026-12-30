# Amienigma Hub

Live: **https://amienigma-hub.vercel.app**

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

Content is seeded from `src/main/resources/seed/*.json` (see [`docs/content-map.md`](docs/content-map.md)). The `/work` portfolio and the
`/consolidations` lineage are read from [`src/main/resources/work/work.json`](src/main/resources/work/work.json): edit that file to add
or update a project. The Aliicide Pink Bunny Arcade is a self-contained page at `static/arcade/pink-bunny/index.html`
(served at `/arcade/pink-bunny` with its own CSP, scoped to `/arcade/**`). The open Topic Archive at `/topics` is read from
`src/main/resources/topics/topics.json` (topic material only).

## Site map

| Path | What | Who |
|---|---|---|
| `/` | Hub: hero, project cards, latest threads, archive picks, current poll, wall | everyone |
| `/projects/{slug}` | One project with its timeline; NOCTURNE embeds on tap | everyone |
| `/apps`, `/apps/{slug}` | Amienigma AI, 108 LOCK and HTML Runtime (HTML viewer), with in-page embeds | everyone |
| `/work` | Every public project by studio area, with site + source links | everyone |
| `/consolidations` | What merged into what, and when | everyone |
| `/topics`, `/topics/{slug}` | The Topic Archive: places, logs and research files, searchable, no passphrase | everyone |
| `/arcade/pink-bunny` | Aliicide Pink Bunny Arcade (HTML5 game) | everyone |
| `/play/amienigma-tetris` | amienigma Tetris (browser game and Android APK download) | everyone |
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

Needs Java 21. Maven is provided by the wrapper (`./mvnw`); the WASM files are committed, so Emscripten is optional.

```bash
./mvnw spring-boot:run                  # http://localhost:8080  (H2 file DB in ./data, git-ignored)
# or
./mvnw -DskipTests package && java -jar target/amienigma-hub-0.1.0.jar
```

Make yourself admin: start with `HUB_ADMIN_EMAIL=you@example.com` and register with that email
(or also set `HUB_ADMIN_USERNAME` + `HUB_ADMIN_PASSWORD` to create the account at startup).

Live template/CSS editing: `HUB_TEMPLATE_CACHE=false java -jar target/*.jar --spring.thymeleaf.prefix=file:src/main/resources/templates/ --spring.web.resources.static-locations=file:src/main/resources/static/`

### Configuration

Everything is optional for local development. Copy [`.env.example`](.env.example) to `.env` (git-ignored) for Docker Compose,
or export the variables.

| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` switches to PostgreSQL, secure cookies, no demo seed |
| `HUB_DB_URL` / `HUB_DB_USER` / `HUB_DB_PASSWORD` | JDBC connection (prod) |
| `DATABASE_URL` / `DATABASE_URL_UNPOOLED` | libpq-style URL (what Vercel's Neon integration sets); converted automatically |
| `POSTGRES_PASSWORD` | password for the Compose Postgres container |
| `HUB_ADMIN_EMAIL` | this email becomes ADMIN when it registers |
| `HUB_ADMIN_USERNAME` / `HUB_ADMIN_PASSWORD` | optionally create the admin account at startup |
| `HUB_SECURE_COOKIES` | `true` behind HTTPS (default in `prod`) |
| `HUB_DEMO_SEED` | seed starter threads, poll and wall note (dev default `true`, prod `false`) |
| `GITHUB_CLIENT_ID` / `GITHUB_CLIENT_SECRET` | GitHub sign-in; stays off unless both are set |
| `HUB_TIMEZONE` | display zone (default `America/Chicago`) |
| `PORT` | HTTP port (default 8080) |

Never commit a real `.env`: it is ignored by `.gitignore`, and no secret is required to run the app.

### Rebuild the C++ toy

```bash
source ~/emsdk/emsdk_env.sh   # install: git clone https://github.com/emscripten-core/emsdk && ./emsdk install latest && ./emsdk activate latest
wasm/build.sh
```

### Production-like stack (Postgres, Docker)

```bash
cp .env.example .env    # set POSTGRES_PASSWORD, HUB_ADMIN_EMAIL, ...
docker compose --env-file .env -f deploy/docker/docker-compose.yml up --build
```

## Build and test

```bash
./mvnw verify                               # 39 unit + integration tests (MockMvc, H2, one real-port test)
cd e2e && npm ci && node smoke.mjs          # browser smoke test against a running server (BASE=http://localhost:8080)
```

The e2e test uses `puppeteer-core` and a local Chrome (`CHROME=/path/to/chrome`). Details on what the tests cover are in
[`docs/testing.md`](docs/testing.md).

## Deploy

Production runs on Vercel (Spring Boot as a container Function, static files on the CDN, Neon Postgres).
`vercel.json` and `deploy/vercel/Dockerfile` define it; setup steps and Hobby-plan notes are in
[`docs/deployment.md`](docs/deployment.md). Self-hosting with Docker is covered there too.

## Security

See [`docs/security.md`](docs/security.md): BCrypt, CSRF, database-backed sessions, strict CSP, rate limits, Markdown sanitizing,
DM privacy checks.

## Repository layout

```
src/main/java/com/amienigma/hub/
  config/      environment post-processor (DATABASE_URL -> JDBC)
  domain/      JPA entities
  repo/        Spring Data repositories
  service/     business logic (forum, messages, polls, archive, seeding, rate limiting)
  security/    Spring Security config, login throttle, OAuth, admin bootstrap
  web/         MVC controllers and view helpers
  work/        portfolio catalog (reads work/work.json)
  topics/      open Topic Archive catalog + search (reads topics/topics.json)
  ws/          WebSocket/STOMP config and DM push
src/main/resources/
  db/migration/  Flyway SQL (H2 + Postgres)
  seed/          projects.json, archive.json
  work/          work.json (portfolio + consolidations)
  templates/     Thymeleaf views
  static/        css, js, wasm, icons, fonts (OFL), vendor/stompjs (Apache-2.0)
src/test/        unit + integration tests
e2e/             browser smoke test (puppeteer-core)
ops/             maintenance script for removing smoke-test data from Neon
wasm/            C++ source of the studio toy + Emscripten build script
docs/            content-map, deployment, security, testing
deploy/docker/   self-hosting Dockerfile + docker-compose.yml
deploy/vercel/   Vercel container image (referenced by vercel.json)
vercel.json      Vercel services, routes, cache headers (must stay at the repo root)
```

## License

No license file has been added yet, so all rights are reserved by default. Bundled fonts (OFL) and `stompjs` (Apache-2.0)
keep their own licenses in `src/main/resources/static`.

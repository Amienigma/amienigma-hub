# Deployment

Vercel Functions can run OCI container images (Container Runtime, beta on all plans incl. Hobby), so the Spring Boot
server runs on Vercel **unchanged** — no port to Node, no rewrite. `vercel.json` uses Vercel Services (beta) and points the `app` service at `deploy/vercel/Dockerfile`:

| Service | What | Routes |
|---|---|---|
| `app` | `deploy/vercel/Dockerfile` → Spring Boot jar on JDK 25 with an AOT cache, as a Vercel Function (Fluid compute, 1 vCPU / 2 GB on Hobby) | everything else, incl. the `/ws` WebSocket |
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

## Set up on Vercel (CLI)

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

## Other hosts

`deploy/docker/Dockerfile` (rebuilds the C++/WASM too) or `docker compose --env-file .env -f deploy/docker/docker-compose.yml up --build` runs anywhere that runs a container — Render, Fly.io,
Railway or a small VPS with Caddy — with `SPRING_PROFILES_ACTIVE=prod` and `HUB_DB_URL`/`DATABASE_URL`.

Git-based deploys: `vercel.json` and `deploy/vercel/Dockerfile` are all Vercel needs from this repository. Linking the Vercel project to the GitHub repository is optional.

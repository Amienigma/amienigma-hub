// End-to-end smoke test: two real browsers register, post, reply, DM each other live, browse the archive,
// play the C++/WASM toy, sign the wall and vote. Screenshots at 390px (mobile) and 1280px (desktop).
// Usage: BASE=http://localhost:8080 SHOTS=/workspace/hub-shots node smoke.mjs
// Protected Vercel preview: vercel env run -- sh -c 'VERCEL_BYPASS=1 BASE=https://<deployment>.vercel.app node smoke.mjs'
// (sends VERCEL_OIDC_TOKEN as x-vercel-trusted-oidc-idp-token; the token is never printed).
import puppeteer from "puppeteer-core";
import fs from "node:fs";

const BASE = process.env.BASE || "http://localhost:8080";
const SHOTS = process.env.SHOTS || "../hub-shots";
const CHROME = process.env.CHROME || "/usr/bin/google-chrome";
const EXTRA_HEADERS = process.env.VERCEL_BYPASS && process.env.VERCEL_OIDC_TOKEN
  ? { "x-vercel-trusted-oidc-idp-token": process.env.VERCEL_OIDC_TOKEN } : null;
const PW = "Neon-corridor-808!";
const stamp = Date.now().toString(36).slice(-5);
const MOBILE = { width: 390, height: 844, deviceScaleFactor: 2 }; // no isMobile: switching it reloads the page mid-test
const DESKTOP = { width: 1280, height: 860, deviceScaleFactor: 1 };
fs.mkdirSync(SHOTS, { recursive: true });

const results = [];
const problems = [];
const ok = (name, cond, detail = "") => { results.push({ name, pass: !!cond, detail }); console.log(`${cond ? "PASS" : "FAIL"}  ${name}${detail ? "  · " + detail : ""}`); };

const browser = await puppeteer.launch({
  executablePath: CHROME, headless: "new",
  args: ["--no-sandbox", "--autoplay-policy=no-user-gesture-required", "--disable-dev-shm-usage"],
});

async function newUser(label, viewport) {
  const ctx = await browser.createBrowserContext();
  const page = await ctx.newPage();
  if (EXTRA_HEADERS) await page.setExtraHTTPHeaders(EXTRA_HEADERS);
  await page.setViewport(viewport);
  page.on("dialog", (d) => d.accept());
  page.on("console", (m) => { if (m.type() === "error") problems.push(`${label} console: ${m.text()}`); });
  page.on("pageerror", (e) => problems.push(`${label} pageerror: ${e.message}`));
  page.on("response", (r) => { if (r.status() >= 500) problems.push(`${label} HTTP ${r.status()} ${r.url()}`); });
  return { ctx, page, name: `${label}_${stamp}` };
}

async function go(page, path) {
  const res = await page.goto(BASE + path, { waitUntil: "networkidle0" });
  return res.status();
}
async function submit(page, selector) {
  await Promise.all([page.waitForNavigation({ waitUntil: "networkidle0" }), page.click(selector)]);
}
async function shot(page, name) {
  for (const [tag, vp] of [["mobile", MOBILE], ["desktop", DESKTOP]]) {
    await page.setViewport(vp);
    await page.evaluate(() => { if (location.hash) history.replaceState(null, "", location.pathname + location.search); window.scrollTo(0, 0); });
    await new Promise((r) => setTimeout(r, 150));
    await page.screenshot({ path: `${SHOTS}/${name}-${tag}.png`, fullPage: true });
  }
}

try {
  const alice = await newUser("alice", MOBILE);
  const bob = await newUser("bob", DESKTOP);

  // anonymous home + login screenshots first
  ok("home loads", (await go(alice.page, "/")) === 200);
  await shot(alice.page, "01-home");
  await go(alice.page, "/login");
  await shot(alice.page, "02-login");

  // register both
  for (const u of [alice, bob]) {
    await go(u.page, "/register");
    await u.page.type("#username", u.name);
    await u.page.type("#email", `${u.name}@example.com`);
    await u.page.type("#password", PW);
    await u.page.type("#confirm", PW);
    await submit(u.page, "form.panel button[type=submit]");
    ok(`register ${u.name}`, u.page.url().endsWith("/?welcome"), u.page.url());
  }
  await alice.page.setViewport(MOBILE);

  // alice posts a thread
  await go(alice.page, "/forum/c/nocturne/new");
  await alice.page.type("#title", "Atlanta bounce at 140 with triplet hats");
  await alice.page.type("#body", "Rolling hats on **every** 4th step. `808 drive 35%`. <script>alert(1)</script>");
  await submit(alice.page, "form.panel button[type=submit]");
  const threadUrl = alice.page.url().replace(BASE, "");
  const threadHtml = await alice.page.content();
  ok("thread created", /\/forum\/t\/\d+/.test(threadUrl), threadUrl);
  ok("markdown rendered, script escaped", threadHtml.includes("<strong>every</strong>") && !threadHtml.includes("<script>alert(1)"));

  // bob replies
  await go(bob.page, threadUrl);
  await bob.page.type("#body", "Tried it with Houston swing, slaps. Sending you a DM.");
  await submit(bob.page, "section.panel button[type=submit]");
  ok("reply posted", (await bob.page.content()).includes("Houston swing, slaps"));
  await shot(bob.page, "03-forum-thread");
  await go(bob.page, "/forum");
  await shot(bob.page, "04-forum-index");
  await bob.page.setViewport(DESKTOP);

  // DMs: alice starts a conversation with bob
  await go(alice.page, "/messages");
  await alice.page.type("#username", bob.name);
  await submit(alice.page, "form.panel button[type=submit]");
  const convPath = alice.page.url().replace(BASE, "");
  ok("conversation opened", /\/messages\/\d+$/.test(convPath), convPath);
  await go(bob.page, convPath);
  await Promise.all([
    alice.page.waitForFunction(() => document.getElementById("live").textContent === "live", { timeout: 8000 }),
    bob.page.waitForFunction(() => document.getElementById("live").textContent === "live", { timeout: 8000 }),
  ]).then(() => ok("both connected over WebSocket", true)).catch(() => ok("both connected over WebSocket", false));

  const msg1 = `yo it's alice ${stamp}`;
  await alice.page.type("#dm-body", msg1);
  await alice.page.click("#composer button");
  const t0 = Date.now();
  await bob.page.waitForFunction((t) => [...document.querySelectorAll(".msg span")].some((s) => s.textContent === t), { timeout: 8000 }, msg1)
    .then(() => ok("bob receives DM live (no reload)", true, `${Date.now() - t0} ms`))
    .catch(() => ok("bob receives DM live (no reload)", false));

  const msg2 = `<b>hey</b> bob here ${stamp}`;
  await bob.page.type("#dm-body", msg2);
  await bob.page.click("#composer button");
  await alice.page.waitForFunction((t) => [...document.querySelectorAll(".msg span")].some((s) => s.textContent === t), { timeout: 8000 }, msg2)
    .then(() => ok("alice receives reply live, HTML shown as text", true))
    .catch(() => ok("alice receives reply live, HTML shown as text", false));
  ok("no <b> injected into DOM", !(await alice.page.$eval("#msgs", (el) => el.querySelector("b") !== null)));
  // polling fallback: a second alice tab with WebSocket disabled still gets messages
  const alice2 = await alice.ctx.newPage();
  if (EXTRA_HEADERS) await alice2.setExtraHTTPHeaders(EXTRA_HEADERS);
  await alice2.setViewport(DESKTOP);
  await alice2.evaluateOnNewDocument(() => { window.WebSocket = function () { throw new Error("blocked for test"); }; });
  await go(alice2, convPath);
  await alice2.waitForFunction(() => document.getElementById("live").textContent === "polling", { timeout: 8000 })
    .then(() => ok("falls back to polling when WebSocket is unavailable", true))
    .catch(() => ok("falls back to polling when WebSocket is unavailable", false));
  const msg3 = `polling check ${stamp}`;
  await bob.page.type("#dm-body", msg3);
  await bob.page.click("#composer button");
  await alice2.waitForFunction((t) => [...document.querySelectorAll(".msg span")].some((s) => s.textContent === t), { timeout: 10000 }, msg3)
    .then(() => ok("polling tab receives new DM", true)).catch(() => ok("polling tab receives new DM", false));
  await alice2.close();
  await shot(alice.page, "05-messages");
  await alice.page.setViewport(MOBILE);

  // a stranger can't read the conversation
  const eve = await newUser("eve", DESKTOP);
  await go(eve.page, "/register");
  await eve.page.type("#username", eve.name); await eve.page.type("#email", `${eve.name}@example.com`);
  await eve.page.type("#password", PW); await eve.page.type("#confirm", PW);
  await submit(eve.page, "form.panel button[type=submit]");
  ok(`register ${eve.name}`, eve.page.url().endsWith("/?welcome"), eve.page.url());
  const eveStatus = await go(eve.page, convPath);
  ok("third user gets 404 on someone else's DMs", eveStatus === 404 && !(await eve.page.content()).includes(msg1), `status ${eveStatus}`);

  // archive
  await go(bob.page, "/archive?tag=aliicide");
  const aliicideCount = await bob.page.$$eval(".entry", (els) => els.length);
  ok("archive tag filter", aliicideCount > 5, `${aliicideCount} Aliicide entries`);
  await go(bob.page, "/archive?q=Rocio");
  ok("archive search", (await bob.page.content()).includes("Rocio (remaster)"));
  await go(bob.page, "/archive");
  await shot(bob.page, "06-archive");
  await go(bob.page, "/projects/aliicide");
  await shot(bob.page, "07-project-aliicide");
  await bob.page.setViewport(DESKTOP);

  // studio: C++ → WASM toy
  await go(alice.page, "/studio");
  await alice.page.waitForFunction(() => window.__studioReady === true, { timeout: 10000 })
    .then(() => ok("WASM engine loaded", true)).catch(() => ok("WASM engine loaded", false));
  await alice.page.click("#play");
  await new Promise((r) => setTimeout(r, 1500));
  const vizLit = await alice.page.$eval("#viz", (c) => {
    const d = c.getContext("2d").getImageData(0, 0, c.width, c.height).data; let lit = 0;
    for (let i = 0; i < d.length; i += 4) if (d[i] > 200 && d[i + 2] > 150) lit++;
    return lit;
  });
  const status = await alice.page.$eval("#engine-status", (e) => e.textContent);
  ok("toy plays and visualiser draws", status.startsWith("Playing") && vizLit > 200, `${status}; ${vizLit} neon px`);
  await alice.page.click('.step[data-lane="1"][data-step="6"]');
  ok("step toggles", (await alice.page.$eval('.step[data-lane="1"][data-step="6"]', (b) => b.dataset.v)) === "1");
  await shot(alice.page, "08-studio");
  await alice.page.setViewport(MOBILE);
  await alice.page.click("#play");
  ok("toy stops", (await alice.page.$eval("#engine-status", (e) => e.textContent)) === "Stopped");

  // wall + poll
  await go(bob.page, "/wall");
  await bob.page.type("#body", `bob was here ${stamp} <i>x</i>`);
  await submit(bob.page, "form.panel button[type=submit]");
  ok("wall signed (escaped)", (await bob.page.content()).includes(`bob was here ${stamp} &lt;i&gt;x&lt;/i&gt;`));
  await shot(bob.page, "09-wall");
  await bob.page.setViewport(DESKTOP);
  await go(bob.page, "/polls");
  await bob.page.click(".poll-option span");
  await submit(bob.page, "form button.btn.primary.small");
  ok("poll vote counted", (await bob.page.content()).includes("Vote counted"));
  await shot(bob.page, "10-polls");

  // profile + settings
  await go(alice.page, `/u/${bob.name}`);
  await shot(alice.page, "11-profile");

  // portfolio: Work, Consolidations, Pink Bunny Arcade (anonymous visitor, phone first)
  const guest = await newUser("guest", MOBILE);
  ok("work page loads", (await go(guest.page, "/work")) === 200);
  const groups = await guest.page.$$eval(".work-group h2", (hs) => hs.map((h) => h.textContent.trim()));
  const cards = await guest.page.$$eval(".work-card", (cs) => cs.length);
  ok("work page lists every studio area", ["Music", "Arcade", "Software & AI", "Bots"].every((g) => groups.includes(g)), `${groups.length} areas, ${cards} cards`);
  ok("work cards link to sites and source", cards >= 20 && (await guest.page.$$eval(".work-card a[href*='github.com/Amienigma/']", (a) => a.length)) >= 10);
  await shot(guest.page, "12-work");
  ok("consolidations page loads", (await go(guest.page, "/consolidations")) === 200);
  const lineage = await guest.page.$eval(".lineage", (e) => e.textContent);
  ok("lineage shows PINKROOT + translator → Amienigma AI and 808 PIT → NOCTURNE",
    /PINKROOT/.test(lineage) && /amitranslation/.test(lineage) && /808 PIT/.test(lineage) && /NOCTURNE/.test(lineage) && /108 LOCK/.test(lineage));
  await shot(guest.page, "13-consolidations");
  await go(guest.page, "/");
  ok("home links to Work, Consolidations, Topics and the arcade",
    (await guest.page.$$eval(".hub-doors a", (a) => a.map((x) => x.getAttribute("href")))).join(" ") === "/work /consolidations /topics /arcade/pink-bunny");
  await shot(guest.page, "14-home-portfolio");

  // Topic Archive: open, searchable, no passphrase
  ok("topics page loads", (await go(guest.page, "/topics")) === 200);
  ok("topics has no passphrase prompt", !(await guest.page.$("input[type=password]")) && !/passphrase/i.test(await guest.page.$eval("main", (m) => m.innerText)));
  await guest.page.type("#tq", "Dallas");
  await submit(guest.page, ".topic-search button");
  const marks = await guest.page.$$eval(".topic-hit mark", (m) => m.map((x) => x.textContent));
  ok("topics search works", marks.length > 0 && marks.every((m) => /dallas/i.test(m)), `${marks.length} hits`);
  await shot(guest.page, "16-topics-search");
  await submit(guest.page, ".topic-hit");
  ok("topic file opens", /\/topics\/[a-z0-9-]+$/.test(guest.page.url()) && !!(await guest.page.$("pre.doc-text")));


  // featured studio apps (Amienigma AI, 108 LOCK, HTML Runtime)
  ok("apps index loads", (await go(guest.page, "/apps")) === 200);
  const appHrefs = await guest.page.$$eval(".featured-apps a", (a) => a.map((x) => x.getAttribute("href")));
  ok("apps index lists the three studio apps", appHrefs.join(" ") === "/apps/amienigma-ai /apps/108-lock /apps/html-runtime", appHrefs.join(" "));
  for (const [path, host] of [["/apps/amienigma-ai", "amienigma-llm.vercel.app"], ["/apps/108-lock", "108-lock.vercel.app"], ["/apps/html-runtime", "flying-valley-e26lew0.vercel.app"]]) {
    ok(path.slice(1) + " portal loads", (await go(guest.page, path)) === 200);
    const src = await guest.page.$eval("iframe.app-frame", (f) => f.getAttribute("src"));
    ok(path.slice(1) + " embeds its live app", typeof src === "string" && src.includes(host), src);
  }
  await shot(guest.page, "17-apps-html-runtime");
  await go(guest.page, "/apps/108-lock");
  await shot(guest.page, "17-apps-108-lock");
  await go(guest.page, "/apps/amienigma-ai");
  await shot(guest.page, "17-apps-amienigma-ai");
  await go(guest.page, "/");
  const featured = await guest.page.$$eval("#featured-apps a", (a) => a.map((x) => x.getAttribute("href")));
  ok("home features the three studio apps", featured.join(" ") === "/apps/amienigma-ai /apps/108-lock /apps/html-runtime", featured.join(" "));
  await shot(guest.page, "17-home-apps");

  await guest.page.setViewport(MOBILE);
  const wide = [];
  for (const path of ["/", "/work", "/consolidations", "/archive", "/forum", "/studio", "/wall", "/polls", "/login", "/projects/aliicide", "/topics", "/topics/osint-weather-log-2026-11-08-22-10-07", "/apps", "/apps/amienigma-ai", "/apps/108-lock", "/apps/html-runtime", "/arcade/pink-bunny"]) {
    await go(guest.page, path);
    const [sw, cw] = await guest.page.evaluate(() => [document.documentElement.scrollWidth, document.documentElement.clientWidth]);
    if (sw > cw + 1) wide.push(`${path} ${sw}>${cw}`);
  }
  ok("no horizontal scroll at 390 px", wide.length === 0, wide.join(", "));

  const before = problems.length;
  const arcadeStatus = await go(guest.page, "/arcade/pink-bunny");
  ok("arcade page loads", arcadeStatus === 200);
  await guest.page.waitForSelector("#btn-start", { visible: true, timeout: 10000 });
  ok("arcade Start button appears", !!(await guest.page.$("#btn-start")), await guest.page.title());
  await shot(guest.page, "15-arcade");
  await guest.page.setViewport(MOBILE);
  await guest.page.click("#btn-start");
  await new Promise((r) => setTimeout(r, 1500));
  const arcadeErrors = problems.slice(before).filter((p) => p.startsWith("guest"));
  ok("arcade runs with no console errors", arcadeErrors.length === 0, arcadeErrors.join(" | "));
  ok("arcade works without a session cookie", !(await guest.page.cookies()).some((c) => c.name === "SESSION"));
} catch (e) {
  ok("smoke run completed without exceptions", false, e.stack);
} finally {
  await browser.close();
}

const csp = problems.filter((p) => /Content Security Policy|Refused to/.test(p));
ok("no CSP violations", csp.length === 0, csp.join(" | "));
const serverErrors = problems.filter((p) => /HTTP 5\d\d/.test(p));
ok("no 5xx responses", serverErrors.length === 0, serverErrors.join(" | "));
const otherErrors = problems.filter((p) => !csp.includes(p) && !serverErrors.includes(p) && !/404|Failed to load resource/.test(p));
if (otherErrors.length) console.log("Console notes:\n  " + otherErrors.join("\n  "));
const failed = results.filter((r) => !r.pass);
console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
fs.writeFileSync(`${SHOTS}/e2e-results.json`, JSON.stringify({ results, problems }, null, 2));
process.exit(failed.length ? 1 : 0);

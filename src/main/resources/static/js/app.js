// Vercel Web Analytics queue (kept out of inline HTML because of the Hub CSP)
window.va = window.va || function () { (window.vaq = window.vaq || []).push(arguments); };
// Small site-wide helpers. No timers or animation run here.
(function () {
  "use strict";
  var EMBED_ORIGINS = {
    "https://amienigma.github.io": 1,
    "https://amienigma-llm.vercel.app": 1,
    "https://108-lock.vercel.app": 1,
    "https://flying-valley-e26lew0.vercel.app": 1
  };
  function allowedEmbed(src) {
    try {
      var u = new URL(src, location.href);
      return u.protocol === "https:" && EMBED_ORIGINS[u.origin] === 1;
    } catch (e) { return false; }
  }
  window.hubCsrf = function () {
    var t = document.querySelector('meta[name="_csrf"]'), h = document.querySelector('meta[name="_csrf_header"]');
    return t && h ? { header: h.content, token: t.content } : null;
  };
  // Tap-to-load embeds (NOCTURNE on its project page): nothing heavy loads until asked.
  document.addEventListener("click", function (e) {
    var b = e.target.closest && e.target.closest("#load-embed");
    if (!b) return;
    var src = b.getAttribute("data-src");
    if (!allowedEmbed(src)) return;
    var f = document.createElement("iframe");
    f.className = "embed-frame";
    f.setAttribute("sandbox", "allow-scripts allow-same-origin allow-forms allow-popups allow-downloads");
    f.src = src; f.title = b.getAttribute("data-title") || "Embedded app";
    f.setAttribute("allow", "autoplay; fullscreen");
    f.setAttribute("loading", "lazy");
    f.setAttribute("referrerpolicy", "strict-origin-when-cross-origin");
    document.getElementById("embed-slot").appendChild(f);
    b.remove();
  });
  // Confirm destructive buttons.
  document.addEventListener("submit", function (e) {
    var btn = e.submitter;
    if (btn && btn.classList.contains("danger") && !window.confirm(btn.textContent.trim() + "?")) e.preventDefault();
  });
})();

// IMAGO release-alert sign-up: progressive enhancement over the plain form POST to /api/imago-signup.
(function () {
  "use strict";
  document.addEventListener("submit", function (e) {
    var form = e.target;
    if (!form || !form.classList || !form.classList.contains("imago-signup") || !window.fetch) return;
    e.preventDefault();
    var input = form.querySelector('input[name="email"]');
    var status = form.querySelector(".imago-status");
    var button = form.querySelector('button[type="submit"]');
    var email = (input && input.value || "").trim();
    function say(msg, ok) { if (status) { status.textContent = msg; status.className = "imago-status " + (ok ? "ok" : "err"); } }
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { say("Please enter a valid email address.", false); if (input) input.focus(); return; }
    if (button) button.disabled = true;
    say("Sending…", true);
    fetch("/api/imago-signup", {
      method: "POST",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json", "Accept": "application/json" },
      body: JSON.stringify({ email: email, source: form.getAttribute("data-source") || "" })
    }).then(function (res) {
      return res.json().catch(function () { return {}; }).then(function (data) {
        if (res.ok && data.ok) { say(data.message || "You're on the IMAGO release list.", true); if (input) input.value = ""; }
        else if (res.status === 429) say(data.error || "Slow down a little and try again in a few minutes.", false);
        else say(data.error || "Please enter a valid email address.", false);
      });
    }).catch(function () { say("Couldn't send that right now. Please try again.", false); })
      .then(function () { if (button) button.disabled = false; });
  });
})();

// Installable app: register the minimal service worker (offline page only, no page caching).
if ("serviceWorker" in navigator) { window.addEventListener("load", function () { navigator.serviceWorker.register("/sw.js").catch(function () {}); }); }

// iPhone/iPad install hint: "Share > Add to Home Screen" (Safari only, dismissible, remembered; hidden in the installed app).
window.PWA_HINT = { name: "Amienigma Hub", key: "hub-ios-hint-dismissed", icon: "/icons/apple-touch-icon-v3.png", bg: "rgba(19,21,20,.97)", fg: "#ecebe8", accent: "#ee3bbb" };
// iPhone/iPad "Add to Home Screen" hint (Safari only, dismissible, remembered). Does nothing in the installed app.
(function () {
  "use strict";
  var CFG = window.PWA_HINT || {};
  var KEY = CFG.key || "pwa-hint-dismissed";
  var ua = navigator.userAgent || "";
  var iOS = /iP(hone|ad|od)/.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  var otherBrowser = /CriOS|FxiOS|EdgiOS|OPiOS|DuckDuckGo|GSA\//.test(ua);
  var standalone = navigator.standalone === true || (window.matchMedia && window.matchMedia("(display-mode: standalone)").matches);
  if (!iOS || otherBrowser || standalone) return;
  try { if (localStorage.getItem(KEY) === "1") return; } catch (e) {}
  function start() {
    if (document.getElementById("pwa-ios-hint")) return;
    var name = CFG.name || document.title || "this app";
    var box = document.createElement("div");
    box.id = "pwa-ios-hint";
    box.setAttribute("role", "dialog");
    box.setAttribute("aria-label", "Install " + name);
    var s = box.style;
    s.cssText = "position:fixed;left:12px;right:12px;bottom:calc(12px + env(safe-area-inset-bottom,0px));z-index:2147483000;" +
      "display:flex;align-items:center;gap:12px;padding:12px 12px 12px 12px;border-radius:16px;" +
      "background:" + (CFG.bg || "rgba(20,20,22,.96)") + ";color:" + (CFG.fg || "#f2f0ee") + ";" +
      "border:1px solid " + (CFG.accent || "#888") + ";box-shadow:0 10px 30px rgba(0,0,0,.55);" +
      "font:14px/1.35 -apple-system,BlinkMacSystemFont,'Segoe UI',system-ui,sans-serif;-webkit-backdrop-filter:blur(8px);backdrop-filter:blur(8px)";
    if (CFG.icon) {
      var img = document.createElement("img");
      img.src = CFG.icon; img.alt = ""; img.width = 44; img.height = 44;
      img.style.cssText = "flex:0 0 auto;width:44px;height:44px;border-radius:10px";
      box.appendChild(img);
    }
    var txt = document.createElement("div");
    txt.style.cssText = "flex:1;min-width:0";
    var share = '<svg width="15" height="19" viewBox="0 0 15 19" aria-hidden="true" style="vertical-align:-4px;margin:0 2px"><path d="M7.5 1v11M4 4.2 7.5 1l3.5 3.2" fill="none" stroke="' + (CFG.accent || "#888") + '" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/><path d="M3 7.5H1.8v10.2h11.4V7.5H12" fill="none" stroke="' + (CFG.accent || "#888") + '" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    txt.innerHTML = "<strong style=\"display:block;margin-bottom:2px\">Install " + name.replace(/[<>&]/g, "") + "</strong> " +
      "Tap " + share + " <b>Share</b>, then <b>Add to Home Screen</b>.";
    box.appendChild(txt);
    var x = document.createElement("button");
    x.type = "button"; x.setAttribute("aria-label", "Dismiss install hint"); x.textContent = "\u00d7";
    x.style.cssText = "flex:0 0 auto;width:32px;height:32px;border-radius:50%;border:0;background:transparent;color:inherit;font-size:24px;line-height:1;cursor:pointer;opacity:.8";
    x.addEventListener("click", function () { try { localStorage.setItem(KEY, "1"); } catch (e) {} box.remove(); });
    box.appendChild(x);
    document.body.appendChild(box);
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start); else start();
})();

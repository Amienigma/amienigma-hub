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
    f.className = "embed-frame"; f.src = src; f.title = b.getAttribute("data-title") || "Embedded app";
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

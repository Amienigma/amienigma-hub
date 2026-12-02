// Small site-wide helpers. No timers or animation run here.
(function () {
  "use strict";
  window.hubCsrf = function () {
    var t = document.querySelector('meta[name="_csrf"]'), h = document.querySelector('meta[name="_csrf_header"]');
    return t && h ? { header: h.content, token: t.content } : null;
  };
  // Tap-to-load embeds (NOCTURNE on its project page): nothing heavy loads until asked.
  document.addEventListener("click", function (e) {
    var b = e.target.closest && e.target.closest("#load-embed");
    if (!b) return;
    var src = b.getAttribute("data-src");
    if (!/^https:\/\/amienigma\.github\.io\//.test(src)) return;
    var f = document.createElement("iframe");
    f.className = "embed-frame"; f.src = src; f.title = "NOCTURNE × 808 PIT";
    f.setAttribute("allow", "autoplay");
    f.setAttribute("loading", "lazy");
    document.getElementById("embed-slot").appendChild(f);
    b.remove();
  });
  // Confirm destructive buttons.
  document.addEventListener("submit", function (e) {
    var btn = e.submitter;
    if (btn && btn.classList.contains("danger") && !window.confirm(btn.textContent.trim() + "?")) e.preventDefault();
  });
})();

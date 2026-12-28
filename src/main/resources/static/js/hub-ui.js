// Amienigma Hub — UI & reading upgrades (CSP-compliant external script)
(function () {
  "use strict";

  var STORAGE_PREFS = "hub_reading_prefs_v1";
  var STORAGE_BOOKMARKS = "hub_bookmarks_v1";

  function safeJsonParse(raw, fallback) {
    try { return raw ? JSON.parse(raw) : fallback; } catch (e) { return fallback; }
  }

  // 1. Reading Comfort (Normal / Large text, Default / High Contrast)
  (function initReadingComfort() {
    var root = document.documentElement;
    var btn = document.getElementById("reading-comfort-btn");
    var menu = document.getElementById("reading-comfort-menu");
    var prefs = safeJsonParse(localStorage.getItem(STORAGE_PREFS), { size: "normal", contrast: "default" });

    function apply() {
      root.classList.toggle("reading-large", prefs.size === "large");
      root.classList.toggle("reading-contrast", prefs.contrast === "high");
      if (!menu) return;
      menu.querySelectorAll("[data-rc-size]").forEach(function (el) {
        el.setAttribute("aria-pressed", el.getAttribute("data-rc-size") === prefs.size ? "true" : "false");
      });
      menu.querySelectorAll("[data-rc-contrast]").forEach(function (el) {
        el.setAttribute("aria-pressed", el.getAttribute("data-rc-contrast") === prefs.contrast ? "true" : "false");
      });
    }
    apply();

    if (btn && menu) {
      btn.addEventListener("click", function (e) {
        e.stopPropagation();
        var open = menu.hidden;
        menu.hidden = !open;
        btn.setAttribute("aria-expanded", open ? "true" : "false");
      });
      menu.addEventListener("click", function (e) {
        var opt = e.target.closest && e.target.closest(".rc-opt");
        if (!opt) return;
        if (opt.hasAttribute("data-rc-size")) prefs.size = opt.getAttribute("data-rc-size");
        if (opt.hasAttribute("data-rc-contrast")) prefs.contrast = opt.getAttribute("data-rc-contrast");
        try { localStorage.setItem(STORAGE_PREFS, JSON.stringify(prefs)); } catch (err) {}
        apply();
      });
      document.addEventListener("click", function (e) {
        if (!menu.hidden && !menu.contains(e.target) && e.target !== btn) {
          menu.hidden = true;
          btn.setAttribute("aria-expanded", "false");
        }
      });
      document.addEventListener("keydown", function (e) {
        if (e.key === "Escape" && !menu.hidden) {
          menu.hidden = true;
          btn.setAttribute("aria-expanded", "false");
        }
      });
    }
  })();

  // 2. Sticky compact header & Back-to-top button
  (function initScrollPolish() {
    var header = document.querySelector(".site-header");
    var topBtn = document.getElementById("back-to-top");
    var ticking = false;

    function onScroll() {
      ticking = false;
      var y = window.scrollY || window.pageYOffset || 0;
      if (header) header.classList.toggle("is-compact", y > 48);
      if (topBtn) topBtn.hidden = y < 420;
    }

    window.addEventListener("scroll", function () {
      if (!ticking) {
        ticking = true;
        window.requestAnimationFrame(onScroll);
      }
    }, { passive: true });
    onScroll();

    if (topBtn) {
      topBtn.addEventListener("click", function () {
        window.scrollTo({ top: 0, behavior: "smooth" });
      });
    }
  })();

  // 3. One-click Copy Link / Copy Citation buttons
  document.addEventListener("click", function (e) {
    var btn = e.target.closest && e.target.closest(".copy-btn[data-copy-text]");
    if (!btn) return;
    var text = btn.getAttribute("data-copy-text") || "";
    var orig = btn.getAttribute("data-copy-label") || btn.textContent.trim();
    function markCopied() {
      btn.textContent = "Copied";
      btn.classList.add("is-copied");
      setTimeout(function () {
        btn.textContent = orig;
        btn.classList.remove("is-copied");
      }, 1800);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(markCopied).catch(function () { fallbackCopy(text, markCopied); });
    } else {
      fallbackCopy(text, markCopied);
    }
  });

  function fallbackCopy(text, done) {
    var ta = document.createElement("textarea");
    ta.value = text;
    ta.className = "sr-only";
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand("copy"); done(); } catch (e) {}
    document.body.removeChild(ta);
  }

  // 4. Global Quick-Search Modal (Cmd/Ctrl + K + header trigger)
  (function initQuickSearch() {
    var modal = document.getElementById("qsearch-modal");
    var input = document.getElementById("qsearch-input");
    var resultsEl = document.getElementById("qsearch-results");
    var openBtn = document.getElementById("open-quick-search");
    var closeBtn = document.getElementById("qsearch-close");
    if (!modal || !input || !resultsEl) return;

    var timer = null;
    var activeIdx = -1;
    var lastFocus = null;

    function items() { return Array.prototype.slice.call(resultsEl.querySelectorAll(".qsearch-item")); }

    function setActive(idx) {
      var list = items();
      list.forEach(function (el, i) { el.classList.toggle("is-active", i === idx); });
      activeIdx = idx;
      if (idx >= 0 && list[idx]) list[idx].scrollIntoView({ block: "nearest" });
    }

    function openModal() {
      lastFocus = document.activeElement;
      modal.hidden = false;
      input.focus();
      input.select();
      fetchResults(input.value.trim());
    }

    function closeModal() {
      modal.hidden = true;
      activeIdx = -1;
      if (lastFocus && lastFocus.focus) lastFocus.focus();
    }

    function render(data) {
      resultsEl.textContent = "";
      activeIdx = -1;
      if (!data || !data.groups || !data.groups.length) {
        var p = document.createElement("p");
        p.className = "muted qsearch-empty";
        p.textContent = data && data.query ? "No matches for “" + data.query + "”." : "Type to search across Topics, Archive, Work, Forum, and Downloads.";
        resultsEl.appendChild(p);
        return;
      }
      data.groups.forEach(function (g) {
        var sec = document.createElement("div");
        sec.className = "qsearch-group";
        var h = document.createElement("p");
        h.className = "qsearch-group-title";
        h.textContent = g.category;
        sec.appendChild(h);
        g.items.forEach(function (it) {
          var a = document.createElement("a");
          a.className = "qsearch-item";
          a.setAttribute("role", "option");
          a.href = it.url;
          var t = document.createElement("span");
          t.className = "qsearch-item-title";
          t.textContent = it.title;
          a.appendChild(t);
          if (it.subtitle) {
            var s = document.createElement("span");
            s.className = "qsearch-item-sub";
            s.textContent = it.subtitle;
            a.appendChild(s);
          }
          if (it.snippet) {
            var sn = document.createElement("span");
            sn.className = "qsearch-item-snip";
            sn.textContent = it.snippet;
            a.appendChild(sn);
          }
          sec.appendChild(a);
        });
        resultsEl.appendChild(sec);
      });
      if (items().length > 0) setActive(0);
    }

    function fetchResults(q) {
      fetch("/api/search?q=" + encodeURIComponent(q), { headers: { "Accept": "application/json" } })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (data) { if (data) render(data); })
        .catch(function () {});
    }

    if (openBtn) openBtn.addEventListener("click", openModal);
    if (closeBtn) closeBtn.addEventListener("click", closeModal);
    modal.addEventListener("click", function (e) { if (e.target === modal) closeModal(); });

    input.addEventListener("input", function () {
      clearTimeout(timer);
      var q = input.value.trim();
      timer = setTimeout(function () { fetchResults(q); }, 140);
    });

    input.addEventListener("keydown", function (e) {
      var list = items();
      if (e.key === "ArrowDown") {
        e.preventDefault();
        if (list.length) setActive((activeIdx + 1) % list.length);
      } else if (e.key === "ArrowUp") {
        e.preventDefault();
        if (list.length) setActive(activeIdx <= 0 ? list.length - 1 : activeIdx - 1);
      } else if (e.key === "Enter" && activeIdx >= 0 && list[activeIdx]) {
        e.preventDefault();
        window.location.href = list[activeIdx].href;
      }
    });

    document.addEventListener("keydown", function (e) {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        if (modal.hidden) openModal(); else closeModal();
      } else if (e.key === "Escape" && !modal.hidden) {
        e.preventDefault();
        closeModal();
      }
    });
  })();

  // 5. Reading List / Bookmarks (localStorage for guests, /api/bookmarks for signed-in users)
  (function initBookmarks() {
    var header = document.querySelector(".site-header");
    var signedIn = header && header.getAttribute("data-signed-in") === "true";
    var badge = document.getElementById("saved-count-badge");
    var guestList = document.getElementById("rl-guest-list");
    var emptyEl = document.getElementById("rl-empty");
    var countEl = document.getElementById("rl-count");
    var clearBtn = document.getElementById("rl-clear-btn");

    function readLocal() {
      var arr = safeJsonParse(localStorage.getItem(STORAGE_BOOKMARKS), []);
      return Array.isArray(arr) ? arr : [];
    }
    function writeLocal(arr) {
      try { localStorage.setItem(STORAGE_BOOKMARKS, JSON.stringify(arr)); } catch (e) {}
    }

    var savedSlugs = new Set(readLocal().map(function (x) { return x.slug; }));

    function updateUI() {
      var count = savedSlugs.size;
      if (badge) {
        badge.textContent = String(count);
        badge.hidden = count === 0;
      }
      document.querySelectorAll(".bookmark-btn[data-bookmark-slug]").forEach(function (btn) {
        var slug = btn.getAttribute("data-bookmark-slug");
        var isSaved = savedSlugs.has(slug);
        btn.classList.toggle("is-saved", isSaved);
        btn.setAttribute("aria-pressed", isSaved ? "true" : "false");
        if (btn.classList.contains("btn")) {
          btn.textContent = isSaved ? "Saved ✓" : "Save to reading list";
        } else {
          btn.textContent = isSaved ? "Saved ✓" : "Save";
        }
      });
      if (!signedIn && guestList) renderGuestList();
    }

    function renderGuestList() {
      var list = readLocal();
      guestList.textContent = "";
      if (countEl) countEl.textContent = list.length + " saved";
      if (clearBtn) clearBtn.hidden = list.length === 0;
      if (list.length === 0) {
        guestList.hidden = true;
        if (emptyEl) emptyEl.hidden = false;
        return;
      }
      guestList.hidden = false;
      if (emptyEl) emptyEl.hidden = true;
      list.forEach(function (item) {
        var art = document.createElement("article");
        art.className = "card topic-hit topic-card";
        var top = document.createElement("div");
        top.className = "topic-card-top";
        var k = document.createElement("p");
        k.className = "kicker";
        k.textContent = item.shelf + (item.date ? " · " + item.date : "");
        var rm = document.createElement("button");
        rm.type = "button";
        rm.className = "bookmark-btn is-saved";
        rm.setAttribute("data-bookmark-slug", item.slug);
        rm.setAttribute("data-bookmark-title", item.title || item.slug);
        rm.setAttribute("data-bookmark-shelf", item.shelf || "");
        rm.setAttribute("data-bookmark-date", item.date || "");
        rm.setAttribute("aria-pressed", "true");
        rm.textContent = "Saved ✓";
        top.appendChild(k);
        top.appendChild(rm);
        var link = document.createElement("a");
        link.className = "topic-hit-link";
        link.href = "/topics/" + encodeURIComponent(item.slug);
        var h3 = document.createElement("h3");
        h3.className = "entry-title";
        h3.textContent = item.title || item.slug;
        link.appendChild(h3);
        art.appendChild(top);
        art.appendChild(link);
        guestList.appendChild(art);
      });
    }

    function apiHeaders() {
      var headers = { "Content-Type": "application/json", "Accept": "application/json" };
      var csrf = window.hubCsrf && window.hubCsrf();
      if (csrf) headers[csrf.header] = csrf.token;
      return headers;
    }

    if (signedIn) {
      var localItems = readLocal();
      if (localItems.length > 0) {
        // Merge any guest bookmarks into the signed-in account
        fetch("/api/bookmarks", {
          method: "POST",
          credentials: "same-origin",
          headers: apiHeaders(),
          body: JSON.stringify({ slugs: localItems.map(function (x) { return x.slug; }) })
        }).then(function (r) { return r.ok ? r.json() : null; })
          .then(function (data) {
            if (data && Array.isArray(data.slugs)) {
              savedSlugs = new Set(data.slugs);
              writeLocal([]);
              updateUI();
            }
          }).catch(function () {});
      } else {
        fetch("/api/bookmarks", { credentials: "same-origin", headers: { "Accept": "application/json" } })
          .then(function (r) { return r.ok ? r.json() : null; })
          .then(function (data) {
            if (data && Array.isArray(data.slugs)) {
              savedSlugs = new Set(data.slugs);
              updateUI();
            }
          }).catch(function () {});
      }
    } else {
      updateUI();
    }

    if (clearBtn && !signedIn) {
      clearBtn.addEventListener("click", function () {
        writeLocal([]);
        savedSlugs = new Set();
        updateUI();
      });
    }

    document.addEventListener("click", function (e) {
      var btn = e.target.closest && e.target.closest(".bookmark-btn[data-bookmark-slug]");
      if (!btn) return;
      var slug = btn.getAttribute("data-bookmark-slug");
      var title = btn.getAttribute("data-bookmark-title") || slug;
      var shelf = btn.getAttribute("data-bookmark-shelf") || "";
      var date = btn.getAttribute("data-bookmark-date") || "";
      var removing = savedSlugs.has(slug);

      if (signedIn) {
        var req = removing
          ? fetch("/api/bookmarks/" + encodeURIComponent(slug), { method: "DELETE", credentials: "same-origin", headers: apiHeaders() })
          : fetch("/api/bookmarks", { method: "POST", credentials: "same-origin", headers: apiHeaders(), body: JSON.stringify({ slug: slug }) });
        req.then(function (r) { return r.ok ? r.json() : null; })
          .then(function (data) {
            if (data && Array.isArray(data.slugs)) {
              savedSlugs = new Set(data.slugs);
              if (removing) {
                var card = document.querySelector('[data-rl-card="' + CSS.escape(slug) + '"]');
                if (card) card.remove();
                if (countEl) countEl.textContent = savedSlugs.size + " saved";
                if (emptyEl && savedSlugs.size === 0) emptyEl.hidden = false;
              }
              updateUI();
            }
          }).catch(function () {});
      } else {
        var list = readLocal();
        if (removing) {
          list = list.filter(function (x) { return x.slug !== slug; });
          savedSlugs.delete(slug);
        } else {
          list.unshift({ slug: slug, title: title, shelf: shelf, date: date });
          savedSlugs.add(slug);
        }
        writeLocal(list);
        updateUI();
      }
    });
  })();
})();

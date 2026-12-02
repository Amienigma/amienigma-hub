// Direct messages: live over STOMP/WebSocket, with a polling fallback that only runs while the tab is visible.
// While the socket is up a slow safety-net poll still runs: on serverless hosts the sender's request can land on a
// different instance than the one holding the recipient's socket, so a push can't be guaranteed.
(function () {
  "use strict";
  var root = document.getElementById("dm");
  if (!root) return;
  var convId = +root.getAttribute("data-conversation");
  var list = document.getElementById("msgs"), live = document.getElementById("live");
  var form = document.getElementById("composer"), errBox = document.getElementById("dm-error");
  var csrf = window.hubCsrf ? window.hubCsrf() : null;
  var lastId = 0, client = null, connected = false, pollTimer = 0, slowTimer = 0;

  function seen(id) { return !!list.querySelector('[data-id="' + id + '"]'); }
  list.querySelectorAll("[data-id]").forEach(function (el) { lastId = Math.max(lastId, +el.getAttribute("data-id")); });

  function fmt(iso) {
    try { return new Date(iso).toLocaleString([], { month: "short", day: "numeric", hour: "numeric", minute: "2-digit" }); }
    catch (e) { return iso; }
  }

  function append(m) {
    if (m.conversationId !== convId || seen(m.id)) return;
    var empty = document.getElementById("empty");
    if (empty) empty.remove();
    var div = document.createElement("div");
    div.className = "msg" + (m.mine ? " mine" : "");
    div.setAttribute("data-id", m.id);
    var span = document.createElement("span");
    span.textContent = m.body;               // always text, never HTML
    var t = document.createElement("time");
    t.dateTime = m.createdAt; t.textContent = fmt(m.createdAt);
    div.appendChild(span); div.appendChild(t);
    list.appendChild(div);
    lastId = Math.max(lastId, m.id);
    list.scrollTop = list.scrollHeight;
  }

  function setLive(text, on) { live.textContent = text; live.classList.toggle("on", !!on); }

  function setBadge(n) {
    var b = document.getElementById("unread-badge");
    if (!b) return;
    b.textContent = n; b.hidden = !n;
  }

  // ---- polling fallback ----
  function poll(force) {
    if (document.hidden || (connected && !force)) return;
    fetch("/api/messages/" + convId + "?after=" + lastId, { credentials: "same-origin", headers: { Accept: "application/json" } })
      .then(function (r) { return r.ok ? r.json() : []; })
      .then(function (ms) { ms.forEach(append); })
      .catch(function () {});
  }
  function startPolling() {
    if (pollTimer) return;
    setLive("polling", false);
    pollTimer = setInterval(poll, 4000);
  }
  function stopPolling() { clearInterval(pollTimer); pollTimer = 0; }
  function startSafetyNet() { if (!slowTimer) slowTimer = setInterval(function () { poll(true); }, 15000); }
  function stopSafetyNet() { clearInterval(slowTimer); slowTimer = 0; }
  document.addEventListener("visibilitychange", function () { if (!document.hidden && !connected) poll(); });

  // ---- WebSocket ----
  function connect() {
    if (!window.StompJs || !csrf) { startPolling(); return; }
    var proto = location.protocol === "https:" ? "wss://" : "ws://";
    var headers = {}; headers[csrf.header] = csrf.token;
    client = new StompJs.Client({
      brokerURL: proto + location.host + "/ws",
      connectHeaders: headers,
      reconnectDelay: 5000,
      heartbeatIncoming: 20000,
      heartbeatOutgoing: 20000
    });
    client.onConnect = function () {
      connected = true; stopPolling(); startSafetyNet(); setLive("live", true);
      client.subscribe("/user/queue/dm", function (frame) {
        var m = JSON.parse(frame.body);
        if (m.conversationId === convId) {
          append(m);
          if (!m.mine) fetch("/api/messages/" + convId + "?after=" + (m.id - 1), { credentials: "same-origin" }); // marks read
        }
      });
      client.subscribe("/user/queue/unread", function (frame) {
        try { setBadge(JSON.parse(frame.body).unread); } catch (e) {}
      });
      poll(true); // catch anything sent while connecting
    };
    var down = function () { connected = false; stopSafetyNet(); startPolling(); };
    client.onWebSocketClose = down;
    client.onStompError = down;
    client.activate();
    setTimeout(function () { if (!connected) startPolling(); }, 4000);
  }

  // ---- sending ----
  if (form) {
    var ta = form.querySelector("textarea");
    ta.addEventListener("keydown", function (e) {
      if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); form.requestSubmit(); }
    });
    form.addEventListener("submit", function (e) {
      e.preventDefault();
      var body = ta.value.trim();
      if (!body) return;
      var headers = { "Content-Type": "application/json", Accept: "application/json" };
      if (csrf) headers[csrf.header] = csrf.token;
      var btn = form.querySelector("button"); btn.disabled = true; errBox.textContent = "";
      fetch("/api/messages/" + convId, { method: "POST", credentials: "same-origin", headers: headers, body: JSON.stringify({ body: body }) })
        .then(function (r) { return r.json().then(function (j) { return { ok: r.ok, j: j }; }); })
        .then(function (res) {
          if (!res.ok) throw new Error(res.j && res.j.error ? res.j.error : "Couldn't send.");
          append(res.j); ta.value = "";
        })
        .catch(function (err) { errBox.textContent = err.message; })
        .finally(function () { btn.disabled = false; ta.focus(); });
    });
  }

  list.scrollTop = list.scrollHeight;
  connect();
})();

// Amienigma Hub service worker. Deliberately minimal: never caches pages (they can be personal / signed-in);
// only shows a small offline page when a navigation fails, and caches static assets it already fetched.
const CACHE = 'hub-v1';
const OFFLINE = '/offline.html';
self.addEventListener('install', (e) => { self.skipWaiting(); e.waitUntil(caches.open(CACHE).then((c) => c.addAll([OFFLINE, '/icons/icon-192-v3.png']))); });
self.addEventListener('activate', (e) => { e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;
  if (req.mode === 'navigate') { e.respondWith(fetch(req).catch(() => caches.match(OFFLINE))); return; }
  if (/^\/(css|js|fonts|icons|vendor)\//.test(url.pathname)) {
    // Network first so updates show up right away; the cached copy is only used when offline.
    e.respondWith(fetch(req).then((res) => { if (res.ok) { const c2 = res.clone(); caches.open(CACHE).then((c) => c.put(req, c2)); } return res; }).catch(() => caches.match(req)));
  }
});

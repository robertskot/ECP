const CACHE_NAME = 'ewidencja-czasu-pracy-v1-8-1-mp-offline';
const ASSETS = [
  './',
  './index.html',
  './jednozmianowa.html',
  './dwuzmianowa.html',
  './trzyzmianowa.html',
  './android-file-helper.js',
  './manifest.json',
  './icon-192.png',
  './icon-512.png',
  './logo-ecp.png',
  './vendor/tailwindcss.js',
  './vendor/xlsx.bundle.js',
  './vendor/html2pdf.bundle.min.js',
  './vendor/jspdf.umd.min.js'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) =>
      Promise.allSettled(ASSETS.map((url) => cache.add(url)))
    )
  );
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    )
  );
  self.clients.claim();
});

self.addEventListener('fetch', (event) => {
  event.respondWith(
    caches.match(event.request).then((cached) => {
      if (cached) return cached;
      return fetch(event.request)
        .then((networkRes) => {
          if (networkRes && networkRes.ok && event.request.method === 'GET') {
            const copy = networkRes.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(event.request, copy));
          }
          return networkRes;
        })
        .catch(() => {
          if (event.request.mode === 'navigate') {
            return caches.match(event.request).then((m) => m || caches.match('./index.html'));
          }
          return new Response('', { status: 504, statusText: 'Offline' });
        });
    })
  );
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    self.skipWaiting();
  }
});

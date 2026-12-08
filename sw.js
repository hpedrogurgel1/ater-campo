const CACHE = 'ater-campo-v15';
const FILES = ['./', './index.html', './manifest.json', './jszip.min.js', './icon-192.png', './icon-512.png'];
const ESPERA_REDE = 3000; // com sinal fraco, depois de 3 s usa a cópia guardada

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(
    caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

// Rede primeiro (pega atualizações quando tem internet), mas sem ficar preso em sinal fraco:
// se a rede não responder em 3 s e houver cópia guardada, abre a cópia; a resposta da rede ainda atualiza o cache.
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== self.location.origin) return;
  e.respondWith((async () => {
    const cache = await caches.open(CACHE);
    // cache:'no-cache' = sempre confere com o servidor (o GitHub manda guardar por 10 min e a versão nova demorava a chegar)
    const rede = fetch(e.request.url, {cache:'no-cache', credentials:'same-origin'}).then(r => {
      if (r.ok) cache.put(e.request, r.clone()).catch(() => {});
      return r;
    });
    const guardada = await cache.match(e.request, { ignoreSearch: true });
    if (!guardada) return rede;
    rede.catch(() => {});
    const limite = new Promise(res => setTimeout(() => res(guardada), ESPERA_REDE));
    return Promise.race([rede.catch(() => guardada), limite]);
  })());
});

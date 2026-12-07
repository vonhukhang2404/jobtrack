/*
 * JobTrack の Service Worker（スマホのホーム画面に追加したときに使う）
 *  - 画面（HTML）はいつもネットから取る：個人のデータなので端末に保存しない
 *  - ネットにつながらないときだけ、オフライン用のページを出す
 *  - CSS・JS・アイコンもネットを優先し、つながらないときだけ保存した分を使う（オフライン画面の見た目用）
 */
const VERSION = 'jt-v1';
const OFFLINE = '/offline.html';
const STATIC = ['/css/jobtrack.css', '/js/theme.js', '/js/theme-init.js', '/favicon.svg',
    '/icons/icon-192.png', OFFLINE];

self.addEventListener('install', (event) => {
    event.waitUntil(caches.open(VERSION).then((cache) => cache.addAll(STATIC)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (event) => {
    event.waitUntil(caches.keys()
        .then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k))))
        .then(() => self.clients.claim()));
});

self.addEventListener('fetch', (event) => {
    const req = event.request;
    const url = new URL(req.url);
    if (req.method !== 'GET' || url.origin !== self.location.origin) {
        return; // 送信（POST）や CDN はブラウザにまかせる
    }
    if (req.mode === 'navigate') {
        event.respondWith(fetch(req).catch(() => caches.match(OFFLINE)));
        return;
    }
    if (STATIC.includes(url.pathname)) {
        // ネットを優先（デプロイ後すぐ新しい見た目になる）。つながらないときだけ保存した分を使う
        event.respondWith(fetch(req).then((res) => {
            if (res.ok) {
                const copy = res.clone();
                caches.open(VERSION).then((cache) => cache.put(req, copy));
            }
            return res;
        }).catch(() => caches.match(req)));
    }
});

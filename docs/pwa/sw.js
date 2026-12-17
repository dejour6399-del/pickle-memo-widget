/* MY TODO PWA — 캐시 우선(cache-first) 서비스워커 */
var CACHE = 'mytodo-pwa-v4';
var GIFS = [
  'gif_1103_confetti', 'gif_1140_warning_triangle', 'gif_12_layers', 'gif_120_folder', 'gif_146_cart',
  'gif_153_bar_chart_vertical_grow', 'gif_18_location_pin', 'gif_188_microphone', 'gif_19_magnifier', 'gif_237_star',
  'gif_261_emoji_smile', 'gif_27_globe', 'gif_2815_ghost', 'gif_3090_mail_open_document', 'gif_35_pencil',
  'gif_364_calendar_dots', 'gif_367_info_circle', 'gif_392_credit_card_back', 'gif_400_bookmark', 'gif_4014_calculator_simple',
  'gif_4073_email', 'gif_409_wrench', 'gif_4092_book', 'gif_4094_arrow_trending_up', 'gif_4489_check_circle_empty',
  'gif_4490_check_box_empty', 'gif_45_clock', 'gif_4566_house_medical', 'gif_478_desktop', 'gif_54_image_mountain',
  'gif_56_file_text', 'gif_61_camera', 'gif_63_home', 'gif_64_wifi', 'gif_94_lock'
];
var ASSETS = [
  './',
  './index.html',
  './manifest.webmanifest',
  './icon-180.png',
  './icon-192.png',
  './icon-512.png'
].concat(GIFS.map(function (g) { return './gifs/' + g + '.gif'; }));

self.addEventListener('install', function (event) {
  event.waitUntil(
    caches.open(CACHE).then(function (cache) {
      return cache.addAll(ASSETS.map(function (url) {
        return new Request(url, { cache: 'reload' });
      }));
    }).then(function () {
      return self.skipWaiting();
    })
  );
});

self.addEventListener('activate', function (event) {
  event.waitUntil(
    caches.keys().then(function (keys) {
      return Promise.all(keys.filter(function (k) { return k !== CACHE; }).map(function (k) {
        return caches.delete(k);
      }));
    }).then(function () {
      return self.clients.claim();
    })
  );
});

self.addEventListener('fetch', function (event) {
  var req = event.request;
  if (req.method !== 'GET') return;

  var url;
  try { url = new URL(req.url); } catch (e) { return; }
  if (url.origin !== self.location.origin) return;

  event.respondWith(
    caches.match(req, { ignoreSearch: true }).then(function (cached) {
      if (cached) return cached;
      return fetch(req).then(function (res) {
        if (res && res.ok && res.type === 'basic') {
          var copy = res.clone();
          caches.open(CACHE).then(function (cache) { cache.put(req, copy); });
        }
        return res;
      }).catch(function () {
        if (req.mode === 'navigate') return caches.match('./index.html');
        return new Response('', { status: 504, statusText: 'Offline' });
      });
    })
  );
});

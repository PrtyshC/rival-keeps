/* Canvas scenery: the title panorama, the opening face-off and the panning world behind the page.
   Main thread only. Everything is drawGlobalComposite work (no pixel reads), so it runs from file://. */
'use strict';
const STILL = matchMedia('(prefers-reduced-motion: reduce)').matches;
const isDeck = () => document.documentElement.classList.contains('deck');

const load = name => new Promise(ok => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = 'img/' + name + '.webp'; });
async function loadAll(names) { const out = {}; await Promise.all(names.map(async n => out[n] = await load(n))); return out; }
function buf(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; const g = c.getContext('2d'); g.imageSmoothingEnabled = false; return [c, g]; }
function layer(id, w, h) { const c = document.getElementById(id); c.width = w; c.height = h; const g = c.getContext('2d'); g.imageSmoothingEnabled = false; return g; }
// darken toward night without reading pixels
function tint(img, color) { const [c, g] = buf(img.width, img.height); g.drawImage(img, 0, 0); g.globalCompositeOperation = 'source-atop'; g.fillStyle = color; g.fillRect(0, 0, c.width, c.height); return c; }
// night sprite with a one-pixel rim of firelight on the side facing the light (dx = -1 or 1)
function lit(img, rim, dx, night = 'rgba(9,13,32,.5)') {
  const [c, g] = buf(img.width, img.height), [solid, sg] = buf(img.width, img.height);
  // squaring the alpha a few times drops the soft ground shadow, so only the body gets a rim
  sg.drawImage(img, 0, 0); sg.globalCompositeOperation = 'destination-in'; for (let i = 0; i < 4; i++) sg.drawImage(img, 0, 0);
  const edge = tint(solid, rim);
  g.drawImage(edge, dx, 0); g.drawImage(edge, 0, -1); g.drawImage(tint(img, night), 0, 0); return c;
}
// square-celled sheet: (x,y) is the point between the feet
function frame(g, sheet, t, x, y, { flip = false, feet = .713, fps = 10 } = {}) {
  const s = sheet.height, n = sheet.width / s, i = Math.floor(t * fps) % n;
  g.save(); g.translate(Math.round(x), Math.round(y)); if (flip) g.scale(-1, 1); g.drawImage(sheet, i * s, 0, s, s, -s / 2, -Math.round(s * feet), s, s); g.restore();
}
function glow(g, x, y, r, rgb, a) {
  const k = g.createRadialGradient(x, y, 0, x, y, r); k.addColorStop(0, `rgba(${rgb},${a})`); k.addColorStop(1, `rgba(${rgb},0)`);
  g.globalCompositeOperation = 'lighter'; g.fillStyle = k; g.fillRect(x - r, y - r, r * 2, r * 2); g.globalCompositeOperation = 'source-over';
}
// stacked flickering pixel columns; (x,y) is the base, h the height in canvas pixels
function flame(g, x, y, h, t, i = 0) {
  const u = Math.max(1, Math.round(h / 12));
  [['#ef5350', 1, 1], ['#f28c38', .74, .68], ['#f2c14e', .5, .4], ['#fff3c4', .26, .18]].forEach(([c, tall, wide]) => {
    g.fillStyle = c;
    const half = Math.max(1, Math.round(h * wide * .34 / u));
    for (let k = -half; k <= half; k++) {
      const f = 1 - Math.abs(k) / (half + 1), n = Math.round(h * tall * f * (.72 + .28 * Math.sin(t * 11 + k * 2.3 + i * 5 + tall * 9)) / u);
      g.fillRect(x + k * u, y - n * u, u, n * u);
    }
  });
}
function rng(seed) { return () => (seed = (seed * 16807) % 2147483647) / 2147483647; }
function sky(g, w, h, top, bottom, stars, seed = 3) {
  const k = g.createLinearGradient(0, 0, 0, h); k.addColorStop(0, top); k.addColorStop(1, bottom); g.fillStyle = k; g.fillRect(0, 0, w, h);
  const r = rng(seed);
  for (let i = 0; i < stars; i++) { g.fillStyle = `rgba(233,237,243,${.15 + r() * .65})`; const s = r() < .07 ? 2 : 1; g.fillRect(r() * w | 0, r() * h * .8 | 0, s, s); }
}
// stepped pixel mountain ridge
function ridge(g, w, base, amp, color, seed, step = 4) {
  const r = rng(seed); let y = base - amp * r(), v = 0; g.fillStyle = color;
  for (let x = 0; x < w; x += step) {
    v = Math.max(-3, Math.min(3, v + (r() - .5) * 2.4)); y += v; if (y < base - amp) v = 1.5; if (y > base) v = -1.5;
    g.fillRect(x, Math.round(y / 2) * 2, step, 2000);
  }
}
function embers(n, w, h, seed) {
  const r = rng(seed), a = Array.from({ length: n }, () => ({ x: r() * w, y: r() * h, v: 6 + r() * 22, p: r() * 7, s: r() < .2 ? 2 : 1 }));
  return (g, t) => { for (const e of a) { const y = ((e.y - t * e.v) % h + h) % h; g.fillStyle = `rgba(242,${150 + e.s * 30},78,${.2 + .8 * y / h})`; g.fillRect(Math.round(e.x + Math.sin(t + e.p) * 6), y | 0, e.s, e.s); } };
}
// is this element worth redrawing: the active slide in deck mode, or near the viewport when scrolling
function shown(el) {
  const slide = el.closest('.slide');
  if (isDeck()) return slide.classList.contains('active');
  const r = slide.getBoundingClientRect(); return r.bottom > 0 && r.top < innerHeight;
}
// one 30fps loop for a drawing; reduced motion gets a single still frame
function run(el, draw) {
  if (STILL) { draw(3); return; }
  let last = 0;
  requestAnimationFrame(function f(now) {
    if (now - last > 32 && !document.hidden && shown(el)) { last = now; draw(now / 1000); }
    requestAnimationFrame(f);
  });
}

const BLUE = '#5ab9fc', RED = '#ef5350', GOLD = '#f2c14e';

function panorama(a) {
  const W = 960, H = 540, far = layer('far', W, H), mid = layer('mid', W, H), near = layer('near', W, H);
  const s = {
    bc: lit(a['castle-blue'], GOLD, 1, 'rgba(9,13,32,.3)'), rc: lit(a['castle-red'], GOLD, -1, 'rgba(9,13,32,.3)'),
    bt: lit(a['tower-blue'], BLUE, 1), rt: lit(a['tower-red'], RED, -1),
    bw: lit(a['run-blue'], BLUE, 1, 'rgba(9,13,32,.25)'), rw: lit(a['run-red'], RED, 1, 'rgba(9,13,32,.25)'),
    ba: lit(a['shoot-blue'], BLUE, 1, 'rgba(9,13,32,.3)'), ra: lit(a['shoot-red'], RED, 1, 'rgba(9,13,32,.3)'),
    bp: lit(a['pawn-blue'], BLUE, 1), rp: lit(a['pawn-red'], RED, 1),
    tree: tint(a.tree, 'rgba(8,12,24,.82)'), rock: tint(a.rock, 'rgba(9,13,32,.6)'),
    cloud: tint(a.cloud1, 'rgba(23,32,58,.86)'), cloud2: tint(a.cloud2, 'rgba(23,32,58,.86)')
  };
  const spark = embers(70, W, H, 11), FLOOR = 458;
  let mx = 0, sx = 0;
  addEventListener('pointermove', e => mx = e.clientX / innerWidth - .5);
  run(document.getElementById('far'), t => {
    sx += (mx - sx) * .06;
    sky(far, W, H, '#070910', '#27304f', 260);
    glow(far, 862, 62, 130, '233,237,243', .12); far.fillStyle = '#e9edf3'; far.beginPath(); far.arc(862, 62, 22, 0, 7); far.fill(); far.fillStyle = '#0d1120'; far.beginPath(); far.arc(852, 56, 19, 0, 7); far.fill();
    [[s.cloud, 60, 130, 3], [s.cloud2, 520, 190, 5], [s.cloud, 780, 240, 2]].forEach(([c, x, y, v]) => far.drawImage(c, ((x + t * v + 576) % 1576 - 576) | 0, y));
    far.save(); far.translate(-20 - sx * 12, 0); ridge(far, 1060, 350, 90, '#1a2138', 5); ridge(far, 1060, 392, 62, '#131a2c', 9); far.restore();

    mid.clearRect(0, 0, W, H); mid.save(); mid.translate(-20 - sx * 28, 0);
    ridge(mid, 1060, 426, 26, '#101a22', 21);
    for (let i = 0; i < 9; i++) mid.drawImage(s.tree, (Math.floor(t * 6 + i) % 8) * 192, 0, 192, 256, 232 + i * 66 + (i % 3) * 14 - 48, 292 + (i % 3) * 8, 96, 128);
    mid.fillStyle = '#1d3029'; mid.fillRect(0, 424, 1060, 140); mid.fillStyle = '#35513a'; mid.fillRect(0, 424, 1060, 2);
    mid.fillStyle = '#2b2a25'; mid.fillRect(0, 444, 1060, 26);
    glow(mid, 180, 420, 200, '90,185,252', .16); glow(mid, 880, 420, 200, '239,83,80', .2);
    mid.drawImage(s.bc, 30, FLOOR - 236); mid.drawImage(s.rc, 690, FLOOR - 236);
    mid.drawImage(s.bt, 300, FLOOR - 262, 96, 192); mid.drawImage(s.rt, 646, FLOOR - 262, 96, 192);
    for (let i = 0; i < 6; i++) {
      const dir = i % 2 ? -1 : 1, u = (t * .45 + i / 6) % 1, x = dir > 0 ? 348 + u * 330 : 694 - u * 330, y = 292 - Math.sin(u * Math.PI) * 58 + u * 140;
      mid.save(); mid.translate(x, y); mid.scale(dir, 1); mid.rotate(Math.atan2(140 - Math.cos(u * Math.PI) * 182, 330)); mid.drawImage(a.arrow, -24, -24, 48, 48); mid.restore();
    }
    frame(mid, s.ba, t, 350, FLOOR - 14); frame(mid, s.ra, t + .4, 694, FLOOR - 14, { flip: true });
    [[0, s.bw], [1, s.bp], [2, s.bw]].forEach(([i, sp]) => frame(mid, sp, t + i * .2, 392 + ((t * 9 + i * 38) % 104), FLOOR + 8 - (i % 2) * 10));
    [[0, s.rw], [1, s.rp], [2, s.rw]].forEach(([i, sp]) => frame(mid, sp, t + i * .3, 650 - ((t * 9 + i * 38) % 104), FLOOR + 8 - (i % 2) * 10, { flip: true }));
    glow(mid, 522, 448, 70, '242,193,78', .3 + .1 * Math.sin(t * 9));
    [[522, 470, 96], [790, 306, 128], [920, 322, 96], [110, 462, 80], [952, 462, 128]].forEach(([x, y, d], i) => { glow(mid, x, y - d * .2, d, '242,150,60', .22); flame(mid, x, y - 4, d * .42, t, i); });
    mid.restore();

    near.clearRect(0, 0, W, H); near.save(); near.translate(-20 - sx * 60, 0);
    ridge(near, 1060, 522, 20, '#06080d', 33);
    [-30, 60, 900, 985].forEach((x, i) => near.drawImage(s.tree, (Math.floor(t * 6 + i * 2) % 8) * 192, 0, 192, 256, x - 72, 372 + (i % 2) * 26, 144, 192));
    near.drawImage(s.rock, 230, 498); near.drawImage(s.rock, 742, 492); near.restore();
    spark(near, t);
  });
}

// two keeps nose to nose, mirrored, one canvas per side
function faceoff(a) {
  const W = 640, H = 360;
  const side = (id, color, rgb, red) => {
    const k = red ? 'red' : 'blue', g = layer(id, W, H), dx = red ? -1 : 1;
    const c = lit(a['castle-' + k], color, dx, 'rgba(9,13,32,.22)'), sw = lit(a['idle-' + k], color, dx, 'rgba(9,13,32,.2)'),
      sl = lit(a['lancer-' + k], color, dx), sa = lit(a['archer-' + k], color, dx), spark = embers(36, W, H, red ? 91 : 17);
    return t => {
      sky(g, W, H, '#080a12', red ? '#4a1f2e' : '#163a5c', 90, red ? 8 : 4);
      const X = x => red ? W - x : x;
      g.save(); if (red) { g.translate(W, 0); g.scale(-1, 1); } ridge(g, W, 262, 70, red ? '#251420' : '#10243a', red ? 13 : 12); ridge(g, W, 292, 40, '#0e1320', 31); g.restore();
      glow(g, X(150), 230, 230, rgb, .24 + .03 * Math.sin(t * 3));
      const ground = y => { g.fillStyle = '#10151f'; g.fillRect(0, y, W, H); g.fillStyle = color; g.globalAlpha = .55; g.fillRect(0, y, W, 1); g.globalAlpha = 1; };
      ground(300);
      // blue keep sits low on the left, red keep high on the right, so each name has its own ground
      const base = red ? 238 : 338;
      if (red) ground(base - 8);
      g.drawImage(c, red ? W - 352 : 18, base - 244);
      [[96, base - 148], [262, base - 134]].forEach(([x, y], i) => { glow(g, X(x), y, 38, '242,150,60', .4); flame(g, X(x), y, 26, t, i); });
      const gy = red ? 244 : 346;
      frame(g, sa, t, X(red ? 96 : 90), gy - 8, { flip: red }); frame(g, sl, t, X(red ? 270 : 262), gy, { flip: red, feet: .62 }); frame(g, sw, t + .3, X(red ? 196 : 182), gy + 8, { flip: red });
      spark(g, t);
    };
  };
  const l = side('fl', BLUE, '90,185,252', false), r = side('fr', RED, '239,83,80', true);
  const el = document.getElementById('fl');
  l(3); r(3);
  run(el, t => { if (!el.closest('.scene').classList.contains('joined')) { l(t); r(t); } });
}

// the wide world behind the page: blue lands on the left, red lands on the right; site.js slides it
function world(a) {
  const c = document.getElementById('world');
  const paint = () => {
    const H = 360, W = Math.max(640, Math.round(H * innerWidth * 2 / innerHeight));
    const g = layer('world', W, H);
    sky(g, W, H, '#0a0d14', '#161d33', Math.round(W / 5), 41);
    ridge(g, W, 268, 80, '#141b2d', 71); ridge(g, W, 306, 44, '#101627', 29);
    glow(g, W * .1, 320, 220, '90,185,252', .13); glow(g, W * .5, 330, 150, '242,193,78', .1); glow(g, W * .9, 320, 220, '239,83,80', .15);
    const tree = tint(a.tree, 'rgba(8,12,24,.86)'), r = rng(5);
    for (let x = 0; x < W; x += 34) if (r() < .6) g.drawImage(tree, 0, 0, 192, 256, x, 276 + r() * 22, 48, 64);
    ridge(g, W, 340, 14, '#080b12', 13);
    g.drawImage(lit(a['castle-blue'], BLUE, 1, 'rgba(9,13,32,.66)'), W * .03, 132, 240, 192);
    g.drawImage(lit(a['castle-red'], RED, -1, 'rgba(9,13,32,.66)'), W * .97 - 240, 132, 240, 192);
  };
  paint(); c.classList.add('ready');
  let timer; addEventListener('resize', () => { clearTimeout(timer); timer = setTimeout(paint, 200); });
}

loadAll(['castle-blue', 'castle-red', 'tower-blue', 'tower-red', 'run-blue', 'run-red', 'shoot-blue', 'shoot-red', 'pawn-blue', 'pawn-red',
  'idle-blue', 'idle-red', 'lancer-blue', 'lancer-red', 'archer-blue', 'archer-red', 'arrow', 'tree', 'rock', 'cloud1', 'cloud2'])
  .then(a => {
    if (Object.values(a).includes(null)) return;
    panorama(a); faceoff(a); world(a);
  });

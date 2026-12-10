/* The signature moments: self-playing arrow typer, diagram packet, meteor strike, count-up.
   Main thread only. Each one asks shown() before it works, so hidden slides cost nothing. */
'use strict';

/* Arrow typer. Pay and row length use the same formulas and numbers as Economy.java and seed.sql. */
(() => {
  const box = document.getElementById('typer');
  const $ = id => document.getElementById(id);
  const rand = rng(1234), ARROWS = '↑↓←→';
  const rowLength = s => Math.min(3 + Math.floor(s / 2), 8);
  const pay = (len, s) => Math.round(5 * len * Math.min(1 + .2 * s, 3));
  let streak = 0, gold = 0, shownGold = 0, at = 0, next = 0, rows = 0;
  const deal = () => {
    at = 0;
    $('t-keys').innerHTML = Array.from({ length: rowLength(streak) }, () => `<kbd>${ARROWS[rand() * 4 | 0]}</kbd>`).join('');
    $('t-streak').textContent = streak;
    $('t-pay').textContent = pay(rowLength(streak), streak);
    const bar = $('t-bar'); bar.style.animation = 'none'; void bar.offsetWidth; bar.style.animation = '';
  };
  deal();
  if (STILL) return;
  setInterval(() => {
    if (!shown(box) || document.hidden) return;
    if (shownGold < gold) { shownGold = Math.min(gold, shownGold + Math.ceil((gold - shownGold) / 4)); $('t-gold').textContent = shownGold; }
    const now = performance.now();
    if (now < next) return;
    const keys = $('t-keys').children;
    if (at === keys.length) { next = now + 150; return deal(); }
    // every seventh row slips on the last key, to show that a wrong key resets the streak
    const slip = rows % 7 === 6 && at === keys.length - 1;
    keys[at].className = slip ? 'miss' : 'hit';
    at++;
    next = now + 210;
    if (at === keys.length) {
      rows++;
      if (slip) streak = 0; else { gold += pay(keys.length, streak); streak++; }
      $('t-streak').textContent = streak;
      next = now + 600;
      if (streak > 8) { streak = 0; gold = shownGold = 0; $('t-gold').textContent = 0; }
    }
  }, 40);
})();

/* Diagram: the purchase packet moves at a constant speed along its route; boxes explain themselves. */
(() => {
  const svg = document.querySelector('.diagram svg');
  const route = document.getElementById('route'), pkt = document.getElementById('pkt');
  const info = document.getElementById('info');
  const total = route.getTotalLength();
  const place = d => { const p = route.getPointAtLength(d); pkt.setAttribute('transform', `translate(${p.x} ${p.y})`); };
  let d = 0, last = 0;
  place(STILL ? total * .5 : 0);
  if (!STILL) requestAnimationFrame(function move(now) {
    if (shown(svg)) { d = (d + Math.min(50, now - last) * .42) % total; place(d); }
    last = now; requestAnimationFrame(move);
  });
  for (const node of svg.querySelectorAll('.node')) {
    const tell = () => {
      const { cls, file, about } = node.dataset;
      info.innerHTML = `<b>${cls}</b> <code>${file}</code> ${about}`;
    };
    node.addEventListener('pointerenter', tell); node.addEventListener('focus', tell); node.addEventListener('click', tell);
  }
})();

/* Meteor: falls on the download cards, flashes, throws embers, shakes them once. Cards never disappear. */
const meteor = (() => {
  const slide = document.getElementById('download'), cards = document.getElementById('landing');
  const canvas = document.createElement('canvas');
  canvas.className = 'meteor'; canvas.setAttribute('aria-hidden', 'true'); slide.prepend(canvas);
  let busy = false;
  return () => {
    if (STILL || busy) return;
    busy = true;
    // draw at quarter size, so the CSS upscale keeps the chunky pixels
    const w = Math.max(1, slide.offsetWidth / 4 | 0), h = Math.max(1, slide.offsetHeight / 4 | 0);
    canvas.width = w; canvas.height = h;
    const g = canvas.getContext('2d'), tx = w / 2, ty = (cards.offsetTop + 30) / 4, r = rng(77);
    const bits = Array.from({ length: 90 }, () => ({ a: Math.PI + r() * Math.PI, v: 20 + r() * 150, s: r() < .3 ? 2 : 1 }));
    const t0 = performance.now();
    let hit = false;
    requestAnimationFrame(function step(now) {
      const t = (now - t0) / 1000, u = Math.min(1, t / .9);
      g.clearRect(0, 0, w, h);
      if (u < 1) {
        const x = w * .95 + (tx - w * .95) * u * u, y = -20 + (ty + 20) * u * u;
        for (let i = 6; i >= 0; i--) glow(g, x + i * 7, y - i * 8, 22 - i * 2, '255,122,47', .5 - i * .05);
        flame(g, x, y + 6, 22, t); g.fillStyle = '#2b1a14'; g.fillRect(x - 4, y - 3, 9, 8); g.fillStyle = '#ff7a2f'; g.fillRect(x - 2, y - 1, 4, 4);
      } else {
        if (!hit) { hit = true; cards.classList.add('struck'); }
        const k = t - .9;
        glow(g, tx, ty, 60 + k * 200, '255,160,60', Math.max(0, .75 - k));
        for (const b of bits) {
          g.fillStyle = k < .4 ? '#fff3c4' : '#ff7a2f'; g.globalAlpha = Math.max(0, 1 - k / 1.4);
          g.fillRect(tx + Math.cos(b.a) * b.v * k | 0, ty + Math.sin(b.a) * b.v * k + 90 * k * k | 0, b.s, b.s);
        }
        g.globalAlpha = 1;
      }
      if (t < 2.4) return requestAnimationFrame(step);
      g.clearRect(0, 0, w, h); cards.classList.remove('struck'); busy = false;
    });
  };
})();

/* The test count rolls up in whole steps. The real number is already in the HTML. */
const countUp = el => {
  const end = +el.dataset.count;
  if (STILL) return;
  let n = 0;
  const id = setInterval(() => { n = Math.min(end, n + 14); el.textContent = n; if (n === end) clearInterval(id); }, 40);
};

/* Architecture maps: number the parts for the staggered entrance, and light a block with its links and neighbours. */
(() => {
  const seen = new IntersectionObserver(list => {
    for (const e of list) if (e.isIntersecting) { e.target.classList.add('seen'); seen.unobserve(e.target); }
  });
  for (const slide of document.querySelectorAll('.slide.arch')) {
    const parts = [...slide.querySelectorAll('.map [data-n], .map [data-e]')];
    parts.forEach((el, i) => el.style.setProperty('--i', i));
    seen.observe(slide.querySelector('.map'));
    const light = block => {
      const links = parts.filter(el => el.dataset.e?.split(' ').includes(block?.dataset.n));
      const names = new Set(links.flatMap(el => el.dataset.e.split(' ')).concat(block?.dataset.n));
      for (const el of parts) el.classList.toggle('lit', links.includes(el) || names.has(el.dataset.n));
      slide.classList.toggle('tracing', !!block);
    };
    for (const block of parts.filter(el => el.dataset.n)) {
      block.tabIndex = 0;
      block.addEventListener('pointerenter', () => light(block)); block.addEventListener('focus', () => light(block));
      block.addEventListener('pointerleave', () => light()); block.addEventListener('blur', () => light());
    }
  }
})();

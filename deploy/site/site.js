/* Page and presenter controller: deck scaling, steps, keys, timer, deep-dive dialog, hash restore.
   Main thread only. Without this file the page is still a complete scrolling site. */
'use strict';
(() => {
  const root = document.documentElement, main = document.getElementById('deck');
  const slides = [...main.querySelectorAll('.slide')];
  const march = document.querySelector('.march'), hud = document.querySelector('.hud');
  const dive = document.getElementById('dive'), diveBody = document.getElementById('dive-body');
  const scene = document.querySelector('.scene'), face = scene.querySelector('.faceoff');
  const $ = id => document.getElementById(id);
  const TALK = 440; // planned length in seconds
  const clock = s => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
  const seconds = el => el.dataset.time.split(':').reduce((m, s) => m * 60 + +s, 0);
  let cur = 0, step = 0, started = 0, banked = 0, joinTimer = 0, moveTimer = 0;

  root.classList.add('js');
  for (const link of document.querySelectorAll('[data-repo]')) link.hidden = !link.getAttribute('href');

  /* ---- shared by both modes ---- */
  function progress(p) {
    root.style.setProperty('--p', p.toFixed(4));
    march.classList.add('walk'); clearTimeout(moveTimer);
    moveTimer = setTimeout(() => march.classList.remove('walk'), 900);
  }
  function openFaceoff() {
    clearTimeout(joinTimer);
    scene.classList.remove('joined');
    face.classList.remove('play'); void face.offsetWidth; face.classList.add('play');
  }
  function join() { clearTimeout(joinTimer); scene.classList.add('joined'); }
  function entered(slide) {
    if (slide.id === 'download') meteor();
    const num = slide.querySelector('[data-count]');
    if (num) countUp(num);
  }

  /* ---- deck mode ---- */
  function fit() {
    if (!isDeck()) return;
    const s = Math.min(innerWidth / 1920, innerHeight / 1080);
    main.style.transform = `translate(${(innerWidth - 1920 * s) / 2}px,${(innerHeight - 1080 * s) / 2}px) scale(${s})`;
  }
  const steps = i => +slides[i].dataset.steps;

  function show(i, st) {
    i = Math.max(0, Math.min(slides.length - 1, i));
    const changed = i !== cur || !slides[i].classList.contains('active');
    cur = i;
    step = Math.max(0, Math.min(steps(i), st));
    slides.forEach((s, k) => { s.classList.toggle('active', k === i); s.inert = k !== i; });
    for (const el of slides[i].querySelectorAll('[data-step]')) el.classList.toggle('on', +el.dataset.step <= step);
    if (i === 0) { if (step) join(); else openFaceoff(); }
    if (changed) { slides[i].scrollTop = 0; entered(slides[i]); }
    progress(i / (slides.length - 1));
    $('hud-count').textContent = `${i + 1} / ${slides.length}`;
    try { history.replaceState(null, '', `?deck#${slides[i].id}${step ? '.' + step : ''}`); } catch { /* some file:// setups refuse */ }
    tickTimer();
  }
  function next() {
    // the talk timer starts with the first move off the face-off, unless already running
    if (cur === 0 && step === 0 && !started && !banked) started = Date.now();
    if (step < steps(cur)) show(cur, step + 1);
    else if (cur < slides.length - 1) show(cur + 1, 0);
  }
  function prev() {
    if (step > 0) show(cur, step - 1);
    else if (cur > 0) show(cur - 1, steps(cur - 1));
  }

  function fromHash() {
    const [id, st] = location.hash.slice(1).split('.');
    const i = slides.findIndex(s => s.id === id);
    return i < 0 ? null : [i, +st || 0];
  }
  const inView = () => Math.max(0, slides.findLastIndex(s => s.getBoundingClientRect().top < innerHeight / 2));

  function enter(at) {
    const [i, st] = at || [inView(), 0];
    root.classList.add('deck');
    main.append(march, hud);
    scrollTo(0, 0);
    fit();
    cur = -1;
    show(i, st);
  }
  function exit() {
    closeDive();
    root.classList.remove('deck');
    document.body.append(march, hud);
    main.style.transform = '';
    slides.forEach(s => { s.classList.remove('active'); s.inert = false; });
    join();
    try { history.replaceState(null, '', location.pathname + '#' + slides[cur].id); } catch { /* as above */ }
    slides[cur].scrollIntoView();
    scrolled();
  }

  /* ---- deep dives: one copy of the text, borrowed by the dialog ---- */
  let lent = null;
  function openDive() {
    const details = slides[cur].querySelector('.deep');
    if (!details || dive.open) return;
    lent = details;
    $('dive-h').textContent = details.querySelector('summary').textContent.replace('Deep dive: ', '');
    diveBody.append(details.querySelector('.deep-body'));
    dive.showModal();
    diveBody.scrollTop = 0; diveBody.focus();
  }
  function giveBack() {
    if (lent) { lent.append(diveBody.firstElementChild); lent = null; }
  }
  function closeDive() { if (dive.open) dive.close(); giveBack(); }
  dive.addEventListener('close', giveBack);
  $('dive-close').addEventListener('click', closeDive);

  /* ---- timer ---- */
  const elapsed = () => (banked + (started ? Date.now() - started : 0)) / 1000;
  function tickTimer() {
    const t = elapsed(), from = seconds(slides[Math.max(0, cur)]), to = slides[cur + 1] ? seconds(slides[cur + 1]) : TALK;
    $('hud-time').textContent = `${clock(t)} / ${clock(TALK)}${started ? '' : ' paused'}`;
    $('hud-target').textContent = `slide ${clock(from)} to ${clock(to)}`;
    hud.classList.toggle('late', t > to);
    hud.classList.toggle('over', t > TALK);
  }
  function toggleTimer() {
    if (started) { banked += Date.now() - started; started = 0; } else started = Date.now();
    tickTimer();
  }
  setInterval(() => { if (isDeck()) tickTimer(); }, 500);

  function fullscreen() {
    if (document.fullscreenElement) document.exitFullscreen();
    else root.requestFullscreen?.().catch(() => { });
  }

  const acts = {
    next, prev, timer: toggleTimer, full: fullscreen, exit,
    deep: openDive
  };
  hud.addEventListener('click', e => {
    const b = e.target.closest('button');
    if (b) { b.blur(); acts[b.dataset.act](); }
  });

  /* ---- keys. Capture phase, so a focused button can never swallow a clicker press. ---- */
  const FORWARD = ['ArrowRight', 'ArrowDown', 'PageDown', ' '], BACK = ['ArrowLeft', 'ArrowUp', 'PageUp', 'Backspace'];
  addEventListener('keydown', e => {
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const k = e.key.length === 1 ? e.key.toLowerCase() : e.key;
    if (!isDeck()) { if (k === 'p') enter(); return; }
    if (dive.open) {
      const dir = FORWARD.includes(k) ? 1 : BACK.includes(k) ? -1 : 0;
      if (dir) diveBody.scrollBy({ top: dir * diveBody.clientHeight * .8, behavior: STILL ? 'auto' : 'smooth' });
      else if (k === 'd' || k === 'Escape') closeDive();
      else if (k === 'f') fullscreen();
      else if (k === 't') toggleTimer();
      else return;
    } else if (FORWARD.includes(k) || (k === 'Enter' && !e.target.closest('a,button,video'))) next();
    else if (BACK.includes(k)) prev();
    else if (k === 'Home') show(0, 0);
    else if (k === 'End') show(slides.length - 1, 0);
    else if (k === 'f') fullscreen();
    else if (k === 't') toggleTimer();
    else if (k === 'r') { banked = 0; started = 0; tickTimer(); }
    else if (k === 'd') openDive();
    else if (k === 'p') exit();
    else if (k === 'm') { if (slides[cur].id === 'download') meteor(); }
    else if (k === 'b' || k === '.') root.classList.toggle('blank');
    else return;
    e.preventDefault();
  }, true);

  document.addEventListener('click', e => {
    const present = e.target.closest('[data-present]');
    if (present) { present.blur(); enter([0, 0]); return; }
    const link = e.target.closest('a[href^="#"]');
    if (link && isDeck()) {
      const i = slides.findIndex(s => '#' + s.id === link.getAttribute('href'));
      e.preventDefault(); link.blur();
      if (i >= 0) show(i, 0);
    }
  });
  addEventListener('hashchange', () => { const at = isDeck() && fromHash(); if (at) show(...at); });
  addEventListener('resize', fit);

  /* ---- backup demo video: only asked for when wanted, and removed if it is not there ---- */
  const video = $('demo-video'), play = $('play-backup');
  const noVideo = () => { video.hidden = true; play.hidden = true; video.previousElementSibling.hidden = false; };
  video.addEventListener('error', noVideo);
  play.addEventListener('click', () => {
    play.blur();
    video.hidden = false; video.previousElementSibling.hidden = true; play.hidden = true;
    video.play().catch(noVideo);
  });

  /* ---- visitor mode: scrolling drives the march and the world ---- */
  const seen = new Set();
  const watcher = new IntersectionObserver(list => {
    for (const e of list) if (e.isIntersecting && !isDeck() && !seen.has(e.target)) { seen.add(e.target); entered(e.target.closest('.slide')); }
  }, { threshold: .6 });
  watcher.observe($('landing')); watcher.observe(document.querySelector('[data-count]').parentElement);
  function scrolled() {
    if (isDeck()) return;
    const max = root.scrollHeight - innerHeight;
    progress(max > 0 ? Math.min(1, scrollY / max) : 0);
  }
  addEventListener('scroll', scrolled, { passive: true });

  if (new URLSearchParams(location.search).has('deck')) enter(fromHash() || [0, 0]);
  else {
    openFaceoff();
    if (STILL || location.hash) join(); else joinTimer = setTimeout(join, 2800);
    scrolled();
  }
})();

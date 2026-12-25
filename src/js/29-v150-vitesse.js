/* ===================================================================== v150 : la vitesse */
/* le silence qui clôt la dictée : le sien (1 s), plus long s'il raconte ou si la phrase reste en suspens */
function jvSilFin(texte, duree){
  const sil = +CFG.silence || 0, t = String(texte || "").trim();
  const mots = t.split(/\s+/).length, d = duree || 0;
  if (typeof JV_INACHEVE !== "undefined" && JV_INACHEVE.test(t)) return Math.max(sil, 2.3);   // phrase en suspens
  if (d > 15000 || mots > 40) return Math.max(sil, 2);   // v151 : un long récit
  return d > 7000 || mots > 18 ? Math.max(sil, 1.2) : sil;
}
/* les ordres au téléphone (appeler, ouvrir, lancer, minuteur, réveil) : le petit modèle suffit */
const V15_ORDRE = /^(?:(?:est ce que )?(?:tu peux|peux tu|pourrais tu) )?(?:(?:appelle|appeler)(?! moi)|(?:rappelle|rappeler) (?!moi|toi|nous)|(?:telephone|telephoner) a|ouvr(?:e|ir) (?!la discussion|la conversation)|(?:lancer?|demarrer?) (?:l appli|l application|waze|spotify|apple music|youtube|maps|google maps|le gps|la navigation|un minuteur|le minuteur|un chrono)|(?:mets|mettre|regler?|programmer?|lancer?) (?:moi )?un (?:minuteur|reveil|chrono)|reveill(?:e|er) moi|(?:couper?|changer?|decaler?|supprimer?|annuler?|desactiver?) (?:le|mon|les|mes) reveils?|guid(?:e|er) moi|emmen(?:e|er) moi)\b/;
["telephone", "chercher_contact", "regler_reveil", "couper_reveil", "lancer_minuteur"].forEach(o => { if (!JV_OUTILS_HAIKU.includes(o)) JV_OUTILS_HAIKU.push(o); });
{ const f = jvAiguillage; jvAiguillage = async function(text, opt){
    const R = await f.apply(this, arguments);
    try {
      const n = jvNorm34(text).replace(/^(?:(?:dis|ok) )?(?:nestor|jarvis) /, "");
      if (R && R.ag === "majordome" && CFG.jvAiguille !== false && ["local", "petit modèle", "repli"].includes(R.pq) && V15_ORDRE.test(n) && n.split(" ").length <= 14 && !/\b(?:penses|avis|crois|conseilles|pourquoi)\b/.test(n) && !jvTriLocal(text).sig.some(x => x === "conseil" || x === "émotion")) {
        JV_ROUTE = jvAgent("secretaire", "ordre", R.tri); JV_ROUTE_DER = { ag: "secretaire", at: Date.now() }; return JV_ROUTE; }
    } catch (e) {}
    return R;
  }; }

/* ---------- v152 : colis fusionnés, chauffage toujours par Netatmo ---------- */
const V16_CHAUD = /\b(?:chauffage|thermostat|radiateurs?|temperature|degres?)\b/, V16_APP = /\b(?:lampes?|lumieres?|tele|television|apple tv|volume|son|pause|guirlande|prise|veilleuse|applique|allume|eteins|ventilo|clim)\b/;
const v16Chaud = t => { const n = haN(t || ""); return V16_CHAUD.test(n) && !V16_APP.test(n) && typeof jvNetOn === "function" && jvNetOn(); };
{ const f = jvOutilsRoute; jvOutilsRoute = function(){ const T = f.apply(this, arguments); return JV_TXT && Date.now() - JV_TXT.at < 60e3 && v16Chaud(JV_TXT.t) ? T.filter(x => x.name !== "maison_agir" && x.name !== "maison_etat") : T; }; }
{ const f = cvContexte; cvContexte = async function(){
    const t = await f.apply(this, arguments);
    try { if (typeof t === "string" && JV_TXT && Date.now() - JV_TXT.at < 60e3 && v16Chaud(JV_TXT.t)) return t.replace(/\n<maison>[\s\S]*?<\/maison>/, ""); } catch (e) {}
    return t;
  }; }
{ const f = JV_LOCAL.maison_agir; if (f) JV_LOCAL.maison_agir = async function(x){
    try { if (JV_TXT && Date.now() - JV_TXT.at < 60e3 && v16Chaud(JV_TXT.t)) return { erreur: "Le chauffage passe par Netatmo : utilise chauffage_regler ou chauffage_mode, pas Home Assistant." }; } catch (e) {}
    return f.apply(this, arguments);
  }; }

/* ===== v153 : une notification affichée disparaît dès que sa tâche est faite, reportée, supprimée ou mise de côté ===== */
const LN_MAP_K = "copilote_ln_map", LN_VIEUX = 12 * 3600e3;
function lnPlug(){ return LN; }
const lnCle = i => i ? (i.due || "") + "|" + (i.time || "") : "";
function lnMapSave(cartes){
  const now = Date.now(), idx = lnIndex(), old = LS.get(LN_MAP_K, {}) || {}, m = {};
  for (const [id, c] of Object.entries(old)) if (c && now - Date.parse(c.at) < 2 * 86400e3) m[id] = c;
  for (const c of cartes) { const o = c.it ? idx.get(c.it) : null; m[c.id] = { at: c.at, it: c.it, tg: c.tg, k: o ? lnCle(o.it) : "" }; }
  LS.set(LN_MAP_K, m);
}
/* vrai si la notification affichée n'a plus de raison d'être */
function lnPerimee(c, idx, rs, now){
  if (now - Date.parse(c.at) > LN_VIEUX) return true;   // un rappel de plus de 12 h : ménage
  if (c.it) { const o = idx.get(c.it); return !o || !!o.it.done || (!!c.k && lnCle(o.it) !== c.k); }   // faite, supprimée, reportée, de côté : la nouvelle date aura sa propre notification
  const m = /^rit-(matin|soir|semaine)$/.exec(c.tg || "");
  return !!m && rs[m[1]] === ymd(new Date(c.at));   // le rituel est déjà fait
}
let lnNetBusy = false, lnNetT = 0;
async function lnNettoie(){
  const P = lnPlug(); if (!P || lnNetBusy) return 0;
  lnNetBusy = true;
  try {
    const d = await P.getDeliveredNotifications(), L = (d && d.notifications) || [];
    if (!L.length) return 0;
    const m = LS.get(LN_MAP_K, {}) || {}, idx = lnIndex(), rs = LS.get("tempo_rit", {}), now = Date.now(), out = [];
    for (const n of L) { const c = m[n.id]; if (c && lnPerimee(c, idx, rs, now)) out.push(n.tag ? { id: n.id, tag: n.tag } : { id: n.id }); }
    if (out.length) await P.removeDeliveredNotifications({ notifications: out });
    return out.length;
  } catch (e) { return 0; } finally { lnNetBusy = false; }
}
const lnNettoieBientot = () => { clearTimeout(lnNetT); lnNetT = setTimeout(() => { lnNettoie(); }, 400); };
{ const f = schedulePushSync; schedulePushSync = function(){ try { lnNettoieBientot(); } catch (e) {} return f.apply(this, arguments); }; }   // tout changement de tâche passe par là : save, putSpace, ritDone
{ const f = nativeSchedule; nativeSchedule = async function(){ const r = await f.apply(this, arguments); try { lnNettoieBientot(); } catch (e) {} return r; }; }
document.addEventListener("visibilitychange", () => { if (!document.hidden) lnNettoieBientot(); });
setInterval(() => { try { lnNettoie(); } catch (e) {} }, 20 * 60000);
setTimeout(() => { try { lnNettoie(); } catch (e) {} }, 5000);

/* ---------- v166 · ÉCRAN MAISON : le fond animé du téléphone, en grand ----------
   Le même décor et la même scène que le fond d'écran Android (NestorFond.java, porté tel quel),
   couchés à l'horizontale pour l'iPad : réseau, influx, vague de pensée, la journée en or, étoiles filantes, ondes au toucher.
   La constellation de Nestor reste celle de l'appli (elle écoute, réfléchit, parle) ; l'arc du jour, lui, reste sur le téléphone. */
(function(){
  const LW = 1080, LH = 2340, PAL = [[46,184,196],[143,214,220],[255,255,255],[96,140,232],[185,201,245],[214,158,58],[242,205,130],[238,166,76],[236,95,95]];
  let sc = null, nom = "", decor = null, cvD = null, cvA = null, xa = null, raf = 0, k = 1, dx = 0, dy = 0, dpr = 1, W = 0, H = 0, t0 = 0, dernier = 0;
  let ptsP = [], twP = [], arcP = [], ondes = [], or = 0, orAvant = -1, naissance = -1, naissanceT = 0, etatT = 0, rappel = null, teinteH = -1;
  const alea = g => () => { g = (g + 0x6D2B79F5) | 0; let t = Math.imul(g ^ (g >>> 15), 1 | g); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  const tirage = (graine, n) => { const r = alea(graine), o = []; for (let i = 0; i < n; i++) o.push(r()); return o; };
  const rgba = (c, a) => `rgba(${c[0]},${c[1]},${c[2]},${Math.max(0, Math.min(1, a))})`;
  const melange = (a, b, t) => [Math.round(a[0] + (b[0] - a[0]) * t), Math.round(a[1] + (b[1] - a[1]) * t), Math.round(a[2] + (b[2] - a[2]) * t)];
  // la lueur : un dégradé blanc, teinté une fois par couleur (comme les pinceaux du téléphone)
  const LUEURS = new Map(); let BASEL = null;
  function lueurCv(c){
    const cle = c.join(","); let x = LUEURS.get(cle); if (x) return x;
    if (!BASEL) { BASEL = document.createElement("canvas"); BASEL.width = BASEL.height = 128; const g = BASEL.getContext("2d"), r = g.createRadialGradient(64, 64, 0, 64, 64, 64); r.addColorStop(0, "rgba(255,255,255,1)"); r.addColorStop(.45, "rgba(255,255,255,.45)"); r.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = r; g.fillRect(0, 0, 128, 128); }
    x = document.createElement("canvas"); x.width = x.height = 128; const g = x.getContext("2d"); g.drawImage(BASEL, 0, 0); g.globalCompositeOperation = "source-in"; g.fillStyle = `rgb(${cle})`; g.fillRect(0, 0, 128, 128);
    LUEURS.set(cle, x); return x;
  }
  function lueur(x, y, r, c, a){ if (a <= .004 || r <= 0) return; xa.globalAlpha = Math.min(1, a); xa.drawImage(lueurCv(c), x - r, y - r, 2 * r, 2 * r); xa.globalAlpha = 1; }
  function point(x, y, r, c, a, halo){ if (a <= .004) return; if (halo > 0) lueur(x, y, r * halo, c, a * .32); xa.fillStyle = rgba(c, a); xa.beginPath(); xa.arc(x, y, r, 0, 6.2832); xa.fill(); }
  function liens(x, y, maxD, c, la, w){ xa.lineWidth = w; const m2 = maxD * maxD; for (let i = 0; i < x.length; i++) for (let j = i + 1; j < x.length; j++) { const a = x[i] - x[j], b = y[i] - y[j], d2 = a * a + b * b; if (d2 < m2) { xa.strokeStyle = rgba(c, la * (1 - Math.sqrt(d2) / maxD)); xa.beginPath(); xa.moveTo(x[i], y[i]); xa.lineTo(x[j], y[j]); xa.stroke(); } } }
  function etincelle(x, y, r, a){
    lueur(x, y, r * 7, PAL[5], .22 * a);
    const L = 3.4 * r, q = .32 * r; xa.fillStyle = rgba(PAL[6], .9 * a); xa.beginPath();
    xa.moveTo(x, y - L); xa.quadraticCurveTo(x + q, y - q, x + L, y); xa.quadraticCurveTo(x + q, y + q, x, y + L); xa.quadraticCurveTo(x - q, y + q, x - L, y); xa.quadraticCurveTo(x - q, y - q, x, y - L); xa.fill();
    point(x, y, r * .62, [255, 244, 220], a, 0);
  }
  function influx(ax, ay, qx, qy, bx, by, u, c, a, rev, z){
    if (a <= .01) return;
    for (let j = 7; j >= 0; j--) { const v = rev ? 1 - (u - j * .018) : u - j * .018; if (v < 0 || v > 1) continue; const w = 1 - v, f = 1 - j / 8; point(w * w * ax + 2 * w * v * qx + v * v * bx, w * w * ay + 2 * w * v * qy + v * v * by, (.8 + 2.2 * f) * z, c, a * f, 0); }
    const v = rev ? 1 - u : u, w = 1 - v; lueur(w * w * ax + 2 * w * v * qx + v * v * bx, w * w * ay + 2 * w * v * qy + v * v * by, 16 * z, c, .45 * a);
  }
  function filantes(t, chx, chy){
    const per = 6.5, s0 = Math.floor(t / per);
    for (let s = s0 - 1; s <= s0; s++) {
      const r = tirage(9000 + s * 7919, 24); let q = 0;
      if (r[q++] > .72) continue;
      const tt = s * per + r[q++] * (per - 1.4), dur = .9 + r[q++] * .5, u = (t - tt) / dur; if (u < 0 || u > 1) continue;
      const sens = r[q++] < .5 ? 1 : -1, an = Math.PI / 2 + sens * (.55 + r[q++] * .4), D = 480 + r[q++] * 260, L = 230 + r[q++] * 170, ux = Math.cos(an), uy = Math.sin(an);
      let x0 = 0, y0 = 0;
      for (let j = 0; j < 8; j++) { x0 = 90 + r[q++] * 900; y0 = 170 + r[q++] * 1500; const mx = x0 + ux * D / 2, my = y0 + uy * D / 2; if (Math.hypot(mx - chx, my - chy) > 330 && Math.hypot(x0 + ux * D - chx, y0 + uy * D - chy) > 260) break; }
      const e = 1 - (1 - u) * (1 - u), hx = x0 + ux * D * e, hy = y0 + uy * D * e, l = L * Math.min(1, u * 2.5), a = Math.pow(Math.sin(Math.PI * u), .7);
      const g = xa.createLinearGradient(hx, hy, hx - ux * l, hy - uy * l); g.addColorStop(0, rgba([235, 250, 255], .85 * a)); g.addColorStop(.25, rgba(PAL[1], .35 * a)); g.addColorStop(1, rgba(PAL[1], 0));
      xa.strokeStyle = g; xa.lineWidth = 2.2; xa.beginPath(); xa.moveTo(hx, hy); xa.lineTo(hx - ux * l, hy - uy * l); xa.stroke();
      lueur(hx, hy, 26, PAL[1], .4 * a); point(hx, hy, 2.1, [245, 253, 255], a, 0);
    }
  }
  function tireParametres(){
    const r = alea(99), n = k => (sc[k] || []).length, ri = m => Math.floor(r() * m);
    ptsP = Array.from({ length: n("pts") }, () => [1 + ri(2), 1 + ri(2), 1 + ri(3), r() * 6.2832, r() * 6.2832, r() * 6.2832, .5 + r()]);
    twP = Array.from({ length: n("tw") }, () => [1 + ri(3), r() * 6.2832]);
    arcP = Array.from({ length: n("arcs") }, () => [r() < .62 ? 1 : 0, r(), .1 + r() * .12, r() < .5 ? 1 : 0]);
  }
  /* ce que le fond montre de Nestor : les choses réglées aujourd'hui (en or) et un rappel proche ou en retard */
  function calculeEtat(force){
    const now = Date.now(); if (!force && now - etatT < 5000) return; etatT = now;
    const minuit = new Date(); minuit.setHours(0, 0, 0, 0); let n = 0, proche = false, retard = false;
    for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
      if (isList(i) || isMemo(i)) continue;
      if (i.done) { if (i.doneAt >= minuit.getTime()) n++; continue; }
      if (i.due && i.time) { const r = new Date(i.due + "T" + i.time).getTime(); if (r <= now && now - r < 6 * 3600e3) retard = true; else if (r > now && r - now <= 15 * 60e3) proche = true; }
    }
    if (orAvant >= 0 && n > orAvant) { naissance = n - 1; naissanceT = performance.now(); }
    orAvant = n; or = n; rappel = retard ? "retard" : proche ? "proche" : null;
  }
  /* le décor : couché, à la taille de l'écran, peint une fois (et à chaque heure, pour la teinte) */
  function place(){
    W = window.innerWidth; H = window.innerHeight; dpr = Math.min(2, window.devicePixelRatio || 1);
    k = Math.max(W / LH, H / LW);
    const chy = sc && sc.coeur ? sc.coeur.y : 1100;   // le cœur du décor vient au milieu de l'écran
    dx = Math.max(W - LH * k, Math.min(0, W / 2 - chy * k)); dy = (H - LW * k) / 2;
    for (const c of [cvD, cvA]) { c.width = Math.round(W * dpr); c.height = Math.round(H * dpr); }
    peintDecor();
  }
  const pose = g => { g.setTransform(dpr * k, 0, 0, dpr * k, dpr * dx, dpr * dy); g.translate(0, LW); g.rotate(-Math.PI / 2); };
  function peintDecor(){
    if (!decor || !cvD) return;
    const g = cvD.getContext("2d"); g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = "#000"; g.fillRect(0, 0, cvD.width, cvD.height);
    pose(g); g.drawImage(decor, 0, 0, LW, LH);
    const h = new Date().getHours(); teinteH = h;
    let nuit = h >= 19 || h < 7; try { nuit = nuitAuto(new Date()); } catch (e) {}
    // v167 : la nuit venue, le décor plonge vers le noir du mode perso (#010309) ; les influx et l'or, dessinés par-dessus, gardent leur éclat
    g.fillStyle = nuit ? (h >= 22 || h < 6 ? "rgba(1,3,9,.62)" : "rgba(1,3,9,.5)") : h >= 18 ? "rgba(40,70,160,.07)" : h < 9 ? "rgba(255,214,170,.05)" : "rgba(0,0,0,0)"; g.fillRect(0, 0, LW, LH);
    document.body.classList.toggle("mnNoire", nuit);
  }
  /* v195 · la musique colore la constellation (teintes de la pochette) et la fait battre (micro de l'appareil, sinon une respiration lente) */
  const PAL0 = PAL.map(c => c.slice());
  let hT = 0, hV = 0, mcU = "", mc = null, mix = 0, lvl = 0;
  function musCouleur(u){
    if (u === mcU) return; mcU = u; mc = null; if (!u) return;
    const im = new Image(); im.crossOrigin = "anonymous";
    im.onload = () => { if (u !== mcU) return; try {
      const c = document.createElement("canvas"); c.width = c.height = 16; const g = c.getContext("2d"); g.drawImage(im, 0, 0, 16, 16); const d = g.getImageData(0, 0, 16, 16).data;
      let r = 0, v = 0, b = 0, w = 0;
      for (let i = 0; i < d.length; i += 4) { const mx = Math.max(d[i], d[i + 1], d[i + 2]), mn = Math.min(d[i], d[i + 1], d[i + 2]), sat = mx ? (mx - mn) / mx : 0, wt = sat * sat * mx / 255 + .01; r += d[i] * wt; v += d[i + 1] * wt; b += d[i + 2] * wt; w += wt; }
      const C = [r / w, v / w, b / w], m = Math.max(C[0], C[1], C[2]) || 1, f = Math.min(2.2, 215 / m);
      mc = C.map(x => Math.min(255, Math.round(x * f)));
      const R = mc[0] / 255, G = mc[1] / 255, B = mc[2] / 255, mx = Math.max(R, G, B), dd = mx - Math.min(R, G, B);
      let h = dd ? (mx === R ? ((G - B) / dd) % 6 : mx === G ? (B - R) / dd + 2 : (R - G) / dd + 4) * 60 : 185; if (h < 0) h += 360;
      hT = ((h - 185 + 540) % 360) - 180;   // l'écart de teinte avec le bleu-vert du décor
    } catch (e) { mc = null; } };
    im.src = u;
  }
  function musMaj(t){
    const M = window.__mnMus || {}, on = !!M.on;
    musCouleur(on ? M.img || "" : "");
    mix += ((on && mc ? 1 : 0) - mix) * .03; if (mix < .002) mix = 0;
    if (mix > 0 || PAL[0][0] !== PAL0[0][0]) {
      const q = c => c.map(x => Math.round(x / 8) * 8), A = mc || PAL0[0];
      PAL[0] = q(melange(PAL0[0], A, mix)); PAL[1] = q(melange(PAL0[1], melange(A, [255, 255, 255], .4), mix)); PAL[3] = q(melange(PAL0[3], melange(A, PAL0[3], .35), mix)); PAL[4] = q(melange(PAL0[4], melange(A, [255, 255, 255], .6), mix));
      if (LUEURS.size > 400) LUEURS.clear();
    }
    const cible = on ? .16 + .1 * Math.sin(t * 3.1) : 0;
    lvl += (cible - lvl) * (cible > lvl ? .5 : .12); if (lvl < .003) lvl = 0;
  }
  function image(ts){
    raf = requestAnimationFrame(image);
    if (document.hidden || !sc || !xa) return;
    const h = new Date().getHours(), pas = h >= 23 || h < 6 ? 50 : 33; if (ts - dernier < pas) return; dernier = ts;
    if (h !== teinteH || (ts - (window.__mnTeinteT || 0) > 300000 && (window.__mnTeinteT = ts))) peintDecor();
    calculeEtat(false);
    const t = (performance.now() - t0) / 1000;
    xa.setTransform(1, 0, 0, 1, 0, 0); xa.clearRect(0, 0, cvA.width, cvA.height); pose(xa); xa.lineCap = "round";
    const style = sc.style, C0 = sc.coeur || { x: 840, y: 1100, r: 150 };
    musMaj(t);
    if (lvl > 0) lueur(C0.x, C0.y, C0.r * (5 + lvl * 6), PAL[1], .06 + .4 * lvl);
    const tw = sc.tw;
    if (tw && style !== "art-deco") for (let i = 0; i < tw.length; i++) { const p = tw[i], v = Math.pow(Math.max(0, Math.sin(t * .52 * twP[i][0] + twP[i][1])), 2); if (v > .02) point(p[0], p[1], p[2], PAL[p[3]], .75 * v, 0); }
    if (style === "voie-lactee") { const s = (t / 26) % 1, q = s * 1.3 - .15; lueur(-80 + 1240 * q, 2050 - 1670 * q, 460, PAL[1], .085 * Math.sin(Math.PI * s)); }
    if (style === "voie-lactee" || style === "nuit") filantes(t, C0.x, C0.y);
    const pts = sc.pts;
    if (pts) {
      const l = sc.lien || {}, n = pts.length, A = (sc.drift || 6) * 2.3, x = new Array(n), y = new Array(n);
      for (let i = 0; i < n; i++) { const p = pts[i], q = ptsP[i]; x[i] = p[0] + A * q[6] * Math.sin(t * .52 * q[0] + q[3]); y[i] = p[1] + A * q[6] * Math.cos(t * .52 * q[1] + q[4]); }
      liens(x, y, l.d || 100, PAL[l.ci || 1], l.a || .25, l.w || 1);
      for (let i = 0; i < n; i++) { const p = pts[i]; point(x[i], y[i], p[2], PAL[p[5]], p[4] * (.72 + .28 * Math.sin(t * .52 * ptsP[i][2] + ptsP[i][5])), p[3] === 1 ? 3.2 : 0); }
    }
    const arcs = sc.arcs, neur = sc.neur;
    if (arcs && neur) {
      const flash = new Float32Array(neur.length);
      for (let i = 0; i < arcs.length; i++) {
        if (!arcP[i][0]) continue;
        const e = arcs[i], a = neur[e[0]], b = neur[e[1]], g = (((t / 9 - arcP[i][1]) % 1) + 1) % 1, d = arcP[i][2], rev = arcP[i][3] === 1;
        if (g < d) { const u = g / d; influx(a[0], a[1], e[2], e[3], b[0], b[1], u, melange(PAL[1], PAL[2], .45), Math.pow(Math.sin(Math.PI * Math.min(1, u * 1.1)), .6), rev, 1); }
        const dt = g - d; if (dt >= 0 && dt < .06) { const kk = rev ? e[0] : e[1]; flash[kk] = Math.max(flash[kk], 1 - dt / .06); }
      }
      const fy = LH * (1.12 - 1.3 * ((t / 15) % 1));   // la vague de pensée
      for (const m of neur) { const dd = Math.abs(m[1] - fy); if (dd > 170) continue; const v = Math.pow(1 - dd / 170, 1.6), col = [m[3], m[4], m[5]];
        lueur(m[0], m[1], m[2] * 8, melange(col, PAL[2], .3), .3 * v); point(m[0], m[1], m[2] * (1 + .35 * v), [235, 250, 255], .65 * v, 0); }
      for (let i = 0; i < flash.length; i++) if (flash[i] > 0) { const m = neur[i], col = [m[3], m[4], m[5]];
        lueur(m[0], m[1], m[2] * 9, melange(col, PAL[2], .3), .45 * flash[i]); point(m[0], m[1], m[2] * (1 + .5 * flash[i]), [240, 253, 255], .9 * flash[i], 0); }
    }
    const rays = sc.rays;
    if (rays) {
      const n = rays.n || 112, th = -Math.PI / 2 + 2 * Math.PI * ((t / 15) % 1), env = .75 + .25 * Math.sin(t * 1.04);
      for (let i = 0; i < n; i++) {
        const a = 2 * Math.PI * i / n, lg = i % 2 === 0, d = Math.abs((((a - th) % (2 * Math.PI)) + 3 * Math.PI) % (2 * Math.PI) - Math.PI), bb = env * Math.exp(-Math.pow(d / .16, 2));
        if (bb < .01) continue;
        const L = lg ? rays.long : rays.court, ca = Math.cos(a), sa = Math.sin(a), x0 = rays.x + ca * rays.r0, y0 = rays.y + sa * rays.r0, x1 = rays.x + ca * L, y1 = rays.y + sa * L;
        const g = xa.createLinearGradient(x0, y0, x1, y1); g.addColorStop(0, rgba(PAL[6], .7 * bb)); g.addColorStop(.4, rgba(PAL[6], .3 * bb)); g.addColorStop(1, rgba(PAL[6], 0));
        xa.strokeStyle = g; xa.lineWidth = lg ? 1.8 : 1.3; xa.beginPath(); xa.moveTo(x0, y0); xa.lineTo(x1, y1); xa.stroke();
      }
      for (let j = -3; j <= 3; j++) { const a = th + j * .04; point(rays.x + Math.cos(a) * rays.cercle, rays.y + Math.sin(a) * rays.cercle, 1.6, [255, 228, 160], .85 * env * (1 - Math.abs(j) / 4), 0); }
      if (tw) for (let i = 0; i < tw.length; i++) { const p = tw[i], v = Math.max(0, Math.sin(t * .52 * (1 + twP[i][0] % 2) + twP[i][1])); if (v > .05) etincelle(p[0], p[1], p[2] * v, v); }
    }
    const o = sc.or;   // la journée en or
    if (o) {
      const slots = o.slots || [], n = Math.min(or, slots.length), age = (performance.now() - naissanceT) / 1000;
      if (o.mode === "neurone" && neur && arcs) {
        for (let kk = 0; kk < n; kk++) {
          const ni = o.noeuds[kk], m = neur[ni], bb = kk === naissance && age < 1.8 ? 1 - age / 1.8 : 0;
          lueur(m[0], m[1], 60 * (1 + bb), PAL[5], .22 + .3 * bb); point(m[0], m[1], 6.5, PAL[6], 1, 0); etincelle(m[0], m[1], 4.4 * (1 + bb), .9);
          for (const e2 of arcs) { if (e2[0] !== ni && e2[1] !== ni) continue; const a = neur[e2[0]], b = neur[e2[1]], u = (t / 3 + kk * .27 + e2[2] * .001) % 1;
            influx(a[0], a[1], e2[2], e2[3], b[0], b[1], u, PAL[6], .9 * Math.sin(Math.PI * u), e2[1] === ni, 1); }
        }
      } else {
        const taille = o.taille || 5;
        if (o.lien) for (let i = 1; i < n; i++) { const a = slots[i - 1], b = slots[i]; xa.strokeStyle = rgba(PAL[5], .34); xa.lineWidth = 1.2; xa.beginPath(); xa.moveTo(a[0], a[1]); xa.lineTo(b[0], b[1]); xa.stroke(); }
        for (let i = 0; i < slots.length; i++) { const p = slots[i]; if (i >= n) { point(p[0], p[1], 1.6, PAL[6], .32, 0); continue; }
          const w = Math.sin(t * 1.04 + i * 1.7), bb = i === naissance && age < 1.8 ? 1 - age / 1.8 : 0;
          etincelle(p[0], p[1], taille * (1 + .13 * w) * (1 + bb * 1.6), .84 + .16 * w); if (bb > 0) lueur(p[0], p[1], 90, PAL[6], .45 * bb); }
      }
    }
    for (let i = ondes.length - 1; i >= 0; i--) { const w = ondes[i], age = t - w[2]; if (age > 1.4) { ondes.splice(i, 1); continue; }   // les ondes du toucher
      const f = age / 1.4; xa.strokeStyle = rgba(PAL[1], .55 * (1 - f)); xa.lineWidth = 2; xa.beginPath(); xa.arc(w[0], w[1], 20 + 260 * Math.sqrt(f), 0, 6.2832); xa.stroke(); lueur(w[0], w[1], 120, PAL[1], .25 * (1 - f)); }
    // un rappel proche (ambre) ou en retard (rouge) : un anneau qui bat autour de la constellation de Nestor
    if (rappel) { const r = $("constel").getBoundingClientRect(), cx = (r.left + r.width / 2), cy = (r.top + r.height / 2), rc = rappel === "retard" ? PAL[8] : PAL[7], v = .55 + .45 * Math.sin(t * Math.PI), R = Math.min(r.width, r.height) * .5;
      xa.setTransform(dpr, 0, 0, dpr, 0, 0); xa.globalAlpha = .4 * v; xa.drawImage(lueurCv(rc), cx - R * 1.5, cy - R * 1.5, R * 3, R * 3); xa.globalAlpha = 1;
      xa.strokeStyle = rgba(rc, .55 * v); xa.lineWidth = 2; xa.beginPath(); xa.arc(cx, cy, R * (1.02 + .05 * v), 0, 6.2832); xa.stroke(); }
  }
  function onde(e){
    if (!sc || e.target.closest("button,a,input,textarea,.mnCard,.tiroir,.sheet,#ring")) return;
    const X = (e.clientX - dx) / k, Y = (e.clientY - dy) / k;   // l'écran → la scène couchée
    ondes.push([LW - Y, X, (performance.now() - t0) / 1000]);
  }
  async function charge(n){
    if (n === nom && sc) return;
    try {
      const r = await fetch(FD_V2 + n + ".json"); const j = await r.json();
      const im = new Image(); im.decoding = "async"; im.src = FD_V2 + n + ".jpg"; await im.decode();
      sc = j; decor = im; nom = n; tireParametres(); place();
    } catch (e) { if (n !== "reseau-neuronal") return charge("reseau-neuronal"); }
  }
  function monte(){
    if (cvA) return;
    cvD = document.createElement("canvas"); cvD.id = "mnDecor"; cvA = document.createElement("canvas"); cvA.id = "mnAnim"; xa = cvA.getContext("2d");
    for (const c of [cvD, cvA]) { c.style.cssText = "position:fixed;inset:0;width:100%;height:100%;z-index:-1;pointer-events:none"; document.body.appendChild(c); }
    t0 = performance.now(); calculeEtat(true);
    charge(LS.get("copilote_fond_nom", "") || CFG.fondNom || "reseau-neuronal");
    window.addEventListener("resize", place); document.addEventListener("pointerup", onde, true);
    raf = requestAnimationFrame(image);
  }
  function demonte(){
    if (!cvA) return;
    cancelAnimationFrame(raf); window.removeEventListener("resize", place); document.removeEventListener("pointerup", onde, true);
    cvD.remove(); cvA.remove(); cvD = cvA = xa = null; sc = null; nom = ""; ondes = [];
  }
  let enPause = false;
  function pause(p){ if (p === enPause || !cvA) return; enPause = p; if (p) cancelAnimationFrame(raf); else { dernier = 0; raf = requestAnimationFrame(image); } }
  window.__mnFond = { monte, demonte, charge, pause };
  window.__mnCouleur = () => mc;   // 19/12/2026 : couleur dominante de la pochette (RVB), pour les lumières
})();

/* v177 · les icônes de l'écran maison, dessinées (pas de caractères : iOS en fait des émojis carrés) */
const MN_IC = (() => {
  const t = (d, plein) => `<svg class="ic${plein ? " pl" : ""}" viewBox="0 0 24 24" aria-hidden="true">${d}</svg>`;
  return {
    prec: t('<rect x="5" y="5" width="2.6" height="14" rx="1.1"/><path d="M19 5.8v12.4a.8.8 0 0 1-1.2.7L9 12.7a.8.8 0 0 1 0-1.4l8.8-6.2a.8.8 0 0 1 1.2.7z"/>', 1),
    suiv: t('<rect x="16.4" y="5" width="2.6" height="14" rx="1.1"/><path d="M5 5.8v12.4a.8.8 0 0 0 1.2.7l8.8-6.2a.8.8 0 0 0 0-1.4L6.2 5.1A.8.8 0 0 0 5 5.8z"/>', 1),
    lire: t('<path d="M8 5.6v12.8a.9.9 0 0 0 1.4.8l10-6.4a.9.9 0 0 0 0-1.6l-10-6.4A.9.9 0 0 0 8 5.6z"/>', 1),
    pause: t('<rect x="6.5" y="5" width="4" height="14" rx="1.3"/><rect x="13.5" y="5" width="4" height="14" rx="1.3"/>', 1),
    retour: t('<path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/>'),
    accueil: t('<path d="M3.5 10.5 12 3.5l8.5 7"/><path d="M6 9v11h12V9"/>'),
    marche: t('<path d="M12 3.5v8"/><path d="M6.6 6.6a7.5 7.5 0 1 0 10.8 0"/>'),
    moins: t('<path d="M6 12h12"/>'), plus: t('<path d="M12 6v12M6 12h12"/>'), fermer: t('<path d="M7 7l10 10M17 7 7 17"/>'),
    haut: t('<path d="m6 15 6-6 6 6"/>'), bas: t('<path d="m6 9 6 6 6-6"/>'), gauche: t('<path d="m15 6-6 6 6 6"/>'), droite: t('<path d="m9 6 6 6-6 6"/>'),
    alea: t('<path d="M16 3h5v5"/><path d="M4 20 21 3"/><path d="M21 16v5h-5"/><path d="M15 15l6 6"/><path d="M4 4l5 5"/>')
  };
})();

/* ---------- v168 · ÉCRAN MAISON : le chauffage du salon, en verre ----------
   Par Netatmo, comme sur le téléphone (la clé Netatmo arrive avec les autres clés, par le coffre) : pas besoin de Home Assistant.
   Sous la date : la pièce, la mesure, la consigne, le mode ; un toucher ouvre le réglage de toutes les pièces. */
(function(){
  let m = null, mT = 0, ouvert = false, attente = {}, envoiT = 0, piece = "";
  const fr = v => (Math.round(v * 10) / 10).toString().replace(".", ",");
  const modeDit = p => p.reglage === "manual" ? "manuel" + (p.jusqua ? " jusqu'à " + filHM(p.jusqua) : "") : p.reglage === "away" ? "absent" : p.reglage === "hg" ? "hors-gel" : p.reglage === "max" ? "max" : "planning";
  const chauffe = p => p && p.consigne != null && p.mesure != null && p.consigne - p.mesure > .2;
  function css(){
    if (document.getElementById("mnSalonCss")) return;
    const s = document.createElement("style"); s.id = "mnSalonCss";
    s.textContent = `
#mnLay .mnClim{display:inline-flex;align-items:center;gap:14px;margin-top:12px;padding:10px 16px;border-radius:18px;background:rgba(255,255,255,.012);border:1px solid rgba(255,255,255,.1);-webkit-backdrop-filter:blur(3px);backdrop-filter:blur(3px);text-align:left;pointer-events:auto;color:inherit;font:inherit;text-shadow:0 1px 10px rgba(0,0,0,.7)}
#mnLay .mnClim b{font-size:38px;font-weight:200;line-height:1}
#mnLay .mnClim i{display:block;font-style:normal;font-size:11px;letter-spacing:.16em;text-transform:uppercase;color:var(--mut)}
#mnLay .mnClim span{display:block;font-size:14px;color:var(--mut);margin-top:3px}
#mnLay .mnClim .fl{color:#e0a24d}
#mnLay .mnClim.alerte{border-color:rgba(236,95,95,.55)}
#mnLay .mnChauf{position:absolute;right:40px;top:calc(244px + var(--sat));width:380px;padding:18px 20px;border-radius:22px;background:rgba(6,12,24,.55);border:1px solid rgba(255,255,255,.12);-webkit-backdrop-filter:blur(12px) saturate(1.2);backdrop-filter:blur(12px) saturate(1.2);pointer-events:auto;display:none}
#mnLay .mnChauf.on{display:block}
#mnLay .mnChauf .pc{display:flex;align-items:center;gap:10px;padding:10px 0;border-bottom:1px solid rgba(255,255,255,.07)}
#mnLay .mnChauf .pc:last-of-type{border-bottom:0}
#mnLay .mnChauf .pn{flex:1;font-size:16px}
#mnLay .mnChauf .pn small{display:block;font-size:12px;color:var(--mut)}
#mnLay .mnChauf .pm{font-size:22px;font-weight:200;width:58px;text-align:right}
#mnLay .mnChauf .pv{display:flex;align-items:center;gap:6px}
#mnLay .mnChauf .pv button{width:40px;height:40px;border-radius:50%;border:1px solid rgba(255,255,255,.18);color:var(--fg);font-size:20px}
#mnLay .mnChauf .pv em{font-style:normal;width:46px;text-align:center;font-size:17px}
#mnLay .mnChauf .pr{font-size:12px;color:var(--mut);padding:2px 6px}
#mnLay .mnChauf .md{display:flex;gap:8px;margin-top:14px;flex-wrap:wrap}
#mnLay .mnChauf .md button{padding:8px 14px;border-radius:999px;border:1px solid rgba(255,255,255,.16);color:var(--mut);font-size:14px}
#mnLay .mnChauf .md button.on{border-color:rgba(46,184,196,.8);color:var(--fg)}
#mnLay .mnChauf .st{font-size:12px;color:var(--mut);margin-top:10px;min-height:16px}
body.maison.mnVeille:not(.mnReveil) #mnLay .mnClim{opacity:.35}
body.maison:has(#acts.show) #mnLay .mnChauf,body.maison:has(.sheet.show) #mnLay .mnChauf{display:none}`;
    document.head.appendChild(s);
  }
  const salon = () => { const P = (m && m.pieces) || []; return P.find(p => jvNormT(p.nom) === jvNormT(piece)) || P.find(p => /salon|sejour|living/.test(jvNormT(p.nom))) || P[0] || null; };
  async function lit(force){
    if (!jvNetOn()) return;
    if (!force && Date.now() - mT < 110e3) return;
    const r = await jvNetMaison(force); if (r) { m = r; mT = Date.now(); }
    peint();
  }
  function peint(){
    const lay = document.getElementById("mnLay"); if (!lay) return;
    let w = lay.querySelector(".mnClim"), pan = lay.querySelector(".mnChauf");
    if (!w) {
      w = document.createElement("button"); w.className = "mnClim"; w.setAttribute("aria-label", "Chauffage"); lay.querySelector(".mnTop").append(w);
      w.onclick = e => { e.stopPropagation(); ouvert = !ouvert; peint(); if (ouvert) lit(true); };
      pan = document.createElement("div"); pan.className = "mnChauf"; lay.append(pan);
      pan.onclick = e => { e.stopPropagation(); const b = e.target.closest("button[data-a]"); if (b) agit(b.dataset.a, b.dataset.p); };
    }
    const p = salon();
    w.style.display = jvNetOn() && p ? "" : "none";
    if (!p) { pan.classList.remove("on"); return; }
    w.classList.toggle("alerte", !!p.fenetre_ouverte);
    w.innerHTML = `<b>${fr(p.mesure)}°</b><div><i>${esc(p.nom)}</i><span>consigne ${fr(attente[p.id] != null ? attente[p.id] : p.consigne)}°${chauffe(p) ? ' · <span class="fl" style="display:inline">chauffe</span>' : ""}</span><span>${p.fenetre_ouverte ? "fenêtre ouverte" : esc(m.mode && m.mode !== "schedule" ? JV_NET_DIT[m.mode] || m.mode : modeDit(p))}</span></div>`;
    pan.classList.toggle("on", ouvert);
    if (!ouvert) return;
    try { pan.style.top = Math.round(w.getBoundingClientRect().bottom + 12) + "px"; } catch (e) {}
    const P = m.pieces || [];
    pan.innerHTML = P.map(q => { const c = attente[q.id] != null ? attente[q.id] : q.consigne; return `<div class="pc"><div class="pn">${esc(q.nom)}<small>${fr(q.mesure)}° · ${esc(modeDit(q))}${q.fenetre_ouverte ? " · fenêtre ouverte" : ""}</small></div>
      <div class="pv"><button data-a="moins" data-p="${esc(q.id)}" aria-label="moins chaud">${MN_IC.moins}</button><em>${fr(c)}°</em><button data-a="plus" data-p="${esc(q.id)}" aria-label="plus chaud">${MN_IC.plus}</button></div>${q.reglage === "manual" ? `<button class="pr" data-a="planning" data-p="${esc(q.id)}">planning</button>` : ""}</div>`; }).join("")
      + `<div class="md">${[["planning", "schedule"], ["absent", "away"], ["hors_gel", "hg"]].map(([k, v]) => `<button data-a="mode" data-p="${k}" class="${m.mode === v ? "on" : ""}">${k === "hors_gel" ? "hors-gel" : k}</button>`).join("")}</div><div class="st"></div>`;
  }
  const dit = t => { const s = document.querySelector("#mnLay .mnChauf .st"); if (s) s.textContent = t; };
  async function agit(a, pid){
    const P = (m && m.pieces) || [], q = P.find(x => String(x.id) === String(pid));
    if (a === "plus" || a === "moins") {
      if (!q) return;
      const base = attente[q.id] != null ? attente[q.id] : q.consigne, v = Math.max(7, Math.min(30, Math.round((base + (a === "plus" ? .5 : -.5)) * 2) / 2));
      attente[q.id] = v; peint(); dit(`${q.nom} : ${fr(v)}° pendant 2 h, puis retour au planning`);
      clearTimeout(envoiT); envoiT = setTimeout(async () => {   // les appuis s'additionnent ; on n'envoie qu'une fois
        const L = Object.entries(attente); attente = {};
        for (const [id, t] of L) { const x = P.find(y => String(y.id) === id); if (x) await toolChauffageRegler({ piece: x.nom, temperature: t, duree_minutes: 120 }); }
        await lit(true); dit("c'est réglé");
      }, 1200);
    } else if (a === "planning" && q) { dit("retour au planning…"); await toolChauffageRegler({ piece: q.nom, retour_planning: true }); await lit(true); dit("c'est réglé"); }
    else if (a === "mode") { dit("…"); const r = await toolChauffageMode({ mode: pid }); await lit(true); dit(r.fait || r.erreur || ""); }
  }
  document.addEventListener("pointerdown", e => { if (ouvert && !e.target.closest(".mnChauf,.mnClim")) { ouvert = false; peint(); } }, true);
  setInterval(() => { if (document.body.classList.contains("maison") && !document.hidden) lit(false); }, 30e3);
  document.addEventListener("visibilitychange", () => { if (!document.hidden && document.body.classList.contains("maison")) lit(true); });
  window.__mnSalon = { monte(){ css(); lit(true); }, peint, lit };
})();

/* ---------- v169 · ÉCRAN MAISON × HOME ASSISTANT : écran noir, scènes, lumières, télé, musique ----------
   L'iPad lit Home Assistant (adresse du dehors, en https) toutes les 20 s. L'appli Companion du téléphone lui dit
   où est monsieur (person.*), son prochain réveil, le mode Ne pas déranger et si l'écran du téléphone est allumé.
   L'écran devient noir (animations arrêtées) quand monsieur est parti ou dort ; il se rallume au retour, au réveil, au toucher.
   Les appareils pilotés sont ceux autorisés dans Réglages › Connexions › Maison (la liste suit par la mémoire chiffrée). */
const DORT_LS = "copilote_dort";
const haErrCourt = r => ({ mixte: "adresse du dehors manquante", cleartext: "adresse du dehors manquante", jeton: "jeton refusé", injoignable: "injoignable", delai: "injoignable", pas_maison: "ce n'est pas votre maison", non_configure: "non reliée", introuvable: "appareil inconnu" })[r && r.err] || (r && r.status === 400 ? "action non prise en charge" : "erreur");
/* v171 · quelques commandes par le WebSocket de Home Assistant (lectures permises sans droits administrateur) ;
   une commande peut être une fonction des résultats précédents (null = on s'arrête) */
async function haWs(cmds, ms){
  const chez = await haChezSoi();
  return new Promise(res => {
    const cx = HA_CX; if (!cx || !cx.tok) return res(null);
    const base = haVoie(location.protocol, cx.url, !!haHttp()) === "mixte" || HA_VOIE === "dehors" || !chez ? cx.ext : cx.url;
    if (!base) return res(null);
    let ws = null, k = 0; const R = [];
    const fin = v => { clearTimeout(to); try { ws && ws.close(); } catch (e) {} res(v); };
    const to = setTimeout(() => fin(null), ms || 10000);
    const suite = () => { const c = typeof cmds[k] === "function" ? cmds[k](R) : cmds[k]; if (!c) return fin(R); ws.send(JSON.stringify(Object.assign({ id: k + 1 }, c))); };
    try { ws = new WebSocket(base.replace(/^http/i, "ws") + "/api/websocket"); } catch (e) { return fin(null); }
    ws.onerror = () => fin(null);
    ws.onmessage = ev => {
      let m; try { m = JSON.parse(ev.data); } catch (e) { return; }
      if (m.type === "auth_required") ws.send(JSON.stringify({ type: "auth", access_token: cx.tok }));
      else if (m.type === "auth_ok") suite();
      else if (m.type === "auth_invalid") fin(null);
      else if (m.type === "result" && m.id === k + 1) { R.push(m.success ? m.result : null); k++; if (k >= cmds.length) fin(R); else suite(); }
    };
  });
}
async function haServ(dom, srv, data){ return haReq("POST", "/api/services/" + dom + "/" + srv, data || {}, 8000); }
/* 22/12/2026 · les lumières sont détectées toutes seules : la liste cochée + tous les light.* lus dans Home Assistant (sauf masqués et groupes de pièces Hue) */
const LUM_MASQUE = "copilote_lum_masque";
const lumMasque = () => { const m = LS.get(LUM_MASQUE, []); return Array.isArray(m) ? m : []; };
function haLampesDe(S){
  const L = haListe().filter(x => ["light", "switch", "input_boolean"].includes(haDom(x.e)) && x.a.includes("onoff")), vu = new Set(L.map(x => x.e)), mq = lumMasque();
  for (const x of Object.values(S || {})) {
    if (!x || !/^light\.[a-z0-9_]+$/.test(String(x.entity_id)) || vu.has(x.entity_id) || mq.includes(x.entity_id) || (x.attributes && x.attributes.is_hue_group === true)) continue;
    const n = haNomNet((x.attributes && x.attributes.friendly_name) || x.entity_id); if (n.length < 2) continue;
    vu.add(x.entity_id); L.push({ e: x.entity_id, n, a: ["onoff"], p: "" });
  }
  return L;
}
const haLampes = () => haLampesDe(window.__mnMaison && window.__mnMaison.E ? window.__mnMaison.E() : null);
const SCN_JOURNAL = "copilote_scene_journal";
/* 22/12/2026 · vérification en arrière-plan après « pars » / « nuit » : relit Home Assistant, réessaie sans transition ce qui reste allumé, note le résultat */
async function lumVerifie(scene, T){
  const pause = ms => new Promise(z => setTimeout(z, ms));
  const allumees = async () => { const r = await haReq("GET", "/api/states", undefined, 9000); if (!r.ok || !Array.isArray(r.data)) return null; const S = {}; for (const x of r.data) if (x && x.entity_id) S[x.entity_id] = x; return haLampesDe(S).filter(x => S[x.e] && S[x.e].state === "on"); };
  const J = { at: Date.now(), scene, rate: [], reessaye: [] };
  try {
    await pause((T + 8) * 1000);
    let L = await allumees();
    if (L && L.length) {
      J.reessaye = L.map(x => x.n);
      for (const x of L) await haServ(haDom(x.e), "turn_off", { entity_id: x.e });
      await pause(8000); L = await allumees();
    }
    J.rate = L ? L.map(x => x.n) : [];
    LS.set(SCN_JOURNAL, J);
    try { window.__mnMaison && window.__mnMaison.lit(); } catch (e) {}
    if (J.rate.length) toast("Encore allumée : " + J.rate.join(", "));
  } catch (e) {}
}
const haTele = () => haListe().find(x => haDom(x.e) === "media_player" && x.a.includes("onoff") && /t[ée]l[ée]|tv|apple ?tv/i.test(x.n + " " + x.e)) || null;
const haLecteurs = () => haListe().filter(x => haDom(x.e) === "media_player" && (x.a.includes("lecture") || x.a.includes("volume")) && x !== haTele());
function dortPose(v, pourquoi){
  LS.set(DORT_LS, { v: !!v, at: Date.now(), pq: pourquoi || "" });
  try { etatPlus(300); } catch (e) {}   // le téléphone le dit à l'écran maison (avec les clés)
  try { window.__mnMaison && window.__mnMaison.decide(); } catch (e) {}
}
/* 13/12/2026 · « je pars » dit au téléphone : l'écran maison se coupe sans attendre que Home Assistant le voie dehors.
   Le drapeau suit les clés vers l'écran maison ; il tombe à son retour (« je rentre », « bonjour », ou Home Assistant le voit rentrer), 12 h au plus. */
const PARTI_LS = "copilote_parti";
function partiPose(v){
  LS.set(PARTI_LS, { v: !!v, at: Date.now() });
  try { etatPlus(300); } catch (e) {}
  try { window.__mnMaison && window.__mnMaison.decide(); } catch (e) {}
}
/* les scènes : à la voix (« je pars », « je rentre », « bonne nuit », « bonjour »), sur le téléphone comme sur l'iPad, ou par les boutons */
async function maisonScene(nom){
  const fait = [], rate = [];
  const ok = (r, quoi) => { (r && r.ok ? fait : rate).push(quoi); };
  const toutEteindre = async () => {
    const T = nom === "pars" ? 0 : 30;
    ok(await haServ("light", "turn_off", { entity_id: "all", transition: T }), "les lumières");
    for (const x of haLampes()) if (haDom(x.e) !== "light") ok(await haServ(haDom(x.e), "turn_off", { entity_id: x.e }), x.n);
    const tv = (window.__mnMaison && window.__mnMaison.tv && window.__mnMaison.tv()) || haTele(); if (tv) ok(await haServ("media_player", "turn_off", { entity_id: tv.e }), tv.n);
    for (const x of haLecteurs()) { try { await haServ("media_player", "media_pause", { entity_id: x.e }); } catch (e) {} }
    try { await haServ("media_player", "media_pause", { entity_id: "all" }); } catch (e) {}   // 13/12/2026 : toute la musique en cours (Music Assistant, HomePod groupés), pas seulement les lecteurs de sa liste
    lumVerifie(nom, T).catch(() => {});
  };
  const cx = await haCxLit().catch(() => null);
  if (nom === "pars") {
    partiPose(true);
    if (cx) await toutEteindre();
    try { if (jvNetOn()) { const hg = typeof plHorsGel === "function" ? plHorsGel() : null;   // lot 98 : des nuits dehors → hors-gel jusqu'au retour
      const r = await toolChauffageMode(hg ? { mode: "hors_gel", jusqua: hg } : { mode: "absent" }); (r && r.fait ? fait : rate).push(hg ? "chauffage hors-gel" : "chauffage absent"); } } catch (e) {}
    return { dit: "Bonne journée, monsieur. " + (fait.length ? "J'ai tout éteint." : "") + (rate.length ? " Je n'ai pas pu : " + rate.join(", ") + "." : "") };
  }
  if (nom === "rentre") {
    dortPose(false, "retour"); partiPose(false);
    let chauf = ""; try { if (jvNetOn()) { const r = await jvChauffeRetour(); chauf = r.dit; if (!r.ok) rate.push(r.dit); } } catch (e) { rate.push("le chauffage n'a pas pu repasser en marche"); }
    return { dit: "Bon retour, monsieur." + (chauf && !rate.length ? " " + chauf[0].toUpperCase() + chauf.slice(1) + "." : "") + (rate.length ? " Je n'ai pas pu : " + rate.join(", ") + "." : "") };
  }
  if (nom === "nuit") {
    if (cx) await toutEteindre();
    dortPose(true, "bonne nuit");
    return { dit: "Bonne nuit, monsieur." + (rate.length ? " Je n'ai pas pu : " + rate.join(", ") + "." : "") };
  }
  if (nom === "jour") {
    dortPose(false, "bonjour"); partiPose(false);
    try { if (cx && typeof haBonjour === "function" && haBonjourCfg().on) await haBonjour(); } catch (e) {}   // lot 1 : le bon réglage
    return { dit: "Bonjour, monsieur." };
  }
  return { dit: "" };
}
/* v177 · une phrase de scène : la phrase entière ne doit contenir que ça (et des mots de politesse) ;
   « bonne nuit Nestor », « bonne nuit je vais me coucher », « je vais dormir, éteins tout » oui ; « dis bonne nuit à Paul » non */
const SCENES_PH = {
  nuit: ["bonne nuit", "je vais me coucher", "je vais dormir", "je vais au lit", "je file au lit", "je me couche"],
  jour: ["bonjour", "bon matin", "je suis reveille", "je suis reveillee", "je suis debout", "je me leve"],
  pars: ["je pars", "je m'en vais", "j'y vais", "je sors", "je quitte la maison", "je sors de la maison", "je pars de la maison"],
  rentre: ["je rentre", "je reviens", "je suis revenu", "je suis revenue", "je suis de retour a la maison", "je suis rentre", "je suis rentree", "me voila", "je suis de retour", "je suis la", "je suis a la maison", "je suis chez moi"]
};
const SCENES_MOTS = ["nestor", "s'il te plait", "s'il vous plait", "merci", "eteins tout", "tu peux tout eteindre", "tout eteindre", "eteins les lumieres", "eteins la lumiere",
  "a demain", "a plus tard", "a plus", "allez", "bon", "ok", "voila", "salut", "bisous"];
function sceneDe(text){
  let s = " " + String(text || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[’`]/g, "'").replace(/[^a-z0-9' ]+/g, " ").replace(/\s+/g, " ").trim() + " ";
  if (s.trim().split(" ").length > 14) return null;
  const vu = new Set(), ote = (p, nom) => { let k = 0; while (s.includes(" " + p + " ") && k++ < 6) { s = s.replace(" " + p + " ", " "); if (nom) vu.add(nom); } };
  const tout = Object.entries(SCENES_PH).flatMap(([nom, L]) => L.map(p => [p, nom])).sort((a, b) => b[0].length - a[0].length);
  for (const [p, nom] of tout) ote(p, nom);
  for (const p of SCENES_MOTS.slice().sort((a, b) => b.length - a.length)) ote(p, "");
  return !s.trim() && vu.size === 1 ? [...vu][0] : null;
}
{ const f = capture; capture = function(text, src, kind, ctx){
    // lot 1 : seulement ce qu'il dit ou tape lui-même (une ligne de mail « Bonne nuit » ne déclenche plus rien)
    const sc = (!src || src === "voix" || src === "texte") && !kind && !(ctx && (ctx.fond || ctx.muet || ctx.ligneMail || ctx.reprise)) ? sceneDe(text) : null;
    if (sc) { maisonScene(sc).then(r => { try { if (r.dit) { toast(r.dit); if (shouldSpeak() || document.body.classList.contains("maison")) speak(r.dit); } } catch (e) {} }).catch(() => {}); try { idle(); } catch (e) {} return; }
    return f.apply(this, arguments);
  }; }
/* v177 · et pendant une conversation avec Nestor : la scène part tout de suite, sans passer par l'IA, et reste dans la conversation */
{ const f = cvSend; cvSend = async function(text, opt){
    const sc = !JV.busy && !jvFcOn() ? sceneDe(text) : null;
    if (sc !== "nuit" && sc !== "jour") return f.apply(this, arguments);   // « je pars », « je rentre » : les raccourcis de la conversation s'en chargent déjà
    JV.busy = true; try { cvStatus("je m'en occupe…"); } catch (e) {}
    let r = { dit: "" }; try { r = await maisonScene(sc); } catch (e) {} finally { JV.busy = false; try { cvStatus(""); } catch (e) {} }
    const q = String(text || "").trim(), d = r.dit || "C'est noté, monsieur.";
    JV.view.push({ r: "u", t: q }, { r: "a", t: d, usd: 0 });
    JV.msgs.push({ role: "user", content: q }, { role: "assistant", content: d });
    if (opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(d)); } catch (e) {} }
    JV.at = Date.now(); try { await cvSave(); } catch (e) {} try { cvPaint(); } catch (e) {}
    return true;
  }; }

/* ----- côté écran maison : lire la maison, décider du noir, peindre la carte Maison et la musique ----- */
(function(){
  let presentVu = null, E = {}, lu = 0, MA = null, maAt = 0, noir = false, vu = 0, pT = 0, pan = "", panT = 0, joueur = "", BIB = null, bibAt = 0, choixApps = false, glisse = 0, baseVol = null, REC = null, FA = null, faK = "";
  const st = id => E[id] || null;
  let rT = 0, rN = 0;
  /* v179 · ce qui coince vraiment, en clair (l'écran maison ne passe que par l'adresse du dehors, Nabu Casa) */
  function haErrIpad(r, cx){
    if (typeof navigator !== "undefined" && navigator.onLine === false) return "l'iPad n'a pas internet (Wi-Fi ?)";
    const loc = /^https:/.test(cx.url || "");
    if (!cx.ext && !loc) return "adresse https de la maison manquante (ou Nabu Casa) : Réglages › Connexions › Maison";
    if (r.err === "jeton") return "jeton refusé : à recréer dans Home Assistant";
    if (r.err === "delai") return "Nabu Casa trop lent (plus de 9 s), je réessaie";
    if (r.status === 502 || r.status === 503 || r.status === 504) return "Nabu Casa joint, mais la maison n'y est pas reliée (" + r.status + ") : Home Assistant › Paramètres › Home Assistant Cloud";
    if (loc && r.err === "injoignable" && !cx.ext) return "adresse https de la maison injoignable : l'iPad est-il sur le Wi-Fi, l'IP de Home Assistant a-t-elle changé, le certificat est-il valide ? Je réessaie";
    if (r.err === "injoignable") return "Nabu Casa injoignable (certificat ou connexion de la maison au cloud), je réessaie";
    return haErrCourt(r) + (r.status ? " (" + r.status + ")" : "");
  }
  const trouve = re => Object.keys(E).find(k => re.test(k)) || "";
  let litOn = false;
  async function lit(){ if (litOn) return; litOn = true; try { await litCore(); } finally { litOn = false; } }
  async function litCore(){
    if (!document.body.classList.contains("maison")) return;
    const cx = await haCxLit().catch(() => null); if (!cx) return;
    const r = await haReq("GET", "/api/states", undefined, 9000); if (!r.ok || !Array.isArray(r.data)) { window.__haErr = haErrIpad(r, cx); clearTimeout(rT); rT = setTimeout(lit, Math.min(20e3, 4e3 * ++rN)); return; }   // v179 : la vraie cause, et on réessaie vite
    E = {}; for (const x of r.data) if (x && x.entity_id) E[x.entity_id] = x;
    lu = Date.now(); window.__haErr = ""; rN = 0;
    if (!MA || (!MA.p.length && Date.now() - maAt > 300e3)) await maLit();
    decide(); cinema(); pochette(); peint();
  }
  /* 22/12/2026 · un seul état « cinéma » (copilote_cine), lancé à la main ou en auto, qui survit à un rechargement :
     pause → lumières d'avant (sinon ambiance travail) ; reprise → cinéma de nouveau, sans nouveau snapshot ; arrêt → lumières d'avant, état effacé */
  const CINE_LS = "copilote_cine", FILM_RE = /netflix|prime video|disney|apple tv|^tv$/i;
  let cineVu = "";
  async function cineDebut(auto){
    const sc = LS.get(SCN_CINE, null), T = tvx(), s = T && st(T.e) ? st(T.e).state : "";
    LS.set(CINE_LS, { at: Date.now(), auto: !!auto, etat: s === "paused" ? "pause" : "lecture", vu: s === "playing" || s === "paused" });
    return sc ? cinemaScene(sc) : ambiance("cinema", true);
  }
  async function cineFin(restaure){
    const S = LS.get(LUM_SNAP, null);
    LS.set(CINE_LS, null); LS.set(SCN_ACT, null); LS.set(LUM_MODE, null); LS.set(LUM_SNAP, null);
    return restaure && S ? lumRestore(S) : null;
  }
  function cinema(){
    const tv = tvx(), T = tv && st(tv.e); if (!T) return;
    const app = T.attributes ? String(T.attributes.app_name || "") : "", s = T.state, prev = cineVu, film = FILM_RE.test(app), C = LS.get(CINE_LS, null);
    cineVu = s;
    if (C && LS.get("copilote_lum_manuel", 0) > C.at) { cineFin(false); return; }   // un geste sur une lampe suspend le cinéma jusqu'à la prochaine entrée en lecture
    if (!C) {
      if (s === "playing" && prev !== "playing" && film && nuitAuto(new Date()) && (LS.get(SCN_CINE, null) || ambTout().cinema)) cineDebut(true).catch(() => {});
      return;
    }
    if (s === "playing" || s === "paused") C.vu = true;
    if (C.vu && (s !== "playing" && s !== "paused" || (C.auto && s === "playing" && app && !film))) { cineFin(C.etat !== "pause").catch(() => {}); return; }
    if (s === "paused" && C.etat !== "pause") {
      C.etat = "pause"; LS.set(CINE_LS, C); LS.set(SCN_ACT, null);
      const S = LS.get(LUM_SNAP, null), W = ambTout().travail;
      if (S) lumRestore(S).catch(() => {}); else if (W) ambJoue(W).catch(() => {});
    } else if (s === "playing" && C.etat === "pause") {
      C.etat = "lecture"; LS.set(CINE_LS, C);
      const sc = LS.get(SCN_CINE, null), A = ambTout().cinema;
      if (sc) { LS.set(SCN_ACT, sc); sceneLance(sc).catch(() => {}); } else if (A) ambJoue(A).catch(() => {});
    } else if (C.vu) LS.set(CINE_LS, C);
  }
  function lumLigne(){
    const J = LS.get(SCN_JOURNAL, null), C = LS.get(CINE_LS, null); let o = "";
    if (J && J.at) { const h = new Date(J.at).toLocaleTimeString("fr-FR", { hour: "2-digit", minute: "2-digit" }); o += `<p class="aide">Dernière scène : ${S2e(J.scene === "nuit" ? "bonne nuit" : "je pars")} à ${h}, ${J.rate && J.rate.length ? "encore allumée : " + S2e(J.rate.join(", ")) + (J.reessaye && J.reessaye.length ? " (réessayé)" : "") : "toutes éteintes"}</p>`; }
    if (C) o += `<p class="aide">Cinéma : ${C.etat === "pause" ? "en pause" : "en lecture"}${C.auto ? " (auto)" : ""}</p>`;
    return o;
  }
  /* 19/12/2026 · les lampes allumées prennent la couleur de la pochette (interrupteur dans la fenêtre Lumières), après 3 s de stabilité */
  const POCH_LS = "copilote_lum_pochette";
  let pochApp = "", pochT = 0;
  function pochette(){
    const c = window.__mnCouleur && window.__mnCouleur();
    if (!c || LS.get(POCH_LS, false) !== true) return;
    const k = c.join(",");
    if (k === pochApp) return;
    clearTimeout(pochT);
    pochT = setTimeout(() => { pochApp = k; const L = lumDe().filter(x => allume(x.e) && couleurOk(x.e)); if (L.length) lumEnvoie(L.map(x => ["turn_on", { entity_id: x.e, rgb_color: c, transition: 2 }])).catch(() => {}); }, 3000);
  }
  /* le noir : parti (person ≠ home), ou endormi (bonne nuit, ou Ne pas déranger le soir) ; réveillé par le réveil, le téléphone allumé le matin, « bonjour » */
  function decide(){
    if (!document.body.classList.contains("maison")) { if (noir) { noir = false; applique(); } return; }   // lot 1 : l'écran noir, seulement sur l'écran maison
    const now = new Date(), h = now.getHours(), D = LS.get(DORT_LS, null) || { v: false, at: 0 };
    const pers = Object.values(E).filter(x => x.entity_id.startsWith("person.") && x.state !== "unknown");
    const P = LS.get(PARTI_LS, null), rentre = P && pers.some(x => x.state === "home" && Date.parse(x.last_changed || 0) > P.at + 60e3);
    const absent = (pers.length ? pers.every(x => x.state !== "home") : false) || !!(P && P.v && !rentre && Date.now() - P.at < 12 * 3600e3);
    const dnd = st(trouve(/^sensor\..*do_not_disturb/)), al = st(trouve(/^sensor\..*next_alarm$/)), inter = st(trouve(/^binary_sensor\..*interactive$/));
    let dort = !!D.v;
    if (!dort && dnd && dnd.state && dnd.state !== "off" && (h >= 21 || h < 5) && Date.now() - D.at > 3600e3) { dort = true; LS.set(DORT_LS, { v: true, at: Date.now(), pq: "ne pas déranger" }); }
    if (dort) {
      const reveil = al && al.state && Date.parse(al.state), aSonne = reveil && reveil <= Date.now() && Date.now() - reveil < 3 * 3600e3 && reveil > D.at;
      const tel = inter && inter.state === "on" && h >= 5 && h < 12 && (!dnd || dnd.state === "off") && Date.parse(inter.last_changed || 0) > D.at;
      if (aSonne || tel || (h >= 11 && h < 20 && Date.now() - D.at > 6 * 3600e3)) { dort = false; LS.set(DORT_LS, { v: false, at: Date.now(), pq: aSonne ? "réveil" : tel ? "téléphone" : "journée" }); }
    }
    const n = absent || dort;
    if (n !== noir) { noir = n; applique(); }
    if (absent && presentVu === true) previentDepart(pers);
    if (pers.length) presentVu = !absent;
    window.__mnPourquoi = absent ? "parti" : dort ? "dort" : "";
  }
  /* 13/12/2026 · à son départ, une notification sur son téléphone (appli Home Assistant) dit que l'écran est coupé */
  function previentDepart(pers){
    const t = LS.get("copilote_noir_prevenu", 0); if (Date.now() - t < 30 * 60e3 || pers.length !== 1) return;
    const tr = ((pers[0].attributes && pers[0].attributes.device_trackers) || []).map(x => String(x).replace(/^device_tracker\./, "")).filter(x => /^[a-z0-9_]+$/.test(x));
    if (!tr.length) return;
    LS.set("copilote_noir_prevenu", Date.now());
    tr.forEach(x => haReq("POST", "/api/services/notify/mobile_app_" + x, { title: "Écran maison", message: "Coupé : vous êtes sorti, monsieur. Il vous attendra.", data: { tag: "nestor-ecran" } }).catch(() => {}));
  }
  function applique(){
    if (!document.body.classList.contains("maison")) { const v0 = document.getElementById("mnNoir"); if (v0) v0.remove(); window.__cvPause = false; return; }
    let v = document.getElementById("mnNoir");
    if (!v) { v = document.createElement("div"); v.id = "mnNoir"; v.style.cssText = "position:fixed;inset:0;background:#000;z-index:9998;opacity:0;pointer-events:none;transition:opacity 1.6s"; document.body.appendChild(v);
      v.addEventListener("pointerdown", () => { vu = Date.now(); applique(); setTimeout(applique, 60500); }); }
    const cache = noir && Date.now() - vu > 60000;
    v.style.opacity = cache ? "1" : "0"; v.style.pointerEvents = cache ? "auto" : "none";
    window.__cvPause = cache; try { window.__mnFond && window.__mnFond.pause && window.__mnFond.pause(cache); } catch (e) {}
  }
  const S2e = t => esc(String(t == null ? "" : t));
  const allume = id => { const x = st(id); return !!x && ["on", "playing", "paused", "idle", "buffering"].includes(x.state); };
  const ICO = {
    lampe: '<svg viewBox="0 0 24 24"><path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z"/></svg>',
    tv: '<svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="12" rx="2"/><path d="M8 21h8"/></svg>',
    mus: '<svg viewBox="0 0 24 24"><path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/></svg>' };
  // une image : adresse de Home Assistant (relative) ou https ; mise en fond, jamais dans du HTML brut
  function imUrl(u){
    u = String(u || ""); if (!u) return "";
    if (u[0] === "/") { const cx = HA_CX || {}, base = HA_VOIE === "maison" ? cx.url : (cx.ext || cx.url); return base ? base + u : ""; }
    return /^https?:\/\//.test(u) ? u : "";
  }
  /* 22/12/2026 · pochettes de musique : l'image est demandée à Home Assistant avec le jeton (proxy du lecteur), rendue en blob (même origine) ;
     sinon l'adresse directe si elle est en https. Un seul blob gardé, clé = lecteur + titre + adresse ; window.__mnImgDiag dit pourquoi elle manque (jamais le jeton). */
  const PIMS = {};   // une image gardée par lecteur (la musique et la télé)
  window.__mnImgDiag = "";
  function pochMus(e, tele){
    const x = e && st(e), A = (x && x.attributes) || {};
    if (!A.entity_picture) { if (!tele) window.__mnImgDiag = "aucune image"; return ""; }
    const PIM = PIMS[e] || (PIMS[e] = { k: "", u: "", ko: false }), k = [e, A.media_title || "", A.entity_picture].join("|");
    if (PIM.k !== k) {
      PIM.k = k; PIM.ko = false; if (PIM.u) { try { URL.revokeObjectURL(PIM.u); } catch (z) {} PIM.u = ""; }
      pochCharge(e, k, tele).catch(() => {});
    }
    if (PIM.u) return PIM.u;
    if (PIM.ko) { const d = imUrl(A.entity_picture); return /^https:/.test(d) ? d : ""; }
    return "";
  }
  async function pochCharge(e, k, tele){
    const PIM = PIMS[e];
    let u = "", diag = "échec";
    try {
      const cx = await haCxLit(); if (!cx) throw new Error("x");
      const base = HA_VOIE === "maison" ? cx.url : (cx.ext || cx.url);
      if (location.protocol === "https:" && /^http:/i.test(base || "")) diag = "http bloquée";
      else {
        const r = await fetch(base + "/api/media_player_proxy/" + e, { headers: { Authorization: "Bearer " + cx.tok } });
        if (r.status === 401 || r.status === 403) diag = "401";
        else if (!r.ok) diag = "erreur " + r.status;
        else { const b = await r.blob(); if (b.size && /^image\//.test(b.type)) { u = URL.createObjectURL(b); diag = "ok"; } else diag = "aucune image"; }
      }
    } catch (z) {}
    if (PIM.k !== k) { if (u) URL.revokeObjectURL(u); return; }
    PIM.u = u; PIM.ko = !u; if (!tele) window.__mnImgDiag = diag;
    try { const ec = document.querySelector("#mnLay .mnEnCours"); if (ec) ec.dataset.k = ""; peint(); } catch (z) {}
  }
  const fond = u => u ? ` style="background-image:url('${S2e(u.replace(/['"()\\\s<>]/g, c => encodeURIComponent(c)))}')"` : "";
  // les enceintes : celles de Music Assistant (demandées à Home Assistant), sinon les lecteurs autorisés ; jamais la télé
  function enceintes(){
    const tv = tvx();
    const L = MA && MA.p.length ? MA.p.map(e => ({ e, n: (st(e) && st(e).attributes && st(e).attributes.friendly_name) || e })) : haListe().filter(x => haDom(x.e) === "media_player").map(x => ({ e: x.e, n: x.n }));
    return L.filter(x => st(x.e) && st(x.e).state !== "unavailable" && (!tv || x.e !== tv.e) && !/(^|[^a-z])(tv|t[ée]l[ée])([^a-z]|$)|apple ?tv/i.test(x.n + " " + x.e));   // v171 : la musique, sans les télés
  }
  function groupe(){ const J = st(joueur), gm = J && J.attributes && Array.isArray(J.attributes.group_members) ? J.attributes.group_members : []; return joueur ? [joueur].concat(gm.filter(e => e !== joueur)) : []; }
  function telecommande(tv){
    const id = "remote." + tv.e.split(".")[1]; if (st(id)) return id;
    const n = (st(tv.e) && st(tv.e).attributes && st(tv.e).attributes.friendly_name) || tv.n;
    return Object.keys(E).find(k => k.startsWith("remote.") && E[k].attributes && String(E[k].attributes.friendly_name || "").toLowerCase() === String(n).toLowerCase()) || "";
  }
  /* v174 · la vraie télé : une Apple TV peut exister deux fois (intégration Apple TV, avec télécommande et applis,
     et Music Assistant, simple enceinte AirPlay) ; on prend toujours celle qui a la télécommande */
  function tvx(){
    const t = haTele(); if (!t) return null;
    if (st(t.e) && telecommande(t)) return t;
    const a = haListe().find(x => haDom(x.e) === "media_player" && x.e !== t.e && /apple ?tv|apple_tv/i.test(x.n + " " + x.e) && st(x.e) && telecommande(x));
    if (a) return a;
    const k = Object.keys(E).find(e => e.startsWith("media_player.") && /apple ?tv|apple_tv/i.test(e + " " + ((E[e].attributes || {}).friendly_name || "")) && E["remote." + e.split(".")[1]]);
    return k ? { e: k, n: (E[k].attributes || {}).friendly_name || t.n, a: t.a } : t;
  }
  async function maLit(){
    maAt = Date.now();
    // le modèle est réservé aux comptes administrateurs : refusé une fois, on ne le redemande plus (chaque refus = « Login attempt failed » côté Home Assistant)
    const refuse = LS.get("copilote_ha_modele", "") === "refuse";
    const r = refuse ? { ok: false, status: 401 } : await haReq("POST", "/api/template", { template: "{% set p = integration_entities('music_assistant') | select('match', 'media_player') | list %}{{ {'p': p, 'c': (config_entry_id(p[0]) if p else '')} | tojson }}" }, 8000);
    if (!refuse && !r.ok && (r.status === 401 || r.status === 403)) LS.set("copilote_ha_modele", "refuse");
    const d = r.ok && r.data && typeof r.data === "object" ? r.data : null;
    if (d && Array.isArray(d.p) && d.p.length) { MA = { p: d.p.filter(e => haEid(e)), c: typeof d.c === "string" ? d.c : "", err: "" }; return; }
    // v171 : second chemin, sans droits administrateur : le registre des entités, par le WebSocket de Home Assistant
    let p2 = [];
    const w = await haWs([{ type: "config/entity_registry/list_for_display" }, R => {
      const L = (R[0] && (Array.isArray(R[0]) ? R[0] : R[0].entities)) || [];
      p2 = L.filter(x => x && /^media_player\./.test(x.ei || x.entity_id || "") && (x.pl || x.platform) === "music_assistant").map(x => x.ei || x.entity_id).filter(e => haEid(e));
      return p2.length ? { type: "config/entity_registry/get", entity_id: p2[0] } : null;
    }, R => R[1] && R[1].config_entry_id ? null : { type: "config_entries/get", domain: "music_assistant" }], 10000);
    const c2 = w && w[1] && typeof w[1].config_entry_id === "string" ? w[1].config_entry_id : w && Array.isArray(w[2]) && w[2][0] && typeof w[2][0].entry_id === "string" ? w[2][0].entry_id : "";
    if (p2.length) { MA = { p: p2, c: c2, err: c2 ? "" : "identifiant de Music Assistant introuvable" }; return; }
    MA = { p: [], c: "", err: d ? "aucune enceinte Music Assistant dans Home Assistant" : !r.ok && (r.status === 401 || r.status === 403) ? "lecture refusée (droits du jeton) et second chemin sans réponse" : (r.ok ? "réponse inattendue" : haErrCourt(r) + (r.status ? " (" + r.status + ")" : "")) + (w ? "" : ", second chemin sans réponse") };
  }
  // la bibliothèque (playlists, albums récents) : à l'ouverture de la fenêtre Musique, gardée 10 min
  async function bibLit(force){
    if (!MA || !MA.c || (!force && BIB && !BIB.err && Date.now() - bibAt < 600e3)) return;
    bibAt = Date.now();
    const q = (mt, ob, lim) => haReq("POST", "/api/services/music_assistant/get_library?return_response", { config_entry_id: MA.c, media_type: mt, order_by: ob, limit: lim }, 12000);
    const [p, a] = await Promise.all([q("playlist", "name", 40), q("album", "last_played", 12)]);
    const it = r => r.ok && r.data && r.data.service_response && Array.isArray(r.data.service_response.items)
      ? r.data.service_response.items.filter(x => x && x.uri && x.name).map(x => ({ u: String(x.uri), n: String(x.name), i: typeof x.image === "string" ? x.image : (x.image && (x.image.url || x.image.path)) || "" })) : null;
    const P = it(p), A = it(a), pq = r => r.ok ? "réponse inattendue" : r.status === 400 ? "Music Assistant a refusé la demande (400)" : haErrCourt(r) + (r.status ? " (" + r.status + ")" : "");
    BIB = P === null && A === null ? { err: true, pq: pq(p) } : { p: P || [], a: A || [] };
    if (pan === "mus") peintPan();
  }
  // la quatrième colonne : trois vignettes en verre (Lampes, Apple TV, Musique) ; un appui ouvre la grande fenêtre
  const tuile = (p, ico, nom, etat, on) => `<button data-p="${p}" class="mnCard mnTuile${on ? " on" : ""}">${ico}<div class="tx"><b>${S2e(nom)}</b><em>${S2e(etat)}</em></div></button>`;
  function peint(){
    const lay = document.getElementById("mnLay"), g = lay && lay.querySelector(".mnCards"); if (!g) return;
    const L = haLampes().filter(x => st(x.e)), tv = tvx(), P = enceintes();   // v177 : sans les appareils disparus
    if (!joueur || !P.some(x => x.e === joueur)) { const j = P.find(x => st(x.e).state === "playing"); const era = P.find(x => /era|sonos/i.test(x.n + " " + x.e)); joueur = j ? j.e : era ? era.e : P.length ? P[0].e : ""; }
    let t = g.querySelector(".mnTuiles");
    if (!L.length && !tv && !P.length) { if (t) t.remove(); g.style.gridTemplateColumns = ""; }
    else {
      if (!t) { t = document.createElement("div"); t.className = "mnTuiles"; t.onclick = e => { const b = e.target.closest("button[data-p]"); if (b) { e.stopPropagation(); ouvre(b.dataset.p); } }; }
      if (t.parentNode !== g) g.append(t);
      g.style.gridTemplateColumns = "repeat(4,1fr)";
      const on = L.filter(x => allume(x.e)).length, T = tv && st(tv.e), tvOn = !!T && allume(tv.e), J = st(joueur), joue = !!J && J.state === "playing";
      t.innerHTML = (L.length ? tuile("lampes", ICO.lampe, "Lampes", on ? on + (on > 1 ? " allumées" : " allumée") : "éteintes", on > 0) : "")
        + (tv ? tuile("tv", ICO.tv, tv.n, tvOn ? (T.attributes.app_name || T.attributes.media_title || "allumée") : "éteinte", tvOn) : "")
        + (P.length ? tuile("mus", ICO.mus, "Musique", joue ? (J.attributes.media_title || "en lecture") : "à l'arrêt", joue) : "");
    }
    // v172 : la musique en cours, en grand sous l'heure (en lecture ou en pause) ; la pochette ouvre la fenêtre Musique
    const jouant = P.find(x => st(x.e).state === "playing");
    if (jouant && !["playing", "paused"].includes((st(joueur) || {}).state)) joueur = jouant.e;
    const Jx = st(joueur), vis = !!Jx && ["playing", "paused"].includes(Jx.state);
    const pim = Jx && Jx.attributes ? pochMus(joueur) : "";
    window.__mnMus = { on: !!Jx && Jx.state === "playing", img: pim };
    let ec = lay.querySelector(".mnEnCours");
    if (!vis) { if (ec) ec.remove(); }
    else {
      if (!ec) { ec = document.createElement("div"); ec.className = "mnEnCours"; lay.append(ec);
        ec.onclick = e => { e.stopPropagation(); const b = e.target.closest("button[data-a]"); if (b) agit(b.dataset.a); else if (e.target.closest(".pc")) ouvre("np"); }; }
      const A = Jx.attributes || {}, cle = [joueur, A.entity_picture, A.media_title, A.media_artist, Jx.state, A.shuffle, pim].join("|");
      if (ec.dataset.k !== cle) { ec.dataset.k = cle;
        ec.innerHTML = `<div class="pc"${fond(pim)}>${A.entity_picture && pim ? "" : ICO.mus}</div><b>${S2e(A.media_title || "En lecture")}</b><span>${S2e(A.media_artist || A.media_album_name || "")}</span>
          <div class="ctl"><button data-a="prec" aria-label="précédent">${MN_IC.prec}</button><button data-a="pause" class="gros" aria-label="lecture ou pause">${Jx.state === "playing" ? MN_IC.pause : MN_IC.lire}</button><button data-a="suiv" aria-label="suivant">${MN_IC.suiv}</button><button data-a="alea" aria-label="lecture aléatoire"${A.shuffle === true ? ' class="on"' : ""}>${MN_IC.alea}</button></div>`; }
    }
    if (pan === "mus" || pan === "np") { const k = joueur + "|" + (Jx && Jx.attributes ? Jx.attributes.media_title : "") + "|" + (Jx ? Jx.state : ""); if (k !== faK) { faK = k; faLit(); } }
    if (pan) peintPan();
    window.__mnAffiche && window.__mnAffiche();
  }
  // v195 · la suite de la file d'attente (Music Assistant ne donne à Home Assistant que le titre suivant)
  async function faLit(){
    if (!joueur) return;
    const r = await haReq("POST", "/api/services/music_assistant/get_queue?return_response", { entity_id: joueur }, 8000);
    let q = r.ok && r.data && r.data.service_response; if (q && q[joueur]) q = q[joueur];
    if (!q || typeof q !== "object") { FA = { err: true }; if (pan === "mus" || pan === "np") peintPan(); return; }
    const nom = x => x ? String(x.name || (x.media_item && x.media_item.name) || "") : "", art = x => { const m = x && x.media_item; return m && Array.isArray(m.artists) && m.artists[0] ? String(m.artists[0].name || "") : ""; };
    FA = { n: nom(q.next_item), a: art(q.next_item), nb: +q.items || 0, i: +q.current_index || 0 };
    if (pan === "mus" || pan === "np") peintPan();
  }
  async function cherche(q){
    q = String(q || "").trim().slice(0, 80); if (!q) { REC = null; peintPan(); return; }
    if (!MA || !MA.c) { toast("Music Assistant n'est pas relié"); return; }
    REC = { q, L: null }; peintPan();
    const r = await haReq("POST", "/api/services/music_assistant/search?return_response", { config_entry_id: MA.c, name: q, media_type: ["track", "album", "artist", "playlist"], limit: 6 }, 12000);
    const R = r.ok && r.data && r.data.service_response;
    if (!R || typeof R !== "object") { REC = { q, L: [], err: r.ok ? "réponse inattendue" : haErrCourt(r) }; peintPan(); return; }
    const L = [];
    for (const [k, t, lib] of [["tracks", "track", "Titres"], ["albums", "album", "Albums"], ["artists", "artist", "Artistes"], ["playlists", "playlist", "Playlists"]])
      for (const x of (Array.isArray(R[k]) ? R[k] : [])) if (x && x.uri && x.name) L.push({ u: String(x.uri), n: String(x.name), s: Array.isArray(x.artists) && x.artists[0] ? String(x.artists[0].name || "") : "", i: typeof x.image === "string" ? x.image : (x.image && (x.image.url || x.image.path)) || "", t, lib });
    REC = { q, L }; peintPan();
  }
  function recHtml(){
    if (!REC.L) return `<p class="vide">Je cherche « ${S2e(REC.q)} »…</p>`;
    if (REC.err) return `<p class="vide">Recherche impossible : ${S2e(REC.err)}.</p>`;
    if (!REC.L.length) return `<p class="vide">Rien trouvé pour « ${S2e(REC.q)} ».</p>`;
    let o = "", lib = "";
    for (const x of REC.L) { if (x.lib !== lib) { lib = x.lib; o += `<i>${lib}</i>`; }
      o += `<div class="rr"><button data-a="joue" data-v="${S2e(x.u)}" data-t="${x.t}"><span class="im"${fond(imUrl(x.i))}>${x.i ? "" : ICO.mus}</span><span class="n">${S2e(x.n)}${x.s ? `<small>${S2e(x.s)}</small>` : ""}</span></button>${x.t === "artist" ? "" : `<button data-a="suite" data-v="${S2e(x.u)}" data-t="${x.t}" class="pl" aria-label="ajouter à la suite">+ suite</button>`}${x.t === "album" || x.t === "playlist" ? `<button data-a="joueAlea" data-v="${S2e(x.u)}" data-t="${x.t}" class="pl" aria-label="lecture aléatoire">Aléatoire</button>` : ""}</div>`; }
    return o;
  }
  const faHtml = () => FA && FA.n ? `<p class="aide">À suivre : ${S2e(FA.n)}${FA.a ? " · " + S2e(FA.a) : ""}${FA.nb > 1 ? " (" + FA.nb + " titres dans la file)" : ""}</p>` : FA && FA.err ? `<p class="aide">File d'attente non disponible sur cette version.</p>` : "";
  function npPos(A, etat){ const d = +A.media_duration || 0; let p = +A.media_position || 0; if (etat === "playing" && A.media_position_updated_at) p += Math.max(0, (Date.now() - Date.parse(A.media_position_updated_at)) / 1000); return { p: Math.min(p, d || p), d }; }
  const mmss = x => Math.floor(x / 60) + ":" + String(Math.floor(x % 60)).padStart(2, "0");
  function panNp(){
    const P = enceintes(), J = st(joueur) || { state: "", attributes: {} }, A = J.attributes || {}, G = groupe(), q = npPos(A, J.state);
    const pim = pochMus(joueur);
    return `<div class="npc"${fond(pim)}>${pim ? "" : ICO.mus}</div>
      <h3 class="npt">${S2e(A.media_title || "Rien en lecture")}</h3><div class="nps">${S2e([A.media_artist, A.media_album_name].filter(Boolean).join(" · "))}</div>
      ${q.d ? `<div class="npb"><div class="npf" style="width:${(100 * q.p / q.d).toFixed(1)}%"></div></div><div class="npd"><span class="a">${mmss(q.p)}</span><span class="b">${mmss(q.d)}</span></div>` : ""}
      <div class="ctl"><button data-a="prec" aria-label="précédent">${MN_IC.prec}</button><button data-a="pause" class="gros" aria-label="lecture ou pause">${J.state === "playing" ? MN_IC.pause : MN_IC.lire}</button><button data-a="suiv" aria-label="suivant">${MN_IC.suiv}</button><button data-a="alea" aria-label="lecture aléatoire"${A.shuffle === true ? ' class="on"' : ""}>${MN_IC.alea}</button></div>
      ${curseurs(P, G)}${faHtml()}<div class="mnChips"><button data-a="vers" data-v="mus">Bibliothèque et recherche</button></div>`;
  }
  function npTic(){
    if (pan !== "np") return; const J = st(joueur), In = document.querySelector("#mnLay .mnPanIn"), f = In && In.querySelector(".npf"); if (!J || !f) return;
    const q = npPos(J.attributes || {}, J.state); if (!q.d) return;
    f.style.width = (100 * q.p / q.d).toFixed(1) + "%"; const a = In.querySelector(".npd .a"); if (a) a.textContent = mmss(q.p);
  }
  function ouvre(p){
    pan = p; panT = Date.now(); choixApps = false;
    if (p === "mus" || p === "np") faLit();
    if (p === "mus") { if (!MA || !MA.c) maLit().then(() => { peint(); bibLit(); }).catch(() => {}); else bibLit(); }   // v171 : on réessaie à chaque ouverture
    peintPan();
  }
  function ferme(){ pan = ""; choixApps = false; ambSave = false; peintPan(); }
  function peintPan(){
    const lay = document.getElementById("mnLay"); if (!lay) return;
    let d = lay.querySelector(".mnPan");
    document.body.classList.toggle("mnPanOn", !!pan);
    document.body.classList.toggle("mnNp", pan === "np");
    if (!pan) { if (d) d.classList.remove("on"); return; }
    if (!d) {
      d = document.createElement("div"); d.className = "mnPan"; d.innerHTML = '<div class="mnPanIn"></div>'; lay.append(d);
      d.addEventListener("click", e => {
        if (!e.target.closest(".mnPanIn")) { ferme(); return; }
        const b = e.target.closest("button[data-a]"); if (b) { e.stopPropagation(); panT = Date.now(); agit(b.dataset.a, b.dataset.v || "", b.dataset.t || ""); }
      });
      d.addEventListener("pointerdown", e => { panT = Date.now(); if (e.target.matches && e.target.matches("input[type=range]")) { glisse = Date.now(); baseVol = null; } });
      d.addEventListener("input", e => {
        const el = e.target; if (el.id === "mnQ") { panT = Date.now(); return; } if (!el.matches("input[type=range]") || el.dataset.a) return;
        panT = Date.now(); glisse = Date.now();
        if (el.dataset.e === "*" && !baseVol) baseVol = { v0: +el.defaultValue, m: Object.fromEntries(groupe().map(x => [x, volDe(x)])) };   // v172 : « ensemble » garde les écarts
        clearTimeout(pT); pT = setTimeout(() => agit("vol", el.value, el.dataset.e || joueur), 250);
      });
      d.addEventListener("keydown", e => { if (e.key === "Enter" && e.target.id === "mnQ") { e.preventDefault(); cherche(e.target.value); e.target.blur(); } });
      d.addEventListener("change", e => { const el = e.target; if (el.dataset && (el.dataset.a === "lum" || el.dataset.a === "couleur")) agit(el.dataset.a, el.value, el.dataset.v); if (el.dataset && el.dataset.a === "sceneDyn") LS.set(SCN_DYN, el.checked); if (el.dataset && el.dataset.a === "sceneVit") LS.set(SCN_VIT, +el.value);if (el.dataset && el.dataset.a === "pochette") { LS.set(POCH_LS, el.checked); pochApp = ""; } });
      window.addEventListener("pointerup", () => { glisse = 0; });
    }
    d.classList.add("on"); d.classList.toggle("np", pan === "np");
    const In = d.querySelector(".mnPanIn"), ae = document.activeElement;
    if ((ae && In.contains(ae) && (ae.type === "range" || ae.type === "color" || ae.id === "mnQ")) || (glisse && Date.now() - glisse < 4000)) return;   // pas de nouveau dessin pendant qu'un curseur glisse
    const md = In.querySelector(".md"), s1 = In.scrollTop, s2 = md ? md.scrollTop : 0;
    In.innerHTML = '<button class="x" data-a="ferme" aria-label="fermer">' + MN_IC.fermer + '</button>' + (pan === "lampes" ? panLampes() : pan === "tv" ? panTv() : pan === "np" ? panNp() : panMus());
    In.scrollTop = s1; const md2 = In.querySelector(".md"); if (md2) md2.scrollTop = s2;
  }
  /* 19/12/2026 · lumières : curseurs, couleurs, ambiances, « bonne nuit » progressif */
  const AMBIANCES = { cinema: { nom: "Cinéma" }, travail: { nom: "Travail" }, lecture: { nom: "Lecture" }, repas: { nom: "Repas" }, detente: { nom: "Détente" }, soiree: { nom: "Soirée" } };
  const AMB_LS = "copilote_ambiances", ambTout = () => LS.get(AMB_LS, {});
  let ambSave = false;   // mode « Enregistrer comme ambiance » ouvert dans la fenêtre Lumières
  const LUM_MODE = "copilote_mode", LUM_SNAP = "copilote_lum_snap";
  const marqueManuel = () => LS.set("copilote_lum_manuel", Date.now());
  /* 19/12/2026 · scènes Hue (scene.* avec group_name) : rangée sous les ambiances ; scène cinéma choisie → lancée à la place de l'ambiance Cinéma */
  const SCN_DYN = "copilote_scene_dyn", SCN_VIT = "copilote_scene_vit", SCN_ACT = "copilote_scene_active", SCN_CINE = "copilote_scene_cine";
  const scenesHue = () => { const M = new Map(); for (const x of Object.values(E)) { if (!x || !String(x.entity_id).startsWith("scene.")) continue; const a = x.attributes || {}; if (!a.group_name || M.has(x.entity_id)) continue; M.set(x.entity_id, { e: x.entity_id, n: String(a.name || x.entity_id) }); } return [...M.values()].sort((p, q) => p.n.localeCompare(q.n, "fr")); };
  const sceneDyn = () => LS.get(SCN_DYN, true) !== false;
  const sceneVit = () => { const v = +LS.get(SCN_VIT, 60); return isNaN(v) ? 60 : Math.max(0, Math.min(100, v)); };
  async function sceneLance(e){ return haServ("hue", "activate_scene", { entity_id: e, dynamic: sceneDyn(), speed: sceneVit() }); }
  async function cinemaScene(e){ if (!LS.get(LUM_MODE, null)) LS.set(LUM_SNAP, lumSnap()); LS.set(LUM_MODE, { m: "cinema", at: Date.now(), auto: true }); LS.set(SCN_ACT, e); return sceneLance(e); }
  let scnOuvert = false;   // liste des scènes Hue dépliée (mémoire de session seulement)
  function sceneHtml(){
    const L = scenesHue(); if (!L.length) return "";
    const act = LS.get(SCN_ACT, null), cine = LS.get(SCN_CINE, null);
    const nomAct = (L.find(x => x.e === act) || {}).n;
    const bouton = `<button data-a="sceneOuvre" class="${scnOuvert ? "on" : ""}">${nomAct ? "Scènes Hue · " + S2e(nomAct) : "Scènes Hue (" + L.length + ")"} ▾</button>`;
    if (!scnOuvert) return `<div class="mnChips scn">${bouton}</div>`;
    const chips = L.map(x => `<button data-a="scene" data-v="${S2e(x.e)}" class="${act === x.e ? "on" : ""}">${S2e(x.n)}</button>`
      + (x.e === act ? `<button data-a="sceneCine" data-v="${S2e(x.e)}" class="${cine === x.e ? "on" : ""}" aria-label="scène cinéma ${S2e(x.n)}">${cine === x.e ? "★ scène cinéma ✓ (retirer)" : "★ choisir comme scène cinéma"}</button>` : "")).join("")
      + (cine && cine !== act ? `<button data-a="sceneCine" data-v="${S2e(cine)}" class="on">★ scène cinéma ✓ (retirer)</button>` : "");
    return `<div class="mnChips scn">${bouton}${chips}</div>`
      + `<div class="lgl"><span>Animée</span><input type="checkbox" data-a="sceneDyn" aria-label="scènes animées"${sceneDyn() ? " checked" : ""}></div>`
      + `<div class="lgl"><span>Vitesse</span><input type="range" min="0" max="100" value="${sceneVit()}" data-a="sceneVit" aria-label="vitesse des scènes"></div>`;
  }
  const roleLum = x => /\btv\b|t[ée]l[ée]|ruban|strip/i.test(x.n || "") ? "tv" : "salon";
  const couleurOk = e => (((st(e) || {}).attributes || {}).supported_color_modes || []).some(m => ["hs", "xy", "rgb"].includes(m));
  const pctDe = e => { const b = ((st(e) || {}).attributes || {}).brightness; return b != null ? Math.round(b / 255 * 100) : 100; };
  const hexDe = e => { const c = ((st(e) || {}).attributes || {}).rgb_color; return Array.isArray(c) ? "#" + c.map(v => v.toString(16).padStart(2, "0")).join("") : "#ffffff"; };
  const hexRgb = h => [1, 3, 5].map(i => parseInt(String(h).slice(i, i + 2), 16));
  const kelvinHeure = () => { const h = new Date().getHours(); return h >= 6 && h < 10 ? 4500 : h >= 10 && h < 17 ? 4000 : h >= 17 && h < 21 ? 3000 : 2400; };
  const lumDe = () => haLampes().filter(x => haDom(x.e) === "light" && st(x.e));
  async function lumEnvoie(L){ const rs = await Promise.all(L.map(([s, d]) => haServ("light", s, d))); return rs.find(x => !x || !x.ok) || rs[0] || null; }
  function lumSnap(){ return lumDe().map(x => { const a = (st(x.e) || {}).attributes || {}; return { e: x.e, on: allume(x.e), pct: pctDe(x.e), k: a.color_temp_kelvin || null, rgb: a.rgb_color || null }; }); }
  async function lumRestore(S){ if (!Array.isArray(S)) return null; return lumEnvoie(S.map(s => s.on ? ["turn_on", { entity_id: s.e, brightness_pct: s.pct, transition: 2, ...(s.k ? { color_temp_kelvin: s.k } : s.rgb ? { rgb_color: s.rgb } : {}) }] : ["turn_off", { entity_id: s.e, transition: 2 }])); }
  /* état actuel des lampes (lumières seulement) : allumée, luminosité, couleur (rgb si hs/xy/rgb, sinon kelvin) */
  function ambSnap(){ return Object.fromEntries(lumDe().map(x => { const a = (st(x.e) || {}).attributes || {}, on = allume(x.e), v = { on }; if (on) { v.bri = a.brightness != null ? a.brightness : 255; if (["hs", "xy", "rgb"].includes(a.color_mode) && a.rgb_color) v.rgb = a.rgb_color; else if (a.color_temp_kelvin) v.k = a.color_temp_kelvin; } return [x.e, v]; })); }
  function ambJoue(S){ return lumEnvoie(Object.entries(S).map(([e, v]) => v.on ? ["turn_on", { entity_id: e, brightness: v.bri, transition: 1, ...(v.rgb ? { rgb_color: v.rgb } : v.k ? { color_temp_kelvin: v.k } : {}) }] : ["turn_off", { entity_id: e, transition: 1 }])); }
  async function ambiance(cle, auto){
    const S = ambTout()[cle]; if (!S) return null;
    const act = LS.get(LUM_MODE, null);
    if (act && act.m === cle && !auto) { const R = LS.get(LUM_SNAP, null); LS.set(LUM_MODE, null); LS.set(LUM_SNAP, null); return R ? lumRestore(R) : null; }
    if (!act) LS.set(LUM_SNAP, lumSnap());
    LS.set(LUM_MODE, { m: cle, at: Date.now(), auto: !!auto });
    return ambJoue(S);
  }
  const panLampes = () => {
    const L = haLampes().filter(x => st(x.e)), lum = L.filter(x => haDom(x.e) === "light" && allume(x.e)), act = (LS.get(LUM_MODE, null) || {}).m;
    const tuile = x => { const li = lum.some(y => y.e === x.e), c = li && couleurOk(x.e);
      return `<div class="lc"><button data-a="lampe" data-v="${S2e(x.e)}" class="lp${allume(x.e) ? " on" : ""}">${ICO.lampe}<b>${S2e(x.n)}</b><em>${allume(x.e) ? "allumée" : "éteinte"}</em></button>${li ? `<input type="range" min="1" max="100" value="${pctDe(x.e)}" data-a="lum" data-v="${S2e(x.e)}" aria-label="luminosité ${S2e(x.n)}">` : ""}${c ? `<input type="color" value="${hexDe(x.e)}" data-a="couleur" data-v="${S2e(x.e)}" aria-label="couleur ${S2e(x.n)}">` : ""}</div>`; };
    return `<h3>Lumières</h3><div class="lgr">${L.map(tuile).join("")}</div>${lum.some(x => couleurOk(x.e)) ? `<div class="lgl"><span>Toutes les couleurs</span><input type="color" value="#ffffff" data-a="couleur" data-v="*" aria-label="couleur de toutes les lumières"></div>` : ""}<div class="mnChips amb">${Object.entries(AMBIANCES).map(([k, A]) => `<button data-a="${ambSave ? "ambEnr" : "ambiance"}" data-v="${k}" class="${act === k ? "on" : ""}${ambTout()[k] ? "" : " vide"}">${S2e(A.nom)}</button>`).join("")}<button data-a="absent" class="${act === "absent" ? "on" : ""}">Absent</button><button data-a="bonneNuit">Bonne nuit</button></div>${lumLigne()}${sceneHtml()}<div class="mnChips amb"><button data-a="ambSave" class="${ambSave ? "on" : ""}">${ambSave ? "Annuler" : "Enregistrer comme ambiance"}</button>${Object.keys(ambTout()).map(k => `<button data-a="ambDel" data-v="${k}" class="del">Effacer ${S2e((AMBIANCES[k] || {}).nom || k)}</button>`).join("")}</div>${ambSave ? `<p class="aide">Touche le nom sous lequel enregistrer l'état actuel des lampes (un nom déjà enregistré est remplacé).</p>` : ""}<div class="lgl"><span>Suivre la pochette</span><input type="checkbox" data-a="pochette" aria-label="lumières qui suivent la pochette"${LS.get(POCH_LS, false) === true ? " checked" : ""}></div>`;
  };
  function panTv(){
    const tv = tvx(); if (!tv) return `<h3>Télé</h3><p class="vide">Aucune télé autorisée dans Réglages › Connexions › Maison.</p>`;
    const T = st(tv.e) || { state: "off", attributes: {} }, A = T.attributes || {}, on = allume(tv.e), rm = telecommande(tv);
    const src = Array.isArray(A.source_list) ? A.source_list.filter(s => typeof s === "string") : [];
    const pad = rm ? `<div class="pad"><button data-a="cmd" data-v="up" class="u" aria-label="haut">${MN_IC.haut}</button><button data-a="cmd" data-v="left" class="l" aria-label="gauche">${MN_IC.gauche}</button><button data-a="cmd" data-v="select" class="ok">OK</button><button data-a="cmd" data-v="right" class="r" aria-label="droite">${MN_IC.droite}</button><button data-a="cmd" data-v="down" class="d" aria-label="bas">${MN_IC.bas}</button></div>` : `<p class="vide">Télécommande indisponible : Home Assistant ne montre pas la télécommande de l'Apple TV.</p>`;
    return `<h3>${S2e(tv.n)}</h3>
      <div class="lt"><div class="ph"${fond(imUrl(A.entity_picture))}>${A.entity_picture ? "" : ICO.tv}</div><div><b>${S2e(on ? (A.media_title || A.app_name || "allumée") : "éteinte")}</b><span>${S2e(on && A.media_title ? (A.app_name || "") : "")}</span></div>
        <button data-a="tvOnOff" class="pw${on ? " on" : ""}" aria-label="marche ou arrêt">${MN_IC.marche}</button></div>
      <div class="tvz">${pad}<div class="cote">
          <div class="ctl">${rm ? `<button data-a="cmd" data-v="menu" aria-label="retour">${MN_IC.retour}</button>` : ""}<button data-a="tvPause" class="gros" aria-label="lecture ou pause">${T.state === "playing" ? MN_IC.pause : MN_IC.lire}</button>${rm ? `<button data-a="cmd" data-v="home" aria-label="accueil">${MN_IC.accueil}</button>` : ""}</div>
          <div class="ctl"><button data-a="tvVol" data-v="moins" aria-label="baisser le son">${MN_IC.moins}</button><span class="vl">volume</span><button data-a="tvVol" data-v="plus" aria-label="monter le son">${MN_IC.plus}</button></div>
        </div></div>
        ${appsHtml(A, src)}${on ? "" : `<p class="aide">L'Apple TV dort : la première touche la réveille.</p>`}`;
  }
  // v171 : les applis de l'Apple TV, choisies et rangées sur l'écran maison (gardé sur l'iPad)
  const APPS_LS = "copilote_tv_apps";
  function appsHtml(A, src){
    if (!src.length) return "";
    const sel = LS.get(APPS_LS, null), choix = Array.isArray(sel) ? sel : null;
    if (choixApps) return `<div class="apps">${src.map(s => { const i = choix ? choix.indexOf(s) : -1; return `<button data-a="appT" data-v="${S2e(s)}" class="${i >= 0 ? "on" : ""}">${i >= 0 ? (i + 1) + " · " : ""}${S2e(s)}</button>`; }).join("")}<button data-a="appsOk" class="ok">terminé</button></div><p class="aide">Touchez les applis à garder, dans l'ordre où vous les voulez.</p>`;
    const L = choix ? choix.filter(s => src.includes(s)) : src;
    return `<div class="apps">${L.map(s => `<button data-a="app" data-v="${S2e(s)}" class="${A.source === s || A.app_name === s ? "on" : ""}">${S2e(s)}</button>`).join("")}<button data-a="appsChoix" class="ch">${choix ? "modifier" : "choisir"}</button></div>`;
  }
  function bibHtml(){
    if (!MA) return `<p class="vide">Je cherche Music Assistant…</p>`;
    if (!MA.c) return `<p class="vide">${MA.err ? "Music Assistant indisponible : " + S2e(MA.err) + "." : "Vos playlists apparaîtront ici quand Music Assistant sera relié à Home Assistant."}</p>`;
    if (!BIB) return `<p class="vide">Je charge la bibliothèque…</p>`;
    if (BIB.err) return `<p class="vide">Bibliothèque illisible : ${S2e(BIB.pq || "erreur")}.</p>`;
    if (!BIB.p.length && !BIB.a.length) return `<p class="vide">Bibliothèque vide : reliez Apple Music dans Music Assistant (le jeton), puis rouvrez cette fenêtre.</p>`;
    const grille = (L, t) => `<div class="bgr">${L.map(x => `<div class="bc"><button data-a="joue" data-v="${S2e(x.u)}" data-t="${t}"><span class="im"${fond(imUrl(x.i))}>${x.i ? "" : ICO.mus}</span><span class="n">${S2e(x.n)}</span></button><button data-a="joueAlea" data-v="${S2e(x.u)}" data-t="${t}" class="pl" aria-label="lecture aléatoire">Aléatoire</button></div>`).join("")}</div>`;
    return (BIB.p.length ? `<i>Playlists</i>${grille(BIB.p, "playlist")}` : "") + (BIB.a.length ? `<i>Albums récents</i>${grille(BIB.a, "album")}` : "");
  }
  const volDe = e => Math.round((((st(e) || {}).attributes || {}).volume_level || 0) * 100);
  function curseurs(P, G){
    const V = G.filter(e => st(e)).map(e => ({ e, n: (P.find(x => x.e === e) || {}).n || (st(e).attributes || {}).friendly_name || e, v: volDe(e) }));
    if (V.length < 2) return `<input type="range" min="0" max="100" value="${volDe(joueur)}" data-e="${S2e(joueur)}" aria-label="volume">`;
    const moy = Math.round(V.reduce((s, x) => s + x.v, 0) / V.length);
    return `<div class="vols"><label class="ens"><span>ensemble</span><input type="range" min="0" max="100" value="${moy}" data-e="*"></label>${V.map(x => `<label><span>${S2e(x.n)}</span><input type="range" min="0" max="100" value="${x.v}" data-e="${S2e(x.e)}"></label>`).join("")}</div>`;
  }
  function panMus(){
    const P = enceintes(), J = st(joueur) || { state: "", attributes: {} }, A = J.attributes || {}, G = groupe(), joue = ["playing", "paused"].includes(J.state), pim = pochMus(joueur);
    return `<h3>Musique</h3><div class="mz"><div class="mg">
        <div class="lt"><div class="ph"${fond(pim)}>${pim ? "" : ICO.mus}</div><div><b>${S2e(A.media_title || "Rien en lecture")}</b><span>${S2e(A.media_artist || A.media_album_name || "")}</span></div></div>
        <div class="ctl"><button data-a="prec" aria-label="précédent">${MN_IC.prec}</button><button data-a="pause" class="gros" aria-label="lecture ou pause">${J.state === "playing" ? MN_IC.pause : MN_IC.lire}</button><button data-a="suiv" aria-label="suivant">${MN_IC.suiv}</button><button data-a="alea" aria-label="lecture aléatoire"${A.shuffle === true ? ' class="on"' : ""}>${MN_IC.alea}</button></div>
        ${curseurs(P, G)}
        <i>Enceintes</i>
        <div class="mnChips">${P.map(x => `<button data-a="enc" data-v="${S2e(x.e)}" class="${G.includes(x.e) ? "on" : ""}">${S2e(x.n)}</button>`).join("")}</div>
        ${faHtml()}<div class="mnChips"><button data-a="vers" data-v="np">Plein écran</button></div><p class="aide">${joue ? "Touchez une enceinte pour l'ajouter ou la retirer." : "Touchez l'enceinte où écouter."}</p>${joue && !pim && window.__mnImgDiag ? `<p class="aide" style="font-size:11px;color:#888">image : ${S2e(window.__mnImgDiag)}</p>` : ""}
      </div><div class="md"><div class="rq"><input id="mnQ" type="search" enterkeyhint="search" placeholder="Chercher un titre, un artiste, un album" value="${S2e(REC ? REC.q : "")}" autocomplete="off"><button data-a="cherche">Chercher</button>${REC ? `<button data-a="rq0" aria-label="effacer">✕</button>` : ""}</div>${REC ? recHtml() : bibHtml()}</div></div>`;
  }
  async function agit(a, v, t){
    if (a === "ferme") { ferme(); return; }
    if (a === "vers") { ouvre(v); return; }
    if (a === "rq0") { REC = null; peintPan(); return; }
    if (a === "cherche") { const el = document.getElementById("mnQ"); cherche(el ? el.value : ""); return; }
    if (a === "appsChoix" || a === "appsOk") { choixApps = a === "appsChoix"; peintPan(); return; }
    if (a === "appT") { const L = (LS.get(APPS_LS, null) || []).filter(s => typeof s === "string"), i = L.indexOf(v); if (i >= 0) L.splice(i, 1); else L.push(v); LS.set(APPS_LS, L); peintPan(); return; }
    if (a === "ambSave") { ambSave = !ambSave; peintPan(); return; }
    if (a === "ambEnr") { const sv = ambTout(); sv[v] = ambSnap(); LS.set(AMB_LS, sv); ambSave = false; toast("ambiance " + AMBIANCES[v].nom + " enregistrée"); peintPan(); return; }
    if (a === "ambDel") { const sv = ambTout(); delete sv[v]; LS.set(AMB_LS, sv); peintPan(); return; }
    if (a === "scene") { marqueManuel(); LS.set(SCN_ACT, v); const rs = await sceneLance(v); if (rs && !rs.ok) toast("Home Assistant n'a pas pu : " + haErrCourt(rs)); peintPan(); return; }
    if (a === "sceneOuvre") { scnOuvert = !scnOuvert; peintPan(); return; }
    if (a === "sceneCine") { LS.set(SCN_CINE, LS.get(SCN_CINE, null) === v ? null : v); peintPan(); return; }
    if (a === "sceneDyn" || a === "sceneVit") return;
    const tv = tvx(); let r = null;
    if (tv && ["tvPause", "tvVol", "app", "cmd"].includes(a) && !allume(tv.e)) {   // v172 : elle dort → on la réveille d'abord
      await haServ("media_player", "turn_on", { entity_id: tv.e }); await new Promise(z => setTimeout(z, 1500)); if (E[tv.e]) E[tv.e].state = "on";
    }
    if (a === "lum") { marqueManuel(); LS.set(SCN_ACT, null); r =await lumEnvoie([["turn_on", { entity_id: t, brightness_pct: Math.max(1, Math.min(100, Math.round(+v || 0))) }]]); }
    else if (a === "couleur") { marqueManuel(); LS.set(SCN_ACT, null);const rgb = hexRgb(v), C = t === "*" ? lumDe().filter(x => allume(x.e) && couleurOk(x.e)).map(x => x.e) : [t]; r = await lumEnvoie(C.map(e => ["turn_on", { entity_id: e, rgb_color: rgb, transition: 1 }])); }
    else if (a === "ambiance" && v === "cinema") {
      if (LS.get(CINE_LS, null)) { marqueManuel(); r = await cineFin(true); }
      else { if (!ambTout().cinema && !LS.get(SCN_CINE, null)) { toast("pas encore réglée : règle tes lampes puis Enregistrer"); return; } marqueManuel(); LS.set(SCN_ACT, null); r = await cineDebut(false); }
      peintPan();
    }
    else if (a === "ambiance") { if (!ambTout()[v]) { toast("pas encore réglée : règle tes lampes puis Enregistrer"); return; } marqueManuel(); LS.set(SCN_ACT, null); r = await ambiance(v); peintPan(); }
    else if (a === "bonneNuit") { marqueManuel(); await maisonScene("nuit"); }
    else if (a === "absent") { marqueManuel(); LS.set(LUM_MODE, { m: "absent", at: Date.now(), auto: false }); await maisonScene("pars"); peintPan(); }
    else if (a === "lampe") { marqueManuel(); LS.set(SCN_ACT, null);if (haLampes().some(y => y.e === v)) r = haDom(v) === "light" && !allume(v) ? await haServ("light", "turn_on", { entity_id: v, color_temp_kelvin: kelvinHeure() }) : await haServ(haDom(v), "toggle", { entity_id: v }); }
    else if (a === "tvOnOff" && tv) r = await haServ("media_player", allume(tv.e) ? "turn_off" : "turn_on", { entity_id: tv.e });
    else if (a === "tvPause" && tv) r = await haServ("media_player", "media_play_pause", { entity_id: tv.e });
    else if (a === "tvVol" && tv) r = await haServ("media_player", v === "plus" ? "volume_up" : "volume_down", { entity_id: tv.e });
    else if (a === "app" && tv) r = await haServ("media_player", "select_source", { entity_id: tv.e, source: v });
    else if (a === "cmd" && tv) { const rm = telecommande(tv); if (rm && /^(up|down|left|right|select|menu|home)$/.test(v)) r = await haServ("remote", "send_command", { entity_id: rm, command: v }); }
    else if (a === "enc") {
      const J = st(joueur), G = groupe();
      if (!joueur || !J || !["playing", "paused"].includes(J.state)) { joueur = v; peint(); return; }
      if (v === joueur) { if (G.length > 1) toast("c'est l'enceinte principale : retirez d'abord les autres"); return; }
      r = G.includes(v) ? await haServ("media_player", "unjoin", { entity_id: v }) : await haServ("media_player", "join", { entity_id: joueur, group_members: [v] });
    }
    else if (a === "suite" && joueur && /^(track|album|playlist)$/.test(t)) { r = await haServ("music_assistant", "play_media", { entity_id: joueur, media_id: v, media_type: t, enqueue: "next" }); if (r && r.ok) toast("Ajouté à la suite"); setTimeout(faLit, 1500); }
    else if (a === "joue" && joueur && /^(playlist|album|track|artist)$/.test(t)) r = await haServ("music_assistant", "play_media", { entity_id: joueur, media_id: v, media_type: t, enqueue: "replace" });
    else if (a === "joueAlea" && joueur && /^(album|playlist)$/.test(t)) { r = await haServ("music_assistant", "play_media", { entity_id: joueur, media_id: v, media_type: t, enqueue: "replace" }); await new Promise(z => setTimeout(z, 700)); const s = await haServ("media_player", "shuffle_set", { entity_id: joueur, shuffle: true }); if (r && r.ok) r = s; }
    else if (joueur && a === "alea") { const S = st(joueur); r = await haServ("media_player", "shuffle_set", { entity_id: joueur, shuffle: !(S && S.attributes && S.attributes.shuffle === true) }); }
    else if (joueur && a === "pause") r = await haServ("media_player", "media_play_pause", { entity_id: joueur });
    else if (joueur && a === "suiv") r = await haServ("media_player", "media_next_track", { entity_id: joueur });
    else if (joueur && a === "prec") r = await haServ("media_player", "media_previous_track", { entity_id: joueur });
    else if (a === "vol") {
      const pc = x => Math.max(0, Math.min(1, x / 100)), G = groupe();
      if (t === "*") { const B = baseVol || { v0: +v, m: {} }, dl = (+v || 0) - B.v0; for (const e of G) r = await haServ("media_player", "volume_set", { entity_id: e, volume_level: pc((B.m[e] != null ? B.m[e] : volDe(e)) + dl) }); }
      else { const e = G.includes(t) ? t : joueur; if (e) r = await haServ("media_player", "volume_set", { entity_id: e, volume_level: pc(+v || 0) }); }
    }
    if (r && !r.ok) toast("Home Assistant n'a pas pu : " + haErrCourt(r));
    setTimeout(lit, a === "cmd" ? 1500 : 900);
  }
  function css(){
    if (document.getElementById("mnHaCss")) return;
    const s = document.createElement("style"); s.id = "mnHaCss";
    s.textContent = `
#mnLay .mnPan.np{background:rgba(0,0,0,.12)}
#mnLay .mnPan.np .mnPanIn{width:min(560px,92vw);text-align:center;background:rgba(10,18,32,.28)}
#mnLay .mnPan .npc{width:min(380px,70vw,30vh);aspect-ratio:1;margin:0 auto 12px;border-radius:20px;background:rgba(255,255,255,.06) center/cover no-repeat;display:grid;place-items:center;box-shadow:0 24px 60px rgba(0,0,0,.5)}
#mnLay .mnPan .npc svg{width:64px;height:64px;fill:none;stroke:#2eb8c4;stroke-width:1.4}
#mnLay .mnPan h3.npt{margin:0;font-size:24px}
#mnLay .mnPan .nps{font-size:14px;color:var(--mut);margin:4px 0 14px}
#mnLay .mnPan .npb{height:5px;border-radius:3px;background:rgba(255,255,255,.14);overflow:hidden}
#mnLay .mnPan .npf{height:100%;background:#2eb8c4}
#mnLay .mnPan .npd{display:flex;justify-content:space-between;font-size:12px;color:var(--mut);margin-top:4px}
#mnLay .mnPan.np .mnChips{justify-content:center}
#mnLay .mnPan .rq{display:flex;gap:8px;margin-bottom:10px}
#mnLay .mnPan .rq input{flex:1;min-width:0;padding:10px 14px;border-radius:999px;border:1px solid rgba(255,255,255,.2);background:rgba(255,255,255,.05);color:var(--fg);font-size:15px;font-family:inherit}
#mnLay .mnPan .rq button,#mnLay .mnPan .rr .pl{padding:8px 14px;border-radius:999px;border:1px solid rgba(255,255,255,.16);color:var(--mut);background:transparent;font-size:14px}
#mnLay .mnPan .rr{display:flex;align-items:center;gap:8px;margin-bottom:6px}
#mnLay .mnPan .rr>button:first-child{flex:1;min-width:0;display:flex;align-items:center;gap:12px;text-align:left;border:0;background:transparent;color:var(--fg);padding:4px}
#mnLay .mnPan .rr .im{width:44px;height:44px;flex:none;border-radius:8px;background:rgba(255,255,255,.06) center/cover no-repeat;display:grid;place-items:center}
#mnLay .mnPan .rr .n{display:block;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnPan .rr small{display:block;font-size:12px;color:var(--mut)}
#mnLay .mnChips{display:flex;flex-wrap:wrap;gap:8px;margin-top:6px}
#mnLay .mnChips button,#mnLay .mnPan .apps button{padding:8px 14px;border-radius:999px;border:1px solid rgba(255,255,255,.16);color:var(--mut);font-size:14px;background:transparent}
#mnLay .mnChips button.on,#mnLay .mnPan .apps button.on{border-color:rgba(214,158,58,.85);color:#f2cd82;box-shadow:0 0 14px rgba(214,158,58,.25)}
body.maison #hint{opacity:0}
#mnLay .mnTuiles{display:flex;flex-direction:column;gap:12px;min-width:0}
#mnLay .mnTuile{flex:1 1 0;flex-direction:row;align-items:center;gap:14px;min-height:48px;padding:10px 18px;cursor:pointer}
#mnLay .mnTuile svg{width:30px;height:30px;flex:none;fill:none;stroke:#9fd8de;stroke-width:1.5;stroke-linecap:round;stroke-linejoin:round}
#mnLay .mnTuile.on{border-color:rgba(214,158,58,.7)}
#mnLay .mnTuile.on svg{stroke:#f2cd82;filter:drop-shadow(0 0 8px rgba(214,158,58,.6))}
#mnLay .mnTuile .tx{min-width:0}
#mnLay .mnTuile b{display:block;font-weight:400;font-size:17px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnTuile em{display:block;font-style:normal;font-size:13px;color:var(--mut);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnTuile.on em{color:#f2cd82}
#mnLay .mnPan{position:fixed;inset:0;z-index:60;display:none;align-items:center;justify-content:center;background:rgba(0,0,0,.38);pointer-events:auto}
#mnLay .mnPan.on{display:flex}
#mnLay .mnPanIn{position:relative;width:min(880px,88vw);max-height:84vh;overflow:auto;padding:26px 30px;border-radius:28px;background:rgba(10,18,32,.45);border:1px solid rgba(255,255,255,.22);box-shadow:inset 0 1px 0 rgba(255,255,255,.3),0 30px 80px rgba(0,0,0,.45);-webkit-backdrop-filter:blur(18px);backdrop-filter:blur(18px);color:var(--fg);text-align:left}
#mnLay .mnPan h3{margin:0 0 18px;font-weight:300;font-size:26px}
#mnLay .mnPan i{display:block;font-style:normal;font-size:12px;letter-spacing:.16em;text-transform:uppercase;color:#9fd8de;margin:6px 0 10px}
#mnLay .mnPan button{font:inherit;cursor:pointer}
#mnLay .mnPan .x{position:absolute;top:16px;right:18px;width:42px;height:42px;border-radius:50%;border:1px solid rgba(255,255,255,.16);color:var(--mut);background:transparent;font-size:16px}
#mnLay .mnPan .vide{font-size:14px;color:var(--mut);margin:8px 0}
#mnLay .mnPan .aide{font-size:12px;color:var(--mut);margin:8px 0 0}
#mnLay .mnPan .lgr{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:14px}
#mnLay .mnPan .lp{display:flex;flex-direction:column;align-items:flex-start;gap:8px;padding:18px;border-radius:20px;border:1px solid rgba(255,255,255,.16);background:rgba(255,255,255,.04);color:var(--fg);text-align:left}
#mnLay .mnPan .lp svg{width:36px;height:36px;fill:none;stroke:#9fd8de;stroke-width:1.5;stroke-linecap:round;stroke-linejoin:round}
#mnLay .mnPan .lp.on{border-color:rgba(214,158,58,.8);background:rgba(214,158,58,.12);box-shadow:0 0 24px rgba(214,158,58,.22)}
#mnLay .mnPan .lp.on svg{stroke:#f2cd82;filter:drop-shadow(0 0 8px rgba(214,158,58,.6))}
#mnLay .mnPan .lp b{font-weight:400;font-size:18px}
#mnLay .mnPan .lp em{font-style:normal;font-size:13px;color:var(--mut)}
#mnLay .mnPan .lp.on em{color:#f2cd82}
#mnLay .mnPan .lc{display:flex;flex-direction:column;gap:8px}
#mnLay .mnPan .lc input[type=range],#mnLay .mnPan .lgl input[type=range]{margin:0 4px;accent-color:#d69e3a}
#mnLay .mnPan .lc input[type=color],#mnLay .mnPan .lgl input[type=color]{width:40px;height:40px;padding:0;border:none;border-radius:50%;background:none;cursor:pointer}
#mnLay .mnPan input[type=color]::-webkit-color-swatch-wrapper{padding:0}
#mnLay .mnPan input[type=color]::-webkit-color-swatch{border:1px solid rgba(255,255,255,.3);border-radius:50%}
#mnLay .mnPan .lgl{display:flex;align-items:center;gap:12px;margin:14px 0 6px;font-size:14px;color:var(--mut)}
#mnLay .mnPan .amb{margin-top:14px}
#mnLay .mnPan .amb button.vide{opacity:.4}
#mnLay .mnPan .amb button.del{font-size:12px;opacity:.7}
#mnLay .mnPan .lt{display:flex;gap:16px;align-items:center}
#mnLay .mnPan .ph{width:72px;height:72px;flex:none;border-radius:14px;background:rgba(255,255,255,.06) center/cover no-repeat;display:grid;place-items:center}
#mnLay .mnPan .ph svg,#mnLay .mnPan .im svg{width:30px;height:30px;fill:none;stroke:#2eb8c4;stroke-width:1.5;stroke-linecap:round;stroke-linejoin:round}
#mnLay .mnPan .lt b{display:block;font-weight:400;font-size:18px}
#mnLay .mnPan .lt span{font-size:13px;color:var(--mut)}
#mnLay .mnPan .pw{margin-left:auto;width:54px;height:54px;border-radius:50%;border:1px solid rgba(255,255,255,.2);background:transparent;color:var(--mut);font-size:22px}
#mnLay .mnPan .pw.on{border-color:rgba(214,158,58,.85);color:#f2cd82;box-shadow:0 0 18px rgba(214,158,58,.3)}
#mnLay .mnPan .tvz{display:flex;gap:40px;align-items:center;justify-content:center;margin:24px 0 8px}
#mnLay .mnPan .pad{position:relative;width:214px;height:214px;flex:none;border-radius:50%;border:1px solid rgba(255,255,255,.16);background:rgba(255,255,255,.04)}
#mnLay .mnPan .pad button{position:absolute;width:64px;height:64px;border-radius:50%;background:transparent;border:0;color:var(--fg);font-size:18px}
#mnLay .mnPan .pad .u{top:2px;left:75px}#mnLay .mnPan .pad .d{bottom:2px;left:75px}#mnLay .mnPan .pad .l{left:2px;top:75px}#mnLay .mnPan .pad .r{right:2px;top:75px}
#mnLay .mnPan .pad .ok{left:63px;top:63px;width:88px;height:88px;border:1px solid rgba(255,255,255,.22);background:rgba(255,255,255,.07);font-size:16px}
#mnLay .mnPan .cote{display:flex;flex-direction:column;gap:22px}
#mnLay .mnPan .ctl{display:flex;justify-content:center;align-items:center;gap:18px;margin:14px 0 6px}
#mnLay .mnPan .ctl button{width:50px;height:50px;border-radius:50%;border:1px solid rgba(255,255,255,.16);color:var(--fg);background:transparent;font-size:17px}
#mnLay .mnPan .ctl .gros{width:62px;height:62px;background:rgba(46,184,196,.85);border:0;color:#021013;font-size:20px}
#mnLay .mnPan .vl{font-size:13px;color:var(--mut);min-width:64px;text-align:center}
#mnLay .mnPan .apps{display:flex;flex-wrap:wrap;gap:8px;margin-top:18px}
#mnLay .mnPan .apps .ch{border-style:dashed}
#mnLay svg.ic{width:22px;height:22px;fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round;display:block;margin:auto}
#mnLay svg.ic.pl{fill:currentColor;stroke:none}
#mnLay .gros svg.ic{width:26px;height:26px}
#mnLay .mnPan .pad button svg.ic{width:26px;height:26px}
#mnLay button:has(> svg.ic){display:grid;place-items:center;padding:0;line-height:0}
#mnLay .mnEnCours{position:absolute;left:40px;top:calc(24px + var(--sat));width:250px;padding:16px;border-radius:24px;background:rgba(255,255,255,.012);border:1px solid rgba(255,255,255,.12);-webkit-backdrop-filter:blur(10px);backdrop-filter:blur(10px);pointer-events:auto;text-align:left;color:var(--fg);text-shadow:0 1px 10px rgba(0,0,0,.7);transition:opacity 1.2s}
#mnLay .mnEnCours .pc{width:218px;height:218px;border-radius:16px;background:rgba(255,255,255,.06) center/cover no-repeat;display:grid;place-items:center;box-shadow:0 18px 40px rgba(0,0,0,.45);cursor:pointer}
#mnLay .mnEnCours .pc svg{width:48px;height:48px;fill:none;stroke:#2eb8c4;stroke-width:1.4;stroke-linecap:round;stroke-linejoin:round}
#mnLay .mnEnCours b{display:block;margin-top:12px;font-weight:400;font-size:17px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnEnCours span{display:block;font-size:13px;color:var(--mut);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnEnCours .ctl{display:flex;justify-content:center;align-items:center;gap:16px;margin-top:12px}
#mnLay .mnEnCours .ctl button{width:46px;height:46px;border-radius:50%;border:1px solid rgba(255,255,255,.16);color:var(--fg);background:transparent;font-size:15px;font-family:inherit}
#mnLay .mnEnCours .ctl .gros{width:56px;height:56px;background:rgba(46,184,196,.85);border:0;color:#021013;font-size:18px}
#mnLay .mnEnCours .ctl{gap:10px}
#mnLay .mnEnCours .ctl button.on,#mnLay .mnPan .ctl button.on{border-color:rgba(214,158,58,.85);color:#f2cd82;box-shadow:0 0 14px rgba(214,158,58,.25)}
body.maison.mnVeille:not(.mnReveil) #mnLay .mnEnCours{opacity:.35}
body.maison.mnNp #mnLay .mnEnCours,body.maison.mnNp #mnLay .mnDe,body.maison.tiroir-ouvert #mnLay .mnEnCours,body.maison.tiroir-ouvert #mnLay .mnCards,body.maison.tiroir-ouvert #mnLay .mnNuit{opacity:0!important;pointer-events:none!important}
#mnLay .mnEnCours,#mnLay .mnEnCours .pc{transition:opacity 1.2s,width .5s,height .5s}
html:has(body.maison),body.maison{height:100%;min-height:0!important;overflow:hidden}
body.maison{box-sizing:border-box}
body.maison #alt{display:none}
body.mnDiscret #mnLay .mnCards{align-items:end}
body.mnDiscret #mnLay .mnCards>.mnCard{min-height:0;padding:11px 18px;justify-content:center}
body.mnDiscret #mnLay .mnCards>.mnCard span{display:none}
body.mnDiscret #mnLay .mnCards>.mnCard i{margin:0}
body.mnDiscret #mnLay .mnEnCours{width:432px}
body.mnDiscret #mnLay .mnEnCours .pc{width:400px;height:400px}
#mnLay .mnPan .vols{display:flex;flex-direction:column;gap:2px;margin:6px 0 10px}
#mnLay .mnPan .vols label{display:grid;grid-template-columns:120px 1fr;align-items:center;gap:12px;font-size:13px;color:var(--mut)}
#mnLay .mnPan .vols label span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnPan .vols .ens{color:#9fd8de;font-size:14px}
#mnLay .mnPan .vols input[type=range]{margin:7px 0}
#mnLay .mnPan .apps .ok{border-color:rgba(46,184,196,.85);color:#9fe3ea}
#mnLay .mnPan .mz{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1.2fr);gap:30px}
#mnLay .mnPan .md{max-height:58vh;overflow:auto}
#mnLay .mnPan input[type=range]{width:100%;accent-color:#2eb8c4;margin:6px 0 14px}
#mnLay .mnPan .bgr{display:grid;grid-template-columns:repeat(auto-fill,minmax(110px,1fr));gap:14px;margin-bottom:18px}
#mnLay .mnPan .bgr button{display:flex;flex-direction:column;gap:6px;background:transparent;border:0;color:var(--fg);text-align:left;padding:0}
#mnLay .mnPan .bgr .im{width:100%;aspect-ratio:1;border-radius:12px;background:rgba(255,255,255,.06) center/cover no-repeat;display:grid;place-items:center}
#mnLay .mnPan .bgr .n{font-size:13px;line-height:1.25;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
#mnLay .mnPan .bgr .bc{display:flex;flex-direction:column;gap:6px}
#mnLay .mnPan .bgr .bc .pl{align-self:flex-start;padding:4px 10px;border-radius:999px;border:1px solid rgba(255,255,255,.16);color:var(--mut);background:transparent;font-size:12px}`;
    document.head.appendChild(s);
  }
  setInterval(() => { if (pan && pan !== "np" && Date.now() - panT > 30e3) ferme(); }, 3000);   // la grande fenêtre se ferme seule après 30 s sans toucher
  setInterval(() => { const T = tvx(), s = T && st(T.e) ? st(T.e).state : ""; if (!document.hidden && (s === "playing" || s === "paused" || Date.now() - lu >= 19e3)) lit(); }, 5e3);   // 22/12/2026 : 5 s quand la télé est en lecture ou en pause, 20 s sinon
  setInterval(npTic, 1000);
  setInterval(() => { if (document.body.classList.contains("maison")) decide(); }, 60e3);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) { rN = 0; lit(); } });
  window.addEventListener("online", () => { rN = 0; lit(); });   // v179 : le Wi-Fi revient (réveil de l'iPad) : on relit tout de suite
  window.addEventListener("pageshow", () => { rN = 0; lit(); });
  window.__mnMaison = { E: () => E, monte(){ css(); lit(); }, decide(){ decide(); }, lit, tv: () => Object.keys(E).length ? tvx() : null, joueurs: () => { const T = tvx(); return { tv: T ? T.e : "", mus: enceintes().map(x => x.e), joueur }; }, image: pochMus, attend: e => !!PIMS[e] && !PIMS[e].u && !PIMS[e].ko, etat: () => ({ noir, pourquoi: window.__mnPourquoi, lu }), lumSnap, lumRestore, ambiance };
})();

/* ---------- v163 · ÉCRAN MAISON : le vrai Nestor, en grand (remplace l'écran recopié des v156 à v162) ----------
   Sur une tablette, le réglage « Écran maison » pose body.maison : c'est l'accueil du téléphone lui-même, même code de dessin,
   mêmes gestes (toucher le rond pour parler, appui long pour la conversation, écrire, coller, le tiroir) ;
   la constellation s'étale sans grossir, et autour : l'heure, la date, la météo, trois cartes en verre.
   Pour le retirer : ce bloc, le CSS mnCss, le réglage mnBox ; CVK et cvR restent à 1. */
(function(){
  const MN_LS = "copilote_maison";
  const large = () => Math.max(screen.width, screen.height) >= 900 && Math.min(screen.width, screen.height) >= 600;   // la taille de l'appareil, pas de la fenêtre
  const on = () => LS.get(MN_LS, "off") === "on" && large();
  let lay = null, tick = 0, wl = null, discret = false, hold = 0, quitT = 0;
  const el = (t, c, txt) => { const e = document.createElement(t); if (c) e.className = c; if (txt != null) e.textContent = txt; return e; };
  const pl = (k, un, plu) => k + " " + (k > 1 ? plu : un);

  function css(){
    if (document.getElementById("mnCss")) return;
    const s = document.createElement("style"); s.id = "mnCss";
    s.textContent = `
body.maison #date,body.maison #spc,body.maison #point,body.maison #glance,body.maison #pasBar,body.maison #cielPop{display:none!important}
body.maison .top{position:fixed;right:14px;bottom:8px;padding:0;z-index:30}
body.maison .top button{opacity:.55}
body.maison .stage{position:relative;z-index:1;height:var(--mnScene, calc(100vh - 250px));padding-top:var(--mnHaut, 60px);justify-content:flex-start}
body.maison .ring{width:calc(168px * var(--ckr, 1));height:calc(168px * var(--ckr, 1))}
body.maison .cielJourSvg .cLab{font-size:14px}
body.maison .cielJourSvg .fH{font-size:13px}
body.maison .hint{font-size:16px;margin-top:var(--mnHintM, 40px);text-shadow:0 1px 10px var(--bg)}
body.maison .alt{text-shadow:0 1px 10px var(--bg)}
body.maison .alt{font-size:15px;gap:34px}
body.maison .tiroir{left:50%;right:auto;width:min(760px,100vw);margin-left:calc(min(760px,100vw) / -2);height:calc(100vh - var(--sat) - 150px)}
body.maison.tiroir-ouvert #mnLay .mnCards,body.maison.tiroir-ouvert #mnLay .mnNuit{opacity:0;pointer-events:none}
#mnLay{position:fixed;inset:0;z-index:23;pointer-events:none;color:var(--fg);font-family:inherit}
#mnLay .mnClock{position:absolute;right:40px;top:calc(14px + var(--sat));text-align:right;font-size:96px;font-weight:200;letter-spacing:-.02em;line-height:1;pointer-events:auto;transition:color 1.5s,opacity 1.5s}
#mnLay .mnTop{position:absolute;right:40px;top:calc(118px + var(--sat));text-align:right}
#mnLay .mnDate{font-size:23px;font-weight:300}
#mnLay .mnMet{font-size:17px;font-weight:300;color:var(--mut);margin-top:6px}
#mnLay .mnCards{position:absolute;left:40px;right:40px;bottom:calc(96px + var(--sab));display:grid;grid-template-columns:repeat(3,1fr);gap:18px;pointer-events:auto;transition:opacity 1.2s}
#mnLay .mnCard{text-align:left;font:inherit;color:inherit;display:flex;flex-direction:column;gap:7px;padding:16px 20px;min-height:118px;border-radius:20px;background:rgba(255,255,255,.10);border:1px solid rgba(255,255,255,.6);box-shadow:inset 0 1px 0 rgba(255,255,255,.55);-webkit-backdrop-filter:blur(3px) saturate(1.15);backdrop-filter:blur(3px) saturate(1.15);text-shadow:0 1px 10px rgba(255,255,255,.75)}
body.nuit #mnLay .mnCard{background:rgba(255,255,255,.012);border-color:rgba(255,255,255,.11);box-shadow:inset 0 1px 0 rgba(255,255,255,.07);text-shadow:0 1px 10px rgba(0,0,0,.7)}
#mnLay .mnClock,#mnLay .mnTop{text-shadow:0 1px 14px var(--bg)}
body.maison .tiroir{-webkit-backdrop-filter:blur(calc(1px + 7px * var(--tp))) saturate(1.15);backdrop-filter:blur(calc(1px + 7px * var(--tp))) saturate(1.15);background:rgba(255,255,255,.008)}
body.maison .tiroir::before{opacity:calc(.008 + .05 * var(--tp))}
body.maison .tiroir .t-corps,body.maison .tiroir .t-poignee{text-shadow:0 1px 10px var(--bg)}
body.maison .tiroir-fond{background:transparent}
body.maison .mask{background:rgba(0,0,0,.10)}
body.maison .sheet{background:color-mix(in srgb, var(--sheet) 40%, transparent);-webkit-backdrop-filter:blur(10px) saturate(1.2);backdrop-filter:blur(10px) saturate(1.2)}
#mnLay .mnCard i{font-style:normal;font-size:12px;letter-spacing:.16em;text-transform:uppercase;margin-bottom:3px}
#mnLay .mnCard span{font-size:19px;font-weight:300;line-height:1.3;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
#mnLay .mnCard em{font-style:normal;color:var(--mut);font-size:.82em;white-space:nowrap}
#mnLay .mnCard.alerte{border-color:rgba(236,95,95,.6);background:rgba(120,30,36,.16)}
#mnLay .mnTem{position:absolute;left:16px;bottom:calc(10px + var(--sab));font-size:11px;letter-spacing:.05em;color:var(--mut);opacity:.6;max-width:30vw}
#mnLay .mnBtns{position:absolute;right:64px;bottom:calc(8px + var(--sab));display:flex;gap:6px;pointer-events:auto}
#mnLay .mnBtns button{min-width:40px;height:40px;border-radius:999px;color:var(--mut);opacity:.55;font-size:13px;letter-spacing:.3px;padding:0 8px}
#mnLay .mnBtns button.on{opacity:1;color:var(--fg)}
#mnLay .mnNuit{position:absolute;left:0;right:0;bottom:calc(120px + var(--sab));text-align:center;font-size:19px;font-weight:300;color:var(--mut);opacity:0;transition:opacity 1.5s}
body.maison.mnVeille .stage{opacity:.4;transition:opacity 1.5s}
#mnDecor,#mnAnim{transition:opacity 2s}
body.maison.mnVeille #mnDecor,body.maison.mnVeille #mnAnim{opacity:.55}
html:has(body.maison),body.maison{background:#010309!important}
body.maison #ciel{display:none}
body.maison.mnNoire #mnLay .mnCard{background:rgba(255,255,255,.008);border-color:rgba(255,255,255,.08)}
body.maison.mnVeille.mnReveil .stage{opacity:1}
body.maison.mnVeille.mnReveil #mnLay .mnCards{opacity:1;pointer-events:auto}
body.maison.mnVeille.mnReveil #mnLay .mnNuit{opacity:0}
body.maison:has(#acts.show) #mnLay .mnCards,body.maison:has(.sheet.show) #mnLay .mnCards,body.maison:has(#acts.show) #mnLay .mnNuit{opacity:0;pointer-events:none}
body.maison:has(#acts.show) .stage{opacity:1}
body.maison:has(#acts.show) .tiroir{opacity:0;pointer-events:none}
body.maison.mnVeille #mnLay .mnCards{opacity:0;pointer-events:none}
body.maison.mnVeille #mnLay .mnClock{color:var(--mut)}
body.maison.mnVeille #mnLay .mnNuit{opacity:1}`;
    document.head.appendChild(s);
  }

  /* la place : la constellation et son arc remplissent le haut, les cartes et le tiroir le bas */
  function echelle(){
    const W = window.innerWidth, H = window.innerHeight;
    const k = Math.max(1, Math.min(1.7, (H * .23) / 154, (W * .2) / 154));   // v166 : la taille du cœur du fond d'écran, un peu plus grande
    CVK = Math.round(k * 100) / 100; cvR = (1 + (CVK - 1) * .32) / CVK;
    const rk = CVK, kf = Math.max(W / 2340, H / 1080), cy = Math.round(Math.max(H * .22, (1080 - 840) * kf, 154 * CVK * .9 + 8)), cartes = lay ? lay.querySelector(".mnCards") : null;
    const haut = cartes && cartes.offsetHeight ? cartes.getBoundingClientRect().top : H - 230;
    const pad = Math.round(cy - 84 * rk), hint = Math.max(12, Math.round(haut - 66 - (pad + 168 * rk)));
    const r = document.documentElement.style;
    r.setProperty("--ck", CVK); r.setProperty("--ckr", rk); r.setProperty("--mnHaut", pad + "px");
    r.setProperty("--mnScene", Math.round(haut - 4) + "px"); r.setProperty("--mnHintM", hint + "px");
  }
  // l'arc suit : même dôme qu'au téléphone, à l'échelle
  { const f = cielGeo; cielGeo = function(){
      const G = f.apply(this, arguments); if (!G || !document.body.classList.contains("maison")) return G;
      const rx = Math.min(G.W / 2 - 30, 196 * CVK), ry = Math.max(80, Math.min(rx * 1.02, G.cy - 40));
      return Object.assign(G, { rx, ry, P0: { x: G.cx - rx, y: G.cy }, P2: { x: G.cx + rx, y: G.cy } });
    }; }
  // les petits astres (veille, parole, proches) passent sous la date
  { const f = cielPeint; cielPeint = function(){
      const r = f.apply(this, arguments);
      try { if (document.body.classList.contains("maison")) { const sv = $("cielJour"); if (sv) sv.remove(); } } catch (e) {}   // v166 : l'arc du jour reste sur le téléphone
      return r;
    }; }
  // l'accueil du téléphone rétrécit la constellation quand la place manque : pas ici, la place est prévue
  { const f = tiroirAjuste; tiroirAjuste = function(){ if (document.body.classList.contains("maison")) return; return f.apply(this, arguments); }; }
  { const f = applyVisual; applyVisual = function(){ const r = f.apply(this, arguments); if (document.body.classList.contains("maison")) glowRGB = "46,184,196"; return r; }; }   // v166 : la teinte du fond d'écran
  { const f = nuitMode; nuitMode = function(){ return document.body.classList.contains("maison") ? "on" : f.apply(this, arguments); }; }   // v166 : le fond est sombre, les fenêtres suivent

  function meteo(){
    const c = LS.get("copilote_meteo", null); if (!c || !c.d || !c.d.time) return "";
    const k = c.d.time.indexOf(today()); if (k < 0) return "";
    let now = ""; if (c.h && c.h.time) { const j = c.h.time.indexOf(today() + "T" + pad(new Date().getHours()) + ":00"); if (j >= 0) now = Math.round(c.h.temperature_2m[j]) + "° · "; }
    return now + String(METEO_CODE(c.d.weather_code[k]) || "") + " · " + Math.round(c.d.temperature_2m_min[k]) + " à " + Math.round(c.d.temperature_2m_max[k]) + "°";
  }
  // l'iPad va chercher la météo lui-même (le téléphone, lui, ne la prépare que pour ses briefs)
  async function meteoCharge(){
    const c = LS.get("copilote_meteo", null);
    if (c && c.at && Date.now() - c.at < 3600e3) return;
    try {
      const home = typeof jvMaisonLieu === "function" ? jvMaisonLieu() : null, g = home && home.g ? home.g : JV_CENTRE;
      const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${g.lat.toFixed(2)}&longitude=${g.lon.toFixed(2)}&hourly=temperature_2m,precipitation_probability,wind_speed_10m&daily=temperature_2m_min,temperature_2m_max,precipitation_probability_max,weather_code&timezone=Europe%2FParis&forecast_days=3`);
      const j = await r.json(); if (j.daily) LS.set("copilote_meteo", { at: Date.now(), d: j.daily, h: j.hourly, pk: g.lat.toFixed(2) + "," + g.lon.toFixed(2) });
    } catch (e) {}
  }

  function taches(){
    const out = { jour: [], plus: [], retard: [] }, t = today();
    for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
      if (i.done || isList(i) || isMemo(i)) continue;
      const b = bucket(i), x = { t: i.title || "", h: i.time || "", d: i.due || "", u: i.u || 1 };
      if (i.due && i.due < t) out.retard.push(x);
      else if (["now", "today", "matin", "aprem", "soir"].includes(b)) out.jour.push(x);
      else if (b === "demain" || b === "semaine") out.plus.push(x);
    }
    const cmp = (a, b) => (a.h || "99").localeCompare(b.h || "99") || (b.u - a.u);
    out.jour.sort(cmp); out.plus.sort((a, b) => (a.d || "9").localeCompare(b.d || "9") || cmp(a, b)); out.retard.sort(cmp);
    return out;
  }
  const carte = (cls, couleur, lib, lignes) => {
    const c = el("button", "mnCard " + (cls || "")); const i = el("i", "", lib); i.style.color = couleur; c.append(i);
    for (const l of lignes) { const sp = el("span", "", l.t); if (l.x) sp.append(" ", el("em", "", l.x)); c.append(sp); }
    c.onclick = () => { try { tiroirOuvre(); } catch (e) {} };
    return c;
  };

  function peint(){
    if (!lay) return;
    const n = new Date();
    lay.querySelector(".mnClock").textContent = pad(n.getHours()) + ":" + pad(n.getMinutes());
    lay.querySelector(".mnDate").textContent = WD[n.getDay()] + " " + n.getDate() + " " + MO[n.getMonth()];
    lay.querySelector(".mnMet").textContent = meteo();
    const hm = n.getHours() * 60 + n.getMinutes();
    document.body.classList.toggle("mnVeille", hm >= 23 * 60 || hm < 6 * 60 + 30);
    const T = taches(), colis = colisOpen().length, g = lay.querySelector(".mnCards"), garde = g.querySelector(".mnTuiles"); g.textContent = "";
    const hHr = x => x.h ? filHFr(x.h) : "";
    if (T.retard.length) g.append(carte("alerte", "#ff8c8c", "En retard", discret ? [{ t: pl(T.retard.length, "chose", "choses") }] : T.retard.slice(0, 2).map(x => ({ t: x.t, x: dayLab(x.d) }))));
    else g.append(carte("", "#d69e3a", "À faire", T.jour.length ? (discret ? [{ t: pl(T.jour.length, "chose aujourd'hui", "choses aujourd'hui") }] : T.jour.slice(0, 2).map(x => ({ t: x.t, x: hHr(x) }))) : [{ t: "Rien de prévu aujourd'hui" }]));
    g.append(carte("", "#2eb8c4", "À ne pas oublier", T.plus.length ? (discret ? [{ t: pl(T.plus.length, "chose à venir", "choses à venir") }] : T.plus.slice(0, 2).map(x => ({ t: x.t, x: dayLab(x.d) + (x.h ? " · " + hHr(x) : "") }))) : [{ t: "Rien à l'horizon" }]));
    g.append(carte("", "#86a5ab", "À surveiller", T.retard.length && T.jour.length ? [{ t: pl(T.jour.length, "chose aujourd'hui", "choses aujourd'hui") }].concat(colis ? [{ t: pl(colis, "colis à récupérer", "colis à récupérer") }] : []) : [{ t: colis ? pl(colis, "colis à récupérer", "colis à récupérer") : "Rien à surveiller" }]));
    if (garde) g.append(garde);   // v170 : la colonne Maison n'est plus effacée à chaque passage
    // la nuit : une seule ligne, le premier rendez-vous de la journée qui vient
    const dm = new Date(); dm.setDate(dm.getDate() + (n.getHours() >= 6 ? 1 : 0));
    const dl = ymd(dm), tm = []; for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (!i.done && !isList(i) && !isMemo(i) && i.due === dl && i.time) tm.push(i);
    tm.sort((a, b) => a.time.localeCompare(b.time));
    lay.querySelector(".mnNuit").textContent = tm.length && !discret ? (n.getHours() >= 6 ? "Demain, " : "Aujourd'hui, ") + filHFr(tm[0].time) + " · " + tm[0].title : "";
    lay.querySelector(".mnTem").textContent = typeof window.__mnTemoin === "function" ? window.__mnTemoin() : "";
  }

  async function veilleEcran(){ try { if (navigator.wakeLock && !wl && !document.hidden) { wl = await navigator.wakeLock.request("screen"); wl.addEventListener("release", () => { wl = null; }); } } catch (e) { wl = null; } }
  function quitte(){ LS.set(MN_LS, "off"); maj(); }
  let reveilT = 0;   // v167 : la nuit, un toucher fait revenir les cartes une minute
  function reveil(e){ if (!lay || !document.body.classList.contains("mnVeille") || (e.target.closest && e.target.closest("#ring,.mnBtns,.mnClock"))) return; document.body.classList.add("mnReveil"); clearTimeout(reveilT); reveilT = setTimeout(() => document.body.classList.remove("mnReveil"), 60000); }

  function monte(){
    if (lay) return;
    css(); LS.set("copilote_recepteur", "on"); try { window.__recepteurFige && window.__recepteurFige(); } catch (e) {}
    try { if (!jourVue()) jourMets(true); } catch (e) {}
    echelle(); document.body.classList.add("maison"); try { nuitMaj(true); } catch (e) {} try { window.__mnFond.monte(); } catch (e) {} cvStarK = .62; try { applyVisual(); } catch (e) {} try { window.__mnSalon.monte(); } catch (e) {} try { window.__mnMaison.monte(); } catch (e) {}
    lay = el("div"); lay.id = "mnLay";
    const top = el("div", "mnTop"); top.append(el("div", "mnDate"), el("div", "mnMet"));
    const btns = el("div", "mnBtns"), bD = el("button", "", "discret"), bX = el("button", "", "✕");
    bD.title = "mode discret"; bX.title = "quitter l'écran maison (deux appuis)";
    bD.onclick = () => { discret = !discret; bD.classList.toggle("on", discret); document.body.classList.toggle("mnDiscret", discret); peint(); };
    bX.onclick = () => { if (quitT) { clearTimeout(quitT); quitT = 0; quitte(); } else { bX.textContent = "?"; bX.classList.add("on"); quitT = setTimeout(() => { quitT = 0; bX.textContent = "✕"; bX.classList.remove("on"); }, 2500); } };
    btns.append(bD, bX);
    lay.append(el("div", "mnClock"), top, el("div", "mnCards"), el("div", "mnNuit"), el("div", "mnTem"), btns);
    const ck = lay.querySelector(".mnClock");   // appui long sur l'heure : quitter
    ck.addEventListener("pointerdown", () => { hold = setTimeout(quitte, 1500); });
    ["pointerup", "pointerleave", "pointercancel"].forEach(ev => ck.addEventListener(ev, () => clearTimeout(hold)));
    document.body.appendChild(lay);
    document.addEventListener("pointerup", reveil, true);
    try { cvDpr = 0; cvInit(); cielPeint(); } catch (e) {}
    peint(); echelle(); try { cvDpr = 0; cielPeint(); } catch (e) {} meteoCharge().then(peint);
    tick = setInterval(() => { try { peint(); meteoCharge(); } catch (e) {} }, 20000);
    veilleEcran();
    window.addEventListener("resize", redim);
  }
  function redim(){ if (!lay) return; echelle(); try { cvDpr = 0; cielPeint(); } catch (e) {} }
  function demonte(){
    if (!lay) return;
    clearInterval(tick); window.removeEventListener("resize", redim); document.removeEventListener("pointerup", reveil, true); document.body.classList.remove("mnReveil", "mnNoire");
    try { if (wl) wl.release(); } catch (e) {} wl = null;
    lay.remove(); lay = null; document.body.classList.remove("maison", "mnVeille"); try { window.__mnFond.demonte(); } catch (e) {} try { nuitMaj(true); } catch (e) {} cvStarK = 1; try { applyVisual(); } catch (e) {}
    CVK = 1; cvR = 1; cvDpr = 0; ["--ck", "--mnBas", "--mnHaut"].forEach(k => document.documentElement.style.removeProperty(k));
    try { cielPeint(); } catch (e) {}
  }
  function maj(){
    if (on()) monte(); else demonte();
    const sl = document.getElementById("mnSl"); if (sl) sl.querySelectorAll("button[data-v]").forEach(b => b.classList.toggle("on", b.dataset.v === (LS.get(MN_LS, "off") === "on" ? "on" : "off")));
  }
  document.addEventListener("visibilitychange", () => { if (!document.hidden && lay) { veilleEcran(); peint(); } });
  if (!large() && LS.get(MN_LS, "off") === "on") LS.set(MN_LS, "off");   // un téléphone n'est jamais bloqué dans ce mode
  { const g = document.getElementById("mnBox"); if (g && !large()) g.remove(); }
  const sl = document.getElementById("mnSl");
  if (sl) sl.onclick = e => { const b = e.target.closest("button[data-v]"); if (!b) return; LS.set(MN_LS, b.dataset.v); maj(); try { vib(8); } catch (e2) {} };
  window.__maisonMaj = maj; window.__maisonPeint = () => lay && peint();
  maj();
})();

/* ---------- v163 · synchro avec l'écran maison, dans les deux sens (chiffrée, même coffre que la mémoire) ----------
   Le téléphone (l'appli Android) est le seul maître de la liste : il publie tout l'état, en morceaux chiffrés.
   L'écran maison (« récepteur ») le range comme s'il était le sien, et ce que tu y fais repart en « ordres »
   que le téléphone applique à sa prochaine synchro, puis il republie (avec la liste des ordres appliqués). */
const ETAT_ID = { pro: "e7a70000-0000-4000-8000-000000000001", perso: "e7a70000-0000-4000-8000-000000000002", colis: "e7a70000-0000-4000-8000-000000000003" };   // format v157 à v162 : effacé au premier envoi v163
const etatPartId = (sp, n) => "e7a70000-0000-4000-8000-0000000" + (sp === "pro" ? "1" : sp === "perso" ? "2" : "3") + String(n).padStart(4, "0");
const recepteur = () => LS.get("copilote_recepteur", "off") === "on";
const etatPubliant = () => (NATIVE || LS.get("copilote_publie_ici", 0) === 1) && !recepteur();   // seule l'appli du téléphone publie (ou un appareil désigné exprès) : jamais l'écran maison
let etatT = 0, etatSig = {}, etatParts = LS.get("copilote_etat_parts", {}), etatBusy = false;
const ETAT_INFO = LS.get("copilote_etat_info", { envoi: 0, recu: 0, gen: 0, err: "" });
const etatInfoSauve = () => LS.set("copilote_etat_info", ETAT_INFO);
function etatItems(sp){
  const ws = weekStart() - 864e5, all = spaceState(sp).items || [];
  return all.filter(i => i && i.id && !isMemo(i) && (!i.done || (i.doneAt && i.doneAt >= ws)));
}
function etatPaquets(items){
  const L = [], max = 15000; let cur = [], taille = 2;
  for (let i of items) {
    let t = TE.encode(JSON.stringify(i)).length;
    if (t > 6000) { i = Object.assign({}, i); for (const k of Object.keys(i)) if (typeof i[k] === "string" && i[k].length > 1500) i[k] = i[k].slice(0, 1500); t = TE.encode(JSON.stringify(i)).length; if (t > 6000) continue; }
    if (cur.length && taille + t + 1 > max) { L.push(cur); cur = []; taille = 2; }
    cur.push(i); taille += t + 1;
  }
  if (cur.length) L.push(cur);
  return L;
}
async function etatPublie(force){
  if (!MEM.key || !etatPubliant() || etatBusy) return;
  etatBusy = true;
  try {
    const gen = Date.now(), faits = LS.get("copilote_ordres_faits", []).slice(-80), rows = [], forget = [];
    for (const sp of ["pro", "perso"]) {
      const items = etatItems(sp), sig = JSON.stringify(items) + "|" + faits.join(",");
      if (!items.length || (!force && sig === etatSig[sp])) continue;   // une liste vide ne remplace jamais l'état du coffre
      const P = etatPaquets(items);
      for (let n = 0; n < P.length; n++) rows.push(await memSeal(etatPartId(sp, n), { k: "etat", v: 2, sp, gen, part: n, parts: P.length, items: P[n], faits }));
      for (let n = P.length; n < (etatParts[sp] || 0); n++) forget.push(etatPartId(sp, n));
      etatParts[sp] = P.length; etatSig[sp] = sig;
    }
    const colis = COLIS.filter(c => c.st === "dispo" || c.st === "route").slice(0, 80), sc = JSON.stringify(colis);
    if (force || sc !== etatSig.colis) { rows.push(await memSeal(etatPartId("colis", 0), { k: "etat", v: 2, sp: "colis", gen, part: 0, parts: 1, colis })); etatSig.colis = sc; }
    if (!LS.get("copilote_etat_v2", 0)) forget.push(ETAT_ID.pro, ETAT_ID.perso, ETAT_ID.colis);
    if (!rows.length && !forget.length) return;
    if (rows.length) await rowsPut(rows);
    if (forget.length) await rowsDel(forget).catch(() => {});
    await memQ(q => { for (const r of rows) if (!q.w.includes(r.id)) q.w.push(r.id); q.w = q.w.filter(id => !forget.includes(id)); for (const id of forget) if (!q.o.includes(id)) q.o.push(id); });
    LS.set("copilote_etat_parts", etatParts); LS.set("copilote_etat_v2", 1);
    ETAT_INFO.envoi = gen; etatInfoSauve();
    memSync();
  } catch (e) { ETAT_INFO.err = String((e && e.message) || e).slice(0, 80); etatInfoSauve(); }
  finally { etatBusy = false; }
}
const etatPlus = (ms) => { if (!etatPubliant()) return; clearTimeout(etatT); etatT = setTimeout(() => { etatPublie().catch(() => {}); }, ms == null ? 1500 : ms); };
{ const f = schedulePushSync; schedulePushSync = function(){ try { etatPlus(); ordresPlus(); } catch (e) {} return f.apply(this, arguments); }; }
{ const f = saveColis; try { saveColis = function(){ try { etatPlus(); } catch (e) {} return f.apply(this, arguments); }; } catch (e) {} }
// le téléphone envoie aussi en repartant en arrière-plan (sans attendre), au retour, et vérifie toutes les 5 min
document.addEventListener("visibilitychange", () => { if (!etatPubliant()) return; if (document.hidden) { clearTimeout(etatT); etatPublie().catch(() => {}); } else { etatPlus(800); memSync(); } });
setInterval(() => { if (etatPubliant() && !document.hidden) { etatPlus(0); } }, 5 * 60e3);
setInterval(() => { if (!document.hidden && MEM.tok && (etatPubliant() || recepteur())) memSync(); }, recepteur() ? 30e3 : 60e3);   // les ordres arrivent au téléphone, l'état arrive à l'écran maison
setTimeout(() => etatPlus(0), 6000);
setTimeout(() => { if (etatPubliant() && MEM.key) etatPublie(true).catch(() => {}); }, 9000);   // au démarrage : un état complet, même s'il n'a pas changé

/* ----- côté écran maison : ranger l'état reçu ----- */
let BASE = {}, etatGenVu = LS.get("copilote_etat_gen", {}), etatAppl = false;
const ORD_LS = "copilote_ordres_attente", ordresAtt = () => LS.get(ORD_LS, []);
const itemsDe = sp => ((sp === SPACE ? (JREEL || S) : LS.get(SKEY(sp), null)) || { items: [] }).items || [];
const baseDe = sp => new Map(itemsDe(sp).map(i => [i.id, JSON.stringify(i)]));
function ordreSur(items, o){
  const k = items.findIndex(i => i.id === o.iid);
  if (o.op === "delete") { if (k >= 0) items.splice(k, 1); }
  else if (o.item && o.item.id === o.iid) { if (k >= 0) items[k] = o.item; else items.unshift(o.item); }
  return items;
}
function etatAssemble(sp){
  if (!MEM.etat) return null;
  const P = [...MEM.etat.values()].filter(o => o && o.v === 2 && o.sp === sp); if (!P.length) return null;
  const gen = Math.max(...P.map(o => o.gen || 0)), G = P.filter(o => o.gen === gen), n = G[0].parts || 1;
  if (new Set(G.map(o => o.part)).size < n) return null;   // incomplet : on attend la suite, l'état d'avant reste
  G.sort((a, b) => a.part - b.part);
  return { gen, faits: G[0].faits || [], items: G.flatMap(o => o.items || []), colis: G[0].colis };
}
function etatApplique(){
  if (!recepteur()) return;
  let att = ordresAtt(), change = false, maxGen = 0;
  for (const sp of ["pro", "perso"]) {
    const e = etatAssemble(sp); if (!e) continue;
    maxGen = Math.max(maxGen, e.gen);
    const avant = att.length; att = att.filter(o => !(o.sp === sp && e.faits.includes(o.id)));   // ce que le téléphone a déjà appliqué
    if (e.gen === etatGenVu[sp] && att.length === avant) continue;
    let items = e.items.map(i => Object.assign({}, i));
    for (const o of att.filter(o => o.sp === sp)) items = ordreSur(items, o);   // ce que tu as fait ici et que le téléphone n'a pas encore pris
    const prev = (sp === SPACE ? S : LS.get(SKEY(sp), null)) || { items: [], doneDays: [] };
    const st = Object.assign({}, prev, { items });
    etatAppl = true;
    try { if (sp === SPACE) S = st; LS.set(SKEY(sp), st); } finally { etatAppl = false; }
    BASE[sp] = baseDe(sp); etatGenVu[sp] = e.gen; change = true;
  }
  const c = etatAssemble("colis");
  if (c && c.gen !== etatGenVu.colis && Array.isArray(c.colis)) { try { COLIS = colisTidy(c.colis); LS.set("tempo_colis", COLIS); } catch (e) {} etatGenVu.colis = c.gen; change = true; }
  LS.set(ORD_LS, att);
  if (change) { LS.set("copilote_etat_gen", etatGenVu); ETAT_INFO.recu = Date.now(); if (maxGen) ETAT_INFO.gen = maxGen; etatInfoSauve(); try { render(); } catch (e) {} try { window.__maisonPeint && window.__maisonPeint(); } catch (e) {} }
}
/* ----- côté écran maison : ce que tu y fais part en ordres (seulement après un geste de ta part : jamais les automatismes) ----- */
let ordT = 0, GESTE = 0;
["pointerdown", "keydown"].forEach(ev => document.addEventListener(ev, () => { GESTE = Date.now(); }, true));
const ordresPlus = () => { if (!recepteur() || etatAppl) return; clearTimeout(ordT); ordT = setTimeout(() => { ordresEnvoie().catch(() => {}); }, 900); };
async function ordresEnvoie(){
  if (!recepteur() || !MEM.key) return;
  const geste = Date.now() - GESTE < 150e3, nouv = [];
  for (const sp of ["pro", "perso"]) {
    const base = BASE[sp] || (BASE[sp] = baseDe(sp)), cur = itemsDe(sp), vus = new Set();
    for (const i of cur) { vus.add(i.id); const j = JSON.stringify(i); if (base.get(i.id) !== j && geste) nouv.push({ sp, op: "upsert", iid: i.id, item: i }); }
    if (geste) for (const id of base.keys()) if (!vus.has(id)) nouv.push({ sp, op: "delete", iid: id });
    BASE[sp] = baseDe(sp);
  }
  if (!nouv.length) return;
  const at = Date.now(), rows = [], att = ordresAtt();
  for (const o of nouv) { const id = uuid4(), x = Object.assign({ k: "ordre", at }, o); rows.push(await memSeal(id, x)); att.push(Object.assign({ id }, x)); }
  await rowsPut(rows);
  await memQ(q => { for (const r of rows) q.w.push(r.id); });
  LS.set(ORD_LS, att.slice(-300));
  memSync();
  try { window.__maisonPeint && window.__maisonPeint(); } catch (e) {}
}
/* ----- côté téléphone : appliquer les ordres reçus ----- */
async function ordresApplique(){
  if (!etatPubliant() || !MEM.ordres || !MEM.ordres.size) return;
  const faits = LS.get("copilote_ordres_faits", []), L = [...MEM.ordres.entries()].sort((a, b) => (a[1].at || 0) - (b[1].at || 0)), touche = new Set(), oublier = [];
  const st = { pro: spaceState("pro"), perso: spaceState("perso") };
  for (const [id, o] of L) {
    MEM.ordres.delete(id); oublier.push(id);
    if (faits.includes(id) || (o.sp !== "pro" && o.sp !== "perso")) continue;
    ordreSur(st[o.sp].items || (st[o.sp].items = []), o); touche.add(o.sp); faits.push(id);
  }
  LS.set("copilote_ordres_faits", faits.slice(-200));
  for (const sp of touche) putSpace(sp, st[sp]);   // rappels, agenda du téléphone et nouvelle publication suivent
  if (oublier.length) { await rowsDel(oublier).catch(() => {}); await memQ(q => { for (const id of oublier) if (!q.o.includes(id)) q.o.push(id); q.w = q.w.filter(id => !oublier.includes(id)); }); }
  if (touche.size) { try { render(); } catch (e) {} etatPlus(300); }
}
{ const f = memSync; memSync = async function(){ const r = await f.apply(this, arguments); try { if (recepteur()) etatApplique(); else await ordresApplique(); } catch (e) {} return r; }; }
// au démarrage de l'écran maison : l'état déjà reçu, tel quel
setTimeout(() => { try { if (recepteur()) { for (const sp of ["pro", "perso"]) if (!BASE[sp]) BASE[sp] = baseDe(sp); etatApplique(); } } catch (e) {} }, 3500);   // jamais par-dessus une base déjà tenue : un changement fait dans les premières secondes partirait sinon à la trappe
/* ----- témoins : ce que chaque appareil sait de l'autre ----- */
const ilya = t => { const s = Math.round((Date.now() - t) / 1000); return s < 60 ? "à l'instant" : s < 3600 ? "il y a " + Math.round(s / 60) + " min" : "à " + filHM(t); };
window.__mnTemoin = () => {
  if (!MEM.key) return "mémoire verrouillée (" + (window.__keyErr || "pas encore ouverte") + ") : phrase secrète dans Réglages > Mémoire";
  const att = ordresAtt().length, g = ETAT_INFO.gen;
  const hm = window.__mnMaison ? window.__mnMaison.etat() : null;
  return (g ? "état du téléphone " + ilya(g) : "en attente du téléphone") + (window.__haErr ? " · maison : " + window.__haErr : hm && hm.lu ? " · maison " + ilya(hm.lu) : "") + (att ? " · " + att + (att > 1 ? " changements" : " changement") + " en route vers le téléphone" : "");
};
function etatStPeint(){
  const e = $("etatSt"); if (!e || !e.offsetParent) return;
  e.textContent = recepteur() ? "Écran maison : " + window.__mnTemoin() + "." : !NATIVE ? "" : ETAT_INFO.envoi ? `Écran maison : tâches envoyées ${ilya(ETAT_INFO.envoi)}${ETAT_INFO.err ? " (dernier souci : " + ETAT_INFO.err + ")" : ""}.` : "";
}
setInterval(etatStPeint, 5000);

/* ---------- v164 · les clés suivent : le téléphone les transmet à l'écran maison par le coffre chiffré ----------
   Clé Claude, clé Mistral, connexion Home Assistant (adresse + jeton). Le serveur ne voit que du chiffré ;
   l'écran maison reprend toujours celles du téléphone (une clé retirée sur le téléphone l'est aussi là-bas). */
const CLES_ID = etatPartId("cles", 0).replace(/^(.{31})3/, "$14");   // e7a70000-0000-4000-8000-000000040000
async function clesPublie(force){
  if (!MEM.key || !etatPubliant()) return;
  let ha = null; try { const c = await haCxLit(); if (c && c.url && c.tok) ha = { url: c.url, tok: c.tok, emp: c.emp || null, at: c.at || 0, ext: c.ext || "" }; } catch (e) {}
  const o = { k: "etat", v: 2, sp: "cles", gen: Date.now(), part: 0, parts: 1, cles: { key: "", mkey: "", net: JV_NET.cle || "", tkey: CFG.tkey || "" }, ha, fond: CFG.fondNom || "", dort: LS.get("copilote_dort", null), parti: LS.get(PARTI_LS, null) };
  const sig = JSON.stringify([o.cles, ha, o.fond, LS.get("copilote_dort", null), LS.get(PARTI_LS, null)]); if (!force && sig === etatSig.cles) return;
  await rowsPut([await memSeal(CLES_ID, o)]); etatSig.cles = sig;
  await memQ(q => { if (!q.w.includes(CLES_ID)) q.w.push(CLES_ID); });
  memSync();
}
async function clesApplique(){
  if (!recepteur() || !MEM.etat) return;
  const o = MEM.etat.get(CLES_ID); if (!o || !o.cles || o.gen === etatGenVu.cles) return;
  const k = String(o.cles.key || ""), m = String(o.cles.mkey || ""), tm = String(o.cles.tkey || "");
  if (CFG.key !== k || CFG.mkey !== m || (CFG.tkey || "") !== tm) {
    CFG.key = k; CFG.mkey = m; CFG.tkey = tm; LS.set("zap_cfg", CFG);
  }
  { const n = String(o.cles.net || "");   // v168 : la clé Netatmo, pour le chauffage sur l'écran maison
    if ((JV_NET.cle || "") !== n) { JV_NET = n ? { cle: n } : {}; jvNetSave(); try { window.__mnSalon && window.__mnSalon.lit(true); } catch (e) {} }
    try { if ($("sKey")) $("sKey").value = k; if ($("vKey")) $("vKey").value = m; if ($("sTmdb")) $("sTmdb").value = tm; } catch (e) {}
  }
  try {
    if (o.ha && o.ha.url && o.ha.tok) { const x = { url: o.ha.url, tok: o.ha.tok, at: o.ha.at || Date.now() }; if (o.ha.emp) x.emp = o.ha.emp; if (o.ha.ext) x.ext = o.ha.ext; await kvSet(HA_KV, await memSeal(HA_KV, x)); HA_CX = x; HA_CXLU = true; HA_IDOK = null; }
    else if (!o.ha) await haCxOublie();
  } catch (e) {}
  if (o.fond && o.fond !== LS.get("copilote_fond_nom", "")) { LS.set("copilote_fond_nom", o.fond); try { window.__mnFond.charge(o.fond); } catch (e) {} }   // v166 : le même fond que le téléphone
  if (o.dort && (!LS.get("copilote_dort", null) || (o.dort.at || 0) > (LS.get("copilote_dort", {}).at || 0))) { LS.set("copilote_dort", o.dort); try { window.__mnMaison && window.__mnMaison.decide(); } catch (e) {} }   // v169 : « bonne nuit » dit au téléphone
  if (o.parti && (o.parti.at || 0) > ((LS.get(PARTI_LS, null) || {}).at || 0)) { LS.set(PARTI_LS, o.parti); try { window.__mnMaison && window.__mnMaison.decide(); } catch (e) {} }   // « je pars » dit au téléphone
  etatGenVu.cles = o.gen; LS.set("copilote_etat_gen", etatGenVu);
}
{ const f = etatPublie; etatPublie = async function(force){ const r = await f.apply(this, arguments); try { await clesPublie(force); } catch (e) {} return r; }; }
{ const f = etatApplique; etatApplique = function(){ const r = f.apply(this, arguments); clesApplique().catch(() => {}); return r; }; }
// une clé changée dans les réglages du téléphone part avec la publication suivante (setSave passe par schedulePushSync)
{ const f = haCxEcrit; haCxEcrit = async function(){ const r = await f.apply(this, arguments); try { if (etatPubliant() && r && r.st === "ok") clesPublie().catch(() => {}); } catch (e) {} return r; }; }

/* ----- v163 · l'écran maison ne fait rien tout seul à la place du téléphone ----- */
(function(){
  const COUPES = ["autoRitual", "jvBriefAuto", "jvBrief", "makeBrief", "jvGeoSync", "presLis", "depSync", "jvJournalier", "jvRelancesAuto", "jvAnnivAgenda", "jvEchMails",
    "jvVeilleurNuit", "moTick", "lecTour", "veilSync", "gmailColis", "jvMailNestor", "checkReminders", "pullInbox", "gSansRappels", "gMenage"];
  for (const n of COUPES) {
    const f = window[n]; if (typeof f !== "function") continue;
    const asy = f.constructor && f.constructor.name === "AsyncFunction";
    window[n] = function(){ if (recepteur()) return asy ? Promise.resolve() : undefined; return f.apply(this, arguments); };
  }
  function fige(){
    if (!recepteur()) return;
    Object.assign(CFG, { vAuto: false, jvBrief: false, jvVeilleur: false, memoAuto: false, lecOn: false, gmail: false, jvMailNestor: false, jvAlertes: false, presOn: false, jvEch: false });
    const r = LS.get("tempo_ritcfg", {}); if (r.on !== false) LS.set("tempo_ritcfg", Object.assign({}, r, { on: false }));
    LS.set("copilote_g_sansrappel", true);
    const rit = document.getElementById("ritual"); if (rit && rit.classList.contains("show")) { try { hide(); } catch (e) { rit.classList.remove("show"); } }
  }
  fige(); setTimeout(fige, 1200); window.__recepteurFige = fige;
})();

/* 13/12/2026 · l'écran maison n'a plus les clés Claude ni Mistral (le téléphone ne les lui transmet plus, celles qu'il avait sont effacées) :
   il pilote la maison et range ce qu'on y note au tri simple ; parler à Nestor, c'est sur le téléphone */
{ const f = jvPourNestor; jvPourNestor = function(text){
    if (recepteur() && !CFG.key) { const reste = jvAppel(text); if (reste !== null && !(reste && jvRaccourci(reste))) { try { idle(); } catch (e) {} toast("pour me parler, monsieur : le téléphone. Ici, la maison et la liste.", "", null, 5000); return true; } }
    return f.apply(this, arguments); }; }
{ const f = openConv; openConv = function(){ if (recepteur() && !CFG.key) { toast("pour me parler, monsieur : le téléphone.", "", null, 4000); return Promise.resolve(); } return f.apply(this, arguments); }; }

window.__nestorPret = true;   // v114 : le filet de secours n'intervient pas

/* ---------- lot 2 de l'audit (13/12/2026) · le filet côté téléphone ----------
   1. Le temps de démarrage (page prête, puis mémoire ouverte), relevé à chaque lancement pour le rapport du dimanche.
   2. Une écriture refusée par le serveur (et pas seulement « hors ligne ») se dit tout de suite, une fois toutes les 6 h :
      rien n'est perdu (la file reste sur le téléphone), mais il faut le savoir. */
const DEM_LS = "copilote_demarrages", REFUS_LS = "copilote_ecritures_refusees";
(function(){
  const e = { at: Date.now(), pret: Math.round(performance.now()), mem: null, v: TEMPO_BUILD };
  LS.set(DEM_LS, (LS.get(DEM_LS, null) || []).concat([e]).slice(-120));
  const att = setInterval(() => {
    if (!MEM.key) return;
    clearInterval(att);
    const L = LS.get(DEM_LS, null) || [], x = L.find(y => y.at === e.at);
    if (x) { x.mem = Math.round(performance.now()); LS.set(DEM_LS, L); }
  }, 250);
  setTimeout(() => clearInterval(att), 60000);
})();
function memRefus(motif){
  const L = (LS.get(REFUS_LS, null) || []).filter(x => Date.now() - x.at < 35 * 864e5);
  const dernier = L.length ? L[L.length - 1].at : 0;
  L.push({ at: Date.now(), motif: String(motif).slice(0, 30) }); LS.set(REFUS_LS, L.slice(-200));
  if (Date.now() - dernier < 6 * 3600e3) return;
  const pq = { rate: "trop d'essais d'un coup", jeton: "jeton refusé", phrase: "phrase secrète refusée", db: "base indisponible", server: "erreur du serveur", too_big: "envoi trop gros" }[motif] || motif;
  toast(`Mémoire : le serveur a refusé l'enregistrement (${pq}). Rien n'est perdu ici, je réessaie.`, "", null, 9000);
}
function jvRapportDemarrage(dep, L){
  const s = ms => ms == null ? null : ms / 1000, q = (a, f) => `${jvS(jvQuant(a.map(f), .5))} / ${jvS(jvQuant(a.map(f), .9))}`;
  const D = (LS.get(DEM_LS, null) || []).filter(e => e.at >= dep), R = (LS.get(REFUS_LS, null) || []).filter(e => e.at >= dep);
  L.push("", "2 bis. DÉMARRAGE ET DURÉES PAR USAGE (médiane / 90 %, en secondes)");
  if (D.length) L.push(`- page prête                               ${q(D, e => s(e.pret))}  (${D.length} lancement${D.length > 1 ? "s" : ""})`,
    `- mémoire ouverte                          ${q(D.filter(e => e.mem != null), e => s(e.mem))}`);
  else L.push("- aucun lancement relevé");
  const P = pfLit(), U = {}, d0 = ymd(new Date(dep));
  Object.keys(P.j).filter(d => d >= d0).forEach(d => Object.entries(P.j[d]).forEach(([k, c]) => { const u = U[k] = U[k] || { n: 0, l: [] }; u.n += c.n || 0; u.l.push(...(c.l || [])); }));
  Object.entries(U).sort((a, b) => b[1].n - a[1].n).slice(0, 12).forEach(([k, u]) => L.push(`- ${k.padEnd(41, " ")}${q(u.l, s)}  (${u.n} fois)`));
  L.push(`- écritures refusées par le serveur : ${R.length}${R.length ? " (" + Object.entries(jvCompte(R, e => e.motif)).map(([k, v]) => `${k} ${v}`).join(" · ") + ")" : ""}`);
}

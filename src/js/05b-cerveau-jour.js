/* le cerveau du jour (accueil du téléphone) : une planète neuronale qui tourne avec l'heure, l'heure qu'il est face à nous (15° par heure).
   Des faisceaux intérieurs où l'influx avance par bonds. La liste (AMAS) est faite par cielPeint : un point lumineux par chose. */
var AMAS = [];
const REDUIT = matchMedia("(prefers-reduced-motion: reduce)");
const C_PRO = "95,212,255", C_PERSO = "196,152,255", C_FAITE = "255,199,92", C_RETARD = "255,150,66";
let CERV = null;
const cvAlea = g => () => (g = g * 16807 % 2147483647) / 2147483647;
const cvAjoute = (a, b, s) => [a[0] + b[0] * s, a[1] + b[1] * s, a[2] + b[2] * s];
const cvSur = (p, k) => { const m = Math.hypot(p[0], p[1], p[2]); return [p[0] * k / m, p[1] * k / m, p[2] * k / m]; };
const cvBoule = (r, k) => { const u = r() * 2 - 1, l = r() * 6.283, q = Math.sqrt(1 - u * u); return [q * Math.cos(l) * k, u * k, q * Math.sin(l) * k]; };
/* une dendrite qui se ramifie depuis le point i, à même la surface */
function cvDendrite(r, P, S, i, dir, len, n){
  let p = P[i], prev = i, d = dir; const R = Math.hypot(p[0], p[1], p[2]);
  for (let k = 0; k < 4; k++) { d = cvSur(cvAjoute(d, cvBoule(r, .7), 1), 1); p = cvSur(cvAjoute(p, d, len / 4), R + (r() - .5) * .06); const j = P.push(p) - 1; S.push([prev, j]); prev = j; }
  if (n) for (let k = 0; k < 2; k++) cvDendrite(r, P, S, prev, cvAjoute(d, cvBoule(r, .9), 1), len * .66, n - 1);
}
function cerveauInit(){   // toute la géométrie, une seule fois, toujours la même
  const r = cvAlea(51), P = [], S = [], A = [], N = [], F = [], pt = p => P.push(p) - 1;
  const paquets = Array.from({ length: 11 }, () => cvBoule(r, 1));
  for (let i = 0; i < 250; i++) {
    const d = i % 2 ? cvSur(cvAjoute(paquets[i % 11], cvBoule(r, .6), 1), 1) : cvBoule(r, 1), R = r() < .08 ? 1.07 + r() * .13 : .8 + r() * .22, i0 = pt([d[0] * R, d[1] * R, d[2] * R]);
    N.push([i0, r(), r() < .1]);
    const n = 2 + (r() * 2 | 0); for (let k = 0; k < n; k++) cvDendrite(r, P, S, i0, cvBoule(r, 1), .05 + r() * .09, 1);
  }
  const dist = (i, j) => Math.hypot(P[i][0] - P[j][0], P[i][1] - P[j][1], P[i][2] - P[j][2]);
  N.forEach((a, m) => N.map(b => [b, dist(a[0], b[0])]).sort((p, q) => p[1] - q[1]).slice(1, m % 4 ? 3 : 5).forEach(([b, l]) => {
    const p = P[a[0]], z = P[b[0]], R = (Math.hypot(...p) + Math.hypot(...z)) / 2, c = cvSur(cvAjoute(cvAjoute(p, z, 1), cvBoule(r, l * .5), 1), R * 1.03);
    let prev = a[0]; const chemin = [prev];
    for (let k = 1; k <= 6; k++) { const u = k / 6, v = 1 - u, j = k === 6 ? b[0] : pt([0, 1, 2].map(q => v * v * p[q] + 2 * v * u * c[q] + u * u * z[q])); S.push([prev, j]); chemin.push(j); prev = j; }
    A.push(chemin);
  }));
  const poussiere = Array.from({ length: 1300 }, () => [pt(cvBoule(r, r() < .85 ? .74 + r() * .32 : r() * 1.28)), r()]);
  // les faisceaux intérieurs : 14 faisceaux de 9 fibres
  for (let b = 0; b < 14; b++) {
    const a = P[N[r() * 250 | 0][0]], z = P[N[r() * 250 | 0][0]], c = cvBoule(r, .3);
    for (let s = 0; s < 9; s++) {
      const J = q => q.map(v => v + (r() - .5) * .16), A0 = J(a), Z = J(z), C = J(c);
      const p = Array.from({ length: 19 }, (_, k) => { const u = k / 18, m = 1 - u; return [0, 1, 2].map(q => m * m * A0[q] + 2 * m * u * C[q] + u * u * Z[q]); });
      F.push({ p, v: r(), lit: s === 0 || s === 4, c: b % 4 === 1 ? C_PERSO : "120,215,255" });
    }
  }
  CERV = { P, S, A, N, F, poussiere, vu: null, dos: null, chantier: null, sig: "", taches: new Map() };
}
/* le point d'une chose : sa longitude est son heure, sa latitude l'écarte de ses voisines */
function cerveauTache(a){
  const cle = a.id + a.heure + a.lat; let n = CERV.taches.get(cle); if (n) return n;
  const r = cvAlea(1 + Math.floor(hashN(a.id) * 2147483000)), l = (a.heure - 19) * Math.PI / 12, q = Math.sqrt(1 - a.lat * a.lat);
  const P = [[q * Math.sin(l), a.lat, q * Math.cos(l)]], S = [];
  for (let k = 0; k < 9; k++) cvDendrite(r, P, S, 0, cvBoule(r, 1), .12, 1);
  CERV.N.map(v => CERV.P[v[0]]).sort((p, q) => Math.hypot(...cvAjoute(p, P[0], -1)) - Math.hypot(...cvAjoute(q, P[0], -1))).slice(0, 5).forEach(p => S.push([0, P.push(p) - 1]));
  CERV.taches.set(cle, n = { P, S });
  return n;
}
const cvTraits = (x, Q, L, col, w, al) => { x.lineWidth = w; x.strokeStyle = `rgba(${col},${al})`; x.beginPath(); for (const s of L) { x.moveTo(Q[s[0]][0], Q[s[0]][1]); x.lineTo(Q[s[1]][0], Q[s[1]][1]); } x.stroke(); };
const cvPoint = (x, px, py, rad, col, al) => { x.fillStyle = `rgba(${col},${al})`; x.beginPath(); x.arc(px, py, rad, 0, 6.283); x.fill(); };
function cvLueur(x, px, py, rad, col, al){
  const g = x.createRadialGradient(px, py, 0, px, py, rad); g.addColorStop(0, `rgba(${col},${al})`); g.addColorStop(1, `rgba(${col},0)`);
  x.fillStyle = g; x.beginPath(); x.arc(px, py, rad, 0, 6.283); x.fill();
}
/* la partie qui ne bouge qu'avec la rotation : gardée en image, refaite par petits bouts (un par image affichée) pour ne rien saccader */
function* cerveauFond(x, pr, b){
  const { P, S, N, F, poussiere } = CERV, Q = P.map(pr);
  x.clearRect(0, 0, b.W, b.H);
  cvLueur(x, b.cx, b.cy, b.R * 1.3, "45,125,150", .2); cvLueur(x, b.cx - b.R * .1, b.cy - b.R * .1, b.R, "150,225,235", .1);
  const B = [[], [], []]; for (const s of S) { const z = (Q[s[0]][2] + Q[s[1]][2]) / 2; B[z < 0 ? 0 : z < .6 ? 1 : 2].push(s); }
  function* couche(i){ for (let k = 0; k < B[i].length; k += 1200) { yield; cvTraits(x, Q, B[i].slice(k, k + 1200), "150,215,232", [.25, .32, .42][i], [.11, .24, .42][i]); } }
  yield* couche(0);
  for (let k = 0; k < F.length; k++) {
    if (k % 63 === 0) yield;
    const f = F[k]; x.globalCompositeOperation = "lighter"; x.lineWidth = .25; x.strokeStyle = `rgba(${f.c},.11)`; x.beginPath(); f.p.forEach((p, n) => { const q = pr(p); x[n ? "lineTo" : "moveTo"](q[0], q[1]); }); x.stroke(); x.globalCompositeOperation = "source-over";
  }
  yield* couche(1); yield* couche(2);
  for (let k = 0; k < poussiere.length; k++) {
    if (k % 650 === 0) yield;
    const [i, v] = poussiere[k], p = Q[i], d = (.18 + v * .38) * p[3] * 1.8; x.fillStyle = `rgba(205,242,252,${(.15 + Math.max(0, p[2] + 1) * .26) * v})`; x.fillRect(p[0] - d / 2, p[1] - d / 2, d, d);
  }
  yield;
  for (const [i, v, gros] of N) {
    const p = Q[i], o = Math.max(.18, .35 + p[2] * .6);
    if (gros) cvLueur(x, p[0], p[1], 4 * p[3], "170,232,245", o * .55);
    cvPoint(x, p[0], p[1], (.45 + v * .7 + (gros ? .5 : 0)) * p[3], v < .2 ? "255,255,255" : "185,235,248", o);
  }
  return Q;
}
function cerveauDessine(t){
  const sv = $("cielJour"), b = CIEL.b; if (!sv || !b) return;
  if (!CERV) cerveauInit();
  let cv = $("cerveauJour");
  if (!cv) { cv = document.createElement("canvas"); cv.id = "cerveauJour"; sv.parentNode.insertBefore(cv, sv); CERV.vu = CERV.chantier = null; CERV.sig = ""; }
  if (!sv.getClientRects().length) return;
  const peint = isConst() && !document.querySelector(".sheet.show");   // sous une feuille : on place les zones à toucher, sans peindre
  const d = new Date(), vue = d.getHours() + d.getMinutes() / 60, calme = REDUIT.matches, tm = calme ? 0 : t;
  const a = -(vue - 19) * Math.PI / 12 + (calme ? 0 : Math.sin(tm / 6000) * .12) + cvPx * .5, pi = -cvPy * .35, { W, H, cx, cy, R } = b;
  const proj = (a, pi) => { const ca = Math.cos(a), sa = Math.sin(a), cp = Math.cos(pi), sp = Math.sin(pi);
    return p => { const x0 = p[0] * ca + p[2] * sa, z0 = p[2] * ca - p[0] * sa, y = p[1] * cp - z0 * sp, z = p[1] * sp + z0 * cp, k = 3.2 / (3.2 - z); return [cx + x0 * R * k, cy + y * R * k, z, k]; }; };
  const dpr = Math.min(2, window.devicePixelRatio || 1), taille = [W, H, cx, cy, R, dpr].join(), cle = [taille, Math.round(a * 250), Math.round(pi * 250)].join();
  const w = Math.round(W * dpr), h = Math.round(H * dpr), x = cv.getContext("2d");
  const lance = () => { const c = CERV.dos || document.createElement("canvas"), pr = proj(a, pi); CERV.dos = null; c.width = w; c.height = h; const g = c.getContext("2d"); g.setTransform(dpr, 0, 0, dpr, 0, 0); return { c, pr, cle, taille, pas: cerveauFond(g, pr, b) }; };
  const finit = (j, Q) => { CERV.dos = CERV.vu && CERV.vu.c; CERV.vu = Object.assign(j, { Q }); CERV.chantier = null; };
  if (peint) {
    if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; cv.style.width = W + "px"; cv.style.height = H + "px"; CERV.vu = CERV.chantier = null; }
    if (!CERV.vu || CERV.vu.taille !== taille || (calme && CERV.vu.cle !== cle)) {   // rien à montrer : d'un seul coup
      const j = lance(); let e; while (!(e = j.pas.next()).done); finit(j, e.value);
    } else {
      if (!CERV.chantier && CERV.vu.cle !== cle) CERV.chantier = lance();
      if (CERV.chantier) { const e = CERV.chantier.pas.next(); if (e.done) finit(CERV.chantier, e.value); }
    }
  }
  const pr = CERV.vu && isConst() ? CERV.vu.pr : proj(a, pi);   // tout suit l'image affichée
  // les points des choses, et les zones à toucher qui les suivent
  const els = new Map([...sv.querySelectorAll(".fP")].map(g => [g.dataset.id, g])); let bord = 0;
  const T = AMAS.map(m => {
    const n = cerveauTache(m), Q = n.P.map(pr); let p = Q[0];
    const tenu = m.et === "retard" && (p[0] > cx - R * .7 || p[2] < 0);   // en retard : retenue sur le bord gauche
    if (tenu) { const k = bord++; p = [cx - R * .93, cy + (k % 2 ? 1 : -1) * Math.ceil(k / 2) * Math.min(30, R * .2), .3, 1]; }
    const g = els.get(m.id); if (g) g.setAttribute("transform", `translate(${p[0].toFixed(1)},${p[1].toFixed(1)})`);
    return { m, n, Q, p, tenu };
  });
  if (!peint) return;
  const sig = CERV.vu.cle + T.map(o => o.m.id + o.m.et + o.m.terne + o.m.prochain).join();
  if (calme && sig === CERV.sig) return;
  CERV.sig = sig;
  x.setTransform(1, 0, 0, 1, 0, 0); x.clearRect(0, 0, w, h); x.drawImage(CERV.vu.c, 0, 0); x.setTransform(dpr, 0, 0, dpr, 0, 0);
  const Q = CERV.vu.Q, { F, N, A } = CERV;
  if (!calme) {
    x.globalCompositeOperation = "lighter";
    for (const f of F) {   // conduction saltatoire : l'influx saute de nœud en nœud, une étincelle à l'arrivée
      if (!f.lit) continue;
      const u = ((tm / (300 + f.v * 300) + f.v * 9) % 2.4) * 18;
      for (let k = 0; k < 4; k++) { const v = Math.floor(u / 2) * 2 - k * 2; if (v < 0 || v > 18) continue; const q = pr(f.p[v]); cvPoint(x, q[0], q[1], (1.3 - k * .25) * q[3], k ? f.c : "255,255,255", 1 - k * .24); }
      if (u > 18 && u < 21) { const q = pr(f.p[18]); cvLueur(x, q[0], q[1], 7, f.c, 1 - (u - 18) / 3); }
    }
    x.globalCompositeOperation = "source-over";
    N.forEach(([i, v], n) => { const s = Math.max(0, Math.sin(tm / 300 + n * 2.7) - .93) * 14; if (s <= .2) return; const p = Q[i], o = Math.max(.18, .35 + p[2] * .6); cvLueur(x, p[0], p[1], (4 + s * 4) * p[3], "170,232,245", o * .55); cvPoint(x, p[0], p[1], (.45 + v * .7 + s * .5) * p[3], "185,235,248", o); });
    A.forEach((c, n) => {   // en surface : l'influx glisse le long des axones
      if (n % 4) return;
      const u = ((tm / (700 + n % 7 * 90) + n * .137) % 1) * 6;
      for (let k = 0; k < 5; k++) { const v = Math.max(0, u - k * .25), j = Math.min(5, v | 0), f = v - j, p = Q[c[j]], q = Q[c[j + 1]]; cvPoint(x, p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f, (.95 - k * .15) * p[3], "235,251,255", (.95 - k * .17) * Math.max(.15, .4 + p[2] * .6)); }
    });
  }
  for (const { m, n, Q: q, p, tenu } of T) {
    const c = m.et === "faite" || m.et === "passe" ? C_FAITE : m.et === "retard" ? C_RETARD : m.sp === "perso" ? C_PERSO : C_PRO;
    const al = m.terne ? .45 : 1, o = Math.max(.45, .75 + p[2] * .4) * al, f = m.prochain && !calme ? (Math.sin(t / 350) + 1) / 2 : 0, s = m.prochain ? 1.35 : 1, k = p[3] * s;
    x.globalCompositeOperation = "lighter";
    if (!tenu) cvTraits(x, q, n.S, c, .45, Math.max(.2, .4 + p[2] * .6) * al);
    cvLueur(x, p[0], p[1], (11 + f * 7) * k, c, .9 * o); cvLueur(x, p[0], p[1], 4.5 * k, c, o);
    const e = m.ne ? 1 - (t - m.ne) / 1600 : 0;   // tout juste faite : une dernière décharge
    if (e > 0 && e <= 1) cvLueur(x, p[0], p[1], 6 + 34 * (1 - e), C_FAITE, e);
    x.globalCompositeOperation = "source-over";
    cvPoint(x, p[0], p[1], (1.9 + f * .4) * k, c, al); cvPoint(x, p[0], p[1], k, "255,255,255", o);
    const L = (7 + f * 5) * s; x.lineWidth = .35; x.strokeStyle = `rgba(${c},${.5 * o})`; x.beginPath(); x.moveTo(p[0] - L, p[1]); x.lineTo(p[0] + L, p[1]); x.moveTo(p[0], p[1] - L); x.lineTo(p[0], p[1] + L); x.stroke();
  }
}

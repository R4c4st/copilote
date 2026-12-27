/* ======================================================================
   lot 80 · le ciel du jour : l'information passe dans le ciel, au bon moment
   - la journée devient un arc qui traverse la constellation (7 h à gauche, 22 h à droite) ; le soleil, c'est maintenant
   - une étoile ne porte son nom qu'à son heure : le pas en cours, un rendez-vous dans les deux heures ; le reste scintille
   - la phrase de Nestor dit le prochain pas ; ‹ › pour avancer ou revenir soi-même ; « Ensuite » quitte l'accueil
   - les bandes deviennent des astres (en attente, parole, proches, séjour) qui ne pulsent que quand il se passe quelque chose
   - le pas à pas se déclenche seul les jours chargés : une seule chose allumée à la fois ; un geste pour voir tout le ciel
   - le mode intervention : pendant un rendez-vous (ou un bloc d'agenda), seul ce qui s'y passe et ce qui suit
   - des noms courts (Nestor les donne une fois) partout où la place manque ; l'écran verrouillé dit le prochain pas
   - retour exact au fil du lot 77 d'une case dans les réglages
   ====================================================================== */
function cielJourOn(){ return CFG.ciel !== false && filOn(); }
function pasAutoOn(){ return CFG.pasAuto !== false; }
var PAS = { id: null, idx: 0, man: null };   // man : { j, on } quand il a choisi lui-même pour aujourd'hui
/* les noms courts : donnés par Nestor une fois, sinon coupés proprement au mot */
function nomCourt(i){
  if (!i) return "";
  if (i.court) return i.court;
  const x = String(i.title || "").replace(/\s*\([^)]*\)/g, "").trim();
  if (x.length <= 30) return x;
  const c = x.slice(0, 30), k = c.lastIndexOf(" ");
  let y = (k > 14 ? c.slice(0, k) : c).replace(/[\s,;:·-]+$/, "");
  for (let r = 0; r < 3; r++) y = y.replace(/\s+(de|du|des|la|le|les|l'|d'|à|au|aux|et|ou|en|pour|chez|sur|avec|un|une)$/i, "");   // jamais « les clés de la… »
  return y + "…";
}
const nomCourtMin = i => { const s = nomCourt(i); return s.charAt(0).toLowerCase() + s.slice(1); };
var COURT = { at: 0, en: false };
async function courtsPlanifie(){
  if (!CFG.key || COURT.en || Date.now() - COURT.at < 120e3) return;
  const L = [];
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (!i.done && !i.court && !isMemo(i) && !isList(i) && String(i.title || "").length > 28 && !i.courtEssai) L.push({ i, sp });
  if (!L.length) return;
  COURT.en = true; COURT.at = Date.now();
  const lot = L.slice(0, 15);
  try {
    const t = await claudeText(`Pour chaque tâche, donne un nom court de 2 à 4 mots, naturel, qui garde l'essentiel et se comprend seul (« Clés de la salle des fêtes », « Devis Hôtel du Parc », « Rappeler Thomas »). Pas de date ni d'heure. Réponds UNIQUEMENT par un tableau JSON de chaînes, dans le même ordre.`, lot.map((x, k) => `${k + 1}. ${x.i.title}`).join("\n"), 400);
    const m = String(t || "").match(/\[[\s\S]*\]/), A = m ? JSON.parse(m[0]) : [];
    const ch = new Set();
    lot.forEach((x, k) => { const c = String(A[k] || "").replace(/^["«\s]+|["»\s.]+$/g, "").slice(0, 34); x.i.courtEssai = true; if (c.length >= 3) x.i.court = c; ch.add(x.sp); });
    ch.forEach(sp => { if (sp === SPACE) save(); else putSpace(sp, spaceState(sp)); });
    render();
  } catch (e) { lot.forEach(x => { x.i.courtEssai = true; }); }
  finally { COURT.en = false; }
}
/* les pas du jour, dans l'ordre : ce qui est en retard d'abord, puis le fil */
function pasListe(){
  const t = today(), open = S.items.filter(i => !i.done && !isMemo(i) && !isList(i));
  const retard = open.filter(i => i.due && i.due < t);
  return [...retard, ...filEnsuite(open).filter(i => !retard.includes(i))];
}
function pasOn(){
  if (PAS.man && PAS.man.j === today()) return PAS.man.on;
  return pasAutoOn() && pasListe().length >= 6;
}
function pasFocus(){
  const L = pasListe(); if (!L.length) return { L, i: null, k: -1 };
  let k = L.findIndex(i => i.id === PAS.id);
  if (k < 0) k = Math.min(PAS.idx || 0, L.length - 1);
  PAS.id = L[k].id; PAS.idx = k;
  return { L, i: L[k], k };
}
function pasVa(d){
  const L = pasListe(); if (!L.length) return;
  const f = pasFocus(), k = (f.k + d + L.length) % L.length;
  PAS.id = L[k].id; PAS.idx = k;
  try { vib(6); } catch (e) {}
  cielPeint(); paintPoint();
}
/* le mode intervention : un rendez-vous ou un bloc d'agenda en cours */
function cielIntervention(){
  const n = Date.now(), t = today(), L = [];
  for (const b of (BM.ev[t] || [])) if (b.s <= n && n < b.e) L.push({ t: filCourt(b.t), e: b.e });
  for (const i of S.items) if (!i.done && i.cat === "rdv" && i.due === t && i.time) { const s = filMs(t, i.time); if (s <= n && n < s + 3600e3) L.push({ t: nomCourtMin(i), e: s + 3600e3, it: i }); }
  return L.sort((a, b) => a.e - b.e)[0] || null;
}
/* la phrase : le prochain pas */
function cielPhrase(){
  const day = filJour(), h = nowHM(), n = Date.now();
  if (day !== today() || h >= "19:30") return filPhrase();
  const iv = cielIntervention();
  const prochFixe = () => S.items.filter(i => !i.done && i.due === today() && i.time && filMs(today(), i.time) > n + 10 * 60e3).sort((a, b) => a.time.localeCompare(b.time))[0];
  if (iv) { const nx = prochFixe(); return `En cours : ${iv.t}, jusqu'à ${filHFr(filHM(iv.e))}.${nx && (!iv.it || nx.id !== iv.it.id) ? ` Ensuite : ${nomCourtMin(nx)} à ${filHFr(nx.time)}.` : ""}`; }
  const f = pasFocus(); const i = f.i;
  if (!i) { const fa = S.items.filter(x => x.done && x.doneAt && ymd(new Date(x.doneAt)) === today()).length; return fa ? `Tout est réglé. ${fa > 1 ? NB_F[Math.min(fa, 10)].charAt(0).toUpperCase() + NB_F[Math.min(fa, 10)].slice(1) + " étoiles" : "Une étoile"} sur le jour.` : "Journée dégagée."; }
  if (i.due && i.due < today()) return `D'abord : ${nomCourtMin(i)}, en retard depuis ${jvEcart(i.due, today()) === 1 ? "hier" : jvJourTxt(i.due)}.`;
  if (i.time && i.due === today() && i.time > h) {
    const s = filMs(today(), i.time);
    return s - n <= 30 * 60e3 ? `Dans ${Math.max(1, Math.round((s - n) / 60e3))} min : ${nomCourtMin(i)}.` : `Prochain : ${nomCourtMin(i)} à ${filHFr(i.time)}.`;
  }
  const nx = prochFixe();
  return `Maintenant : ${nomCourtMin(i)}${nx && nx.id !== i.id ? `, tu as jusqu'à ${filHFr(nx.time)}` : ""}.`;
}
/* ---------- le dessin : l'arc dans la scène ---------- */
var CIEL = { geo: null };
/* l'arc est un dôme : une orbite autour de la constellation, de 7 h (à gauche) à 22 h (à droite) en passant par le haut */
function cielGeo(){
  const st = document.querySelector(".stage"), ring = $("ring"); if (!st) return null;
  const W = st.clientWidth || 360, H = st.clientHeight || 400, sr = st.getBoundingClientRect(), rr = ring ? ring.getBoundingClientRect() : null;
  const cx = rr && rr.width ? rr.left - sr.left + rr.width / 2 : W / 2, cy = rr && rr.height ? rr.top - sr.top + rr.height / 2 : H * 0.55;
  const rx = Math.min(W / 2 - 24, 196), ry = Math.max(80, Math.min(rx * 1.02, cy - 30));
  return { W, H, cx, cy, rx, ry, P0: { x: cx - rx, y: cy }, P2: { x: cx + rx, y: cy } };
}
function cielPt(G, t){ t = Math.min(1, Math.max(0, t)); const th = Math.PI * (1 - t); return { x: G.cx + G.rx * Math.cos(th), y: G.cy - G.ry * Math.sin(th) }; }
function cielT(D, ms){ return (ms - D.t0) / (D.t1 - D.t0); }
function cielSous(G, t0, t1, n){ const L = []; n = n || 14; for (let k = 0; k <= n; k++) { const p = cielPt(G, t0 + (t1 - t0) * k / n); L.push(p.x.toFixed(1) + "," + p.y.toFixed(1)); } return L.join(" "); }
const CIEL_SABLIER = '<path d="M-4,-6 H4 M-4,6 H4 M-3.2,-6 C-3.2,-1.5 3.2,1.5 3.2,6 M3.2,-6 C3.2,-1.5 -3.2,1.5 -3.2,6"/>';
function cielPeint(){
  const st = document.querySelector(".stage"); if (!st) return;
  document.body.classList.toggle("cielOn", cielJourOn());
  let sv = $("cielJour");
  if (!cielJourOn()) { if (sv) sv.remove(); const bs = $("bandeSoleil"); if (bs) bs.remove(); const pb = $("pasBar"); if (pb) pb.hidden = true; const cp = $("cielPop"); if (cp) cp.hidden = true; return; }
  const G = cielGeo(); if (!G) return;
  if (!sv) { sv = document.createElementNS("http://www.w3.org/2000/svg", "svg"); sv.id = "cielJour"; sv.setAttribute("class", "filSvg cielJourSvg"); st.insertBefore(sv, st.firstChild); }
  sv.setAttribute("viewBox", `0 0 ${G.W} ${G.H}`); sv.setAttribute("width", G.W); sv.setAttribute("height", G.H);
  const day = filJour(), D = filDonnees(day), n = Date.now(), h = nowHM(), estAuj = D.estAuj;
  // le jour va du lever au coucher du soleil (sans ville : les heures d'avant)
  const lieu = nuitLieu(), S0 = lieu && window.soleil(new Date(filMs(day, "12:00")), lieu.lat, lieu.lon), sol = !!(S0 && S0.lever && S0.coucher), D0 = Object.assign({}, D);
  if (sol) { D.t0 = +S0.lever; D.t1 = +S0.coucher; }
  const tn0 = estAuj ? Math.min(1, Math.max(0, cielT(D, n))) : 0, Pn = cielPt(G, tn0);
  const pas = estAuj && pasOn(), f = pasFocus(), iv = estAuj ? cielIntervention() : null;
  const allume = new Set();
  if (f.i) allume.add(f.i.id);
  if (!pas) { const nx = [...D.timed.filter(i => (!estAuj || i.time >= h) && !(jourVue() && jourDort(i, jourSp(i.id))))][0]; if (nx) allume.add(nx.id); }
  for (const i of D.timed) if (filRigide(i) && estAuj && i.time >= h && filMs(day, i.time) - n <= 2 * 3600e3) allume.add(i.id);
  // le trait de l'arc est la bande de points (bandeSoleil) ; ici, ce qu'il porte
  let h1 = "";
  // les blocs : agenda, imprévus, vécu
  const seg = (s, e, cls) => { const a = cielT(D, s), b = cielT(D, e); if (b <= 0 || a >= 1) return ""; return `<polyline class="${cls}" points="${cielSous(G, Math.max(0, a), Math.min(1, b))}"/>`; };
  for (const b of D.busy) h1 += seg(b.s, b.e, "cBloc" + (iv && b.e === iv.e ? " iv" : "") + jourBlocCls(b));
  for (const b of D.imp) h1 += seg(b.s, b.e, "cBloc imp");
  for (const v of D.vecu || []) h1 += seg(v.s, v.e, "cBloc vecu" + (v.vif ? " vif" : ""));
  // le double fil du soir : le prévu, un peu à l'intérieur de l'arc
  if (estAuj && h >= "18:00") for (const i of S.items.filter(x => !isMemo(x) && !isList(x) && ((x.due === day && !x.done && x.time) || (x.done && x.doneAt && ymd(new Date(x.doneAt)) === day && (x.time || (x.glisse && x.glisse.de)))))) {
    const prev = (i.glisse && i.glisse.de) || i.time; if (!prev) continue;
    const a = cielPt(G, cielT(D, filMs(day, prev))), b = cielPt(G, cielT(D, i.done ? i.doneAt : filMs(day, i.time || prev)));
    h1 += `<line class="fDoubleL${i.done ? " or" : ""}" x1="${a.x.toFixed(1)}" y1="${(a.y + 16).toFixed(1)}" x2="${b.x.toFixed(1)}" y2="${(b.y + 4).toFixed(1)}"/><circle class="fDoubleP${i.done ? " or" : ""}" cx="${a.x.toFixed(1)}" cy="${(a.y + 16).toFixed(1)}" r="2.4"/>`;
  }
  // les étoiles du jour
  const lab = [], pts = [];
  /* un nom : posé après le dessin (cielNoms), à l'intérieur de l'arc */
  const nomPose = (p, nom, hr) => lab.push({ p, nom, hr });
  const place = (i, ms, cls, forme) => {
    const p = cielPt(G, cielT(D, ms)), on = allume.has(i.id), terne = (pas || iv) && !on && !cls.includes("fait");
    pts.push(`<g class="fP ${cls}${on ? " on" : ""}${terne ? " terne" : ""}" data-id="${esc(i.id)}" transform="translate(${p.x.toFixed(1)},${p.y.toFixed(1)})"><g class="gi">${+i.u === 3 && !i.done ? `<circle r="10" class="halo"/>` : ""}${forme}</g><circle r="14" class="hit"/></g>`);
    if (on && !i.done) nomPose(p, nomCourtMin(i), i.time && i.due === day ? filHFr(i.time) : "");
  };
  for (const i of D.timed) { const r = filRigide(i), passe = estAuj && i.time < h; place(i, filMs(day, i.time), [r ? "rig" : "", i.pilier ? "pil" : "", passe && !r ? "ret" : "", +i.u === 3 ? "urg" : ""].filter(Boolean).join(" "), i.pilier ? `<rect x="-4.2" y="-4.2" width="8.4" height="8.4" rx="1.4" transform="rotate(45)"/>` : r ? `<circle r="6.5" class="an"/><circle r="2.4"/>` : `<circle r="4.3"/>`); }
  for (const i of D.libres) place(i, BM.prevu[i.id], "lib", `<circle r="4.3"/>`);
  // le pas en cours sans heure : une étoile qui attend près du soleil
  if (f.i && estAuj && !iv && !f.i.time && !(f.i.moment === "libre" && BM.prevu[f.i.id])) {
    const th = Math.PI * (1 - tn0), Pa = { x: Pn.x - Math.cos(th) * 30, y: Pn.y + Math.sin(th) * 30 };
    pts.push(`<g class="fP cAttente on" data-id="${esc(f.i.id)}" transform="translate(${Pa.x.toFixed(1)},${Pa.y.toFixed(1)})"><circle r="4.3"/><circle r="14" class="hit"/></g>`);
    nomPose(Pa, nomCourtMin(f.i), "");
  }
  // le soleil (maintenant) et sa poignée pour l'imprévu
  const soleil = estAuj ? `<g class="cSoleil" transform="translate(${Pn.x.toFixed(1)},${Pn.y.toFixed(1)})"><circle r="15" class="sh"/><circle r="6.5" class="sc"/><circle r="24" class="cSolHit"/></g>` : "";
  // les perles à caser, au bout de l'arc
  const nP = D.retard.length + D.flott.length - (f.i && !f.i.time && pas ? 1 : 0);
  const perles = nP > 0 ? Array.from({ length: Math.min(3, nP) }, (_, k) => `<circle class="fPerle${k < D.retard.length ? " ret" : ""}" cx="${(G.P2.x - 10 + k * 10).toFixed(1)}" cy="${(G.P2.y + 40).toFixed(1)}" r="3.4"/>`).join("") + `<text class="fPerleT" x="${(G.P2.x - 18).toFixed(1)}" y="${(G.P2.y + 44).toFixed(1)}" text-anchor="end">${nP} à caser</text><rect class="hit" x="${(G.P2.x - 80).toFixed(1)}" y="${(G.P2.y + 24).toFixed(1)}" width="104" height="34" data-perles="1"/>` : "";
  // les heures : aux deux bouts
  const hx = `<text class="fH" x="${G.P0.x.toFixed(1)}" y="${(G.P0.y + 20).toFixed(1)}">${sol ? filHFr(filHM(D.t0)) : D.h0 + " h"}</text><text class="fH" x="${G.P2.x.toFixed(1)}" y="${(G.P2.y + 20).toFixed(1)}">${sol ? filHFr(filHM(D.t1)) : D.h1 === 24 ? "minuit" : D.h1 + " h"}</text>${estAuj ? "" : `<text class="fH now" x="${G.cx.toFixed(1)}" y="${(G.cy - G.ry - 12).toFixed(1)}">demain</text>`}`;
  // les astres : ce qui était en bandes, en haut à droite du ciel
  const astres = [];
  const bandes = [["veilB", "veille"], ["promB", "parole"], ["cielB", "proches"], ["sejB", "sejour"]];
  let ax = G.W - 18;
  for (const [id, k] of bandes) {
    const b = $(id); if (!b || b.hidden) continue;
    const vif = (id === "veilB" && b.classList.contains("ar")) || (id === "promB" && !b.classList.contains("ar")) || id === "cielB";
    const forme = k === "veille" ? CIEL_SABLIER : k === "parole" ? `<path d="${FIL_ETOILE}"/>` : k === "proches" ? `<circle cx="-4" cy="2" r="1.8"/><circle cx="3" cy="-3" r="1.8"/><circle cx="4" cy="4" r="1.4"/><path d="M-4,2 L3,-3 L4,4" class="tr"/>` : `<rect x="-5" y="-3.5" width="10" height="8" rx="1.6"/><path d="M-2,-3.5 V-5.5 H2 V-3.5" class="tr"/>`;
    astres.push(`<g class="cAstre ${k}${vif ? " vif" : ""}" data-b="${id}" transform="translate(${ax},26)"><title>${esc(b.textContent)}</title>${forme}<circle r="14" class="hit"/></g>`);
    ax -= 30;
  }
  sv.innerHTML = `<defs><radialGradient id="cSolG"><stop offset="0" stop-color="#fff4d8" stop-opacity=".85"/><stop offset=".45" stop-color="#ffd98a" stop-opacity=".35"/><stop offset="1" stop-color="#ffd98a" stop-opacity="0"/></radialGradient></defs>${h1}${pts.join("")}${soleil}${perles}${hx}${astres.join("")}<g id="cFant" class="fFant" hidden><polyline class="cBloc imp" points=""/><text class="fFantT" x="0" y="0"></text></g>`;
  cielNoms(sv, G, lab);
  bandeSoleil(st, sv, G, D);
  // passé le coucher, la bande n'a plus de place à droite : le soleil qu'on tire compte sur les heures d'avant
  cielBranche(G, estAuj && n + 900e3 > D.t1 ? D0 : D);
  pasBarPeint(pas, f);
}
/* les noms : à l'intérieur de l'arc, sous la bande et les points, aussi bas que leur largeur mesurée le demande */
function cielNoms(sv, G, lab){
  const rx = G.rx - 10, ry = G.ry - 10, ou = e => { const m = /translate\(([\d.-]+),([\d.-]+)\)/.exec(e.getAttribute("transform") || ""); return m ? [+m[1], +m[2]] : null; };
  const pris = [];   // ce qu'un nom ne doit pas couvrir : les points, le soleil, les noms déjà posés
  const gene = (x, y, r) => pris.push({ x0: x - r, x1: x + r, y0: y - r, y1: y + r });
  for (const g of sv.querySelectorAll(".fP,.cSoleil")) { const p = ou(g); if (p) gene(p[0], p[1], g.classList.contains("cSoleil") ? 15 : 10); }
  for (const c of sv.querySelectorAll(".fDoubleP")) gene(+c.getAttribute("cx"), +c.getAttribute("cy"), 3);
  for (const { p, nom, hr } of lab) {
    const t = document.createElementNS("http://www.w3.org/2000/svg", "text"), fin = hr ? `<tspan class="h"> · ${esc(hr)}</tspan>` : "";
    t.setAttribute("class", "cLab d"); t.innerHTML = esc(nom) + fin; sv.insertBefore(t, sv.querySelector(".cSoleil"));
    for (let n = nom.length - 1; n > 3 && t.getComputedTextLength() > G.rx * 1.4; n--) t.innerHTML = esc(nom.slice(0, n).trim()) + "…" + fin;
    const w = t.getComputedTextLength(), haut = 12, bas = 4, c = (p.x - G.cx) / G.rx;
    // le haut du texte reste sous l'arc à ses deux coins
    const mini = x => { const d = Math.min(1, Math.max(Math.abs(x - G.cx), Math.abs(x + w - G.cx)) / rx); return G.cy - ry * Math.sqrt(1 - d * d) + haut; };
    const pref = Math.abs(c) <= .32 ? p.x - w / 2 : c < 0 ? p.x + 13 : p.x - 13 - w, centre = G.cx - w / 2;
    // près de son point si possible, sinon on glisse vers le milieu du dôme, où il y a la place
    let x = pref, y = 0;
    for (let k = 0; k <= 20; k++) { x = pref + (centre - pref) * k / 20; y = Math.max(mini(x), p.y + 4.5); if (y <= p.y + 30) break; }
    const couvre = () => pris.some(b => b.x0 < x + w + 3 && x - 3 < b.x1 && b.y0 < y + bas && y - haut < b.y1);
    for (let k = 0; k < 40 && couvre(); k++) y += 3;
    t.setAttribute("x", x.toFixed(1)); t.setAttribute("y", y.toFixed(1));
    pris.push({ x0: x, x1: x + w, y0: y - haut, y1: y + bas });
  }
}
function pasBarPeint(pas, f){
  let b = $("pasBar");
  if (!b) { const pt = $("point"); if (!pt) return; b = document.createElement("div"); b.id = "pasBar"; b.className = "pasBar"; pt.parentNode.insertBefore(b, pt.nextSibling);
    b.onclick = e => { const x = e.target.closest("button[data-p]"); if (!x) return; const p = x.dataset.p; if (p === "mode") { PAS.man = { j: today(), on: !pasOn() }; cielPeint(); paintPoint(); } else pasVa(+p); }; }
  let pop = $("cielPop"); if (!pop) { pop = document.createElement("div"); pop.id = "cielPop"; pop.className = "filPop cielPop"; pop.hidden = true; b.parentNode.insertBefore(pop, b.nextSibling); }
  if (!f.L.length || filJour() !== today()) { b.hidden = true; return; }
  b.hidden = false;
  b.innerHTML = `<button data-p="-1" aria-label="pas précédent">‹</button><button data-p="mode" class="pm">${pas ? `pas à pas · ${f.k + 1}/${f.L.length}` : `${f.k + 1}/${f.L.length} · tout le ciel`}</button><button data-p="1" aria-label="pas suivant">›</button>`;
}
/* la bande du jour : des milliers de petits points bleutés le long de l'arc, dorés là où des choses ont été faites.
   Toujours le même tirage ; redessinée seulement si la place, le jour ou les choses faites changent. */
function bandeSoleil(st, sv, G, D){
  let cv = $("bandeSoleil"); if (!cv) { cv = document.createElement("canvas"); cv.id = "bandeSoleil"; st.insertBefore(cv, sv); }
  const k = window.devicePixelRatio || 1, sig = [G.W, G.H, G.cx, G.cy, G.rx, G.ry, k, D.t0, D.t1, ...D.faits.map(i => i.doneAt)].join();
  if (cv.dataset.sig === sig) return;
  cv.dataset.sig = sig; cv.width = G.W * k; cv.height = G.H * k; cv.style.width = G.W + "px"; cv.style.height = G.H + "px";
  const c = cv.getContext("2d"); c.scale(k, k);
  let graine = 7; const R = () => (graine = graine * 16807 % 2147483647) / 2147483647;
  const lisse = v => v * v * (3 - 2 * v), N = 2400;
  const or = u => { const t = D.t0 + u * (D.t1 - D.t0); let g = 0; for (const i of D.faits) { const d = Math.abs(t - Math.min(D.t1, Math.max(D.t0, i.doneAt))) / 3600e3; g = Math.max(g, lisse(Math.max(0, Math.min(1, (.55 - d) / .35)))); } return g; };
  for (let n = 0; n < N; n++) {
    const u = (n + R()) / N, th = Math.PI * (1 - u);
    const nx = Math.cos(th) / G.rx, ny = -Math.sin(th) / G.ry, m = Math.hypot(nx, ny);
    const loin = R() < .12, e = Math.sqrt(-2 * Math.log(R() + 1e-9)) * Math.cos(6.283 * R()) * (loin ? 3.2 : 1.35);
    const x = G.cx + G.rx * Math.cos(th) + nx / m * e, y = G.cy - G.ry * Math.sin(th) + ny / m * e, g = or(u);
    const bord = Math.min(1, u / .06, (1 - u) / .06), al = bord * (loin ? .25 : .25 + .6 * Math.exp(-e * e / 4) * (.5 + R() * .5));
    c.fillStyle = `rgba(${[186 + g * 56, 212 - g * 20, 255 - g * 163].map(Math.round)},${al.toFixed(3)})`;
    c.beginPath(); c.arc(x, y, .22 + R() * R() * .32, 0, 6.283); c.fill();
  }
}
function cielBranche(G, D){
  const sv = $("cielJour"); if (!sv) return;
  const versX = ev => { const p = sv.createSVGPoint(); p.x = ev.clientX; p.y = ev.clientY; const m = sv.getScreenCTM(); return m ? p.matrixTransform(m.inverse()).x : 0; };
  sv.onclick = ev => {
    if (Date.now() - (FIL.tire || 0) < 400) return;
    const a = ev.target.closest(".cAstre"); if (a) { const b = $(a.dataset.b); if (b) b.click(); return; }
    if (ev.target.closest("[data-perles]")) { filCaser(); return; }
    const g = ev.target.closest(".fP"); if (!g) return;
    const it = S.items.find(i => i.id === g.dataset.id); if (it) { PAS.id = it.id; filPop(it); paintPoint(); cielPeint(); }
  };
  const so = sv.querySelector(".cSolHit"); if (!so || !D.estAuj) return;
  const fant = $("cFant"); let x0 = null, fin = 0;
  const tDeX = x => { const c = Math.max(-1, Math.min(1, (x - G.cx) / G.rx)); return D.t0 + (1 - Math.acos(c) / Math.PI) * (D.t1 - D.t0); };
  so.addEventListener("pointerdown", ev => { x0 = versX(ev); fin = 0; try { so.setPointerCapture(ev.pointerId); } catch (e) {} ev.preventDefault(); ev.stopPropagation(); });
  so.addEventListener("pointermove", ev => {
    if (x0 == null) return;
    const q = Math.round((tDeX(versX(ev)) - Date.now()) / 900e3) * 900e3;
    if (q < 900e3) { fant.setAttribute("hidden", ""); fin = 0; return; }
    fin = Math.min(D.t1, Date.now() + q); fant.removeAttribute("hidden");
    fant.querySelector("polyline").setAttribute("points", cielSous(G, cielT(D, Date.now()), cielT(D, fin)));
    const p = cielPt(G, cielT(D, fin)), tx = fant.querySelector("text"); tx.setAttribute("x", Math.min(G.W - 60, Math.max(60, p.x)).toFixed(1)); tx.setAttribute("y", (p.y - 16).toFixed(1)); tx.textContent = `pris jusqu'à ${filHFr(filHM(fin))}`;
  });
  so.addEventListener("pointerup", () => {
    if (x0 == null) return; x0 = null; FIL.tire = Date.now();
    if (!fin) { fant.setAttribute("hidden", ""); return; }
    const r = filImprevu(fin, "imprévu"); vib(12); render();
    toast(filImprevuDit(r, fin), "annuler", filAnnule, 7000);
  });
  so.addEventListener("pointercancel", () => { x0 = null; fant.setAttribute("hidden", ""); });
}
/* glisser la phrase : pas suivant ou précédent */
try {
  let sx = null;
  $("point").addEventListener("touchstart", e => { if (cielJourOn()) sx = e.touches[0].clientX; }, { passive: true });
  $("point").addEventListener("touchend", e => { if (sx == null) return; const d = e.changedTouches[0].clientX - sx; sx = null; if (Math.abs(d) > 50) pasVa(d < 0 ? 1 : -1); }, { passive: true });
  $("point").addEventListener("click", () => { if (!cielJourOn()) return; const f = pasFocus(); if (f.i) { const p = $("cielPop"); if (p && !p.hidden) p.hidden = true; else filPop(f.i); } });
} catch (e) {}

/* ---------- les branchements ---------- */
{ const f = filPop; filPop = function(it){
    if (!cielJourOn()) return f.apply(this, arguments);
    const real = $("filPop"); const cp = $("cielPop"); if (!cp) return f.apply(this, arguments);
    cp.id = "filPop"; if (real) real.id = "filPopFil";
    try { f.apply(this, arguments); } finally { cp.id = "cielPop"; if (real) real.id = "filPop"; }
  }; }
{ const f = paintPoint; paintPoint = function(){ if (cielJourOn()) { try { const p = cielPhrase(); if (p) { $("point").textContent = p; return; } } catch (e) {} } return f.apply(this, arguments); }; }
{ const f = render; render = function(){
    const r = f.apply(this, arguments);
    try { cielPeint(); } catch (e) {}
    try { if (cielJourOn()) courtsPlanifie().catch(() => {}); } catch (e) {}
    return r;
  }; }
{ const f = markDone; markDone = function(it){ const r = f.apply(this, arguments); try { if (it && it.id === PAS.id) { PAS.id = null; const p = $("cielPop"); if (p) p.hidden = true; } } catch (e) {} return r; }; }
{ const f = filEcranDessin; filEcranDessin = function(){
    const o = f.apply(this, arguments);
    try { if (cielJourOn()) { const p = cielPhrase(), L = pasListe(), fo = pasFocus(), nx = L[fo.k + 1]; o.titre = p.length > 64 ? p.slice(0, 62) + "…" : p; o.texte = nx ? `Puis : ${nomCourtMin(nx)}${nx.time && nx.due === today() ? " à " + filHFr(nx.time) : ""}${L.length > 2 ? ` · ${L.length - 2} de plus` : ""}` : ""; } } catch (e) {}
    return o;
  }; }
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { $("cielChk").checked = CFG.ciel !== false; $("pasChk").checked = pasAutoOn(); } catch (e) {} return r; }; }
try {
  $("cielChk").onchange = () => { CFG.ciel = $("cielChk").checked; saveCfg(); render(); };
  $("pasChk").onchange = () => { CFG.pasAuto = $("pasChk").checked; saveCfg(); PAS.man = null; render(); };
} catch (e) {}
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const L = pasListe(), fo = pasFocus(), iv = cielIntervention(), nc = S.items.filter(i => !i.done && i.court).length;
      t += "\n" + ["", "LOT 80 · LE CIEL DU JOUR",
        `ciel ${cielJourOn() ? "actif" : "coupé (le fil au-dessus)"} · pas à pas ${pasOn() ? "oui" : "non"}${PAS.man && PAS.man.j === today() ? " (choisi)" : " (auto " + (pasAutoOn() ? "oui" : "non") + ")"} · pas ${fo.k + 1}/${L.length}${iv ? " · en intervention" : ""}`,
        `noms courts ${nc} · astres ${["veilB", "promB", "cielB", "sejB"].filter(id => $(id) && !$(id).hidden).length}`].join("\n");
    } catch (e) {}
    return t;
  }; }
window.addEventListener("resize", () => { try { cielPeint(); } catch (e) {} });
setInterval(() => { try { if (!document.hidden && cielJourOn()) { cielPeint(); if (!$("point").classList.contains("load")) paintPoint(); } } catch (e) {} }, 60e3);
setTimeout(() => { try { cielPeint(); paintPoint(); } catch (e) {} }, 450);

/* ===== lot 81 : où est monsieur (appli 0.9.22) =====
   Le téléphone sait : la voiture (Bluetooth), le Wi-Fi de la maison ou du travail, le mouvement, les zones (maison, travail,
   rendez-vous chez un client). La page prépare ce qu'il faut dire et faire à chaque passage, lit l'état, et réagit :
   l'espace pro au bureau, la fiche du client sur place, « tu y es » au magasin, le départ coché en montant en voiture. */
var PRES = { r: null, at: 0, tm: null, sig: "", fsig: "", geoEnCours: false };
const presNV = () => NATIVE && (NV || 0) >= 44;
function presOn(){ return CFG.presOn !== false && presNV(); }
const presLoc = () => Object.assign({ voitures: [], wifis: {}, autos: [], mouv: false }, LS.get("copilote_pres", {}) || {});   // reste dans le téléphone
const presLocSet = o => { LS.set("copilote_pres", Object.assign(presLoc(), o)); presConfSync(true); };
const presEtat = () => (PRES.r && PRES.r.etat) || null;
const presTravail = () => jvLieux().find(l => l.g.type === "travail") || null;
const PRES_NOM = { maison: "À la maison", route: "En route", gare: "Garé", travail: "Au travail", client: "Sur place", ailleurs: "Dehors" };
const PRES_SRC = { wifi: "Wi-Fi", bt: "voiture", zone: "GPS", "garé": "garé", "garé · Wi-Fi": "garé, Wi-Fi", lui: "toi", mouv: "mouvement", "présence": "" };
function presItem(id){ for (const sp of ["perso", "pro"]) { const i = (spaceState(sp).items || []).find(x => x.id === id); if (i) return { i, sp }; } return null; }
function presEtatTxt(r){
  const e = (r && r.etat) || {}; if (!e.k) return "Pas encore de passage vu.";
  const s = PRES_SRC[e.src] != null ? PRES_SRC[e.src] : e.src;
  return `${e.k === "client" && e.nom ? "Chez " + e.nom : PRES_NOM[e.k] || e.k}${e.k === "travail" && e.nom ? " · " + e.nom : ""} depuis ${filHFr(filHM(e.t))}${ymd(new Date(e.t)) !== today() ? " (" + jvJourTxt(ymd(new Date(e.t))) + ")" : ""}${s ? " · " + s : ""}.`;
}

/* ---------- ce que le téléphone dira et fera ---------- */
function presMsgs(){
  const t = today(), dispo = i => !i.due || i.due <= t;
  const tous = ["pro", "perso"].flatMap(sp => (spaceState(sp).items || []).filter(i => !i.done && !isMemo(i) && !isList(i) && dispo(i)).map(i => ({ i, sp })));
  const h = jvMaisonLieu(), tr = presTravail();
  const part = tous.filter(x => x.i.moment === "partant");
  const rentre = tous.filter(x => x.i.cat !== "courses" && (x.i.moment === "maison" || (h && x.i.lieuId === h.id)));
  const bureau = tous.filter(x => x.i.cat !== "courses" && (x.i.moment === "travail" || (tr && x.i.lieuId === tr.id)));
  const L = a => a.slice(0, 4).map(x => x.i.title).join(" · ") + (a.length > 4 ? ` · +${a.length - 4}` : "");
  const u = a => a.length === 1 ? `./?task=${a[0].i.id}&sp=${a[0].sp}` : "./";
  return {
    depart_maison: part.length ? { t: "Avant de partir", x: L(part), u: u(part) } : {},
    arrivee_maison: rentre.length ? { t: "De retour chez toi", x: L(rentre), u: u(rentre) } : {},
    arrivee_travail: bureau.length ? { t: "Au bureau", x: L(bureau), u: u(bureau) } : {}
  };
}
/* les rendez-vous du jour avec un endroit : un lieu habituel, ou l'adresse trouvée */
function presRdvs(){
  const t = today(), n = Date.now(), R = [];
  for (const sp of ["perso", "pro"]) for (const i of spaceState(sp).items || []) {
    if (i.done || i.cat !== "rdv" || i.due !== t || !i.time) continue;
    const s = filMs(t, i.time); if (s + 2 * 3600e3 < n) continue;
    const l = jvLieuDans(i), g = l && l.g.type !== "travail" ? l.g : i.geo && !i.geo.err ? i.geo : null; if (!g) continue;
    const h = jvMaisonLieu(); if (h && jvKm(g, h.g) < 0.3) continue;
    R.push({ i, sp, g, s, nom: (l && l.g.nom) || String(i.place || i.title).split(",")[0].trim().slice(0, 40) });
  }
  return R.slice(0, 8);
}
const presNote = i => (jvSansPlan(i.note || "").split("\n").map(x => x.trim()).filter(Boolean).slice(0, 2).join(" · ") || i.title).slice(0, 160);
function presFences(){
  if (!presOn()) return [];
  const F = [], h = jvMaisonLieu();
  if (h) F.push({ id: "pres-maison", lat: h.g.lat, lon: h.g.lon, r: 150, pres: { k: "maison", nom: h.g.nom } },
    { id: "pres-maison-sortie", lat: h.g.lat, lon: h.g.lon, r: 350, exit: true, pres: { k: "maison" } });
  for (const l of jvLieux().filter(l => l.g.type === "travail").slice(0, 3))
    F.push({ id: "pres-travail-" + l.id, lat: l.g.lat, lon: l.g.lon, r: 200, pres: { k: "travail", nom: l.g.nom, id: l.id } },
      { id: "pres-travail-sortie-" + l.id, lat: l.g.lat, lon: l.g.lon, r: 400, exit: true, pres: { k: "travail" } });
  for (const x of presRdvs())
    F.push({ id: "pres-rdv-" + x.i.id, lat: x.g.lat, lon: x.g.lon, r: 150, until: x.s + 3 * 3600e3, pres: { k: "client", nom: x.nom, id: x.i.id }, title: `Sur place · ${x.nom}`, body: presNote(x.i), url: `./?task=${x.i.id}&sp=${x.sp}` },
      { id: "pres-rdv-sortie-" + x.i.id, lat: x.g.lat, lon: x.g.lon, r: 300, exit: true, until: x.s + 4 * 3600e3, pres: { k: "client" } });
  return F;
}
async function presConfSync(force){
  if (!presNV()) return;
  const C = presLoc(), conf = { on: presOn(), voitures: C.voitures, wifis: C.wifis, mouv: !!C.mouv, autos: C.autos.filter(a => a.url), msgs: presMsgs() };
  const sig = JSON.stringify(conf);
  if (force || sig !== PRES.sig) { const r = await tn("presConf", { conf }); if (r && r.ok) PRES.sig = sig; }
  const fsig = JSON.stringify(presFences().map(f => [f.id, f.lat, f.lon, f.until || 0, f.body || ""]));
  if (fsig !== PRES.fsig) { PRES.fsig = fsig; jvGeoSync(); }
}
function presPlanifie(){ if (!presNV() || PRES.tm) return; PRES.tm = setTimeout(() => { PRES.tm = null; presGeoRdv().catch(() => {}).then(() => presConfSync()).catch(() => {}); }, 4000); }

/* ---------- l'adresse d'un rendez-vous chez un client : trouvée une fois, gardée dans le rendez-vous ---------- */
async function presGeoRdv(){
  if (PRES.geoEnCours || !presOn()) return; PRES.geoEnCours = true;
  try {
    const t = today(), dem = ymd(new Date(Date.now() + 864e5)); let k = 0;
    for (const sp of ["perso", "pro"]) {
      const st = spaceState(sp); let ch = false;
      for (const i of st.items || []) {
        if (k >= 3) break;
        if (i.done || i.cat !== "rdv" || !(i.due === t || i.due === dem) || i.geo || !/\S{3,}/.test(i.place || "") || jvLieuDans(i)) continue;
        k++;
        let g = null; try { g = await jvGeocode(i.place); } catch (e) {}
        i.geo = g && g.score >= 0.5 && busKey(i.place).split(" ").some(w => w.length > 3 && busKey(g.label + " " + g.city).includes(w)) ? { lat: g.lat, lon: g.lon, label: g.label, nom: g.city || String(i.place).split(",")[0].trim().slice(0, 40) } : { err: 1, t: Date.now() };
        ch = true;
      }
      if (ch) { putSpace(sp, st); if (sp === SPACE) for (const i of S.items) { if (i.geo && !i.geo.err && !i.jvBus) { const m = jvSortieMode(i); if (m) jvSortieFaire(i, m); } } }
    }
  } finally { PRES.geoEnCours = false; }
}
/* une adresse trouvée vaut un lieu pour l'heure de départ (sinon : seulement les lieux habituels) */
{ const f = jvSortieMode; jvSortieMode = function(it, sp0){
    const r = f.apply(this, arguments); if (r) return r;
    try {
      if (!(it && !it.done && it.cat === "rdv" && it.src !== "jarvis" && it.geo && !it.geo.err && /^\d{4}-\d{2}-\d{2}$/.test(it.due || "") && /^\d{1,2}:\d{2}$/.test(it.time || ""))) return r;
      if (JV_SANS_VOITURE.test([it.raw, it.title, jvSansPlan(it.note)].join(" "))) return r;
      if ((sp0 || SPACE) === "pro" && !CFG.jvPro) return r;
      return { mode: "voiture", l: { id: "geo-" + it.id, g: { nom: it.geo.nom || it.place, lat: it.geo.lat, lon: it.geo.lon, label: it.geo.label } }, sig: `voiture|${it.due}|${it.time}|geo:${it.geo.lat},${it.geo.lon}` };
    } catch (e) { return r; }
  }; }
/* le temps de route : celui de l'IGN (routes réelles, sans trafic), sinon l'estimation à vol d'oiseau */
async function presTrajet(a, b){
  try {
    const ac = new AbortController(), tm = setTimeout(() => ac.abort(), 6000);
    const u = `https://data.geopf.fr/navigation/itineraire?resource=bdtopo-osrm&profile=car&optimization=fastest&start=${a.lon},${a.lat}&end=${b.lon},${b.lat}&getSteps=false&getBbox=false&distanceUnit=kilometer&timeUnit=minute`;
    const r = await fetch(u, { signal: ac.signal }); clearTimeout(tm);
    const j = await r.json(), min = +j.duration, km = +j.distance;
    return min > 0 ? { km: Math.round(km), min: Math.round(min) + 3, ign: true } : null;
  } catch (e) { return null; }
}

/* ---------- lire l'état, réagir ---------- */
async function presLis(){
  if (!presNV()) return null;
  const r = await tn("presEtat"); if (!r) return null;
  PRES.r = r; PRES.at = Date.now();
  try { presReagit(r); } catch (e) {}
  return r;
}
function presReagit(r){
  const e = (r && r.etat) || {}, vu = +LS.get("copilote_pres_vu", 0) || 0;
  if (!e.k || !e.t || e.t <= vu) return;
  LS.set("copilote_pres_vu", e.t);
  if (Date.now() - e.t > 2 * 3600e3 || !presOn()) return;
  const d = new Date(), h = d.getHours(), we = d.getDay() === 0 || d.getDay() === 6;
  if (jourVue()) { try { render(); } catch (er) {} }   // lot 82 : l'ordre change, pas l'onglet
  else if (CFG.presEspace !== false) {
    if (e.k === "travail" && SPACE !== "pro") { switchSpace("pro"); toast(`Au bureau${e.nom ? " · " + e.nom : ""} : l'espace pro.`, "perso", () => switchSpace("perso"), 6000); }
    else if (e.k === "maison" && SPACE === "pro" && (h >= 17 || we)) { switchSpace("perso"); toast("À la maison : l'espace perso.", "pro", () => switchSpace("pro"), 6000); }
    else if (e.k === "client") { const x = presItem(e.id); if (x && x.sp !== SPACE) switchSpace(x.sp); }
  }
  if (e.k === "route") presDepartFait(e.t);
}
/* en montant en voiture : « Départ à 14h20 pour… » s'allume tout seul */
function presDepartFait(t0){
  for (const sp of ["perso", "pro"]) {
    const st = spaceState(sp); let ch = null;
    for (const i of st.items || []) {
      if (i.done || !i.jvFor || !/^D[ée]part à /.test(i.title || "") || i.due !== today() || !i.time) continue;
      const s = filMs(i.due, i.time); if (t0 < s - 45 * 60e3 || t0 > s + 40 * 60e3) continue;
      if (sp === SPACE) markDone(i); else { i.done = true; i.doneAt = Date.now(); }
      ch = i;
    }
    if (ch) { if (sp !== SPACE) putSpace(sp, st); else { try { render(); } catch (e) {} } toast("Départ noté. Bonne route.", "", null, 4000); }
  }
}
/* sur place chez un client : le mode intervention, même en avance */
{ const f = cielIntervention; cielIntervention = function(){
    const r = f.apply(this, arguments); if (r) return r;
    try {
      const e = presEtat(); if (!e || e.k !== "client" || Date.now() - e.t > 4 * 3600e3) return r;
      const x = presItem(e.id); if (!x || x.i.done) return r;
      const s = x.i.time && x.i.due === today() ? filMs(x.i.due, x.i.time) : Date.now();
      return { t: nomCourtMin(x.i), e: Math.max(Date.now() + 15 * 60e3, s + 3600e3), it: x.i, sur: true };
    } catch (er) { return r; }
  }; }
/* « tu y es » : un magasin avec la liste, un lieu où il y a quelque chose à faire (passé il y a moins de 30 min, voiture arrêtée) */
function presLieuVu(){
  const r = PRES.r, v = r && r.lieu, e = presEtat();
  if (!v || !v.id || !v.t || Date.now() - v.t > 30 * 60e3 || (e && e.k === "route" && e.t < v.t)) return "";
  const m = /^(courses|lieu)-(.+)$/.exec(v.id); if (!m) return /^colis-/.test(v.id) ? "Tu y es : ton colis t'attend ici." : "";
  const L = ["perso", "pro"].flatMap(sp => (spaceState(sp).items || []).filter(i => !i.done && i.lieuId === m[2]));
  if (!L.length) return "";
  if (m[1] === "courses") return `Tu y es : la liste de courses, ${L.length} article${L.length > 1 ? "s" : ""}.`;
  return `Tu y es : ${nomCourtMin(L[0])}${L.length > 1 ? `, et ${NB_F[Math.min(L.length - 1, 10)]} autre${L.length > 2 ? "s" : ""} chose${L.length > 2 ? "s" : ""}` : ""}.`;
}
{ const f = cielPhrase; cielPhrase = function(){
    try { if (filJour() === today()) { const v = presLieuVu(); if (v) return v; const e = presEtat(), iv = cielIntervention(); if (iv && iv.sur) return `Sur place : ${iv.t}.${iv.it && iv.it.note ? " " + presNote(iv.it).slice(0, 90) : ""}`; } } catch (er) {}
    return f.apply(this, arguments);
  }; }

/* ---------- l'astre « où » dans le ciel ---------- */
const PRES_IC = {
  maison: `<path d="M-6,0.5 L0,-5 L6,0.5 M-4.2,-1 V5 H4.2 V-1"/>`,
  route: `<rect x="-6" y="-3.2" width="12" height="5.6" rx="2"/><circle cx="-3.4" cy="3.8" r="1.4"/><circle cx="3.4" cy="3.8" r="1.4"/>`,
  gare: `<rect x="-5.5" y="-5.5" width="11" height="11" rx="2.6"/><path d="M-1.8,3.2 V-3 H0.9 a1.7,1.7 0 0,1 0,3.4 H-1.8"/>`,
  travail: `<path d="M-5,5.5 V-5 H2 V5.5 M2,-1 H5 V5.5 M-3,-2.5 H0 M-3,0.5 H0 M-3,3.5 H0"/>`,
  client: `<path d="M0,6 C-3.8,1.6 -5,-0.4 -5,-2 a5,5 0 0,1 10,0 c0,1.6 -1.2,3.6 -5,8 Z"/><circle cy="-2" r="1.5"/>`
};
function presAstre(){
  const sv = $("cielJour"); if (!sv || !presOn()) return;
  const e = presEtat(); if (!e || !PRES_IC[e.k] || Date.now() - e.t > 20 * 3600e3) return;
  let b = $("presB"); if (!b) { b = document.createElement("button"); b.id = "presB"; b.hidden = true; document.body.appendChild(b); b.onclick = presPop; }
  const W = sv.viewBox && sv.viewBox.baseVal ? sv.viewBox.baseVal.width : 360, n = sv.querySelectorAll(".cAstre").length;
  sv.insertAdjacentHTML("beforeend", `<g class="cAstre ou${e.k === "route" ? " vif" : ""}" data-b="presB" transform="translate(${W - 18 - n * 30},26)"><title>${esc(presEtatTxt(PRES.r))}</title>${PRES_IC[e.k]}<circle r="14" class="hit"/></g>`);
}
{ const f = cielPeint; cielPeint = function(){ const r = f.apply(this, arguments); try { presAstre(); } catch (e) {} return r; }; }
function presPop(){
  const p = $("cielPop"); if (!p) return;
  const r = PRES.r || {}, J = (r.journal || []).slice(-4).reverse();
  p.innerHTML = `<div class="fpT">${esc(presEtatTxt(r))}</div><div class="small">${J.map(j => `${filHFr(filHM(j.t))} · ${esc(j.k === "auto" ? "automatisme " + j.v : (PRES_NOM[j.k] || j.k) + (j.v ? " (" + j.v + ")" : ""))}`).join("<br>")}</div><div class="fpB"><button data-p="maison">je suis à la maison</button><button data-p="ailleurs">je suis parti</button></div>`;
  p.hidden = false;
  p.onclick = async ev => { const b = ev.target.closest("button[data-p]"); if (!b) return; p.hidden = true; const x = await tn("presPose", { k: b.dataset.p }); if (x) { PRES.r = x; } cielPeint(); paintPoint(); toast("noté"); };
}

/* ---------- « en partant », « en arrivant au bureau » : deux moments de plus dans la fiche ---------- */
{ const f = bmPose; bmPose = function(it, m, o){
    if ((m === "partant" || m === "travail") && it) {
      const tr = presTravail();
      if (it.moment === m && !(o && o.force)) { if (m === "travail" && tr && it.lieuId === tr.id) delete it.lieuId; delete it.moment; }
      else {
        if (m === "travail" && !tr) { toast("dis-moi d'abord où est ton travail (un lieu habituel « travail »)"); return false; }
        it.moment = m; it.time = null; it.notified = false;
        if (m === "travail") it.lieuId = tr.id;
      }
      if ($("edit") && $("edit").classList.contains("show") && $("eTime") && it.moment) $("eTime").value = "";
      if (o && o.st) putSpace(o.sp, o.st); else save();
      schedulePushSync(); presPlanifie();
      return true;
    }
    return f.apply(this, arguments);
  }; }
{ const f = bmChips; bmChips = function(it){
    const r = f.apply(this, arguments);
    try {
      const m = $("eMmt"); if (!m || !presOn() || m.querySelector("[data-m=partant]")) return r;
      const tr = presTravail(), rdv = it.cat === "rdv" ? " hidden" : "";
      m.insertAdjacentHTML("beforeend", `<button data-m="partant" class="${it.moment === "partant" ? "on" : ""}"${rdv}>en partant</button>` + (SPACE === "pro" && tr ? `<button data-m="travail" class="${it.moment === "travail" ? "on" : ""}"${rdv}>en arrivant au bureau</button>` : ""));
    } catch (e) {}
    return r;
  }; }
{ const f = whenLabel; whenLabel = function(i){ const s = f.apply(this, arguments); try { if (i && !i.done && i.moment === "partant") return "✦ en partant" + (s ? " · " + s : ""); if (i && !i.done && i.moment === "travail") return "✦ en arrivant au bureau" + (s ? " · " + s : ""); } catch (e) {} return s; }; }

/* ---------- les réglages ---------- */
async function presRegPeint(){
  let box = $("presReg");
  if (!box) {
    const ref = $("pasChk") && $("pasChk").closest("label"); if (!ref) return;
    ref.insertAdjacentHTML("afterend", `<div class="lab">Où je suis</div><div id="presReg" class="presReg"></div>`);
    box = $("presReg");
    box.onclick = async e => {
      const b = e.target.closest("button"); if (!b) return;
      if (b.dataset.pa) { await tn("presPerm", { quoi: b.dataset.pa }); presRegPeint(); return; }
      if (b.dataset.car) { const C = presLoc(); const v = C.voitures.includes(b.dataset.car) ? C.voitures.filter(x => x !== b.dataset.car) : [...C.voitures, b.dataset.car]; presLocSet({ voitures: v }); presRegPeint(); return; }
      if (b.dataset.wf) { const r = PRES.r || {}; if (!r.wifi) return; const C = presLoc(); C.wifis[r.wifi] = { k: b.dataset.wf, nom: b.dataset.wf === "travail" ? ((presTravail() || { g: {} }).g.nom || "travail") : "maison" }; presLocSet({ wifis: C.wifis }); toast(`retenu : ${r.wifi} = ${b.dataset.wf === "travail" ? "le travail" : "la maison"}`); presRegPeint(); return; }
      if (b.dataset.wx) { const C = presLoc(); delete C.wifis[b.dataset.wx]; presLocSet({ wifis: C.wifis }); presRegPeint(); return; }
      if (b.dataset.at) { presAutosLis(); $("presAutoSt").textContent = "j'essaie…"; const x = await tn("presTest", { quand: b.dataset.at }); const R = (x && x.res) || []; $("presAutoSt").textContent = R.length ? R.map(a => (a.ok ? "✓ " : "✗ ") + a.nom + (a.ok ? "" : a.code ? ` (${a.code})` : " (injoignable)")).join(" · ") : "aucune adresse pour ce moment"; return; }
    };
    box.onchange = e => {
      const t = e.target;
      if (t.id === "presChk") { CFG.presOn = t.checked; saveCfg(); presConfSync(true); jvGeoSync(); presRegPeint(); try { cielPeint(); paintPoint(); } catch (er) {} }
      else if (t.id === "presMvChk") { presLocSet({ mouv: t.checked }); if (t.checked) tn("presPerm", { quoi: "mouv" }); }
      else if (t.id === "presEspChk") { CFG.presEspace = t.checked; saveCfg(); }
      else if (t.id === "presAutoDep" || t.id === "presAutoArr") presAutosLis();
    };
  }
  if (!presNV()) { box.innerHTML = `<p class="small">${NATIVE ? "La voiture, le Wi-Fi et tes lieux demandent l'appli 0.9.22 (réglages → mettre à jour)." : "Seulement dans l'appli Android."}</p>`; return; }
  const r = (await presLis()) || {}, A = (await tn("presAppareils")) || {}, C = presLoc();
  const vus = (A.vus || []).filter(v => !(A.appaires || []).some(a => a.mac === v.mac)), cars = [...(A.appaires || []), ...vus];
  const auto = q => ((C.autos.find(a => a.quand === q) || {}).url || "");
  const W = Object.entries(C.wifis);
  box.innerHTML = `<label class="small" style="display:flex;gap:10px;align-items:center;margin-top:4px"><input type="checkbox" id="presChk" style="width:auto"${CFG.presOn !== false ? " checked" : ""}> Nestor sait où je suis : la voiture, le Wi-Fi de la maison, mes lieux et mes rendez-vous (rien ne quitte le téléphone)</label>
    <p class="small">${esc(presEtatTxt(r))}</p>
    ${CFG.presOn === false ? "" : `
    <div class="small pr">La voiture : ${!r.permBt ? `<button data-pa="bt">autoriser « Appareils à proximité »</button>` : cars.length ? cars.map(c => `<button data-car="${esc(c.mac)}" class="${C.voitures.includes(c.mac) || (!C.voitures.length && c.auto) ? "on" : ""}">${esc(c.nom || c.mac)}</button>`).join("") + (!C.voitures.length ? `<span> · l'autoradio est reconnu tout seul</span>` : "") : "aucun appareil Bluetooth appairé"}</div>
    <div class="small pr">Wi-Fi actuel : ${r.wifi ? `<b>${esc(r.wifi)}</b>${C.wifis[r.wifi] ? ` = ${C.wifis[r.wifi].k === "travail" ? "le travail" : "la maison"}` : `<button data-wf="maison">c'est la maison</button><button data-wf="travail">le travail</button>`}` : "aucun (ou la position n'est pas autorisée)"}</div>
    ${W.length ? `<div class="small pr">Retenus : ${W.map(([s, w]) => `<button data-wx="${esc(s)}">${esc(s)} · ${w.k === "travail" ? "travail" : "maison"} ✕</button>`).join("")}</div>` : ""}
    <label class="small" style="display:flex;gap:10px;align-items:center;margin-top:8px"><input type="checkbox" id="presMvChk" style="width:auto"${C.mouv ? " checked" : ""}> Sans Bluetooth, le mouvement dit que je suis en véhicule${C.mouv && !r.permMouv ? " (autorise « Activité physique »)" : ""}</label>
    <label class="small" style="display:flex;gap:10px;align-items:center;margin-top:8px"><input type="checkbox" id="presEspChk" style="width:auto"${CFG.presEspace !== false ? " checked" : ""}> Au bureau, l'espace pro ; à la maison le soir et le week-end, l'espace perso</label>
    <p class="small" style="margin-top:10px">Automatismes (ex. Home Assistant : éteindre les lumières oubliées). L'adresse reste dans le téléphone.</p>
    <div class="small pr"><span>En partant de la maison</span><input id="presAutoDep" placeholder="https://…/api/webhook/…" value="${esc(auto("depart_maison"))}"><button data-at="depart_maison">essayer</button></div>
    <div class="small pr"><span>En arrivant à la maison</span><input id="presAutoArr" placeholder="https://…/api/webhook/…" value="${esc(auto("arrivee_maison"))}"><button data-at="arrivee_maison">essayer</button></div>
    <p class="small" id="presAutoSt"></p>`}`;
}
function presAutosLis(){
  const L = [["depart_maison", "presAutoDep", "En partant de la maison"], ["arrivee_maison", "presAutoArr", "En arrivant à la maison"]]
    .map(([q, id, nom]) => ({ quand: q, url: (($(id) || {}).value || "").trim(), nom })).filter(a => /^https?:\/\/\S+$/.test(a.url));
  presLocSet({ autos: L });
}
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { await presRegPeint(); } catch (e) {} return r; }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const r = presNV() ? (await presLis()) || {} : {}, C = presLoc(), F = presFences();
      t += "\n" + ["", "LOT 81 · OÙ EST MONSIEUR",
        `présence ${presOn() ? "active" : presNV() ? "coupée" : "appli < 0.9.22"} · ${presEtatTxt(r)}`,
        `voitures ${C.voitures.length || "auto"} · Wi-Fi ${Object.keys(C.wifis).length} · mouvement ${C.mouv ? "oui" : "non"} · automatismes ${C.autos.length} · zones ${F.length} (rdv ${presRdvs().length})`,
        `permissions : Bluetooth ${r.permBt ? "oui" : "non"} · activité ${r.permMouv ? "oui" : "non"} · Wi-Fi vu ${r.wifi ? "oui" : "non"}`,
        ...(r.journal || []).slice(-6).map(j => `  ${filHFr(filHM(j.t))} ${j.k}${j.v ? " · " + String(j.v).length + " car." : ""}`)].join("\n");
    } catch (e) {}
    return t;
  }; }

/* ---------- branchements ---------- */
{ const f = render; render = function(){ const r = f.apply(this, arguments); try { presPlanifie(); } catch (e) {} return r; }; }
try { if (NATIVE && TN && TN.addListener) TN.addListener("presence", () => setTimeout(() => { presLis().then(() => { try { cielPeint(); paintPoint(); } catch (e) {} }).catch(() => {}); }, 300)); } catch (e) {}
document.addEventListener("visibilitychange", () => { if (!document.hidden && presNV()) presLis().then(() => { try { cielPeint(); paintPoint(); } catch (e) {} }).catch(() => {}); });
setTimeout(async () => {
  try {
    if (!presNV()) return;
    await presLis(); presConfSync(true); try { cielPeint(); paintPoint(); } catch (e) {}
    // une seule fois : la voiture demande « Appareils à proximité »
    if (presOn() && PRES.r && !PRES.r.permBt && !LS.get("copilote_pres_demande", false)) {
      LS.set("copilote_pres_demande", true);
      toast("Pour savoir quand tu prends la voiture, j'ai besoin des « Appareils à proximité ».", "autoriser", () => tn("presPerm", { quoi: "bt" }), 12000);
    }
  } catch (e) {}
}, 2600);

/* ===== lot 82 : « jour », pro et perso dans un seul ciel =====
   Rien ne change dans le stockage : SPACE reste l'espace de rangement. « jour » n'est qu'une vue : le temps d'un dessin,
   S porte les deux espaces ; au premier toucher d'une chose de l'autre côté, le rangement la suit sans changer de vue. */
var JREEL = null, JOUR = { on: false, m: "", cache: 0 };
function jourVue(){ return !!(JOUR && JOUR.on); }
const jourAutre = () => SPACE === "pro" ? "perso" : "pro";
{ const f = LS.set; LS.set = function(k, v){ if (JREEL && v === S && k === SKEY(SPACE)) v = JREEL; return f.call(this, k, v); }; }   // jamais la vue mêlée dans le stockage
function jourMele(fn, ctx, args){
  if (!jourVue() || JREEL) return fn.apply(ctx, args);
  const reel = S, ailleurs = (spaceState(jourAutre()).items || []).filter(i => !isMemo(i));
  nettoieHeures({ items: ailleurs });
  JREEL = reel; S = Object.assign({}, reel, { items: reel.items.concat(ailleurs) });
  try { return fn.apply(ctx, args); } finally { S = JREEL; JREEL = null; }
}
const jourReel = () => JREEL || S;
function jourSp(id){ return (jourReel().items || []).some(i => i.id === id) ? SPACE : jourAutre(); }
/* le rangement suit, en silence : ni la vue ni les feuilles ne bougent */
function jourBascule(sp){
  if (sp === SPACE || JREEL) return;
  save(); saveCfg();
  SPACE = sp; LS.set("zap_space", sp);
  Object.assign(CFG, CFG.sp[sp] || PERSO_DEFAULTS);
  CATS = sp === "perso" ? CATS_PERSO : CATS_PRO;
  S = nettoieHeures(LS.get(SKEY(sp), null) || { items: [], doneDays: [] });
}
function jourPrends(id){ if (jourVue() && !JREEL && !S.items.some(i => i.id === id) && (spaceState(jourAutre()).items || []).some(i => i.id === id)) jourBascule(jourAutre()); }
/* ---------- le moment ---------- */
const jourWE = () => { const d = new Date().getDay(); return d === 0 || d === 6; };
const jourDortH = () => /^\d\d:\d\d$/.test(CFG.jourDortH || "") ? CFG.jourDortH : "19:00";
function jourNuitPro(){ const h = nowHM(); return reposA(today(), h) || jourWE() || h >= jourDortH() || h < "07:00"; }
const jourDort = (i, sp) => jourVue() && sp === "pro" && !i.done && +i.u !== 3 && !filRigide(i) && jourNuitPro();
function jourBlocSp(b){
  if (b.id) return jourSp(b.id);
  const t = " " + norm(b.t) + " ", a = (l) => l.some(x => x && x.length > 2 && t.includes(norm(x)));
  const noms = sp => (jvNomsCh(sp) + "," + String(jvPer(sp, "team")).split("\n").map(l => l.split(":")[0]).join(",")).split(",").map(x => x.trim());
  if (/\b(sav|chantier|client|intervention|vpi|devis|livraison|astreinte|reunion|visite technique|mise en service)\b/.test(t) || a(noms("pro"))) return "pro";
  if (/\b(golf|medecin|dentiste|docteur|ecole|college|lycee|anniversaire|cinema|coiffeur|enfants|famille|resto|restaurant)\b/.test(t) || a(noms("perso"))) return "perso";
  const d = new Date(b.s), h = d.getHours() + d.getMinutes() / 60;
  return d.getDay() % 6 && h >= 7 && h < 18.5 && !reposA(ymd(d), filHM(b.s)) ? "pro" : "perso";
}
function jourBlocCls(b){ if (!jourVue()) return ""; const sp = jourBlocSp(b); return " jsp-" + sp + (sp === "pro" && jourNuitPro() ? " jdort" : ""); }
function jourLieu(){ try { const e = presOn() && presEtat(); return e && Date.now() - e.t < 10 * 3600e3 ? e.k : ""; } catch (er) { return ""; } }
/* pro ou perso, là, maintenant : ce qui est en cours, puis le lieu, puis l'heure */
function jourMoment(){
  const n = Date.now(), t = today(), h = nowHM();
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (!i.done && i.cat === "rdv" && i.due === t && i.time) { const s = filMs(t, i.time); if (s <= n && n < s + 3600e3) return sp; }
  const b = (BM.ev[t] || []).find(x => x.s <= n && n < x.e); if (b) return jourBlocSp(b);
  if (reposA(t, h)) return "perso";   // lot 83 : jour off, même en passant au bureau
  const l = jourLieu();
  if (l === "travail") return "pro";
  if (l === "maison" && (h >= "17:00" || jourWE())) return "perso";
  return jourNuitPro() ? "perso" : "pro";
}
/* ---------- la teinte et le sélecteur ---------- */
function jourPaint(){
  document.body.classList.toggle("vueJour", jourVue());
  if (!jourVue()) { [...$("spc").children].forEach(b => b.classList.toggle("on", b.dataset.sp === SPACE)); return; }
  const m = jourMoment(), change = document.body.dataset.space !== m;
  JOUR.m = m; document.body.dataset.space = m;
  [...$("spc").children].forEach(b => b.classList.toggle("on", b.dataset.sp === "jour"));
  if (change) applyVisual();
}
{ const f = paintSpace; paintSpace = function(){ f.apply(this, arguments); jourPaint(); }; }
{ const f = switchSpace; switchSpace = function(sp){
    if (!jourVue()) return f.apply(this, arguments);
    if (sp === SPACE) return;
    hide(); jourBascule(sp); render();   // un lien, un rappel : on reste sur « jour »
  }; }
function jourMets(on){
  JOUR.on = !!on; showFar = false; showDone = false; showListe = false; PAS.id = null; PAS.idx = 0;
  paintSpace(); applyVisual(); render();
}
$("spc").onclick = e => {
  const b = e.target.closest("button"); if (!b) return; const sp = b.dataset.sp;
  if (listening || typing) { stopListen(); idle(); }
  if (sp === "jour") { if (!jourVue()) { hide(); jourMets(true); vib(10); } return; }
  if (!jourVue()) return switchSpace(sp);
  hide(); jourBascule(sp); jourMets(false); vib(10);
};
/* ---------- l'ordre : la journée ; à heure égale ou sans heure, le moment d'abord, le pro endormi en dernier ---------- */
{ const f = filEnsuite; filEnsuite = function(open){
    const L = f.apply(this, arguments); if (!jourVue()) return L;
    const m = jourMoment(), t = today(), cle = i => i.time ? (i.due === t ? i.time : "99") : (i.moment === "libre" && BM.prevu[i.id] ? filHM(BM.prevu[i.id]) : "98");
    return L.sort((a, b) => cle(a).localeCompare(cle(b)) || (+(+b.u === 3) - +(+a.u === 3)) || (+(jourSp(b.id) === m) - +(jourSp(a.id) === m)) || (+b.u - +a.u) || (a.created - b.created));
  }; }
{ const f = pasListe; pasListe = function(){
    return jourMele(function(){
      const L = f.apply(this, arguments); if (!jourVue()) return L;
      const dort = L.filter(i => jourDort(i, jourSp(i.id)));
      return L.filter(i => !dort.includes(i)).concat(dort);
    }, this, arguments);
  }; }
/* ---------- la phrase annonce les bascules ---------- */
function jourBascules(){
  const n = Date.now(), t = today(); if (filJour() !== t) return "";
  const L = [];
  for (const i of S.items) if (!i.done && !isMemo(i) && !isList(i) && i.due === t && i.time && !jourDort(i, jourSp(i.id))) { const s = filMs(t, i.time); L.push({ s, e: s + (i.cat === "rdv" ? 3600e3 : 1800e3), sp: jourSp(i.id), nom: nomCourtMin(i) }); }
  for (const b of BM.ev[t] || []) L.push({ s: b.s, e: b.e, sp: jourBlocSp(b), nom: filCourt(b.t) });
  const pro = L.filter(x => x.sp === "pro" && x.e > n), per = L.filter(x => x.sp === "perso" && x.s > n).sort((a, b) => a.s - b.s);
  if (!pro.length) return "";
  const fin = Math.max(...pro.map(x => x.e)), apres = per.find(x => x.s >= fin - 5 * 60e3);
  if (apres && fin - n <= 45 * 60e3 && pro.some(x => x.s <= n + 15 * 60e3)) return `Fin de la partie pro à ${filHFr(filHM(fin))} ; ensuite : ${apres.nom} à ${filHFr(filHM(apres.s))}.`;
  const reprise = pro.filter(x => x.s > n).sort((a, b) => a.s - b.s)[0];
  if (reprise && reprise.s - n <= 30 * 60e3 && !pro.some(x => x.s <= n) && L.some(x => x.sp === "perso" && x.s <= n && x.e > n - 45 * 60e3)) return `Place au pro à ${filHFr(filHM(reprise.s))} : ${reprise.nom}.`;
  return "";
}
{ const f = cielPhrase; cielPhrase = function(){
    return jourMele(function(){
      const p = f.apply(this, arguments); if (!jourVue() || /^(Tu y es|Sur place)/.test(p)) return p;
      return jourBascules() || p;
    }, this, arguments);
  }; }
/* ---------- les dessins, les deux espaces ensemble ---------- */
{ const f = filDonnees; filDonnees = function(){ return jourMele(f, this, arguments); }; }
{ const f = cielIntervention; cielIntervention = function(){ return jourMele(f, this, arguments); }; }
{ const f = filPhrase; filPhrase = function(){ return jourMele(f, this, arguments); }; }
{ const f = filEcranDessin; filEcranDessin = function(){ return jourMele(f, this, arguments); }; }
{ const f = idleHint; idleHint = function(){ return jourMele(f, this, arguments); }; }
{ const f = paintPoint; paintPoint = function(){ return jourMele(f, this, arguments); }; }
{ const f = scheduleBrief; scheduleBrief = function(){ if (jourVue()) return; return f.apply(this, arguments); }; }   // la phrase de « jour » est locale : rien à payer
{ const f = cielPeint; cielPeint = function(){
    return jourMele(function(){
      const r = f.apply(this, arguments);
      if (jourVue()) { jourPaint(); document.querySelectorAll(".stage .fP[data-id]").forEach(g => { const id = g.dataset.id, i = S.items.find(x => x.id === id); if (!i) return; const sp = jourSp(id); g.classList.add("jsp-" + sp); g.classList.toggle("jdort", jourDort(i, sp)); }); }
      return r;
    }, this, arguments);
  }; }
{ const f = itHTML; itHTML = function(i){
    if (!jourVue()) return f.apply(this, arguments);
    const sp = jourSp(i.id), c = CATS; CATS = sp === "perso" ? CATS_PERSO : CATS_PRO;
    try { return f.apply(this, arguments).replace('<div class="tt">', `<div class="tt"><i class="jpt jsp-${sp}" title="${sp}"></i>`).replace('<div class="it ', `<div class="it ${jourDort(i, sp) ? "jdort " : ""}`); } finally { CATS = c; }
  }; }
{ const f = render; render = function(){ const r = jourMele(f, this, arguments); try { if (jourVue()) jourPaint(); } catch (e) {} return r; }; }
/* ---------- agir dans l'autre espace ---------- */
["pointerdown", "click"].forEach(ev => document.addEventListener(ev, e => { const x = jourVue() && e.target.closest && e.target.closest("[data-id]"); if (x) jourPrends(x.dataset.id); }, true));
function jourChose(it){ if (!jourVue() || !it || !it.id || S.items.includes(it)) return it; jourPrends(it.id); return S.items.find(i => i.id === it.id) || it; }
{ const f = filPop; filPop = function(it){ return f.call(this, jourChose(it)); }; }
{ const f = openEdit; openEdit = function(it, ...a){ return f.call(this, jourChose(it), ...a); }; }
{ const f = openFiche; openFiche = function(it, ...a){ return f.call(this, jourChose(it), ...a); }; }
{ const f = markDone; markDone = function(it, ...a){ return f.call(this, jourChose(it), ...a); }; }
{ const f = openPostpone; openPostpone = function(it, ...a){ return f.call(this, jourChose(it), ...a); }; }   // v187 : reporter une tâche de l'autre espace (notification, Nestor)
{ const f = filCaser; filCaser = function(){
    if (!jourVue()) return f.apply(this, arguments);
    const L = jourMele(() => { const D = filDonnees(today()); return [...D.retard, ...D.flott].filter(i => !i.time).map(i => ({ id: i.id, sp: jourSp(i.id) })); }, this, []);
    if (L.length && !L.some(x => x.sp === SPACE)) jourBascule(L[0].sp);
    return f.apply(this, arguments);
  }; }
/* ajouter depuis « jour » : le rangement part du moment (heure, lieu, bloc en cours) ; le tri fait le reste */
function jourAligne(){ if (jourVue() && !listening && !typing && !document.querySelector(".sheet.show")) jourBascule(jourMoment()); }
{ const f = startListen; startListen = function(){ jourAligne(); return f.apply(this, arguments); }; }
{ const f = capture; capture = function(){ jourAligne(); return f.apply(this, arguments); }; }
/* ---------- réglages, ouverture, rapport ---------- */
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { $("jourChk").checked = CFG.jour !== false; $("jourDortH").value = jourDortH(); } catch (e) {} return r; }; }
try {
  $("jourChk").onchange = () => { CFG.jour = $("jourChk").checked; saveCfg(); jourMets(CFG.jour); };
  $("jourDortH").onchange = () => { CFG.jourDortH = $("jourDortH").value || "19:00"; saveCfg(); render(); };
} catch (e) {}
document.addEventListener("visibilitychange", () => {
  if (document.hidden) { JOUR.cache = Date.now(); return; }
  if (CFG.jour !== false && !jourVue() && JOUR.cache && Date.now() - JOUR.cache > 30 * 60e3 && !listening && !typing && !document.querySelector(".sheet.show")) jourMets(true);   // après une vraie coupure, on revient à « jour »
});
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const n = sp => (spaceState(sp).items || []).filter(i => !i.done && !isMemo(i) && !isList(i)).length;
      t += "\n" + ["", "LOT 82 · LA JOURNÉE",
        `vue ${jourVue() ? "jour" : SPACE} · ouvre sur jour ${CFG.jour !== false ? "oui" : "non"} · moment ${jourMoment()} · lieu ${jourLieu() || "inconnu"}`,
        `rangement ${SPACE} · ouvertes pro ${n("pro")}, perso ${n("perso")} · pro endormi ${jourNuitPro() ? "oui" : "non"} (dès ${jourDortH()})`].join("\n");
    } catch (e) {}
    return t;
  }; }
if (CFG.jour !== false) jourMets(true); else jourPaint();


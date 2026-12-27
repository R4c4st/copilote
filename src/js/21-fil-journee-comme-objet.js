/* ======================================================================
   lot 77 · le Fil : la journée comme un objet vivant, à la place des compteurs
   - le fil du jour (7 h → 22 h) : un curseur « maintenant », chaque chose à sa place ;
     faite : une étoile d'or là où elle a été faite ; rendez-vous : un anneau ; pilier : un losange ;
     à rattraper : orange ; « dès que j'ai un moment » : un point creux là où Nestor l'a posé ; à caser : des perles au bout du fil
   - l'élasticité : ce qui est souple et que l'heure a dépassé glisse seul au prochain trou (on le voit glisser)
   - le geste imprévu : on tire le curseur vers la droite (« je suis pris jusqu'à 12 h ») et le souple se décale
   - les piliers : ce qu'il doit s'obliger à faire ; protégés, jamais perdus en silence ; « parole envers toi-même »
   - la phrase de Nestor se lit sur le fil ; « ensuite » remplace matin / après-midi / soir ; colis, liste et mémos passent au tiroir
   - retour à l'ancien accueil d'une case dans les réglages
   ====================================================================== */
var FIL = Object.assign({ j: "", imp: [] }, LS.get("copilote_fil", {}) || {});
if (FIL.j !== today()) { FIL.j = today(); FIL.imp = []; }
FIL.vu = {};
function filOn(){ return CFG.filOn !== false; }
function filElast(){ return CFG.filElast !== false; }
function filSauve(){ LS.set("copilote_fil", { j: FIL.j, imp: (FIL.imp || []).slice(-12) }); }
const filRigide = i => !!(i && (i.cat === "rdv" || i.fixe || i.book));
const filMs = (d, hm) => new Date(`${d}T${hm}:00`).getTime();
const filHM = t => { const d = new Date(t); return pad(d.getHours()) + ":" + pad(d.getMinutes()); };
const filCourt = t => { const x = String(t || "").replace(/\s*\([^)]*\)/g, "").trim(); if (x.length <= 34) return x.charAt(0).toLowerCase() + x.slice(1); const c = x.slice(0, 32), k = c.lastIndexOf(" "); let y = (k > 16 ? c.slice(0, k) : c).replace(/[\s,;:·-]+$/, ""); for (let r = 0; r < 3; r++) y = y.replace(/\s+(de|du|des|la|le|les|l'|d'|à|au|aux|et|ou|en|pour|chez|sur|avec|un|une)$/i, ""); return y.charAt(0).toLowerCase() + y.slice(1) + "…"; };   // lot 80 : coupé au mot, jamais « à L »
const filHFr = hm => { const [a, b] = String(hm).split(":"); return `${+a} h${b && b !== "00" ? " " + b : ""}`; };
/* le jour que montre le fil : aujourd'hui ; le soir venu, quand il ne reste plus rien à heure fixe, demain */
function filJour(){
  const t = today(), h = nowHM();
  if (h >= "21:00" && !S.items.some(i => !i.done && i.due === t && i.time && i.time > h)) return jvAjoute(t, 1);
  return t;
}
function filDonnees(day){
  const t = today(), estAuj = day === t, n = Date.now();
  const open = S.items.filter(i => !i.done && !isMemo(i) && !isList(i));
  const timed = open.filter(i => i.due === day && i.time).sort((a, b) => a.time.localeCompare(b.time));
  const libres = open.filter(i => !i.time && i.moment === "libre" && BM.prevu[i.id] && ymd(new Date(BM.prevu[i.id])) === day);
  const flott = open.filter(i => !i.time && !libres.includes(i) && (estAuj ? (APERCU.includes(bucket(i)) && !(i.due && i.due < t)) : i.due === day));
  const retard = estAuj ? open.filter(i => i.due && i.due < t && !isMemo(i)) : [];
  const faits = estAuj ? S.items.filter(i => i.done && i.doneAt && ymd(new Date(i.doneAt)) === t && !isMemo(i) && !isList(i)) : [];
  const busy = (typeof bmBusy === "function" ? bmBusy(day) : []).filter(b => !b.id && !(FIL.imp || []).some(x => x.s === b.s && x.e === b.e) && !(estAuj && typeof filVecuJour === "function" && filVecuJour().some(v => v.s === b.s)));   // l'agenda seul : imprévus et vécu ont leur propre dessin
  const imp = estAuj ? (FIL.imp || []) : [];
  const ts = [...timed.map(i => filMs(day, i.time)), ...libres.map(i => BM.prevu[i.id]), ...busy.flatMap(b => [b.s, b.e]), ...imp.flatMap(b => [b.s, b.e]), ...faits.map(i => i.doneAt)];
  if (estAuj) ts.push(n);
  const hs = ts.filter(Boolean).map(x => { const d = new Date(x); return ymd(d) === day ? d.getHours() + d.getMinutes() / 60 : null; }).filter(x => x != null);
  const h0 = Math.max(0, Math.min(7, Math.floor(Math.min(...hs, 24)))), h1 = Math.min(24, Math.max(22, Math.ceil(Math.max(...hs, 0) + 0.5)));
  return { day, estAuj, timed, libres, flott, retard, faits, busy, imp, h0, h1, t0: filMs(day, pad(h0) + ":00"), t1: filMs(day, pad(h0) + ":00") + (h1 - h0) * 3600e3 };
}
/* le prochain trou d'au moins « min » minutes ce jour-là (8 h → 20 h 30) : agenda, rendez-vous, imprévus et tout ce qui a une heure */
function filTrou(from, min, day, sauf){
  const occ = bmBusy(day).slice();
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (!i.done && i.due === day && i.time && !(sauf && sauf.has(i.id))) { const s = filMs(day, i.time); occ.push({ s, e: s + 25 * 60e3 }); }
  occ.sort((a, b) => a.s - b.s);
  let a = Math.ceil(Math.max(from, filMs(day, "08:00")) / 300e3) * 300e3; const fin = filMs(day, "20:30"), m = min * 60e3;
  for (const b of occ) { if (b.e <= a) continue; if (b.s - a >= m) break; a = Math.ceil(Math.max(a, b.e + 5 * 60e3) / 300e3) * 300e3; }
  return fin - a >= m ? a : 0;
}
/* l'élasticité : le souple que l'heure a dépassé (de 20 min) glisse au prochain trou du jour ; les rendez-vous, l'heure fixe et l'urgent restent */
function filGlisse(){
  if (!filOn() || !filElast() || l1Susp()) return [];   // lot 1 : suspendu, rien ne glisse tout seul
  const n = Date.now(), t = today(), h = nowHM();
  if (h < "08:00" || h > "20:30") return [];
  if (document.querySelector(".sheet.show")) return [];   // jamais pendant qu'il modifie quelque chose
  const bouges = [];
  for (const sp of ["pro", "perso"]) {
    const st = spaceState(sp); let ch = false;
    const L = (st.items || []).filter(i => !i.done && !isMemo(i) && !isList(i) && i.due === t && i.time && !filRigide(i) && +i.u !== 3 && !(sp === "pro" && reposCalme(i, t, i.time)) && filMs(t, i.time) + 20 * 60e3 < n).sort((a, b) => a.time.localeCompare(b.time));
    for (const i of L) {
      const s = filTrou(n + 5 * 60e3, 20, t, new Set([i.id])); if (!s) continue;
      i.glisse = { de: (i.glisse && i.glisse.de) || i.time, n: ((i.glisse && i.glisse.n) || 0) + 1, t: n, avant: i.time };
      i.time = filHM(s); i.notified = false; ch = true;
      bouges.push({ it: i, sp, de: i.glisse.avant });
    }
    if (ch) { if (sp === SPACE) save(); else putSpace(sp, st); }
  }
  if (bouges.length) { schedulePushSync(); FIL.dernier = { t: n, L: bouges.map(b => ({ id: b.it.id, sp: b.sp, de: b.de })) }; }
  return bouges;
}
/* le geste « imprévu » : bloquer [maintenant, fin] et décaler ce qui est souple dedans (ou déjà dépassé) au-delà */
function filImprevu(fin, quoi){
  const n = Date.now(), t = today(); fin = Math.max(n + 15 * 60e3, Math.min(fin, filMs(t, "23:30")));
  const avant = [];
  FIL.imp = (FIL.imp || []).concat([{ s: n, e: fin, t: String(quoi || "imprévu").slice(0, 40) }]); filSauve();
  const bouges = [], restent = [];
  for (const sp of ["pro", "perso"]) {
    const st = spaceState(sp); let ch = false;
    const L = (st.items || []).filter(i => !i.done && !isMemo(i) && !isList(i) && i.due === t && i.time && filMs(t, i.time) < fin && filMs(t, i.time) > n - 6 * 3600e3).sort((a, b) => a.time.localeCompare(b.time));
    for (const i of L) {
      if (filRigide(i) || +i.u === 3) { if (filMs(t, i.time) >= n) restent.push(i); continue; }
      const s = filTrou(fin + 5 * 60e3, 20, t, new Set(L.filter(z => !bouges.some(b => b.it === z)).map(z => z.id))); if (!s) { restent.push(i); continue; }
      avant.push({ id: i.id, sp, time: i.time, glisse: i.glisse ? Object.assign({}, i.glisse) : null });
      i.glisse = { de: (i.glisse && i.glisse.de) || i.time, n: ((i.glisse && i.glisse.n) || 0) + 1, t: n, avant: i.time };
      i.time = filHM(s); i.notified = false; ch = true;
      bouges.push({ it: i, sp });
    }
    if (ch) { if (sp === SPACE) save(); else putSpace(sp, st); }
  }
  schedulePushSync();
  FIL.annule = { avant, imp: FIL.imp.length - 1 };
  return { bouges, restent };
}
function filAnnule(){
  const a = FIL.annule; if (!a) return;
  for (const x of a.avant) { const st = spaceState(x.sp), i = st.items.find(z => z.id === x.id); if (!i) continue; i.time = x.time; if (x.glisse) i.glisse = x.glisse; else delete i.glisse; if (x.sp === SPACE) save(); else putSpace(x.sp, st); }
  if (a.imp != null) FIL.imp.splice(a.imp, 1);
  FIL.annule = null; filSauve(); schedulePushSync(); render();
}
function filImprevuDit(r, fin){
  const n = r.bouges.length;
  return `Pris jusqu'à ${filHFr(filHM(fin))} : ${n ? `${n === 1 ? "une chose glisse" : n + " choses glissent"} (${r.bouges.slice(0, 2).map(b => filCourt(b.it.title) + " → " + filHFr(b.it.time)).join(", ")})` : "rien à décaler"}${r.restent.length ? ` ; ${r.restent.length === 1 ? "reste fixe" : "restent fixes"} : ${r.restent.slice(0, 2).map(i => filCourt(i.title)).join(", ")}` : ""}.`;
}
/* « ensuite » : les trois prochaines, dans l'ordre du fil */
function filEnsuite(open){
  const t = today(), h = nowHM();
  const cle = i => i.time ? (i.due === t ? i.time : "99") : (i.moment === "libre" && BM.prevu[i.id] ? filHM(BM.prevu[i.id]) : "98");
  return open.filter(i => APERCU.includes(bucket(i)) && !(i.time && i.due === t && i.time < h && filRigide(i)))
    .sort((a, b) => cle(a).localeCompare(cle(b)) || (+b.u - +a.u) || (a.created - b.created));
}
/* la phrase lue sur le fil (sans Haiku : rapide, juste, gratuite) */
function filPhrase(){
  const day = filJour(), D = filDonnees(day), n = Date.now(), h = nowHM();
  const avenir = [...D.timed.filter(i => !D.estAuj || i.time >= h).map(i => ({ i, t: filMs(day, i.time) })), ...D.libres.map(i => ({ i, t: BM.prevu[i.id] }))].sort((a, b) => a.t - b.t);
  const nb = k => k <= 10 ? NB_F[k] : String(k), cap = s => s.charAt(0).toUpperCase() + s.slice(1);
  if (!D.estAuj) {
    if (!avenir.length && !D.flott.length) return "Demain s'annonce dégagé.";
    return `Demain : ${avenir.length ? `${filCourt(avenir[0].i.title)} à ${filHFr(filHM(avenir[0].t))}` : `${nb(D.flott.length)} chose${D.flott.length > 1 ? "s" : ""} à caser`}${avenir.length > 1 ? `, puis ${nb(avenir.length - 1)} autre${avenir.length > 2 ? "s" : ""}` : ""}.`;
  }
  const reste = avenir.length + D.flott.length + D.retard.length;
  if (!reste) return D.faits.length ? `Tout est réglé. ${cap(nb(D.faits.length))} étoile${D.faits.length > 1 ? "s" : ""} sur le fil aujourd'hui.` : "Journée dégagée.";
  // le premier trou d'au moins une heure (rendez-vous, agenda, imprévus et choses à heure fixe comptent)
  const occ = [...D.busy, ...D.imp, ...D.timed.map(i => ({ s: filMs(day, i.time), e: filMs(day, i.time) + 30 * 60e3 })), ...D.libres.map(i => ({ s: BM.prevu[i.id], e: BM.prevu[i.id] + 25 * 60e3 }))].sort((a, b) => a.s - b.s);
  let a = Math.max(n, filMs(day, "08:30")), trou = 0; const finJ = filMs(day, "19:30");
  for (const b of occ) { if (b.e <= a) continue; if (b.s - a >= 60 * 60e3) { trou = a; break; } a = Math.max(a, b.e); }
  if (!trou && finJ - a >= 60 * 60e3) trou = a;
  const pil = [...D.timed, ...D.flott].find(i => i.pilier && !(i.time && i.time < h));
  const ratt = D.retard.length + D.timed.filter(i => i.time < h && !filRigide(i)).length;
  const fixe = avenir.find(x => !D.libres.includes(x.i)) || avenir[0];
  const parts = [];
  if (ratt) parts.push(`${nb(ratt)} chose${ratt > 1 ? "s" : ""} à rattraper`);
  if (fixe) parts.push(`${parts.length ? "puis " : ""}${filCourt(fixe.i.title)} à ${filHFr(filHM(fixe.t))}`);
  if (trou && D.flott.length && (!fixe || trou > fixe.t || !ratt)) parts.push(`un trou à ${filHFr(filHM(Math.ceil(trou / 900e3) * 900e3))} pour ${filCourt(D.flott[0].title)}`);
  else if (D.flott.length + D.libres.length && parts.length < 2) parts.push(`${nb(D.flott.length + D.libres.length)} chose${D.flott.length + D.libres.length > 1 ? "s" : ""} à caser`);
  let p = parts.length ? cap(parts.slice(0, 2).join(parts.length > 2 ? ", " : (ratt && fixe ? ", " : " ; "))) + "." : "";
  if (pil && p.length < 70) p += ` Ton pilier : ${filCourt(pil.title)}.`;
  else { const g = S.items.filter(i => !i.done && i.glisse && i.due === today() && ymd(new Date(i.glisse.t)) === today()).length; if (g && p.length < 70) p += g === 1 ? " Une chose a glissé, rien d'irréparable." : ` ${cap(nb(g))} choses ont glissé, rien d'irréparable.`; }
  return p.trim() || localPoint();
}
/* ---------- le dessin ---------- */
const FIL_W = 360, FIL_X0 = 14, FIL_X1 = 290, FIL_Y = 42;
const FIL_ETOILE = "M0,-6.5 C0.9,-1.4 1.4,-0.9 6.5,0 C1.4,0.9 0.9,1.4 0,6.5 C-0.9,1.4 -1.4,0.9 -6.5,0 C-1.4,-0.9 -0.9,-1.4 0,-6.5Z";
function filX(D, t){ return FIL_X0 + (FIL_X1 - FIL_X0) * Math.min(1, Math.max(0, (t - D.t0) / (D.t1 - D.t0))); }
function filPeint(){
  const el = $("fil"); if (!el) return;
  document.body.classList.toggle("filOn", filOn());
  if (!filOn()) { el.hidden = true; return; }
  const day = filJour(), D = filDonnees(day), n = Date.now(), h = nowHM(), X = t => filX(D, t).toFixed(1);
  const xn = D.estAuj ? filX(D, n) : null;
  const pts = [];
  const vus = new Set();
  for (const i of D.timed) {
    const t = filMs(day, i.time), x = X(t), passe = D.estAuj && i.time < h, r = filRigide(i);
    const cls = ["fP", r ? "rig" : "", i.pilier ? "pil" : "", passe && !r ? "ret" : "", +i.u === 3 ? "urg" : ""].filter(Boolean).join(" ");
    let g = "";
    if (i.glisse && D.estAuj && n - i.glisse.t < 30 * 60e3 && i.glisse.avant) g = `<line class="fTrace" x1="${X(filMs(day, i.glisse.avant))}" y1="${FIL_Y}" x2="${x}" y2="${FIL_Y}"/>`;
    const neuf = i.glisse && n - i.glisse.t < 4000 && !FIL.vu[i.id + i.time];
    if (neuf) FIL.vu[i.id + i.time] = 1;
    const dx = neuf && i.glisse.avant ? (filX(D, filMs(day, i.glisse.avant)) - filX(D, t)).toFixed(1) : 0;
    const forme = i.pilier ? `<rect x="-4.2" y="-4.2" width="8.4" height="8.4" rx="1.4" transform="rotate(45)"/>` : r ? `<circle r="6.5" class="an"/><circle r="2.4"/>` : `<circle r="4.3"/>`;
    pts.push(`${g}<g class="${cls}${neuf ? " glisse" : ""}" data-id="${esc(i.id)}" transform="translate(${x},${FIL_Y})" style="--dx:${dx}px"><g class="gi">${+i.u === 3 ? `<circle r="10" class="halo"/>` : ""}${forme}</g><circle r="13" class="hit"/></g>`);
    vus.add(i.id);
  }
  for (const i of D.libres) pts.push(`<g class="fP lib" data-id="${esc(i.id)}" transform="translate(${X(BM.prevu[i.id])},${FIL_Y})"><circle r="4.3"/><circle r="13" class="hit"/></g>`);
  for (const i of D.faits) { const x = X(Math.min(i.doneAt, D.t1)); pts.push(`<g class="fP fait${i.pilier ? " pil" : ""}" data-id="${esc(i.id)}" transform="translate(${x},${FIL_Y})"><path d="${FIL_ETOILE}"/><circle r="11" class="hit"/></g>`); }
  const blocs = D.busy.map(b => `<rect class="fBusy" x="${X(b.s)}" y="${FIL_Y - 5}" width="${Math.max(3, filX(D, b.e) - filX(D, b.s)).toFixed(1)}" height="10" rx="5"/>`).join("")
    + D.imp.map(b => { const w = Math.max(3, filX(D, b.e) - filX(D, b.s)); return `<rect class="fImp" x="${X(b.s)}" y="${FIL_Y - 6}" width="${w.toFixed(1)}" height="12" rx="6"/>${w > 46 ? `<text class="fImpT" x="${(filX(D, b.s) + w / 2).toFixed(1)}" y="${FIL_Y - 11}">${esc(b.t)}</text>` : ""}`; }).join("");
  // le prochain : une étiquette au-dessus, et rien d'autre
  const proch = [...D.timed.filter(i => !D.estAuj || i.time >= h).map(i => ({ i, t: filMs(day, i.time) })), ...D.libres.map(i => ({ i, t: BM.prevu[i.id] }))].sort((a, b) => a.t - b.t)[0];
  const etiq = proch ? (() => { const x = Math.min(FIL_X1 - 40, Math.max(FIL_X0 + 40, filX(D, proch.t))); return `<text class="fProch" x="${x.toFixed(1)}" y="${FIL_Y - 17}">${esc(filCourt(proch.i.title).slice(0, 24))} · ${filHFr(filHM(proch.t))}</text>`; })() : "";
  // les heures : début, fin, et maintenant
  const hx = [`<text class="fH" x="${FIL_X0}" y="${FIL_Y + 27}" text-anchor="start">${D.h0} h</text>`, `<text class="fH" x="${FIL_X1}" y="${FIL_Y + 27}" text-anchor="end">${D.h1 === 24 ? "minuit" : D.h1 + " h"}</text>`];
  if (xn != null) { if (xn - FIL_X0 < 34) hx[0] = ""; if (FIL_X1 - xn < 34) hx[1] = ""; }
  // les perles : ce qui reste à caser (orange : d'avant aujourd'hui)
  const perles = [...D.retard.map(() => "ret"), ...D.flott.map(i => i.pilier ? "pil" : "")];
  const nP = perles.length, perleSvg = nP ? perles.slice(0, 3).map((c, k) => `<circle class="fPerle ${c}" cx="${306 + k * 10}" cy="${FIL_Y}" r="3.6"/>`).join("") + `<text class="fPerleT" x="${306}" y="${FIL_Y + 18}">${nP > 3 ? "+" + nP : nP} à caser</text><rect class="hit" x="296" y="${FIL_Y - 16}" width="64" height="40" data-perles="1"/>` : "";
  const curseur = xn != null ? `<g class="fNow" id="filNow"><rect class="fNowHit" x="${(xn - 18).toFixed(1)}" y="${FIL_Y - 30}" width="36" height="62"/><line x1="${xn.toFixed(1)}" y1="${FIL_Y - 13}" x2="${xn.toFixed(1)}" y2="${FIL_Y + 13}"/><circle class="pouls" cx="${xn.toFixed(1)}" cy="${FIL_Y - 13}" r="2.6"/><text class="fH now" x="${xn.toFixed(1)}" y="${FIL_Y + 27}">${filHFr(h)}</text></g>` : `<text class="fH now" x="${FIL_X0}" y="${FIL_Y - 17}" text-anchor="start">demain</text>`;
  el.hidden = false;
  el.innerHTML = `<svg class="filSvg" viewBox="0 0 ${FIL_W} 78" role="img" aria-label="Le fil de la journée">
    <defs><linearGradient id="filFutur" x1="0" x2="1"><stop offset="0" stop-color="rgb(var(--glow))" stop-opacity=".75"/><stop offset="1" stop-color="rgb(var(--glow))" stop-opacity=".22"/></linearGradient></defs>
    ${xn != null ? `<line class="fL passe" x1="${FIL_X0}" y1="${FIL_Y}" x2="${xn.toFixed(1)}" y2="${FIL_Y}"/>` : ""}
    <line class="fL futur" x1="${(xn != null ? xn : FIL_X0).toFixed(1)}" y1="${FIL_Y}" x2="${FIL_X1}" y2="${FIL_Y}" stroke="url(#filFutur)"/>
    ${blocs}${pts.join("")}${etiq}${hx.join("")}${perleSvg}${curseur}
    <g id="filFant" class="fFant" hidden><rect class="fImp" x="0" y="${FIL_Y - 6}" width="0" height="12" rx="6"/><line x1="0" y1="${FIL_Y - 15}" x2="0" y2="${FIL_Y + 15}"/><text class="fFantT" x="0" y="${FIL_Y - 19}"></text></g>
  </svg><div class="filPop" id="filPop" hidden></div>`;
  filBranche(D);
}
function filBranche(D){
  const el = $("fil"), svg = el.querySelector("svg"); if (!svg) return;
  const versX = ev => { const p = svg.createSVGPoint(); p.x = ev.clientX; p.y = ev.clientY; const m = svg.getScreenCTM(); return m ? p.matrixTransform(m.inverse()).x : 0; };
  svg.onclick = ev => {
    if (Date.now() - (FIL.tire || 0) < 400) return;
    if (ev.target.closest("[data-perles]")) { filCaser(); return; }
    const g = ev.target.closest(".fP"); if (!g) { filPop(null); return; }
    const it = S.items.find(i => i.id === g.dataset.id); if (it) filPop(it);
  };
  const now = $("filNow"); if (!now || !D.estAuj) return;
  const hit = now.querySelector(".fNowHit"), fant = $("filFant");
  let x0 = null, fin = 0;
  hit.addEventListener("pointerdown", ev => { x0 = versX(ev); fin = 0; try { hit.setPointerCapture(ev.pointerId); } catch (e) {} ev.preventDefault(); });
  hit.addEventListener("pointermove", ev => {
    if (x0 == null) return;
    const x = Math.max(filX(D, Date.now()), Math.min(FIL_X1, versX(ev)));
    const t = D.t0 + (x - FIL_X0) / (FIL_X1 - FIL_X0) * (D.t1 - D.t0), q = Math.round((t - Date.now()) / 900e3) * 900e3;
    if (q < 900e3) { fant.setAttribute("hidden", ""); fin = 0; return; }
    fin = Date.now() + q; const xf = filX(D, fin), xn = filX(D, Date.now());
    fant.removeAttribute("hidden");
    fant.querySelector("rect").setAttribute("x", xn.toFixed(1)); fant.querySelector("rect").setAttribute("width", Math.max(2, xf - xn).toFixed(1));
    const l = fant.querySelector("line"); l.setAttribute("x1", xf.toFixed(1)); l.setAttribute("x2", xf.toFixed(1));
    const tx = fant.querySelector("text"); tx.setAttribute("x", Math.min(FIL_X1 - 30, xf).toFixed(1)); tx.textContent = `pris jusqu'à ${filHFr(filHM(fin))}`;
  });
  const lache = () => {
    if (x0 == null) return; x0 = null; FIL.tire = Date.now();
    if (!fin) { fant.setAttribute("hidden", ""); return; }
    const r = filImprevu(fin, "imprévu"); vib(12); render();
    toast(filImprevuDit(r, fin), "annuler", filAnnule, 7000);
  };
  hit.addEventListener("pointerup", lache); hit.addEventListener("pointercancel", () => { x0 = null; fant.setAttribute("hidden", ""); });
}
/* une chose touchée sur le fil : une petite carte, pas une fiche */
function filPop(it){
  const p = $("filPop"); if (!p) return;
  if (!it) { p.hidden = true; return; }
  const q = it.done ? "faite à " + filHFr(filHM(it.doneAt)) : it.time ? filHFr(it.time) + (it.glisse && it.glisse.de && it.glisse.de !== it.time ? ` · prévue à ${filHFr(it.glisse.de)}` : "") : it.moment === "libre" && BM.prevu[it.id] ? "vers " + filHFr(filHM(BM.prevu[it.id])) + " · au premier moment libre" : "";
  p.innerHTML = `<div class="fpT">${it.pilier ? "◆ " : ""}${esc(it.title)}</div><div class="small">${esc(q)}${filRigide(it) ? " · heure fixe" : ""}</div><div class="fpB">${it.done ? "" : `<button data-f="fait">c'est fait</button>`}<button data-f="ouvrir">ouvrir</button>${!it.done && it.glisse && it.glisse.de && it.glisse.de !== it.time ? `<button data-f="remettre">remettre à ${filHFr(it.glisse.de)}</button>` : ""}</div>`;
  p.hidden = false;
  p.onclick = e => {
    const b = e.target.closest("button[data-f]"); if (!b) return;
    if (b.dataset.f === "fait") { markDone(it); try { flashOk(); } catch (er) {} p.hidden = true; render(); }
    else if (b.dataset.f === "ouvrir") { p.hidden = true; openEdit(it); }
    else if (b.dataset.f === "remettre") { it.time = it.glisse.de; delete it.glisse; it.notified = false; it.fixe = true; save(); schedulePushSync(); p.hidden = true; render(); toast(`remis à ${filHFr(it.time)}, et je n'y touche plus`); }
  };
}
/* les perles : Nestor les pose au premier moment libre (et on peut toujours les reprendre) */
function filCaser(){
  const D = filDonnees(today()), L = [...D.retard, ...D.flott].filter(i => !i.time);
  if (!L.length) return;
  let sh = $("filSh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "filSh"; document.body.appendChild(sh); }
  sh.innerHTML = `<div class="lab" style="margin-top:0">À caser</div><p class="small" style="margin:4px 0 10px">Rien n'a d'heure ici. Je peux les poser dans tes prochains trous ; elles glisseront d'elles-mêmes si la journée bouge.</p>
    ${L.map(i => `<div class="promL" data-id="${esc(i.id)}"><div class="tx"><b>${i.pilier ? "◆ " : ""}${esc(i.title)}</b><span class="small">${i.due && i.due < today() ? "en retard" : i.moment === "maison" ? "en rentrant" : "sans heure"}</span></div><div class="promB"><button data-a="poser">poser</button></div></div>`).join("")}
    <div class="lnRepB" style="margin-top:14px"><button id="filTout">tout poser pour moi</button></div>`;
  const pose = it => { const st = S; it.moment = "libre"; delete it.time; if (!it.due || it.due < today()) it.due = today(); it.notified = false; };
  sh.onclick = e => { const b = e.target.closest("button[data-a=poser]"); if (!b) return; const it = S.items.find(i => i.id === b.closest("[data-id]").dataset.id); if (it) { pose(it); save(); schedulePushSync(); render(); b.textContent = "posée"; b.disabled = true; } };
  $("filTout").onclick = () => { L.forEach(pose); save(); schedulePushSync(); hide(); render(); setTimeout(() => { try { bmRappels(); render(); } catch (e) {} }, 300); toast(`${L.length === 1 ? "posée" : L.length + " posées"} au premier moment libre`); };
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  show("filSh");
}
/* les piliers : la parole envers soi-même, sur la semaine */
function filPiliers(){
  const t = today(), d = new Date(t + "T12:00"), lundi = jvAjoute(t, -((d.getDay() + 6) % 7));
  let tenus = 0, manques = 0;
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
    if (!i.pilier) continue;
    if (i.done && i.doneAt && ymd(new Date(i.doneAt)) >= lundi) tenus++;
    else if (!i.done && i.due && i.due < t && i.due >= jvAjoute(lundi, -7)) manques++;
  }
  return { t: tenus, n: tenus + manques };
}
function filFlash(titre, sous){
  let el = $("promFlash"); if (!el) { el = document.createElement("div"); el.id = "promFlash"; el.className = "promFlash"; document.body.appendChild(el); }
  el.innerHTML = `<span class="pfE">◆</span><span class="pfT"><b>${esc(titre)}</b><small>${esc(sous)}</small></span>`;
  el.classList.remove("on"); void el.offsetWidth; el.classList.add("on"); vib([8, 60, 8, 60, 26]);
  clearTimeout(el._t); el._t = setTimeout(() => el.classList.remove("on"), 3400);
}
/* la fiche : « heure fixe » et « pilier » à côté du bon moment */
function filChips(it){
  const m = $("eMmt"); if (!m || !it || isMemo(it) || isList(it)) return;
  if (!m.querySelector("[data-n]")) m.insertAdjacentHTML("beforeend", `<span class="eMmtSep"></span><button data-n="fixe">heure fixe</button><button data-n="pilier">◆ pilier</button>`);
  m.querySelectorAll("[data-n]").forEach(b => { b.classList.toggle("on", !!it[b.dataset.n] || (b.dataset.n === "fixe" && filRigide(it) && it.cat === "rdv")); });
  m.querySelectorAll("[data-m]").forEach(b => { b.hidden = it.cat === "rdv"; });
  m.hidden = false;
  if (!m._fil) { m._fil = true; m.addEventListener("click", e => { const b = e.target.closest("button[data-n]"); if (!b || !cur) return; e.stopPropagation(); const k = b.dataset.n; if (cur[k]) delete cur[k]; else cur[k] = true; save(); filChips(cur); try { render(); } catch (er) {} if (k === "pilier" && cur.pilier) toast("pilier : protégé, il ne disparaîtra jamais en silence"); }, true); }
}
var JV_FIL_TOOLS = [{ name: "imprevu", description: "Un imprévu le retient maintenant (SAV urgent, appel qui dure, client, panne, enfant malade…) : Nestor bloque ce temps sur le fil du jour et décale tout seul ce qui est souple ; les rendez-vous et l'heure fixe restent. Donne l'heure de fin si elle est dite, sinon la durée (estimation raisonnable : 60 min).",
  input_schema: { type: "object", properties: { minutes: { type: "integer", description: "durée en minutes" }, jusqu_a: { type: "string", description: "HH:MM s'il dit jusqu'à quelle heure" }, quoi: { type: "string", description: "court : « SAV Client Martin », « appel de Luc »" } } } }];
JV_LOCAL.imprevu = async x => {
  let fin = 0; const t = today();
  if (/^\d{1,2}:\d{2}$/.test(x.jusqu_a || "")) fin = filMs(t, x.jusqu_a.padStart(5, "0"));
  if (!fin) fin = Date.now() + Math.max(15, Math.min(600, +x.minutes || 60)) * 60e3;
  const r = filImprevu(fin, x.quoi || "imprévu"); setTimeout(() => { try { render(); } catch (e) {} }, 50);
  return { ok: filImprevuDit(r, fin), decale: r.bouges.map(b => `${b.it.title} → ${b.it.time}`), reste_fixe: r.restent.map(i => `${i.title} (${i.time})`) };
};
JV_ATTENTE.imprevu = "je réorganise ta journée…";
try { if (!JV_AGENTS.secretaire.outils.includes("imprevu")) JV_AGENTS.secretaire.outils.push("imprevu"); } catch (e) {}

/* ---------- les branchements ---------- */
{ const f = bmBusy; bmBusy = function(d){ const L = f.apply(this, arguments); try { if (d === today() && FIL.imp && FIL.imp.length) return L.concat(FIL.imp.map(b => ({ s: b.s, e: b.e, t: b.t }))).sort((a, b) => a.s - b.s); } catch (e) {} return L; }; }
{ const f = render; render = function(){
    try { if (FIL.j !== today()) { FIL.j = today(); FIL.imp = []; filSauve(); } } catch (e) {}
    try { const g = filGlisse(); if (g.length && !document.hidden) setTimeout(() => toast(g.length === 1 ? `« ${filCourt(g[0].it.title)} » glisse à ${filHFr(g[0].it.time)}` : `${g.length} choses glissent au prochain trou`, "annuler", () => { g.forEach(b => { const st = spaceState(b.sp), i = st.items.find(z => z.id === b.it.id); if (i) { i.time = b.de; i.fixe = true; delete i.glisse; if (b.sp === SPACE) save(); else putSpace(b.sp, st); } }); schedulePushSync(); render(); }, 6000), 600); } catch (e) {}
    const r = f.apply(this, arguments);
    try { filPeint(); } catch (e) {}
    return r;
  }; }
{ const f = paintPoint; paintPoint = function(){ if (filOn()) { try { const p = filPhrase(); if (p) { $("point").textContent = p; return; } } catch (e) {} } return f.apply(this, arguments); }; }
{ const f = scheduleBrief; scheduleBrief = function(){ if (filOn()) return; return f.apply(this, arguments); }; }
{ const f = markDone; markDone = function(it){
    const piliers0 = it && it.pilier ? filPiliers() : null;
    const r = f.apply(this, arguments);
    try {
      if (it && it.nextId) { for (const sp of ["pro", "perso"]) { const st = spaceState(sp), nx = st.items.find(i => i.id === it.nextId); if (nx) { if (nx.glisse) { nx.time = nx.glisse.de || nx.time; delete nx.glisse; } if (sp === SPACE) save(); else putSpace(sp, st); } } }
      if (it && it.pilier && piliers0) { const s = filPiliers(); setTimeout(() => filFlash("Pilier tenu" + (s.n ? ` · ${s.t} sur ${s.n} cette semaine` : ""), it.title), 350); }
    } catch (e) {}
    return r;
  }; }
{ const f = whenLabel; whenLabel = function(i){
    const s = f.apply(this, arguments);
    try {
      const m = [];
      if (i && i.pilier) m.push("◆ pilier");
      if (i && !i.done && i.glisse && i.glisse.de && i.glisse.de !== i.time) m.push(`glissée de ${filHFr(i.glisse.de)}`);
      if (m.length) return m.join(" · ") + (s ? " · " + s : "");
    } catch (e) {}
    return s;
  }; }
{ const f = aiNorm; aiNorm = function(obj){
    const r = f.apply(this, arguments);
    try { const src = ((obj && obj.items) || []).filter(it => it && it.title); (r.items || []).forEach((it, k) => { const s = src[k]; if (s && s.pilier) it.pilier = true; if (s && s.fixe && it.time) it.fixe = true; }); } catch (e) {}
    return r;
  }; }
{ const f = bmChips; bmChips = function(it){ const r = f.apply(this, arguments); try { filChips(it); } catch (e) {} return r; }; }
{ const f = promFeuille; promFeuille = function(){
    const r = f.apply(this, arguments);
    try { const s = filPiliers(), sc = $("promSh") && $("promSh").querySelector(".promSc"); if (sc && s.n) sc.insertAdjacentHTML("afterend", `<p class="small filPilS">◆ Parole envers toi-même : <b>${s.t} sur ${s.n}</b> piliers tenus cette semaine</p>`); } catch (e) {}
    return r;
  }; }
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { $("filChk").checked = filOn(); $("filElChk").checked = filElast(); } catch (e) {} return r; }; }
try {
  $("filChk").onchange = () => { CFG.filOn = $("filChk").checked; saveCfg(); render(); };
  $("filElChk").onchange = () => { CFG.filElast = $("filElChk").checked; saveCfg(); };
} catch (e) {}
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const D = filDonnees(filJour()), p = filPiliers(), g = S.items.filter(i => !i.done && i.glisse && i.due === today()).length;
      t += "\n" + ["", "LOT 77 · LE FIL",
        `fil : ${filOn() ? "actif" : "coupé (anciens compteurs)"} · élasticité ${filElast() ? "oui" : "non"} · jour ${D.day === today() ? "aujourd'hui" : "demain"} · ${D.h0} h → ${D.h1} h`,
        `points : ${D.timed.length} à heure, ${D.libres.length} posés, ${D.flott.length} à caser, ${D.retard.length} en retard, ${D.faits.length} faits · blocs agenda ${D.busy.length} · imprévus ${D.imp.length}`,
        `glissées aujourd'hui ${g} · piliers ${p.t}/${p.n} cette semaine`].join("\n");
    } catch (e) {}
    return t;
  }; }
setInterval(() => { try { if (!document.hidden && filOn()) { const g = filGlisse(); if (g.length) render(); else { filPeint(); if (!$("point").classList.contains("load")) paintPoint(); } } } catch (e) {} }, 60e3);
setTimeout(() => { try { if (filGlisse().length) render(); else { filPeint(); paintPoint(); } } catch (e) {} }, 400);   // le fil dès l'ouverture, sans tout redessiner

/* ======================================================================
   lot 78 · le fil vécu, le fil sur l'écran verrouillé, la route et « garé » (appli 0.9.21)
   - ce que le téléphone voit de la journée (un appel décroché, la route avec Android Auto) se dessine en gris sur le fil
     et compte comme occupé : ce qui est souple glisse après ;
   - en montant en voiture : les appels possibles ; en se garant : ce qui attendait ce moment (« en me garant ») ;
   - le fil sur l'écran verrouillé (Android 16 : segments, points, curseur ; avant : une barre), mis à jour par le téléphone.
   ====================================================================== */
var VECU = { l: [], enCours: {}, at: 0, sig: "" };
const filNV43 = () => NATIVE && (NV || 0) >= 43;
function filEcranOn(){ return CFG.filEcran !== false; }
function filRouteOn(){ return CFG.filRoute !== false; }
async function filVecuMaj(force){
  if (!filNV43()) return;
  if (!force && Date.now() - VECU.at < 60e3) return;
  VECU.at = Date.now();
  try {
    const r = await tn("vecu"); if (!r || !r.ok) return;
    const l = Array.isArray(r.l) ? r.l : [], ec = r.enCours || {}, sig = JSON.stringify([l.length, l.slice(-3), ec]);
    VECU.l = l; VECU.enCours = ec;
    if (sig !== VECU.sig) { VECU.sig = sig; render(); }
  } catch (e) {}
}
/* les blocs vécus d'aujourd'hui (et ce qui est en cours, jusqu'à maintenant) */
function filVecuJour(){
  const t = today(), n = Date.now(), L = [];
  for (const v of VECU.l || []) if (v && v.s && ymd(new Date(v.s)) === t) L.push({ k: v.k, s: v.s, e: v.e || v.s, t: v.t || "" });
  const ec = VECU.enCours || {};
  if (ec.appel && ymd(new Date(ec.appel)) === t) L.push({ k: "appel", s: ec.appel, e: n, t: ec.qui || "", vif: true });
  if (ec.route && ymd(new Date(ec.route)) === t) L.push({ k: "route", s: ec.route, e: n, t: "", vif: true });
  return L.sort((a, b) => a.s - b.s);
}
{ const f = filDonnees; filDonnees = function(day){ const D = f.apply(this, arguments); try { D.vecu = D.estAuj ? filVecuJour() : []; } catch (e) { D.vecu = []; } return D; }; }
{ const f = bmBusy; bmBusy = function(d){ const L = f.apply(this, arguments); try { if (d === today()) { const V = filVecuJour().map(v => ({ s: v.s, e: v.vif ? Math.max(v.e, Date.now() + 10 * 60e3) : v.e, t: v.k === "route" ? "la route" : "un appel" })); if (V.length) return L.concat(V).sort((a, b) => a.s - b.s); } } catch (e) {} return L; }; }
{ const f = filPeint; filPeint = function(){
    const r = f.apply(this, arguments);
    try {
      const svg = $("fil") && $("fil").querySelector(".filSvg"), lf = svg && svg.querySelector(".fL.futur"); if (!lf) return r;
      const D = filDonnees(filJour()); if (!D.vecu || !D.vecu.length) return r;
      const h = D.vecu.map(v => {
        const x0 = filX(D, v.s), w = Math.max(3, filX(D, v.e) - x0), lab = v.k === "route" ? "route" : (v.t ? "appel · " + String(v.t).split(" ")[0] : "appel");
        return `<rect class="fVecu ${v.k}${v.vif ? " vif" : ""}" x="${x0.toFixed(1)}" y="${FIL_Y - 4}" width="${w.toFixed(1)}" height="8" rx="4"/>${w > 40 ? `<text class="fVecuT" x="${(x0 + w / 2).toFixed(1)}" y="${FIL_Y + 15}">${esc(lab)}</text>` : ""}`;
      }).join("");
      lf.insertAdjacentHTML("afterend", h);
    } catch (e) {}
    return r;
  }; }
/* la phrase : au volant ou en ligne, Nestor le sait */
{ const f = filPhrase; filPhrase = function(){
    const p = f.apply(this, arguments);
    try {
      const ec = VECU.enCours || {}, n = Date.now();
      if (ec.route && filRouteOn()) { const ap = S.items.filter(i => !i.done && i.cat === "appel" && (!i.due || i.due <= today())).sort((a, b) => (+b.u - +a.u) || (a.created - b.created)); if (ap.length) return `Sur la route : ${ap.length === 1 ? "un appel possible" : NB_F[Math.min(ap.length, 10)] + " appels possibles"}, ${filCourt(ap[0].title)} pour commencer.`; return `Sur la route depuis ${Math.max(1, Math.round((n - ec.route) / 60e3))} min. ${p}`; }
      if (ec.appel) return `En ligne depuis ${Math.max(1, Math.round((n - ec.appel) / 60e3))} min ; le reste attendra. ${p}`.slice(0, 160);
    } catch (e) {}
    return p;
  }; }
/* « en me garant » : un moment de plus dans la fiche (appli 43) */
{ const f = bmPose; bmPose = function(it, m, o){
    if (m === "gare" && it) {
      const h = jvMaisonLieu();
      if (it.moment === "gare" && !(o && o.force)) delete it.moment;
      else { if (it.moment === "maison" && h && it.lieuId === h.id) delete it.lieuId; it.moment = "gare"; it.time = null; if (!it.due) it.due = today(); it.notified = false; }
      if ($("edit") && $("edit").classList.contains("show") && $("eTime") && it.moment) $("eTime").value = "";
      if (o && o.st) putSpace(o.sp, o.st); else save();
      schedulePushSync(); filMomentsPlanifie();
      return true;
    }
    return f.apply(this, arguments);
  }; }
{ const f = bmChips; bmChips = function(it){
    const r = f.apply(this, arguments);
    try {
      const m = $("eMmt"); if (!m || !filNV43() || !filRouteOn() || m.querySelector("[data-m=gare]")) return r;
      const ref = m.querySelector("[data-m=maison]"); if (!ref) return r;
      ref.insertAdjacentHTML("afterend", `<button data-m="gare" class="${it.moment === "gare" ? "on" : ""}"${it.cat === "rdv" ? " hidden" : ""}>en me garant</button>`);
    } catch (e) {}
    return r;
  }; }
{ const f = whenLabel; whenLabel = function(i){ const s = f.apply(this, arguments); try { if (i && !i.done && i.moment === "gare") return "✦ en te garant" + (s ? " · " + s : ""); } catch (e) {} return s; }; }
/* ce que le téléphone dira en montant en voiture, et en se garant */
var FILM = { sig: "", tm: null };
function filMomentsPlanifie(){ if (!filNV43() || FILM.tm) return; FILM.tm = setTimeout(() => { FILM.tm = null; filMomentsSync().catch(() => {}); }, 3000); }
async function filMomentsSync(){
  if (!filNV43()) return;
  const t = today(), tous = ["pro", "perso"].flatMap(sp => (spaceState(sp).items || []).filter(i => !i.done && !isMemo(i) && !isList(i)));
  const ap = tous.filter(i => i.cat === "appel" && (!i.due || i.due <= t)).sort((a, b) => (+b.u - +a.u) || ((a.time || "99").localeCompare(b.time || "99")));
  const ga = tous.filter(i => i.moment === "gare" && (!i.due || i.due <= t));
  const on = filRouteOn();
  const route = on && ap.length && !l1Susp() ? { calme: l1CalmeTxt(), t: ap.length === 1 ? "Sur la route, un appel possible" : `Sur la route, ${ap.length} appels possibles`, x: ap.slice(0, 3).map(i => i.title).join(" · ") + (ap.length > 3 ? ` · +${ap.length - 3}` : ""), u: "./" } : { t: "", x: "" };
  const gare = on && ga.length ? { t: "Garé", x: ga.slice(0, 4).map(i => i.title).join(" · "), u: ga.length === 1 ? `./?task=${ga[0].id}&sp=${(spaceState("pro").items || []).includes(ga[0]) ? "pro" : "perso"}` : "./" } : { t: "", x: "" };
  const debrief = { on: CFG.debrief !== false, susp: !!l1Susp(), calme: l1CalmeTxt() };   // lot 2 : « Débrief ? » après un appel
  const sig = JSON.stringify([route, gare, debrief]); if (sig === FILM.sig) return;
  const r = await tn("filMoments", { route: JSON.stringify(route), gare: JSON.stringify(gare), debrief: JSON.stringify(debrief) });
  if (r && r.ok) FILM.sig = sig;
}
/* le fil sur l'écran verrouillé : la page prépare le dessin, le téléphone avance le curseur */
var FILE = { sig: "", tm: null };
function filEcranPlanifie(){ if (!filNV43() || FILE.tm) return; FILE.tm = setTimeout(() => { FILE.tm = null; filEcranSync().catch(() => {}); }, 4000); }
function filEcranDessin(){
  const day = today(), D = filDonnees(day), t0 = D.t0, t1 = D.t1, min = t => Math.round((t - t0) / 60e3), tot = min(t1);
  const blocs = [...D.busy.map(b => ({ s: b.s, e: b.e, c: "#5b7cfa" })), ...D.imp.map(b => ({ s: b.s, e: b.e, c: "#8a8f9c" })), ...(D.vecu || []).map(v => ({ s: v.s, e: v.e, c: "#8a8f9c" }))]
    .map(b => ({ s: Math.max(0, min(b.s)), e: Math.min(tot, min(b.e)), c: b.c })).filter(b => b.e > b.s).sort((a, b) => a.s - b.s);
  const seg = []; let p = 0;
  for (const b of blocs) { if (b.s > p) { seg.push({ d: b.s - p, c: "#3a4466" }); p = b.s; } if (b.e > p) { seg.push({ d: b.e - p, c: b.c }); p = b.e; } }
  if (p < tot) seg.push({ d: tot - p, c: "#3a4466" });
  const h = nowHM(), pts = [];
  for (const i of D.timed) pts.push({ p: min(filMs(day, i.time)), c: i.pilier ? "#e0b24d" : filRigide(i) ? "#8ea2ff" : i.time < h ? "#e8955a" : "#c9d2e6" });
  for (const i of D.libres) pts.push({ p: min(BM.prevu[i.id]), c: "#8ea2ff" });
  for (const i of D.faits) pts.push({ p: min(Math.min(i.doneAt, t1)), c: "#e0b24d" });
  const proch = D.timed.find(i => i.time >= h);
  return { on: filEcranOn() && filOn(), t0, t1, titre: proch ? `Ensuite : ${filCourt(proch.i ? proch.i.title : proch.title)} · ${filHFr(proch.time)}` : "Le fil du jour", texte: filPhrase(), seg, pts: pts.filter(x => x.p >= 0 && x.p <= tot).slice(0, 24) };
}
async function filEcranSync(){
  if (!filNV43()) return;
  const o = filEcranDessin(), sig = JSON.stringify(o);
  if (sig === FILE.sig) return;
  const r = await tn("filEcran", { json: sig });
  if (r && r.ok) FILE.sig = sig;
}
{ const f = render; render = function(){
    const r = f.apply(this, arguments);
    try { if (filNV43()) { filVecuMaj().catch(() => {}); filEcranPlanifie(); filMomentsPlanifie(); } } catch (e) {}
    return r;
  }; }
try { if (NATIVE && TN && TN.addListener) TN.addListener("vecu", () => setTimeout(() => { filVecuMaj(true).catch(() => {}); }, 400)); } catch (e) {}
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { $("filEcChk").checked = filEcranOn(); $("filRoChk").checked = filRouteOn(); $("filNatSt").textContent = NATIVE && (NV || 0) < 43 ? "L'écran verrouillé, les appels et la route demandent l'appli 0.9.21." : ""; } catch (e) {} return r; }; }
try {
  $("filEcChk").onchange = () => { CFG.filEcran = $("filEcChk").checked; saveCfg(); FILE.sig = ""; filEcranPlanifie(); };
  $("filRoChk").onchange = () => { CFG.filRoute = $("filRoChk").checked; saveCfg(); FILM.sig = ""; filMomentsPlanifie(); };
} catch (e) {}
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const V = filVecuJour(), ec = VECU.enCours || {};
      t += "\n" + ["", "LOT 78 · LE FIL VÉCU",
        `appli ${NV || "?"}${(NV || 0) < 43 ? " (il faut la 43)" : ""} · vécu aujourd'hui : ${V.filter(v => v.k === "appel").length} appel(s), ${V.filter(v => v.k === "route").length} route(s)${ec.route ? " · en route" : ""}${ec.appel ? " · en ligne" : ""}`,
        `écran verrouillé ${filEcranOn() ? "oui" : "non"}${FILE.sig ? " (envoyé)" : ""} · route et garé ${filRouteOn() ? "oui" : "non"}${FILM.sig ? " (préparés)" : ""}`].join("\n");
    } catch (e) {}
    return t;
  }; }

/* ======================================================================
   lot 79 · le double fil du soir et les marges apprises
   - à partir de 18 h, le prévu apparaît en filigrane au-dessus du vécu : un point creux à l'heure prévue,
     relié à l'étoile (faite) ou au point (encore à faire) ; l'écart raconte la journée
   - le soir, la phrase raconte : « Deux imprévus, une heure de dérive ; l'essentiel tenu. »
   - chaque journée laisse sa trace (imprévus, dérive, tenues) ; Nestor apprend les heures bousculées de chaque jour
     de la semaine et y laisse de la marge quand il pose « dès que j'ai un moment »
   ====================================================================== */
var FILH = Object.assign({ j: {}, m: {} }, LS.get("copilote_fil_hist", {}) || {});
function filHistSauve(){
  const k = Object.keys(FILH.j).sort(); while (k.length > 70) delete FILH.j[k.shift()];
  LS.set("copilote_fil_hist", FILH);
}
/* le bilan du jour (recalculé tant que le jour dure) */
function filBilan(day){
  const D = filDonnees(day), t = today();
  const tous = ["pro", "perso"].flatMap(sp => spaceState(sp).items || []);
  const prevus = tous.filter(i => !isMemo(i) && !isList(i) && ((i.due === day && (i.time || (i.glisse && i.glisse.de))) || (i.done && i.doneAt && ymd(new Date(i.doneAt)) === day && (i.time || (i.glisse && i.glisse.de)))));
  const faits = prevus.filter(i => i.done && i.doneAt && ymd(new Date(i.doneAt)) === day);
  let derive = 0;
  for (const i of faits) { const p = filMs(day, (i.glisse && i.glisse.de) || i.time); if (i.doneAt > p) derive += Math.min(240, (i.doneAt - p) / 60e3); }
  const imp = [...(D.imp || []).map(b => ({ s: b.s, e: b.e })), ...((D.vecu || []).filter(v => v.k === "appel" && v.e - v.s >= 10 * 60e3))];
  const glisses = tous.filter(i => i.glisse && i.glisse.t && ymd(new Date(i.glisse.t)) === day).length;
  const piliers = tous.filter(i => i.pilier && i.done && i.doneAt && ymd(new Date(i.doneAt)) === day).length;
  const pilMiss = tous.filter(i => i.pilier && !i.done && i.due === day).length;
  return { d: day, prevus: prevus.length, faits: faits.length, derive: Math.round(derive), imp: imp.length, glisses, piliers, pilMiss,
    h: imp.map(b => new Date(b.s).getHours()), wd: new Date(day + "T12:00").getDay(), ess: faits.length >= Math.ceil(prevus.length * 0.7) && !pilMiss };
}
/* une journée finie s'apprend une fois : les heures où l'imprévu frappe, par jour de la semaine */
function filApprend(){
  const t = today(); let ch = false;
  for (const [d, b] of Object.entries(FILH.j)) {
    if (d >= t || b.appris) continue;
    const wd = String(b.wd), m = FILH.m[wd] || (FILH.m[wd] = { n: 0, h: {} });
    m.n++; (b.h || []).forEach(h => { m.h[h] = (m.h[h] || 0) + 1; });
    b.appris = true; ch = true;
  }
  if (ch) filHistSauve();
}
/* le risque qu'une heure donnée soit bousculée (au moins trois semaines d'observation pour ce jour) */
function filRisque(t){
  const d = new Date(t), m = FILH.m[String(d.getDay())];
  if (!m || m.n < 3) return 0;
  return Math.min(1, (m.h[d.getHours()] || 0) / m.n);
}
function filMarges(){
  const auj = new Date().getDay(), m = FILH.m[String(auj)];
  if (!m || m.n < 3) return [];
  return Object.entries(m.h).filter(([h, k]) => k / m.n >= 0.5).map(([h]) => +h).sort((a, b) => a - b);
}
const FIL_JOURS = ["dimanches", "lundis", "mardis", "mercredis", "jeudis", "vendredis", "samedis"];
/* « dès que j'ai un moment » évite les heures souvent bousculées */
{ const f = bmLibre; bmLibre = function(from, min){
    let at = f.apply(this, arguments);
    try { const m = (min || 25) * 60e3 - 1; for (let k = 0; at && k < 4 && (filRisque(at) >= 0.5 || filRisque(at + m) >= 0.5); k++) { const d = new Date(filRisque(at) >= 0.5 ? at : at + m); d.setMinutes(0, 0, 0); at = f.call(this, d.getTime() + 3600e3, min); } } catch (e) {}
    return at;
  }; }
/* le soir : la phrase raconte la journée */
function filRecit(B){
  const nb = k => k <= 10 ? NB_F[k] : String(k), nbM = k => k === 1 ? "un" : nb(k), cap = s => s.charAt(0).toUpperCase() + s.slice(1);
  const parts = [];
  if (B.imp) parts.push(`${nbM(B.imp)} imprévu${B.imp > 1 ? "s" : ""}`);
  if (B.faits && B.derive / B.faits >= 45) parts.push("une journée bousculée");
  else if (B.glisses) parts.push(`${nbM(B.glisses)} glissement${B.glisses > 1 ? "s" : ""}`);
  const fin = B.ess ? (parts.length ? "l'essentiel tenu" : "une journée tenue de bout en bout") : B.faits ? `${nb(B.faits)} sur ${nb(B.prevus)} de faites` : "une journée qui a eu ses raisons";
  return cap((parts.length ? parts.join(", ") + " ; " : "") + fin) + (B.piliers ? ". Pilier tenu." : ".");
}
{ const f = filPhrase; filPhrase = function(){
    const p = f.apply(this, arguments);
    try {
      const h = nowHM(), day = filJour();
      if (day === today() && h >= "19:30") { const B = filBilan(today()); if (B.prevus >= 2) return filRecit(B) + (p && !/^Tout est réglé|Journée dégagée/.test(p) ? " " + p : ""); }
      if (day === today() && h < "11:00") { const M = filMarges().filter(x => x >= new Date().getHours()); if (M.length && p.length < 90) return `${p} Les ${FIL_JOURS[new Date().getDay()]} vers ${M[0]} h sont souvent bousculés : j'y laisse de la marge.`; }
    } catch (e) {}
    return p;
  }; }
/* le double fil : à partir de 18 h, le prévu en filigrane au-dessus du vécu */
{ const f = filPeint; filPeint = function(){
    const r = f.apply(this, arguments);
    try {
      const day = filJour(), h = nowHM(); if (day !== today() || h < "18:00") return r;
      const svg = $("fil") && $("fil").querySelector(".filSvg"), lf = svg && svg.querySelector(".fL.futur"); if (!lf) return r;
      const D = filDonnees(day), Y2 = FIL_Y - 24, L = [];
      const tous = S.items.filter(i => !isMemo(i) && !isList(i) && (i.glisse && i.glisse.de || i.time) && ((i.due === day && !i.done) || (i.done && i.doneAt && ymd(new Date(i.doneAt)) === day)));
      for (const i of tous) {
        const prev = (i.glisse && i.glisse.de) || i.time; if (!prev) continue;
        const xp = filX(D, filMs(day, prev)), xr = i.done ? filX(D, Math.min(i.doneAt, D.t1)) : filX(D, filMs(day, i.time || prev));
        L.push(`<line class="fDoubleL${i.done ? " or" : ""}" x1="${xp.toFixed(1)}" y1="${Y2}" x2="${xr.toFixed(1)}" y2="${FIL_Y - 6}"/><circle class="fDoubleP${i.done ? " or" : ""}" cx="${xp.toFixed(1)}" cy="${Y2}" r="2.6"/>`);
      }
      if (!L.length) return r;
      svg.querySelector(".fProch") && svg.querySelector(".fProch").remove();
      lf.insertAdjacentHTML("afterend", `<g class="fDouble"><line class="fDoubleBase" x1="${FIL_X0}" y1="${Y2}" x2="${FIL_X1}" y2="${Y2}"/><text class="fDoubleT" x="${FIL_X0}" y="${Y2 - 6}">prévu</text>${L.join("")}</g>`);
    } catch (e) {}
    return r;
  }; }
{ const f = render; render = function(){
    const r = f.apply(this, arguments);
    try { const t = today(); const B = filBilan(t); const old = FILH.j[t]; if (!old || JSON.stringify(Object.assign({}, B, { appris: old.appris })) !== JSON.stringify(old)) { FILH.j[t] = Object.assign(B, old && old.appris ? { appris: true } : {}); filHistSauve(); } filApprend(); } catch (e) {}
    return r;
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const B = filBilan(today()), j = Object.keys(FILH.j).length, M = filMarges();
      t += "\n" + ["", "LOT 79 · LE DOUBLE FIL ET LES MARGES",
        `aujourd'hui : ${B.faits}/${B.prevus} faites · dérive ${B.derive} min · ${B.imp} imprévu(s) · ${B.glisses} glissement(s) · piliers ${B.piliers}${B.pilMiss ? " (" + B.pilMiss + " en attente)" : ""}`,
        `${j} journée(s) gardée(s) · jours appris : ${Object.entries(FILH.m).map(([wd, m]) => FIL_JOURS[+wd].slice(0, 3) + " " + m.n).join(", ") || "aucun"} · marges aujourd'hui : ${M.length ? M.map(x => x + " h").join(", ") : "aucune"}`].join("\n");
    } catch (e) {}
    return t;
  }; }


/* ======================================================================
   lot 76 · notre méthode : la parole, le bon moment, la fiche flash, la constellation des proches
   1. la parole : ce qu'il promet (« je t'envoie le devis lundi ») et ce qu'on lui promet, relevés par le lecteur dans
      ce qu'il envoie et ce qu'il reçoit. Ses promesses deviennent des tâches ; celles des autres reviennent au bon
      moment si rien ne vient. Elles se ferment seules quand le fil montre qu'elles sont tenues. « Parole tenue : 8 sur 8. »
   2. le bon moment, pas la bonne heure : « dès que j'ai un moment » (le premier créneau libre de l'agenda),
      « en rentrant » (la maison) ; pendant une réunion ou au golf, les rappels attendent la fin ; après une nuit
      courte, rien ne sonne le soir.
   3. la fiche flash : quand quelqu'un écrit ou appelle, une ligne sur ce qui est en cours avec lui (appli 0.9.20).
   4. la constellation des proches : une étoile par proche, qui brille quand on se parle et pâlit quand le lien s'endort.
   ====================================================================== */

/* ---------- 1. la parole ---------- */
var PROM = Object.assign({ L: [] }, LS.get("copilote_paroles", {}) || {});
PROM.bravo = []; PROM.neuves = [];
function promOn(){ return CFG.promOn !== false; }
function promSauve(){
  const n = Date.now();
  PROM.L = PROM.L.filter(p => p.etat === "ouverte" || n - (p.fin || p.cree || 0) < 60 * 864e5).slice(-150);
  LS.set("copilote_paroles", { L: PROM.L });
}
const promOuv = () => PROM.L.filter(p => p.etat === "ouverte");
const promId = id => PROM.L.find(p => p.id === id) || null;
const PROM_RX = /\b(?:je\s+(?:te\s+|vous\s+|lui\s+|leur\s+|t['’]\s*|l['’]\s*|m['’]en\s+)?(?:envoie|enverrai|rappelle|rappellerai|appelle|appellerai|passe|passerai|dis|dirai|redis|regarde|regarderai|fais|ferai|occupe|transmets|transmettrai|confirme|confirmerai|rends|rendrai|ram[eè]ne|ram[eè]nerai|apporte|apporterai|r[ée]ponds|r[ée]pondrai|reviens|reviendrai|pr[ée]pare|pr[ée]parerai|vais)\b|j['’](?:envoie|enverrai|appelle|appellerai|apporte|apporterai|ach[eè]te|ach[eè]terai)\b|promis|sans faute|d['’]ici\s+(?:ce soir|demain|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|la fin))/i;
/* ce qu'il vient d'envoyer mérite une lecture : une promesse possible, ou une promesse déjà en cours dans ce fil */
function promAEcouter(c){ return promOn() && !!c && (PROM_RX.test(String((c.der && c.der.x) || "")) || promOuv().some(p => p.conv === c.id)); }
function promEch(p){ if (!p || !p.date) return 0; const t = new Date(`${p.date}T${p.heure || (p.sens === "lui" ? "20:00" : "18:00")}:00`).getTime(); return isNaN(t) ? 0 : t; }
/* en retard : la sienne passé l'heure ; celle des autres 2 h après l'heure dite, le lendemain matin pour un jour, 4 jours sans date */
function promRetard(p){
  if (!p || p.etat !== "ouverte") return false;
  const e = promEch(p), n = Date.now();
  if (p.sens === "lui") return !!e && n > e;
  return e ? n > e + (p.heure ? 2 : 14) * 3600e3 : n > (p.cree || n) + 4 * 864e5;
}
const promH = h => { const [a, b] = String(h || "").split(":"); return `${+a} h${b && b !== "00" ? " " + b : ""}`; };
function promQuand(p){
  if (!p || !p.date) return "";
  const k = jvEcart(today(), p.date);
  const j = k === 0 ? "aujourd'hui" : k === 1 ? "demain" : k === -1 ? "hier" : k > 1 && k < 7 ? JV_JOURS[new Date(p.date + "T12:00").getDay()] : jvJourTxt(p.date);
  return j + (p.heure ? " " + promH(p.heure) : "");
}
function promSimil(a, b){
  const A = new Set(lecN(a).split(" ").filter(w => w.length > 3)), B = lecN(b).split(" ").filter(w => w.length > 3);
  if (!A.size || !B.length) return lecN(a) === lecN(b);
  return B.filter(w => A.has(w)).length / Math.min(A.size, B.length) >= 0.6;
}
function promDe(p){
  if (!p || !p.it) return null;
  for (const sp of [p.sp || SPACE, p.sp === "pro" ? "perso" : "pro"]) { const st = spaceState(sp), it = (st.items || []).find(i => i.id === p.it); if (it) return { it, sp, st }; }
  return null;
}
/* sa promesse devient une tâche (sans date : au premier moment libre) */
function promTache(p, c, sp){
  const st = spaceState(sp), titre = p.quoi.charAt(0).toUpperCase() + p.quoi.slice(1);
  const deja = st.items.find(i => !i.done && !i.prom && (lecN(i.title) === lecN(titre) || (c.id && i.conv === c.id && i.cat !== "message" && promSimil(i.title, titre))));
  if (deja) { deja.prom = p.id; putSpace(sp, st); return deja; }
  const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "lecteur", raw: p.x || "", title: titre,
    cat: /^(r?appeler|t[ée]l[ée]phoner)\b/i.test(titre) ? "appel" : "tache", ch: "", u: 2, due: p.date || today(), time: p.date ? p.heure : null,
    note: `promis à ${p.qui}${c.app ? " · " + c.app : ""}`, orig: null, conv: c.id || "", convNom: c.nom || p.qui, convG: !!c.g, convApp: c.app || "", prom: p.id };
  if (!p.date) it.moment = "libre";
  st.items.unshift(it); putSpace(sp, st); if (typeof LEC !== "undefined") LEC.change = true;
  try { if (it.time) { if (sp === SPACE) calSync(it); else if (typeof gSync === "function") gSync(it); } } catch (e) {}
  return it;
}
function promAjoute(c, x, sp){
  const sens = x && (x.sens === "lui" || x.sens === "eux") ? x.sens : "";
  const quoi = String((x && x.quoi) || "").replace(/\s+/g, " ").trim().replace(/[.;,]+$/, "").slice(0, 120);
  if (!sens || quoi.length < 3 || (x.sur != null && (+x.sur || 0) < 0.7)) return null;
  const qui = String((c.g && x.qui) || c.nom || x.qui || "").trim().slice(0, 60); if (!qui) return null;
  if (PROM.L.some(p => p.sens === sens && ((c.id && p.conv === c.id) || lecN(p.qui) === lecN(qui)) && (p.etat === "ouverte" || Date.now() - (p.fin || 0) < 2 * 864e5) && promSimil(p.quoi, quoi))) return null;
  const d = /^\d{4}-\d\d-\d\d$/.test(x.date || "") ? x.date : null, h = d && /^\d\d:\d\d$/.test(x.heure || "") ? x.heure : null;
  const p = { id: "p" + uid().replace(/[^A-Za-z0-9]/g, "").slice(0, 12), sens, quoi, qui, conv: c.id || "", app: c.app || "", g: !!c.g, date: d, heure: h,
    cree: Date.now(), etat: "ouverte", sp: sp === "pro" ? "pro" : "perso", x: String((c.der && c.der.x) || "").slice(0, 160) };
  if (sens === "lui") { const it = promTache(p, c, p.sp); if (it) p.it = it.id; }
  PROM.L.push(p); promSauve();
  if (typeof LEC !== "undefined") LEC.change = true;
  return p;
}
function promTenue(p, par){
  if (!p || p.etat !== "ouverte") return;
  p.etat = "tenue"; p.fin = Date.now(); p.par = par || "";
  if (p.sens === "lui") {
    if (par !== "tache") {
      const t = promDe(p);
      if (t && !t.it.done) { t.it.done = true; t.it.doneAt = Date.now(); t.it.doneBy = "lecteur"; t.it.doneWhy = "parole tenue"; putSpace(t.sp, t.st); try { if (typeof gSync === "function") gSync(t.it); } catch (e) {} }
    }
    PROM.bravo.push(p);
  }
  if (typeof LEC !== "undefined") LEC.change = true;
  promSauve();
}
function promRetireTache(p){
  const t = promDe(p); if (!t || t.it.done) return;
  const i = t.st.items.indexOf(t.it); if (i >= 0) { t.st.items.splice(i, 1); putSpace(t.sp, t.st); try { calDel(t.it); } catch (e) {} }
}
/* la tâche liée dit où en est sa promesse : faite → tenue, supprimée → retirée (sans compter) */
function promMaj(){
  let ch = false; const n = Date.now();
  for (const p of promOuv()) {
    if (p.relA && n > p.relA) { p.relN = (p.relN || 0) + 1; p.relApres = p.relA + 864e5; p.relA = 0; ch = true; }
    if (p.sens !== "lui" || !p.it) continue;
    const t = promDe(p);
    if (!t) { p.etat = "retiree"; p.fin = n; ch = true; }
    else if (t.it.done) { p.etat = "tenue"; p.fin = t.it.doneAt || n; p.par = "tache"; ch = true; if (n - p.fin < 10 * 60e3) PROM.bravo.push(p); }
  }
  if (ch) promSauve();
  return ch;
}
function promScore(){
  const m = today().slice(0, 7), L = PROM.L.filter(p => p.sens === "lui"), mois = p => !!p.fin && ymd(new Date(p.fin)).slice(0, 7) === m;
  const t = L.filter(p => p.etat === "tenue" && mois(p)).length, l = L.filter(p => p.etat === "lachee" && mois(p)).length;
  const r = L.filter(p => p.etat === "ouverte" && promRetard(p) && Date.now() - promEch(p) > 864e5).length;
  return { t, n: t + l + r };
}
/* parole tenue : un éclat doré en haut de l'écran, sans voler la place du « annuler » */
function promBravo(){
  const L = PROM.bravo.splice(0); if (!L.length || document.hidden) return;
  const s = promScore();
  let el = $("promFlash"); if (!el) { el = document.createElement("div"); el.id = "promFlash"; el.className = "promFlash"; el.setAttribute("aria-live", "polite"); document.body.appendChild(el); }
  el.innerHTML = `<span class="pfE">✦</span><span class="pfT"><b>Parole tenue${s.n ? ` · ${s.t} sur ${s.n} ce mois-ci` : ""}</b><small>${esc(L[0].quoi)}</small></span>`;
  el.classList.remove("on"); void el.offsetWidth; el.classList.add("on");
  vib([8, 60, 8, 60, 26]);
  clearTimeout(el._t); el._t = setTimeout(() => el.classList.remove("on"), 3400);
}
function promApplique(c, o){
  if (!promOn() || !o || !c) return;
  const sp = lecEspace(c, o.espace);
  (Array.isArray(o.tenues) ? o.tenues : []).forEach(id => { const p = PROM.L.find(x => x.id === id && x.etat === "ouverte" && (!x.conv || x.conv === c.id)); if (p) promTenue(p, "lecteur"); });
  (Array.isArray(o.promesses) ? o.promesses : []).slice(0, 2).forEach(x => { const p = promAjoute(c, x || {}, sp); if (p) PROM.neuves.push(p); });
}
function promBloc(c){
  if (!promOn() || !c) return "";
  const L = promOuv().filter(p => p.conv === c.id).slice(0, 4);
  return L.length ? "\nPromesses en cours dans ce fil : " + L.map(p => `[${p.id}] ${p.sens} : ${p.quoi}${p.date ? " (" + promQuand(p) + ")" : ""}`).join(" ; ") : "";
}
const PROM_IC = veilSvg('<circle cx="12" cy="9.5" r="5.6"/><path d="M9 14.4L7.8 20.5l4.2-2.1 4.2 2.1L15 14.4"/><path d="M9.7 9.6l1.6 1.6 3-3.1"/>');
function promAnneau(s){
  const r = 22, C = 2 * Math.PI * r, f = s.n ? s.t / s.n : 0;
  return `<svg viewBox="0 0 52 52" aria-hidden="true"><circle cx="26" cy="26" r="${r}" fill="none" stroke="currentColor" stroke-opacity=".12" stroke-width="3"/><circle cx="26" cy="26" r="${r}" fill="none" stroke="#e0b24d" stroke-width="3" stroke-linecap="round" stroke-dasharray="${(C * f).toFixed(1)} ${C.toFixed(1)}" transform="rotate(-90 26 26)" style="filter:drop-shadow(0 0 4px rgba(224,178,77,.6))"/><text x="26" y="31" text-anchor="middle" font-size="14" fill="#e0b24d">✦</text></svg>`;
}
function promMot(s, lui, eux){
  const rl = lui.filter(promRetard), re = eux.filter(promRetard);
  if (rl.length) return "Une promesse a pris du retard. Rien d'irréparable, si l'on s'y met aujourd'hui.";
  if (re.length) return `${re[0].qui.split(" ")[0]} vous doit encore ${re[0].quoi}. Une relance discrète, monsieur ?`;
  if (s.n >= 3 && s.t === s.n) return "Une parole sans faille ce mois-ci, monsieur. Je commence à m'ennuyer.";
  if (!lui.length && !eux.length) return "Aucune dette, dans un sens comme dans l'autre. C'est reposant.";
  return `${lui.length ? `${lui.length} promesse${lui.length > 1 ? "s" : ""} de votre part en cours` : "Rien de votre côté"}. Je veille à ce qu'aucune ne s'égare.`;
}
function promFeuille(focus){
  try { promMaj(); } catch (e) {}
  let sh = $("promSh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "promSh"; document.body.appendChild(sh); }
  const s = promScore(), n = Date.now(), tri = (a, b) => (promEch(a) || 9e15) - (promEch(b) || 9e15) || a.cree - b.cree;
  const lui = promOuv().filter(p => p.sens === "lui").sort(tri), eux = promOuv().filter(p => p.sens === "eux").sort(tri);
  const tenues = PROM.L.filter(p => p.etat === "tenue" && n - (p.fin || 0) < 7 * 864e5).sort((a, b) => b.fin - a.fin).slice(0, 6);
  const ligne = p => {
    const r = promRetard(p), q = promQuand(p);
    return `<div class="promL${r ? " retard" : ""}${p.id === focus ? " focus" : ""}" data-id="${esc(p.id)}"><div class="tx"><b>${esc(p.quoi)}</b><span class="small">${esc(p.sens === "lui" ? "à " + p.qui : "de " + p.qui)}${q ? " · " + esc(q) : p.sens === "lui" ? " · au premier moment libre" : ""}${r ? " · en retard" : ""}</span></div><div class="promB">${p.sens === "lui" ? `<button data-a="tenue">tenue</button><button data-a="lacher" class="cote">lâcher</button>` : `<button data-a="relancer">relancer</button><button data-a="arrive">reçu</button><button data-a="oublier" class="cote">oublier</button>`}</div></div>`;
  };
  sh.innerHTML = `<div class="lab" style="margin-top:0">Votre parole</div>
    <div class="promSc">${promAnneau(s)}<div><b>${s.n ? `${s.t} sur ${s.n}` : "—"}</b><span class="small">${s.n ? "promesses tenues ce mois-ci" : "aucune promesse échue ce mois-ci"}</span></div></div>
    <p class="promMot">${esc(promMot(s, lui, eux))}</p>
    <div class="lab">Ce que vous avez promis</div>${lui.length ? lui.map(ligne).join("") : `<p class="small" style="margin:4px 0 0">Rien en cours.</p>`}
    <div class="lab">Ce qu'on vous a promis</div>${eux.length ? eux.map(ligne).join("") : `<p class="small" style="margin:4px 0 0">Personne ne vous doit rien. Profitez-en.</p>`}
    ${tenues.length ? `<div class="lab">Tenues cette semaine</div>${tenues.map(p => `<div class="promL tenue"><div class="tx"><b>✦ ${esc(p.quoi)}</b><span class="small">${esc(p.sens === "lui" ? "à " + p.qui : "de " + p.qui)}</span></div></div>`).join("")}` : ""}
    <textarea id="promIn" rows="2" placeholder="j'ai promis à… · … doit m'envoyer…" style="margin-top:16px"></textarea>
    <div class="lnRepB" style="margin-top:10px"><button id="promGo">noter</button></div>
    <p class="small" style="margin-top:12px">Nestor les relève dans vos conversations. Elles se ferment seules quand le fil montre que c'est fait ; ce qu'on vous doit revient au bon moment si rien ne vient.</p>`;
  sh.onclick = e => {
    const b = e.target.closest("button[data-a]"); if (!b) return;
    const row = b.closest("[data-id]"), p = row && promId(row.dataset.id); if (!p) return;
    const a = b.dataset.a;
    if (a === "tenue") { const t = promDe(p); if (t && !t.it.done) { markDone(t.it); if (t.sp !== SPACE) putSpace(t.sp, t.st); } promTenue(p, "main"); promBravo(); render(); promFeuille(); }
    else if (a === "arrive") { promTenue(p, "main"); render(); promFeuille(); toast("noté, monsieur"); }
    else if (a === "lacher" || a === "oublier") {
      if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ?"; return; }
      p.etat = a === "lacher" ? "lachee" : "oubliee"; p.fin = Date.now(); if (a === "lacher") promRetireTache(p); promSauve(); render(); promFeuille();
    }
    else if (a === "relancer") promRelance(p, b);
  };
  $("promGo").onclick = async () => {
    const tx = $("promIn").value.trim(); if (!tx) return;
    $("promGo").textContent = "…";
    const p = await promDit(tx);
    if (p) { render(); promFeuille(p.id); toast(p.sens === "lui" ? "noté : votre promesse à " + p.qui : "noté : " + p.qui + " vous doit " + p.quoi); }
    else { $("promGo").textContent = "noter"; toast("je n'ai pas compris qui promet quoi"); }
  };
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  show("promSh");
  if (focus) setTimeout(() => { const r = sh.querySelector(`[data-id="${CSS.escape(focus)}"]`); if (r) r.scrollIntoView({ block: "center", behavior: "smooth" }); }, 400);
}
/* une phrase → une promesse (Haiku) */
async function promDit(tx){
  if (!CFG.key) return null;
  const sys = `Il note une promesse, la sienne ou celle qu'on lui a faite. Réponds UNIQUEMENT en JSON : {"sens":"lui|eux","qui":"…","quoi":"…","date":"AAAA-MM-JJ ou vide","heure":"HH:MM ou vide"}
- lui : il a promis quelque chose à quelqu'un ; quoi à l'infinitif en nommant la personne (« envoyer le devis à Marc »).
- eux : quelqu'un lui a promis quelque chose ; quoi = la chose attendue (« le plan de l'Hôtel du Parc »).
- qui : la personne, comme il la nomme. Pas de date inventée. Aujourd'hui : ${today()} (${JV_JOURS[new Date().getDay()]}).`;
  try {
    const t = await claudeText(sys, tx, 250), m = String(t || "").match(/\{[\s\S]*\}/), x = m ? JSON.parse(m[0]) : null;
    if (!x || !x.qui) return null;
    let conv = null; try { const k = lecN(x.qui); conv = (REP.convs || []).find(c => lecN(c.nom) === k) || null; if (!conv) { const o = LIENS.p[k]; if (o && o.conv) conv = { id: o.conv, nom: o.nom, app: o.app || "" }; } } catch (e) {}
    const c = Object.assign({ id: "", nom: x.qui, app: "", g: false }, conv || {}, { der: { x: tx, t: Date.now(), moi: true } });
    return promAjoute(c, Object.assign({}, x, { sur: 1 }), SPACE);
  } catch (e) { return null; }
}
function promConv(p){
  if (p.conv) return p.conv;
  try { const o = LIENS.p[lecN(p.qui)]; if (o && o.conv) return o.conv; } catch (e) {}
  return "";
}
async function promRelance(p, b){
  if (b) b.textContent = "…";
  let tx = "";
  if (CFG.key) { try { tx = await claudeText(`Tu rédiges pour ${lecPrenom()} une relance très courte (une ou deux phrases), cordiale et naturelle, à ${p.qui}, qui lui avait promis : ${p.quoi}${p.date ? " (pour " + promQuand(p) + ")" : ""}. Le dernier message du fil : « ${p.x || ""} ». Tutoie ou vouvoie comme dans ce message. Réponds uniquement par le texte du message, sans guillemets.`, "La relance :", 200); } catch (e) {} }
  tx = String(tx || "").trim().replace(/^["«]\s*|\s*["»]$/g, "") || `Bonjour ${String(p.qui).split(" ")[0]}, as-tu pu avancer sur ${p.quoi} ?`;
  p.relT = Date.now(); promSauve();
  const conv = promConv(p);
  if (conv && NATIVE && (NV || 0) >= 41 && !String(conv).startsWith("gm_")) { hide(); try { await tn("repOuvrir", { id: conv, texte: tx }); } catch (e) {} toast("relance copiée : collez-la dans la conversation", "", null, 5000); return; }
  try { await navigator.clipboard.writeText(tx); } catch (e) {}
  if (b) b.textContent = "copiée";
  toast("relance copiée · " + tx.slice(0, 60), "", null, 6000);
}
/* la bande de l'accueil : seulement quand c'est chaud (échéance du jour, retard), ou doré le jour où une parole est tenue */
function promBande(){
  try {
    let b = $("promB");
    if (!b) { const pt = $("point"); if (!pt) return; b = document.createElement("button"); b.id = "promB"; b.className = "veilB promB"; b.hidden = true; pt.parentNode.insertBefore(b, pt); b.onclick = () => promFeuille(); }
    const ref = $("veilB") || $("sejB"); if (ref && ref.parentNode === b.parentNode && ref.nextSibling !== b) ref.parentNode.insertBefore(b, ref.nextSibling);
    if (!promOn()) { b.hidden = true; return; }
    const sp = typeof SPACE !== "undefined" ? SPACE : "perso", t = today();
    const L = promOuv().filter(p => jourVue() || (p.sp || "perso") === sp);
    const or = PROM.L.filter(p => p.sens === "lui" && p.etat === "tenue" && (jourVue() || (p.sp || "perso") === sp) && p.fin && ymd(new Date(p.fin)) === t);
    const chaud = L.filter(p => promRetard(p) || (p.sens === "lui" && p.date && p.date <= t));
    if (!chaud.length && !or.length) { b.hidden = true; return; }
    b.classList.toggle("ar", !chaud.length);
    const txt = p => p.sens === "lui" ? `${p.quoi}${p.date ? " · " + promQuand(p) : ""}` : `${p.qui.split(" ")[0]} vous doit ${p.quoi}`;
    b.innerHTML = chaud.length
      ? `${PROM_IC}parole <span class="sejS">·</span> ${chaud.slice(0, 2).map(p => esc(txt(p))).join(' <span class="sejS">·</span> ')}${chaud.length > 2 ? ` <span class="sejS">·</span> +${chaud.length - 2}` : ""}`
      : `${PROM_IC}parole tenue <span class="sejS">·</span> ${esc(or[0].quoi)}${or.length > 1 ? ` <span class="sejS">·</span> +${or.length - 1}` : ""}`;
    b.hidden = false;
  } catch (e) {}
}

/* ---------- 2. le bon moment ---------- */
var BM = { ev: {}, at: 0, sig: "", forme: null, prevu: {} };
function bmOn(){ return CFG.bmOn !== false; }
const bmHH = t => { const d = new Date(t); return `${d.getHours()}h${pad(d.getMinutes())}`; };
/* l'agenda d'aujourd'hui et de demain (sans les rappels de Nestor lui-même), et la nuit passée */
async function bmAgenda(force){
  if (!NATIVE) return;
  if (!force && Date.now() - BM.at < 12 * 60e3) return;
  BM.at = Date.now();
  const ev = {};
  if (gOn()) {
    for (const d of [today(), jvAjoute(today(), 1)]) {
      try { const L = (await gEvents(d)) || []; ev[d] = L.filter(e => !e.allDay && !e.tempo && e.s && e.e && (e.e - e.s) >= 15 * 60e3 && (e.e - e.s) <= 12 * 3600e3).map(e => ({ s: +e.s, e: +e.e, t: String(e.title || "").slice(0, 60) })); }
      catch (e) { if (BM.ev[d]) ev[d] = BM.ev[d]; }
    }
  }
  try { if (typeof jvSanteOn === "function" && jvSanteOn()) { const d = await jvSanteLire(7); const N = d ? jvSanteNuits(d) : []; const x = N.find(z => z.jour === today()); BM.forme = { d: today(), dort: x ? Math.round(x.dort) : null }; } } catch (e) {}
  BM.ev = ev;
  const sig = JSON.stringify([ev, BM.forme]);
  if (sig !== BM.sig) { BM.sig = sig; schedulePushSync(); }
}
/* ce qui occupe une journée : l'agenda, plus ses rendez-vous notés (1 h) */
function bmBusy(d){
  const L = (BM.ev[d] || []).slice();
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (!i.done && i.cat === "rdv" && i.due === d && i.time) { const s = new Date(`${d}T${i.time}:00`).getTime(); L.push({ s, e: s + 3600e3, t: String(i.title || "").slice(0, 60), id: i.id }); }
  return L.sort((a, b) => a.s - b.s);
}
/* le bloc occupé qui contient cet instant (réunions qui s'enchaînent comprises) ; une journée de chantier ne fait pas taire les rappels :
   seulement ce qui dure 3 h au plus (le golf, 6 h) */
function bmBloc(t, id){
  const L = bmBusy(ymd(new Date(t))).filter(b => (!id || b.id !== id) && (b.e - b.s <= 3 * 3600e3 || (/golf/i.test(b.t) && b.e - b.s <= 6 * 3600e3)));
  const b = L.find(x => x.s < t && t < x.e); if (!b) return null;
  let e = b.e, ch = true;
  while (ch) { ch = false; for (const x of L) if (x.s <= e + 15 * 60e3 && x.e > e) { e = x.e; ch = true; } }   // moins d'un quart d'heure entre deux : c'est la même matinée chargée
  return { s: b.s, e, t: b.t };
}
const bmFatigue = d => !!(BM.forme && BM.forme.d === d && BM.forme.dort != null && BM.forme.dort < 360);
/* le premier créneau libre d'au moins « min » minutes, entre 8 h 30 et 19 h 30 (18 h après une nuit courte) */
function bmLibre(from, min){
  const m = (min || 25) * 60e3, base = new Date(from);
  for (let k = 0; k < 3; k++) {
    const d = ymd(addDays(k, base)), fin = new Date(`${d}T${bmFatigue(d) ? "18:00" : "19:30"}:00`).getTime();
    let a = Math.max(k ? 0 : from, new Date(`${d}T08:30:00`).getTime());
    a = Math.ceil(a / 300e3) * 300e3;
    if (!gOn()) {   // sans agenda : le prochain trou entre ce qui a une heure (lot 77), sinon la pause de midi ou la fin de journée
      if (typeof filTrou === "function") { const x = filTrou(a, min || 25, d); if (x && x + m <= fin) return x; continue; }
      const c = ["12:30", "18:15"].map(h => new Date(`${d}T${h}:00`).getTime()).find(x => x >= a && !bmBloc(x + 60e3));
      if (c) return c; continue;
    }
    for (const b of bmBusy(d)) {
      if (b.e + 5 * 60e3 <= a) continue;
      if (b.s - a >= m) break;
      a = Math.ceil(Math.max(a, b.e + 5 * 60e3) / 300e3) * 300e3;
    }
    if (fin - a >= m) return a;
  }
  return 0;
}
/* « dès que j'ai un moment » et les relances de ce qu'on lui doit : à placer dans les rappels du téléphone */
function bmRappels(){
  const out = [], n = Date.now(), par = new Map(); let relCh = false;
  BM.prevu = {};
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
    if (i.done || i.moment !== "libre" || i.time || isMemo(i) || isList(i)) continue;
    const base = i.due && i.due > today() ? new Date(`${i.due}T08:30:00`).getTime() : n + 10 * 60e3;
    let at = bmLibre(base, 25); for (let k = 0; at && par.has(at) && k < 4; k++) at = bmLibre(at + 30 * 60e3, 25);   // lot 77 : un moment chacune
    if (!at) continue;
    BM.prevu[i.id] = at;
    const g = par.get(at) || []; g.push({ i, sp }); par.set(at, g);
  }
  for (const [at, g] of par) {
    if (g.length === 1) out.push({ at: new Date(at).toISOString(), title: g[0].i.title, body: "un moment devant vous, monsieur", url: `./?task=${g[0].i.id}&sp=${g[0].sp}`, tag: g[0].i.id + "-libre" });
    else out.push({ at: new Date(at).toISOString(), title: `Un moment devant vous · ${g.length} choses`, body: g.slice(0, 3).map(x => x.i.title).join(" · "), inbox: g.slice(0, 6).map(x => x.i.title), url: "./", tag: "libre-" + at, canal: "n_normal" });
  }
  if (promOn()) for (const p of promOuv()) {
    if (p.sens !== "eux" || (p.relN || 0) >= 2) continue;
    const e = promEch(p), seuil = Math.max(e ? e + (p.heure ? 2 : 14) * 3600e3 : (p.cree || n) + 4 * 864e5, p.relApres || 0);
    const at = bmLibre(Math.max(seuil, n + 5 * 60e3), 15); if (!at) continue;
    if (p.relA !== at) { p.relA = at; relCh = true; }
    out.push({ at: new Date(at).toISOString(), title: `Toujours rien de ${p.qui.split(" ")[0]}`, body: `${p.quoi} · je prépare la relance ?`, url: `./?parole=${p.id}`, tag: "parole-" + p.id, canal: "n_normal" });
  }
  if (relCh) promSauve();
  return out;
}
/* pendant une réunion ou au golf, les rappels attendent la fin ; après une nuit courte, rien ne sonne le soir */
function bmTrie(out){
  if (!bmOn() || !Array.isArray(out)) return out;
  const n = Date.now(), idx = lnIndex(), res = [], apres = new Map();
  for (const x of out) {
    const t = Date.parse(x.at), o = x.it ? idx.get(x.it) : null;
    if (!(t > n) || x.canal === "n_urgent" || /^Dans \d/.test(x.title || "") || (o && o.it.cat === "rdv") || /^(focus|apres-|fatigue-)/.test(x.tag || "")) { res.push(x); continue; }
    const b = bmBloc(t, o && o.it.id);
    if (!b) { res.push(x); continue; }
    const g = apres.get(b.e) || { b, L: [] }; g.L.push(x); apres.set(b.e, g);
  }
  for (const [e, g] of apres) {
    const at = new Date(e + 5 * 60e3).toISOString(), quoi = /golf/i.test(g.b.t) ? "le golf" : `« ${g.b.t} »`;
    if (g.L.length === 1) res.push(Object.assign({}, g.L[0], { at, body: `après ${quoi}${g.L[0].body ? " · " + g.L[0].body : ""}`, tag: (g.L[0].tag || "") + "-apres" }));
    else res.push({ at, title: `Après ${quoi} · ${g.L.length} choses`, body: g.L.slice(0, 3).map(x => x.title).join(" · "), inbox: g.L.slice(0, 6).map(x => x.title), resume: g.L.length > 6 ? `et ${g.L.length - 6} autres` : "", url: "./", tag: "apres-" + e, canal: "n_normal" });
  }
  const d = today();
  if (bmFatigue(d)) {
    const soir = new Date(`${d}T20:30:00`).getTime();
    if (soir > n) {
      const garde = [], reste = [];
      for (const x of res) { const t = Date.parse(x.at), o = x.it ? idx.get(x.it) : null; if (o && t > soir && ymd(new Date(t)) === d && o.it.cat !== "rdv" && x.canal !== "n_urgent" && o.it.u !== 3) garde.push(x); else reste.push(x); }
      if (garde.length) { reste.push({ at: new Date(soir).toISOString(), title: "Nuit courte, monsieur", body: `ce soir, rien ne sonnera : ${garde.slice(0, 3).map(x => x.title).join(" · ")}`, inbox: garde.slice(0, 6).map(x => x.title), url: "./", tag: "fatigue-" + d, canal: "n_info" }); return reste; }
    }
  }
  return res;
}
/* poser un moment sur une tâche (fiche, « Reporter ») */
function bmPose(it, m, o){
  if (!it) return false;
  const h = jvMaisonLieu(), avant = it.moment;
  if (!m || (avant === m && !(o && o.force))) {   // le même bouton : on l'enlève
    if (avant === "maison" && h && it.lieuId === h.id) delete it.lieuId;
    delete it.moment;
  } else if (m === "libre") {
    if (avant === "maison" && h && it.lieuId === h.id) delete it.lieuId;
    it.moment = "libre"; it.time = null; if (!it.due) it.due = today(); it.notified = false;
  } else if (m === "maison") {
    if (!h) { toast("je ne connais pas encore votre maison, monsieur : dites-moi « ma maison, c'est … »", "", null, 6000); return false; }
    it.moment = "maison"; it.lieuId = h.id; it.time = null; it.notified = false;
    if (!CFG.jvAlertes) setTimeout(() => toast("pour vous prévenir en arrivant, activez les alertes de lieu dans les réglages", "", null, 6000), 1800);
  }
  if ($("edit") && $("edit").classList.contains("show") && $("eTime") && it.moment) $("eTime").value = "";
  if (o && o.st) putSpace(o.sp, o.st); else save();
  try { jvGeoSync(); } catch (e) {}
  schedulePushSync();
  return true;
}
function bmChips(it){
  if (!it || !$("eTime")) return;
  let m = $("eMmt");
  if (!m) {
    const row = $("eTime").parentNode.parentNode; m = document.createElement("div"); m.id = "eMmt"; m.className = "eMmt"; row.parentNode.insertBefore(m, row.nextSibling);
    m.onclick = e => { const b = e.target.closest("button[data-m]"); if (!b || !cur) return; if (bmPose(cur, b.dataset.m)) { bmChips(cur); try { render(); } catch (er) {} } };
    $("eTime").addEventListener("input", () => { if (cur && $("eTime").value && cur.moment) { bmPose(cur, ""); bmChips(cur); } });
  }
  const v = it.moment === "libre" && !it.time ? "libre" : it.moment === "maison" && it.lieuId ? "maison" : "";
  m.hidden = isMemo(it) || isList(it) || it.cat === "rdv";
  m.innerHTML = `<span class="small">au bon moment</span>` + [["libre", "dès que j'ai un moment"], ["maison", "en rentrant"]].map(([k, l]) => `<button data-m="${k}" class="${v === k ? "on" : ""}">${l}</button>`).join("")
    + (v === "libre" && BM.prevu[it.id] ? `<span class="small">vers ${bmHH(BM.prevu[it.id])}</span>` : "");
}

/* ---------- 3. la fiche flash ---------- */
var FF = { sig: "", tm: null };
function ffOn(){ return CFG.ffOn !== false; }
const ffSans = (q, nom) => {
  const p = String(nom || "").trim().split(/\s+/)[0]; if (!p) return q;
  const rx = new RegExp(`\\s+(?:à|a|pour|avec|chez|de)\\s+${p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}(?:\\s.*)?$`, "i");
  const r = String(q || "").replace(rx, "").trim(); return r.length >= 3 ? r : q;
};
function ffAnnivJours(s){
  s = String(s || "").trim(); if (!s) return -1;
  let j, m, r = s.match(/^(\d{1,2})[\/.\-](\d{1,2})/);
  if (r) { j = +r[1]; m = +r[2]; }
  else { r = cvNorm(s).match(/^(\d{1,2})(?:er)?\s+([a-z]+)/); if (!r) return -1; j = +r[1]; m = ["janv", "fev", "mars", "avr", "mai", "juin", "juil", "aout", "sept", "oct", "nov", "dec"].findIndex(x => r[2].startsWith(x)) + 1; }
  if (!(j >= 1 && j <= 31 && m >= 1 && m <= 12)) return -1;
  const t = new Date(today() + "T12:00"), a = new Date(t.getFullYear(), m - 1, j, 12);
  const k = Math.round((a - t) / 864e5); return k >= 0 ? k : Math.round((new Date(t.getFullYear() + 1, m - 1, j, 12) - t) / 864e5);
}
/* une ligne par personne avec qui quelque chose est en cours (sauf : une tâche à ne pas répéter) */
function ffDonnees(sauf){
  const P = new Map(), t = today();
  const get = (nom, sp) => { const k = lecN(nom); if (!k || k.length < 2) return null; let o = P.get(k); if (!o) { o = { t: String(nom).trim().slice(0, 60), n: new Set([k]), seg: [], sp: sp || "" }; P.set(k, o); } return o; };
  for (const p of promOuv()) {
    if ((p.it && p.it === sauf) || (p.g && lecN(p.qui) === lecN(p.conv ? "" : p.qui))) continue;
    const o = get(p.qui, p.sp); if (!o) continue;
    o.seg.push(p.sens === "lui" ? [0, `vous lui avez promis : ${ffSans(p.quoi, p.qui)}${p.date ? " (" + promQuand(p) + ")" : ""}`] : [1, `vous doit : ${p.quoi}${p.date ? " (" + promQuand(p) + ")" : ""}${promRetard(p) ? ", en retard" : ""}`]);
  }
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
    if (i.done || i.id === sauf || i.prom || isMemo(i) || isList(i) || i.convG) continue;
    const nom = i.convNom || (i.mail && i.mail.to) || ""; if (!nom) continue;
    const o = get(nom, sp); if (!o) continue;
    o.seg.push(i.cat === "message" && /^répondre à /i.test(i.title || "") ? [2, "attend votre réponse"] : [2, `à faire : ${ffSans(i.title, nom)}${i.due && i.due >= t ? " (" + (i.due === t ? "aujourd'hui" : jvJourTxt(i.due)) + ")" : ""}`]);
  }
  try { for (const v of veilEnCours()) for (const q of v.qui || []) { const o = get(q, v.sp); if (o) o.seg.push([3, `vous guettez : ${veilNom(v)}`]); } } catch (e) {}
  try {
    for (const r of jvProches()) {
      const pe = r.pe, noms = [pe.nom, pe.surnom, ...(pe.alias || [])].filter(Boolean), keys = [...new Set(noms.map(lecN).filter(k => k && k.length > 1))];
      const lies = [...new Set(keys.map(k => P.get(k)).filter(Boolean))];
      let o = lies[0] || null;
      lies.slice(1).forEach(x => { x.seg.forEach(s => o.seg.push(s)); x.n.forEach(k => o.n.add(k)); x.n.forEach(k => P.set(k, o)); });
      const a = ffAnnivJours(pe.anniv);
      if (a >= 0 && a <= 7) { o = o || get(pe.nom, r.d); if (o) o.seg.push([4, a === 0 ? "anniversaire aujourd'hui" : a === 1 ? "anniversaire demain" : `anniversaire dans ${a} jours`]); }
      try { const s = cielEtoiles().find(z => z.keys.includes(keys[0])); if (s && s.etat === "s'endort" && s.since >= 10) { o = o || get(pe.nom, r.d); if (o) o.seg.push([5, `pas d'échange depuis ${s.since} jours`]); } } catch (e) {}
      if (o) keys.forEach(k => { o.n.add(k); P.set(k, o); });
    }
  } catch (e) {}
  const out = [];
  for (const o of new Set(P.values())) {
    if (!o.seg.length) continue;
    const vus = new Set(); let x = "";
    for (const s of o.seg.sort((a, b) => a[0] - b[0]).map(s => s[1])) { if (vus.has(s)) continue; vus.add(s); const y = x ? x + " · " + s : s; if (y.length > 150) break; x = y; }
    out.push({ n: [...o.n], t: o.t, x, sp: o.sp });
  }
  return out.slice(0, 60);
}
function ffLigne(nom, sauf){
  const k = lecN(nom); if (!k || k.length < 2) return "";
  const L = ffDonnees(sauf), e = L.find(o => o.n.includes(k)) || L.find(o => o.n.some(m => k.startsWith(m + " ")));
  return e ? e.x : "";
}
function ffPlanifie(){ if (!NATIVE || FF.tm) return; FF.tm = setTimeout(() => { FF.tm = null; ffSync().catch(() => {}); }, 3000); }   // au plus tard 3 s après le premier changement
async function ffSync(){
  if (!NATIVE || (NV || 0) < 42) return;
  const L = ffOn() ? ffDonnees() : [], sig = JSON.stringify(L);
  if (sig === FF.sig) return;
  const r = await tn("fichesFlash", { json: JSON.stringify({ t: Date.now(), l: L }) });
  if (r && r.ok) FF.sig = sig;
}
/* dans la fiche d'une tâche liée à quelqu'un : le reste de ce qui est en cours avec lui */
function ffFiche(it){
  let el = $("eFF");
  if (!el) { const t = $("eTitle"); if (!t) return; el = document.createElement("p"); el.id = "eFF"; el.className = "ffL"; t.parentNode.insertBefore(el, t.nextSibling); }
  const p = it && it.prom ? promId(it.prom) : null;
  const nom = it ? (it.convG ? "" : (it.convNom || (it.mail && it.mail.to) || (p && p.qui) || "")) : "";
  const x = nom ? ffLigne(nom, it.id) : "";
  el.textContent = x ? `✦ ${String(nom).split(" ")[0]} · ${x}` : "";
  el.hidden = !x;
}

/* ---------- 4. la constellation des proches ---------- */
var LIENS = Object.assign({ p: {}, ex: {}, vu: {}, mot: {}, fil: {} }, LS.get("copilote_liens", {}) || {});
let LIENS_EN = false, CIEL_CACHE = null;
/* chaque échange compte pour la journée : reçu (1), envoyé (2) ; une fois par semaine, le fil complet du téléphone */
async function lienVoit(convs, maxFil){
  if (LIENS_EN) return; LIENS_EN = true;
  try {
    const t0 = jvAjoute(today(), -120); let ch = false;
    const note = (c, t, moi) => {
      const k = lecN(c.nom); if (!k || !t) return;
      const o = LIENS.p[k] || (LIENS.p[k] = { nom: c.nom, j: {} });
      if (o.conv !== c.id) { o.nom = c.nom; o.conv = c.id; o.app = c.app || ""; ch = true; }
      const d = ymd(new Date(t)); if (d < t0) return;
      const v = (o.j[d] || 0) | (moi ? 2 : 1); if (v !== o.j[d]) { o.j[d] = v; ch = true; }
    };
    const L = (convs || []).filter(c => c && c.id && c.nom && c.der && !c.auto && !c.g && !String(c.id).startsWith("gm_"));
    for (const c of L) note(c, c.der.t, !!c.der.moi);
    let n = 0;
    for (const c of L) {
      if (n >= (maxFil || 4)) break;
      if (LIENS.fil[c.id] && Date.now() - LIENS.fil[c.id] < 7 * 864e5) continue;
      n++; LIENS.fil[c.id] = Date.now(); ch = true;
      try { const f = await tn("fil", { id: c.id }); ((f && f.m) || []).forEach(m => { if (m && m.t) note(c, m.t, !!m.moi); }); } catch (e) {}
    }
    for (const k of Object.keys(LIENS.p)) {
      const o = LIENS.p[k]; Object.keys(o.j || {}).forEach(d => { if (d < t0) { delete o.j[d]; ch = true; } });
      if (!Object.keys(o.j || {}).length) { delete LIENS.p[k]; ch = true; }
    }
    Object.keys(LIENS.fil).forEach(id => { if (Date.now() - LIENS.fil[id] > 30 * 864e5) delete LIENS.fil[id]; });
    if (ch) { LS.set("copilote_liens", LIENS); CIEL_CACHE = null; }
  } catch (e) {} finally { LIENS_EN = false; }
}
function cielCalc(s, dn){
  const t = today(), J = Object.keys((dn && dn.j) || {}).filter(d => d <= t && jvEcart(d, t) <= 120).sort();
  const r90 = J.filter(d => jvEcart(d, t) <= 90), gaps = [];
  for (let i = 1; i < r90.length; i++) gaps.push(jvEcart(r90[i - 1], r90[i]));
  gaps.sort((a, b) => a - b);
  const rythme = gaps.length >= 2 ? Math.min(30, Math.max(1, gaps[Math.floor(gaps.length / 2)])) : 7;
  const der = J[J.length - 1] || "", since = der ? jvEcart(der, t) : -1;
  const eclat = since < 0 ? 0.28 : since <= rythme + 1 ? 1 : Math.max(0.12, 1 - (since - rythme - 1) / (2 * rythme + 6));
  const n60 = J.filter(d => jvEcart(d, t) <= 60).length;
  return Object.assign(s, { conv: (dn && dn.conv) || "", app: (dn && dn.app) || "", der, since, rythme, eclat, n60, taille: 0.75 + 0.5 * Math.min(1, n60 / 24),
    etat: since < 0 ? "inconnu" : eclat >= 0.75 ? "brille" : eclat >= 0.4 ? "pâlit" : "s'endort" });
}
/* les proches : ses fiches (hors travail), puis ceux avec qui il échange souvent côté perso ; seize étoiles au plus */
function cielEtoiles(){
  if (CIEL_CACHE && Date.now() - CIEL_CACHE.at < 60e3 && CIEL_CACHE.j === today()) return CIEL_CACHE.E;
  const P = LIENS.p || {}, vus = new Set(), out = [];
  const donnees = keys => {
    const j = {}; let conv = "", app = "", best = "";
    keys.forEach(k => { const o = P[k]; if (!o) return; vus.add(k); Object.entries(o.j || {}).forEach(([d, v]) => { j[d] = (j[d] || 0) | v; if (d > best) { best = d; conv = o.conv || conv; app = o.app || app; } }); if (!conv) { conv = o.conv || ""; app = o.app || ""; } });
    return { j, conv, app };
  };
  try {
    for (const r of jvProches()) {
      const pe = r.pe; if (r.d === "pro" || pe.cat === "travail" || pe.pro) continue;
      const keys = [...new Set([pe.nom, pe.surnom, ...(pe.alias || [])].filter(Boolean).map(lecN).filter(k => k && k.length > 1))];
      if (!keys.length || keys.some(k => LIENS.ex[k])) continue;
      out.push(cielCalc({ k: keys[0], keys, nom: pe.surnom || String(pe.nom).split(" ")[0], full: pe.nom, lien: pe.lien || pe.cat || "", tel: pe.tel || "", fiche: true }, donnees(keys)));
    }
  } catch (e) {}
  for (const [k, o] of Object.entries(P)) {
    if (vus.has(k) || LIENS.ex[k]) continue;
    if (Object.keys(o.j || {}).filter(d => jvEcart(d, today()) <= 60).length < 5) continue;
    let sp = "perso"; try { sp = lecEspace({ id: o.conv || "", nom: o.nom, g: false }); } catch (e) {}
    if (sp !== "perso") continue;
    out.push(cielCalc({ k, keys: [k], nom: String(o.nom).trim().split(/\s+/)[0], full: o.nom, lien: "", tel: "", fiche: false }, { j: o.j, conv: o.conv, app: o.app }));
  }
  const E = out.sort((a, b) => (b.fiche - a.fiche) || (b.n60 - a.n60)).slice(0, 16);
  CIEL_CACHE = { at: Date.now(), j: today(), E };
  return E;
}
const cielHash = s => { let h = 7; for (const ch of String(s)) h = (h * 31 + ch.charCodeAt(0)) | 0; return Math.abs(h); };
const cielTous = r => r === 1 ? "tous les jours" : `tous les ${r} jours`;
function cielMot(E, ral){
  if (ral.length) return `${ral[0].nom} brille de nouveau. Il suffisait de peu, monsieur.`;
  const z = E.filter(s => s.fiche && s.etat === "s'endort" && s.since >= 6).sort((a, b) => a.eclat - b.eclat)[0] || E.filter(s => s.etat === "s'endort" && s.since >= 8).sort((a, b) => a.eclat - b.eclat)[0];
  if (z) return `${z.nom} pâlit dans votre ciel : ${z.since} jours sans nouvelles${z.n60 >= 3 ? `, quand d'ordinaire c'est ${cielTous(z.rythme)}` : ""}. Un mot suffirait à rallumer l'étoile.`;
  const p = E.filter(s => s.etat === "pâlit");
  if (p.length) return `${p.slice(0, 2).map(s => s.nom).join(" et ")} ${p.length > 1 ? "pâlissent" : "pâlit"} un peu. Rien d'alarmant, je préférais le signaler.`;
  if (E.some(s => s.etat === "brille")) return "Votre ciel est au complet, monsieur. Toutes les étoiles brillent ; c'est presque suspect.";
  return E.length ? "Votre ciel s'éclairera à mesure que je lirai vos conversations." : "";
}
const CIEL_AST = "M0,-10 C1.4,-2.2 2.2,-1.4 10,0 C2.2,1.4 1.4,2.2 0,10 C-1.4,2.2 -2.2,1.4 -10,0 C-2.2,-1.4 -1.4,-2.2 0,-10Z";
async function cielOuvre(focus){
  let sh = $("cielSh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet full cielV"; sh.id = "cielSh"; document.body.appendChild(sh); }
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  if (!sh.innerHTML) sh.innerHTML = `<p class="cielMot">…</p>`;
  show("cielSh");
  try { if (NATIVE && (NV || 0) >= 41) { const r = await tn("conversations"); await lienVoit(((r && r.items) || []), 10); } } catch (e) {}
  CIEL_CACHE = null;
  const E = cielEtoiles(), W = 360, H = 400, cx = 180, cy = 196;
  const ral = E.filter(s => LIENS.vu[s.k] != null && LIENS.vu[s.k] < 0.5 && s.eclat >= 0.75);
  const pos = [...E].sort((a, b) => b.eclat - a.eclat || a.k.localeCompare(b.k)).map((s, i) => {
    const ang = (i * 137.508 + cielHash(s.k) % 40) * Math.PI / 180, R = 70 + (1 - s.eclat) * 72 + (i % 4) * 8;
    return Object.assign(s, { x: Math.round(cx + Math.cos(ang) * R * 0.86), y: Math.round(cy + Math.sin(ang) * R) });
  });
  const rayons = pos.map(s => `<line x1="${cx}" y1="${cy}" x2="${s.x}" y2="${s.y}" stroke="rgb(170,190,255)" stroke-opacity="${(0.05 + 0.2 * s.eclat).toFixed(2)}" stroke-width="${s.eclat >= 0.75 ? 1 : 0.6}"/>`).join("");
  const etoiles = pos.map(s => {
    const k = s.taille * (0.65 + 0.55 * s.eclat), chaud = s.eclat >= 0.75 ? "#fff1cf" : s.eclat >= 0.4 ? "#d8def0" : "#8a95ad";
    const cls = ["cE", s.etat === "brille" ? "brille" : s.etat === "inconnu" ? "pal inconnu" : "pal", ral.includes(s) ? "rallume" : "", focus && (s.keys.includes(lecN(focus)) || lecN(s.full) === lecN(focus)) ? "sel" : ""].filter(Boolean).join(" ");
    return `<g class="${cls}" data-k="${esc(s.k)}" transform="translate(${s.x},${s.y})" style="--d:${(cielHash(s.k) % 30) / 10}s"><circle class="halo" r="${(24 * k).toFixed(1)}" fill="url(#${s.eclat >= 0.4 ? "cielHc" : "cielHf"})" opacity="${(0.25 + 0.75 * s.eclat).toFixed(2)}"/><circle class="anneau" r="${(13 * k).toFixed(1)}" fill="none"/><path class="ast" d="${CIEL_AST}" transform="scale(${(k * 0.95).toFixed(2)})" fill="${chaud}" fill-opacity="${(0.4 + 0.6 * s.eclat).toFixed(2)}"/><circle r="${(1.6 * k).toFixed(1)}" fill="#fff" fill-opacity="${(0.3 + 0.7 * s.eclat).toFixed(2)}"/><circle r="22" fill="transparent"/><text y="${Math.round(14 * k + 14)}">${esc(s.nom)}</text></g>`;
  }).join("");
  let g0 = 1234567; const alea = () => (g0 = (g0 * 1103515245 + 12345) % 2147483648) / 2147483648;   // le même ciel à chaque ouverture
  const fond = `<defs><radialGradient id="cielHc"><stop offset="0" stop-color="#fff4d8" stop-opacity=".55"/><stop offset=".35" stop-color="#ffe7b0" stop-opacity=".16"/><stop offset="1" stop-color="#ffe7b0" stop-opacity="0"/></radialGradient><radialGradient id="cielHf"><stop offset="0" stop-color="#b9c4e0" stop-opacity=".3"/><stop offset="1" stop-color="#b9c4e0" stop-opacity="0"/></radialGradient><radialGradient id="cielVoie" cx=".5" cy=".5" r=".5"><stop offset="0" stop-color="#8ea2ff" stop-opacity=".12"/><stop offset=".6" stop-color="#7c8ce0" stop-opacity=".04"/><stop offset="1" stop-color="#7c8ce0" stop-opacity="0"/></radialGradient></defs><ellipse cx="${cx}" cy="${cy}" rx="230" ry="70" transform="rotate(-28 ${cx} ${cy})" fill="url(#cielVoie)"/>`
    + Array.from({ length: 70 }, () => `<circle cx="${(alea() * W).toFixed(1)}" cy="${(alea() * H).toFixed(1)}" r="${(0.25 + alea() * 0.8).toFixed(2)}" fill="#c9d2e6" fill-opacity="${(0.08 + alea() * 0.4).toFixed(2)}"/>`).join("");
  sh.innerHTML = `<div class="cielHaut"><span class="cielT">Constellation des proches</span><button class="cielX" id="cielX">fermer</button></div>
    <p class="cielMot">${esc(cielMot(E, ral))}</p>
    ${E.length ? `<svg class="cielSvg" viewBox="0 0 ${W} ${H}" role="img" aria-label="vos proches">${fond}${rayons}<circle cx="${cx}" cy="${cy}" r="3.2" fill="#e0b24d"/><circle cx="${cx}" cy="${cy}" r="9" fill="#e0b24d" fill-opacity=".12"/><text x="${cx}" y="${cy + 20}" class="vous">vous</text>${etoiles}</svg>` : ""}
    <div class="cielCarte" id="cielCarte" hidden></div>
    <p class="cielPied">${E.length ? "Plus on se parle, plus l'étoile brille. Elle pâlit quand le lien s'endort." : "Votre ciel se remplira à mesure que Nestor lit vos conversations et apprend qui sont vos proches (« Faisons connaissance »)."}</p>`;
  $("cielX").onclick = () => hide();
  const svg = sh.querySelector(".cielSvg");
  if (svg) svg.onclick = e => { const g = e.target.closest(".cE"); if (!g) return; svg.querySelectorAll(".cE.sel").forEach(x => x.classList.remove("sel")); g.classList.add("sel"); const s = E.find(z => z.k === g.dataset.k); if (s) cielCarte(s); };
  E.forEach(s => { LIENS.vu[s.k] = Math.round(s.eclat * 100) / 100; });
  LS.set("copilote_liens", LIENS);
  const f = focus ? E.find(s => s.keys.includes(lecN(focus)) || lecN(s.full) === lecN(focus)) : null;
  if (f) cielCarte(f);
}
function cielCarte(s){
  const c = $("cielCarte"); if (!c) return;
  const dit = s.since < 0 ? "pas encore d'échange relevé" : s.since === 0 ? "vous vous êtes parlé aujourd'hui" : s.since === 1 ? "vous vous êtes parlé hier" : `dernier échange il y a ${s.since} jours`;
  const ry = s.since >= 0 && s.n60 >= 3 ? ` · d'habitude ${cielTous(s.rythme)}` : "";
  const ff = (ffLigne(s.full) || (s.keys || []).map(k => ffLigne(k)).find(Boolean) || "").split(" · ").filter(x => !/^pas d'échange depuis/.test(x)).join(" · ");
  const ecrire = s.conv && NATIVE && (NV || 0) >= 41 && !String(s.conv).startsWith("gm_");
  c.innerHTML = `<b>${esc(s.full)}</b>${s.lien ? `<span class="small"> · ${esc(s.lien)}</span>` : ""}<p class="small" style="margin:4px 0 0">${dit}${ry}</p>${ff ? `<p class="cielFF">✦ ${esc(ff)}</p>` : ""}
    <div class="lnRepB">${ecrire ? `<button data-c="ecrire">écrire</button>` : ""}${s.tel ? `<button data-c="appeler">appeler</button>` : ""}<button data-c="ex" class="cote">pas dans mon ciel</button></div>`;
  c.hidden = false;
  c.onclick = e => {
    const b = e.target.closest("button[data-c]"); if (!b) return;
    if (b.dataset.c === "ecrire") { hide(); tn("repOuvrir", { id: s.conv, texte: "" }).catch(() => {}); }
    else if (b.dataset.c === "appeler") { location.href = "tel:" + String(s.tel).replace(/[^\d+]/g, ""); }
    else if (b.dataset.c === "ex") { if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ?"; return; } (s.keys || [s.k]).forEach(k => { LIENS.ex[k] = 1; }); LS.set("copilote_liens", LIENS); CIEL_CACHE = null; cielOuvre(); }
  };
}
/* un mot discret sur l'accueil (côté perso) quand un proche s'éloigne ; il revient au plus tous les trois jours */
function cielBande(){
  try {
    let b = $("cielB");
    if (!b) { const pt = $("point"); if (!pt) return; b = document.createElement("button"); b.id = "cielB"; b.className = "veilB cielB"; b.hidden = true; pt.parentNode.insertBefore(b, pt); }
    const ref = $("promB") || $("veilB") || $("sejB"); if (ref && ref.parentNode === b.parentNode && ref.nextSibling !== b) ref.parentNode.insertBefore(b, ref.nextSibling);
    if (typeof SPACE === "undefined" || (SPACE !== "perso" && !jourVue())) { b.hidden = true; return; }
    const z = cielEtoiles().filter(s => s.fiche && s.etat === "s'endort" && s.since >= 7 && Date.now() - (LIENS.mot[s.k] || 0) > 3 * 864e5).sort((a, c) => a.eclat - c.eclat)[0];
    if (!z) { b.hidden = true; return; }
    b.innerHTML = `<span class="cielBe">✦</span>${esc(z.nom)} pâlit dans votre ciel <span class="sejS">·</span> un mot ?`;
    b.onclick = () => { LIENS.mot[z.k] = Date.now(); LS.set("copilote_liens", LIENS); b.hidden = true; cielOuvre(z.full); };
    b.hidden = false;
  } catch (e) {}
}

/* ---------- les branchements ---------- */
{ const f = lecApplique; lecApplique = function(c, o){ const r = f.apply(this, arguments); try { promApplique(c, o); } catch (e) {} return r; }; }
{ const f = lecTour; lecTour = async function(){
    PROM.neuves = [];
    const r = await f.apply(this, arguments);
    try {
      if (PROM.bravo.length) promBravo();
      const N = PROM.neuves.splice(0);
      if (N.length && !document.hidden) setTimeout(() => toast(`✦ parole notée : ${N.slice(0, 2).map(p => p.sens === "lui" ? p.quoi : p.qui.split(" ")[0] + " vous doit " + p.quoi).join(" · ")}`, "voir", () => promFeuille(N[0].id), 6500), LEC.auto && LEC.auto.length ? 4800 : 0);
      ffPlanifie();
    } catch (e) {}
    return r;
  }; }
{ const f = markDone; markDone = function(it){
    const r = f.apply(this, arguments);
    try { if (it && it.prom) { const p = PROM.L.find(x => x.id === it.prom && x.etat === "ouverte"); if (p) { promTenue(p, "tache"); setTimeout(promBravo, 350); } } } catch (e) {}
    return r;
  }; }
{ const f = unDone; unDone = function(it){
    const r = f.apply(this, arguments);
    try { if (it && it.prom) { const p = PROM.L.find(x => x.id === it.prom && x.etat === "tenue"); if (p) { p.etat = "ouverte"; delete p.fin; delete p.par; PROM.bravo = PROM.bravo.filter(b => b !== p); promSauve(); } } } catch (e) {}
    return r;
  }; }
{ const f = jvRappelsEnPlus; jvRappelsEnPlus = function(){ const out = f.apply(this, arguments) || []; try { out.push(...bmRappels()); } catch (e) {} return out; }; }
{ const f = lnTrie; lnTrie = function(){ const out = f.apply(this, arguments); try { return bmTrie(out); } catch (e) { return out; } }; }
{ const f = whenLabel; whenLabel = function(i){
    const s = f.apply(this, arguments);
    try {
      let m = "";
      if (i && !i.done && i.moment === "libre" && !i.time) m = "✦ au premier moment libre" + (BM.prevu[i.id] ? " · vers " + bmHH(BM.prevu[i.id]) : "");
      else if (i && !i.done && i.moment === "maison" && i.lieuId) m = "✦ en rentrant chez vous";
      if (i && i.prom && !i.done) { const p = promId(i.prom); if (p && p.etat === "ouverte") m = (m ? m + " · " : "") + "parole donnée"; }
      if (m) return s ? m + " · " + s : m;
    } catch (e) {}
    return s;
  }; }
{ const f = aiNorm; aiNorm = function(obj){
    const r = f.apply(this, arguments);
    try { const src = ((obj && obj.items) || []).filter(it => it && it.title); (r.items || []).forEach((it, k) => { const s = src[k]; if (s && s.moment === "libre" && !it.time) { it.moment = "libre"; if (!it.due) it.due = today(); } }); } catch (e) {}
    return r;
  }; }
{ const f = openEdit; openEdit = function(it){
    const r = f.apply(this, arguments);
    try { if ($("edit").classList.contains("show") && cur === it) { bmChips(it); ffFiche(it); } } catch (e) {}
    return r;
  }; }
{ const f = lnReporter; lnReporter = function(o){
    const r = f.apply(this, arguments);
    try {
      const box = $("lnRep") && $("lnRep").querySelector(".lnRepB");
      if (box && o && o.it && !(o.it.pour && o.it.pour !== "?") && !box.querySelector("[data-k=libre]")) {
        const mk = (k, l) => { const b = document.createElement("button"); b.dataset.k = k; b.textContent = l; b.onclick = () => { lnDecale(o, k); hide(); lnRange(); }; return b; };
        if (jvMaisonLieu()) box.insertBefore(mk("maison", "En rentrant"), box.firstChild);
        box.insertBefore(mk("libre", "Dès que j'ai un moment"), box.firstChild);
      }
    } catch (e) {}
    return r;
  }; }
{ const f = lnDecale; lnDecale = function(o, k){
    if (k === "libre" || k === "maison") {
      if (bmPose(o.it, k, { force: true, sp: o.sp, st: o.st })) { try { render(); } catch (e) {} toast(`« ${o.it.title} » : ${k === "libre" ? "au premier moment libre" : "en rentrant chez vous"}`); }
      return;
    }
    return f.apply(this, arguments);
  }; }
{ const f = handleShare; handleShare = function(){
    try {
      const p = new URLSearchParams(location.search);
      if (p.has("parole")) { const id = p.get("parole"); history.replaceState(null, "", location.pathname); setTimeout(() => promFeuille(id), 300); return; }
      if (p.has("ciel")) { const n = p.get("ciel") || ""; history.replaceState(null, "", location.pathname); setTimeout(() => cielOuvre(n), 300); return; }
    } catch (e) {}
    return f.apply(this, arguments);
  }; }
{ const f = cvContexte; cvContexte = async function(){
    let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
    try {
      if (promOn() && !jvVerrouille()) { const L = promOuv().slice(-12); if (L.length) c += "\nSa parole (promesses relevées dans ses conversations) :\n" + L.map(p => `- ${p.sens === "lui" ? "il a promis à " + p.qui : p.qui + " lui a promis"} : ${p.quoi}${p.date ? " · " + promQuand(p) : ""}${promRetard(p) ? " · en retard" : ""}`).join("\n"); }
      const z = cielEtoiles().filter(s => s.fiche && s.etat === "s'endort" && s.since >= 7).slice(0, 3);
      if (z.length) c += `\nProches dont il n'a pas eu de nouvelles depuis longtemps (n'en parle que s'il aborde le sujet) : ${z.map(s => `${s.full} (${s.since} jours)`).join(", ")}`;
    } catch (e) {}
    return c;
  }; }
{ const f = render; render = function(){
    const r = f.apply(this, arguments);
    try { promMaj(); promBande(); if (PROM.bravo.length) setTimeout(promBravo, 200); } catch (e) {}
    try { cielBande(); } catch (e) {}
    try { ffPlanifie(); } catch (e) {}
    try { if (NATIVE) setTimeout(() => { bmAgenda().catch(() => {}); }, 60); } catch (e) {}
    return r;
  }; }
{ const f = lecRegPeint; lecRegPeint = async function(){
    const r = await f.apply(this, arguments);
    try { $("promChk").checked = promOn(); $("bmChk").checked = bmOn(); $("ffChk").checked = ffOn(); $("ffSt").textContent = NATIVE && (NV || 0) < 42 ? "La fiche flash demande l'appli 0.9.20." : ""; } catch (e) {}
    return r;
  }; }
try {
  $("promChk").onchange = () => { CFG.promOn = $("promChk").checked; saveCfg(); render(); };
  $("bmChk").onchange = () => { CFG.bmOn = $("bmChk").checked; saveCfg(); schedulePushSync(); };
  $("ffChk").onchange = () => { CFG.ffOn = $("ffChk").checked; saveCfg(); FF.sig = ""; ffPlanifie(); };
} catch (e) {}
try {
  const m = document.querySelector("#menu .menu"), s = $("mSet");
  if (m && !$("mCiel")) {
    const mk = (id, t, fn) => { const b = document.createElement("button"); b.id = id; b.textContent = t; b.onclick = () => { hide(); setTimeout(fn, 320); }; m.insertBefore(b, s && s.parentNode === m ? s : null); };
    mk("mParole", "votre parole", () => promFeuille());
    mk("mCiel", "constellation des proches", () => cielOuvre());
  }
} catch (e) {}
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const s = promScore(), o = promOuv(), E = cielEtoiles(), cpt = k => E.filter(x => x.etat === k).length;
      const L = ["", "LOT 76 · PAROLE, BON MOMENT, FICHE FLASH, CIEL",
        `parole : ${promOn() ? "active" : "coupée"} · ${o.filter(p => p.sens === "lui").length} donnée(s), ${o.filter(p => p.sens === "eux").length} reçue(s) en cours · tenues ce mois ${s.t}/${s.n} · relances prévues ${o.filter(p => p.relA).length}`,
        `bon moment : ${bmOn() ? "actif" : "coupé"} · agenda ${Object.entries(BM.ev).map(([d, L]) => d.slice(5) + " " + L.length + " bloc(s)").join(", ") || "non lu"} · nuit ${BM.forme && BM.forme.dort != null ? Math.round(BM.forme.dort / 6) / 10 + " h" : "?"} · « dès que j'ai un moment » ${Object.keys(BM.prevu).length}`,
        `fiche flash : ${ffOn() ? "active" : "coupée"} · appli ${NV || "?"}${(NV || 0) < 42 ? " (il faut la 42)" : ""} · ${ffDonnees().length} personne(s) préparée(s)`,
        `ciel : ${E.length} étoile(s) · brille ${cpt("brille")} · pâlit ${cpt("pâlit")} · s'endort ${cpt("s'endort")} · ${Object.keys(LIENS.p).length} lien(s) suivis · ${Object.keys(LIENS.ex).length} écarté(s)`];
      t += "\n" + L.join("\n");
    } catch (e) {}
    return t;
  }; }
try { if (NATIVE && CAPP) CAPP.addListener("appStateChange", st => { if (st && st.isActive) setTimeout(() => { bmAgenda(Date.now() - BM.at > 3 * 60e3).catch(() => {}); ffPlanifie(); }, 2500); }); } catch (e) {}
setTimeout(() => { try { promMaj(); promBande(); cielBande(); ffPlanifie(); } catch (e) {} }, 1500);


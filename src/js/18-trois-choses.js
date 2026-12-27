/* ======================================================================
   lot 71 · trois choses
   1. les colis ne s'affichent que côté perso (la pastille de l'accueil, les annonces : gardées pour le retour en perso)
   2. côté perso, la bande du haut dit où il dort ou où il est : la nuit d'hôtel ou de BnB notée, sinon un logement
      trouvé dans l'agenda, sinon la ville où il se trouve (loin de la maison) ; « retour jeudi »
   3. les veilles : il dit ce qu'il attend (un mail, un message, un appel, un colis…), le téléphone guette ses notifications
      même Nestor fermé (appli 0.9.17) et prévient à part ; à l'échéance, « toujours rien, je prépare une relance ? »
   ====================================================================== */
/* ---------- 1. colis côté perso ---------- */
{ const f = colisToast; colisToast = function(){ if (typeof SPACE !== "undefined" && SPACE === "pro" && COLIS_NEWS.length) return true; return f.apply(this, arguments); }; }
{ const f = switchSpace; switchSpace = function(sp){ const r = f.apply(this, arguments); if (sp === "perso") setTimeout(() => { try { colisToast(); } catch (e) {} }, 700); return r; }; }

/* ---------- 2. où je dors (côté perso) ---------- */
var SEJ_LOGE = { jour: "", ev: null, at: 0 }, SEJ_ICI = { at: 0, ville: "", km: 0 };
const SEJ_LOGE_RX = /\b(airbnb|bnb|b&b|h[ôo]tel|hotel|g[îi]te|chambres? d.h[ôo]tes?|logement|s[ée]jour|stay|check.?in)\b/i;
function sejRetour(d){
  const t = today(); if (!d) return "";
  if (d === t) return "retour ce soir";
  if (d === jvAjoute(t, 1)) return "retour demain";
  const k = jvEcart(t, d); return k > 0 && k < 7 ? `retour ${JV_JOURS[new Date(d + "T12:00").getDay()]}` : `retour le ${jvJourTxt(d)}`;
}
/* un logement dans l'agenda d'aujourd'hui (réservation Airbnb, hôtel…) */
async function sejLogeAgenda(){
  const t = today();
  if (!gOn() || (SEJ_LOGE.jour === t && Date.now() - SEJ_LOGE.at < 30 * 60e3)) return SEJ_LOGE.ev;
  SEJ_LOGE.jour = t; SEJ_LOGE.at = Date.now();
  let ev = []; try { ev = await gEvents(t); } catch (e) {}
  const e = (ev || []).find(x => !x.tempo && SEJ_LOGE_RX.test(`${x.title || ""} ${x.lieu || ""}`));
  const avant = JSON.stringify(SEJ_LOGE.ev);
  SEJ_LOGE.ev = e ? { nom: String(e.title || "").slice(0, 60), lieu: String(e.lieu || "").slice(0, 160), fin: e.fin || "" } : null;
  if (JSON.stringify(SEJ_LOGE.ev) !== avant) { try { sejBande(); } catch (er) {} }
  return SEJ_LOGE.ev;
}
const sejVilleDe = adr => { const p = String(adr || "").split(",").map(x => x.trim()).filter(Boolean); const v = p.length > 1 ? p[p.length - (/france/i.test(p[p.length - 1]) ? 2 : 1)] : (p[0] || ""); return v.replace(/^\d{5}\s*/, "").slice(0, 40); };
/* la ville où il est, seulement loin de la maison (position arrondie au kilomètre pour la demander) */
async function sejIciVille(){
  if (Date.now() - SEJ_ICI.at < 15 * 60e3) return SEJ_ICI;
  SEJ_ICI.at = Date.now();
  try {
    const m = jvLieu("maison"); if (!m || !m.g) return SEJ_ICI;
    if (NATIVE) { const st = (await jvNative()) >= 6 ? await tn("locState") : null; if (!(st && st.fine)) return SEJ_ICI; }
    const p = await jvPos(); if (!p) return SEJ_ICI;
    const km = jvKm(p, m.g), avant = SEJ_ICI.ville;
    SEJ_ICI.km = km;
    if (km > 5) {
      const r = await fetch(`https://photon.komoot.io/reverse?lat=${p.lat.toFixed(2)}&lon=${p.lon.toFixed(2)}&lang=fr&limit=1`);
      const j = await r.json(), pr = (j && j.features && j.features[0] && j.features[0].properties) || {};
      SEJ_ICI.ville = String(pr.city || pr.town || pr.village || pr.locality || pr.county || "").slice(0, 40);
    } else SEJ_ICI.ville = "";
    if (SEJ_ICI.ville !== avant) { try { sejBande(); } catch (e) {} }
  } catch (e) {}
  return SEJ_ICI;
}
{ const f = sejBande; sejBande = function(){
    const r = f.apply(this, arguments);
    try {
      const b = $("sejB"); if (!b || typeof SPACE === "undefined") return r;
      const t = today();
      setTimeout(() => { sejLogeAgenda().catch(() => {}); if (SPACE === "perso") sejIciVille().catch(() => {}); }, 0);
      const lg = SEJ_LOGE.jour === t ? SEJ_LOGE.ev : null;
      if (SPACE === "pro") {   // côté pro : le logement de l'agenda complète la bande s'il n'y a pas d'hôtel noté
        const n = sejNuitDu(t);
        if (!b.hidden && lg && !(n && n.h) && !b.querySelector(".sejLog")) b.insertAdjacentHTML("beforeend", `<span class="sejS"> · </span><span class="sejLog">${SEJ_LIT}${esc(lg.nom)}</span>`);
        return r;
      }
      const h = new Date().getHours(), x = sejDuJour(t), ce = sejNuitDu(t), hier = sejNuitDu(jvAjoute(t, -1));
      const nuit = h < 12 && hier && hier.h ? hier : (ce && ce.h ? ce : null);
      let html = "", id = "";
      if (nuit) {
        const v = nuit.h.ville || nuit.ville, rr = sejRetour((x || nuit).au);
        html = `${SEJ_LIT}<span>${esc(nuit.h.nom)}</span>${v && busKey(v) !== busKey(nuit.h.nom) ? `<span class="sejS"> · </span><span>${esc(v)}</span>` : ""}${rr ? `<span class="sejS"> · </span><span class="sejJ">${esc(rr)}</span>` : ""}`;
        id = nuit.id;
      } else if (lg) {
        const v = sejVilleDe(lg.lieu), rr = lg.fin && lg.fin > t ? sejRetour(lg.fin) : "";
        html = `${SEJ_LIT}<span>${esc(lg.nom)}</span>${v ? `<span class="sejS"> · </span><span>${esc(v)}</span>` : ""}${rr ? `<span class="sejS"> · </span><span class="sejJ">${esc(rr)}</span>` : ""}`;
        id = "agenda";
      } else if (x && (x.ville || (x.g && x.g.label))) {
        const v = x.ville || sejVilleDe(x.g.label) || x.g.label, rr = sejRetour(x.au);
        html = `${SEJ_PIN}<span>${esc(v)}</span>${rr ? `<span class="sejS"> · </span><span class="sejJ">${esc(rr)}</span>` : ""}`;
        id = x.id;
      } else if (SEJ_ICI.ville && SEJ_ICI.km > 5) {
        html = `${SEJ_PIN}<span>${esc(SEJ_ICI.ville)}</span>`; id = "ici";
      }
      if (!html) { b.hidden = true; return r; }
      b.innerHTML = html; b.dataset.id = id; b.hidden = false;
    } catch (e) {}
    return r;
  }; }
{ const f = sejFeuille; sejFeuille = function(id){
    if (id === "ici") { toast(`tu es à ${SEJ_ICI.ville}`); return; }
    if (id === "agenda") {
      const lg = SEJ_LOGE.ev; if (!lg) return;
      const url = "https://waze.com/ul?navigate=yes&q=" + encodeURIComponent(lg.lieu || lg.nom);
      toast(lg.nom, "Waze", () => { if (NATIVE) tn("openUrl", { url }); else window.open(url, "_blank"); }, 6000); return;
    }
    return f.apply(this, arguments);
  }; }

/* ---------- 3. les veilles ---------- */
var VEIL = { L: LS.get("copilote_veilles", []) || [], plein: true, acces: true, sync: 0, vus: LS.get("copilote_veil_vus", {}) || {} };
/* lot 72 : au trait fin, comme le lit et l'épingle de la bande des déplacements */
const veilSvg = d => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true">${d}</svg>`;
const VEIL_SAB = veilSvg('<path d="M7 3.5h10M7 20.5h10M8.2 3.5v2.4c0 2.2 3.8 4 3.8 6.1s-3.8 3.9-3.8 6.1v2.4M15.8 3.5v2.4c0 2.2-3.8 4-3.8 6.1s3.8 3.9 3.8 6.1v2.4"/><path d="M10.2 18.6h3.6"/>');
const VEIL_IC = {
  mail: veilSvg('<rect x="3.5" y="5.8" width="17" height="12.4" rx="2.2"/><path d="M4.2 7.2l7.8 5.8 7.8-5.8"/>'),
  message: veilSvg('<path d="M4.5 7a2.5 2.5 0 0 1 2.5-2.5h10A2.5 2.5 0 0 1 19.5 7v7a2.5 2.5 0 0 1-2.5 2.5h-6.5L6 20v-3.5H7A2.5 2.5 0 0 1 4.5 14z"/>'),
  appel: veilSvg('<path d="M6.6 3.6h2.9l1.5 3.9-2 1.4a10.5 10.5 0 0 0 6.1 6.1l1.4-2 3.9 1.5v2.9a2 2 0 0 1-2.2 2A16.5 16.5 0 0 1 4.6 5.8a2 2 0 0 1 2-2.2z"/>'),
  colis: veilSvg('<path d="M3.8 7.6L12 3.6l8.2 4v8.8L12 20.4l-8.2-4z"/><path d="M3.8 7.6l8.2 4 8.2-4M12 11.6v8.8M7.9 5.6l8.2 4"/>'),
  autre: VEIL_SAB
};
const veilNom = v => String((v && v.quoi) || "").trim() || "ce que tu attendais";
const veilEnCours = () => (VEIL.L || []).filter(v => v.etat === "attente");
const veilArrivees = () => (VEIL.L || []).filter(v => v.etat === "arrive" && v.arrive && !v.vu && Date.now() - v.arrive.t < 36 * 3600e3);
async function veilNv(){ try { return await repNv(); } catch (e) { return 0; } }
async function veilSync(force){
  if (!NATIVE || (!force && Date.now() - VEIL.sync < 4000)) { veilBande(); return VEIL.L; }
  VEIL.sync = Date.now();
  if ((await veilNv()) < 39) { veilBande(); return VEIL.L; }
  try {
    const r = await tn("veilles");
    if (r && Array.isArray(r.liste)) {
      const avant = new Set(veilArrivees().map(v => v.id));
      VEIL.L = r.liste; VEIL.plein = r.pleinEcran !== false; VEIL.acces = r.notifAccess !== false;
      LS.set("copilote_veilles", VEIL.L);
      const neuves = veilArrivees().filter(v => !avant.has(v.id) && !VEIL.vus[v.id]);
      if (neuves.length && document.visibilityState === "visible") { const v = neuves[0]; toast(`✦ c'est arrivé : ${veilNom(v)}`, "voir", () => veilArrivee(v.id, false), 9000); }
    }
  } catch (e) {}
  veilBande();
  return VEIL.L;
}
/* une échéance dite par Claude ou tapée : AAAA-MM-JJ (18 h ce jour-là) ou AAAA-MM-JJ HH:MM */
function veilEcheance(s){
  const m = String(s || "").match(/^(\d{4}-\d{2}-\d{2})(?:[ T](\d{1,2}):(\d{2}))?/); if (!m) return 0;
  const d = new Date(`${m[1]}T${m[2] ? String(m[2]).padStart(2, "0") + ":" + m[3] : "18:00"}:00`).getTime();
  return d > Date.now() ? d : 0;
}
async function veilAjoute(x){
  const quoi = String(x.quoi || "").trim().slice(0, 120); if (!quoi) return null;
  if (!NATIVE || (await veilNv()) < 39) { toast("La veille demande l'appli 0.9.17."); return null; }
  const type = ["mail", "message", "appel", "colis", "autre"].includes(x.type) ? x.type : "autre";
  const arr = a => (Array.isArray(a) ? a : String(a || "").split(/[,;]/)).map(z => String(z || "").trim()).filter(Boolean).slice(0, 6);
  const v = { id: "v" + uid().replace(/[^A-Za-z0-9]/g, "").slice(0, 14), quoi, type, qui: arr(x.qui), mots: arr(x.mots), jusqu: veilEcheance(x.jusqu_au), sp: SPACE };
  if (!v.qui.length && !v.mots.length && type !== "colis") v.mots = arr(quoi.split(/\s+/).filter(w => w.length > 3).slice(-2));   // trop large sinon : on garde au moins deux mots
  let r = null; try { r = await tn("veilleAjoute", { v }); } catch (e) {}
  await veilSync(true);
  if (r && r.id) setTimeout(() => toast(`je guette ${quoi}${v.jusqu ? " · jusqu'à " + veilQuand(v.jusqu) : ""}`, "annuler", () => veilEtat(r.id, "annule")), 600);
  if (!VEIL.acces) setTimeout(() => toast("pour guetter, Nestor doit lire les notifications", "autoriser", () => tn("openNotifAccess").catch(() => {}), 8000), 4000);
  return r;
}
function veilApply(x){
  x = x || {};
  if (x.action === "arreter") {
    const k = busKey(x.quoi || ""), v = veilEnCours().find(z => k && (busKey(z.quoi).includes(k) || k.includes(busKey(z.quoi)))) || (!k && veilEnCours().length === 1 ? veilEnCours()[0] : null);   // lot 1 : un nom qui ne correspond à rien n'annule rien
    if (v) veilEtat(v.id, "annule");
    return;
  }
  veilAjoute(x);
}
async function veilEtat(id, etat){ try { await tn("veilleEtat", { id, etat }); } catch (e) {} await veilSync(true); }
function veilQuand(t){
  if (!t) return ""; const d = new Date(t), j = ymd(d), hh = `${d.getHours()}h${d.getMinutes() ? pad(d.getMinutes()) : ""}`;
  return j === today() ? hh : j === jvAjoute(today(), 1) ? "demain " + hh : `${JV_JOURS[d.getDay()]} ${hh}`;
}
/* la bande, sous celle des déplacements : ce qui est arrivé (en doré), sinon ce qu'il attend */
function veilBande(){
  try {
    let b = $("veilB");
    if (!b) { const p = $("point"); if (!p) return; b = document.createElement("button"); b.id = "veilB"; b.className = "veilB"; b.hidden = true; p.parentNode.insertBefore(b, p); b.onclick = () => { const a = veilArrivees().filter(v => jourVue() || (v.sp || "perso") === SPACE); if (a.length === 1) veilArrivee(a[0].id, false); else veilFeuille(); }; }
    const sp = typeof SPACE !== "undefined" ? SPACE : "perso";
    const ar = veilArrivees().filter(v => jourVue() || (v.sp || "perso") === sp), en = veilEnCours().filter(v => jourVue() || (v.sp || "perso") === sp);
    if (!ar.length && !en.length) { b.hidden = true; return; }
    b.classList.toggle("ar", !!ar.length);
    b.innerHTML = ar.length ? `${VEIL_SAB}c'est arrivé : ${ar.map(v => esc(veilNom(v))).join(", ")}`
      : `${VEIL_SAB}en attente <span class="sejS">·</span> ${en.slice(0, 3).map(v => esc(veilNom(v))).join(' <span class="sejS">·</span> ')}${en.length > 3 ? ` <span class="sejS">·</span> +${en.length - 3}` : ""}`;
    b.hidden = false;
    const sej = $("sejB"); if (sej && sej.nextSibling !== b) sej.parentNode.insertBefore(b, sej.nextSibling);
  } catch (e) {}
}
/* la liste : ce qu'il attend, ce qui est arrivé ; ajouter d'une phrase */
async function veilFeuille(){
  await veilSync(true);
  let sh = $("veilSh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "veilSh"; document.body.appendChild(sh); }
  const nv = await veilNv(), t0 = Date.now() - 3 * 864e5;
  const L = (VEIL.L || []).filter(v => v.etat === "attente" || ((v.etat === "arrive" || v.etat === "expire") && (v.arrive ? v.arrive.t : v.cree) > t0)).sort((a, b) => (a.etat === "arrive" ? 0 : 1) - (b.etat === "arrive" ? 0 : 1) || (b.cree || 0) - (a.cree || 0));
  const ligne = v => {
    const ar = v.etat === "arrive" && v.arrive;
    const sous = ar ? `arrivé ${veilQuand(v.arrive.t)}${v.arrive.app ? " · " + esc(v.arrive.app) : ""}` : v.etat === "expire" ? "expirée" : `depuis ${veilQuand(v.cree)}${v.jusqu ? " · jusqu'à " + veilQuand(v.jusqu) : ""}`;
    return `<div class="veilL${ar ? " ar" : ""}">${VEIL_IC[v.type] || VEIL_SAB}<div class="tx"><b>${esc(veilNom(v))}</b><span class="small">${sous}</span></div><button data-vid="${esc(v.id)}" data-a="${ar ? "voir" : v.etat === "attente" ? "stop" : "oublie"}">${ar ? "voir" : v.etat === "attente" ? "arrêter" : "ok"}</button></div>`;
  };
  sh.innerHTML = `<div class="lab">Mes veilles</div>
    ${nv < 39 && NATIVE ? `<p class="small">Le téléphone ne peut guetter qu'avec l'appli 0.9.17 : installe-la quand Nestor la propose.</p>` : ""}
    ${L.length ? L.map(ligne).join("") : `<p class="small" style="margin:0 0 6px">Rien en attente. Dis à Nestor ce que tu attends : « j'attends le mail de Thomas pour le devis », « préviens-moi quand le colis Amazon arrive », « j'attends l'appel de la Clinique avant jeudi ».</p>`}
    <textarea id="veilIn" rows="2" placeholder="J'attends…" style="margin-top:12px"></textarea>
    <div class="lnRepB" style="margin-top:10px"><button id="veilGo">guetter</button>${nv >= 39 ? `<button id="veilEssai" class="cote">essayer la notification</button>` : ""}${nv >= 39 && !VEIL.plein ? `<button id="veilPlein" class="cote">autoriser le plein écran</button>` : ""}</div>
    <p class="small" style="margin-top:12px">Quand c'est arrivé : un son à part, même en silencieux, en grand sur l'écran verrouillé, et Nestor le dit en voiture. À l'échéance, s'il n'y a rien : une relance à préparer.</p>`;
  sh.querySelectorAll("button[data-vid]").forEach(b => b.onclick = async () => {
    const id = b.dataset.vid, a = b.dataset.a;
    if (a === "voir") { hide(); setTimeout(() => veilArrivee(id, false), 380); return; }
    if (a === "stop") { if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ?"; return; } await veilEtat(id, "annule"); veilFeuille(); return; }
    await veilEtat(id, "fini"); veilFeuille();
  });
  $("veilGo").onclick = async () => {
    const tx = $("veilIn").value.trim(); if (!tx) return;
    $("veilGo").textContent = "…";
    const x = await veilComprend(tx);
    if (x && x.quoi) { await veilAjoute(x); veilFeuille(); } else { $("veilGo").textContent = "guetter"; toast("je n'ai pas compris ce qu'il faut guetter"); }
  };
  if ($("veilEssai")) $("veilEssai").onclick = () => { tn("veilleEssai").catch(() => {}); toast("essai envoyé : écoute"); };
  if ($("veilPlein")) $("veilPlein").onclick = () => tn("veillePleinEcran").catch(() => {});
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  show("veilSh");
}
/* une phrase → une veille (Haiku), pour la liste */
async function veilComprend(tx){
  if (!CFG.key) return { quoi: tx.replace(/^j['’]attends\s+/i, "").slice(0, 120), type: "autre", mots: tx.split(/\s+/).filter(w => w.length > 3).slice(-3) };
  const sys = `Il dit ce qu'il attend. Réponds UNIQUEMENT en JSON : {"quoi":"…","type":"mail|message|appel|colis|autre","qui":["…"],"mots":["…"],"jusqu_au":"AAAA-MM-JJ ou AAAA-MM-JJ HH:MM ou vide"}
- quoi : court, comme on le dirait (« le mail de Thomas pour le devis », « le colis Amazon »).
- qui : le nom tel qu'il s'affichera (prénom nom, ou l'entreprise), vide pour un colis.
- mots : 1 à 4 mots distinctifs (sujet, marchand, transporteur) seulement s'ils sont dits.
- jusqu_au : seulement si une échéance est dite. Aujourd'hui : ${today()} (${JV_JOURS[new Date().getDay()]}).`;
  try { const t = await claudeText(sys, tx, 300); const m = String(t || "").match(/\{[\s\S]*\}/); return m ? JSON.parse(m[0]) : null; } catch (e) { return null; }
}
/* « Monsieur, c'est arrivé » : le résumé, la suite proposée ; ou « toujours rien » : la relance */
async function veilArrivee(id, relance){
  await veilSync(true);
  const v = (VEIL.L || []).find(z => z.id === id);
  if (!v) { toast("cette veille n'existe plus"); return; }
  VEIL.vus[id] = Date.now(); LS.set("copilote_veil_vus", VEIL.vus);
  let sh = $("veilASh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "veilASh"; document.body.appendChild(sh); }
  const a = v.arrive, arrive = v.etat === "arrive" && a;
  const conv = veilConv(v);
  if (arrive) {
    try { tn("veilleVu", { id }).catch(() => {}); } catch (e) {}
    const tel = veilTel(v);
    sh.innerHTML = `<div class="lab">${esc(tuD("c'est arrivé"))}</div><p style="font-size:18px;line-height:1.35;margin:0 0 4px">${esc(veilNom(v))}</p>
      <p class="small" style="margin:0">${esc(a.app || "")} · ${veilQuand(a.t)}</p>
      <div class="veilX">${esc([a.titre, a.texte].filter(Boolean).join("\n"))}</div>
      <p class="veilR" id="veilRes">${CFG.key ? "…" : ""}</p>
      <div class="lnRepB" id="veilAct"><button data-k="ouvrir">Ouvrir ${esc(a.app || "")}</button>${conv ? `<button data-k="repondre">Répondre</button>` : ""}${tel ? `<button data-k="tel">Rappeler</button>` : ""}<button data-k="bon">C'est bon</button><button data-k="pasca" class="cote">Pas ça, continuer à guetter</button></div>`;
    sh.querySelectorAll("#veilAct button").forEach(b => b.onclick = async () => {
      const k = b.dataset.k;
      if (k === "ouvrir") { const r = await tn("veilleOuvrir", { id }).catch(() => null); if (!(r && r.ok)) toast("la notification n'est plus là"); }
      else if (k === "repondre") { hide(); const nv = await veilNv(); if (nv >= 41) tn("repOuvrir", { id: conv.id, texte: "" }); else if (nv >= 38) tn("ouvrirMessages", { conv: conv.id }).catch(() => {}); else repOuvre(conv, null); }
      else if (k === "tel") { location.href = "tel:" + tel; }
      else if (k === "bon") { hide(); await veilEtat(id, "fini"); }
      else if (k === "pasca") { hide(); await veilEtat(id, "attente"); toast(`je continue à guetter ${veilNom(v)}`); }
      else if (k === "tache") { const x = VEIL_ANA[id] && VEIL_ANA[id].tache; if (x) { jvAddTask({ t: x.titre, date: /^\d{4}-\d{2}-\d{2}$/.test(x.date || "") ? x.date : null, heure: /^\d{1,2}:\d{2}$/.test(x.heure || "") ? x.heure.padStart(5, "0") : null, sp: v.sp }); toast("noté : " + x.titre); b.remove(); } }
    });
    document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
    show("veilASh");
    veilResume(v).then(o => {
      const el = $("veilRes"); if (!el || !o) { if (el) el.textContent = ""; return; }
      el.textContent = [o.resume, o.suite].filter(Boolean).join(" ");
      if (o.tache && o.tache.titre && $("veilAct") && !$("veilAct").querySelector("[data-k=tache]")) {
        const b = document.createElement("button"); b.dataset.k = "tache"; b.textContent = "En faire une tâche";
        b.onclick = () => { jvAddTask({ t: o.tache.titre, date: /^\d{4}-\d{2}-\d{2}$/.test(o.tache.date || "") ? o.tache.date : null, heure: /^\d{1,2}:\d{2}$/.test(o.tache.heure || "") ? o.tache.heure.padStart(5, "0") : null, sp: v.sp }); toast("noté : " + o.tache.titre); b.remove(); };
        $("veilAct").insertBefore(b, $("veilAct").querySelector("[data-k=bon]"));
      }
    });
    return;
  }
  // toujours rien
  sh.innerHTML = `<div class="lab">Toujours rien</div><p style="font-size:18px;line-height:1.35;margin:0 0 4px">${esc(veilNom(v))}</p>
    <p class="small" style="margin:0">${v.etat === "attente" ? `je guette depuis ${veilQuand(v.cree)}${v.jusqu ? " · échéance " + veilQuand(v.jusqu) : ""}` : "cette veille est terminée"}</p>
    <textarea class="veilT" id="veilRel" placeholder="la relance…" ${relance ? "" : "hidden"}></textarea>
    <div class="lnRepB" id="veilAct" style="margin-top:12px"><button data-k="prep">Préparer une relance</button><button data-k="jour">Encore un jour</button><button data-k="stop" class="cote">Arrêter la veille</button></div>`;
  const act = sh.querySelector("#veilAct");
  const envoi = () => {
    const tx = $("veilRel").value.trim(); if (!tx) return;
    const mail = (v.qui || []).find(q => /@/.test(q));
    if (conv) { hide(); veilNv().then(nv => { if (nv >= 41) { tn("repOuvrir", { id: conv.id, texte: tx }); toast("texte copié : colle-le dans la conversation"); } else tn("ouvrirMessages", { conv: conv.id, texte: tx }).catch(() => {}); }); }
    else if (v.type === "mail") { hide(); location.href = `mailto:${mail ? encodeURIComponent(mail) : ""}?body=${encodeURIComponent(tx)}`; }
    else { try { navigator.clipboard.writeText(tx); } catch (e) {} toast("relance copiée"); }
  };
  const prep = async () => {
    const ta = $("veilRel"); ta.hidden = false; ta.value = "…";
    ta.value = (await veilRelance(v, conv)) || "";
    const b = act.querySelector("[data-k=prep]"); b.textContent = conv ? "Ouvrir la conversation" : v.type === "mail" ? "Ouvrir un mail" : "Copier"; b.dataset.k = "envoi";
  };
  act.onclick = async e => {
    const b = e.target.closest("button[data-k]"); if (!b) return;
    const k = b.dataset.k;
    if (k === "prep") prep();
    else if (k === "envoi") envoi();
    else if (k === "jour") { hide(); try { await tn("veilleProlonge", { id, heures: 24 }); } catch (er) {} await veilSync(true); toast("encore un jour de veille"); }
    else if (k === "stop") { hide(); await veilEtat(id, "annule"); }
  };
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  show("veilASh");
  if (relance) prep();
}
/* la conversation du Hub qui va avec (un message ou un texto de cette personne) */
function veilConv(v){
  try {
    const L = REP.convs || [], qs = (v.qui || []).map(q => repN(q)).filter(Boolean);
    const a = v.arrive;
    if (a && /whatsapp|messages|snapchat/i.test(a.app || "")) { const k = repN(a.titre); const c = L.find(x => repN(x.nom) === k); if (c) return c; }
    if (!qs.length || !["message", "appel"].includes(v.type)) return null;
    return L.find(c => qs.some(q => repN(c.nom).includes(q) || q.includes(repN(c.nom)))) || null;
  } catch (e) { return null; }
}
/* un numéro à rappeler : l'appel manqué, ou un contact connu */
function veilTel(v){
  const a = v.arrive || {}, d = `${a.titre || ""} ${a.texte || ""}`.match(/(?:\+33|0)[\s.]?[1-9](?:[\s.]?\d{2}){4}/);
  if (d) return d[0].replace(/[^\d+]/g, "");
  if (v.type !== "appel" && v.type !== "message") return "";
  try { for (const q of v.qui || []) { for (const sp of ["pro", "perso"]) { const txt = sp === SPACE ? CFG.contacts : ((CFG.sp && CFG.sp[sp]) || {}).contacts; for (const c of parseContactsTxt(txt)) if (c.phone && norm(c.name).split(" ")[0] === norm(q).split(" ")[0]) return c.phone; } } } catch (e) {}
  return "";
}
var VEIL_ANA = LS.get("copilote_veil_ana", {}) || {};
async function veilResume(v){
  if (VEIL_ANA[v.id] && VEIL_ANA[v.id].h === (v.arrive && v.arrive.h)) return VEIL_ANA[v.id];
  if (!CFG.key || !v.arrive) return null;
  const a = v.arrive;
  const sys = `Tu es Nestor, majordome de ${myName()}, tutoiement, ton sobre, jamais « monsieur ». Il attendait : « ${veilNom(v)} ». Voici la notification arrivée (${a.app || "appli"}). Réponds UNIQUEMENT en JSON : {"resume":"…","suite":"…","tache":{"titre":"…","date":"AAAA-MM-JJ ou vide","heure":"HH:MM ou vide"} ou null}
- resume : une phrase, l'essentiel (« Thomas valide le devis. »). N'invente rien au-delà du texte.
- suite : une courte proposition de suite (répondre, rappeler, noter une date), ou vide.
- tache : seulement si le message demande une action datée ou un rendez-vous. Aujourd'hui : ${today()}.`;
  try {
    const t = await claudeText(sys, `${a.titre || ""}\n${a.texte || ""}`.slice(0, 1500), 300);
    const m = String(t || "").match(/\{[\s\S]*\}/); const o = m ? JSON.parse(m[0]) : null;
    if (o && l1Piege((a.titre || "") + " " + (a.texte || ""))) { o.tache = null; o.suite = ""; l1PiegeNote(a.app, ""); }   // lot 1
    if (o) { o.h = a.h; VEIL_ANA[v.id] = o; const ks = Object.keys(VEIL_ANA); ks.slice(0, Math.max(0, ks.length - 30)).forEach(k => delete VEIL_ANA[k]); LS.set("copilote_veil_ana", VEIL_ANA); }
    return o;
  } catch (e) { return null; }
}
async function veilRelance(v, conv){
  if (!CFG.key) return `Bonjour, je me permets de revenir vers vous au sujet de ${veilNom(v).replace(/^(le|la|les|l['’]|un|une)\s+/i, "")}. Merci !`;
  let style = "";
  if (conv) { try { const f = await tn("fil", { id: conv.id }); const m = ((f && f.m) || []).filter(o => o.moi).slice(-6).map(o => "« " + o.x + " »"); if (m.length) style = "\nSes propres messages à cette personne, pour le ton (tutoiement ou vouvoiement, longueur) :\n" + m.join("\n"); } catch (e) {} }
  const sys = `Écris la relance que ${myName()} enverrait lui-même (pas Nestor) : il attend « ${veilNom(v)} »${v.qui && v.qui.length ? " de " + v.qui.join(", ") : ""} et n'a toujours rien. Courte (1 à 3 phrases), polie, naturelle, sans reproche. ${conv ? "C'est un message (texto ou WhatsApp)." : v.type === "mail" ? "C'est un mail : pas d'objet, juste le corps, avec une formule simple." : ""} Vouvoiement si tu ne sais pas.${style}
Réponds seulement par le texte de la relance.`;
  try { return String(await claudeText(sys, "La relance :", 250) || "").trim().replace(/^["«]\s*|\s*["»]$/g, ""); } catch (e) { return ""; }
}
/* l'outil de Nestor et ses consignes */
var JV_VEIL_TOOLS = [{ name: "veiller", description: "Une veille : il attend quelque chose d'important (un mail, un message, un appel, un colis, une réponse, une livraison…) et veut être prévenu d'une façon à part dès que ça arrive. Le téléphone guette ses notifications. Aussi pour arrêter une veille. Ajouté tout de suite, il peut annuler.",
  input_schema: { type: "object", properties: {
    action: { type: "string", enum: ["ajouter", "arreter"], description: "ajouter par défaut" },
    quoi: { type: "string", description: "ce qu'il attend, court, comme on le dirait : « le mail de Thomas pour le devis », « le colis Amazon », « l'appel de la Clinique »" },
    type: { type: "string", enum: ["mail", "message", "appel", "colis", "autre"], description: "message = texto, WhatsApp, Snapchat…" },
    qui: { type: "array", items: { type: "string" }, description: "de qui : le nom tel qu'il s'affichera dans la notification (« Paul Martin », « Clinique »), ou un numéro ; vide pour un colis" },
    mots: { type: "array", items: { type: "string" }, description: "1 à 4 mots distinctifs seulement s'il les donne (sujet, marchand, transporteur, n° de commande) ; vide pour un mail ou un message d'une personne sans sujet précis" },
    jusqu_au: { type: "string", description: "échéance seulement si elle est dite : AAAA-MM-JJ ou AAAA-MM-JJ HH:MM" } }, required: ["quoi"] } }];
try { if (!JV_AGENTS.secretaire.outils.includes("veiller")) JV_AGENTS.secretaire.outils.push("veiller"); } catch (e) {}
function jvSysVeil(){
  return "\n\nCe qu'il attend (les veilles)\n- S'il dit qu'il attend quelque chose d'important (un mail, un message, un appel, un colis, une réponse) ou demande d'être prévenu quand ça arrive, appelle veiller (pas noter, pas proposer_rappel). Une phrase suffit : « Je guette le mail de Thomas. »\n- qui = le nom tel qu'il s'affichera (prénom et nom, ou l'entreprise). mots seulement s'il donne un sujet ou un marchand. Pour arrêter : veiller avec action arreter.\n- Le <contexte> liste ce qu'il attend déjà : n'en recrée pas.";
}
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + jvSysVeil(); }; }
{ const f = cvContexte; cvContexte = async function(){
    let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
    try {
      const en = veilEnCours(), ar = veilArrivees();
      if (en.length || ar.length) c += "\nSes veilles (ce qu'il attend) :\n" + en.map(v => `- en attente : ${veilNom(v)}${v.jusqu ? " (échéance " + veilQuand(v.jusqu) + ")" : ""}`).concat(ar.map(v => `- arrivé ${veilQuand(v.arrive.t)} : ${veilNom(v)}`)).join("\n");
    } catch (e) {}
    return c;
  }; }
/* copilote://veille?id=…(&relance=1) : la notification d'une veille */
{ const f = appUrl; appUrl = function(url){
    let u = null; try { u = new URL(url); } catch (e) {}
    const what = u ? (u.host || u.pathname.replace(/^\/+/, "")).toLowerCase() : "";
    if (what === "veille") { const id = (u.searchParams.get("id") || "").replace(/[^A-Za-z0-9_-]/g, ""); const rel = u.searchParams.get("relance") === "1"; if (id) setTimeout(() => veilArrivee(id, rel), 350); return; }
    return f.apply(this, arguments);
  }; }
{ const f = render; render = function(){ const r = f.apply(this, arguments); try { veilBande(); } catch (e) {} return r; }; }
try { TN.addListener("veille", () => { veilSync(true); }); } catch (e) {}
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "visible") veilSync(false); });
setTimeout(() => { veilSync(true); }, 1500);

/* ======================================================================
   lot 73 · doublons fusionnés ; « j'attends qu'il me relance » ; « suivant mes dispos » ; la voix dès la première virgule
   ====================================================================== */
/* ---------- les doublons ---------- */
const JV_VIDES = new Set(["pour", "avec", "dans", "chez", "sur", "les", "des", "une", "aux", "faire", "voir", "aller", "mardi", "lundi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche"]);
const jvMotsT = t => new Set(busKey(t || "").split(" ").filter(w => w.length > 3 && !JV_VIDES.has(w)));
/* deux titres qui parlent de la même chose (même jour) */
function jvProche(a, b){
  if (!a || !b || a.id === b.id || (a.due || "") !== (b.due || "") || !a.due) return 0;
  if (a.time && b.time && a.time !== b.time) return 0;
  const A = jvMotsT(a.title), B = jvMotsT(b.title); if (!A.size || !B.size) return busKey(a.title) === busKey(b.title) ? 1 : 0;
  let n = 0; A.forEach(w => { if (B.has(w)) n++; });
  const r = n / Math.min(A.size, B.size);
  return n >= Math.min(2, Math.min(A.size, B.size)) && r >= .6 ? r + n / 100 : 0;
}
const jvMemeChose = (a, b) => jvProche(a, b) > 0;
/* garde la plus complète (heure, lieu, note), y verse ce que les autres avaient en plus, retire les autres (et leur agenda) */
async function jvFusionne(sp, ids){
  let st = spaceState(sp);
  let L = ids.map(id => st.items.find(o => o.id === id && !o.done)).filter(Boolean);
  if (L.length < 2) return null;
  const autres = L.filter(o => !/^(?:Départ à|Pars pour)(?=\s)/.test(o.title || "")); if (autres.length >= 2) L = autres; else if (autres.length === 1) return null;   // lot 89 : un rappel de départ n'est pas un doublon
  const score = o => (o.time ? 4 : 0) + (o.place ? 2 : 0) + (o.note ? 1 : 0) + (o.cat === "rdv" ? 2 : 0);
  const garde = L.slice().sort((a, b) => score(b) - score(a) || (a.created || 0) - (b.created || 0))[0];
  const avant = JSON.parse(JSON.stringify(garde)), retires = [];
  for (const o of L) {
    if (o === garde) continue;
    const notes = [garde.note, o.note].map(z => String(z || "").trim()).filter(Boolean);
    if (o.title && busKey(o.title) !== busKey(garde.title)) notes.push(o.title);   // rien ne se perd : le titre de chaque doublon reste en note
    garde.note = [...new Set(notes.flatMap(z => z.split(" · ")))].filter(z => busKey(z) !== busKey(garde.title)).join(" · ").slice(0, 900);
    if (!garde.due && o.due) { garde.due = o.due; if (!garde.time && o.time) garde.time = o.time; }
    ["place", "ch", "conv", "convNom", "convApp", "mail", "lien", "url", "tel", "placeLat", "placeLng"].forEach(k => { if (!garde[k] && o[k]) garde[k] = o[k]; });
    if (!garde.time && o.time && o.due === garde.due) garde.time = o.time;
    if (+o.u > +(garde.u || 0)) garde.u = o.u;
    retires.push(JSON.parse(JSON.stringify(o)));
    st.items = st.items.filter(z => z.id !== o.id);
    try { await calDel(o); } catch (e) {}
  }
  putSpace(sp, st);
  st = spaceState(sp); const g = st.items.find(o => o.id === garde.id); if (g) { try { await calSync(g); } catch (e) {} putSpace(sp, st); }
  try { render(); } catch (e) {}
  schedulePushSync();
  const t = `${garde.title} (${jvQuandT(garde)}) · ${retires.length + 1} entrées → 1`;
  JV.view.push({ r: "p", k: "modif", act: "fusionner", st: "ok", auto: true, sp, tid: garde.id, t, avant, retires, bus: [] });
  JV.notes.push(`fusionné : « ${t} »`);
  return { fait: "fusionné : " + t, garde: garde.title };
}
async function jvFusionTool(x){
  let L = [];
  if (Array.isArray(x.ids) && x.ids.length >= 2) L = x.ids.map(id => jvTrouveTache({ id })[0]).filter(Boolean);
  else L = jvTrouveTache(x);
  if (L.length < 2) return { erreur: "il faut au moins deux entrées", conseil: "cherche-les avec l'outil taches (il donne les id) puis rappelle avec ids" };
  const sp = L[0].sp;
  if (L.some(o => o.sp !== sp)) return { erreur: "les entrées sont dans deux espaces (pro et perso)", liste: L.map(({ i, sp }) => `id=${i.id} · ${sp} · ${i.title}`) };
  const r = await jvFusionne(sp, L.map(o => o.i.id));
  return r || { erreur: "rien à fusionner" };
}
/* quand il note une chose qui existe déjà ce jour-là : Nestor le signale, et fusionne d'un geste */
{ const f = jvNoterApply; jvNoterApply = function(){
    const av = {}; ["perso", "pro"].forEach(sp => { av[sp] = new Set((spaceState(sp).items || []).map(o => o.id)); });
    const r = f.apply(this, arguments);
    try {
      for (const sp of ["perso", "pro"]) {
        const tous = (spaceState(sp).items || []).filter(o => !o.done);
        const neufs = tous.filter(o => !av[sp].has(o.id)), anciens = tous.filter(o => av[sp].has(o.id));
        for (const n of neufs) {
          const d = anciens.map(o => [o, jvProche(n, o)]).filter(x => x[1] > 0).sort((x, y) => y[1] - x[1]).map(x => x[0])[0]; if (!d) continue;   // le plus proche
          setTimeout(() => toast(`« ${d.title} » existe déjà ${jvQuandT(d)}`, "fusionner", () => { jvFusionne(sp, [d.id, n.id]).then(z => { if (z) toast("fusionné"); }); }, 9000), 900);
          break;
        }
      }
    } catch (e) {}
    return r;
  }; }

/* ---------- « j'attends qu'il me relance » : la tâche attend avec la veille, et revient quand il écrit ---------- */
var VEIL_TACHES = LS.get("copilote_veil_taches", {}) || {};
try {
  JV_VEIL_TOOLS[0].input_schema.properties.tache = { type: "string", description: "S'il attend que cette personne le relance ou revienne vers lui avant de faire une tâche : l'id de cette tâche (donné par <contexte> ou l'outil taches). Elle est mise de côté sans date et revient d'elle-même quand la personne écrit." };
} catch (e) {}
{ const f = veilAjoute; veilAjoute = async function(x){
    const r = await f.apply(this, arguments);
    try {
      const tid = x && String(x.tache || "").trim();
      if (r && r.id && tid) {
        const L = jvTrouveTache({ id: tid });
        if (L.length) {
          const { i, sp } = L[0], st = spaceState(sp), o = st.items.find(z => z.id === i.id);
          VEIL_TACHES[r.id] = { id: o.id, sp, due: o.due || "", time: o.time || "", titre: o.title, t: Date.now() };
          LS.set("copilote_veil_taches", VEIL_TACHES);
          o.due = null; o.time = null; o.notified = false;
          putSpace(sp, st);
          const s2 = spaceState(sp), o2 = s2.items.find(z => z.id === i.id); if (o2) { try { await calSync(o2); } catch (e) {} putSpace(sp, s2); }
          try { render(); } catch (e) {}
          schedulePushSync();
          setTimeout(() => toast(`« ${o.title} » attend sa relance`), 2200);
        }
      }
    } catch (e) {}
    return r;
  }; }
/* la veille est arrivée : la tâche revient aujourd'hui ; arrêtée : elle reste sans date */
function veilTachesRevient(){
  let change = false;
  for (const vid of Object.keys(VEIL_TACHES)) {
    const v = (VEIL.L || []).find(z => z.id === vid), lien = VEIL_TACHES[vid];
    if (v && v.etat === "attente") continue;
    if (!v && Date.now() - (lien.t || 0) < 45 * 864e5) continue;   // pas encore dans la liste du téléphone : on attend
    if (v && (v.etat === "arrive" || v.etat === "fini") && v.arrive) {
      const st = spaceState(lien.sp), o = st.items.find(z => z.id === lien.id && !z.done);
      if (o) { o.due = today(); o.time = null; o.notified = false; putSpace(lien.sp, st); toast(`${veilNom(v)} : « ${o.title} » revient aujourd'hui`); }
    }
    delete VEIL_TACHES[vid]; change = true;
  }
  if (change) { LS.set("copilote_veil_taches", VEIL_TACHES); try { render(); } catch (e) {} schedulePushSync(); }
}
{ const f = veilSync; veilSync = async function(){ const r = await f.apply(this, arguments); try { if (Object.keys(VEIL_TACHES).length && VEIL.sync) veilTachesRevient(); } catch (e) {} return r; }; }
function jvSysRelance(){
  return "\n\nCe qui attend quelqu'un\n- S'il dit qu'il attend que quelqu'un le relance ou revienne vers lui avant de faire une tâche (« j'attends qu'il me relance », « je réponds quand il revient vers moi ») : appelle veiller (type message ou mail selon le canal, qui = la personne) avec tache = l'id de la tâche. Elle est mise de côté sans date et revient d'elle-même quand la personne écrit. Ne la déplace pas à une date.\n- S'il dit qu'il le fera « suivant ses dispos », « au feeling », « quand j'aurai le temps », ou qu'il n'a pas d'idée de date : la tâche reste sans date ni heure (due vide), et ne lui redemande pas de date.";
}
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + jvSysRelance(); }; }

/* ---------- lot localisation · où il est, où il dort, d'où il part
   Position gardée (au plus toutes les 15 min dans l'appli, sur demande dans le navigateur), déplacement déclaré avec heure de retour,
   point de départ du jour (baseDu), durées (jusqua / journee), vrais déplacements seulement (deplacement), trajets depuis le bon endroit.
   Les lieux et la position restent dans le téléphone ; Claude ne reçoit que le nom du lieu. */
var LOC_LS = "copilote_loc", LOC_LOIN_LS = "copilote_loc_loin", LOC_Q_LS = "copilote_loc_q", LOC_MSG = new Map();
const LOC_MOMENTS = { matin: "09:00", midi: "12:00", "apres-midi": "14:00", soir: "18:30" };
const LOC_MOMENT_TXT = { matin: "le matin", midi: "à midi", "apres-midi": "l'après-midi", soir: "le soir" };
const locGet = () => { const p = LS.get(LOC_LS, null); return p && typeof p.lat === "number" ? p : null; };
const locAge = p => p ? Math.round((Date.now() - p.t) / 60000) : null;

/* ---- 1. la position : mémorisée à chaque lecture, relue au plus toutes les 15 min dans l'appli ---- */
function locNote(p){
  if (!p || typeof p.lat !== "number") return null;
  const lon = typeof p.lon === "number" ? p.lon : p.lng, prev = locGet();
  const o = { lat: p.lat, lng: lon, t: Date.now(), lib: "" };
  try { const l = jvLieux().filter(z => z.g.type !== "arret").map(z => ({ z, km: jvKm({ lat: p.lat, lon }, z.g) })).sort((a, b) => a.km - b.km)[0]; if (l && l.km < 0.4) o.lib = l.z.g.nom || ""; } catch (e) {}
  if (!o.lib && prev && prev.lib && jvKm({ lat: prev.lat, lon: prev.lng }, { lat: p.lat, lon }) < 1.5) o.lib = prev.lib;
  LS.set(LOC_LS, o);
  if (!o.lib) locLibelle(o).catch(() => {});
  try { locSuivi(o); } catch (e) {}
  return o;
}
async function locLibelle(o){
  const r = await fetch(`https://photon.komoot.io/reverse?lat=${o.lat.toFixed(2)}&lon=${o.lng.toFixed(2)}&lang=fr&limit=1`);
  const j = await r.json(), pr = (j && j.features && j.features[0] && j.features[0].properties) || {};
  const v = String(pr.city || pr.town || pr.village || pr.locality || pr.county || "").slice(0, 40);
  const c = locGet(); if (v && c && c.t === o.t) { c.lib = v; LS.set(LOC_LS, c); }
  return v;
}
{ const f = jvPos; jvPos = async function(){ const p = await f.apply(this, arguments); try { if (p) locNote(p); } catch (e) {} return p; }; }
/* force = sur demande (navigateur) ; sans force, rien hors de l'appli */
async function locRafraichir(force){
  if (!NATIVE && !force) return locGet();
  const c = locGet(); if (!force && c && Date.now() - c.t < 14 * 60e3) return c;
  try {
    if (NATIVE) { const st = (await jvNative()) >= 6 ? await tn("locState") : null; if (!(st && st.fine)) return c; }
    const p = await Promise.race([jvPos(), new Promise(r => setTimeout(() => r(null), 6000))]); if (!p) return c;
  } catch (e) { return c; }
  return locGet();
}
if (NATIVE) {
  setInterval(() => { if (!document.hidden) locRafraichir().catch(() => {}); }, 15 * 60e3);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) locRafraichir().catch(() => {}); });
  window.addEventListener("online", () => { locRafraichir(true).catch(() => {}); });
  try { if (navigator.connection && navigator.connection.addEventListener) navigator.connection.addEventListener("change", () => { locRafraichir(true).catch(() => {}); }); } catch (e) {}
  setTimeout(() => { locRafraichir().catch(() => {}); }, 20000);
}

/* ---- 8. loin depuis plus de 3 h sans déplacement noté : une seule question par jour, jamais de décision seule ---- */
async function locSuivi(o){
  const m = jvMaisonLieu(); if (!m || !m.g) return;
  const km = jvKm({ lat: o.lat, lon: o.lng }, m.g);
  if (km <= 30) { LS.set(LOC_LOIN_LS, 0); return; }
  let dep = +LS.get(LOC_LOIN_LS, 0) || 0; if (!dep) { dep = o.t; LS.set(LOC_LOIN_LS, dep); }
  if (o.t - dep < 3 * 3600e3 || sejDuJour(today()) || LS.get(LOC_Q_LS, "") === today()) return;
  LS.set(LOC_Q_LS, today());
  let ville = o.lib; if (!ville) { try { ville = await locLibelle(o); } catch (e) {} } ville = ville || "ce lieu";
  setTimeout(() => toast(`Vous êtes en déplacement à ${ville} ?`, "oui", () => {
    try { openConv(); setTimeout(() => cvSend(`Je suis en déplacement à ${ville}. Demande-moi jusqu'à quand avant de le noter.`), 300); } catch (e) {}
  }, 20000), 500);
}

/* ---- 2. le déplacement déclaré : heure de retour, nuit sur place (on étend noter_deplacement plutôt que d'en créer un second) ---- */
try {
  Object.assign(JV_SEJ_TOOLS[0].input_schema.properties, {
    retour_heure: { type: "string", description: "HH:MM : l'heure de retour s'il la donne (« je rentre vers 16h »)" },
    retour_moment: { type: "string", enum: ["matin", "midi", "apres-midi", "soir"], description: "le moment du retour s'il n'a pas d'heure (« jeudi après-midi »)" },
    dort_sur_place: { type: "boolean", description: "vrai s'il dort sur place ce soir, même sans hôtel nommé (« je dors sur place ce soir » : le jour suivant démarre d'ici)" } });
} catch (e) {}
{ const f = jvSejApply; jvSejApply = function(x){
  const t0 = Date.now(), r = f.apply(this, arguments);
  try {
    x = x || {};
    const H = /^\d{1,2}[:h]\d{0,2}$/.test(String(x.retour_heure || "").trim()) ? normTime(x.retour_heure) : null, M = LOC_MOMENTS[x.retour_moment] ? x.retour_moment : null;
    if (H || M || x.dort_sur_place) {
      const L = sejTous(), s = L.slice().sort((a, b) => (b.at || 0) - (a.at || 0))[0];
      if (s && (s.at || 0) >= t0 - 50) {
        if (H || M) { s.ret = H || LOC_MOMENTS[M]; if (M) s.retMoment = M; else delete s.retMoment; }
        if (x.dort_sur_place) { s.dort = true; if (!sejJourOk(x.au) && s.au <= today()) s.au = jvAjoute(today(), 1); }
        sejSauve(L); sejPeint(true);
      }
    }
  } catch (e) {}
  return r;
}; }
const locRetourTxt = x => { const j = x.au === today() ? "cet" : jvJourTxt(x.au); const m = x.retMoment ? LOC_MOMENT_TXT[x.retMoment] : x.ret ? "vers " + x.ret.replace(":", "h") : ""; return x.au === today() ? ("ce " + (x.retMoment === "matin" ? "matin" : x.retMoment === "apres-midi" ? "après-midi" : "soir")) + (x.retMoment ? "" : (m ? " " + m : "")) : j + (m ? " " + m : ""); };
{ const f = sejBande; sejBande = function(){
  const r = f.apply(this, arguments);
  try {
    const b = $("sejB"), x = sejDuJour(today()); if (!b || b.hidden || !x || !(x.ret || x.retMoment)) return r;
    b.insertAdjacentHTML("beforeend", `<span class="sejS"> · </span><span>retour ${esc(locRetourTxt(x))}</span>`);
  } catch (e) {}
  return r;
}; }

/* ---- 3. le point de départ du jour : chez lui, sauf pendant un déplacement (le lieu), et le jour du retour jusqu'à l'heure du retour ---- */
function locMaison(){ const m = jvMaisonLieu(); return m && m.g ? { lat: m.g.lat, lon: m.g.lon, nom: "chez lui" } : null; }
function baseDu(d, hhmm){
  d = d || today();
  const t = hhmm ? tMin(hhmm) : 0, x = sejDuJour(d);
  if (x && d > x.du) {
    if (d === x.au && x.ret && t >= tMin(x.ret)) return locMaison();
    const o = sejOrigine(d, hhmm || "08:00");
    if (o) return o;
    if (x.g) return { lat: x.g.lat, lon: x.g.lon, nom: x.lieu };
  }
  return locMaison();
}

/* ---- 4 et 5. durées et vrais déplacements, fixés par l'IA (aiParse / noter), avec une heuristique de secours ---- */
const LOC_SANS_TRAJET = /^\s*(pr[ée]parer|appeler|t[ée]l[ée]phoner|rappeler|envoyer|r[ée]diger|[ée]crire|commander|relancer|payer|r[ée]gler|r[ée]pondre|pr[ée]voir|v[ée]rifier|valider|chiffrer|imprimer|[ée]tudier|planifier|classer|trier|faire (?:le |un |une |les |des )?(?:devis|dossier|compte|facture|rapport|point)|devis|dossier|mail|compte rendu)/i;
const LOC_AVEC_TRAJET = /\b(chantier|intervention|visite|vpi|mise en service|installer|poser|d[ée]poser|aller|passer chez|r[ée]union|rendez-vous|rdv|rep[ée]rage|formation)\b/i;
function locDepAuto(it){
  const t = String((it && it.title) || "");
  if (LOC_SANS_TRAJET.test(t)) return false;
  return !!(it && (it.cat === "rdv" || LOC_AVEC_TRAJET.test(t)));
}
const locEstDep = it => it && (typeof it.deplacement === "boolean" ? it.deplacement : locDepAuto(it));
function locChamps(it, s){
  s = s || {};
  const j = normTime(s.jusqua); if (j) it.jusqua = j;
  if (s.journee === true && !j) { it.journee = true; it.finMin = "15:00"; it.finMax = "18:00"; }
  it.deplacement = typeof s.deplacement === "boolean" ? s.deplacement : locDepAuto(it);
}
{ const f = aiNorm; aiNorm = function(obj){
  const r = f.apply(this, arguments);
  try { const src = ((obj && obj.items) || []).filter(it => it && it.title); (r.items || []).forEach((it, k) => locChamps(it, src[k])); } catch (e) {}
  return r;
}; }
{ const f = jvNoterTool; jvNoterTool = function(){
  const t = f.apply(this, arguments);
  try { Object.assign(t.input_schema.properties.items.items.properties, {
    deplacement: { type: "boolean", description: "vrai seulement s'il doit se rendre à un lieu (rendez-vous, chantier, intervention) ; faux pour préparer, appeler, envoyer, rédiger, commander, dossier, devis" },
    jusqua: { type: "string", description: "HH:MM : jusqu'à quelle heure il y reste (« jusqu'à midi » → 12:00)" },
    journee: { type: "boolean", description: "vrai pour « toute la journée » (fin entre 15 h et 18 h)" } }); } catch (e) {}
  return t;
}; }
/* trajets, alertes de départ : uniquement pour un vrai déplacement */
{ const f = jvSortieMode; jvSortieMode = function(it){ const r = f.apply(this, arguments); return r && locEstDep(it) ? r : null; }; }

/* ---- 6. d'où il part pour y aller : sa position (dans les heures qui viennent), le lieu du déplacement précédent, sinon le départ du jour ---- */
function locPoint(i){
  if (i.geo && !i.geo.err && typeof i.geo.lat === "number") return { lat: i.geo.lat, lon: i.geo.lon, nom: i.geo.nom || i.place || i.title };
  try { const l = jvLieuDans(i); if (l && l.g) return { lat: l.g.lat, lon: l.g.lon, nom: l.g.nom }; } catch (e) {}
  return null;
}
function locFin(i, tard){
  const d0 = tMin(i.time) || 0, j = i.jusqua ? tMin(i.jusqua) : null;
  if (j != null && j > d0) return j;
  if (i.journee) return tMin(tard ? i.finMax || "18:00" : i.finMin || "15:00");
  return d0 + 60;
}
function locPrecedent(it){
  const n = new Date(), mn = it.due === ymd(n) ? n.getHours() * 60 + n.getMinutes() : -1, t = tMin(it.time);
  let best = null;
  for (const sp of ["pro", "perso"]) for (const i of (spaceState(sp).items || [])) {
    if (i === it || i.id === it.id || i.done || i.due !== it.due || !i.time || !locEstDep(i)) continue;
    const s = tMin(i.time); if (s == null || s >= t || locFin(i) <= mn) continue;
    const pt = locPoint(i); if (!pt) continue;
    if (!best || s > best.s) best = { i, s, pt };
  }
  return best;
}
async function locOrigine(it){
  const prec = locPrecedent(it);
  if (prec) return { pt: prec.pt, nom: prec.pt.nom, src: "prec", prec: prec.i };
  const n = new Date();
  if (it.due === ymd(n) && tMin(it.time) - (n.getHours() * 60 + n.getMinutes()) <= 240) {
    const p = await locRafraichir(true);
    if (p && Date.now() - p.t < 20 * 60e3) return { pt: { lat: p.lat, lon: p.lng }, nom: p.lib || "votre position", src: "pos" };
  }
  const b = baseDu(it.due, it.time);
  return b ? { pt: b, nom: b.nom, src: "base" } : null;
}
{ const f = jvSortieFaire; jvSortieFaire = async function(it, m){
  if (!m || m.mode !== "voiture" || !locEstDep(it)) return f.apply(this, arguments);
  let o = null; try { o = await locOrigine(it); } catch (e) {}
  const home = locMaison();
  if (!o || (o.src === "base" && (!o.pt || o.nom === "chez lui" || (home && jvKm(o.pt, home) < 0.5)))) return f.apply(this, arguments);
  let rr = null; try { rr = await presTrajet(o.pt, m.l.g); } catch (e) {}
  if (!S.items.includes(it) || (jvSortieMode(it) || {}).sig !== m.sig) return;
  const r = rr || jvRoute(o.pt, m.l.g), t = tMin(it.time), part = t - r.min - JV_MARGE, dest = m.l.g.nom, hm = jvHeureTxt(part);
  let msg;
  if (o.src === "pos") msg = `Attention, vous êtes à ${o.nom}, il vous faut ${r.min} min pour ${dest}. ${it.due === today() && part <= new Date().getHours() * 60 + new Date().getMinutes() ? "Partez maintenant." : "Partez vers " + hm + "."}`;
  else if (o.src === "prec") {
    const fin = locFin(o.prec), tard = locFin(o.prec, true);
    msg = part < fin ? `Attention, ${o.nom} finit vers ${jvHeureTxt(fin)}, il faut ${r.min} min pour ${dest} : vous serez en retard.`
      : o.prec.journee && part < tard ? `Depuis ${o.nom} (fin entre 15 h et 18 h), ${r.min} min pour ${dest}. Partez vers ${hm}, si vous avez fini.`
      : `Depuis ${o.nom}, ${r.min} min pour ${dest}. Partez vers ${hm}.`;
  } else msg = `Départ de ${o.nom} : ${r.min} min pour ${dest}. Partez vers ${hm}.`;
  LOC_MSG.set(it.id, msg);
  jvSortieApplique(it, m, { orig: { lat: o.pt.lat, lon: o.pt.lon }, origNom: o.nom, route: rr || undefined }, false);
}; }
{ const f = jvSortieToast; jvSortieToast = function(it, sig, msg){ const m = it && LOC_MSG.get(it.id); if (m) { LOC_MSG.delete(it.id); msg = m; } return f.call(this, it, sig, msg); }; }

/* ---- 7. ce que Claude sait : où il est, le déplacement, le départ de demain, les occupations ---- */
function locContexte(){
  const t = today(), tm = jvAjoute(t, 1), L = [], p = locGet();
  if (p && Date.now() - p.t < 6 * 3600e3) L.push(`Où il est maintenant : ${p.lib || "lieu inconnu"} (position il y a ${locAge(p)} min).`);
  const x = sejDuJour(t);
  if (x) L.push(`Déplacement : ${sejNom(x)} depuis ${jvJourTxt(x.du)}, retour ${locRetourTxt(x) || "non précisé"}${x.dort ? ", dort sur place" : ""}.`);
  const b = baseDu(tm); if (b) L.push(`Départ demain : ${b.nom}.`);
  const oc = (S.items || []).filter(i => !i.done && i.due === t && (i.jusqua || i.journee)).map(i => `${i.title} : ${i.jusqua ? "jusqu'à " + i.jusqua : "toute la journée (fin entre 15 h et 18 h)"}`);
  if (oc.length) L.push("Occupations : " + oc.join(" ; ") + ".");
  return L.length ? L.join("\n") + "\nRègles : les trajets, heures de départ et conflits de lieu ne concernent que les vrais déplacements (rendez-vous, chantier, intervention) ; préparer un dossier, appeler, envoyer, rédiger ne demandent aucun trajet. Ne suppose jamais un retour à la maison ou au bureau qui n'est pas planifié : il part de là où il est ou dort." : "";
}
{ const f = cvContexte; cvContexte = async function(){
  let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
  try { const s = locContexte(); if (s) c += "\n" + s; } catch (e) {}
  return c;
}; }
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + "\n\nOù il dort, quand il rentre\n- Avec noter_deplacement, ajoute l'heure ou le moment du retour (retour_heure, retour_moment) et dort_sur_place s'il dort sur place. S'il dit où il est sans dire jusqu'à quand, demande-le avant de noter.\n- Dans noter : deplacement vrai seulement s'il doit se rendre quelque part ; jusqua (HH:MM) s'il dit jusqu'à quand il y reste ; journee vrai pour « toute la journée »."; }; }

/* le même contexte pour le veilleur, le brief et la conversation : tâches confiées (il n'y va pas), où il est, déplacement */
function jvCtxPartage(){
  let c = ""; try { const b = suivBloc(); if (b) c += "\n\n" + b; } catch (e) {}
  try { const l = locContexte(); if (l) c += "\n\n" + l; } catch (e) {}
  return c;
}

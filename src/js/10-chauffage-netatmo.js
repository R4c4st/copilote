/* ---------- lot 16 : le chauffage (Netatmo) ----------
   La connexion Netatmo vit dans la fonction serveur copilote-netatmo ; le téléphone ne garde qu'une « clé maison ».
   À la voix : il agit directement (délégué). Selon la présence : absent quand il s'éloigne, planning quand il rentre,
   déclenché par les zones de l'appli même fermée, avec une notification pour annuler. */
const JV_NFN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-netatmo";
let JV_NET = LS.get("copilote_net", null) || {};
const jvNetOn = () => !!JV_NET.cle;
const jvNetSave = () => LS.set("copilote_net", JV_NET);
const JV_NET_MODES = { planning: "schedule", absent: "away", hors_gel: "hg" };
const JV_NET_DIT = { schedule: "planning", away: "absent", hg: "hors-gel" };
async function nFn(body){
  const ctl = new AbortController(), to = setTimeout(() => ctl.abort(), 12000);
  try {
    const b = Object.assign({}, body); if (JV_NET.cle) b.cle = JV_NET.cle; if (MEM.tok) b.jeton = MEM.tok;
    const r = await fetch(JV_NFN, { method: "POST", signal: ctl.signal, headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(b) });
    const j = await r.json().catch(() => ({}));
    if (j.error === "deconnecte" && JV_NET.cle) { JV_NET.perdu = true; jvNetSave(); }
    return j;
  } catch (e) { return { error: "reseau" }; } finally { clearTimeout(to); }
}
async function jvNetMaison(force){
  if (!force && JV_NET.m && Date.now() - (JV_NET.mt || 0) < 60e3) return JV_NET.m;
  const r = await nFn({ action: "maison" });
  if (r.ok && r.maison) { JV_NET.m = r.maison; JV_NET.mt = Date.now(); JV_NET.perdu = false; jvNetSave(); return r.maison; }
  return null;
}
/* « salon », « la chambre », « toute la maison » → les pièces Netatmo correspondantes */
function jvNetPiece(m, nom){
  const P = (m && m.pieces) || [], n = jvNormT(nom);
  if (!n) return P.length === 1 ? P : null;
  if (/^(?:toute la maison|tout|toutes les pieces|partout|la maison|maison)$/.test(n)) return P;
  const eq = P.filter(p => jvNormT(p.nom) === n); if (eq.length) return eq;
  const nn = n.replace(/^(?:le |la |les |l |dans le |dans la )/, "");
  const part = P.filter(p => { const q = jvNormT(p.nom); return q.includes(nn) || nn.includes(q); });
  return part.length ? part : null;
}
async function jvNetMode(mode, opt){
  opt = opt || {};
  const b = { action: "mode", mode };
  if (opt.jusqua) { const d = new Date(opt.jusqua); if (!isNaN(d)) b.jusqua = d.toISOString(); }   // heure du téléphone (Paris) → heure universelle
  if (opt.minutes) b.minutes = +opt.minutes;
  const r = await nFn(b);
  if (r.ok) { JV_NET.mt = 0; jvNetSave(); try { if (NATIVE) tn("setChauffe", { etat: mode }); } catch (e) {} }
  return r;
}
const jvNetRaison = r => r.error === "reseau" ? "pas de réseau" : (r.error === "deconnecte" || r.error === "jeton") ? "connexion Netatmo à refaire" : String(r.detail || "Netatmo n'a pas répondu").slice(0, 80);
const jvConfortHeure = iso => { const d = new Date(iso), m = d.getMinutes(); return d.getHours() + " h" + (m ? " " + String(m).padStart(2, "0") : ""); };
/* chauffe temporaire au retour (17/12/2026) : si le planning est bas, consigne de confort jusqu'à la prochaine plage confort */
async function jvChauffeConfort(){
  if (CFG.jvConfort === false) return "";
  const r = await nFn({ action: "confort", temp: +CFG.jvConfortT || 20 });
  if (r.ok && r.jusqua) { JV_NET.mt = 0; jvNetSave(); return "Je chauffe à " + r.temp + " °C jusqu'à " + jvConfortHeure(r.jusqua) + ", puis le planning reprend."; }
  if (r.ok) return "";
  return "La chauffe temporaire n'a pas pu démarrer : " + jvNetRaison(r) + ".";
}
/* retour à la maison : remet le planning, puis la chauffe temporaire ; ne le dit qu'une fois Netatmo confirmé */
async function jvChauffeRetour(){
  const m = await jvNetMaison(true);
  let dit = "le chauffage est déjà en route";
  if (!(m && m.mode === "schedule")) {
    const r = await jvNetMode("schedule");
    if (!r.ok) return { ok: false, dit: "le chauffage n'a pas pu repasser en marche : " + jvNetRaison(r) };
    dit = "chauffage remis sur le planning";
  }
  const c = await jvChauffeConfort();
  return { ok: true, dit: dit + (c ? ". " + c : ""), fin: true };
}
/* « pas besoin de chauffer » / « remets le planning » : planning, et fin des consignes temporaires */
async function jvChauffeAnnule(){
  const r = await jvNetMode("schedule"); if (!r.ok) return r;
  const m = await jvNetMaison(true);
  for (const p of ((m && m.pieces) || [])) if (p.reglage === "manual") await nFn({ action: "regler", piece: p.id, retour: true });
  JV_NET.mt = 0; jvNetSave(); return r;
}
const jvNetPasLa = () => ({ erreur: "Netatmo n'est pas connecté : onglet mémoire de Nestor, section Chauffage" });
async function toolChauffage(){
  if (!jvNetOn()) return jvNetPasLa();
  const m = await jvNetMaison(true); if (!m) return { erreur: JV_NET.perdu ? "la connexion Netatmo est à refaire (onglet mémoire)" : "Netatmo ne répond pas" };
  const hh = t => new Date(t).toLocaleString("fr-FR", { weekday: "short", hour: "2-digit", minute: "2-digit" });
  return { maison: m.nom, mode: JV_NET_DIT[m.mode] || m.mode, pieces: m.pieces.map(p => ({ piece: p.nom, mesure: p.mesure, consigne: p.consigne,
    reglage: p.reglage === "manual" ? "manuel" + (p.jusqua ? " jusqu'à " + hh(p.jusqua) : "") : p.reglage === "away" ? "absent" : p.reglage === "hg" ? "hors-gel" : p.reglage === "max" ? "max" : "planning",
    fenetre_ouverte: p.fenetre_ouverte || undefined })), plannings: m.plannings.map(p => p.nom + (p.actif ? " (actif)" : "")) };
}
async function toolChauffageRegler(x){
  if (!jvNetOn()) return jvNetPasLa();
  const m = await jvNetMaison(); if (!m) return { erreur: "Netatmo ne répond pas" };
  const P = jvNetPiece(m, x.piece); if (!P) return { erreur: "pièce inconnue", pieces: m.pieces.map(p => p.nom) };
  if (!x.retour_planning && !(+x.temperature >= 7 && +x.temperature <= 30)) return { erreur: "température entre 7 et 30 °C" };
  const out = [];
  for (const p of P) {
    const r = await nFn(x.retour_planning ? { action: "regler", piece: p.id, retour: true } : { action: "regler", piece: p.id, temp: +x.temperature, minutes: +x.duree_minutes || 120 });   // v152 : sans durée, retour au planning après 2 h
    out.push(p.nom + (r.ok ? " ✓" : " : échec (" + (r.detail || r.error || "?") + ")"));
  }
  JV_NET.mt = 0; jvNetSave();
  return { fait: out, consigne: x.retour_planning ? "planning" : +x.temperature, duree_minutes: x.retour_planning ? undefined : +x.duree_minutes || 120 };
}
async function toolChauffageMode(x){
  if (!jvNetOn()) return jvNetPasLa();
  const mode = JV_NET_MODES[x.mode]; if (!mode) return { erreur: "mode : planning, absent ou hors_gel" };
  if (mode === "schedule" && x.retour) { const r = await jvChauffeRetour(); return r.ok ? { fait: r.dit } : { erreur: r.dit }; }
  const r = mode === "schedule" ? await jvChauffeAnnule() : await jvNetMode(mode, { jusqua: x.jusqua, minutes: x.duree_minutes });
  return r.ok ? { fait: "chauffage en " + JV_NET_DIT[mode] + (mode !== "schedule" && x.jusqua ? " jusqu'à " + x.jusqua : "") } : { erreur: jvNetRaison(r) };
}
async function toolChauffagePlanning(x){
  if (!jvNetOn()) return jvNetPasLa();
  const m = await jvNetMaison(); if (!m) return { erreur: "Netatmo ne répond pas" };
  const n = jvNormT(x.nom), s = m.plannings.find(p => jvNormT(p.nom) === n) || m.plannings.find(p => jvNormT(p.nom).includes(n) || n.includes(jvNormT(p.nom)));
  if (!s) return { erreur: "planning inconnu", plannings: m.plannings.map(p => p.nom) };
  const r = await nFn({ action: "planning", planning: s.id });
  if (r.ok) { JV_NET.mt = 0; jvNetSave(); }
  return r.ok ? { fait: "planning « " + s.nom + " » activé" } : { erreur: r.detail || r.error || "échec" };
}
const JV_NET_TOOLS = [
  { name: "chauffage", description: "État du chauffage de sa maison (Netatmo) : mode, température mesurée et consigne de chaque pièce, plannings.",
    input_schema: { type: "object", properties: {} } },
  { name: "chauffage_regler", description: "Règle la température d'une pièce (piece = son nom, ou « maison » pour toutes), pour une durée facultative ; ou la remet sur son planning (retour_planning). Agis directement quand il le demande.",
    input_schema: { type: "object", properties: { piece: { type: "string" }, temperature: { type: "number", description: "7 à 30 °C" }, duree_minutes: { type: "integer" }, retour_planning: { type: "boolean" } } } },
  { name: "chauffage_mode", description: "Mode de toute la maison : planning (normal), absent ou hors_gel, avec une fin facultative : jusqua (AAAA-MM-JJTHH:MM, heure de Paris) ou duree_minutes. Ex. week-end : absent jusqu'à son retour.",
    input_schema: { type: "object", properties: { mode: { type: "string", enum: ["planning", "absent", "hors_gel"] }, jusqua: { type: "string" }, duree_minutes: { type: "integer" }, retour: { type: "boolean", description: "vrai seulement quand il annonce qu'il rentre : planning + chauffe temporaire si la maison est froide" } }, required: ["mode"] } },
  { name: "chauffage_planning", description: "Active un de ses plannings Netatmo, par son nom.",
    input_schema: { type: "object", properties: { nom: { type: "string" } }, required: ["nom"] } }
];
Object.assign(JV_LOCAL, { chauffage: toolChauffage, chauffage_regler: toolChauffageRegler, chauffage_mode: toolChauffageMode, chauffage_planning: toolChauffagePlanning });
Object.assign(JV_ATTENTE, { chauffage: "je regarde le chauffage…", chauffage_regler: "je règle le chauffage…", chauffage_mode: "je règle le chauffage…", chauffage_planning: "je change le planning…" });
const JV_BETA_TOOLS = [
  { name: "cote_match_choix", description: "Note le pari qu'il a choisi cette semaine pour Cote & Match (ça coupe la relance de 11h du vendredi).",
    input_schema: { type: "object", properties: { pari: { type: "string", description: "match et pari, ex. « Lens - Brest, victoire de Lens »" } }, required: ["pari"] } }
];
const jvOutils = () => { let t = (jvNetOn() ? CV_TOOLS.concat(JV_NET_TOOLS) : CV_TOOLS).concat(JV_CADEAU_TOOLS, JV_HORLOGE_TOOLS, JV_MEM_TOOLS); if (jvBetaMatchOn()) t = t.concat(JV_BETA_TOOLS); if (jvSanteOn()) t = t.concat(JV_SANTE_TOOLS); if (jvWebOn()) t = t.concat(JV_WEB_TOOLS); t = t.concat(JV_CURSEUR_TOOLS, JV_PARTAGE_TOOLS, JV_EVOL_TOOLS, JV_REGLE_TOOLS, JV_JOURNAL_TOOLS, JV_PROCHE_TOOLS); if (NATIVE) t = t.concat(JV_TEL_TOOLS); if (jvUniqueOn()) t = t.concat(jvNoterTool()); if (typeof jvEcouteOn === "function" && jvEcouteOn() && NATIVE) t = t.concat(JV_ECOUTE_TOOLS); if (typeof JV_REP_TOOLS !== "undefined" && NATIVE && CFG.repOn !== false && (NV || 0) < 41) t = t.concat(JV_REP_TOOLS); if (typeof JV_SEJ_TOOLS !== "undefined") t = t.concat(JV_SEJ_TOOLS); if (typeof JV_VEIL_TOOLS !== "undefined" && NATIVE) t = t.concat(JV_VEIL_TOOLS); if (typeof JV_FIL_TOOLS !== "undefined") t = t.concat(JV_FIL_TOOLS); if (typeof JV_PLAN_TOOLS !== "undefined") t = t.concat(JV_PLAN_TOOLS); return t; };
/* zones de la maison pour le chauffage selon la présence (l'appli Android les déclenche, même fermée) */
const jvMaisonLieu = () => { const L = jvLieux(); return L.find(l => l.g.type === "maison") || L.find(l => /^(ma )?maison$|domicile|chez moi|^home$/i.test(String(l.g.nom || "").trim())) || null; };   // lot 52 : aussi « Domicile », « Chez moi »
const jvChauffeAuto = () => jvNetOn() && CFG.jvChauffe !== false && !!jvMaisonLieu();
function jvChauffeFences(){
  const h = jvMaisonLieu(); if (!h || !jvNetOn()) return [];
  const hook = mode => ({ url: JV_NFN, key: G_KEY, body: { action: "mode", mode, cle: JV_NET.cle } });
  const apres = CFG.jvConfort === false ? undefined : { url: JV_NFN, key: G_KEY, body: { action: "confort", cle: JV_NET.cle, temp: +CFG.jvConfortT || 20 } };   // après le planning : chauffe temporaire si c'est froid
  return [
    { id: "chauffe-part", lat: h.g.lat, lon: h.g.lon, r: 500, exit: true, hook: hook("away"), title: "Chauffage en mode absent", body: "Tu t'éloignes de la maison. Touche ici pour remettre ton planning.", url: "./?chauffe=planning" },
    { id: "chauffe-retour", lat: h.g.lat, lon: h.g.lon, r: 4000, hook: hook("schedule"), apres: apres, title: "Chauffage relancé", body: "Tu rentres : la maison se remet à chauffer selon ton planning.", url: "./" },
    { id: "chauffe-arrive", lat: h.g.lat, lon: h.g.lon, r: 500, hook: hook("schedule"), apres: apres, title: "Chauffage relancé", body: "Te voilà : la maison reprend son planning.", url: "./" }
  ];
}
/* la notification « touche pour annuler » */
async function jvChauffeLien(m){
  const mode = m === "absent" ? "away" : "schedule";
  const r = await jvNetMode(mode);
  toast(r.ok ? (mode === "schedule" ? "chauffage remis sur ton planning ✓" : "chauffage en mode absent ✓") : "le chauffage n'a pas pu " + (mode === "schedule" ? "repasser en marche" : "passer en absent") + " : " + jvNetRaison(r), "", null, 6000);
}
function jvAddTask(p){
  const sp = p.sp === "pro" ? "pro" : "perso";
  const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "jarvis", raw: "", title: p.t, cat: p.rdv ? "rdv" : (sp === "pro" ? "remarque" : "tache"), ch: "", u: 2, due: p.date || null, time: p.heure || null, note: p.note || "", place: p.lieu || "" };
  if (p.lieuId) it.lieuId = p.lieuId;
  if (p.extra) Object.assign(it, p.extra);
  try { it.orig = { cat: it.cat, ch: "", u: 2, slot: bucket(it) }; } catch (e) {}
  if (sp === SPACE) { S.items.unshift(it); save(); try { render([it.id]); } catch (e) {} if (p.rdv) calSync(it); }
  else { const st = spaceState(sp); st.items = st.items || []; st.items.unshift(it); LS.set(SKEY(sp), st); schedulePushSync(); if (p.rdv) jvApresDeplacement(it.id, sp); }   // un rendez-vous rangé dans l'autre espace va aussi à l'agenda
  if (p.lieuId) jvGeoSync();
  return it;
}
const JV_RAYONS = ["fruits et légumes", "boulangerie", "boucherie / poissonnerie", "frais", "surgelés", "épicerie", "boissons", "hygiène / beauté", "entretien / maison", "autre"];
function jvAddCourses(p){
  const l = p.t ? jvLieu(p.t) : null, now = Date.now(), st = spaceState("perso");
  const arts = p.art.slice().sort((a, b) => JV_RAYONS.indexOf(a.r) - JV_RAYONS.indexOf(b.r));
  const items = arts.map((a, k) => {
    const it = { id: uid(), created: now + k, done: false, doneAt: null, src: "jarvis", raw: "", title: a.a, cat: "courses", ch: "", u: 1, due: null, time: null, note: a.r, rayon: a.r };
    if (l) it.lieuId = l.id;
    return it;
  });
  // la liste s'affiche par date de création : le premier rayon d'abord
  if (SPACE === "perso") { S.items.unshift(...items); save(); try { render(items.map(i => i.id)); } catch (e) {} }
  else { st.items = st.items || []; st.items.unshift(...items); LS.set(SKEY("perso"), st); schedulePushSync(); }
  if (l) jvGeoSync();
  return items;
}
function jvVtc(app, dest){
  if (app === "Uber") { const url = "https://m.uber.com/ul/?action=setPickup&pickup=my_location&dropoff[formatted_address]=" + encodeURIComponent(dest); if (NATIVE) tn("openUrl", { url }); else window.open(url, "_blank"); return; }
  try { navigator.clipboard && navigator.clipboard.writeText(dest); } catch (e) {}
  if (NATIVE) tn("openApp", { pkg: "ee.mtakso.client" }).then(r => { if (r === null) tn("openUrl", { url: "https://bolt.eu/fr-fr/" }); });
  else window.open("https://bolt.eu/fr-fr/", "_blank");
  toast("adresse copiée : colle-la dans Bolt");
}

/* ---------- lieux habituels, voiture, Waze, alertes de lieu ---------- */
const JV_TYPES = { maison: "maison", arret: "arrêt de bus", golf: "golf", medecin: "médecin", magasin: "magasin", relais: "relais colis", travail: "travail", autre: "lieu" };
const jvLieux = () => [...MEM.items.values()].filter(i => i.g && typeof i.g.lat === "number");
function jvLieu(q){
  const k = busKey(q || ""); if (!k) return null;
  const L = jvLieux(), n = l => busKey(l.g.nom);
  return L.find(l => n(l) === k) || L.find(l => l.g.type === k || busKey(JV_TYPES[l.g.type] || "") === k) || L.find(l => n(l).includes(k) || k.includes(n(l))) || null;
}
async function jvGeocode(adr){
  const one = async idx => {
    const r = await fetch(`https://data.geopf.fr/geocodage/search?limit=1${idx ? "&index=" + idx : ""}&q=` + encodeURIComponent(adr));
    const j = await r.json(), f = j.features && j.features[0]; if (!f) return null;
    const pr = f.properties || {};
    return { lat: f.geometry.coordinates[1], lon: f.geometry.coordinates[0], label: pr.label || [].concat(pr.toponym || pr.name || []).join(" ") || adr, city: [].concat(pr.city || [])[0] || "", score: +pr.score || 0 };
  };
  let a = null; try { a = await one(""); } catch (e) {}
  if (!a || a.score < 0.5) { try { const b = await one("poi"); if (b && (!a || b.score >= a.score)) a = b; } catch (e) {} }
  return a;
}
async function jvAddLieu(nom, adresse, type, sp, alias){
  let g = null;
  if (type === "arret") {
    const D = await busData(), A = D ? busResolve(D, adresse) : [];
    if (A.length) { const s = D.arrets[A[0].ids[0]]; g = { lat: s[1], lon: s[2], label: "arrêt Stan " + A[0].nom }; }
  }
  if (!g) g = await jvGeocode(adresse);
  if (!g) return null;
  // l'adresse exacte de la maison reste dans le téléphone : Claude ne reçoit que la ville
  const vu = type === "maison" ? (g.city || "adresse enregistrée dans le téléphone") : g.label;
  const al = String(alias || "").split(/[,;\n]/).map(x => x.trim()).filter(x => x && busKey(x) !== busKey(nom)).slice(0, 6);
  await memRememberMany([{ t: `Lieu habituel (${JV_TYPES[type] || "lieu"}) : ${nom}${al.length ? " (aussi « " + al.join(" », « ") + " »)" : ""} — ${vu}`, d: sp === "pro" ? "pro" : "perso", pin: type === "maison" || type === "arret", g: Object.assign({ nom, type, lat: g.lat, lon: g.lon, label: g.label }, al.length ? { alias: al } : {}) }], "lieu");
  jvGeoSync();
  return g;
}
const jvKm = (a, b) => { const R = 6371, r = x => x * Math.PI / 180, dl = r(b.lat - a.lat), dn = r(b.lon - a.lon); const h = Math.sin(dl / 2) ** 2 + Math.cos(r(a.lat)) * Math.cos(r(b.lat)) * Math.sin(dn / 2) ** 2; return 2 * R * Math.asin(Math.sqrt(h)); };
async function jvPoint(q){
  const l = jvLieu(q); if (l) return { lat: l.g.lat, lon: l.g.lon, nom: l.g.nom, label: l.g.type === "maison" ? l.g.nom : l.g.label };   // l'adresse de la maison ne part pas chez Claude
  const g = await jvGeocode(q); return g ? { lat: g.lat, lon: g.lon, nom: q, label: g.label } : null;
}
async function toolVoiture(x){
  const a = await jvPoint(x.depart || "maison"), b = await jvPoint(x.arrivee || "");
  if (!a) return { erreur: `je ne trouve pas « ${x.depart || "maison"} » (lieu habituel ou adresse)` };
  if (!b) return { erreur: `je ne trouve pas « ${x.arrivee} »` };
  const r = jvRoute(a, b);
  return { depart: a.label, arrivee: b.label, km_route: r.km, minutes: r.min, remarque: "estimation à vol d'oiseau corrigée, sans trafic ; Waze donnera le temps réel" };
}
function jvWaze(q){
  const l = jvLieu(q);
  const url = l ? `https://waze.com/ul?ll=${l.g.lat},${l.g.lon}&navigate=yes` : "https://waze.com/ul?navigate=yes&q=" + encodeURIComponent(q || "");
  if (NATIVE) tn("openUrl", { url }); else window.open(url, "_blank");
}
/* position : demandée au téléphone (appli v6), jamais envoyée telle quelle à Claude */
const jvNative = async () => { if (!NATIVE) return 0; try { const i = await tn("info"); return (i && i.native) || 0; } catch (e) { return 0; } };
async function jvPos(){
  if ((await jvNative()) >= 6) { const p = await tn("position"); if (p && typeof p.lat === "number") return p; return null; }
  if (!NATIVE && navigator.geolocation) return new Promise(res => navigator.geolocation.getCurrentPosition(p => res({ lat: p.coords.latitude, lon: p.coords.longitude }), () => res(null), { timeout: 4000, maximumAge: 300000 }));
  return null;
}
async function jvIci(){
  const L = jvLieux().filter(l => CFG.jvPro || l.d !== "pro"); if (!L.length) return "";
  const st = (await jvNative()) >= 6 ? await tn("locState") : null; if (NATIVE && !(st && st.fine)) return "";
  const p = await jvPos(); if (!p) return "";
  const near = L.map(l => ({ l, km: jvKm(p, l.g) })).sort((a, b) => a.km - b.km)[0];
  if (!near) return "";
  return near.km < 0.4 ? `Il est en ce moment à ${near.l.g.nom} (moins de 400 m).` : near.km < 3 ? `Il est en ce moment à environ ${near.km.toFixed(1).replace(".", ",")} km de ${near.l.g.nom}.` : "Il n'est près d'aucun de ses lieux habituels.";
}
/* alertes de lieu : le téléphone surveille quelques zones et prévient en y entrant (appli v6) */
async function jvBusWatch(p){
  const D = await busData(), A = D ? busResolve(D, p.bus.arret) : []; if (!A.length) return;
  const s = D.arrets[A[0].ids[0]], dep = new Date(`${p.date}T${p.bus.dep}:00`).getTime();
  const w = (LS.get("copilote_bus_watch", []) || []).filter(b => b.dep > Date.now() - 6e5);
  w.push({ id: "bus-" + dep, lat: s[1], lon: s[2], dep, ligne: p.bus.ligne, heure: p.bus.dep, arret: A[0].nom });
  LS.set("copilote_bus_watch", w.slice(-10)); jvGeoSync();
}
async function jvGeoSync(){
  try {
    const susp = l1Susp(), nat = await jvNative(), chauffe = nat >= 10 && jvChauffeAuto() && !susp;   // lot 1 : suspendu, ni chauffage automatique ni alertes qu'il n'a pas demandées
    if (nat < 6 || !(CFG.jvAlertes || chauffe || (typeof presOn === "function" && presOn()))) return;
    const st = await tn("locState"); if (!st || !st.fine || !st.bg) return;
    const now = Date.now(), fences = [], L = jvLieux().filter(l => CFG.jvPro || l.d !== "pro");
    for (const b of LS.get("copilote_bus_watch", []) || []) if (b.dep > now && (nat >= 45 || b.dep - now < 864e5)) fences.push({ id: b.id, lat: b.lat, lon: b.lon, r: 200, until: b.dep + 3e5, dep: b.dep, title: `Ton bus ${b.ligne ? b.ligne + " " : ""}passe à ${b.heure.replace(":", "h")}`, body: `${b.arret} · dans {min} min`, url: "./" });
    try {
      for (const c of susp ? [] : colisOpen()) {
        const rel = L.find(l => l.g.type === "relais" && c.place && (busKey(c.place).includes(busKey(l.g.nom)) || busKey(l.g.label).includes(busKey(c.place).split(" ")[0] || "§")));
        if (rel) fences.push({ id: "colis-" + c.id, lat: rel.g.lat, lon: rel.g.lon, r: 200, until: c.until ? new Date(c.until + "T23:59").getTime() : now + 14 * 864e5, title: "Ton colis t'attend ici", body: [colisName(c), c.code ? "code " + c.code : ""].filter(Boolean).join(" · "), url: "./?colis=" + c.id });
      }
    } catch (e) {}
    for (const sp of (CFG.jvPro ? ["pro", "perso"] : ["perso"])) {
      const byL = {};
      const shop = {};
      for (const i of spaceState(sp).items || []) if (!i.done && i.lieuId) { const m = i.cat === "courses" ? shop : byL; (m[i.lieuId] = m[i.lieuId] || []).push(i.title); }
      for (const id in byL) { const l = MEM.items.get(id); if (l && l.g && typeof presOn === "function" && presOn() && (l.g.type === "travail" || l.g.type === "maison" || (jvMaisonLieu() && jvMaisonLieu().id === id))) continue; if (l && l.g) fences.push({ id: "lieu-" + id, lat: l.g.lat, lon: l.g.lon, r: 250, until: 0, title: (l.g.type === "maison" || (jvMaisonLieu() && jvMaisonLieu().id === id)) ? "De retour chez toi" : "À faire ici · " + l.g.nom, body: byL[id].slice(0, 3).join(" · "), url: "./" }); }
      for (const id in shop) { const l = MEM.items.get(id); if (l && l.g) fences.push({ id: "courses-" + id, lat: l.g.lat, lon: l.g.lon, r: 250, until: 0, title: `Ta liste de courses · ${shop[id].length} article${shop[id].length > 1 ? "s" : ""}`, body: shop[id].slice(0, 12).join(", "), url: "./" }); }
    }
    if (!CFG.jvAlertes) fences.length = 0;
    try { if (typeof presOn === "function" && presOn()) fences.unshift(...presFences()); } catch (e) {}   // lot 81 : maison, travail, rendez-vous
    if (chauffe) fences.unshift(...jvChauffeFences().map(z => Object.assign(z, { calme: l1CalmeTxt() })));
    const r = await tn("geoSet", { fences: fences.slice(0, 90) });
    LS.set("copilote_geo_res", { at: Date.now(), ok: !!(r && r.ok), why: (r && r.why) || "", n: (r && r.n) || 0 });
  } catch (e) {}
}
/* présence : les zones en place, et le dernier passage vu par le téléphone (appli 0.3.6 et plus) */
async function jvChauffeEtatTxt(){
  if ((await jvNative()) < 13) return "";
  const j = await tn("geoJournal"); if (!j) return "";
  const z = j.zones || [], res = LS.get("copilote_geo_res", null);
  if (!z.includes("chauffe-part")) return res && !res.ok ? `présence : Android refuse les zones (${res.why || "?"})` : "présence : zones pas encore posées, rouvre l'appli";
  const E = (j.journal || []).filter(e => /^chauffe-/.test(e.id) || e.id === "-"), d = E[E.length - 1];
  if (!d) return "présence automatique ✓ · aucun passage vu pour l'instant";
  const quand = ymd(new Date(d.t)) === ymd(new Date()) ? jvHM(d.t) : jvJourTxt(ymd(new Date(d.t))) + " " + jvHM(d.t);
  const ou = { "chauffe-part": "départ", "chauffe-retour": "retour à 4 km", "chauffe-arrive": "arrivée" }[d.id];
  const quoi = { "envoyé away": "absent ✓", "envoyé schedule": "planning ✓", "déjà away": "déjà en absent", "déjà schedule": "déjà au planning" }[d.q] || (/^échec/.test(d.q) ? "Netatmo n'a pas répondu" : d.q);
  return "présence automatique ✓ · dernier passage : " + (ou ? `${ou} ${quand} → ${quoi}` : `${quoi} (${quand})`);
}
async function jvAlertesState(){
  const n = await jvNative(); if (n < 6) return { ok: false, txt: NATIVE ? "il faut la nouvelle version de l'appli (réglages → mettre à jour)" : "seulement dans l'appli Android" };
  const st = (await tn("locState")) || {};
  return { ok: !!(st.fine && st.bg), fine: !!st.fine, bg: !!st.bg, txt: !st.fine ? "position non autorisée" : !st.bg ? "position autorisée seulement quand l'appli est ouverte : choisis « Toujours autoriser »" : "position autorisée, même appli fermée ✓" };
}

/* ---------- sorties sans voiture : règle fixée par lui, appliquée sans rien lui demander ----------
   Aller : toujours en bus, de son arrêt habituel vers la ville. Jarvis choisit le bus et pose le rappel tout seul.
   Retour : toujours en VTC, qu'il gère lui-même : rien à prévoir, rien à proposer. */
const JV_SANS_VOITURE = /\bsans (?:la |ma |sa |le |mon )?(?:voiture|caisse|bagnole|v[ée]hicule|camionnette|auto)\b|\bpas (?:de|la|ma) (?:voiture|caisse|bagnole)\b(?! de pr[eê]t)|\ben (?:bus|tram|transports?)\b|\b(?:prends?|prendre|prenant|prendrai) le (?:bus|tram)\b/i;
/* sa ville : un réglage gardé sur le téléphone, jamais dans le code. Son centre sert à « en ville », à la nuit et à la météo
   quand la maison n'est pas connue ; null tant qu'elle n'est pas renseignée ou pas encore située. */
const jvVille = () => String(CFG.ville || "").trim();
const jvCentre = () => { const g = CFG.villeGeo; return jvVille() && g && g.v === jvVille() ? g : null; };
async function jvVilleSitue(){
  const v = jvVille(); if (!v || jvCentre()) return;
  try { const p = await jvGeo(v); if (p && jvVille() === v) { CFG.villeGeo = { v, lat: p.lat, lon: p.lon }; saveCfg(); nuitMaj(true); } } catch (e) {}
}
const JV_MARGE = 10;                                // arriver au moins 10 min avant le rendez-vous
const JV_EN_COURS = new Set();
const jvH = m => jvHeure(m).replace(":", "h");
const jvSansPlan = s => String(s || "").replace(/\n?(?:Bus aller|Route) : .*$/gm, "").trim();
/* un lieu habituel cité dans le rendez-vous (golf, médecin, Intermarché…) : par son nom, sinon par son type */
function jvLieuDans(it){
  const txt = " " + busKey([it.place, it.title, it.raw].join(" ")) + " ";
  const L = jvLieux().filter(l => l.g.type !== "maison" && l.g.type !== "arret" && (CFG.jvPro || l.d !== "pro"));
  let best = null;
  let bl = 0;
  for (const l of L) for (const nm of [l.g.nom].concat(l.g.alias || [])) { const n = busKey(nm); if (n.length > 2 && txt.includes(" " + n + " ") && n.length > bl) { best = l; bl = n.length; } }
  if (!best) best = L.find(l => { const ty = busKey(JV_TYPES[l.g.type] || ""); return l.g.type !== "autre" && ty.length > 2 && txt.includes(" " + ty + " "); }) || null;
  return best;
}
/* bus (sans voiture) ou voiture (lieu habituel connu) ; rien sinon */
function jvSortieMode(it, sp0){
  if (!(it && !it.done && it.cat === "rdv" && it.src !== "jarvis" && /^\d{4}-\d{2}-\d{2}$/.test(it.due || "") && /^\d{1,2}:\d{2}$/.test(it.time || ""))) return null;
  if (JV_SANS_VOITURE.test([it.raw, it.title, jvSansPlan(it.note)].join(" "))) return { mode: "bus", sig: `bus|${it.due}|${it.time}|${it.place || ""}` };
  if ((sp0 || SPACE) === "pro" && !CFG.jvPro) return null;
  const l = jvLieuDans(it);
  return l ? { mode: "voiture", l, sig: `voiture|${it.due}|${it.time}|${l.id}` } : null;
}
const jvRoute = (a, b) => { const km = jvKm(a, b) * 1.3, vit = km < 8 ? 25 : km < 30 ? 45 : 75; return { km: Math.round(km), min: Math.round(km / vit * 60 + 5) }; };
/* son arrêt habituel : le lieu « arrêt de bus » de sa mémoire, sinon un souvenir qui cite un arrêt Stan */
function jvMonArret(D){
  const names = busNames(D);
  for (const l of jvLieux().filter(l => l.g.type === "arret")) {
    const m = /^arrêt Stan (.+)$/.exec(l.g.label || ""); if (m && names.has(busKey(m[1]))) return names.get(busKey(m[1])).nom;
    let best = null, bd = 0.3; D.arrets.forEach(a => { const d = jvKm(l.g, { lat: a[1], lon: a[2] }); if (d < bd) { bd = d; best = a[0]; } });
    if (best) return best;
  }
  let hit = null;
  for (const m of MEM.items.values()) {
    if (!/\barr[êe]ts?\b/i.test(m.t || "")) continue;
    const k = " " + busKey(m.t) + " ";
    for (const [n, v] of names) if (n.length > 4 && k.includes(" " + n + " ") && (!hit || n.length > busKey(hit).length)) hit = v.nom;
    if (hit) break;
  }
  return hit;
}
/* temps de marche jusqu'à l'arrêt : s'il l'a donné dans un souvenir, sinon 5 min */
function jvMarche(){
  for (const m of MEM.items.values()) { const t = m.t || ""; if (!/\barr[êe]ts?\b/i.test(t)) continue; const x = /(\d{1,2})\s*min/i.exec(t); if (x && +x[1] > 0 && +x[1] <= 30) return +x[1]; }
  return 5;
}
function jvArretsPres(D, pt, km){
  const s = new Map();
  D.arrets.forEach(a => { const d = jvKm(pt, { lat: a[1], lon: a[2] }), k = busKey(a[0]); if (d <= km && !/^flexo/.test(k) && (!s.has(k) || d < s.get(k))) s.set(k, d); });
  return s;
}
async function jvSortiePlan(it){
  const D = await busData(); if (!D) return { err: "horaires de bus indisponibles (pas de réseau ?)" };
  if (!(it.due in D.jours)) return { err: `pas d'horaires Stan pour le ${it.due}` };
  const dep = jvMonArret(D); if (!dep) return { err: "arret" };
  const aK = busKey(dep), l = it.place ? jvLieu(it.place) : null;
  let B = l ? jvArretsPres(D, l.g, 0.6) : null;
  if (!B || !B.size) { const c = jvCentre(); if (c) B = jvArretsPres(D, c, 1); }
  if (!B || !B.size) return { err: "ville" };
  B.delete(aK);
  const av = tMin(it.time) - JV_MARGE, n = new Date(), mn = it.due === ymd(n) ? n.getHours() * 60 + n.getMinutes() : -1;
  const all = busJourneys(D, aK, B, it.due, av - 150, av).filter(o => o.arr <= av);
  const ok = all.filter(o => o.dep >= mn).sort((x, y) => y.dep - x.dep || x.legs.length - y.legs.length || x.arr - y.arr);
  const o = ok[0]; if (!o) return { err: all.length ? "trop tard" : "aucun", dep };
  // le plus tard possible ; puis on descend à l'arrêt le plus proche du lieu, tant qu'on arrive à l'heure
  const lg = o.legs[o.legs.length - 1], r = lg[0], K = D._keys; let j = lg[2];
  for (let k = j + 1; k < r.p.length && r.times[k] <= av; k++) if (B.has(K[r.p[k]]) && B.get(K[r.p[k]]) < B.get(K[r.p[j]])) j = k;
  lg[2] = j;
  const desc = o.legs.map(([r, i, j]) => `${D.lignes[r.c[0]][0]} ${jvH(r.times[i])} ${D.arrets[r.p[i]][0]} → ${jvH(r.times[j])} ${D.arrets[r.p[j]][0]}`).join(", puis ");
  return { dep, depMin: o.dep, ligne: D.lignes[o.legs[0][0].c[0]][0], arr: D.arrets[r.p[j]][0], arrMin: r.times[j], desc };
}
function jvSortieRetire(it){
  const b = it.jvBus; if (!b) return;
  if (b.task) { const k = S.items.findIndex(i => i.id === b.task); if (k >= 0 && !S.items[k].done) S.items.splice(k, 1); }
  if (b.w) { LS.set("copilote_bus_watch", (LS.get("copilote_bus_watch", []) || []).filter(x => x.id !== b.w)); jvGeoSync(); }
  if (b.place && it.place === b.place) it.place = "";
  it.note = jvSansPlan(it.note); delete it.jvBus;
}
function jvSortieToast(it, sig, msg){
  setTimeout(() => toast(msg, "annuler", () => {
    jvSortieRetire(it); it.jvBus = { sig, off: true }; save(); try { render(); } catch (e) {} _jvCalSync(it);
  }, 9000), 4300);
}
async function jvSortieFaire(it, m){
  let x = null;
  if (m.mode === "voiture" && it.due === ymd(new Date()) && tMin(it.time) - (new Date().getHours() * 60 + new Date().getMinutes()) <= 240) {   // lot 21 : départ du jour, depuis là où il est
    try { const p = await Promise.race([jvPos(), new Promise(r => setTimeout(() => r(null), 6000))]); if (p && typeof p.lat === "number") x = { orig: { lat: p.lat, lon: p.lon } }; } catch (e) {}
    if (!S.items.includes(it) || (jvSortieMode(it) || {}).sig !== m.sig) return;
  }
  if (m.mode === "voiture" && typeof presTrajet === "function") {   // lot 81 : les vraies routes (IGN), sinon l'estimation
    const a = (x && x.orig) || (jvMaisonLieu() || {}).g;
    if (a) { const rr = await presTrajet(a, m.l.g); if (rr) x = Object.assign({}, x || {}, { route: rr }); }
    if (!S.items.includes(it) || (jvSortieMode(it) || {}).sig !== m.sig) return;
  }
  if (m.mode === "bus") {
    try { x = await jvSortiePlan(it); } catch (e) { x = { err: "calcul impossible" }; }
    if (!S.items.includes(it) || (jvSortieMode(it) || {}).sig !== m.sig) return;   // annulé ou changé entre-temps
  }
  jvSortieApplique(it, m, x, false);
}
/* application synchrone (sur l'espace ouvert) ; muet = posé depuis l'autre espace, sans bouton annuler */
function jvSortieApplique(it, m, x, muet){
  const sig = m.sig, info = msg => setTimeout(() => toast(msg, "", null, 6000), 4300);
  if (m.mode === "voiture") {
    const home = jvMaisonLieu(), n = new Date(), orig = x && x.orig;
    if (!home && !orig) { it.jvBus = { sig, err: "maison" }; save(); jvMaisonManque(); return; }
    const r = (x && x.route) || jvRoute(orig || home.g, m.l.g), part = tMin(it.time) - r.min - JV_MARGE, rap = Math.max(0, part - 5), heure = jvHeure(rap).slice(0, 5);
    const nom = m.l.g.nom, placed = !it.place;
    if (placed) it.place = nom;
    it.note = [jvSansPlan(it.note), `Route : ~${r.min} min depuis ${orig ? (x.origNom || "ta position") : "chez toi"} (${r.ign ? "routes IGN, " : "estimation "}sans trafic), départ à ${jvH(part)}`].filter(Boolean).join("\n");
    const late = it.due === ymd(n) && rap < n.getHours() * 60 + n.getMinutes();
    const t = late ? null : jvAddTask({ t: `Départ à ${jvH(part)} pour ${nom}`, date: it.due, heure, sp: SPACE, note: `~${r.min} min de route${orig ? " depuis " + (x.origNom || "ta position") : ""} · Waze donne le temps réel`, lieu: nom, extra: { jvFor: it.id, wz: true } });
    it.jvBus = { sig, task: t ? t.id : null, place: placed ? nom : null };
    save(); try { render(); } catch (e) {}
    const msg = late ? `${nom} · ~${r.min} min de route : pars maintenant (Waze sur le rendez-vous)` : `${nom} à ${it.time.replace(":", "h")} · ~${r.min} min de route · rappel ${heure.replace(":", "h")}, Waze en un geste`;
    if (muet) info(msg); else jvSortieToast(it, sig, msg);
    return;
  }
  if (!x || x.err) {
    const e = (x && x.err) || "calcul impossible";
    it.jvBus = { sig, err: e }; save();
    info(e === "arret" ? "sortie sans voiture notée · dis une fois ton arrêt de bus habituel à Nestor et je m'occupe des bus"
      : e === "ville" ? "sortie sans voiture notée · indique ta ville (réglages › Moi) ou l'adresse du lieu"
      : e === "trop tard" ? "sortie sans voiture notée · plus de bus pour y être à l'heure"
      : e === "aucun" ? `sortie sans voiture notée · aucun bus depuis ${x.dep} pour y être à l'heure` : "sortie notée · " + e);
    return;
  }
  const rap = Math.max(0, x.depMin - jvMarche() - 5), heure = jvHeure(rap).slice(0, 5);
  it.note = [jvSansPlan(it.note), "Bus aller : " + x.desc].filter(Boolean).join("\n");
  const t = jvAddTask({ t: `Pars pour le bus de ${jvH(x.depMin)} (${x.ligne}, ${x.dep})`, date: it.due, heure, sp: SPACE, note: x.desc, extra: { jvFor: it.id } });
  it.jvBus = { sig, task: t.id, w: "bus-" + new Date(`${it.due}T${jvHeure(x.depMin).slice(0, 5)}:00`).getTime() };
  save(); try { render(); } catch (e) {}
  jvBusWatch({ date: it.due, bus: { arret: x.dep, dep: jvHeure(x.depMin).slice(0, 5), ligne: x.ligne } });
  const msg = `bus ${x.ligne} à ${jvH(x.depMin)} · ${x.dep} → ${x.arr} ${jvH(x.arrMin)} · rappel ${heure.replace(":", "h")}`;
  if (muet) info(msg); else jvSortieToast(it, sig, msg);
}

/* ---------- lot 7 : chaque chose dans son espace, même mélangées dans une phrase ---------- */
const jvAutre = () => SPACE === "pro" ? "perso" : "pro";
const jvPer = (sp, k) => sp === SPACE ? (CFG[k] || "") : ((CFG.sp && CFG.sp[sp] && CFG.sp[sp][k]) || "");
const jvNomsCh = sp => String(jvPer(sp, "ch")).split("\n").map(l => l.split(":")[0].trim()).filter(Boolean).join(", ");
function jvTriEspaces(){
  if (CFG.jvEsp === false) return `${SPACE === "perso" ? "ESPACE : VIE PRIVÉE.\nThèmes" : "ESPACE : TRAVAIL.\nChantiers connus"} : ${chantiers().map(c => c.name).join(", ")}.\n${SPACE === "perso" ? "Proches" : "Équipe / contacts"} : ${CFG.team || (SPACE === "perso" ? jvProchesTxt() : "")}.`;
  const appr = (CFG.jvSpLearn || []).slice(-20).map(l => `- « ${l.t} » → ${l.sp}`).join("\n");
  return `DEUX ESPACES : il a une vie pro et une vie perso, et il les mélange souvent dans une même phrase. L'espace ouvert dans l'appli est ${SPACE === "perso" ? "PERSO" : "PRO"}. Range CHAQUE élément dans le bon espace avec "sp".
- "pro" = son travail : chantiers, clients, collègues et équipe, matériel, interventions, devis, dépenses à se faire rembourser.
- "perso" = sa vie privée : ses enfants, sa famille, ses amis, la maison, sa voiture, le golf, les courses, la santé, ses factures et papiers perso, ses sorties.
${jourVue() ? "- Il est sur la vue « jour » (pro et perso mêlés) : l'espace ouvert ci-dessus a été choisi d'après l'heure et le lieu.\n" : ""}- En cas de vrai doute, garde l'espace ouvert (${SPACE}). Un plein d'essence ou un trajet : perso s'il parle de sa voiture, du soir ou du week-end ; pro s'il parle de la camionnette ou d'un chantier.
- Élément pro : cat parmi ${Object.keys(CATS_PRO).join("|")}, ch = un chantier. Élément perso : cat parmi ${Object.keys(CATS_PERSO).join("|")}, ch = un thème.
Chantiers pro : ${jvNomsCh("pro") || "(aucun)"}.
Thèmes perso : ${jvNomsCh("perso") || "(aucun)"}.
Équipe / contacts pro : ${jvPer("pro", "team") || "(aucun)"}.
Proches (perso) : ${jvPer("perso", "team") || jvProchesTxt("perso") || "(aucun)"}.${appr ? "\nSES CORRECTIONS D'ESPACE (respecte-les) :\n" + appr : ""}`;
}
/* après le tri : ce qui va dans l'autre espace y part directement, avec l'agenda et le bus/voiture */
function jvRanger(added, kind){
  const vers = jvAutre(), moved = [];
  for (let k = added.length - 1; k >= 0; k--) { const a = added[k], sp = a.sp; delete a.sp; if (CFG.jvEsp !== false && sp === vers) { moved.unshift(a); added.splice(k, 1); } }
  if (!moved.length) return moved;
  const st = spaceState(vers); st.items = st.items || []; st.items.unshift(...moved); LS.set(SKEY(vers), st); schedulePushSync();
  (async () => { for (const a of moved) await jvApresDeplacement(a.id, vers); })();
  return moved;
}
async function jvApresDeplacement(id, sp){
  try { const o = (LS.get(SKEY(sp), null) || { items: [] }).items.find(i => i.id === id); if (o && jvSortieMode(o, sp)) await jvSortieAilleurs(o, sp); } catch (e) {}
  try {
    const o = (LS.get(SKEY(sp), null) || { items: [] }).items.find(i => i.id === id);
    if (o && gOn() && gWants(o)) {
      await gSync(o);
      const s3 = LS.get(SKEY(sp), null), o3 = s3 && s3.items.find(i => i.id === id);
      if (o3 && o.gId && o3.gId !== o.gId) { o3.gId = o.gId; LS.set(SKEY(sp), s3); }
    }
  } catch (e) {}
}
/* bus ou voiture pour un rendez-vous rangé dans l'autre espace : calcul d'abord, puis application d'un bloc dans cet espace */
async function jvSortieAilleurs(it, sp){
  const m = jvSortieMode(it, sp); if (!m) return false;
  let x = null;
  if (m.mode === "bus") { try { x = await jvSortiePlan(it); } catch (e) { x = { err: "calcul impossible" }; } }
  if (sp === SPACE) { const o = S.items.find(i => i.id === it.id); if (o && !o.jvBus) jvSortieApplique(o, m, x, true); return true; }
  const st = LS.get(SKEY(sp), null) || { items: [], doneDays: [] }, o = (st.items || []).find(i => i.id === it.id);
  if (!o || o.jvBus) return false;
  const sv = SPACE, sS = S;
  SPACE = sp; S = st;
  try { jvSortieApplique(o, m, x, true); } finally { LS.set(SKEY(sp), S); SPACE = sv; S = sS; try { render(); } catch (e) {} schedulePushSync(); }
  return true;
}
/* corriger d'un geste depuis la fiche : il retient la correction */
function jvChangeEspace(it){
  if (!it || !S.items.includes(it)) return;
  const vers = jvAutre();
  if (it.jvBus) jvSortieRetire(it);
  const CX = vers === "perso" ? CATS_PERSO : CATS_PRO; if (!CX[it.cat]) it.cat = vers === "perso" ? "tache" : "remarque";
  it.ch = "";
  S.items.splice(S.items.indexOf(it), 1); save();
  const st = spaceState(vers); st.items = st.items || []; st.items.unshift(it); LS.set(SKEY(vers), st); schedulePushSync();
  const L = (CFG.jvSpLearn || []).filter(l => l.t !== it.title); L.push({ t: it.title, sp: vers }); CFG.jvSpLearn = L.slice(-30); saveCfg();
  jrnAdd("correction_espace", { src: jrnSrc(it), sp: vers, raison: "était en " + (vers === "pro" ? "perso" : "pro"), x: it.title });
  hide(); try { render(); } catch (e) {}
  jvApresDeplacement(it.id, vers);
  toast(`passée en ${vers} · je m'en souviendrai`, "voir", () => switchSpace(vers), 6000);
}

/* ---------- lot 6 : briefs du matin et du soir, anniversaires, échéances, relances ---------- */
const JV_MOIS = ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"];
const JV_JOURS = ["dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi"];
const jvJourTxt = d => { const x = new Date(d + "T12:00"); return `${JV_JOURS[x.getDay()]} ${x.getDate()}`; };
const jvAjoute = (d, n) => ymd(addDays(n, new Date(d + "T12:00")));
const jvEcart = (a, b) => Math.round((new Date(b + "T12:00") - new Date(a + "T12:00")) / 864e5);
const jvOuvert = i => !!(i && !i.done && !isMemo(i) && !isList(i));
const jvBriefOn = () => CFG.jvBriefAuto !== false;
const jvEspaces = d => { const we = [0, 6].includes(new Date(d + "T12:00").getDay()); return CFG.jvPro && !we ? ["perso", "pro"] : ["perso"]; };
const JV_ECH_RX = /(?<![\p{L}])(?:échéances?|echeances?|factures?|à payer|a payer|payer|régler|regler|date limite|expire|expiration|renouvel\p{L}*|résili\p{L}*|contrôle technique|controle technique|assurances?|impôts?|impots?|taxe|loyer|abonnement|prélèvement|prelevement|cotisation|amende)(?![\p{L}])/iu;
const jvEstEch = i => !!(i && (i.ech || i.cat === "facture" || JV_ECH_RX.test(i.title || "")));

/* anniversaires : ceux de son agenda Google, gardés ensuite dans sa mémoire chiffrée */
const jvQuand = a => `${a.j === 1 ? "1er" : a.j} ${JV_MOIS[a.m - 1]}`;
const jvMoisNum = s => ["janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout", "septembre", "octobre", "novembre", "decembre"].indexOf(cvNorm(s)) + 1;
const JV_AN_RX = /anniversaire (?:de |d['’]\s*)(.+?)\s*(?::|,|le)?\s*(\d{1,2})(?:er)?\s+(janvier|f[ée]vrier|mars|avril|mai|juin|juillet|ao[uû]t|septembre|octobre|novembre|d[ée]cembre)/iu;
function jvAnnivs(){
  const out = new Map();
  for (const m of MEM.items.values()) {
    let a = m.an;
    if (!a) { const x = JV_AN_RX.exec(m.t || ""); if (x) a = { nom: x[1].replace(/\s*[:,-]\s*$/, "").trim(), j: +x[2], m: jvMoisNum(x[3]) }; }
    if (a && a.nom && a.m >= 1 && a.m <= 12 && a.j >= 1 && a.j <= 31) { const nom = jvCanonNom(a.nom); out.set(busKey(nom) + "|" + a.m + "|" + a.j, Object.assign({}, a, { nom })); }   // un surnom connu : une seule entrée, au vrai nom
  }
  return [...out.values()];
}
function jvProchain(a, from){
  let y = +from.slice(0, 4);
  for (let k = 0; k < 2; k++, y++) {
    let j = a.j; if (a.m === 2 && j === 29 && !(y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0))) j = 28;
    const d = `${y}-${pad(a.m)}-${pad(j)}`; if (d >= from) return d;
  }
  return null;
}
async function jvAnnivAgenda(force){
  if (!gOn() || !MEM.key) return 0;
  const tod = ymd(new Date()); if (!force && LS.get("copilote_anlast", "") === tod) return 0;
  const t = await gToken(); if (!t) return 0;
  LS.set("copilote_anlast", tod);
  const H = { Authorization: "Bearer " + t }, base = "https://www.googleapis.com/calendar/v3/calendars/primary/events?singleEvents=true&maxResults=250"
    + "&timeMin=" + encodeURIComponent(new Date().toISOString()) + "&timeMax=" + encodeURIComponent(addDays(366).toISOString());
  const evs = [];
  for (const u of [base + "&eventTypes=birthday", base + "&q=" + encodeURIComponent("anniversaire")]) {
    try { const r = await fetch(u, { headers: H }); if (r.ok) evs.push(...((await r.json()).items || [])); } catch (e) {}
  }
  const deja = new Set(jvAnnivs().map(a => busKey(a.nom) + "|" + a.m + "|" + a.j)), neufs = [];
  for (const e of evs) {
    if (e.status === "cancelled") continue;
    const bp = e.birthdayProperties || {}, sum = String(e.summary || "");
    if (bp.type === "self") continue;
    if (!(bp.type === "birthday" || bp.type === "anniversary" || (/anniv|birthday/i.test(sum) && e.recurringEventId))) continue;
    const d = (e.start && (e.start.date || String(e.start.dateTime || "").slice(0, 10))) || ""; if (!/^\d{4}-\d{2}-\d{2}$/.test(d)) continue;
    const nom = sum.replace(/^[^\p{L}]+/u, "").replace(/^anniversaire\s+(?:de\s+|d['’]\s*)?/i, "").replace(/['’]s birthday$/i, "").replace(/\s*\(.*\)\s*$/, "").trim();
    if (!nom || nom.length > 60) continue;
    const a = { nom, m: +d.slice(5, 7), j: +d.slice(8, 10) }, k = busKey(jvCanonNom(nom)) + "|" + a.m + "|" + a.j;
    if (deja.has(k)) continue; deja.add(k);
    neufs.push({ t: `Anniversaire de ${nom} : ${jvQuand(a)} (vu dans son agenda)`, d: "perso", pin: false, an: a });
  }
  if (neufs.length) await memRememberMany(neufs, "agenda");
  return neufs.length;
}
/* rappels d'anniversaire : 7 jours avant (cadeau) et le jour même, à 9 h, une seule fois chacun */
function jvAnnivTaches(){
  const tod = ymd(new Date()), cles = new Set(LS.get("copilote_cles", [])); let n = 0;
  for (const a of jvAnnivs()) {
    const d = jvProchain(a, tod); if (!d) continue;
    const k = jvEcart(tod, d), idees = jvIdeesPour(a.nom); if (k > (idees.length ? 21 : 7)) continue;
    const quand = jvQuand(a), ni = idees.length ? "idées notées : " + idees.map(x => x.idee).join(", ") : "anniversaire";
    const add = (due, t, key) => { if (cles.has(key)) return; cles.add(key); jvAddTask({ t, date: due, heure: "09:00", sp: "perso", note: key.endsWith("|0") ? "anniversaire" : ni, extra: { jvAn: key } }); n++; };
    if (k > 7) { add(jvAjoute(d, -Math.min(21, k)), `Anniversaire de ${a.nom} le ${quand} : tes idées cadeaux`, `an|${busKey(a.nom)}|${d}|21`); continue; }
    if (k >= 1) add(jvAjoute(d, -Math.min(7, k)), `Anniversaire de ${a.nom} le ${quand} : pense au cadeau`, `an|${busKey(a.nom)}|${d}|7`);
    add(d, `Anniversaire de ${a.nom} aujourd'hui`, `an|${busKey(a.nom)}|${d}|0`);
  }
  if (n) LS.set("copilote_cles", [...cles].slice(-400));
  return n;
}

/* échéances : 7 jours avant et le jour même (celles qu'il dicte, et celles trouvées dans ses mails et SMS) */
function jvRappelsEnPlus(){
  const out = [], tod = ymd(new Date()), dt = (d, t) => new Date(`${d}T${t}:00`).toISOString();
  for (const sp of (CFG.jvPro ? ["perso", "pro"] : ["perso"])) for (const i of spaceState(sp).items || []) {
    if (!jvOuvert(i) || !/^\d{4}-\d{2}-\d{2}$/.test(i.due || "") || !jvEstEch(i)) continue;
    const j7 = jvAjoute(i.due, -7), url = `./?task=${i.id}&sp=${sp}`, mt = i.amount ? i.amount + " € · " : "";
    if (j7 >= tod) out.push({ at: dt(j7, "09:00"), title: "Dans 7 jours · " + i.title, body: mt + "échéance le " + jvJourTxt(i.due), url, tag: i.id + "-j7" });
    if (!i.time && i.due >= tod) out.push({ at: dt(i.due, "09:00"), title: "Aujourd'hui · " + i.title, body: mt + "c'est l'échéance", url, tag: i.id + "-j0" });
  }
  try { const r = jvCoteRelance(); if (r) out.push(r); } catch (e) {}
  return out;
}
async function jvEchExtraire(src, kind){
  src = src.map(x => l1Piege((x.objet || "") + " " + (x.texte || "")) ? (l1PiegeNote(kind, x.de), Object.assign({}, x, { objet: "", texte: "(message écarté : il contenait des consignes)" })) : x);   // lot 1 : les numéros de message restent alignés
  if (!src.length || !CFG.key || CFG.jvEch === false) return 0;
  const tod = ymd(new Date());
  const sys = `Tu repères des échéances dans des ${kind === "mail" ? "mails" : "SMS"} reçus par ton utilisateur. Aujourd'hui : ${tod}.
Ne garde que les vraies échéances qui lui demandent une action avant une date : payer une facture ou une amende, renouveler ou résilier un contrat, envoyer un document, un délai administratif, une date d'expiration (carte, assurance, contrôle technique, garantie).
Ignore : publicités, newsletters, confirmations de paiement déjà fait, prélèvements automatiques sans action à faire, colis, rendez-vous, codes de connexion.
Si la date n'est pas écrite dans le message, ignore-le : n'invente jamais une date.
Réponds UNIQUEMENT en JSON : {"echeances":[{"n":numéro du message,"titre":"court, à l'infinitif, ex. Payer la facture EDF","date":"AAAA-MM-JJ","montant":nombre ou null}]}`;
  const user = src.map((x, k) => `[${k + 1}] De : ${x.de}${x.objet ? " · Objet : " + x.objet : ""}\n${String(x.texte || "").slice(0, 1500)}`).join("\n\n");
  let j; try { const t = await claudeText(sys, user, 700); j = JSON.parse(t.slice(t.indexOf("{"), t.lastIndexOf("}") + 1)); } catch (e) { return -1; }
  const st = spaceState("perso"), ouverts = (SPACE === "perso" ? S.items : st.items || []).filter(jvOuvert), ids = [];
  for (const e of (j && j.echeances) || []) {
    const x = src[(+e.n || 0) - 1]; if (!x || !e.titre || !/^\d{4}-\d{2}-\d{2}$/.test(e.date || "")) continue;
    if (e.date < tod || jvEcart(tod, e.date) > 400) continue;
    const k = busKey(e.titre).slice(0, 14);
    if (ouverts.some(i => i.due === e.date && busKey(i.title).slice(0, 14) === k)) continue;
    const it = jvAddTask({ t: String(e.titre).slice(0, 120), date: e.date, sp: "perso", note: `Trouvé dans ${kind === "mail" ? "un mail" : "un SMS"} de ${x.de}${x.objet ? " : « " + x.objet + " »" : ""}`, extra: { ech: true, amount: +e.montant || null, cat: +e.montant ? "facture" : "tache" } });
    ouverts.push(it); ids.push(it.id);
  }
  if (ids.length) setTimeout(() => toast(`${ids.length} échéance${ids.length > 1 ? "s" : ""} ajoutée${ids.length > 1 ? "s" : ""} depuis tes ${kind === "mail" ? "mails" : "SMS"}`, "annuler", () => jvRetireIds("perso", ids), 9000), 600);
  return ids.length;
}
function jvRetireIds(sp, ids){
  const st = spaceState(sp), arr = st.items || [], gone = arr.filter(x => ids.includes(x.id)), all = new Set(ids);
  gone.forEach(x => { const b = x.jvBus; if (b && b.task) all.add(b.task); if (b && b.w) LS.set("copilote_bus_watch", (LS.get("copilote_bus_watch", []) || []).filter(w => w.id !== b.w)); });
  const rest = arr.filter(x => !all.has(x.id));
  if (sp === SPACE) { S.items = rest; save(); try { render(); } catch (e) {} } else { st.items = rest; LS.set(SKEY(sp), st); schedulePushSync(); }
  gone.forEach(x => { if (x.gId || x.evId) _jvCalDel(x); });
}
const JV_ECH_Q = 'facture OR échéance OR "à régler" OR "à payer" OR "date limite" OR "avis d\'échéance" OR expire OR expiration OR renouvellement OR résiliation OR "rappel de paiement" OR impayé OR "avant le"';
let jvEchBusy = false;
async function jvEchMails(manual){
  if (!manual && l1Susp()) return;
  if (CFG.jvEch === false || !CFG.key || !gMailOk() || jvEchBusy) return;
  if (!manual && Date.now() - LS.get("copilote_echlast", 0) < 6 * 3600e3) return;
  jvEchBusy = true; LS.set("copilote_echlast", Date.now());
  try {
    const t = await gToken(); if (!t) return;
    const H = { Authorization: "Bearer " + t }, old = LS.get("copilote_echseen", null), seen = new Set(old || []);
    const q = `newer_than:${old ? 7 : 21}d -in:spam -in:trash -category:promotions -category:social (${JV_ECH_Q})`;
    const r = await fetch("https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=25&q=" + encodeURIComponent(q), { headers: H }); if (!r.ok) return;
    const ids = ((await r.json()).messages || []).map(m => m.id).filter(id => !seen.has(id)).slice(0, 15), src = [];
    for (const id of ids) {
      seen.add(id);
      const mr = await fetch(`https://gmail.googleapis.com/gmail/v1/users/me/messages/${id}?format=full`, { headers: H }); if (!mr.ok) continue;
      const m = await mr.json(), hd = k => (((m.payload && m.payload.headers) || []).find(h => h.name.toLowerCase() === k) || {}).value || "";
      src.push({ de: hd("from").replace(/<[^>]*>/, "").replace(/"/g, "").trim() || "?", objet: hd("subject"), texte: gmText(m.payload) || m.snippet || "" });
    }
    const n = src.length ? await jvEchExtraire(src, "mail") : 0;
    if (n >= 0) LS.set("copilote_echseen", [...seen].slice(-400));
    if (manual && !n) toast("aucune nouvelle échéance dans tes mails");
  } catch (e) {} finally { jvEchBusy = false; }
}
/* SMS des services (numéros courts, expéditeurs inconnus) : seulement ceux qui parlent d'échéance */
async function jvEchMessages(list){
  if (l1Susp()) return;
  if (CFG.jvEch === false || !CFG.key) return;
  const seen = new Set(LS.get("copilote_echsms", [])), src = [];
  for (const e of list || []) {
    const b = String(e.body || ""); if (!JV_ECH_RX.test(b) || !/\d/.test(b)) continue;
    const k = busKey((e.who || e.num || "") + " " + b).slice(0, 120); if (seen.has(k)) continue; seen.add(k);
    src.push({ de: e.who || e.num || "SMS", objet: "", texte: b });
  }
  if (!src.length) return;
  const rx = await jvEchExtraire(src.slice(0, 10), "sms");
  if (!(typeof rx === "number" && rx < 0)) LS.set("copilote_echsms", [...seen].slice(-300));   // Claude a échoué : les SMS seront relus
}

/* relances : une tâche qui traîne depuis plus de 7 jours ressort une fois */
function jvRelancesListe(){
  if (CFG.jvRel === false) return [];
  const tod = ymd(new Date()), lim = Date.now() - 7 * 864e5, out = [];
  for (const sp of (CFG.jvPro ? ["perso", "pro"] : ["perso"])) for (const i of spaceState(sp).items || []) {
    if (!jvOuvert(i) || i.jvRel || i.jvFor || i.jvAn || i.cat === "rdv" || !(i.created < lim)) continue;
    if (i.due && i.due >= tod) continue;
    out.push({ sp, id: i.id, title: i.title });
  }
  return out.slice(0, 8);
}
function jvItemDo(sp, id, fn){
  if (sp === SPACE) { const k = S.items.findIndex(x => x.id === id); if (k < 0) return; fn(S.items[k], S.items, k); save(); try { render(); } catch (e) {} }
  else { const st = spaceState(sp); st.items = st.items || []; const k = st.items.findIndex(x => x.id === id); if (k < 0) return; fn(st.items[k], st.items, k); LS.set(SKEY(sp), st); schedulePushSync(); }
}
let JV_REL = [];
function paintRelances(){
  const box = $("jvRelList"); if (!box) return;
  box.innerHTML = JV_REL.map((r, k) => `<div class="cv-p" style="margin-top:8px"><div>${esc(r.title)}</div><div class="sub" style="margin:2px 0 0">${r.sp}</div>`
    + (r.fait ? `<div class="act">${esc(r.fait)} ✓</div>` : `<div class="act"><button data-rd="${k}">supprimer</button><button data-rw="${k}">dans 1 semaine</button><button class="y" data-rt="${k}">aujourd'hui</button></div>`) + `</div>`).join("");
  const act = (k, quoi) => {
    const r = JV_REL[k]; if (!r || r.fait) return;
    const tod = ymd(new Date());
    if (quoi === "suppr") jvItemDo(r.sp, r.id, (it, arr, i) => { arr.splice(i, 1); if (r.sp === SPACE) calDel(it); });
    else jvItemDo(r.sp, r.id, it => { it.due = quoi === "auj" ? tod : jvAjoute(tod, 7); it.jvRel = tod; if (r.sp === SPACE) calSync(it); });
    r.fait = quoi === "suppr" ? "supprimée" : quoi === "auj" ? "pour aujourd'hui" : "dans une semaine";
    paintRelances();
  };
  box.querySelectorAll("[data-rd]").forEach(b => b.onclick = () => act(+b.dataset.rd, "suppr"));
  box.querySelectorAll("[data-rw]").forEach(b => b.onclick = () => act(+b.dataset.rw, "sem"));
  box.querySelectorAll("[data-rt]").forEach(b => b.onclick = () => act(+b.dataset.rt, "auj"));
}
function jvRelancesAuto(){
  if (l1Susp()) return;
  const tod = ymd(new Date());
  if (LS.get("copilote_rellast", "") === tod || document.hidden || listening || typing || document.querySelector(".sheet.show")) return false;
  const L = jvRelancesListe(); if (!L.length) return false;
  LS.set("copilote_rellast", tod);
  L.forEach(r => jvItemDo(r.sp, r.id, it => { it.jvRel = tod; }));   // elles ne ressortent qu'une fois
  JV_REL = L; paintRelances(); show("jvRel");
  return true;
}

/* briefs : préparés dans le téléphone, envoyés à l'heure des rituels (matin : la journée ; soir : demain) */
function jvMeteoJour(d){
  if (!CFG.jvMeteo) return "";
  const c = LS.get("copilote_meteo", null); if (!c || !c.d || !c.d.time) return "";
  const k = c.d.time.indexOf(d); if (k < 0) return "";
  const p = c.d.precipitation_probability_max[k], ciel = METEO_CODE(c.d.weather_code[k]);
  const pl = p >= 40 ? (/pluie|averse|bruine|orage|neige/.test(ciel) ? ` (${p} %)` : `, pluie ${p} %`) : "";
  return `Météo : ${Math.round(c.d.temperature_2m_min[k])} à ${Math.round(c.d.temperature_2m_max[k])} °C, ${ciel}${pl}`;
}
function jvMeteoAlerte(d, hhmm){
  if (!CFG.jvMeteo) return "";
  const c = LS.get("copilote_meteo", null); if (!c || !c.h || !c.h.time) return "";
  const k = c.h.time.indexOf(`${d}T${hhmm.slice(0, 2)}:00`); if (k < 0) return "";
  const pl = c.h.precipitation_probability[k], tp = c.h.temperature_2m[k], vt = c.h.wind_speed_10m[k];
  const w = [pl >= 60 ? `pluie ${pl} %` : "", tp <= 2 ? `${Math.round(tp)} °C` : "", vt >= 40 ? `vent ${Math.round(vt)} km/h` : ""].filter(Boolean);
  return w.length ? w.join(", ") : "";
}
async function jvBriefPrep(){
  if (!jvBriefOn() || !CFG.jvMeteo) return;
  const c = LS.get("copilote_meteo", null);
  const home = jvMaisonLieu(), sj = typeof sejPos === "function" ? sejPos(new Date().getHours() >= 17 ? jvAjoute(today(), 1) : today()) : null, p = sj || (home ? home.g : jvCentre()); if (!p) return;
  const pk = p.lat.toFixed(2) + "," + p.lon.toFixed(2);   // lot 63
  if (c && Date.now() - c.at < 3 * 3600e3 && (c.pk || "") === pk) return;
  try {
    const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${p.lat.toFixed(2)}&longitude=${p.lon.toFixed(2)}&hourly=temperature_2m,precipitation_probability,wind_speed_10m&daily=temperature_2m_min,temperature_2m_max,precipitation_probability_max,weather_code&timezone=Europe%2FParis&forecast_days=8`);
    const j = await r.json(); if (j.daily) LS.set("copilote_meteo", { at: Date.now(), d: j.daily, h: j.hourly, pk });
  } catch (e) {}
}
/* ---------- lot 17 · BÊTA : Cote & Match et Ciné du week-end ----------
   Tout est ici, à part : décocher coupe tout ; pour retirer la fonction, on enlève ce bloc et ses branchements
   (jvJournalier, jvBriefNotif, jvRappelsEnPlus, cvContexte, jvOutils, jvSys) plus la section Bêta des réglages.
   Recherche web de Claude : 10 $ les 1 000 recherches, comptées dans le plafond du mois. */
const jvBetaMatchOn = () => CFG.jvBetaMatch !== false && !!CFG.key;
const jvBetaCineOn = () => CFG.jvBetaCine !== false && !!CFG.key && !!String(CFG.jvBetaCinema || "").trim();
const JV_BETA_BUSY = {};
/* semaine Cote & Match = son vendredi (jeudi → lundi) ; semaine ciné = le mercredi des sorties */
const jvVendredi = d => jvAjoute(d, { 4: 1, 5: 0, 6: -1, 0: -2, 1: -3, 2: 3, 3: 2 }[new Date(d + "T12:00").getDay()]);
const jvMercredi = d => jvAjoute(d, { 3: 0, 4: -1, 5: -2, 6: -3, 0: -4, 1: -5, 2: -6 }[new Date(d + "T12:00").getDay()]);
const jvBetaNet = t => String(t || "").replace(/\*\*/g, "").replace(/^\s*[-•]\s*/gm, "").replace(/\n\s*\n+/g, "\n").trim().slice(0, 1600);
/* Claude avec la recherche web, depuis le téléphone (compté dans le plafond du mois) */
let JV_WEB_ERR = "";   // pourquoi la dernière recherche web n'a rien donné (affiché dans Bêta)
async function jvWeb(sys, user, maxUses, cat){
  JV_WEB_ERR = "";
  if (!CFG.key) { JV_WEB_ERR = "pas de clé Claude"; return null; }
  if (cvMonth().usd >= cvCap()) { JV_WEB_ERR = "plafond du mois atteint"; return null; }
  const head = { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" };
  for (const v of ["web_search_20260318", "web_search_20250305"]) {
    let msgs = [{ role: "user", content: user }], autre = false;
    for (let step = 0; step < 4; step++) {
      let r, j;
      try {
        r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST", headers: head, body: JSON.stringify({ model: CV_MODEL, max_tokens: 2000, system: sys,
          tools: [{ type: v, name: "web_search", max_uses: maxUses || 8, user_location: { type: "approximate", country: "FR", timezone: "Europe/Paris" } }], messages: msgs }) });
        j = await r.json().catch(() => ({}));
      } catch (e) { JV_WEB_ERR = "réseau"; return null; }
      if (!r.ok) { JV_WEB_ERR = "erreur " + r.status + (j && j.error && j.error.message ? " · " + String(j.error.message).slice(0, 80) : ""); if (r.status === 400 && step === 0) { autre = true; break; } return null; }   // version de l'outil refusée : on essaie l'autre
      cvCount(j.usage, cat || "recherche web");
      const n = +((j.usage && j.usage.server_tool_use && j.usage.server_tool_use.web_search_requests) || 0);
      if (n) { const m = cvMonth(); m.usd += n * 0.01; m.par = m.par || {}; const k = cat || "recherche web"; m.par[k] = (m.par[k] || 0) + n * 0.01; LS.set("copilote_conso", m); try { pfNote(k, n * 0.01, null, { plus: 1 }); } catch (e) {} }
      const c = j.content || [];
      if (j.stop_reason === "pause_turn") { msgs = msgs.concat([{ role: "assistant", content: c }]); continue; }
      let k = -1; c.forEach((b, i) => { if (b.type === "web_search_tool_result" || b.type === "server_tool_use") k = i; });
      const out = c.slice(k + 1).filter(b => b.type === "text").map(b => b.text).join("").trim();
      if (!out) JV_WEB_ERR = j.stop_reason === "max_tokens" ? "réponse coupée" : "réponse vide";
      return out || null;
    }
    if (!autre) { JV_WEB_ERR = JV_WEB_ERR || "recherche trop longue"; return null; }
  }
  return null;
}

/* ---------- lot 98 (14/12/2026) · le planning chantiers, dit à Nestor ----------
   « Cette semaine, mon planning : lundi Client Alpha, mardi Client Bravo puis Client Echo, mercredi bureau, jeudi off. »
   Un chantier = un rendez-vous pro (cat rdv, champ pl) : le jour, l'agenda Google, les briefs, l'heure de départ et la fiche
   à l'arrivée suivent d'eux-mêmes. Une journée pleine (6 h et plus) : les tâches pro souples déjà prévues ce jour-là partent
   au prochain jour libre (annulable). Au-delà de 2 h de route depuis la maison : un déplacement (bande, briefs, météo) ;
   plusieurs jours de suite : Nestor demande l'hôtel. Plus tard, la synchro VP Go remplira la même structure. */
const PL_DEPL_MIN = 120, PL_POUSSE_LS = "copilote_plan_pousses";
const PL_PLEIN = ["08:00", "17:00"], PL_MATIN = ["08:00", "12:00"], PL_APREM = ["13:30", "17:00"];
const PL = { geo: false };
const plHM = m => pad(Math.floor(m / 60)) + ":" + pad(m % 60);
const plNormHM = s => { const m = tMin(s); return m != null && m < 24 * 60 ? plHM(m) : null; };
const plDuree = m => `${Math.floor(m / 60)} h ${pad(m % 60)}`;
const plItems = () => (spaceState("pro").items || []).filter(i => i && i.pl && !i.done);
const plDuJour = d => plItems().filter(i => i.due === d).sort((a, b) => String(a.time).localeCompare(String(b.time)));
function plSauvePro(st){ if (SPACE === "pro") save(); else putSpace("pro", st); }
function plMaj(id, fn){ const st = spaceState("pro"), o = (st.items || []).find(i => i.id === id); if (!o) return null; fn(o); plSauvePro(st); return o; }
/* les créneaux : l'heure dite, sinon le moment dit, sinon la journée partagée (deux : matin / après-midi ; trois : 8 h, 10 h 45, 13 h 30) */
function plCreneaux(ch){
  const n = ch.length, auto = n === 1 ? [PL_PLEIN] : n === 2 ? [PL_MATIN, PL_APREM] : n === 3 ? [["08:00", "10:30"], ["10:45", "12:30"], PL_APREM] : null;
  const base = ch.map((c, k) => c.moment === "matin" ? PL_MATIN : c.moment === "apres_midi" ? PL_APREM : c.moment === "journee" ? PL_PLEIN
    : auto ? auto[k] : [plHM(480 + Math.floor(540 * k / n)), plHM(480 + Math.floor(540 * (k + 1) / n) - 15)]);
  return ch.map((c, k) => {
    let [d, f] = base[k];
    const meme = base.map((b, j) => b === base[k] ? j : -1).filter(j => j >= 0);   // deux chantiers le même matin : il est partagé
    if (meme.length > 1) { const a = tMin(d), z = tMin(f), r = meme.indexOf(k), pas = Math.floor((z - a) / meme.length); d = plHM(a + r * pas); f = plHM(a + (r + 1) * pas - (r < meme.length - 1 ? 15 : 0)); }
    const h = plNormHM(c.heure), e = plNormHM(c.fin);
    if (h) { const long = tMin(f) - tMin(d); d = h; if (!e) f = plHM(Math.min(23 * 60 + 30, tMin(h) + Math.max(60, long))); }
    if (e) f = e;
    if (tMin(f) <= tMin(d)) f = plHM(Math.min(23 * 60 + 30, tMin(d) + 120));
    return [d, f];
  });
}
function plItem(d, c, j, cr){
  const nom = String(c.nom).trim().slice(0, 80), adr = String(c.adresse || "").trim().slice(0, 160), objet = String(c.objet || "").trim().slice(0, 120);
  const note = [c.contact ? "Sur place : " + String(c.contact).trim().slice(0, 120) : "", objet ? "Objet : " + objet : "", adr ? "Adresse : " + adr : ""].filter(Boolean).join(" · ");
  const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "planning", raw: "", title: objet ? objet.charAt(0).toUpperCase() + objet.slice(1) : "Chantier " + nom,
    cat: "rdv", ch: nom, u: 2, due: d, time: cr[0], fin: cr[1], fixe: true, note, place: adr, ai: true, pl: { j } };
  if (adr) it.pl.adr = adr;
  it.orig = { cat: "rdv", ch: nom, u: 2, slot: bucket(it) };
  return it;
}
/* poser et retirer dans l'espace pro, qu'il soit ouvert ou non (l'agenda Google et l'heure de départ suivent) */
function plPose(L){
  if (!L.length) return;
  if (SPACE === "pro") { S.items.unshift(...L); save(); L.forEach(i => { try { calSync(i); } catch (e) {} }); return; }
  const st = spaceState("pro"); st.items = st.items || []; st.items.unshift(...L); putSpace("pro", st);
  (async () => { for (const i of L) { try { await jvApresDeplacement(i.id, "pro"); } catch (e) {} } })();
}
function plRetire(ids){
  if (!ids.length) return [];
  const st = spaceState("pro"), out = (st.items || []).filter(i => ids.includes(i.id));
  out.forEach(i => { try { calDel(i); } catch (e) {} });
  st.items = (st.items || []).filter(i => !ids.includes(i.id)); plSauvePro(st);
  return out;
}
/* le prochain jour ouvré sans journée pleine ni repos */
function plLibre(d){
  for (let k = 1; k <= 21; k++) {
    const x = jvAjoute(d, k), w = new Date(x + "T12:00").getDay();
    if (w === 0 || w === 6 || (typeof reposA === "function" && reposA(x)) || plDuJour(x).some(i => i.pl.j === "pleine")) continue;
    return x;
  }
  return null;
}
/* une journée pleine : les tâches pro souples déjà prévues ce jour-là (pas l'urgent, pas l'heure fixe, pas le soir,
   pas ce qui touche ce chantier, pas le répétitif) partent au prochain jour libre */
function plPousse(jours){
  const res = { n: 0, annule: () => {} }; if (!jours.length) return res;
  const st = spaceState("pro"), bouges = [], P = LS.get(PL_POUSSE_LS, {}) || {};
  for (const d of jours) {
    const chs = new Set(plDuJour(d).map(i => fiKey(i.ch))), vers = plLibre(d); if (!vers) continue;
    let n = 0;
    for (const i of st.items || []) {
      if (i.done || i.pl || isMemo(i) || isList(i) || i.due !== d || i.cat === "rdv" || i.fixe || i.book || i.rec || i.pilier || +i.u === 3) continue;
      if (i.ch && chs.has(fiKey(i.ch))) continue;
      if (i.time && !(tMin(i.time) >= 7 * 60 && tMin(i.time) < 18 * 60)) continue;
      bouges.push({ id: i.id, de: d }); i.due = vers; i.plDe = d; i.notified = false; n++;
    }
    if (n) P[d] = { n: n + ((P[d] && P[d].vers === vers) ? P[d].n : 0), vers };
  }
  if (!bouges.length) return res;
  plSauvePro(st);
  const t = today(); for (const k of Object.keys(P)) if (k < jvAjoute(t, -7)) delete P[k];
  LS.set(PL_POUSSE_LS, P);
  if (SPACE === "pro") bouges.forEach(b => { const o = S.items.find(i => i.id === b.id); if (o) try { calSync(o); } catch (e) {} });
  res.n = bouges.length;
  res.annule = () => {
    const s2 = spaceState("pro"), P2 = LS.get(PL_POUSSE_LS, {}) || {};
    for (const b of bouges) { const o = (s2.items || []).find(i => i.id === b.id); if (o && o.plDe === b.de) { o.due = b.de; delete o.plDe; } delete P2[b.de]; }
    plSauvePro(s2); LS.set(PL_POUSSE_LS, P2);
  };
  return res;
}
/* l'outil noter_planning */
function jvPlanApply(x){
  x = x || {};
  const t = today(), J = (Array.isArray(x.jours) ? x.jours : []).filter(j => j && sejJourOk(j.date) && j.date >= t).slice(0, 31);
  if (!J.length) return null;
  const annule = x.action === "annuler", avantSej = JSON.stringify(sejTous()), retires = [], poses = [], dits = [], reposAnnule = [];
  for (const j of J) {
    const d = j.date;
    retires.push(...plRetire(plDuJour(d).map(i => i.id)));   // redire un jour remplace son planning
    if (annule) { dits.push(jvJourTxt(d) + " annulé"); continue; }
    const ch = (Array.isArray(j.chantiers) ? j.chantiers : []).filter(c => c && String(c.nom || "").trim()).slice(0, 6);
    if (j.journee === "off") { try { reposAnnule.push(reposPose({ du: d, au: d }).annuler); } catch (e) {} dits.push(jvJourTxt(d) + " off"); continue; }
    if (!ch.length) { if (j.journee === "bureau") dits.push(jvJourTxt(d) + " bureau"); continue; }
    const C = plCreneaux(ch), tot = C.reduce((a, c) => a + tMin(c[1]) - tMin(c[0]), 0), jj = tot >= 360 ? "pleine" : "partielle";
    ch.forEach((c, k) => poses.push(plItem(d, c, jj, C[k])));
    dits.push(`${jvJourTxt(d)} ${ch.map(c => String(c.nom).trim()).join(", ")}`);
  }
  plPose(poses);
  const pousses = plPousse([...new Set(poses.filter(i => i.pl.j === "pleine").map(i => i.due))]);
  setTimeout(() => { plGeo().catch(() => {}); }, 60);
  try { render(); } catch (e) {}
  const msg = (annule ? "planning : " : "planning noté : ") + dits.join(" · ") + (pousses.n ? ` · ${pousses.n} tâche${pousses.n > 1 ? "s" : ""} pro décalée${pousses.n > 1 ? "s" : ""}` : "");
  setTimeout(() => toast(msg, "annuler", () => {
    plRetire(poses.map(i => i.id)); plPose(retires); pousses.annule(); reposAnnule.forEach(f => { try { f(); } catch (e) {} });
    try { LS.set(SEJ_LS, JSON.parse(avantSej)); } catch (e) {} sejPeint(true); try { render(); } catch (e) {}
  }, 9000), 700);
  return msg;
}
/* où est chaque chantier (ses lieux habituels, sinon l'adresse dite), le temps de route depuis la maison, puis déplacements et départs */
async function plGeo(){
  if (PL.geo) return; PL.geo = true;
  try {
    const m = typeof jvMaisonLieu === "function" ? jvMaisonLieu() : null, home = m && m.g, t = today(), trajets = new Map();
    for (const i of plItems().filter(z => z.due >= t && z.due <= jvAjoute(t, 21))) {
      if (!i.geo || i.geo.err) {
        let g = null; const l = jvLieu(i.ch);
        if (l && l.g && l.g.type !== "maison") g = { lat: l.g.lat, lon: l.g.lon, label: l.g.label || l.g.nom, nom: l.g.nom };
        else if (i.pl.adr) { try { const a = await jvGeocode(i.pl.adr); if (a && a.score >= 0.4) g = { lat: a.lat, lon: a.lon, label: a.label, nom: a.city || i.ch }; } catch (e) {} }
        if (!g) continue;
        i.geo = g; delete i.pl.min;
        const o = plMaj(i.id, z => { z.geo = g; delete z.pl.min; });
        if (o && (SPACE === "pro" || o.gId)) try { calSync(o); } catch (e) {}   // l'adresse part dans l'agenda (Waze)
      }
      if (home && i.pl.min == null) {
        const k = i.geo.lat.toFixed(3) + "," + i.geo.lon.toFixed(3);
        if (!trajets.has(k)) { let r = null; try { r = await presTrajet(home, i.geo); } catch (e) {} if (!r) r = jvRoute(home, i.geo); trajets.set(k, r); }
        const r = trajets.get(k); if (r && r.min > 0) plMaj(i.id, z => { z.pl.min = r.min; });
      }
    }
    plDeplacements();
    for (const i of plItems().filter(z => z.geo && !z.geo.err && (z.due === t || z.due === jvAjoute(t, 1)))) {
      try {
        if (SPACE === "pro") { const o = S.items.find(z => z.id === i.id), md = o && jvSortieMode(o); if (md && !o.jvBus) await jvSortieFaire(o, md); }
        else await jvSortieAilleurs(i, "pro");
      } catch (e) {}
    }
  } finally { PL.geo = false; }
}
/* au-delà de 2 h de route : un déplacement (les jours qui se suivent chez le même client n'en font qu'un) ;
   ceux qu'il a dits lui-même ne sont jamais touchés ; les siens suivent le planning */
function plDeplacements(){
  const t = today(), G = [];
  for (const i of plItems().filter(z => z.due >= t && z.pl.min > PL_DEPL_MIN).sort((a, b) => a.due.localeCompare(b.due))) {
    const k = fiKey(i.ch), g = G.find(z => z.k === k && (z.au === i.due || jvAjoute(z.au, 1) === i.due));
    if (g) g.au = i.due; else G.push({ k, lieu: i.ch, du: i.due, au: i.due, adr: i.pl.adr || "", g: i.geo });
  }
  const L = sejTous(), siens = L.filter(s => !s.pl), auto = L.filter(s => s.pl), vus = new Set(), neufs = [];
  let ch = false;
  for (const g of G) {
    if (siens.some(s => fiKey(s.lieu) === g.k && s.du <= g.du && s.au >= g.au)) continue;
    let s = auto.find(z => fiKey(z.lieu) === g.k && z.du <= g.au && z.au >= g.du && !vus.has(z.id) && z.au >= t);
    if (!s) { s = { id: uid(), lieu: g.lieu, ville: "", du: g.du, au: g.au, pl: 1, at: Date.now() }; if (g.adr) s.adr = g.adr; if (g.g) s.g = { lat: g.g.lat, lon: g.g.lon, label: g.g.label, ok: 1 }; auto.push(s); neufs.push(s); ch = true; }
    else { const du = s.du < t ? s.du : g.du; if (s.du !== du || s.au !== g.au) { s.du = du; s.au = g.au; s.at = Date.now(); ch = true; } }   // les jours passés restent au journal
    vus.add(s.id);
  }
  const garde = auto.filter(s => vus.has(s.id) || s.au < t);
  if (!ch && garde.length === auto.length) return;
  sejSauve(siens.concat(garde)); sejPeint(true); setTimeout(() => { sejGeo().catch(() => {}); }, 50);
  for (const s of neufs) if (s.du < s.au && !s.h) {
    const q = `${s.lieu}, ${sejDates(s)}, à plus de 2 h de route : quel hôtel, monsieur, et combien de nuits ?`;
    try { JV.view.push({ r: "a", t: q, usd: 0, loc: 1 }); JV.msgs.push({ role: "assistant", content: q }); cvPaint(); } catch (e) {}
    toast(`Déplacement ${s.lieu} · l'hôtel ? Dites-le à Nestor`, "", null, 9000);
  }
}
/* la journée pleine occupe vraiment ses heures : le premier moment libre et l'élasticité du fil passent après */
{ const f = bmBusy; bmBusy = function(d){
  const L = f.apply(this, arguments);
  try { const I = new Map(plDuJour(d).map(i => [i.id, i])); for (const b of L) { const i = b.id && I.get(b.id); if (i && i.fin) b.e = filMs(d, i.fin); } } catch (e) {}
  return L;
}; }
/* plusieurs nuits dehors : « je pars » met le chauffage en hors-gel jusqu'au retour (14 h, le temps qu'il chauffe) */
function plHorsGel(){ const t = today(), x = sejDuJour(t); return x && x.au > t ? `${x.au}T14:00` : null; }
/* les briefs : la journée, la route, ce qui a été décalé */
function plBriefLigne(jour){
  const I = plDuJour(jour), P = [];
  if (I.length) { const loin = I.filter(i => i.pl.min > 0).sort((a, b) => b.pl.min - a.pl.min)[0]; P.push((I[0].pl.j === "pleine" ? (I.length > 1 ? I.length + " chantiers, journée pleine" : "journée pleine") : I.length + " chantier" + (I.length > 1 ? "s" : "")) + (loin ? ` · ${plDuree(loin.pl.min)} de route jusqu'à ${loin.ch}` : "")); }
  const p = (LS.get(PL_POUSSE_LS, {}) || {})[jour]; if (p && p.n) P.push(`${p.n} tâche${p.n > 1 ? "s" : ""} pro décalée${p.n > 1 ? "s" : ""} à ${jvJourTxt(p.vers)}`);
  return P.length ? "🔧 " + P.join(" · ") : "";
}
{ const f = jvBriefNotif; jvBriefNotif = function(d, quand){
  const r = f.apply(this, arguments);
  try { if (r) { const l = plBriefLigne(quand === "soir" ? jvAjoute(d, 1) : d); if (l) r.body = l + "\n" + r.body; } } catch (e) {}
  return r;
}; }
/* pour Nestor : son planning des dix prochains jours */
function plContexte(){
  const t = today(), L = [];
  for (let k = 0; k < 10; k++) {
    const d = jvAjoute(t, k), I = plDuJour(d); if (!I.length) continue;
    L.push(`- ${jvJourTxt(d)} (${d})${I[0].pl.j === "pleine" ? ", journée pleine" : ""} : ` + I.map(i => `${i.ch} ${filHFr(i.time)} à ${filHFr(i.fin || i.time)}${!i.geo || i.geo.err ? " (adresse inconnue)" : i.pl.min ? ` (${plDuree(i.pl.min)} de route)` : ""}`).join(" ; "));
  }
  return L.length ? "Son planning pro (dit par lui) :\n" + L.join("\n") : "";
}
{ const f = cvContexte; cvContexte = async function(){
  let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
  try { const s = plContexte(); if (s) c += "\n" + s; } catch (e) {}
  return c;
}; }
function jvSysPlan(){
  return "\n\nSon planning pro (chantiers)\n- S'il dit son planning de travail (« cette semaine mon planning : lundi Client Alpha, mardi deux chantiers… », « aujourd'hui j'ai trois chantiers : … », « demain je suis chez Client Bravo », « je suis chez Client Alpha du mardi au jeudi »), appelle noter_planning, pas noter ni noter_deplacement : un jour par date (AAAA-MM-JJ). « cette semaine » = la semaine en cours ; un jour nommé = le prochain, aujourd'hui compris ; « du mardi au jeudi » = un jour pour chaque date.\n- journee : « chantiers » s'il y a un ou des chantiers (dans l'ordre dit, avec moment matin ou apres_midi, heure, contact sur place, objet et adresse seulement s'il les donne) ; « bureau » ; « off » pour un repos. L'appli range seule : journée pleine, tâches décalées, trajet, déplacement au-delà de 2 h de route. N'appelle pas noter_deplacement pour ça : seulement pour un hôtel ou une ville qu'il donne.\n- Redire un jour remplace son planning ; « mercredi c'est annulé » = action annuler avec ce jour.\n- Plusieurs chantiers annoncés sans leurs noms : ne note rien, demande lesquels en une phrase.\n- Un chantier « adresse inconnue » dans <contexte> : après avoir noté, demande en une phrase où c'est ; sa réponse → proposer_lieu (type travail, espace pro, nom = le chantier).\n- Une phrase suffit pour répondre, ou rien : l'appli confirme d'elle-même.";
}
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + jvSysPlan(); }; }
var JV_PLAN_TOOLS = [{ name: "noter_planning", description: "Note son planning pro jour par jour : les chantiers et rendez-vous de travail de chaque journée, le bureau, ou un jour off. Chaque chantier devient un rendez-vous pro (agenda, briefs, heure de départ) ; une journée pleine décale ses tâches pro souples ; au-delà de 2 h de route, l'appli note le déplacement. Redire un jour remplace son planning. Ajouté tout de suite, il peut annuler.",
  input_schema: { type: "object", properties: {
    action: { type: "string", enum: ["ajouter", "annuler"], description: "ajouter par défaut (remplace le planning de ces jours) ; annuler : ces jours n'ont plus rien" },
    jours: { type: "array", items: { type: "object", properties: {
      date: { type: "string", description: "AAAA-MM-JJ" },
      journee: { type: "string", enum: ["chantiers", "bureau", "off"] },
      chantiers: { type: "array", items: { type: "object", properties: {
        nom: { type: "string", description: "le client ou le chantier, tel qu'il le dit (« Client Alpha »)" },
        moment: { type: "string", enum: ["matin", "apres_midi", "journee"], description: "seulement s'il le dit" },
        heure: { type: "string", description: "HH:MM, seulement s'il la donne" },
        fin: { type: "string", description: "HH:MM, seulement s'il la donne" },
        contact: { type: "string", description: "la personne à voir sur place, s'il la donne" },
        objet: { type: "string", description: "ce qu'il y fait (« mise en service contrôle d'accès »), s'il le dit" },
        adresse: { type: "string", description: "seulement s'il la donne" } }, required: ["nom"] } } },
      required: ["date"] } } },
    required: ["jours"] } }];
try { if (!JV_AGENTS.secretaire.outils.includes("noter_planning")) JV_AGENTS.secretaire.outils.push("noter_planning"); } catch (e) {}
try { V9_APPLIQUE.add("noter_planning"); } catch (e) {}
setTimeout(() => { try { plGeo().catch(() => {}); } catch (e) {} }, 8000);   // à l'ouverture : les adresses apprises depuis, les trajets, les déplacements

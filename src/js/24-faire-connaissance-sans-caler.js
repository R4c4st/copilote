/* ===== lot 94 : faire connaissance, sans caler ; J.A.R.V.I.S. dès 50 ===== */
const JV_THEMES = ["proches", "table", "films", "musique", "journees", "loisirs", "gens", "travail", "envies"];
const JV_THEME_NOM = { proches: "proches", table: "table", films: "films et séries", musique: "musique", journees: "journées", loisirs: "loisirs", gens: "les gens", travail: "travail", envies: "envies" };
const JV_FC_QUESTIONS = {
  proches: ["Qui voyez-vous le plus souvent en ce moment, monsieur ?", "Parlez-moi de votre famille : par qui commencez-vous ?"],
  table: ["Quel est le plat que vous ne refusez jamais, monsieur ?", "Quand vous allez au restaurant, où allez-vous, et avec qui ?"],
  films: ["Quel film revoyez-vous sans vous lasser, monsieur ?", "Quelles séries suivez-vous, et à quel moment ?"],
  musique: ["Qu'écoutez-vous le plus, monsieur ?", "À quels moments mettez-vous de la musique, et combien de temps ?"],
  journees: ["À quoi ressemble une matinée ordinaire, monsieur ?", "Que faites-vous d'habitude le vendredi soir ?"],
  loisirs: ["Quand vous avez deux heures à vous, que faites-vous, monsieur ?"],
  gens: ["Avec qui aimez-vous passer une soirée, monsieur, hors famille ?"],
  travail: ["Qu'est-ce qui vous prend le plus de temps au travail, monsieur ?"],
  envies: ["Qu'avez-vous envie de faire cette année et que vous repoussez, monsieur ?"] };
function jvPortrait(){ return [...MEM.items.values()].filter(i => i && i.po && i.po.th); }
async function jvPortraitApply(x){
  if (!MEM.key || !x) return null;
  const th = JV_THEMES.includes(x.theme) ? x.theme : "journees", fait = String(x.fait || "").replace(/(?:\+33|\b0)[\s.]?[1-9](?:[\s.]?\d{2}){4}/g, "").trim().slice(0, 400);
  if (fait.length < 3) return null;
  const t = `Portrait · ${JV_THEME_NOM[th]} : ${fait}`;
  if (jvPortrait().some(i => busKey(i.t) === busKey(t))) return null;
  const po = { th }; if (x.avec) po.avec = String(x.avec).slice(0, 120); if (x.quand) po.quand = String(x.quand).slice(0, 120);
  await memRememberMany([{ t, d: th === "travail" ? "pro" : "perso", po }], "portrait");
  return "gardé";
}
JV_FC_TOOLS.splice(JV_FC_TOOLS.length - 1, 0, { name: "portrait", description: "Garde un fait sur lui (goût, habitude, rythme, envie), un seul par appel, pour anticiper plus tard.",
  input_schema: { type: "object", properties: { theme: { type: "string", enum: JV_THEMES }, fait: { type: "string", description: "Le fait en une phrase courte, dans ses mots." }, quand: { type: "string", description: "Moment ou fréquence, s'il le dit." }, avec: { type: "string", description: "Avec qui, s'il le dit." } }, required: ["theme", "fait"] } });
/* son stop, et lui seul */
const jvFcArretVoulu = t => { const n = jvPlat(String(t || "")).replace(/[’']/g, " "); return /\b(?:on (?:s )?arrete|arret(?:e|ons|er)\b|stop\b|ca suffit|suffit pour|c est (?:bon|tout) pour (?:aujourd|ce soir|l instant|le moment|cette fois)|on en reste la|on (?:reprendra|continue(?:ra)?) plus tard|j ai fini|termin(?:e|ons) l entretien|fin de l entretien)/.test(n); };
/* un ordre pendant l'entretien part au Nestor de tous les jours ; l'entretien l'attend */
const jvFcOrdre = t => /^(?:(?:nestor|jarvis|et|ah|au fait|tiens)[ ,]+)*(?:rappell?e[- ]moi|note[ ,]|notez|ajoute|envoie|appelle|reveille[- ]moi|mets (?:un|une|moi)|supprime|annule|decale|reporte)/.test(jvPlat(String(t || "")));
function jvFcThemeVide(){
  const n = {}; JV_THEMES.forEach(k => n[k] = 0); jvPortrait().forEach(i => { if (i.po.th in n) n[i.po.th]++; });
  n.proches += jvProches().length; return n;
}
function jvFcRelance(){
  const n = jvFcThemeVide(), deja = new Set((LS.get(FC_Q_LS, []) || []).map(z => busKey(z.q)));
  for (const th of JV_THEMES.slice().sort((a, b) => n[a] - n[b])) { const q = JV_FC_QUESTIONS[th].find(q => !deja.has(busKey(q))); if (q) return q; }
  return "De quoi voulez-vous me parler à présent, monsieur ?";
}
jvFcThemes = function(){ const n = jvFcThemeVide(); return `<themes>${JV_THEMES.map(k => `${JV_THEME_NOM[k]} : ${n[k]}`).join(" · ")}</themes>\n`; };
const jvSansNum = t => String(t || "").replace(/(?:\s*·\s*)?(?:tél\.\s*)?\(?(?:\+33|\b0)[\s.]?[1-9](?:[\s.]?\d{2}){4}\)?/g, "");
{ const f = jvFcAvant; jvFcAvant = async function(text){
    let c = jvSansNum(await f.apply(this, arguments));
    try {
      const P = jvPortrait().sort((a, b) => (Date.parse(b.q) || 0) - (Date.parse(a.q) || 0)).slice(0, 60).map(i => "- " + i.t.replace(/^Portrait · /, ""));
      if (P.length) c += `<portrait>\n${P.join("\n").slice(0, 3500)}\n</portrait>\n`;
      if (JV_FC.reprise) { c += `<reprise>${JV_FC.reprise}</reprise>\n`; JV_FC.reprise = ""; }
      const n = jvNiveauPique(); if (n >= 50) c += `<jarvis>humour de machine permis, seulement sur un fait réel qu'il vient de dire ; sinon rien</jarvis>\n`;   // v148 : plus de rythme imposé
    } catch (e) {}
    return c;
  }; }
/* le message de l'entretien part sans aucun numéro, souvenirs et fiches compris */
{ const f = cvCallFlux; cvCallFlux = function(){
    if (jvFcOn()) JV.msgs.forEach(m => { if (m.role === "user" && typeof m.content === "string" && m.content.startsWith("<proches>")) m.content = jvSansNum(m.content); });
    return f.apply(this, arguments);
  }; }
{ const f = jvFcDebut; jvFcDebut = function(){ f.apply(this, arguments); JV_FC.trouves = {}; const L = LS.get(FC_Q_LS, []) || []; JV_FC.reprise = L.length ? L[L.length - 1].q : ""; }; }
/* un seul contact correspond : le numéro se range seul, sans question ni lecture */
const jvUnSeul = async n => { if (!NATIVE || !n) return ""; try { const r = await Promise.race([tn("searchContacts", { q: n }), new Promise(z => setTimeout(() => z(null), 1500))]); const L = ((r && r.contacts) || []).filter(c => c.phones && c.phones.length); const E = L.filter(c => busKey(c.name) === busKey(n)), U = L.length === 1 ? L[0] : E.length === 1 ? E[0] : null; return U ? U.phones[0] : ""; } catch (e) { return ""; } };
{ const f = jvProcheApply; jvProcheApply = async function(x){
    if (jvFcOn() && x && x.nom && (!x.action || x.action === "ajouter")) {
      const old = jvProcheTrouve(x.nom); x = Object.assign({}, x);
      if (!x.telephone && !(old && old.pe.tel)) x.telephone = await jvUnSeul(String(x.aussi || x.nom).trim()) || await jvUnSeul(String(x.nom).trim());
      x.notes = jvSansNum(x.notes || "");
    }
    return f.call(this, x);
  }; }
{ const f = JV_LOCAL.chercher_contact; JV_LOCAL.chercher_contact = async function(x){ const r = await f.apply(this, arguments); return jvFcOn() && r && r.contacts ? { contacts: r.contacts.map(c => ({ nom: c.nom })), remarque: r.contacts.length === 1 ? "un seul : le téléphone rattache le numéro, ne demande rien" : "demande lequel" } : r; }; }
{ const f = jvFcContacts; jvFcContacts = async function(){ const t = await f.apply(this, arguments); return t.replace(/ \(\+?[\d\s.()-]{6,}\)/g, ""); }; }
/* l'entretien ne reste jamais sans question */
{ const f = cvSend; cvSend = async function(text, opt){
    const t = String(text || "").trim();
    if (JV.busy || !t) return f.apply(this, arguments);
    if (jvFcOn() && jvFcOrdre(t) && !jvFcArretVoulu(t)) {   // l'ordre est traité normalement, puis l'entretien reprend
      JV_FC.on = false;
      try { return await f.apply(this, arguments); } finally { JV_FC.on = true; JV_FC.at = Date.now(); jvFcRepose(opt); }
    }
    const etait = jvFcOn() || jvFcDemande(t), n = JV.view.length, r = await f.apply(this, arguments);
    try {
      if (etait) {
        if (jvFcOn() && jvFcArretVoulu(t)) jvFcFin();
        const neufs = JV.view.slice(n);
        neufs.forEach(v => { if (v.r === "a" && v.t) v.t = jvSansNum(v.t); });
        JV.msgs.forEach(m => { if (m.role === "assistant" && typeof m.content === "string") m.content = jvSansNum(m.content); });
        if (jvFcOn() && !neufs.some(v => v.r === "e")) {
          const A = neufs.filter(v => v.r === "a" && v.t), der = A[A.length - 1];
          if (der && /referme l'entretien/i.test(der.t)) der.t = "Je vous écoute toujours, monsieur.";
          if (!der || !/\?\s*[»"”)]?\s*$/.test(der.t)) jvFcRepose(opt);
        }
        cvPaint(); cvSave();
      }
    } catch (e) {}
    return r;
  }; }
function jvFcRepose(opt){
  try {
    const q = jvFcRelance(); jvFcNoteQ(q);
    JV.view.push({ r: "a", t: q, usd: 0, fc: 1 });
    const m = JV.msgs[JV.msgs.length - 1]; if (m && m.role === "assistant" && typeof m.content === "string") m.content += "\n" + q;
    if (opt && typeof opt.phrase === "function") opt.phrase(q);
    if (opt && opt.voix) jvVoixPhrase(q);
    cvPaint(); cvSave();
  } catch (e) {}
}
/* sa réponse à l'entretien va à l'entretien : aucune commande locale ne l'intercepte */
{ const f = capture; capture = async function(text, src, kind, ctx){
    const t = String(text || "").trim();
    if (t && jvFcOn() && !kind && !ctx && src === "voix" && !jvFcOrdre(t) && !JV.busy) { JV_SUITE = null; if (await jvCerveau(t, src)) return true; }
    return f.apply(this, arguments);
  }; }

/* ===== lot 95 : son portrait sert à anticiper ; recoupement des rendez-vous ; messages regroupés ===== */
const JV_PO_MOTS = [["table", /plat|mange|petit-dejeuner|midis?\b|soirs en semaine|a table|restaurant|resto|cafe|apero|vins?\b|courses/], ["films", /film|serie|genres|plateforme|cinema|je regarde/], ["musique", /artiste|groupe|style|ecoute|musique|podcast|humoriste|frequence/], ["journees", /lever|coucher|matinee|soiree|journee|jours charges|reporte|en retard|bonne humeur|agace|week-end/], ["loisirs", /loisir|sport|temps libre|sortie|vacances/], ["travail", /travail|boulot|chantier|collegue/], ["envies", /envie|projet|reve|voyage|changer/], ["gens", /ami|voisin|famille|proche/]];
/* tout son portrait : l'entretien, et les lignes « rubrique : réponse » qu'il importe */
function jvPortraitTous(){
  const L = jvPortrait().map(i => ({ id: i.id, th: i.po.th, t: i.t.replace(/^Portrait · [^:]+ : /, "") + (i.po.quand ? ` (${i.po.quand})` : "") + (i.po.avec ? ` avec ${i.po.avec}` : ""), q: i.q }));
  for (const i of MEM.items.values()) {
    if (!i || i.po || i.pe || i.g || i.s !== "import") continue;
    const m = String(i.t || "").match(/^([^:]{3,70}) ?: *\S/); if (!m) continue;
    const r = JV_PO_MOTS.find(x => x[1].test(jvPlat(m[1]))); if (r) L.push({ id: i.id, th: r[0], t: i.t, q: i.q });
  }
  return L;
}
/* ce qui sert maintenant d'abord : le sujet de sa phrase, puis le moment de la journée */
function jvPortraitUtile(q, max){
  const h = +nowHM().slice(0, 2), moment = h < 10 ? ["journees", "table", "musique"] : h < 15 ? ["table", "travail"] : h < 18 ? ["travail", "envies"] : ["table", "films", "musique", "loisirs"];
  const mots = cvToks(q || "").map(cvStem);
  const note = x => { const T = new Set(cvToks(x.t).map(cvStem)); return mots.filter(w => T.has(w)).length * 10 + (moment.includes(x.th) ? 3 : 0) + (mots.some(w => cvStem(x.th) === w) ? 5 : 0); };
  let n = 0; const out = [];
  for (const x of jvPortraitTous().map(x => [note(x), x]).sort((a, b) => b[0] - a[0] || (Date.parse(b[1].q) || 0) - (Date.parse(a[1].q) || 0)).map(z => z[1])) { const l = `- ${JV_THEME_NOM[x.th]} : ${x.t}`.slice(0, 220); if (n + l.length > (max || 1500)) break; n += l.length; out.push(l); }
  return out.join("\n");
}
var JV_PO_Q = "";
{ const f = cvContexte; cvContexte = async function(){
    let t = await f.apply(this, arguments);
    try { const P = jvPortraitUtile(JV_PO_Q, 1500); if (P) t += "\nSon portrait (sers-t'en pour anticiper : proposer, tenir compte de ses goûts et de ses rythmes ; ne le récite pas) :\n" + P; } catch (e) {}
    return t;
  }; }
{ const f = paintProches; paintProches = function(){
    f.apply(this, arguments);
    try {
      const box = $("cvProches"); if (!box) return; let d = $("cvPortrait"); if (!d) { d = document.createElement("div"); d.id = "cvPortrait"; box.after(d); }
      const L = jvPortraitTous(); d.innerHTML = `<div class="lab" style="margin-top:14px">Mon portrait</div>` + (L.length ? JV_THEMES.map(th => { const G = L.filter(x => x.th === th); return G.length ? `<details style="margin-top:6px"><summary class="small">${JV_THEME_NOM[th]} · ${G.length}</summary>${G.map(x => `<p class="small" style="margin:6px 0">${esc(x.t)} <button data-pof="${x.id}" style="margin-left:10px">oublier</button></p>`).join("")}</details>` : ""; }).join("") : `<p class="small">Il se remplit avec « faisons connaissance » ou le questionnaire importé.</p>`);
      d.querySelectorAll("[data-pof]").forEach(b => b.onclick = () => { if (b.dataset.sur) memForget([b.dataset.pof]).then(() => paintProches()); else { b.dataset.sur = 1; b.textContent = "confirmer"; } });
    } catch (e) {}
  }; }

/* --- recoupement : date, heure, lieu, personnes, sujet --- */
function jvConvives(i){
  const S1 = new Set(), N = "\\p{Lu}[\\p{L}'’-]+(?:\\s+\\p{Lu}[\\p{L}'’-]+)?";
  const m = String((i && i.title) || "").match(new RegExp(`(?:[Aa]vec|[Cc]hez)\\s+(${N}(?:(?:\\s*,\\s*|\\s+et\\s+)${N})*)`, "u"));
  if (m) m[1].split(/\s*,\s*|\s+et\s+/).forEach(x => S1.add(jvPlat(x.split(/\s+/)[0])));
  if (!S1.size && i && i.convNom && !i.convG) S1.add(jvPlat(String(i.convNom).split(/\s+/)[0]));
  return S1;
}
const jvMin = h => +h.slice(0, 2) * 60 + +h.slice(3, 5);
function jvRecoupe(a, b){
  if (!a || !b || !a.due || a.due !== b.due) return "autre";
  const x = jvPlat(a.title), y = jvPlat(b.title); if (JV_PAS_RDV.test(x) || JV_PAS_RDV.test(y)) return "autre";
  if (/\bmaison\b/.test(x) !== /\bmaison\b/.test(y)) return "autre";
  const la = busKey(a.place || ""), lb = busKey(b.place || ""), memeLieu = !!(la && lb && la.split(" ").some(w => w.length > 3 && lb.split(" ").includes(w)));
  if (la && lb && !memeLieu) return "autre";
  const rp = (z, i) => { const m = jvRepas(z); return m && i.time && /\b(?:resto|restaurant)\b/.test(z) ? (jvMin(i.time) < 960 ? "midi" : "soir") : m; };   // un restaurant à midi est un déjeuner
  const r = rp(x, a), s = rp(y, b); if (r && s && r !== s) return "autre";
  const ecart = a.time && b.time ? Math.abs(jvMin(a.time) - jvMin(b.time)) : null; if (ecart != null && ecart > 30) return "autre";
  const P = jvConvives(a), Q = jvConvives(b), commun = [...P].some(n => Q.has(n)), deux = P.size && Q.size;
  if (r && r === s) return deux && !commun ? "doute" : ecart ? "doute" : "meme";
  if (ecart === 0) { if (commun) return "meme"; if (deux) return memeLieu ? "doute" : "autre"; return jvMeme(a.title, b.title) ? "meme" : "autre"; }
  if (ecart == null && commun && (a.cat === "rdv" || b.cat === "rdv") && jvMeme(a.title, b.title)) return "meme";
  return "autre";
}
jvMemeRdv = function(a, b){ return jvRecoupe(a, b) === "meme"; };
/* une table, plusieurs convives : une seule entrée avec les noms */
function jvAjouteNoms(o, n){
  if (!jvConvives({ title: o.title }).size && o.convNom && !o.convG) o.title += " avec " + String(o.convNom).split(/\s+/)[0];
  const deja = jvConvives({ title: o.title }), brut = String(n.title || "").match(/(?:[Aa]vec|[Cc]hez)\s+(.+)$/);
  let noms = brut ? brut[1].split(/\s*,\s*|\s+et\s+/) : n.convNom && !n.convG ? [String(n.convNom).split(/\s+/)[0]] : [];
  noms = noms.map(z => z.trim()).filter(z => /^\p{Lu}/u.test(z) && !deja.has(jvPlat(z.split(/\s+/)[0])));
  if (!noms.length) return;
  o.title = (o.title + (deja.size ? " et " : " avec ") + noms.join(" et ")).slice(0, 160);
}
function jvReunir(sp, aId, bId){
  const st = spaceState(sp), a = (st.items || []).find(i => i.id === aId), b = (st.items || []).find(i => i.id === bId); if (!a || !b) return null;
  const avant = JSON.parse(JSON.stringify(a)), retire = JSON.parse(JSON.stringify(b));
  jvAjouteNoms(a, b); jvComplete(a, Object.assign({}, b, { title: "" })); delete a.table;
  st.items.splice(st.items.indexOf(b), 1); try { calDel(b); } catch (e) {} putSpace(sp, st); try { calSync(a); render(); } catch (e) {}
  return { a, annuler(){ const s2 = spaceState(sp), z = s2.items.find(i => i.id === aId); if (z) { Object.keys(z).forEach(k => delete z[k]); Object.assign(z, avant); calSync(z); } s2.items.unshift(retire); putSpace(sp, s2); calSync(retire); render(); } };
}
var JV_TABLE = null;
const JV_TABLE_Q = "Même table, monsieur ?";
function jvTableToast(){ const T = JV_TABLE; if (!T) return; toast(`${JV_TABLE_Q} « ${T.titre} »`, "même table", () => { jvReunir(T.sp, T.a, T.b); if (JV_TABLE === T) JV_TABLE = null; }, 12000); }
{ const f = jvNoterApply; jvNoterApply = function(x){
    let D = [];
    try { D = ((x && x.items) || []).filter(n => n && n.title && n.due).map(n => { const v = Object.assign({ place: jvPlace(n) }, n); if (S.items.some(o => !o.done && !isMemo(o) && jvRecoupe(o, v) === "meme")) return null; const o = S.items.find(o => !o.done && !isMemo(o) && jvRecoupe(o, v) === "doute"); return o ? { o, n } : null; }).filter(Boolean); } catch (e) {}
    const ids = new Set(S.items.map(i => i.id)), dits = f.apply(this, arguments);
    try { if (D.length) { const { o, n } = D[0], b = S.items.find(i => !ids.has(i.id) && i.due === n.due); if (b) { b.table = o.id; save(); JV_TABLE = { sp: SPACE, a: o.id, b: b.id, titre: o.title, at: Date.now(), neuf: true }; setTimeout(jvTableToast, 900); } } } catch (e) {}
    return dits;
  }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const t = String(text || "").trim(), T = JV_TABLE && Date.now() - JV_TABLE.at < 2 * 60000 ? JV_TABLE : null;
    if (T && t && !JV.busy && !jvFcOn()) {
      const n = jvPlat(t).replace(/[.!,]+/g, " ").replace(/\s+/g, " ").trim();
      const oui = /^(?:oui|ouais|meme table|c est la meme|c'est la meme|exact|tout a fait|ensemble)(?: (?:monsieur|c'est la meme table|la meme|meme table))?$/.test(n), non = /^(?:non|pas du tout|separement|ce sont deux (?:tables|rendez-vous))$/.test(n);
      if (oui || non) {
        JV_TABLE = null; let m;
        if (oui) { const r = jvReunir(T.sp, T.a, T.b); m = r ? `Réunis : ${r.a.title}.` : "Je ne retrouve plus les deux entrées, monsieur."; }
        else { const st = spaceState(T.sp), b = st.items.find(i => i.id === T.b); if (b) { delete b.table; putSpace(T.sp, st); } m = "Deux tables, donc. Je garde les deux."; }
        JV.view.push({ r: "u", t }, { r: "a", t: m, usd: 0, loc: 1 });
        if (opt && typeof opt.phrase === "function") opt.phrase(m); if (opt && opt.voix) { try { jvVoixPhrase(m); } catch (e) {} }
        try { cvSave(); cvPaint(); } catch (e) {} return true;
      }
      JV_TABLE = null;
    }
    JV_PO_Q = t;
    const r = await f.apply(this, arguments);
    try { if (JV_TABLE && JV_TABLE.neuf && !jvFcOn()) { JV_TABLE.neuf = false; JV_TABLE.at = Date.now(); JV.view.push({ r: "a", t: JV_TABLE_Q, usd: 0, loc: 1 }); if (opt && typeof opt.phrase === "function") opt.phrase(JV_TABLE_Q); if (opt && opt.voix) jvVoixPhrase(JV_TABLE_Q); cvSave(); cvPaint(); } } catch (e) {}
    return r;
  }; }

/* --- messages sur un même sujet : une seule entrée, et un bouton pour séparer --- */
{ const f = lecCreeFaire; lecCreeFaire = function(c, fa, sp){
    try {
      const n = { title: String((fa && fa.titre) || "").trim(), due: fa && fa.date, time: fa && fa.heure, place: (fa && fa.lieu) || "", convNom: c.nom, convG: !!c.g };
      const st = spaceState(sp), L = (st.items || []).filter(o => !o.done && !isMemo(o)), o = L.find(o => jvRecoupe(o, n) === "meme");
      if (o) {
        if (o.conv === c.id && lecN(o.title) === lecN(n.title)) return o;
        const avant = { title: o.title, time: o.time, place: o.place || "", note: o.note || "" };
        jvComplete(o, n);
        o.regroupe = (o.regroupe || []).concat({ id: uid(), de: lecNomCourt(c), conv: c.id, nom: c.nom, g: !!c.g, app: c.app || "", x: String((c.der && c.der.x) || "").slice(0, 300), f: { titre: n.title, date: fa.date, heure: fa.heure, lieu: fa.lieu }, avant, at: Date.now() }).slice(-8);
        putSpace(sp, st); LEC.change = true;
        const g = o.regroupe[o.regroupe.length - 1];
        setTimeout(() => toast(`regroupé avec « ${o.title} »`, "séparer", () => jvSepare(sp, o.id, g.id), 9000), 700);
        return o;
      }
      const d = L.find(o => jvRecoupe(o, n) === "doute");
      if (d) {
        const memeTitre = L.some(o => lecN(o.title) === lecN(n.title)), p = String(c.nom || "").split(/\s+/)[0];
        const fa2 = memeTitre && !c.g && p ? Object.assign({}, fa, { titre: n.title + " avec " + p }) : fa;
        const garde = jvMemeRdv; let it; jvMemeRdv = () => false; try { it = f.call(this, c, fa2, sp); } finally { jvMemeRdv = garde; }
        if (it) { const s2 = spaceState(sp), z = s2.items.find(i => i.id === it.id); if (z) { z.table = d.id; putSpace(sp, s2); } JV_TABLE = { sp, a: d.id, b: it.id, titre: d.title, at: Date.now() }; setTimeout(jvTableToast, 900); }
        return it;
      }
    } catch (e) {}
    return f.apply(this, arguments);
  }; }
function jvSepare(sp, id, gid){
  const st = spaceState(sp), o = (st.items || []).find(i => i.id === id), g = o && (o.regroupe || []).find(z => z.id === gid); if (!g) return null;
  /* le dernier regroupement se défait exactement ; un plus ancien ne rend que son entrée */
  if (o.regroupe[o.regroupe.length - 1] === g) Object.assign(o, g.avant);
  o.regroupe = o.regroupe.filter(z => z !== g);
  const f = g.f, d = /^\d{4}-\d\d-\d\d$/.test(f.date || "") ? f.date : null, h = /^\d\d:\d\d$/.test(f.heure || "") ? f.heure : null;
  const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "lecteur", raw: g.x, title: f.titre, cat: h ? "rdv" : "tache", ch: "", u: 2, due: d, time: d ? h : null, note: ((g.app ? g.app + " · " : "") + g.de).slice(0, 120), place: f.lieu || "", orig: null, conv: g.conv, convNom: g.nom, convG: g.g, convApp: g.app };
  st.items.unshift(it); putSpace(sp, st); try { calSync(o); calSync(it); render(); } catch (e) {}
  return it;
}
{ const f = openEdit; openEdit = function(it){
    const r = f.apply(this, arguments);
    try {
      let d = $("eGroupe"); if (!d) { d = document.createElement("div"); d.id = "eGroupe"; $("eNote").after(d); }
      const autre = it.table && S.items.find(i => i.id === it.table && !i.done);
      d.innerHTML = (it.regroupe || []).map(g => `<p class="small" style="margin:8px 0">Regroupé : ${esc(g.de)}, « ${esc(g.f.titre || "")} » <button data-sep="${g.id}" style="margin-left:10px">séparer</button></p>`).join("") + (autre ? `<p class="small" style="margin:8px 0">${JV_TABLE_Q} « ${esc(autre.title)} » <button data-tab="1" style="margin-left:10px">réunir</button></p>` : "");
      d.querySelectorAll("[data-sep]").forEach(b => b.onclick = () => { jvSepare(SPACE, it.id, b.dataset.sep); hide(); toast("séparé"); });
      const t = d.querySelector("[data-tab]"); if (t) t.onclick = () => { const z = jvReunir(SPACE, autre.id, it.id); hide(); if (z) toast("réunis", "annuler", () => z.annuler()); };
    } catch (e) {}
    return r;
  }; }
{ const f = jvSysUnique; jvSysUnique = function(){ const t = f.apply(this, arguments); return t ? t + "\n- Un rendez-vous peut réunir plusieurs convives : une seule entrée avec leurs noms (« Dîner avec Julie et Marc »). Deux noms différents au même repas sans certitude : note, sans poser la question ; le téléphone demande « Même table, monsieur ? »." : t; }; }

/* --- les transcriptions lentes : on mesure chaque étape avant de toucher à la dictée --- */
var JV_VOXM = null;
{ const f = sendVox; sendVox = function(r, o, forceWav){
    try { if (r && !forceWav) { const e = JV_ECOUTE; JV_VOXM = { at: Date.now(), dur: Math.round(r.dur * 10) / 10, att: e ? Math.round((Date.now() - e.fin) / 100) / 10 : null, ko: Math.round(((r.blob && r.blob.size) || 0) / 1024), wav: LS.get("tempo_voxfmt", "") === "wav" || !r.blob ? 1 : 0 }; } else if (JV_VOXM && forceWav) { JV_VOXM.wav = 1; JV_VOXM.ko = Math.round(r.pcmLen * 2 / 1024); JV_VOXM.refait = 1; } } catch (e) {}
    return f.apply(this, arguments);
  }; }
{ const f = capture; capture = function(text, src){
    try { const m = JV_VOXM; if (m && src === "voix") { JV_VOXM = null; if (Date.now() - m.at < 120000) { m.tr = Math.round((Date.now() - m.at) / 100) / 10; const L = LS.get("jv_vox_mesures", []) || []; L.push(m); LS.set("jv_vox_mesures", L.slice(-15)); } } } catch (e) {}
    return f.apply(this, arguments);
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { const L = LS.get("jv_vox_mesures", []) || []; if (L.length) t += "\n\nLOT 95 · TRANSCRIPTIONS (attente avant envoi, envoi + transcription)\n" + L.map(m => `  ${jvDt34(m.at)} · audio ${jvS(m.dur)} s · ${m.ko} Ko${m.wav ? " wav" : ""}${m.refait ? " refait" : ""} · attente ${jvS(m.att)} s · transcription ${jvS(m.tr)} s`).join("\n"); t += `\nportrait ${jvPortraitTous().length} faits`; } catch (e) {}
    return t;
  }; }

/* ===== lot 96 : le contexte — le carnet du jour, les fils d'événement, le grand modèle sur les fils ===== */
const JV_FILS_LS = "jv_fils", JV_CARNET_LS = "jv_carnet";
const jvFils = () => { const L = LS.get(JV_FILS_LS, []); return Array.isArray(L) ? L : []; };
const jvFilsSet = L => LS.set(JV_FILS_LS, L.filter(f => f && (!f.clos || Date.now() - (f.maj || 0) < 30 * 864e5)).slice(-30));
const jvProcheDate = d => !!d && Math.abs((Date.parse(d + "T12:00:00") - Date.now()) / 864e5) < 2.6;
function jvFilNom(id){ const f = jvFils().find(f => f.id === id); return f ? f.titre : "?"; }
function jvFilTrouve(ref){
  ref = String(ref || "").trim(); if (!ref) return null; const k = busKey(ref), L = jvFils();
  return L.find(f => f.id === ref) || L.find(f => busKey(f.titre) === k) || L.find(f => !f.clos && k.length > 3 && (busKey(f.titre).includes(k) || k.includes(busKey(f.titre)))) || null;
}
function jvFilPour(ref, date){
  let f = jvFilTrouve(ref); if (f) return f;
  ref = String(ref || "").trim(); if (ref.length < 3 || /^fil[a-z0-9]{6,}$/.test(ref)) return null;
  f = { id: "fil" + uid(), titre: ref.slice(0, 80), date: /^\d{4}-\d\d-\d\d$/.test(date || "") ? date : today(), qui: [], faits: [], at: Date.now(), maj: Date.now() };
  const L = jvFils(); L.push(f); jvFilsSet(L); return f;
}
function jvFilMaj(f){ const L = jvFils(), i = L.findIndex(z => z.id === f.id); f.maj = Date.now(); if (i >= 0) L[i] = f; else L.push(f); jvFilsSet(L); }
function jvFilItems(f){
  const out = []; for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (i.fil === f.id) out.push(Object.assign({ _sp: sp }, i));
  return out.sort((a, b) => ((a.due || "9") + (a.time || "99")).localeCompare((b.due || "9") + (b.time || "99")));
}
const jvFilsActifs = () => jvFils().filter(f => !f.clos && ((f.date || "") >= ymd(addDays(-1)) || Date.now() - (f.maj || 0) < 2 * 864e5 || jvFilItems(f).some(i => !i.done && (i.due || "") >= today())));
function jvFilLier(f, ids, retire){
  const I = new Set((ids || []).map(String)); if (!I.size) return 0; let n = 0;
  for (const sp of ["pro", "perso"]) { const st = spaceState(sp); let ch = false;
    for (const i of st.items || []) if (I.has(i.id)) { if (retire) { if (i.fil) { delete i.fil; ch = true; n++; } } else if (i.fil !== f.id) { i.fil = f.id; ch = true; n++; } }
    if (ch) putSpace(sp, st); }
  return n;
}
const jvUniq = (A, B, max) => { const out = [], vu = new Set(); for (const x of [...(A || []), ...(B || [])].map(z => String(z || "").trim().slice(0, 160)).filter(Boolean)) { const k = busKey(x); if (!vu.has(k)) { vu.add(k); out.push(x); } } return out.slice(-max); };
function jvFilApply(x){
  if (!x) return null;
  const a = x.action || "completer", ref = x.fil || x.titre;
  const f = a === "creer" ? jvFilPour(x.titre || x.fil, x.date) : jvFilTrouve(ref) || (x.titre ? jvFilPour(x.titre, x.date) : null);
  if (!f) return null;
  if (x.titre && a === "renommer") f.titre = String(x.titre).slice(0, 80);
  if (/^\d{4}-\d\d-\d\d$/.test(x.date || "")) f.date = x.date;
  f.qui = jvUniq(f.qui, x.qui, 12); f.faits = jvUniq(f.faits, x.faits, 15);
  if (a === "clore") f.clos = true;
  jvFilMaj(f);
  jvFilLier(f, x.ids); jvFilLier(f, x.detacher_ids, true);
  try { render(); } catch (e) {}
  return f;
}
CV_TOOLS.push({ name: "fil", description: "Les fils d'événement : plusieurs entrées qui servent un même événement (une fête : les courses, la préparation de la salle, le restaurant après, le VTC d'un invité). Crée le fil, rattache les entrées existantes (ids), garde qui y participe et les faits qu'il explique (« le VTC est pour Thomas »). Pour une entrée que tu crées avec noter, mets plutôt le titre du fil dans son champ fil.",
  input_schema: { type: "object", properties: {
    action: { type: "string", enum: ["creer", "completer", "renommer", "clore"] },
    fil: { type: "string", description: "id ou titre d'un fil existant (voir <fils>)" },
    titre: { type: "string", description: "Titre court de l'événement (« Anniversaire de Thomas »)." },
    date: { type: "string", description: "AAAA-MM-JJ, le jour de l'événement." },
    qui: { type: "array", items: { type: "string" }, description: "Les personnes qui y participent." },
    faits: { type: "array", items: { type: "string" }, description: "Ce qu'il a expliqué, une phrase courte chacun (qui fait quoi, pour qui, l'enchaînement)." },
    ids: { type: "array", items: { type: "string" }, description: "Entrées existantes à rattacher." },
    detacher_ids: { type: "array", items: { type: "string" } } } } });
try {
  const nt = CV_TOOLS.find(t => t.name === "noter"), P = nt && nt.input_schema.properties.items.items.properties;
  if (P && !P.fil) P.fil = { type: "string", description: "Titre (ou id) du fil d'événement que sert cette entrée, s'il y en a un ; un fil absent est créé." };
  Object.values(JV_AGENTS).forEach(a => { if (a.outils && a.outils.includes("noter") && !a.outils.includes("fil")) a.outils.push("fil"); });
} catch (e) {}
/* une entrée créée avec un fil y est rattachée */
{ const f = jvNoterApply; jvNoterApply = function(x){
    const avant = new Set(); try { ["pro", "perso"].forEach(sp => (spaceState(sp).items || []).forEach(i => avant.add(i.id))); } catch (e) {}
    const dits = f.apply(this, arguments);
    try {
      const L = ((x && x.items) || []).filter(n => n && n.fil && n.title);
      if (L.length) {
        const neufs = []; ["pro", "perso"].forEach(sp => (spaceState(sp).items || []).forEach(i => { if (!avant.has(i.id)) neufs.push(i); }));
        for (const i of neufs) {
          const n = L.find(n => busKey(n.title) === busKey(i.title)) || (L.length === 1 && neufs.length === 1 ? L[0] : null) || L.find(n => busKey(i.title).includes(busKey(n.title)) || busKey(n.title).includes(busKey(i.title)));
          if (!n) continue; const fl = jvFilPour(n.fil, n.due || i.due); if (fl) jvFilLier(fl, [i.id]);
        }
      }
      const U = ((x && x.updates) || []).filter(u => u && u.id && u.fil); U.forEach(u => { const fl = jvFilPour(u.fil); if (fl) jvFilLier(fl, [u.id]); });
    } catch (e) {}
    return dits;
  }; }
function jvFilsContexte(){
  const A = jvFilsActifs().slice(-4); if (!A.length) return "";
  const td = today(), dm = ymd(addDays(1)), q = d => d === td ? "aujourd'hui" : d === dm ? "demain" : d || "sans date";
  const T = A.map(f => {
    const it = jvFilItems(f).map(i => `  - ${q(i.due)}${i.time ? " " + i.time : ""} · ${i.title}${i.place ? " (" + i.place + ")" : ""}${i.note ? " — " + String(i.note).replace(/\s+/g, " ").slice(0, 80) : ""}${i.done ? " · fait" : ""} · id=${i.id}`);
    return `Fil « ${f.titre} » (${q(f.date)}) · id=${f.id}${f.qui.length ? " · avec " + f.qui.join(", ") : ""}${f.faits.length ? "\n  ce qu'il a expliqué : " + f.faits.join(" ; ") : ""}${it.length ? "\n  le déroulé :\n" + it.join("\n") : ""}`;
  }).join("\n");
  return "Ses fils d'événement (les étapes liées) :\n" + T.slice(0, 2600);
}
/* le carnet du jour : ce qu'il explique reste jusqu'au soir, même après 30 min de pause ou plus de six échanges */
const jvCarnetCle = () => ymd(new Date(Date.now() - 4 * 3600e3));
function jvCarnetNote(t, r){
  t = String(t || "").replace(/\s+/g, " ").trim(); if (!t || /^Mon brief du jour/.test(t)) return;
  let C = LS.get(JV_CARNET_LS, null); if (!C || C.d !== jvCarnetCle()) C = { d: jvCarnetCle(), L: [] };
  C.L.push({ at: Date.now(), t: t.slice(0, 300), r: String(r || "").replace(/\s+/g, " ").trim().slice(0, 160) }); C.L = C.L.slice(-60);
  LS.set(JV_CARNET_LS, C);
}
const jvCarnetLigne = e => `- ${hm(new Date(e.at))} lui : « ${e.t} »${e.r ? ` → Nestor : « ${e.r} »` : ""}`;
function jvCarnetTexte(L, max){ const out = []; let n = 0; for (const e of L.slice().reverse()) { const l = jvCarnetLigne(e); if (n + l.length > max) break; n += l.length; out.unshift(l); } return out.join("\n"); }
/* la partie figée (mise en cache chez Claude) ne se refait que tous les huit échanges ou toutes les 50 minutes */
function jvCarnetPrepare(){
  const C = LS.get(JV_CARNET_LS, null); if (!C || C.d !== jvCarnetCle() || !C.L.length) return [];
  let F = C.fige; const apres = C.L.filter(e => !F || e.at > F.jusqua);
  if (!F || apres.length >= 8 || Date.now() - F.at > 50 * 60e3) { C.fige = { at: Date.now(), jusqua: C.L[C.L.length - 1].at, txt: jvCarnetTexte(C.L, 3200) }; LS.set(JV_CARNET_LS, C); return []; }
  return apres;
}
{ const f = cvContexte; cvContexte = async function(){
    let t = await f.apply(this, arguments);
    try { const F = jvFilsContexte(); if (F) t += "\n" + F; } catch (e) {}
    try {
      const fen = JV.msgs.slice(JV.from != null ? JV.from : cvFenetre()).map(m => typeof m.content === "string" ? m.content : "").join("\n");
      const Q = jvCarnetPrepare().filter(e => !fen.includes(e.t.slice(0, 80)));
      if (Q.length) t += "\nIl vient aussi de dire (suite du carnet du jour) :\n" + Q.map(jvCarnetLigne).join("\n");
    } catch (e) {}
    return t;
  }; }
{ const f = cvCorps; cvCorps = function(from, niv){
    const c = f.apply(this, arguments);
    try {
      const C = LS.get(JV_CARNET_LS, null), tx = !jvFcOn() && C && C.d === jvCarnetCle() && C.fige && C.fige.txt;
      if (tx) { const b = "\n\nLe carnet du jour (ce qu'il t'a dit aujourd'hui, du plus ancien au plus récent ; sers-t'en pour relier ce qu'il dit maintenant)\n" + tx;
        if (Array.isArray(c.system)) c.system = c.system.concat({ type: "text", text: b, cache_control: { type: "ephemeral", ttl: "1h" } }); else c.system = String(c.system) + b; }
    } catch (e) {}
    return c;
  }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const t = String(text || "").trim(), n = JV.view.length, fc = jvFcOn() || jvFcDemande(t);
    const r = await f.apply(this, arguments);
    try { if (t && !fc && !(opt && opt.spec) && r !== false) { const A = JV.view.slice(n).filter(v => v.r === "a" && v.t && !v.vanne).map(v => v.t); jvCarnetNote(t, A.join(" ")); } } catch (e) {}
    return r;
  }; }
/* ce qui touche à un fil part au grand modèle : il voit tout le déroulé */
const JV_FIL_VIDES = new Set(["deman", "soir", "matin", "midi", "heure", "faire", "aller", "passe", "monsi", "nesto", "rappe", "note"]);
function jvFilConcerne(text){
  const A = jvFilsActifs(); if (!A.length) return null;
  const T = new Set(cvToks(text).map(cvStem).filter(w => !JV_FIL_VIDES.has(w)));
  for (const f of A) {
    const K = new Set(); [f.titre].concat(f.qui || []).forEach(z => cvToks(z).forEach(w => K.add(cvStem(w))));
    jvFilItems(f).forEach(i => cvToks(i.title).forEach(w => K.add(cvStem(w))));
    if ([...T].some(w => K.has(w))) return f;
  }
  return null;
}
{ const f = jvAiguillage; jvAiguillage = async function(text, opt){
    const R = await f.apply(this, arguments);
    try { if (R && R.ag !== "majordome" && jvFilConcerne(text)) { JV_ROUTE = jvAgent("majordome", "fil", R.tri); JV_ROUTE_DER = { ag: "majordome", at: Date.now() }; return JV_ROUTE; } } catch (e) {}
    return R;
  }; }
{ const f = jvSysUnique; jvSysUnique = function(){ const t = f.apply(this, arguments); return t ? t + `
- Les fils d'événement (<fils> dans le contexte) : quand plusieurs entrées servent un même événement (les courses pour la fête, la préparation de la salle, l'accueil, le restaurant après, le VTC d'un invité), rattache-les à un fil (champ fil de noter pour une nouvelle entrée, outil fil pour les existantes) et range dans faits ce qu'il explique : qui participe, pour qui est quoi, l'enchaînement. Une chose isolée n'a pas de fil.
- Quand il change une étape d'un fil, regarde les autres étapes et dis en une ligne ce que ça change pour elles, ou rien. Les liens sont évidents : ne demande pas. Un vrai doute : une seule question.
- Le carnet du jour te dit ce qu'il a expliqué plus tôt : relie-le à ce qu'il dit maintenant, ne lui fais jamais répéter.` : t; }; }
{ const f = openEdit; openEdit = function(it){
    const r = f.apply(this, arguments);
    try {
      let d = $("eFil"); if (!d) { d = document.createElement("div"); d.id = "eFil"; ($("eGroupe") || $("eNote")).after(d); }
      const fl = it.fil && jvFils().find(f => f.id === it.fil);
      d.innerHTML = fl ? `<p class="small" style="margin:8px 0">Fil : ${esc(fl.titre)}${fl.qui.length ? " · " + esc(fl.qui.join(", ")) : ""} <button id="eFilX" style="margin-left:10px">détacher</button></p>` : "";
      const b = $("eFilX"); if (b) b.onclick = () => { jvFilLier(fl, [it.id], true); hide(); toast("détaché du fil"); };
    } catch (e) {}
    return r;
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { const C = LS.get(JV_CARNET_LS, null), A = jvFilsActifs(); t += `\n\nLOT 96 · CONTEXTE\ncarnet du jour ${C && C.d === jvCarnetCle() ? C.L.length : 0} phrase(s) · figé ${C && C.fige ? hm(new Date(C.fige.at)) : "—"}\nfils actifs ${A.length}${A.length ? " : " + A.map(f => `${f.titre.length} car., ${jvFilItems(f).length} étape(s), ${f.faits.length} fait(s)`).join(" · ") : ""}`; } catch (e) {}
    return t;
  }; }

/* ===== lot 97 : réfléchir pendant qu'il parle — dictée en direct (Mistral temps réel), réflexion anticipée, réflexes ===== */
const V_RT = V_FN.replace(/^https:/, "wss:").replace("tempo-voice", "copilote-direct");
const jvDirectOn = () => !!CFG.vDirect && voxOn() && typeof WebSocket === "function";
const jvStat = (k, x) => { try { const L = LS.get(k, []) || []; L.push(Object.assign({ at: Date.now() }, x)); LS.set(k, L.slice(-20)); } catch (e) {} };
var JV_RT_V = null;
function jvRtOuvre(V){
  let ws; try { ws = new WebSocket(V_RT); } catch (e) { return; }
  ws.binaryType = "arraybuffer";
  const rt = V.rt = { ws, txt: "", ok: false, ko: false, fin: false, done: false, at: Date.now(), file: [] }; JV_RT_V = V;
  const envoie = a => { if (rt.ko || rt.fin) return; try { if (ws.readyState === 1) ws.send(a); else if (rt.file.length < 300) rt.file.push(a); } catch (e) {} };
  V.pcm.forEach(a => rt.file.push(a));
  const push = V.pcm.push.bind(V.pcm);
  V.pcm.push = (...a) => { a.forEach(envoie); return push(...a); };
  ws.onopen = () => { try { ws.send(JSON.stringify({ type: "start", key: CFG.mkey, jeton: jetonMem(), device: DEVICE, bias: voxBias(), delay: 480 })); rt.file.splice(0).forEach(x => ws.send(x)); } catch (e) { jvRtKo(V, "ouverture"); } };
  ws.onmessage = e => { let m = null; try { m = JSON.parse(e.data); } catch (er) { return; } try { jvRtEvt(V, m); } catch (er) {} };
  ws.onerror = () => jvRtKo(V, "réseau");
  ws.onclose = () => { if (!rt.done) jvRtKo(V, "fermé"); };
  setTimeout(() => { if (!rt.ok && !rt.ko && !rt.done) jvRtKo(V, "délai"); }, 4000);
}
function jvRtKo(V, why){
  const rt = V && V.rt; if (!rt || rt.ko || rt.done) return;
  rt.ko = true; try { rt.ws.close(); } catch (e) {}
  try { jvBN("erreur", "écoute", "direct : " + why); } catch (e) {}
  jvSpecAnnule("direct coupé");
  if (rt.attend) rt.attend();
}
function jvRtEvt(V, m){
  const rt = V.rt; if (!rt || rt.ko) return;
  if (m.t === "pret") { rt.ok = true; return; }
  if (m.t === "d") { rt.txt += m.x || ""; if (VOICE === V) { try { $("live").textContent = rt.txt.trim(); } catch (e) {} } return; }
  if (m.t === "tour") {
    if (m.e === "start") { rt.parle = true; V.spoke = true; }
    else if (m.e === "eager_end") { rt.eager = Date.now(); if (!rt.fin) jvSpecDebut(rt.txt.trim(), V); }
    else if (m.e === "resume") { rt.eager = 0; jvSpecAnnule("reprise"); }
    else if (m.e === "end") { rt.tour = Date.now(); jvRtFin(V); }
    return;
  }
  if (m.t === "fin") { rt.done = true; rt.final = String(m.x || "").trim(); try { voxStore(m); voxWarn(); } catch (e) {} if (rt.attend) rt.attend(); try { rt.ws.close(); } catch (e) {} return; }
  if (m.t === "capped") { try { voxStore(Object.assign({ ok: true }, m)); } catch (e) {} jvRtKo(V, "plafond du mois"); return; }
  if (m.t === "err") jvRtKo(V, m.e || "erreur");
}
/* la fin de son tour : le texte est déjà là, il n'y a plus rien à transcrire */
async function jvRtFin(V, r){
  const rt = V && V.rt; if (!rt || rt.fin || rt.ko) return false; rt.fin = true;
  const o = V.opts || {}, fin = V.lastLoud || Date.now();
  try { jvEcouteFin(fin, "direct"); } catch (e) {}
  if (VOICE === V) { listening = false; clearTimeout(silT); try { $("acts").classList.remove("show"); ringState("think"); } catch (e) {} vib(8); }
  rt.rec = r || await stopRec();
  try { rt.ws.send(JSON.stringify({ type: "fin" })); } catch (e) {}
  if (!rt.done && !rt.ko) await new Promise(res => { rt.attend = res; setTimeout(res, 1800); });
  if (rt.ko) { jvSpecAnnule("direct coupé"); if (rt.rec && (rt.rec.blob || rt.rec.pcmLen)) return jvSendVox0(rt.rec, o); idle(); return true; }
  const t = String(rt.final || rt.txt).replace(/[\s.,]*(c'?est tout|fin de la note)[\s.!]*$/i, "").trim();
  const M = { dur: rt.rec ? Math.round(rt.rec.dur * 10) / 10 : null, ecoute: Math.round((Date.now() - fin) / 100) / 10, tour: rt.tour ? Math.round((rt.tour - fin) / 100) / 10 : null, final: rt.done ? 1 : 0 }, S0 = JV_SPEC;
  if (!t) { jvSpecAnnule("vide"); jvStat("jv_direct", Object.assign(M, { spec: "-" })); idle(); toast("je n'ai rien entendu"); return true; }
  try { $("live").textContent = t; } catch (e) {}
  await jvSpecFin(t, o);
  jvStat("jv_direct", Object.assign(M, { spec: !S0 ? "non" : S0.etat === "ok" ? "gardée" : "refaite" }));
  return true;
}
/* la batterie de secours : l'enregistrement complet part comme avant si le direct ne répond pas */
var jvSendVox0 = sendVox;
{ const f = sendVox; jvSendVox0 = f; sendVox = function(r, o, forceWav){
    try {
      const V = JV_RT_V, rt = V && V.rt;
      if (rt && !rt.ko && !rt.fin && !rt.done && !forceWav) { if (rt.ok) { jvRtFin(V, r); return; } jvRtKo(V, "pas prêt"); }
    } catch (e) {}
    return f.apply(this, arguments);
  }; }
{ const f = startRec; startRec = async function(opts){
    const r = await f.apply(this, arguments);
    try { const V = VOICE; if (V && V.proc && V.opts === opts && jvDirectOn() && !V.rt) jvRtOuvre(V); } catch (e) {}
    return r;
  }; }
/* la fin de phrase : en direct, c'est Mistral qui la dit, ou le téléphone après son silence (v150) ; sinon, une voix basse ferme quand même, et un long récit a droit à son souffle */
{ const f = recTick; recTick = function(V){
    const sil = CFG.silence;
    try {
      if (VOICE === V && V.rt && V.rt.ok && !V.rt.ko && !V.rt.fin) {
        if (V.spoke && Date.now() - (V.lastLoud || V.t0) > 4500) { jvRtFin(V); return; }   // le tour ne vient pas : on n'attend pas plus
        const tx = String(V.rt.txt || "").trim();
        if (sil > 0 && V.spoke && tx && Date.now() - (V.lastLoud || V.t0) > jvSilFin(tx, Date.now() - V.t0) * 1000) { jvRtFin(V); return; }
        CFG.silence = 0;
      } else if (VOICE === V && V.proc && sil > 0) {
        const n = Date.now();
        if (!V.spoke && (V.loud || 0) >= 4 && (V.lastLoud || V.t0) - V.t0 > 400 && n - V.lastLoud > sil * 1000 + 1200) { jvStat("jv_voixbasse", { loud: V.loud }); validate(); return; }
        if (V.spoke && n - V.t0 > 7000) CFG.silence = Math.max(sil, n - V.t0 > 15000 ? 2 : 1.2);
      }
      return f.apply(this, arguments);
    } finally { CFG.silence = sil; }
  }; }

/* --- la réflexion anticipée : Claude part à la « fin probable » ; rien n'est dit ni fait avant la vraie fin --- */
var JV_SPEC = null;
const JV_SPEC_LOCAL = /\b(?:reveil\w*|alarme|minuteur|chrono\w*|colis|rapport|bilan|recap\w*|stop|tais[- ]toi|silence|plus fort|moins fort|nouvelle conversation)\b/;
function jvSpecOk(t){
  const n = norm(t);
  return CFG.jvSpec !== false && !!CFG.key && jvUniqueOn() && !JV.busy && !JV_SPEC && t.length >= 18 && t.split(/\s+/).length >= 4
    && !(JV_TABLE && Date.now() - JV_TABLE.at < 120000) && !(JV_PHRASE && Date.now() - JV_PHRASE.at < 60000) && !JV_INACHEVE.test(t)
    && !JV_SPEC_LOCAL.test(n) && !jvReflexeVoit(t) && !(typeof jvAppel === "function" && jvAppel(t) !== null) && !(typeof jvSuiteOn === "function" && jvSuiteOn());
}
const jvSpecErr = () => { const e = new Error("réflexion anticipée annulée"); e.spec = true; return e; };
function jvSpecDebut(t, V){
  t = String(t || "").replace(/[\s.,]*(c'?est tout|fin de la note)[\s.!]*$/i, "").trim();
  if (!jvSpecOk(t)) return null;
  let rep; const gate = new Promise(r => rep = r);
  const S = JV_SPEC = { t, at: Date.now(), etat: "attente", gate, av: new Set(JV.view), am: new Set(JV.msgs) };
  S.oui = () => { if (S.etat === "attente") { S.etat = "ok"; rep(true); } };
  S.non = () => { if (S.etat === "attente") { S.etat = "annule"; rep(false); } };
  try { jvEcouteFin(V && V.lastLoud, "direct"); jvEcoutePrete(); } catch (e) {}
  S.p = Promise.resolve().then(() => cvVisible() ? cvSend(t, { voix: true }) : jvCerveau(t, "voix")).catch(() => false);
  try { if (V && VOICE === V) { ringState("on"); hint(listenHint(V.opts || {})); } } catch (e) {}
  return S;
}
function jvSpecAnnule(why){
  const S = JV_SPEC; if (!S) return Promise.resolve();
  if (S.etat !== "attente") return S.fini || Promise.resolve();
  S.non(); S.why = why || "";
  S.fini = S.p.then(() => { try { JV.view = JV.view.filter(v => S.av.has(v)); JV.msgs = JV.msgs.filter(m => S.am.has(m)); cvSave(); cvPaint(); } catch (e) {} }).catch(() => {}).finally(() => { if (JV_SPEC === S) JV_SPEC = null; });
  jvStat("jv_spec", { r: "annulée", why: S.why, ms: Date.now() - S.at });
  return S.fini;
}
const jvSpecNorm = t => norm(t).replace(/[^a-z0-9 ]+/g, " ").replace(/\s+/g, " ").trim();
async function jvSpecFin(t, o){
  const S = JV_SPEC;
  if (S && S.etat === "attente" && jvSpecNorm(S.t) === jvSpecNorm(t)) {
    S.oui(); jvStat("jv_spec", { r: "gardée", ms: Date.now() - S.at });
    const r = await S.p; if (JV_SPEC === S) JV_SPEC = null;
    if (r === false) return capture(t, "voix", undefined, o && o.cr ? { cr: o.cr } : undefined);
    return r;
  }
  if (S) await jvSpecAnnule("texte différent");
  return capture(t, "voix", undefined, o && o.cr ? { cr: o.cr } : undefined);
}
/* tant qu'il n'a pas fini : la réponse se prépare, rien ne s'affiche ni ne se dit, aucun outil ne tourne */
{ const f = cvCallFlux; cvCallFlux = async function(extras, surTexte, effort){
    const S = JV_SPEC;
    if (!S || S.etat === "ok") return f.apply(this, arguments);
    if (S.etat === "annule") { JV_CHRONO = null; throw jvSpecErr(); }
    const buf = []; let lache = false;
    const st = typeof surTexte === "function" ? (x => { if (lache) surTexte(x); else buf.push(x); }) : surTexte;
    const p = f.call(this, extras, st, effort); p.catch(() => {});
    const r = await Promise.race([p, S.gate.then(v => v ? p : Promise.reject(jvSpecErr()))]).catch(e => { if (e && e.spec) JV_CHRONO = null; throw e; });
    if (!(await S.gate)) { JV_CHRONO = null; throw jvSpecErr(); }
    lache = true; buf.forEach(x => surTexte(x));
    return r;
  }; }
{ const f = jvBN; jvBN = function(k, etape){ if (JV_SPEC && JV_SPEC.etat === "annule" && (k === "erreur" || k === "lenteur") && etape !== "écoute") return null; return f.apply(this, arguments); }; }

/* --- les réflexes : ce qu'il dit tout le temps se fait sur le téléphone, sans attendre Claude --- */
function jvReflexeUn(q){
  const T = [...new Set(cvToks(q).map(cvStem))]; if (!T.length) return null;
  const L = S.items.filter(i => !i.done && !isMemo(i) && (() => { const K = new Set(cvToks(i.title).map(cvStem)); return T.every(w => K.has(w)); })());
  if (L.length !== 1) return null;
  const it = L[0]; return it.fil || jvSensible(it.title) ? null : it;
}
const JV_RX_FAIT = [/^(?:c'?est fait|c est fait|fait|j'ai fini|termine)\s*[:,]?\s+(.{3,80})$/, /^(.{3,80}?)\s*,?\s*(?:c'?est fait|c est fait|c'?est regle|c est regle|est fait|est faite|fini|termine)$/];
const JV_RX_REPORT = /^(?:reporte|decale|repousse|deplace)\s+(.{3,60}?)\s+(?:a|au|pour|jusqu'a|jusqu a)\s+(.{2,40})$/;
const JV_RX_RAPPEL = /^rappelle[- ]moi\s+(?:de\s+|d'|qu'|que\s+)?(.{3,140})$/;
const jvReflexeN = t => norm(t).replace(/[’]/g, "'").replace(/[.!?]+$/, "").replace(/\s+/g, " ").trim();
function jvReflexeVoit(t){ const n = jvReflexeN(t); return CFG.jvReflexes !== false && (JV_RX_FAIT.some(r => r.test(n)) || JV_RX_REPORT.test(n) || JV_RX_RAPPEL.test(n)); }
function jvReflexe(t){
  const n = jvReflexeN(t); let m, it, base, cat, undo, trace;
  if ((m = JV_RX_FAIT.map(r => n.match(r)).find(Boolean))) {
    it = jvReflexeUn(m[1]); if (!it) return false;
    const snap = JSON.parse(JSON.stringify(it)); markDone(it);
    undo = () => { if (it.done) unDone(it); Object.keys(it).forEach(k => delete it[k]); Object.assign(it, snap); calSync(it); };
    base = "C'est fait, monsieur."; cat = "fait"; trace = "coché fait : " + it.title;
  } else if ((m = n.match(JV_RX_REPORT))) {
    const w = parseWhen(m[2]); if (!w.due && !w.time) return false;
    it = jvReflexeUn(m[1]); if (!it) return false;
    const snap = JSON.parse(JSON.stringify(it));
    if (w.due) it.due = w.due; if (w.time) { it.time = w.time; if (!it.due) it.due = today(); } it.notified = false; it.ppN = (+it.ppN || 0) + 1; calSync(it);
    undo = () => { Object.keys(it).forEach(k => delete it[k]); Object.assign(it, snap); calSync(it); };
    base = "Reporté, monsieur."; cat = "report"; trace = "reporté : " + it.title + " → " + (it.due || "") + (it.time ? " " + it.time : "");
  } else if ((m = n.match(JV_RX_RAPPEL))) {
    const w = parseWhen(t); if (!w.due && !w.time) return false;
    const P = localParse(t); if (!P || P.length !== 1 || !P[0].title || P[0].title.length < 3 || !(P[0].due || P[0].time)) return false;
    it = Object.assign({ id: uid(), created: Date.now(), done: false, doneAt: null, src: "voix", raw: t, orig: null }, P[0]);
    it.title = String(it.title).replace(/^rappelle[- ]moi\s+(?:de\s+|d['’]\s*|qu['’]\s*|que\s+)?/i, "").replace(/^./, c => c.toUpperCase()); if (it.title.length < 3) return false;
    if (it.time && !it.due) it.due = today();
    S.items.unshift(it); calSync(it); LAST = { ids: [it.id], at: Date.now() };
    undo = () => { try { calDel(it); } catch (e) {} S.items = S.items.filter(i => i.id !== it.id); };
    base = "Noté, monsieur."; cat = jvCatSecours(t, true); trace = "noté : " + it.title + " (" + (it.due || "") + (it.time ? " " + it.time : "") + ", id=" + it.id + ")";
  } else return false;
  save(); try { render([it.id]); } catch (e) {}
  const l = jvTourPique() ? String(jvPique(cat, it, true) || jvPique("note", it, true) || "").replace("{h}", (it.time || nowHM()).replace(":", " h ")) : "";
  const dit = l || base;
  try { flashOk(); idle(); } catch (e) {}
  toast(dit, "annuler", () => { undo(); save(); render(); }, 8000);
  try { if (CFG.jvParle !== false && CFG.vSay !== "0") { jvVoixDebut(); jvVoixPhrase(dit); } } catch (e) {}
  try { cvFraiche(); JV.msgs.push({ role: "user", content: t }, { role: "assistant", content: "(" + trace + ") " + dit }); JV.view.push({ r: "u", t }, { r: "a", t: dit, usd: 0, loc: 1 }); JV.at = Date.now(); cvSave(); jvCarnetNote(t, trace); } catch (e) {}
  const e = JV_ECOUTE; jvStat("jv_reflexes", { k: cat === "fait" ? "fait" : cat === "report" ? "report" : "rappel", ms: e && e.fin ? Date.now() - e.fin : null });
  return true;
}
{ const f = capture; capture = async function(text, src, kind, ctx){
    const t = String(text || "").trim();
    if (t && !kind && !ctx && (src === "voix" || src === "texte") && CFG.jvReflexes !== false && jvUniqueOn() && !JV.busy && !jvFcOn() && !(JV_TABLE && Date.now() - JV_TABLE.at < 120000) && !cvVisible() && !(typeof jvSuiteOn === "function" && jvSuiteOn())) {
      try { if (jvReflexeVoit(t) && jvReflexe(t)) return true; } catch (e) {}
    }
    return f.apply(this, arguments);
  }; }

/* --- réglage et rapport --- */
{ const f = paintVox; paintVox = function(){
    const r = f.apply(this, arguments);
    try {
      let l = $("vDirectL"); const box = $("vBox");
      if (!l && box) { l = document.createElement("label"); l.id = "vDirectL"; l.className = "small"; l.style.cssText = "display:flex;gap:10px;align-items:center;margin-top:12px"; l.innerHTML = `<input type="checkbox" id="vDirect" style="width:auto"> dictée en direct : Nestor réfléchit pendant que vous finissez (relais Mistral temps réel, environ 0,008 $ la minute)`; box.appendChild(l); $("vDirect").onchange = () => { CFG.vDirect = $("vDirect").checked; saveCfg(); }; }
      if ($("vDirect")) $("vDirect").checked = !!CFG.vDirect;
    } catch (e) {}
    return r;
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try {
      const D = LS.get("jv_direct", []) || [], P = LS.get("jv_spec", []) || [], X = LS.get("jv_reflexes", []) || [], B = LS.get("jv_voixbasse", []) || [];
      t += `\n\nLOT 97 · RÉFLEXION ANTICIPÉE\ndictée en direct ${CFG.vDirect ? "activée" : "coupée"} · relais ${V_RT.split("/").pop()}`;
      if (D.length) t += "\n" + D.slice(-10).map(m => `  ${jvDt34(m.at)} · audio ${jvS(m.dur)} s · fin du tour ${jvS(m.tour)} s · texte prêt ${jvS(m.ecoute)} s · anticipée ${m.spec}`).join("\n");
      const g = P.filter(x => x.r === "gardée").length; if (P.length) t += `\nréflexions anticipées : ${g} gardée(s), ${P.length - g} annulée(s)` + (P.length - g ? " (" + [...new Set(P.filter(x => x.r !== "gardée").map(x => x.why))].join(", ") + ")" : "");
      if (X.length) t += `\nréflexes : ${X.length} (${["fait", "report", "rappel"].map(k => k + " " + X.filter(x => x.k === k).length).join(", ")}) · délai médian ${jvS((jvQuant(X.map(x => x.ms), .5) || 0) / 1000)} s`;
      if (B.length) t += `\nvoix basse fermée seule : ${B.length}`;
    } catch (e) {}
    return t;
  }; }


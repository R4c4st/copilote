/* ---------- lot 22 · le web par Perplexity (Search API) : des extraits datés et sourcés, que Claude lit ----------
   Une recherche « fast » coûte 0,1 centime, une « web » (plus fouillée) 0,5 centime : pas de tokens côté Perplexity.
   La clé Perplexity reste côté serveur (secrets Supabase) ; la requête part neutre, sans rien de personnel. */
const JV_WFN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-web";
const JV_WEB_PRIX = { fast: 0.001, web: 0.005, reponse: 0.006, reponsePlus: 0.02 };   // $ par recherche réussie (réponse rédigée : estimation, à confirmer sur la console Perplexity)
let JV_WEB_DERNIER = null;                         // { at, sources } : s'il demande « ta source ? » juste après
async function wFn(body, ms){
  const ctl = new AbortController(), to = setTimeout(() => ctl.abort(), ms || 15000);
  const t0 = jvNow();
  try { const r = await fetch(JV_WFN, { method: "POST", signal: ctl.signal, headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(Object.assign({ jeton: MEM.tok }, body)) }); const j = await r.json(); try { if (j && typeof j === "object") Object.defineProperty(j, "__ms", { value: jvNow() - t0, enumerable: false, configurable: true }); } catch (e) {} return j; }
  catch (e) { return { error: e && e.name === "AbortError" ? "trop long" : "reseau" }; } finally { clearTimeout(to); }
}
const jvWebEtatLu = () => LS.get("copilote_web_etat", null) || {};
const jvWebOn = () => CFG.jvWebOff !== true && !!MEM.tok && jvWebEtatLu().pret === true;
async function jvWebEtat(force){
  const e = jvWebEtatLu();
  if (!MEM.tok || (!force && e.at && Date.now() - e.at < 6 * 3600e3)) return e;
  const r = await wFn({ action: "etat" }, 8000);
  if (!r || !r.ok) return e;                       // pas de réseau : on garde ce qu'on savait
  const n = { at: Date.now(), pret: !!r.pret, mois: +r.mois || 0, plafond: +r.plafond || 0 };
  LS.set("copilote_web_etat", n); return n;
}
/* ce qui part sur Internet : l'objet de la recherche, pas lui (ni mail, ni téléphone, ni son nom) */
function jvWebNeutre(q){
  let s = String(q || "").replace(/[\w.+-]+@[\w-]+\.[\w.]+/g, " ").replace(/(\+33\s?|0)[1-9](?:[\s.-]?\d{2}){4}/g, " ");
  const moi = (typeof myName === "function" && myName()) || "";
  if (moi && moi.length > 2) s = s.replace(new RegExp(moi.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "gi"), " ");
  return s.replace(/\s+/g, " ").trim().slice(0, 300);
}
/* questions → extraits ; compte la dépense dans le détail par usage */
async function jvChercher(questions, o){
  o = o || {};
  if (!jvWebOn()) return { erreur: "recherche web pas branchée" };
  const qs = [...new Set((Array.isArray(questions) ? questions : [questions]).map(jvWebNeutre).filter(q => q.length > 2))].slice(0, 5);
  if (!qs.length) return { erreur: "recherche vide" };
  if (cvPlein()) return { erreur: "plafond du mois atteint" };
  const type = o.type === "web" ? "web" : "fast";
  const r = await wFn({ action: "chercher", questions: qs, type, recence: o.recence || "", sites: o.sites || [], max: o.max || 5, long: !!o.long }, o.long ? 25000 : 15000);
  if (!r || !r.ok) {
    if (r && r.error === "config") LS.set("copilote_web_etat", Object.assign(jvWebEtatLu(), { at: Date.now(), pret: false }));
    return { erreur: !r ? "réseau" : r.error === "plafond" ? "plafond du mois atteint pour la recherche web" : r.error === "config" ? "clé Perplexity absente côté serveur" : r.error === "reseau" ? "pas de réseau" : r.error === "trop long" ? "Perplexity trop long à répondre" : "Perplexity : " + (r.detail || r.error || "erreur") };
  }
  const n = +r.n || 0, usd = n * JV_WEB_PRIX[type], m = cvMonth(), k = o.cat || "recherche web";
  m.usd += usd; m.par = m.par || {}; m.par[k] = (m.par[k] || 0) + usd; cvConsoEcrit(m);
  try { pfNote(k, usd, r.__ms); } catch (e) {}
  const e = jvWebEtatLu(); if (e.pret) { e.mois = (e.mois || 0) + n; LS.set("copilote_web_etat", e); }
  const res = (r.resultats || []).filter(x => Array.isArray(x.r));
  const vus = new Set(), sources = [];
  for (const x of res) for (const p of x.r) if (!vus.has(p.url)) { vus.add(p.url); sources.push(p); }
  JV_WEB_DERNIER = { at: Date.now(), sources: sources.slice(0, 4).map(p => ({ site: p.site, titre: p.titre, url: p.url, date: p.date })) };
  return { n, usd, ms: r.ms || 0, resultats: res };
}
/* les extraits en texte compact, pour Claude */
function jvWebTexte(res, max){
  const out = [], vus = new Set(); let i = 0;
  for (const x of res || []) {
    const L = (x.r || []).filter(p => !vus.has(p.url));
    if (!L.length) continue;
    out.push(`# ${x.q}`);
    for (const p of L) { vus.add(p.url); i++; out.push(`[${i}] ${p.titre} — ${p.site}${p.date ? " (" + p.date + ")" : ""}\n${p.extrait}`); }
  }
  return out.join("\n").slice(0, max || 12000);
}
const JV_WEB_RECENCE = { jour: "jour", semaine: "semaine", mois: "mois", an: "an" };
async function toolRechercheWeb(x){
  if (cvPlein()) return { erreur: "plafond du mois atteint" };
  const qs = [x.requete].concat(Array.isArray(x.autres_requetes) ? x.autres_requetes.slice(0, 2) : []);
  const sites = (Array.isArray(x.sites) ? x.sites : []).map(s => String(s).replace(/^https?:\/\//, "").replace(/\/.*$/, "").replace(/^www\./, "")).filter(s => /^[a-z0-9.-]+\.[a-z]{2,}$/i.test(s)).slice(0, 5);
  /* lot 24 : la réponse rédigée par Perplexity (Agent API) d'abord, plus sûre que des extraits ; sinon les extraits, comme avant */
  const repOff = LS.get("copilote_webrep_off", 0);
  if (!sites.length && CFG.jvWebReponse !== false && !(repOff && Date.now() - repOff < 24 * 3600e3)) {
    const q = jvWebNeutre(x.requete);
    if (q.length > 2) {
      const r = await wFn({ action: "repondre", question: q, recence: JV_WEB_RECENCE[x.fraicheur] || "", approfondi: !!x.approfondi }, x.approfondi ? 35000 : 18000);
      if (r && r.ok && r.reponse) {
        const usd = x.approfondi ? JV_WEB_PRIX.reponsePlus : JV_WEB_PRIX.reponse, m = cvMonth();
        m.usd += usd; m.par = m.par || {}; m.par["recherche web"] = (m.par["recherche web"] || 0) + usd; cvConsoEcrit(m);
        try { pfNote("recherche web", usd, r.__ms); } catch (e) {}
        const e = jvWebEtatLu(); if (e.pret) { e.mois = (e.mois || 0) + 1; LS.set("copilote_web_etat", e); }
        const src = (Array.isArray(r.sources) ? r.sources : []).slice(0, 4);
        JV_WEB_DERNIER = { at: Date.now(), sources: src.map(p => ({ site: p.site, titre: p.titre, url: p.url, date: p.date })) };
        return { reponse: String(r.reponse).replace(/\s*\[(?:web:)?\d+\]/g, "").trim(), sources: src.map(p => ({ site: p.site, date: p.date || "inconnue" })),
          consigne: "Réponse rédigée par Perplexity à partir de ses sources. Reformule-la pour l'oral : la réponse d'abord, en une à trois phrases, avec le chiffre ou l'horaire exact. Pas de numéro de source, pas de « selon Perplexity ». Si elle dit ne pas savoir, dis-le simplement. Si un horaire ou un prix vient d'une source ancienne, signale-le." };
      }
      if (r && r.error === "plafond") return { erreur: "plafond du mois atteint pour la recherche web" };
      if (r && r.error === "credits") LS.set("copilote_webrep_off", Date.now());   // pas de crédits payants Perplexity : extraits seulement, on réessaie demain
    }
  }
  const r = await jvChercher(qs, { type: x.approfondi ? "web" : "fast", recence: JV_WEB_RECENCE[x.fraicheur] || "", sites, max: x.approfondi ? 6 : 5, long: !!x.approfondi });
  if (r.erreur) return { erreur: r.erreur };
  const resultats = [];
  for (const q of r.resultats) for (const p of q.r) if (!resultats.some(y => y.url === p.url)) resultats.push({ site: p.site, titre: p.titre, date: p.date || "inconnue", extrait: p.extrait, url: p.url });
  if (!resultats.length) return { rien: "aucun résultat : essaie une autre formulation, ou dis-lui que tu n'as rien trouvé de fiable" };
  const R = resultats.slice(0, 8), par = Math.max(300, Math.floor(6200 / R.length));
  R.forEach(p => { p.extrait = p.extrait.slice(0, par); });
  return { resultats: R, consigne: "Réponds uniquement d'après ces extraits. S'ils ne répondent pas ou se contredisent, dis-le. Pour un horaire, un prix ou une règle, signale une source ancienne." };
}
const JV_WEB_TOOLS = [
  { name: "recherche_web", description: "Cherche sur le web (Perplexity) une information du monde extérieur : horaires ou coordonnées d'un commerce ou d'un service, prix, actualité, résultats sportifs, documentation ou fiche technique d'un produit, réglementation, démarche, renseignement pratique. Renvoie des extraits de pages datés avec leur site. La requête part sur Internet : formule-la de façon neutre, sans le nom de ses proches, sans son adresse ni rien de personnel.",
    input_schema: { type: "object", properties: {
      requete: { type: "string", description: "La recherche en mots-clés précis, comme dans un moteur (ex. « Leroy Merlin Villeneuve horaires dimanche », « 2N IP Verso 2.0 alimentation PoE consommation »). Ajoute l'année si l'actualité compte." },
      autres_requetes: { type: "array", items: { type: "string" }, description: "Jusqu'à 2 autres formulations ou angles, seulement si une seule ne suffira pas (ex. la même en anglais pour une doc technique)." },
      fraicheur: { type: "string", enum: ["jour", "semaine", "mois", "an"], description: "Seulement si l'info doit être récente (actualité, prix, résultats)." },
      sites: { type: "array", items: { type: "string" }, description: "Limiter à ces sites (ex. 2n.com), seulement s'il le demande ou pour une doc constructeur." },
      approfondi: { type: "boolean", description: "true pour une question pointue ou technique où la qualité prime sur la vitesse." } },
      required: ["requete"] } }
];
JV_LOCAL.recherche_web = toolRechercheWeb;
JV_ATTENTE.recherche_web = "je cherche sur le web…";
/* ce que la conversation sait de sa dernière recherche (15 min), s'il demande la source */
function jvWebContexte(){
  const d = JV_WEB_DERNIER;
  if (!d || Date.now() - d.at > 15 * 60e3 || !d.sources.length) return "";
  return "Sources de ta dernière recherche web (à donner s'il les demande) :\n" + d.sources.map(p => `${p.site} · ${p.titre}${p.date ? " (" + p.date + ")" : ""} · ${p.url}`).join("\n");
}
/* Perplexity cherche, Claude rédige une seule fois (sans outil) ; sinon, la recherche web de Claude, comme avant */
async function jvRedige(sys, user, cat, max){
  if (!CFG.key) { JV_WEB_ERR = "pas de clé Claude"; return null; }
  if (cvPlein()) { JV_WEB_ERR = "plafond du mois atteint"; return null; }
  let r, j;
  try {
    r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST", headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
      body: JSON.stringify({ model: CV_MODEL, max_tokens: Math.max(2500, (max || 1500) * 2), output_config: { effort: "medium" }, system: sys, messages: [{ role: "user", content: user }] }) });   // lot 54 : la place de réfléchir et d'écrire
    j = await r.json().catch(() => ({}));
  } catch (e) { JV_WEB_ERR = "réseau"; return null; }
  if (!r.ok) { JV_WEB_ERR = "erreur " + r.status + (j && j.error && j.error.message ? " · " + String(j.error.message).slice(0, 80) : ""); return null; }
  cvCount(j.usage, cat);
  const out = (j.content || []).filter(b => b.type === "text").map(b => b.text).join("").trim();
  if (!out) JV_WEB_ERR = "réponse vide";
  return out || null;
}
async function jvWebPuisClaude(sys, user, questions, cat, maxUses, recence){
  let pp = "";
  if (jvWebOn()) {
    const r = await jvChercher(questions, { type: "web", recence: recence || "semaine", max: 6, long: true, cat });
    if (r.erreur) pp = r.erreur;
    else if (!r.resultats.some(x => x.r.length)) pp = "Perplexity n'a rien trouvé";
    else {
      if (cvPlein()) { JV_WEB_ERR = "plafond du mois atteint"; return null; }
      const txt = await jvRedige(sys + "\n\nTu n'as pas d'accès direct au web : voici, dans <web>, des extraits de pages trouvés pour toi (titre, site, date, extrait). Appuie-toi uniquement sur eux. Une information absente des extraits est inconnue : dis-le au lieu de la deviner.",
        user + "\n\n<web>\n" + jvWebTexte(r.resultats, 16000) + "\n</web>", cat);
      if (txt) return txt;
      pp = "rédaction : " + (JV_WEB_ERR || "échec");
    }
  }
  const txt = await jvWeb(sys, user, maxUses, cat);
  if (!txt && pp) JV_WEB_ERR = (JV_WEB_ERR ? JV_WEB_ERR + " · " : "") + "Perplexity : " + pp;
  return txt;
}
const jvDateLongue = d => { const x = new Date(d + "T12:00"); return `${x.getDate()} ${JV_MOIS[x.getMonth()]} ${x.getFullYear()}`; };
function jvMatchQuestions(sem, lundi, club){
  const v = jvDateLongue(sem), l = jvDateLongue(lundi), mo = JV_MOIS[new Date(sem + "T12:00").getMonth()] + " " + sem.slice(0, 4);
  const Q = [`programme Ligue 1 Ligue 2 matchs du ${v} au ${l}`,
    `programme Premier League Liga Bundesliga week-end ${v}`,
    `cotes Parions Sport FDJ Ligue 1 Premier League week-end ${v}`,
    `pronostics foot blessés suspendus Ligue 1 Premier League Liga Bundesliga ${mo}`];
  if (club) Q.push(`${club} prochain match ${mo} forme blessés`);
  else Q.push(`pronostic Ligue 2 week-end ${v} cotes`);
  return Q;
}
function jvCineQuestions(sem, cine){
  const v = jvDateLongue(sem);
  return [`sorties cinéma France mercredi ${v} films`,
    `films sortis le ${v} critiques presse spectateurs`,
    `${cine} programme séances semaine du ${v}`];
}
async function jvMatchPrep(force){
  if (!jvBetaMatchOn() || JV_BETA_BUSY.match) return;
  const now = new Date(), tod = ymd(now), w = now.getDay(), h = now.getHours();
  if (!force && !((w === 4 && h >= 12) || (w === 5 && h < 12))) return;
  const sem = jvVendredi(tod), st = LS.get("copilote_beta_match", null) || {};
  const vendrediFait = st.at && ymd(new Date(st.at)) === tod && new Date(st.at).getDay() === 5;
  if (!force && st.sem === sem && st.txt && (w !== 5 || vendrediFait)) return;
  JV_BETA_BUSY.match = true;
  try {
    const club = String(CFG.jvBetaClub || "").trim(), lundi = jvAjoute(sem, 3);
    const sys = `Tu prépares la sélection de la semaine de ${myName()} pour « Cote & Match », un championnat amical de paris foot entre amis (le dernier paie le resto).
Règles : un seul pari par semaine ; cote minimum 1,50 chez Parions Sport (FDJ), qui fait référence ; annonce le vendredi avant 12h ; matchs joués du vendredi ${sem} au lundi ${lundi}. Championnats : Ligue 1, Ligue 2, Premier League, Liga, Bundesliga.
Le but : le pari le plus probable. La cote n'est qu'un seuil : par prudence, ne retiens que des cotes d'au moins 1,55, car elle peut baisser avant l'annonce.
Cherche sur le web le programme, les cotes (Parions Sport si tu les trouves, sinon une cote moyenne des bookmakers, et dis-le), les blessures et suspensions importantes, la forme récente. Sois franc et honnête, sans enjoliver. N'invente rien : si une information manque, dis-le.
Réponds uniquement par ces lignes, en texte brut, sans emoji ni titre :
1er choix : <équipes, jour> · <pari> · cote ~<x> (<source>) · <raison en une phrase>
Plan B : <même format>
Piège : <le pari tentant à éviter> · <pourquoi>   (omets la ligne s'il n'y en a pas)${club ? `
${club} : <son match de la semaine et ton avis honnête en une phrase, même si ce n'est pas ce qu'il veut entendre>   (omets la ligne s'il ne joue pas du vendredi au lundi)` : ""}`;
    const txt = await jvWebPuisClaude(sys, `Prépare la sélection Cote & Match de cette semaine. Nous sommes le ${jvJourTxt(tod)} (${tod}).`, jvMatchQuestions(sem, lundi, club), "Cote & Match", 10, "semaine");
    LS.set("copilote_beta_essai_match", { at: Date.now(), ok: !!txt, err: txt ? "" : JV_WEB_ERR || "rien trouvé" });
    if (txt) { LS.set("copilote_beta_match", { sem, at: Date.now(), txt: jvBetaNet(txt) }); try { syncReminders(); } catch (e) {} }
  } finally { JV_BETA_BUSY.match = false; }
}
async function jvCinePrep(force){
  if (!jvBetaCineOn() || JV_BETA_BUSY.cine) return;
  const now = new Date(), tod = ymd(now), w = now.getDay(), h = now.getHours();
  if (!force && !((w === 5 && h >= 10) || w === 6)) return;
  const sem = jvMercredi(tod), st = LS.get("copilote_beta_cine", null) || {};
  if (!force && st.sem === sem && st.txt) return;
  JV_BETA_BUSY.cine = true;
  try {
    const cine = String(CFG.jvBetaCinema).trim();
    const sys = `Tu prépares le « Ciné du week-end » de ${myName()}.
Seulement les films sortis en salle en France le mercredi ${sem} (les sorties de cette semaine), et seulement ceux qui passent au cinéma ${cine}. Aucun film sorti avant.
Pour chaque film, une ligne : <titre> · <genre>, <durée> · <avis franc en une phrase, appuyé sur la presse et les spectateurs : vaut le déplacement, ou attends la télé> · <séances du vendredi soir et du samedi si tu les trouves>.
De 2 à 6 films, les plus intéressants d'abord. Sois honnête, n'invente rien. Si tu ne trouves pas les séances, ajoute une dernière ligne : « Séances : voir le site du cinéma ».
Réponds uniquement par ces lignes, en texte brut, sans emoji ni titre.`;
    const txt = await jvWebPuisClaude(sys, `Les sorties ciné de cette semaine au ${cine}. Nous sommes le ${jvJourTxt(tod)} (${tod}).`, jvCineQuestions(sem, cine), "Ciné", 8, "semaine");
    LS.set("copilote_beta_essai_cine", { at: Date.now(), ok: !!txt, err: txt ? "" : JV_WEB_ERR || "rien trouvé" });
    if (txt) { LS.set("copilote_beta_cine", { sem, at: Date.now(), txt: jvBetaNet(txt) }); try { syncReminders(); } catch (e) {} }
  } finally { JV_BETA_BUSY.cine = false; }
}
/* dans les briefs en notification : jeudi soir et vendredi matin (match), vendredi soir et samedi matin (ciné) */
function jvBetaBrief(d, quand){
  const w = new Date(d + "T12:00").getDay(), out = [];
  if (jvBetaMatchOn() && ((quand === "soir" && w === 4) || (quand === "matin" && w === 5))) {
    const st = LS.get("copilote_beta_match", null), ch = LS.get("copilote_beta_choix", null), v = jvVendredi(d);
    if (ch && ch.sem === v) out.push("Cote & Match · ton pari : " + ch.pari);
    else if (st && st.sem === v && st.txt) out.push("Cote & Match" + (quand === "matin" ? " · annonce avant midi" : "") + " :", ...st.txt.split("\n").filter(Boolean).slice(0, 4));
  }
  if (jvBetaCineOn() && ((quand === "soir" && w === 5) || (quand === "matin" && w === 6))) {
    const st = LS.get("copilote_beta_cine", null);
    if (st && st.sem === jvMercredi(d) && st.txt) out.push("Ciné · sorties de la semaine :", ...st.txt.split("\n").filter(Boolean).slice(0, 6));
  }
  return out;
}
/* vendredi 11h : relance si aucun pari n'est encore choisi */
function jvCoteRelance(){
  if (!jvBetaMatchOn()) return null;
  const tod = ymd(new Date()), v = jvVendredi(tod), ch = LS.get("copilote_beta_choix", null), st = LS.get("copilote_beta_match", null);
  if (v < tod || (ch && ch.sem === v)) return null;
  return { at: new Date(v + "T11:00:00").toISOString(), title: "Cote & Match · annonce avant midi", body: st && st.sem === v && st.txt ? st.txt.split("\n")[0] : "Ton pari de la semaine n'est pas encore choisi", url: "./", tag: "cm-" + v };
}
/* ce que Nestor sait dans la conversation, aux bons moments */
function jvBetaContexte(){
  const now = new Date(), tod = ymd(now), w = now.getDay(), h = now.getHours(), L = [];
  if (jvBetaMatchOn() && ((w === 4 && h >= 12) || (w === 5 && h < 14))) {
    const st = LS.get("copilote_beta_match", null), ch = LS.get("copilote_beta_choix", null), v = jvVendredi(tod);
    if (st && st.sem === v && st.txt) L.push("Bêta · sélection Cote & Match préparée " + jvJourTxt(ymd(new Date(st.at))) + " :\n" + st.txt + (ch && ch.sem === v ? "\nSon pari déjà annoncé : " + ch.pari : ""));
  }
  if (jvBetaCineOn() && ((w === 5 && h >= 10) || w === 6 || w === 0)) {
    const st = LS.get("copilote_beta_cine", null);
    if (st && st.sem === jvMercredi(tod) && st.txt) L.push("Bêta · Ciné du week-end (sorties de la semaine au " + String(CFG.jvBetaCinema).trim() + ") :\n" + st.txt);
  }
  return L.join("\n");
}
async function toolCoteChoix(x){
  const v = jvVendredi(ymd(new Date())), pari = String(x.pari || "").trim().slice(0, 200);
  if (!pari) return { erreur: "quel pari ?" };
  LS.set("copilote_beta_choix", { sem: v, pari, at: Date.now() });
  try { syncReminders(); } catch (e) {}
  return { ok: "noté pour la semaine du vendredi " + v + " ; plus de relance" };
}
JV_LOCAL.cote_match_choix = toolCoteChoix;
JV_ATTENTE.cote_match_choix = "je note ton pari…";
/* ---------- lot 18 · santé : sa montre (Garmin) et sa balance (Withings), lues dans Health Connect ----------
   Tout est lu et calculé dans le téléphone, et la lecture reste en mémoire (rien n'est rangé ailleurs).
   Le brief n'en parle que si quelque chose sort de ses habitudes : calcul local, rien n'est envoyé.
   Seul le bilan qu'il demande envoie à Claude des chiffres résumés (moyennes, tendances), jamais le détail. */
const JV_SANTE_NATIF = 12;
const jvSanteOn = () => typeof NATIVE !== "undefined" && !!NATIVE && CFG.jvSante === true;
const jvSanteBriefOn = () => jvSanteOn() && CFG.jvSanteBrief !== false;
let JV_SANTE_MEM = null;   // la dernière lecture : { at, j, d }
let JV_SANTE_EN = null;    // la lecture en cours : { j, p }, pour ne pas en lancer deux
const JV_SANTE_ETAT = "copilote_sante_etat", JV_SANTE_FC = "copilote_sante_fc";   // l'état de la dernière lecture (sans valeurs) ; le pouls des nuits déjà lues
const JV_SANTE_BLOQUE = "Santé Connect ne répond pas : redémarrer le téléphone le débloque souvent";
const JV_SANTE_TYPES = { sommeil: "sommeil", pas: "pas", repos: "pouls au repos", poids: "poids", seances: "séances", pouls: "pouls de nuit" };
/* ce que la lecture a donné : la raison de chaque échec, et la date de la dernière donnée par type (gardée si la fenêtre n'en a plus) */
function jvSanteNote(d){
  const st = LS.get(JV_SANTE_ETAT, null) || {}, dern = st.dern || {}, der = L => L.length ? ymd(new Date(Math.max(...L))) : "";
  const neuf = d ? { sommeil: der((d.nuits || []).map(x => x.fin)), poids: der((d.poids || []).map(x => x.t)), seances: der((d.seances || []).map(x => x.debut)),
    pas: (d.pas || []).filter(x => x.n > 0).map(x => x.d).sort().pop() || "" } : {};
  for (const [k, v] of Object.entries(neuf)) if (v && !(dern[k] > v)) dern[k] = v;
  LS.set(JV_SANTE_ETAT, { at: Date.now(), raison: d ? d.manque || {} : { tout: "delai" }, dern });
}
/* les téléphones ne relisent le pouls que des 7 dernières nuits : les précédentes sont gardées ici, pour sa référence sur 4 semaines */
function jvSanteFc(d){
  const F = LS.get(JV_SANTE_FC, {}) || {}, lim = Date.now() - 400 * 864e5;
  for (const n of d.nuits) { if (n.fcMoy) F[n.fin] = n.fcMoy; else if (F[n.fin]) n.fcMoy = F[n.fin]; }
  Object.keys(F).forEach(k => { if (+k < lim) delete F[k]; });
  LS.set(JV_SANTE_FC, F);
}
const jvSanteRaisons = d => Object.entries((d && d.manque) || {});
const jvSanteRate = d => jvSanteRaisons(d).filter(([, v]) => v !== "refus");
async function jvSanteLire(jours, force){
  if (!jvSanteOn() || (await jvNative()) < JV_SANTE_NATIF) return null;
  const j = Math.max(7, Math.min(400, Math.round(jours || 36))), c = JV_SANTE_MEM;
  if (!force && c && c.j >= j && Date.now() - c.at < 10 * 60e3) return c.d;
  if (JV_SANTE_EN && JV_SANTE_EN.j >= j) return JV_SANTE_EN.p;
  const lire = async () => {
    const d = await tn("santeLire", { jours: j });
    if (!d || !Array.isArray(d.nuits)) { jvSanteNote(null); return null; }
    jvSanteFc(d); jvSanteNote(d);
    if (!jvSanteRaisons(d).some(([, v]) => v === "delai")) JV_SANTE_MEM = { at: Date.now(), j, d };   // une lecture hors délai n'est pas gardée
    return d;
  };
  const en = JV_SANTE_EN = { j, p: lire() };
  try { return await en.p; } finally { if (JV_SANTE_EN === en) JV_SANTE_EN = null; }
}
/* préparée peu après l'ouverture : le bilan part de la mémoire */
setTimeout(() => { try { if (jvSanteOn()) jvSanteLire(36).catch(() => {}); } catch (e) {} }, 8000);
const jvDuree = m => { m = Math.max(0, Math.round(m || 0)); const h = Math.floor(m / 60), r = m % 60; return h ? `${h} h${r ? " " + String(r).padStart(2, "0") : ""}` : `${r} min`; };
const jvKg = x => (Math.round(x * 10) / 10).toFixed(1).replace(".", ",");
const jvMoy = a => a.length ? a.reduce((s, x) => s + x, 0) / a.length : null;
const jvMed = a => { if (!a.length) return null; const b = [...a].sort((x, y) => x - y), k = b.length >> 1; return b.length % 2 ? b[k] : (b[k - 1] + b[k]) / 2; };
const jvMinDuJour = t => { const x = new Date(t); return x.getHours() * 60 + x.getMinutes(); };
const jvHeureTxt = m => { m = ((Math.round(m) % 1440) + 1440) % 1440; return `${Math.floor(m / 60)} h ${String(m % 60).padStart(2, "0")}`; };
/* une nuit = la plus longue session de sommeil (3 h ou plus) qui se termine ce jour-là ; les siestes restent à part */
function jvSanteNuits(d){
  const par = new Map();
  for (const s of (d && d.nuits) || []) {
    const tot = (s.fin - s.debut) / 60000; if (!(tot >= 180)) continue;
    const ph = (s.profond || 0) + (s.paradoxal || 0) + (s.leger || 0) + (s.dort || 0);
    const n = { jour: ymd(new Date(s.fin)), debut: s.debut, fin: s.fin, tot, dort: ph > 0 ? ph : Math.max(0, tot - (s.eveil || 0)), eveil: s.eveil || 0, eveils: s.eveils || 0,
      profond: s.profond || 0, paradoxal: s.paradoxal || 0, phases: ph > 0 && !!(s.profond || s.paradoxal), fc: s.fcMoy || null };
    const k = par.get(n.jour); if (!k || tot > k.tot) par.set(n.jour, n);
  }
  return [...par.values()].sort((a, b) => a.jour.localeCompare(b.jour));
}
/* pouls au repos par jour : celui de la montre s'il est écrit, sinon le pouls moyen de la nuit (comparé à lui-même, ça suffit) */
function jvSantePouls(d, nuits){
  const par = new Map();
  for (const r of (d && d.repos) || []) if (r.bpm > 25 && r.bpm < 150) par.set(ymd(new Date(r.t)), r.bpm);
  if (par.size >= 3) return { src: "repos", v: [...par].map(([jour, bpm]) => ({ jour, bpm })).sort((a, b) => a.jour.localeCompare(b.jour)) };
  return { src: "nuit", v: (nuits || []).filter(n => n.fc > 25 && n.fc < 150).map(n => ({ jour: n.jour, bpm: n.fc })) };
}
/* pesées, sans le double (la balance écrit, Garmin recopie parfois la même mesure) */
function jvSantePoids(d){
  const out = [];
  for (const p of ((d && d.poids) || []).filter(p => p.kg > 20 && p.kg < 400).sort((a, b) => a.t - b.t)) {
    const pr = out[out.length - 1]; if (pr && p.t - pr.t < 15 * 60e3) continue;
    out.push({ t: p.t, jour: ymd(new Date(p.t)), kg: p.kg });
  }
  return out;
}
/* ce qui sort de ses habitudes (sa référence : ses 4 dernières semaines, pas une norme générale) ; p = priorité */
function jvSanteAlertes(d, tod){
  tod = tod || ymd(new Date());
  const out = [], N = jvSanteNuits(d), n = N.find(x => x.jour === tod), ref = N.filter(x => x.jour < tod && x.jour >= jvAjoute(tod, -28));
  if (n && ref.length >= 7) {
    const m = jvMoy(ref.map(x => x.dort)), me = jvMoy(ref.map(x => x.eveil));
    if (n.dort < 360 || n.dort < m - 90) out.push({ k: "nuit", p: 2, t: `Nuit courte : ${jvDuree(n.dort)} de sommeil (d'habitude ${jvDuree(m)})` });
    else if (n.eveil >= 45 && n.eveil >= 2 * me) out.push({ k: "nuit", p: 2, t: `Nuit agitée : ${jvDuree(n.eveil)} éveillé (d'habitude ${jvDuree(me)})` });
    else if (n.dort >= Math.max(420, m + 45) && n.eveil <= me + 5) out.push({ k: "belle", p: 4, t: `Belle nuit : ${jvDuree(n.dort)} de sommeil, ${jvDuree(n.dort - m)} de mieux que d'habitude` });
  }
  // pouls : 2 jours de suite bien au-dessus de sa référence (souvent de la fatigue, ou un rhume qui arrive)
  const P = jvSantePouls(d, N), pv = P.v.filter(x => x.jour <= tod), der = pv.slice(-2);
  const base = pv.filter(x => x.jour < jvAjoute(tod, -1) && x.jour >= jvAjoute(tod, -29)).map(x => x.bpm);
  if (base.length >= 7 && der.length === 2 && der[1].jour >= jvAjoute(tod, -1) && jvEcart(der[0].jour, der[1].jour) === 1) {
    const b = jvMed(base);
    if (der.every(x => x.bpm >= b + 7)) out.push({ k: "pouls", p: 1, t: `${P.src === "repos" ? "Pouls au repos" : "Pouls de nuit"} à ${Math.round(der[1].bpm)} au lieu de ${Math.round(b)} depuis 2 jours : souvent de la fatigue ou un rhume qui arrive : lève le pied` });
  }
  // poids : la moyenne de la semaine contre celle d'avant (le poids d'un seul jour varie trop pour dire quelque chose)
  const W = jvSantePoids(d), s1 = W.filter(x => x.jour > jvAjoute(tod, -7) && x.jour <= tod).map(x => x.kg), s0 = W.filter(x => x.jour > jvAjoute(tod, -14) && x.jour <= jvAjoute(tod, -7)).map(x => x.kg);
  if (s1.length && s0.length) {
    const dif = jvMoy(s1) - jvMoy(s0), seuil = s1.length >= 3 && s0.length >= 3 ? 1 : 1.5;
    if (Math.abs(dif) >= seuil) out.push({ k: "poids", p: 3, t: `Poids : ${dif > 0 ? "+" : "−"}${jvKg(Math.abs(dif))} kg en une semaine (moyenne ${jvKg(jvMoy(s1))} kg)` });
  }
  return out.sort((a, b) => a.p - b.p);
}
/* plus rien de neuf depuis 2 jours ou plus (le sommeil, ou tout) ; le poids ne compte pas : il ne se pèse pas tous les jours */
function jvSanteFraicheur(d, tod){
  tod = tod || ymd(new Date());
  if (jvSanteRate(d).length) return null;   // lecture ratée : on ne sait pas, on n'accuse rien
  const dern = (LS.get(JV_SANTE_ETAT, null) || {}).dern || {}, L = Object.values(dern).filter(Boolean).sort(), tout = L[L.length - 1];
  const jj = x => `${+x.slice(8, 10) === 1 ? "1er" : +x.slice(8, 10)} ${JV_MOIS[+x.slice(5, 7) - 1]}`, vieux = x => jvEcart(x, tod) >= 2;
  if (!tout && jvSanteRaisons(d).length) return null;   // accès refusés : pas une absence de données
  if (!tout) return { k: "frais", p: 1.5, t: "Aucune donnée de santé depuis plus d'un mois" };
  if (vieux(tout)) return { k: "frais", p: 1.5, t: "Plus de données de santé depuis le " + jj(tout) };
  if (dern.sommeil && vieux(dern.sommeil)) return { k: "frais", p: 1.5, t: "Plus de données de sommeil depuis le " + jj(dern.sommeil) };
  return null;
}
/* la ligne santé du brief du matin (notification et conversation) : vide quand tout est dans ses habitudes.
   Elle se calcule quand l'appli est ouverte (Health Connect ne se lit pas appli fermée) ; la même alerte pouls ou poids ne revient pas tous les matins. */
const JV_SANTE_GARDE = { pouls: 3, poids: 7, frais: 3 };
async function jvSantePrep(force){
  if (!jvSanteBriefOn()) return "";
  const now = new Date(), tod = ymd(now), h = now.getHours(), st = LS.get("copilote_sante_brief", null), deja = st && st.d === tod ? st.txt : "";
  if (!force && (h < 4 || h >= 12)) return deja;
  if (!force && st && st.d === tod && (st.nuit || Date.now() - st.at < 45 * 60e3)) return deja;
  const d = await jvSanteLire(36, true); if (!d) return deja;
  const vu = LS.get("copilote_sante_vu", null) || {};
  const F = jvSanteFraicheur(d, tod), A = (F ? [F] : []).concat(jvSanteAlertes(d, tod)).sort((a, b) => a.p - b.p).filter(a => !JV_SANTE_GARDE[a.k] || !vu[a.k] || vu[a.k] === tod || jvEcart(vu[a.k], tod) >= JV_SANTE_GARDE[a.k]).slice(0, 2);
  A.forEach(a => { if (JV_SANTE_GARDE[a.k]) vu[a.k] = tod; }); LS.set("copilote_sante_vu", vu);
  const txt = A.length ? "Santé · " + A.map(a => a.t).join(" · ") : "";
  LS.set("copilote_sante_brief", { d: tod, at: Date.now(), txt, nuit: jvSanteNuits(d).some(n => n.jour === tod) });
  if (txt !== deja) { try { schedulePushSync(); } catch (e) {} }
  return txt;
}
const jvSanteBriefTxt = () => { const s = LS.get("copilote_sante_brief", null); return jvSanteBriefOn() && s && s.d === ymd(new Date()) ? s.txt || "" : ""; };
/* le bilan qu'il demande : des chiffres résumés, chacun avec sa référence (les 4 semaines d'avant) */
function jvSanteResume(d, jours, tod){
  tod = tod || ymd(new Date());
  const a = jvAjoute(tod, -(jours - 1)), r0 = jvAjoute(a, -28), dans = j => j >= a && j <= tod, avant = j => j >= r0 && j < a, detail = jours <= 14;
  const out = { periode: `${jours} derniers jours, du ${a} au ${tod}`, reference: "ses 4 semaines d'avant", manque: [] };
  const rate = new Set(jvSanteRate(d).map(([k]) => k));
  if (rate.size) out.manque.push(`${JV_SANTE_BLOQUE} (lecture ratée : ${[...rate].map(k => JV_SANTE_TYPES[k] || k).join(", ")}). Ni la montre ni la balance ne sont en cause.`);
  const dern = (LS.get(JV_SANTE_ETAT, null) || {}).dern || {};
  if (Object.values(dern).some(Boolean)) out.derniere_donnee = dern;
  const N = jvSanteNuits(d), np = N.filter(n => dans(n.jour)), nr = N.filter(n => avant(n.jour));
  if (np.length) {
    const couch = np.map(n => { const m = jvMinDuJour(n.debut); return m < 720 ? m + 1440 : m; }), mc = jvMoy(couch), ph = np.filter(n => n.phases);
    const tri = [...np].sort((x, y) => x.dort - y.dort), dp = tri[0], dl = tri[tri.length - 1];
    out.sommeil = {
      nuits: np.length, moyenne: jvDuree(jvMoy(np.map(n => n.dort))), reference: nr.length >= 5 ? jvDuree(jvMoy(nr.map(n => n.dort))) : "pas assez de nuits pour comparer",
      plus_courte: `${jvDuree(dp.dort)} (nuit du ${jvAjoute(dp.jour, -1)})`, plus_longue: `${jvDuree(dl.dort)} (nuit du ${jvAjoute(dl.jour, -1)})`,
      nuits_sous_6h: np.filter(n => n.dort < 360).length, coucher_moyen: jvHeureTxt(mc), lever_moyen: jvHeureTxt(jvMoy(np.map(n => jvMinDuJour(n.fin)))),
      regularite_du_coucher: "± " + jvDuree(Math.sqrt(jvMoy(couch.map(m => (m - mc) ** 2)))), eveil_moyen: jvDuree(jvMoy(np.map(n => n.eveil))),
      eveil_moyen_reference: nr.length >= 5 ? jvDuree(jvMoy(nr.map(n => n.eveil))) : null
    };
    if (ph.length) { const t = ph.reduce((s, n) => s + n.dort, 0); out.sommeil.profond_pct = Math.round(100 * ph.reduce((s, n) => s + n.profond, 0) / t); out.sommeil.paradoxal_pct = Math.round(100 * ph.reduce((s, n) => s + n.paradoxal, 0) / t); }
    if (detail) out.sommeil.detail = np.map(n => ({ nuit_du: jvAjoute(n.jour, -1), sommeil: jvDuree(n.dort), coucher: jvHeureTxt(jvMinDuJour(n.debut)), lever: jvHeureTxt(jvMinDuJour(n.fin)), eveil: jvDuree(n.eveil), ...(n.phases ? { profond: jvDuree(n.profond), paradoxal: jvDuree(n.paradoxal) } : {}) }));
  } else if (!rate.has("sommeil")) out.manque.push("aucune nuit sur la période : montre portée la nuit, et Health Connect activé dans Garmin Connect ?");
  const P = jvSantePouls(d, N), pp = P.v.filter(x => dans(x.jour)), pr = P.v.filter(x => avant(x.jour));
  if (pp.length) {
    const hi = pp.reduce((m, x) => x.bpm > m.bpm ? x : m, pp[0]);
    out.pouls_repos = { mesure: P.src === "repos" ? "pouls au repos donné par la montre" : "pouls moyen pendant la nuit", moyenne: Math.round(jvMoy(pp.map(x => x.bpm))), reference: pr.length >= 5 ? Math.round(jvMed(pr.map(x => x.bpm))) : null, plus_haut: `${Math.round(hi.bpm)} (${hi.jour})` };
    if (detail) out.pouls_repos.detail = pp.map(x => `${x.jour} : ${Math.round(x.bpm)}`);
  }
  const pas = (d && d.pas) || [], sp = pas.filter(x => dans(x.d)), sr = pas.filter(x => avant(x.d));
  if (sp.length) {
    const best = sp.reduce((m, x) => x.n > m.n ? x : m, sp[0]);
    out.pas = { moyenne_par_jour: Math.round(jvMoy(sp.map(x => x.n))), reference: sr.length >= 5 ? Math.round(jvMoy(sr.map(x => x.n))) : null, jours_sous_3000: sp.filter(x => x.n < 3000).length, meilleur_jour: `${best.n} (${best.d})` };
    if (detail) out.pas.detail = sp.map(x => `${x.d} : ${x.n}`);
  }
  const E = ((d && d.seances) || []).filter(s => dans(ymd(new Date(s.debut))));
  out.seances = E.length ? { nombre: E.length, minutes: Math.round(E.reduce((s, x) => s + (x.fin - x.debut) / 60000, 0)), liste: E.slice(-15).map(s => `${ymd(new Date(s.debut))} · ${s.titre || s.type} · ${jvDuree((s.fin - s.debut) / 60000)}`) } : rate.has("seances") ? "lecture ratée" : "aucune séance enregistrée";
  const W = jvSantePoids(d), wp = W.filter(x => dans(x.jour));
  if (wp.length) {
    const p0 = wp[0], p1 = wp[wp.length - 1], kgs = wp.map(x => x.kg), m7 = W.filter(x => x.jour > jvAjoute(tod, -7)).map(x => x.kg), m14 = W.filter(x => x.jour > jvAjoute(tod, -14) && x.jour <= jvAjoute(tod, -7)).map(x => x.kg);
    out.poids = { pesees: wp.length, premiere: `${jvKg(p0.kg)} kg (${p0.jour})`, derniere: `${jvKg(p1.kg)} kg (${p1.jour})`, variation_kg: Math.round((p1.kg - p0.kg) * 10) / 10, plus_bas: jvKg(Math.min(...kgs)) + " kg", plus_haut: jvKg(Math.max(...kgs)) + " kg",
      moyenne_7_derniers_jours: m7.length ? jvKg(jvMoy(m7)) + " kg" : null, moyenne_7_jours_d_avant: m14.length ? jvKg(jvMoy(m14)) + " kg" : null, note: "le poids d'un seul jour varie de 1 à 2 kg (eau, repas) : seules les moyennes comptent" };
    if (jours > 28) { const sem = new Map(); wp.forEach(x => { const k = jvAjoute(x.jour, -((new Date(x.jour + "T12:00").getDay() + 6) % 7)); (sem.get(k) || sem.set(k, []).get(k)).push(x.kg); }); out.poids.par_semaine = [...sem].slice(-53).map(([k, v]) => `semaine du ${k} : ${jvKg(jvMoy(v))} kg`); }
  } else if (!rate.has("poids")) out.manque.push("aucune pesée sur la période : Health Connect activé dans l'appli Withings ?");
  for (const [k, v] of Object.entries((d && d.manque) || {})) if (v === "refus") out.manque.push(`${k} : accès non autorisé dans Health Connect`);
  if (jours > 30 && !((d && d.perms) || []).includes("HEALTH_DATA_HISTORY")) out.manque.push("historique limité : au-delà de 30 jours avant l'autorisation, Health Connect ne donne rien");
  if (!out.manque.length) delete out.manque;
  return out;
}
const JV_SANTE_TOOLS = [{ name: "sante_bilan", description: "Ses données de santé lues dans son téléphone (montre Garmin, balance Withings, via Health Connect), résumées : sommeil, pouls au repos, pas, séances de sport, poids, chacun avec sa référence (ses 4 semaines d'avant). À appeler quand il demande un bilan santé, comment il dort, son poids, son pouls ou son activité.", input_schema: { type: "object", properties: { jours: { type: "integer", minimum: 3, maximum: 365, description: "la période jusqu'à aujourd'hui : 7 par défaut, 30 pour « le mois », jusqu'à 365 pour suivre le poids" } } } }];
async function toolSanteBilan(x){
  const jours = Math.max(3, Math.min(365, Math.round(+(x && x.jours) || 7)));
  if (!jvSanteOn()) return { erreur: "santé pas encore reliée : réglages de " + jvNom() + ", section Santé" };
  const d = await jvSanteLire(Math.max(36, jours + 29));
  if (!d) return { erreur: (await jvNative()) < JV_SANTE_NATIF ? "il faut la nouvelle version de l'appli" : JV_SANTE_BLOQUE };
  return jvSanteResume(d, jours);
}
JV_LOCAL.sante_bilan = toolSanteBilan;
JV_ATTENTE.sante_bilan = "je regarde ta montre…";
/* en une ligne, pour les réglages */
function jvSanteCourt(d){
  const tod = ymd(new Date()), N = jvSanteNuits(d), n = N[N.length - 1], W = jvSantePoids(d), w = W[W.length - 1], pas = ((d && d.pas) || []).find(x => x.d === jvAjoute(tod, -1)), L = [];
  const rate = new Set(jvSanteRate(d).map(([k]) => k));
  if (n) L.push(`dernière nuit ${jvDuree(n.dort)}${n.jour === tod ? "" : " (" + jvJourTxt(n.jour) + ")"}`);
  if (pas) L.push(`${pas.n.toLocaleString("fr-FR")} pas hier`);
  if (w) L.push(`dernière pesée ${jvKg(w.kg)} kg (${jvJourTxt(w.jour)})`);
  const aide = [];
  if (rate.size) aide.push(`${JV_SANTE_BLOQUE} (${[...rate].map(k => JV_SANTE_TYPES[k] || k).join(", ")})`);
  if (!N.length && !rate.has("sommeil")) aide.push("aucune nuit trouvée : dans Garmin Connect, active Health Connect (Paramètres > Partenaires connectés)");
  if (!W.length && !rate.has("poids")) aide.push("aucune pesée : active Health Connect dans l'appli Withings");
  if (Object.values((d && d.manque) || {}).includes("refus")) aide.push("des accès manquent : touche « autorisations »");
  return (L.length ? "Relié ✓ · " + L.join(" · ") : "Relié ✓") + (aide.length ? ". " + aide.join(". ") + "." : "");
}
function jvBriefNotif(d, quand){
  try {
    const tod = ymd(new Date()), jour = quand === "soir" ? jvAjoute(d, 1) : d, L = [], items = [];
    for (const sp of jvEspaces(jour)) for (const i of spaceState(sp).items || []) if (jvOuvert(i) && !estConfie(i) && !(sp === "pro" && reposCalme(i, jour, i.time))) items.push(i);
    const timed = items.filter(i => i.due === jour && i.time).sort((a, b) => a.time.localeCompare(b.time));
    timed.slice(0, 6).forEach(i => {
      const al = (i.cat === "rdv" || i.jvFor) ? jvMeteoAlerte(jour, i.time) : "";
      L.push(`${i.time.replace(":", "h")} · ${i.title}${al ? " (" + al + ")" : ""}`);
    });
    if (timed.length > 6) L.push(`et ${timed.length - 6} autres moments`);
    const todo = items.filter(i => !i.time && i.due && i.due <= jour && !jvEstEch(i)).length;
    if (todo) L.push(`${todo} chose${todo > 1 ? "s" : ""} à faire`);
    for (const a of jvAnnivs()) { const n = jvProchain(a, jour), k = n ? jvEcart(jour, n) : 99; if (k === 0) L.push(`Anniversaire de ${a.nom} ${jour === tod ? "aujourd'hui" : "ce jour-là"}`); else if (k === 1) L.push(`Anniversaire de ${a.nom} demain`); else if (k === 7) L.push(`Anniversaire de ${a.nom} dans 7 jours`); }
    items.filter(i => jvEstEch(i) && i.due && i.due >= jour && i.due <= jvAjoute(jour, 7)).sort((a, b) => a.due.localeCompare(b.due)).slice(0, 3)
      .forEach(i => { const k = jvEcart(jour, i.due); L.push(`Échéance : ${i.title}${k === 0 ? " (ce jour)" : ` (dans ${k} j)`}`); });
    const co = colisOpen(); if (co.length) L.push(`Colis à retirer : ${co.slice(0, 2).map(c => colisName(c) + (c.until ? ` (jusqu'au ${+c.until.slice(8, 10)})` : "")).join(", ")}${co.length > 2 ? ` et ${co.length - 2} autres` : ""}`);
    if (quand === "matin" && jour === tod) { const n = jvRelancesListe().length; if (n) L.push(`${n} tâche${n > 1 ? "s traînent" : " traîne"} depuis plus d'une semaine`); }
    if (quand === "soir" && d === tod) { const n = items.filter(i => i.due && i.due <= tod && i.cat !== "rdv").length; if (n) L.push(`Ce soir, il reste ${n} tâche${n > 1 ? "s" : ""} ouverte${n > 1 ? "s" : ""}`); }
    const m = jvMeteoJour(jour); if (m) L.push(m);
    try { if (quand === "matin" && jour === tod) { const s = jvSanteBriefTxt(); if (s) L.push(s); } } catch (e) {}
    try { L.push(...jvBetaBrief(d, quand)); } catch (e) {}
    return { title: (quand === "soir" ? "Demain · " : "Ta journée · ") + jvJourTxt(jour), body: L.join("\n") || (quand === "soir" ? "Rien de prévu demain" : "Rien de prévu aujourd'hui") };
  } catch (e) { return null; }
}
/* tâches de fond : au démarrage puis toutes les 30 min (anniversaires une fois par jour, mails toutes les 6 h) */
async function jvJournalier(){
  if (l1Susp()) return;
  try { await jvWebEtat(); } catch (e) {}
  try { if (MEM.key) { await jvAnnivAgenda(); jvAnnivTaches(); } } catch (e) {}
  try { await jvEchMails(false); } catch (e) {}
  try { jvRelancesAuto(); } catch (e) {}
  try { await jvMatchPrep(); } catch (e) {}
  try { await jvCinePrep(); } catch (e) {}
  try { await jvSantePrep(); } catch (e) {}
  try { await jvRangerAttente(); } catch (e) {}
  try { await jvMailNestor(); } catch (e) {}
  try { await jvPropositions(); } catch (e) {}
  try { jvRapportDimanche(); } catch (e) {}
}
/* branché sur l'agenda : chaque création ou modification d'une tâche passe par calSync */
function jvSortieCheck(it){
  if (!it || !it.id || JV_EN_COURS.has(it.id) || !S.items.includes(it)) return null;
  const m = jvSortieMode(it), sig = m ? m.sig : "", b = it.jvBus;
  if (b && (b.off || b.sig === sig)) return null;
  if (!m && !b) return null;
  if (b) { jvSortieRetire(it); save(); try { render(); } catch (e) {} }
  const m2 = jvSortieMode(it);   // une fois l'ancien plan retiré (le lieu qu'on avait posé n'influence plus)
  if (!m2) return null;
  JV_EN_COURS.add(it.id);
  return jvSortieFaire(it, m2).catch(() => {}).finally(() => JV_EN_COURS.delete(it.id));
}
const _jvCalSync = calSync, _jvCalDel = calDel;
// le trajet est calculé avant l'envoi à l'agenda : l'événement part une seule fois, avec la ligne « Bus aller » ou « Route »
calSync = function(it){ let p = null; try { p = jvSortieCheck(it); } catch (e) {} return p ? p.then(() => _jvCalSync(it)) : _jvCalSync(it); };
calDel = function(it){ try { if (it && it.jvBus && !it.jvBus.off && !S.items.includes(it)) { jvSortieRetire(it); save(); try { render(); } catch (e) {} } } catch (e) {} return _jvCalDel(it); };
function paintLieux(){
  const box = $("cvLieux"); if (!box) return;
  const L = jvLieux().sort((a, b) => (a.g.type === "maison" ? -1 : 0) - (b.g.type === "maison" ? -1 : 0) || a.g.nom.localeCompare(b.g.nom));
  box.innerHTML = L.length ? L.map(l => `<div class="it" style="padding:9px 0"><span class="dot" style="opacity:.6"></span><div class="tx" style="flex:1"><div class="tt" style="font-size:15.5px">${esc(l.g.nom)}</div><div class="sub">${esc(JV_TYPES[l.g.type] || "lieu")} · ${esc(l.g.label || "")}</div><div class="sub" style="display:flex;gap:18px;margin-top:6px"><button data-wz="${l.id}">Waze</button><button data-del="${l.id}">oublier</button></div></div></div>`).join("")
    : `<p class="small">Aucun lieu pour l'instant. Ajoute ta maison, ton arrêt, le golf, ton médecin… ou dis-les simplement à Nestor.</p>`;
  box.querySelectorAll("[data-wz]").forEach(b => b.onclick = () => { const l = MEM.items.get(b.dataset.wz); if (l) jvWaze(l.g.nom); });
  box.querySelectorAll("[data-del]").forEach(b => b.onclick = () => { if (b.dataset.sure) { memForget([b.dataset.del]).then(() => { paintLieux(); jvGeoSync(); }); } else { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; b.style.color = "var(--u3)"; } });
  $("cvProChk").checked = !!CFG.jvPro;
  $("cvBriefChk").checked = CFG.jvBrief !== false;
  $("cvBnChk").checked = CFG.jvBriefAuto !== false; $("cvMeteoChk").checked = !!CFG.jvMeteo;
  $("cvEchChk").checked = CFG.jvEch !== false; $("cvRelChk").checked = CFG.jvRel !== false; $("cvEspChk").checked = CFG.jvEsp !== false;
  $("cvUniqueChk").checked = CFG.jvUnique !== false; try { paintCurseurs(); } catch (e) {} try { paintCarnet(); } catch (e) {} try { paintApprend(); } catch (e) {} try { paintJournal(); } catch (e) {}
  try { paintVoix(); } catch (e) {}
  $("cvAlChk").checked = !!CFG.jvAlertes;
  jvAlertesState().then(s => { const e = $("cvAlSt"); if (e) e.textContent = s.txt; });
  try { paintNet(); } catch (e) {}
  try { paintBeta(); } catch (e) {}
  try { paintSante(); } catch (e) {}
  try { paintMailNestor(); } catch (e) {}
}

/* ---------- le tri des dictées s'appuie sur la mémoire (une seule source) ---------- */
const JV_LIENS = /\b(fils|fille|enfants?|ex-femme|femme|mari|compagne|copine|copain|pote|potes|ami|amie|amis|frère|soeur|sœur|mère|père|maman|papa|cousin|cousine|oncle|tante|neveu|nièce|voisin|voisine|collègue|collègues|technicien|techniciens|assistante|responsable)\b/i;
function jvTriMemo(text){
  try {
    if (!MEM.key || !MEM.items.size) return "";
    const sp = typeof SPACE !== "undefined" ? SPACE : "pro", keep = i => i.p || i.d === sp;
    const pick = new Map();
    [...MEM.items.values()].filter(i => i.p && !i.g).forEach(i => pick.set(i.id, i));
    [...MEM.items.values()].filter(i => keep(i) && !i.g && JV_LIENS.test(i.t)).slice(0, 12).forEach(i => pick.set(i.id, i));
    memSearch(text || "", 8).filter(keep).forEach(i => pick.set(i.id, i));
    let size = 0; const out = [];
    for (const i of pick.values()) { if (size > 3000) break; size += i.t.length; out.push("- " + i.t); }
    return out.length ? "\nCE QUE TU SAIS AUSSI DE LUI (sa mémoire, à utiliser pour reconnaître ses proches, ses lieux et ses habitudes) :\n" + out.join("\n") + "\n" : "";
  } catch (e) { return ""; }
}
function jvProchesTxt(sp0){   // le texte des proches pour les consignes du tri (l'autre jvProches, plus bas, rend la liste des fiches)
  try {
    if (!MEM.key) return "";
    const sp = sp0 || (typeof SPACE !== "undefined" ? SPACE : "pro");
    return [...MEM.items.values()].filter(i => (i.p || i.d === sp) && !i.g && JV_LIENS.test(i.t)).slice(0, 10).map(i => i.t).join(" ");
  } catch (e) { return ""; }
}
const JV_MOTS = new Set("Il Elle Ils Sa Son Ses Le La Les Un Une Des Du De Au Aux En Et Ou Pour Par Sur Dans Avec Depuis Quand Chez Ce Cette Ces Lieu Golf Bloc".split(" "));
function jvNoms(){
  const set = new Set();
  for (const i of MEM.items.values()) {
    if (!(i.p || JV_LIENS.test(i.t))) continue;
    for (const m of i.t.matchAll(/(?:^|[^.!?]\s)([A-ZÉÈÀÂÎÔÛÇ][a-zéèêëàâîïôöûüç-]{1,20}(?:\s[A-ZÉÈ][a-zéèêëàâîïôöûüç-]{1,20})?)/g)) { const n = m[1]; if (!JV_MOTS.has(n.split(" ")[0])) set.add(n); }
  }
  return [...set].slice(0, 40);
}
/* la dictée Voxtral reconnaît mieux les prénoms de tes proches */
/* mode discret : à la voix (« mode discret » / « tu peux parler ») ou par la case ; il se tait aussi tout seul quand le téléphone est en silencieux */
function jvCommandeVoix(text){
  if (jvAcroDemande(text, false)) {
    if (cvVisible()) { cvSend(text, { voix: true }); return true; }
    const r = jvAcro(); toast(r.ecrit.replace(/\*\*/g, ""), "", null, 9000);
    if (CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(r.dit)); } catch (e) {} }
    return true;
  }
  const n = cvNorm(String(text).replace(/[’`]/g, "'")).replace(/[^a-z' ]+/g, " ").replace(/\s+/g, " ").trim().replace(new RegExp("^(?:" + [jvNom(), "jarvis", "nestor", "vega"].map(x => cvNorm(x)).join("|") + ")\\s+"), "");
  const off = /^(?:(?:passe|mets toi|reste) )?(?:en )?mode (?:discret|silencieux)(?: s'il te plait)?$|^(?:active|mets) (?:le )?mode (?:discret|silencieux)$|^silence(?: s'il te plait)?$/;
  const on = /^(?:tu peux (?:re)?parler|reparle|mode (?:normal|vocal)|(?:fin|sors) du mode (?:discret|silencieux)|(?:desactive|coupe) le mode (?:discret|silencieux))(?: s'il te plait)?$/;
  if (off.test(n)) { CFG.jvDiscret = true; saveCfg(); try { hush(); } catch (e) {} toast("mode discret : je ne parle plus · dis « tu peux parler » pour que je reprenne", "", null, 5000); return true; }
  if (on.test(n)) { CFG.jvDiscret = false; saveCfg(); toast("je peux de nouveau te répondre à voix haute", "", null, 4000); return true; }
  return false;
}
/* ---------- correctif du 25/11 : une longue dictée n'est jamais découpée à l'aveugle ----------
   Si Claude ne répond pas (même après un second essai), la dictée reste entière, en une ligne « à ranger »,
   et Nestor la range dès qu'il répond : au retour dans l'appli, au retour du réseau, ou toutes les 30 min. */
const jvLongue = t => String(t || "").length > 160 || splitText(String(t || "")).length >= 3;
const JV_RANGER_LS = "copilote_a_ranger";
const jvHM = t => { const d = new Date(t); return `${d.getHours()} h ${String(d.getMinutes()).padStart(2, "0")}`; };
function jvARanger(text, src, err, muet){
  const now = Date.now();
  const it = { id: uid(), created: now, done: false, doneAt: null, src: src || "voix", raw: text, title: src === "mail" ? "À ranger · " + (text.length > 60 ? text.slice(0, 58).trim() + "…" : text) : `Dictée de ${jvHM(now)} à ranger`, cat: "remarque", ch: "", u: 2, due: null, time: null, note: text, aRanger: 1 };
  it.orig = { cat: it.cat, ch: "", u: 2, slot: bucket(it) };
  S.items.unshift(it); save(); if (!muet) idle(); render([it.id]); if (!muet) vib([12, 50, 12]);
  const L = LS.get(JV_RANGER_LS, null) || []; L.push({ id: it.id, sp: SPACE, text, src: src || "voix", at: now, essai: now }); LS.set(JV_RANGER_LS, L);
  try { jvFriction("à ranger", text); } catch (e) {}
  if (!muet) { const pourquoi = aiRaison(err); if (jvCreditVide(err && err.message)) toast("Crédit Claude épuisé : ta dictée reste entière, je la range dès qu'il est rechargé", "recharger", () => { try { if (NATIVE) tn("openUrl", { url: JV_CONSOLE }); else window.open(JV_CONSOLE, "_blank"); } catch (e) {} }, 12000); else toast(`Claude : ${pourquoi}. Ta dictée reste entière, je la range dès qu'il répond.`, "", null, 9000); }
}
function jvRangeFin(id){
  for (const sp of ["pro", "perso"]) { const st = spaceState(sp); if ((st.items || []).some(i => i.id === id)) { st.items = st.items.filter(i => i.id !== id); putSpace(sp, st); } }
  LS.set(JV_RANGER_LS, (LS.get(JV_RANGER_LS, null) || []).filter(x => x.id !== id));
}
let JV_RANGE_ON = false;
async function jvRangerAttente(force){
  if (JV_RANGE_ON || !CFG.key || navigator.onLine === false || (typeof listening !== "undefined" && listening) || $("ring").classList.contains("think")) return;
  // supprimée ou cochée à la main, ou vieille de plus d'une semaine : on n'y touche plus
  const L = (LS.get(JV_RANGER_LS, null) || []).filter(x => Date.now() - x.at < 7 * 86400e3 && (spaceState(x.sp).items || []).some(i => i.id === x.id && !i.done));
  LS.set(JV_RANGER_LS, L);
  const x = L.find(x => force || Date.now() - (x.essai || 0) > 10 * 60e3); if (!x) return;
  JV_RANGE_ON = true;
  try {
    x.essai = Date.now(); LS.set(JV_RANGER_LS, L);
    const lignes = x.src === "mail" ? jvLignesMail(x.text) : [];
    if (lignes.length < 2) { await capture(x.text, x.src, undefined, { reprise: x.id }); return; }
    // un mail en plusieurs lignes : une ligne à la fois ; ce que Claude n'a pas pu ranger reste à ranger
    const avant = jvIdsTous(), reste = [];
    for (const l of lignes) if (await capture(l, "mail", undefined, { fond: true, muet: true, sansSecours: true, ligneMail: true }) === false) reste.push(l);
    if (!reste.length) jvRangeFin(x.id);
    else if (reste.length < lignes.length) {
      const t = reste.join("\n"), st = spaceState(x.sp), it = (st.items || []).find(i => i.id === x.id);
      if (it) { it.raw = it.note = t; putSpace(x.sp, st); }
      LS.set(JV_RANGER_LS, (LS.get(JV_RANGER_LS, null) || []).map(y => y.id === x.id ? Object.assign(y, { text: t }) : y));
    }
    const n = [...jvIdsTous()].filter(id => !avant.has(id)).length;
    if (reste.length < lignes.length) { render(); toast(`mail « Nestor » rangé${n ? " : " + n + " ajout" + (n > 1 ? "s" : "") : ""}${reste.length ? " · " + reste.length + " ligne" + (reste.length > 1 ? "s" : "") + " encore à ranger" : ""} ✓`, "", null, 7000); }
  }
  finally { JV_RANGE_ON = false; }
}
/* ---------- lot 20 : le mail « Nestor » ----------
   Il s'envoie un mail sur son Gmail, « Nestor » en objet, une info par ligne : chaque ligne est rangée comme une dictée.
   Garde-fou : seuls ses propres mails comptent (envoyés depuis ce Gmail), plus les adresses qu'il ajoute lui-même,
   et pour celles-là, le mail doit être authentifié (SPF ou DKIM) : personne d'autre ne peut lui glisser des tâches. */
const jvMailNestorOn = () => CFG.jvMailNestor !== false;
const jvMailNestorDe = () => String(CFG.jvMailNestorDe || "").toLowerCase().split(/[\s,;]+/).filter(a => /^[^@\s]+@[^@\s]+\.[a-z]{2,}$/.test(a)).slice(0, 5);
let JV_MN_ON = false;
/* correctif du 26/11 : les lignes du mail, une info chacune (numéros et puces retirés).
   Avec des numéros ou des puces, une ligne qui n'en a pas prolonge la précédente (ligne repliée par la messagerie). */
const JV_PUCE = /^\s*(?:\d{1,2}\s*[.)\-–]|[-•*–·])\s+/;
function jvLignesMail(t){
  const L = String(t || "").replace(/\r/g, "").split("\n").map(l => l.trim()).filter(Boolean), out = [];
  if (L.filter(l => JV_PUCE.test(l)).length >= 2) {
    for (const l of L) { if (JV_PUCE.test(l) || !out.length) out.push(l.replace(JV_PUCE, "")); else out[out.length - 1] += " " + l; }
  } else {
    for (const l of L) { const p = out[out.length - 1]; if (p && p.length >= 60 && !/[.!?:;)]$/.test(p) && /^[a-zà-ÿ(]/.test(l)) out[out.length - 1] = p + " " + l; else out.push(l.replace(JV_PUCE, "")); }
  }
  return out.map(x => x.replace(/\s+/g, " ").trim()).filter(Boolean);
}
function jvIdsTous(){ return new Set(["pro", "perso"].flatMap(sp => (spaceState(sp).items || []).map(i => i.id))); }
/* le texte du mail en gardant ses lignes (une ligne = une info) */
function jvGmLignes(p){
  const dec = d => { try { return new TextDecoder().decode(Uint8Array.from(atob(d.replace(/-/g, "+").replace(/_/g, "/")), c => c.charCodeAt(0))); } catch (e) { return ""; } };
  const parts = [], walk = x => { if (!x) return; if (x.parts) x.parts.forEach(walk); else if (x.body && x.body.data) parts.push({ t: x.mimeType || "", d: x.body.data }); };
  walk(p);
  const plain = parts.find(x => x.t === "text/plain"), html = parts.find(x => x.t === "text/html");
  if (plain) return dec(plain.d).replace(/\r/g, "");
  if (html) {
    const doc = new DOMParser().parseFromString(dec(html.d).replace(/<br\s*\/?>|<\/(?:p|div|li|tr|h\d)>/gi, "$&\n"), "text/html");
    doc.querySelectorAll("style,script,head,blockquote").forEach(x => x.remove());
    return (doc.body && doc.body.textContent) || "";
  }
  return "";
}
async function jvMailNestor(force){
  if (!jvMailNestorOn() || !gMailOk() || JV_MN_ON) return null;
  if (!force && Date.now() - (LS.get("copilote_mn_last", 0) || 0) < 10 * 60e3) return null;
  JV_MN_ON = true; LS.set("copilote_mn_last", Date.now());
  let ranges = 0;
  try {
    const de = ["from:me"].concat(jvMailNestorDe().map(a => "from:" + a)).join(" OR ");
    const l = await jvGmail("messages?maxResults=10&q=" + encodeURIComponent(`subject:Nestor newer_than:7d -in:trash -in:spam (${de})`));
    if (!l || l.erreur) { LS.set("copilote_mn_etat", { at: Date.now(), err: (l && l.erreur) || "Gmail injoignable" }); return null; }
    const vus = new Set(LS.get("copilote_mn_vus", null) || []);
    const ids = (l.messages || []).map(m => m.id).filter(id => !vus.has(id)).reverse();
    for (const id of ids.slice(0, 5)) {
      const m = await jvGmail(`messages/${id}?format=full`); if (!m || m.erreur) continue;
      vus.add(id); LS.set("copilote_mn_vus", [...vus].slice(-200));
      const sujet = jvHd(m, "subject");
      if (!/^\s*(?:(?:re|tr|fwd?)\s*:\s*)*nestor\b/i.test(sujet)) continue;   // l'objet commence par « Nestor »
      const exp = (/<([^>]+)>/.exec(jvHd(m, "from")) || [null, jvHd(m, "from")])[1].trim().toLowerCase();
      const moi = (m.labelIds || []).includes("SENT");
      const ar = jvHd(m, "authentication-results") + " " + jvHd(m, "arc-authentication-results"), dom = (exp.split("@")[1] || "").replace(/[^a-z0-9.-]/g, ""), dx = dom.replace(/\./g, "\\.");
      const auth = !!dom && (new RegExp(`dmarc=pass[^;]*header\\.from=${dx}\\b`, "i").test(ar) || new RegExp(`dkim=pass[^;]*header\\.(?:i=@|d=)(?:[\\w-]+\\.)*${dx}\\b`, "i").test(ar) || new RegExp(`spf=pass[^;]*smtp\\.mailfrom=(?:[^@\\s;]*@)?(?:[\\w-]+\\.)*${dx}\\b`, "i").test(ar));   // la signature doit être celle du domaine de l'expéditeur
      if (!moi && !(jvMailNestorDe().includes(exp) && auth)) continue;
      // le corps, sans la signature ni le message cité
      let corps = String(jvGmLignes(m.payload) || m.snippet || "").replace(/[ \t\u00a0]+/g, " ").replace(/\n{3,}/g, "\n\n");
      corps = corps.split(/\n\s*(?:--\s*\n|_{5,}|Envoyé de |Envoyé depuis |Sent from |Le .{3,120} a écrit ?:|On .{3,120} wrote:|De ?: .+\n|>)/)[0];
      // une ligne = une info : chaque ligne est rangée à part (petite demande, réponse rapide, jamais tout en un bloc)
      const sr = sujet.replace(/^\s*(?:(?:re|tr|fwd?)\s*:\s*)*nestor\b[\s:,.-]*/i, "").trim();
      const lignes = jvLignesMail(corps.slice(0, 4000));
      let textes = lignes.length ? lignes.map(l => sr ? `${sr} : ${l}` : l) : sr ? [sr] : [];
      if (!textes.length) continue;
      { const n0 = textes.length; textes = textes.filter(t => !l1Piege(t)); if (textes.length < n0) l1PiegeNote("mail", ""); if (!textes.length) continue; }   // lot 1 : un mail transféré peut contenir un piège
      if (textes.length > 12) { const k = Math.ceil(textes.length / 12), g = []; for (let i = 0; i < textes.length; i += k) g.push(textes.slice(i, i + k).join("\n")); textes = g; }
      const avant = jvIdsTous(); let ok = false;
      for (const t of textes) if (await capture(t, "mail", undefined, { fond: true, muet: true, ligneMail: true }) !== false) ok = true;
      const nv = ["pro", "perso"].flatMap(sp => spaceState(sp).items || []).filter(i => !avant.has(i.id)), aR = nv.filter(i => i.aRanger).length, n = nv.length - aR;
      if (ok) { ranges++; render(); toast(`mail « Nestor » de ${jvHM(+m.internalDate || Date.now())} rangé${n > 0 ? " : " + n + " ajout" + (n > 1 ? "s" : "") : ""}${aR ? " · " + aR + " ligne" + (aR > 1 ? "s" : "") + " à ranger dès que Claude répond" : ""} ✓`, "", null, 7000); }
    }
    LS.set("copilote_mn_etat", { at: Date.now(), n: ranges });
  } catch (e) { LS.set("copilote_mn_etat", { at: Date.now(), err: "Gmail injoignable" }); }
  finally { JV_MN_ON = false; }
  return ranges;
}
function paintMailNestor(){
  const st = $("cvMnSt"); if (!st) return;
  $("cvMnChk").checked = jvMailNestorOn(); $("cvMnDe").value = CFG.jvMailNestorDe || "";
  const e = LS.get("copilote_mn_etat", null);
  st.textContent = !gMailOk() ? "Il faut d'abord autoriser Gmail (réglages > Colis > autoriser Gmail)."
    : !jvMailNestorOn() ? "Coupé."
    : "Envoie-toi un mail avec « Nestor » en objet, une info par ligne : je le relève toutes les 10 minutes quand l'appli est ouverte, sinon toutes les 30."
      + (e ? (e.err ? ` Dernier relevé : ${e.err}.` : ` Dernier relevé : ${jvHM(e.at)}${e.n ? ", " + e.n + " mail" + (e.n > 1 ? "s" : "") + " rangé" + (e.n > 1 ? "s" : "") : ""}.`) : "");
}
/* ---------- lot 19 : au cercle, « Nestor, … » s'adresse à lui (ni tâche ni mémo) ---------- */
/* ce qui suit son nom (« Dis Nestor, je rentre » → « je rentre ») ; null si la phrase ne commence pas par son nom */
function jvAppel(text){
  const noms = [...new Set([jvNom(), "Nestor", "Jarvis"].map(x => cvNorm(x).replace(/[^a-z0-9]+/g, "")))].filter(Boolean);
  const t = String(text || "").replace(/[’`]/g, "'");
  const m = cvNorm(t).match(new RegExp("^\\s*(?:(?:dis|hey|he|eh|ok|allo)[\\s,!]+)?(?:" + noms.join("|") + ")(?![a-z0-9])[\\s,.:;!?-]*"));
  return m ? t.slice(m[0].length).trim() : null;
}
/* raccourcis : faits tout de suite, sans passer par Claude (les prochains automatismes s'ajoutent ici) */
const JV_RACCOURCIS = [
  { nom: "rentre", pret: () => jvNetOn() || haPret(),
    rx: /^(?:je (?:rentre|reviens|suis rentree?|suis sur le (?:chemin du )?retour|suis en route pour la maison|suis (?:a la maison|chez moi)|arrive (?:a la maison|chez moi))|on rentre|j'arrive a la maison)(?: (?:a la maison|chez moi|du (?:boulot|travail|taf|bureau|golf|chantier)))?(?: (?:maintenant|la|tout de suite|bientot))?$/,
    faire: async () => { const r = await maisonScene("rentre"); return /pas pu/.test(r.dit) ? { err: r.dit } : { dit: r.dit + jvDitPique("rentre") }; } },   // 13/12/2026 : la même scène partout (chauffage, lumière le soir, écran maison)
  { nom: "pars", pret: () => jvNetOn() || haPret(),
    rx: /^(?:je (?:pars|m'en vais|file|suis partie?|suis sortie? de (?:la maison|chez moi)|ne suis plus (?:a la maison|chez moi)|quitte (?:la maison|chez moi)|sors de (?:la maison|chez moi)|vais (?:au|a l') ?(?:boulot|travail|taf|bureau|chantier|agence))|j'ai quitte (?:la maison|chez moi)|on part|on est partis?)(?: (?:de la maison|de chez moi|(?:au|a l') ?(?:boulot|travail|taf|bureau|chantier|agence)))?(?: (?:maintenant|la|tout de suite|ce matin))?$/,
    faire: async () => { const r = await maisonScene("pars"); return /pas pu/.test(r.dit) && !/tout éteint/.test(r.dit) ? { err: r.dit } : { dit: r.dit + jvDitPique("pars") }; } },   // 13/12/2026 : lumières, télé, musique, chauffage, écran maison
];
/* fait le raccourci et le garde dans la conversation : s'il l'ouvre ensuite, Nestor sait ce qui a été fait */
async function jvFaireRaccourci(r, texte){
  const o = await r.faire(texte), silence = !!o.silence, dit = silence ? "(fait, sans réponse parlée)" : o.err || o.dit;
  cvFraiche();
  if (silence) JV.view.push({ r: "u", t: texte });   // v144 : réussite silencieuse : pas de bulle de réponse
  else JV.view.push({ r: "u", t: texte }, { r: "a", t: dit, usd: 0 });
  if (o.prop) JV.view.push(o.prop);   // lot F : une action groupée attend sa confirmation
  JV.msgs.push({ role: "user", content: texte }, { role: "assistant", content: dit });
  JV.at = Date.now(); await cvSave();
  return o;
}
function jvRaccourci(reste){
  const n = cvNorm(String(reste || "").replace(/[’`]/g, "'")).replace(/\bs'il te plait\b/g, " ").replace(/[^a-z0-9' ]+/g, " ").replace(/\s+/g, " ").trim().replace(/^(?:bon|ok|allez|alors) /, "");
  return JV_RACCOURCIS.find(r => r.rx.test(n) && r.pret()) || null;
}
/* appelé par capture() pour la dictée du cercle et le texte tapé : true = c'est pour Nestor, rien d'autre ne se fait */
function jvPourNestor(text){
  let reste = jvAppel(text);
  if (reste === null && jvSuiteOn()) reste = String(text || "").trim();   // lot 23 : il répond à la question de Nestor
  JV_SUITE = null;
  if (reste === null) return false;
  if (!reste) { try { idle(); } catch (e) {} openConv(); return true; }   // « Nestor » tout seul : la conversation s'ouvre
  if (/^(?:(?:fais|donne|lance)[- ]moi |(?:mon|le|ton) )?(?:brief|point)(?: du (?:jour|matin))?[ .!?]*$/i.test(cvNorm(reste))) {   // « Nestor, mon brief »
    try { idle(); } catch (e) {} LS.set("copilote_brief", ymd(new Date())); setTimeout(() => jvBrief().catch(() => {}), 300); return true;
  }
  if (typeof alarmIntent === "function" && typeof ALARM_RX !== "undefined" && (ALARM_RX.test(norm(reste)) || TIMER_RX.test(norm(reste)))) {   // réveil, minuteur : l'Horloge du téléphone, sans Claude
    alarmIntent(reste).then(ok => { if (!ok) return jvAuCercle(reste); }).catch(() => jvAuCercle(reste)).catch(() => {});
    return true;
  }
  jvAuCercle(reste).catch(() => { try { idle(); } catch (e) {} toast("je n'ai pas pu répondre", "", null, 5000); });
  return true;
}
async function jvAuCercle(reste){
  try { ringState("think"); hint(jvNom() + " t'écoute…"); } catch (e) {}
  try { await memUnlock(); } catch (e) {}
  const parle = t => { if (CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(t)); } catch (e) {} } };
  const r = jvRaccourci(reste);
  if (r) {
    const n0r = JV.view.length;
    const o = await jvFaireRaccourci(r, reste);
    idle();
    if (o.silence) { vib(18); return; }   // v144 : succès silencieux : l'éclat doré a déjà été fait, ni bulle ni voix
    const B = jvBulle(reste, n0r), nvr = JV.view.slice(n0r).filter(v => v.r === "p");   // lot F : la carte « confirmer » reste dans la bulle
    if (o.err) { B.err = true; B.dire(o.err); B.fin(nvr); parle(o.err); return; }
    if (!o.eclat) flashOk();
    vib(18); B.dire(o.dit); B.fin(nvr); parle(o.dit);
    return;
  }
  if (!CFG.key) { idle(); toast("il me faut ta clé Claude pour te répondre (réglages)", "", null, 6000); return; }
  if (JV.busy) { idle(); toast("je réponds déjà à autre chose, réessaie dans un instant", "", null, 5000); return; }
  const n0 = JV.view.length;
  // lot 23 : la réponse s'écrit dans la bulle, au rythme de la voix ; la conversation ne s'ouvre que s'il la touche
  const B = jvBulle(reste);
  window.JV_MAISON_SILENCE = "";
  await cvSend(reste, { voix: true, phrase: B.phrase });
  idle();
  const nv = JV.view.slice(n0), msil = window.JV_MAISON_SILENCE;   // v145 : maison_agir réussi en silence : l'éclat doré est déjà parti, ni bulle vide ni voix
  if (msil && msil.mode === "silence" && !nv.some(v => v.r === "a" || v.r === "p" || v.r === "e")) { try { jvBulleFerme(true); } catch (e) {} vib(18); return; }
  if (!nv.some(v => v.r === "e") && !msil) flashOk();
  B.fin(nv);
}


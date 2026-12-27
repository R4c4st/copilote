/* ---------- le rapport technique ne porte aucun texte ----------
   Dernier passage sur le rapport entier, quelles que soient les sections : phrases citées → longueur, personnes → « contact 1 »,
   groupes → « groupe 1 », chantiers → « chantier 1 », titres de tâches → « tâche 1 », numéros et sujets sensibles retirés.
   Restent les comptes, les horaires, les applis et les durées. */
const JV_MQ_GARDE = new Set("nestor jarvis claude haiku sonnet google mistral samsung garmin withings health sante maison waze spotify youtube android netatmo perplexity whatsapp signal messages message gmail outlook voix jour lot mail sms agenda golf tri pro perso".split(" "));
function jvMqSources(){
  const P = [], add = (type, noms) => { const L = noms.map(n => String(n || "").trim()).filter(n => n.length >= 2); if (L.length) P.push({ type, noms: L }); };
  const essai = f => { try { f(); } catch (e) {} };
  essai(() => jvProches().forEach(i => add("contact", [i.pe.nom, ...jvSurnoms(i.pe)])));
  essai(() => contacts().forEach(c => add("contact", [c.name])));
  essai(() => add("contact", [fullName()]));
  essai(() => hubEquipe().forEach(n => add("contact", [n])));
  essai(() => Object.values(LS.get("copilote_freq", {}) || {}).forEach(e => add("contact", [e.w])));
  essai(() => Object.values(LEC.regles).forEach(r => add(r.g ? "groupe" : "contact", [r.nom])));
  essai(() => LEC.pile.forEach(e => { add(e.g ? "groupe" : "contact", [e.de || e.nom || e.who]); }));
  essai(() => chantiers().forEach(c => add("chantier", [c.name])));
  return P;
}
function jvMqTitres(){
  const T = [];
  try { for (const sp of ["pro", "perso"]) for (const i of (sp === SPACE ? S : spaceState(sp)).items || []) T.push(i.title); } catch (e) {}
  try { [...(LS.get(JRN_ATT, []) || []), ...[...MEM.jrn.values()].flatMap(o => o.e || [])].forEach(e => T.push(e.x)); } catch (e) {}
  // un titre d'un seul mot court (« Sport ») abîmerait les libellés du rapport : entre guillemets, il est déjà masqué
  return [...new Set(T.map(t => String(t || "").trim()).filter(t => t.length >= 12 || (t.length >= 6 && /\s/.test(t))))].sort((a, b) => b.length - a.length);
}
function jvMasque(txt){
  const nums = {}, num = (type, cle) => { const m = nums[type] = nums[type] || new Map(); if (!m.has(cle)) m.set(cle, m.size + 1); return `${type} ${m.get(cle)}`; };
  const bord = (s, f) => new RegExp(`(?<![\\p{L}\\p{N}])${jvEscRx(s)}(?![\\p{L}\\p{N}])`, f);
  const coupe = String(txt).indexOf("\n\n"), tete = String(txt).slice(0, coupe + 2);   // l'en-tête n'est pas retouché
  // 1. tout ce qui est cité, sauf la raison d'une panne d'outil (écrite par le programme ; noms et titres y sont masqués ensuite)
  let t = String(txt).slice(coupe + 2).replace(/(· erreur(?: ×\d+)? · outil ·[^\n]*\n\s*)« ([^\n]*) »/g, "$1\u0001$2\u0002").replace(/«\s*([\s\S]*?)\s*»/g, (m, x) => `(${x.length} car.)`).replace(/“([^”\n]*)”|"([^"\n]*)"/g, (m, a, b) => `(${(a || b || "").length} car.)`);
  t = t.replace(/\u0001/g, "« ").replace(/\u0002/g, " »");
  // 2. les titres de tâches, puis les noms : entiers sans tenir compte des majuscules, un prénom ou un nom seul avec sa majuscule
  jvMqTitres().forEach(x => { t = t.replace(bord(x, "giu"), () => num("tâche", busKey(x))); });
  const R = [];
  jvMqSources().forEach(p => {
    const prem = p.noms.map(n => busKey(n));
    let cle = null; for (const k of prem) { const d = R.find(r => r.type === p.type && r.k === k); if (d) { cle = d.cle; break; } }
    cle = cle || prem[0];
    p.noms.forEach(n => {
      const k = busKey(n); if (!k || JV_MQ_GARDE.has(k)) return;
      R.push({ type: p.type, cle, k, s: n, f: "giu" });
      if (p.type === "contact" && /\s/.test(n)) n.split(/\s+/).forEach(m => { const km = busKey(m); if (km.length >= 3 && !JV_MQ_GARDE.has(km)) R.push({ type: p.type, cle, k: km, s: m.charAt(0).toUpperCase() + m.slice(1), f: "gu" }); });
    });
  });
  R.sort((a, b) => b.s.length - a.s.length).forEach(r => { t = t.replace(bord(r.s, r.f), () => num(r.type, r.cle)); });
  // 3. numéros, adresses, sujets sensibles liés à un proche
  t = t.replace(/(?<![\p{L}\p{N}])(?:\+\d{2}|0)[ .-]?[1-9](?:[ .-]?\d{2}){4}(?!\d)|\+\d{9,14}/gu, "(numéro)").replace(/[\w.+-]+@[\w-]+\.[\w.-]+/g, "(adresse)");
  const lien = /\b(?:soeur|frere|mere|pere|maman|papa|fils|fille|enfants?|femme|mari|ex|compagne|compagnon)\b/;
  t = t.split("\n").map(l => { const n = cvNorm(l); return lien.test(n) && JV_SENSIBLE.test(n.replace(lien, "")) ? l.match(/^\s*(?:- )?/)[0] + "(ligne sensible masquée)" : l; }).join("\n");
  return tete + t;
}
/* la santé, sans aucune valeur : ce qui a échoué et la date de la dernière donnée par type */
function jvRapportSante(){
  const st = LS.get(JV_SANTE_ETAT, null) || {}, R = { refus: "accès refusé", delai: "hors délai", erreur: "erreur" };
  const rate = Object.entries(st.raison || {}).map(([k, v]) => `${k} : ${R[v] || v}`), d = st.dern || {};
  return ["", "SANTÉ (état, sans valeurs)",
    `- reliée ${jvSanteOn() ? "oui" : "non"} · dernière lecture ${st.at ? jvDt34(st.at) : "jamais"} · échecs : ${rate.join(", ") || "aucun"}`,
    "- dernière donnée : " + ["sommeil", "poids", "seances", "pas"].map(k => `${JV_SANTE_TYPES[k]} ${d[k] || "aucune"}`).join(" · ")].join("\n");
}
{ const f = jvRapportTech; jvRapportTech = async function(){
  let t = await f.apply(this, arguments);
  try { t = jvMasque(t); } catch (e) { t = t.split("\n").slice(0, 3).join("\n") + "\nRapport retiré : le masquage a échoué."; }
  try { t += "\n" + jvRapportSante(); } catch (e) {}
  return t;
}; }

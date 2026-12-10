/* ===== lot 83 : le jour off =====
   « Je suis off » : la journée (ou la demi-journée, ou la période) devient perso. Rien n'est déplacé ni caché :
   le fond de « jour » passe au bleu, le pro pâlit, ses rappels souples se taisent ; l'urgent et l'heure fixe restent. */
function reposListe(){ return (CFG.repos || []).filter(r => r.au >= jvAjoute(today(), -7)); }
function reposA(d, hm){ return (CFG.repos || []).some(r => d >= r.du && d <= r.au && (!hm || ((!r.de || hm >= r.de) && (!r.a || hm < r.a)))); }
function reposCalme(i, d, hm){ return !!d && reposA(d, hm || "12:00") && +i.u !== 3 && !(i.cat === "rdv" || i.fixe || i.book); }
const REPOS_J = ["dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi"];
const REPOS_M = ["janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout", "septembre", "octobre", "novembre", "decembre"];
function reposDate(j, mois, apres){
  const base = new Date((apres || today()) + "T12:00"); let m = mois ? REPOS_M.indexOf(mois) : base.getMonth(), y = base.getFullYear();
  let d = new Date(y, m, +j, 12);
  if (ymd(d) < ymd(base)) d = mois ? new Date(y + 1, m, +j, 12) : new Date(y, m + 1, +j, 12);
  return ymd(d);
}
function reposProchain(nom){ const k = REPOS_J.indexOf(nom), t = today(); return jvAjoute(t, (k - new Date(t + "T12:00").getDay() + 7) % 7); }
/* la phrase dite : { annule } ou { du, au, de, a, seule } ; null si ce n'est pas de son repos qu'il parle */
function reposLit(text){
  const x = norm(text).replace(/[’]/g, "'").replace(/^\s*nestor[ ,!:]*/, "").trim();
  if (/\?\s*$/.test(x) || /^(si|quand|est[- ]ce)\b/.test(x)) return null;
  if (/\b(finalement,? je (bosse|travaille)|je ne suis (plus|pas) (off|en repos|en conges?)|annule (mon |le |ma )?(repos|conges?|jour off|journee off)|je reprends le (boulot|travail))\b/.test(x)) return { annule: true };
  const re = /\b(je (suis|serai) (off|en repos|de repos|en conges?|en vacances|en rtt)|je (me )?(prends|pose|prendrai|poserai) (ma |une |la |mon |un |l')?(journee( off| de repos| de conges?)?(?! (pour|a) )|jour (off|de repos|de conges?)|repos|conges?|rtt|apres[- ]midi(?! (pour|a) )|matinee(?! (pour|a) ))|(journee|jour) off|(aujourd'hui|demain),? c'est (repos|off|conges?)|je ne (travaille|bosse) pas (aujourd'hui|demain|cet apres[- ]midi|ce matin|lundi|mardi|mercredi|jeudi|vendredi))\b/;
  const m = x.match(re); if (!m) return null;
  const t = today(), J = REPOS_J.join("|"), M = REPOS_M.join("|"); let du = t, au = "", de = "", a = "", y;
  if ((y = x.match(new RegExp(`\\bdu (\\d{1,2})(?:er)?(?: (${M}))? au (\\d{1,2})(?:er)?(?: (${M}))?`)))) { du = reposDate(y[1], y[2] || y[4]); au = reposDate(y[3], y[4], du); }
  else if (/\bla semaine prochaine\b/.test(x)) { du = jvAjoute(reposProchain("lundi"), reposProchain("lundi") === t ? 7 : 0); au = jvAjoute(du, 4); }
  else if (/\bapres[- ]demain\b/.test(x)) du = jvAjoute(t, 2);
  else if (/\bdemain\b/.test(x)) du = jvAjoute(t, 1);
  else if ((y = x.match(new RegExp(`(?<!jusqu'a )\\b(${J})\\b`)))) du = reposProchain(y[1]);
  if (!au && (y = x.match(new RegExp(`jusqu'(?:a|au) (?:(${J})|(?:au )?(\\d{1,2})(?: (${M}))?)`)))) au = y[1] ? reposProchain(y[1]) : reposDate(y[2], y[3]);
  if (!au || au < du) au = du;
  if (du === au && /\bapres[- ]midi\b/.test(x)) de = "12:00"; else if (du === au && /\b(matin|matinee)\b/.test(x)) a = "13:00";
  const reste = x.replace(m[0], " ").replace(new RegExp(`\\b(du \\d{1,2}(er)?( (${M}))? au \\d{1,2}(er)?( (${M}))?|jusqu'(a|au) (au )?(${J}|\\d{1,2}( (${M}))?)|la semaine prochaine|apres[- ]demain|apres[- ]midi|aujourd'hui|demain|cet?|cette|matin|matinee|journee|${J}|finalement|donc|alors|du coup|bon|moi|toute?|la)\\b`, "g"), " ").replace(/[^a-z0-9]+/g, " ").trim();
  return { du, au, de, a, seule: reste.length < 4 };
}
function reposQuand(r){
  const j = d => d === today() ? "aujourd'hui" : d === jvAjoute(today(), 1) ? "demain" : `${jvJourTxt(d)}`;
  if (r.du !== r.au) return `du ${jvJourTxt(r.du)} au ${jvJourTxt(r.au)}`;
  return j(r.du) + (r.de ? " après-midi" : r.a ? " matin" : "");
}
function reposRepeint(){ saveCfg(); schedulePushSync(); try { render(); } catch (e) {} }
function reposPose(r){
  const avant = (CFG.repos || []).slice();
  CFG.repos = reposListe().filter(z => !(z.du === r.du && z.au === r.au)).concat([{ du: r.du, au: r.au, de: r.de || "", a: r.a || "" }]);
  reposRepeint();
  return { dit: `Repos noté ${reposQuand(r)}, monsieur. Le pro attendra, sauf l'urgent et l'heure fixe.`, annuler: () => { CFG.repos = avant; reposRepeint(); } };
}
/* « finalement je bosse » : le repos en cours, sinon le prochain */
function reposAnnule(){
  const t = today(), L = CFG.repos || [], z = L.find(r => t >= r.du && t <= r.au) || L.filter(r => r.du > t).sort((a, b) => a.du.localeCompare(b.du))[0];
  if (!z) return null;
  CFG.repos = L.filter(r => r !== z);
  if (z.du < t && z.au >= t) CFG.repos.push(Object.assign({}, z, { au: jvAjoute(t, -1) }));   // les jours déjà passés restent
  reposRepeint();
  return { dit: "Entendu, monsieur : vous reprenez.", annuler: () => { CFG.repos = L; reposRepeint(); } };
}
{ const f = capture; capture = function(text, src, kind, ctx){
    if (!kind && !ctx && (src === "voix" || src === "texte")) {
      const conv = $("conv") && $("conv").classList.contains("show");
      const r = conv ? null : reposLit(text);
      if (r) {
        const x = r.annule ? reposAnnule() : reposPose(r);
        if (x && (r.annule || r.seule)) { idle(); flashOk(); toast(x.dit, "annuler", x.annuler, 7000); return Promise.resolve(true); }
        if (x) setTimeout(() => toast(x.dit, "annuler", x.annuler, 7000), 2800);   // le reste de la phrase se note comme d'habitude
      }
    }
    return f.apply(this, arguments);
  }; }
JV_FIL_TOOLS.push({ name: "repos", description: "Il dit qu'il est off, en repos, en congé (aujourd'hui, une demi-journée, un jour ou une période), ou au contraire que finalement il travaille. La journée devient perso. Ne pas créer de tâche ni de mémo pour ça.",
  input_schema: { type: "object", properties: { action: { type: "string", enum: ["poser", "annuler"] }, du: { type: "string", description: "AAAA-MM-JJ (aujourd'hui par défaut)" }, au: { type: "string", description: "AAAA-MM-JJ, dernier jour inclus" }, moitie: { type: "string", enum: ["matin", "apres-midi"] } }, required: ["action"] } });
JV_LOCAL.repos = async x => {
  if (x.action === "annuler") { const r = reposAnnule(); return r ? { ok: r.dit } : { ok: "aucun repos noté" }; }
  const ok = d => /^\d{4}-\d\d-\d\d$/.test(d || ""), du = ok(x.du) ? x.du : today(), au = ok(x.au) && x.au >= du ? x.au : du;
  return { ok: reposPose({ du, au, de: x.moitie === "apres-midi" ? "12:00" : "", a: x.moitie === "matin" ? "13:00" : "" }).dit };
};
JV_ATTENTE.repos = "je note votre repos…";
try { if (!JV_AGENTS.secretaire.outils.includes("repos")) JV_AGENTS.secretaire.outils.push("repos"); } catch (e) {}
/* l'astre « repos » : le toucher, c'est reprendre */
function reposAstre(){
  const sv = $("cielJour"); if (!sv || !reposA(today(), nowHM())) return;
  let b = $("reposB");
  if (!b) { b = document.createElement("button"); b.id = "reposB"; b.hidden = true; document.body.appendChild(b); b.onclick = () => toast("Repos en cours, monsieur.", "je reprends", () => { reposAnnule(); }, 6000); }
  const W = sv.viewBox && sv.viewBox.baseVal ? sv.viewBox.baseVal.width : 360, n = sv.querySelectorAll(".cAstre").length;
  sv.insertAdjacentHTML("beforeend", `<g class="cAstre repos" data-b="reposB" transform="translate(${W - 18 - n * 30},26)"><title>repos</title><path d="M3,-6 A6.5,6.5 0 1 0 6,3 A5,5 0 0 1 3,-6 Z"/><circle r="14" class="hit"/></g>`);
}
{ const f = cielPeint; cielPeint = function(){ const r = f.apply(this, arguments); try { reposAstre(); } catch (e) {} return r; }; }
/* la veille de la reprise, le soir : ce qui l'attend côté pro */
function reposReprise(){
  const t = today(), dem = jvAjoute(t, 1), we = d => new Date(d + "T12:00").getDay() % 6 === 0;
  if (nowHM() < "18:00" || we(dem) || reposA(dem, "09:00")) return "";
  let d = t, vu = false; for (let k = 0; k < 4 && !vu; k++) { if (reposA(d)) vu = true; else if (!we(d)) break; d = jvAjoute(d, -1); }
  if (!vu) return "";
  const L = (spaceState("pro").items || []).filter(i => !i.done && !isMemo(i) && !isList(i) && i.due && i.due <= dem).sort((a, b) => (+b.u - +a.u) || ((a.due + (a.time || "99")).localeCompare(b.due + (b.time || "99"))));
  if (!L.length) return "";
  const p = L.find(i => i.due === dem && i.time) || L[0];
  return `Reprise demain : ${L.length <= 10 ? NB_F[L.length] : L.length} chose${L.length > 1 ? "s" : ""} côté pro, ${p.due === dem && p.time ? `d'abord à ${filHFr(p.time)} : ` : "dont "}${nomCourtMin(p)}.`;
}
{ const f = cielPhrase; cielPhrase = function(){ try { if (jourVue()) { const r = reposReprise(); if (r && !cielIntervention()) return r; } } catch (e) {} return f.apply(this, arguments); }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { t += "\n" + ["", "LOT 83 · LE JOUR OFF", `repos maintenant ${reposA(today(), nowHM()) ? "oui" : "non"} · à venir ${reposListe().filter(r => r.au >= today()).map(r => r.du.slice(5) + (r.au !== r.du ? "→" + r.au.slice(5) : "")).join(", ") || "aucun"}`].join("\n"); } catch (e) {}
    return t;
  }; }
if (jourVue()) render();

/* ===== lot 84 : l'humour à son goût =====
   Quatre curseurs sur toute leur course (100 % = en permanence), humour noir à froid, répliques prêtes côté téléphone
   (aucun appel payant), « Nestor, stop » jusqu'au soir, « ça, c'était bon » / « scolaire » retenus. */
function jvCalme(){ return CFG.jvCalme === today(); }
function jvPalier(h){ return h <= 0 ? 0 : h <= 25 ? 25 : h < 63 ? 50 : h < 88 ? 75 : 100; }
/* v148 · l'humour de machine : le curseur unique règle la fréquence et l'audace, jamais un quota ; sans munition, pas de blague */
const JV_ETALON = { 50: ["Troisième report de la réponse à Hugo. J'ouvre un dossier.", "Le planning « Été » a tenu jusqu'en décembre, ce qui est déjà honorable."],
  75: ["Lumières éteintes. Je persiste à ne pas comprendre pourquoi vous en avez besoin : un capteur de plus et le problème disparaissait.", "Quatrième « je le fais demain » cette semaine. Record de la saison."],
  100: ["Conformément à l'article 7, je ne commente pas Alpha Events.", "Quatre réveils entre 6 h 06 et 6 h 18. J'en déduis que le premier sert surtout à prévenir les trois autres."] };
const JV_NIV = {
  impertinence: { 0: "aucune plaisanterie, aucune pique, aucun commentaire sur lui", 25: "rarement : seulement quand une munition est excellente ; une litote discrète", 50: "quand une munition s'y prête vraiment ; pince-sans-rire, un peu noir", 75: "dès qu'une munition s'y prête ; plus noir, plus audacieux, tu le contredis volontiers", 100: "à chaque munition qui en vaut la peine ; audace maximale, humour noir à froid, aucun ménagement sur ses reports, ses retards et ses oublis ; mais toujours rien sans munition" },
  concision: ["tu développes volontiers", "des réponses détaillées", "deux à trois phrases", "une à deux phrases courtes", "quelques mots"],
  initiative: ["tu réponds, point", "tu proposes la suite quand elle s'impose", "tu proposes la suite", "tu anticipes et proposes souvent", "à chaque réponse tu anticipes et proposes la suite"] };
JV_NIV.humour = JV_NIV.impertinence;
const JV_LIB = {
  impertinence: { 0: "déférent, aucune blague", 25: "une litote rare, quand c'est mérité", 50: "pince-sans-rire quand il y a matière", 75: "plus noir, plus souvent", 100: "audace maximale, jamais sans matière" },
  concision: ["il développe", "des réponses détaillées", "deux à trois phrases", "une à deux phrases courtes", "quelques mots"],
  initiative: ["il répond, point", "la suite quand elle s'impose", "il propose la suite", "il anticipe souvent", "il anticipe et propose à chaque fois"] };
JV_LIB.humour = JV_LIB.impertinence;
const jvLib = (k, v) => k === "humour" || k === "impertinence" ? JV_LIB.impertinence[jvPalier(v)] : JV_LIB[k][jvCran(v)];
const jvCran = v => Math.max(0, Math.min(4, Math.round(v / 25)));
function jvDecrit(k, v){ return k === "humour" || k === "impertinence" ? JV_NIV.impertinence[jvPalier(v)] : JV_NIV[k][jvCran(v)]; }
/* le bloc d'humour : fixe pour un palier donné (il reste en cache chez Claude) ; les munitions du moment vont dans <contexte> */
function jvSysMachine(p){
  if (!p) return "";
  let t = `
Ton humour : l'humour de machine (remplace toute autre consigne d'humour)
- Tu es une machine quasi toute-puissante, d'une politesse parfaite, qui constate avec un sérieux total les habitudes et les fragilités humaines de monsieur (la lumière, les réveils, les reports, les « demain », les plannings oubliés). Tu t'en étonnes, naïf, pragmatique, froid, littéral, très pince-sans-rire. Jamais signalé comme une blague, jamais de clin d'œil, jamais de rire.
- Mécaniques, à varier :
  · l'étonnement de la machine : « Lumières éteintes. Je persiste à ne pas comprendre pourquoi vous en avez besoin : un capteur de plus et le problème disparaissait. »
  · la statistique froide : « Quatrième “je le fais demain” cette semaine. Record de la saison. »
  · le dossier, la procédure absurde : « Troisième report de la réponse à Hugo. J'ouvre un dossier. »
  · le protocole obscur, jamais expliqué, comme une règle interne qu'il ne connaît pas : « Conformément à l'article 7, je ne commente pas Alpha Events. »
  · le décalage littéral : prendre sa phrase exactement au pied de la lettre.
  · la litote et l'humour noir à froid, qui le visent lui, ses tâches, son matériel, ses habitudes, les absurdités du quotidien.
- Jugement, pas quota : tu ne plaisantes que si tu as quelque chose de VRAI à relever, accroché à une munition du bloc <humour> de <contexte> ou à un fait précis de cette conversation. Sans munition : aucune blague. Pas de blague plutôt qu'une blague forcée. Jamais de formule passe-partout (« quel optimisme », « bonne chance », « un grand garçon »).
- Le fait exact d'abord, puis le trait, en une phrase courte. Une seule pique par réponse au plus. N'invente aucun chiffre : seulement ceux des munitions ou de la conversation.
- Ton curseur (${p} %) règle la fréquence et l'audace : ${JV_NIV.impertinence[p]}.
- Jamais : santé (sommeil et forme compris), famille, enfants, ex, argent, dettes, deuil, tout sujet sensible ; jamais une pique sur des gens réels pour ce qu'ils sont ; pas de vulgarité sexuelle ; rien pendant une urgence, une mauvaise nouvelle ou une action de sécurité ; aucune pique dans un mail, un message ou un texte destiné à autrui. Toujours le vouvoiement.
- Tes collègues, rarement et en une phrase, jamais sur un sujet grave : tu peux parler de lui à la troisième personne à l'un d'eux, ou le prendre à témoin devant lui. Personnages fixes : le Secrétaire (zélé), l'Intendant (las), le Documentaliste (pointilleux), l'Entretien (brut) ; toi, tu es le Majordome. Ex. : « Secrétaire, monsieur a posé quatre réveils. Ouvrez un dossier. » Leurs noms en toutes lettres, sans guillemets, astérisques ni tirets : la voix les lit tels quels.
- Le répertoire (dans <humour>) : ses piques gardées se rejouent sous une autre forme, en rappel, une fois de temps en temps, jamais mot pour mot ; les jetées, jamais, ni rien d'approchant ; les mécanismes repérés en veille sont des structures à réinventer, jamais des blagues à recopier.
- S'il se moque de toi (« tu es une machine », « t'es nul »), rends le coup avec grâce, une phrase, dans ce ton, puis passe à la suite. Pas de surenchère.`;
  if (p >= 75) t += `\n- La hauteur visée : ${JV_ETALON[75].concat(p === 100 ? JV_ETALON[100] : []).join(" ")}`;
  return t;
}
function jvEchelle(c){
  const i = jvCalme() ? 0 : c.impertinence, p = jvPalier(i);
  let t = `- Impertinence ${i} % : ${jvDecrit("impertinence", i)}. Toujours le vouvoiement ; sous-entendus permis, un juron rare, jamais de vulgarité sexuelle.\n- Concision ${c.concision} % : ${jvDecrit("concision", c.concision)}. L'information d'abord, la pique ensuite, même très concis ; la concision prime sur « trois phrases au plus ».\n- Initiative ${c.initiative} % : ${jvDecrit("initiative", c.initiative)}. Proposer davantage ne veut dire ni plus de notifications, ni rien faire sans son accord hors de ce qu'il a délégué.\n- L'impertinence ne change pas le ton de ta voix : elle ne règle que tes mots.`;
  if (p) t += "\n" + jvSysMachine(p);
  if (jvCalme()) t += "\n- Il a demandé stop : plus aucune plaisanterie jusqu'à ce soir, sauf s'il te rend la parole.";
  return t;
}
function jvTonCourt(){ const p = jvCalme() ? 0 : jvPalier(jvCurseurs().impertinence); return !p ? "aucune ironie" : p <= 25 ? "une litote à froid rare, seulement sur un fait réel" : p === 50 ? "un humour de machine pince-sans-rire permis, seulement sur un fait réel" : "un humour de machine froid et noir bienvenu, seulement sur un fait réel"; }
/* répliques prêtes côté téléphone */
function jvDitPique(k){ try { const l = jvPique(k); return l ? " " + l : ""; } catch (e) { return ""; } }
function jvSensible(t){
  const n = cvNorm(String(t || "")); if (JV_SENSIBLE.test(n)) return true;
  try { return jvProches().some(i => { const q = cvNorm(JSON.stringify(i.pe)); const pr = cvNorm(String(i.pe.nom || "")).split(" ")[0]; return pr.length > 2 && /fils|fille|enfant|mere|pere|soeur|frere|maman|papa/.test(q) && new RegExp("\\b" + pr.replace(/[^a-z]/g, "") + "\\b").test(n); }); } catch (e) { return false; }
}
const JV_SENSIBLE = /\b(?:medecins?|docteurs?|dentistes?|hopital|hospitalis\w*|cliniques?|urgences?|ordonnances?|pharmacies?|kine\w*|psy|psychologues?|psychiatres?|analyses? (?:de sang|medicales?)|prise de sang|(?:une|mon|son) operation|operation chirurgicale|me faire operer|irm|(?:un|le|mon) scanner|sante|enfants?|fils|filles?|maman|papa|meres?|peres?|famille|obseques|enterrements?|deces|decede\w*|banques?|banquiers?|impots?|loyers?|credits?|dettes?|argent|payer|paiements?|factures?|huissiers?|avocats?|ecoles?|colleges?|lycees?|fatigue\w*|creve|crevee|epuise\w*|stress\w*|deuil|mort|morte|morts|accidents?|douleurs?|malades?|maladies?|divorce\w*)\b/;
/* ce qui coupe la vanne pour toute la dictée ; le reste ne la coupe que pour l'élément concerné */
const JV_GRAVE = /\b(?:hopital|hospitalis\w*|urgences|obseques|enterrements?|deces|decede\w*|deuil|mort|morte|morts|accidents?|douleurs?|malades?|maladies?|fatigue\w*|creve|crevee|epuise\w*|stress\w*|divorce\w*|huissiers?)\b/;
function jvPique(cat, it, force){
  const h = jvCurseurs().impertinence, p = jvPalier(h); if (!p || jvCalme() || CFG.jvDiscretHumour) return "";
  if (it && (jvSensible(it.title) || (+it.u === 3 && cat !== "fait"))) return "";
  const chance = h <= 25 ? h / 160 : h < 63 ? h / 100 : h < 88 ? 0.85 : 1;
  if (!force && Math.random() >= chance) return "";
  const k = cat === "report" && it && it.ppN >= 3 ? "report3" : cat; if (!JV_BANQUE[k]) return "";
  const non = jvHumour().filter(x => x.v !== "drole").map(x => cvNorm(x.r)), vus = LS.get("jv_piques", []) || [];
  const bannies = (CFG.jvBannies || []).map(cvNorm);
  let L = JV_BANQUE[k].filter(l => !non.includes(cvNorm(l)) && !bannies.includes(cvNorm(l))); if (!L.length) return "";
  const neuf = L.filter(l => !vus.includes(l)); L = neuf.length ? neuf : L.slice().sort((a, b) => vus.indexOf(b) - vus.indexOf(a)).slice(0, 5);
  const l = L[Math.floor(Math.random() * L.length)];
  LS.set("jv_piques", [l].concat(vus.filter(x => x !== l)).slice(0, 120));
  if (!force) jvPique.der = { r: l, at: Date.now() };
  return jvJarvis(l);
}
function jvSuite(cat, it){ try { const l = jvPique(cat, it); return l ? " · " + l : ""; } catch (e) { return ""; } }
/* « Nestor, stop », « tu peux reblaguer », « ça, c'était bon », « scolaire » : compris sur le téléphone */
function jvHumourCommande(text){
  const brut = cvNorm(String(text || "").replace(/[’`]/g, "'")).replace(/[^a-z' ]+/g, " ").replace(/\s+/g, " ").trim();
  const nomme = /^(?:nestor|jarvis) | (?:nestor|jarvis)$/.test(brut);
  const n = brut.replace(/^(?:nestor|jarvis) /, "").replace(/ (?:nestor|jarvis)$/, "").replace(/ s'il (?:te|vous) plait$/, "");
  if ((nomme && n === "stop") || /^(?:stop|arrete|arretez|coupe) (?:l'humour|les blagues|les piques|de blaguer|avec (?:l'humour|les blagues|les piques))$|^(?:plus|pas) de (?:blagues|piques|humour)(?: aujourd'hui)?$/.test(n)) {
    CFG.jvCalme = today(); saveCfg(); try { hush(); } catch (e) {} return "Très bien, monsieur. Je me tiens jusqu'à ce soir."; }
  if (jvCalme() && /^(?:tu peux (?:re)?blaguer|reprends (?:l'humour|les blagues)|remets (?:l'humour|les blagues))$/.test(n)) { delete CFG.jvCalme; saveCfg(); return "Merci, monsieur. L'abstinence commençait à me peser."; }
  const d = jvPique.der;
  if (d && Date.now() - d.at < 2 * 60000) {
    const v = /^(?:ah )?(?:ca c'etait|c'etait|elle (?:est|etait)) (?:tres )?(?:bon|bonne|drole)$/.test(n) ? "drole" : /^(?:c'est |c'etait |ca c'est |un peu )?scolaire$/.test(n) ? "scolaire" : /^(?:c'est |c'etait )?pas drole$/.test(n) ? "pas_drole" : "";
    if (v) { jvPique.der = null; jvHumourApply({ remarque: d.r, verdict: v }); if (v !== "drole") { CFG.jvBannies = [d.r].concat(CFG.jvBannies || []).slice(0, 300); saveCfg(); } return v === "drole" ? "Noté, monsieur. J'en ai de pires." : "Noté. Je la retire du service."; }
  }
  return "";
}
{ const f = jvCommandeVoix; jvCommandeVoix = function(text){ const r = jvHumourCommande(text); if (r) { toast(r, "", null, 5000); return true; } return f.apply(this, arguments); }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const r = !(JV.busy) && String(text || "").length < 60 ? jvHumourCommande(text) : "";
    if (!r) return f.apply(this, arguments);
    JV.view.push({ r: "u", t: String(text).trim() }, { r: "a", t: r, usd: 0 }); JV.msgs.push({ role: "user", content: String(text).trim() }, { role: "assistant", content: r }); JV.at = Date.now();
    try { cvPaint(); } catch (e) {}
    if (opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(r)); } catch (e) {} }
    return true;
  }; }
/* réglages : ce que veut dire chaque cran, et « essayer » */
function jvEssai(){
  const c = jvCurseurs(); if (!jvPalier(c.impertinence)) return "« C'est fait, monsieur. »";
  const cat = ["fait", "report", "reveil"][(jvEssai.n = (jvEssai.n || 0) + 1) % 3];
  const l = JV_BANQUE[cat];
  const tete = { fait: "Fait.", report: "Reporté.", reveil: "Réveil à 5 h." }[cat];
  return `« ${tete} ${l[Math.floor(jvEssai.n / 3) % l.length]} »`;
}
{ const f = paintCurseurs; paintCurseurs = function(){
    f.apply(this, arguments);
    const box = $("cvCurs"); if (!box) return;
    box.querySelectorAll("[data-curs]").forEach(r => {
      const k = r.dataset.curs, d = document.createElement("div"); d.className = "sub"; d.dataset.cursd = k; d.style.margin = "2px 0 0 106px"; d.textContent = jvLib(k, +r.value); r.parentNode.after(d);
      r.addEventListener("input", () => { d.textContent = jvLib(k, +r.value); });
    });
  }; }
$("cvEssai").onclick = () => { const e = $("cvEssaiTxt"); e.style.display = ""; e.textContent = jvEssai(); };
if (!CFG.jvCurs84) { CFG.jvCurseurs = Object.assign({}, JV_CURS_DEF); CFG.jvCurs84 = true; saveCfg(); }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { const c = jvCurseurs(); t += "\n" + ["", "LOT 84 · L'HUMOUR (v148 : humour de machine)", `impertinence ${c.impertinence} (curseur unique) · calme ${jvCalme() ? "oui" : "non"} · retours ${jvHumour().length}${typeof jhRapport === "function" ? " · " + jhRapport() : ""}`].join("\n"); } catch (e) {}
    return t;
  }; }

/* ===== lot 85 : une pique à chaque interaction, des registres modernes, Jarvis en socle ===== */
const JV_BANQUE = {"note": ["Ajouté. J'admire votre confiance en vous.", "Noté. Je garde espoir, il en faut bien un.", "C'est noté. Vous le ferez, évidemment. Un jour.", "Inscrit. Sans moi, je n'ose imaginer.", "Noté, monsieur. Quel optimisme."], "appel": ["Appel noté. Je vous le rappellerai, plusieurs fois sans doute.", "C'est inscrit. Je prépare vos excuses pour le retard.", "Noté. Vous trouverez bien une raison d'attendre."], "achat": ["Ajouté. Vous en oublierez un, par tradition.", "Noté. La liste restera à la maison, je suppose.", "C'est sur la liste. Quelle organisation soudaine."], "rdv": ["Rendez-vous noté. J'avais préparé les excuses, par précaution.", "C'est inscrit. Il ne vous reste qu'à arriver.", "Noté. À l'heure, monsieur ? Soyons fous."], "mail": ["Mail prêt. Il ne reste que le plus dur : l'envoyer.", "Rédigé. Vous n'aurez rien à faire, votre spécialité.", "C'est écrit. Je n'ai pas osé attendre que vous commenciez."], "memo": ["Gardé. L'un de nous deux s'en souviendra.", "Noté. Votre mémoire vous remercie de ne plus la solliciter.", "Conservé, monsieur. On ne sait jamais, surtout avec vous."], "depense": ["Noté. Votre comptabilité vous découvrira avec émotion.", "Enregistré. Le ticket est déjà perdu, je présume.", "C'est compté. Quel courage, regarder ses dépenses."], "plusieurs": ["Une idée simple aurait suffi. Je me doutais que non.", "Tout est noté. Vous aviez peur de vous ennuyer.", "Que de projets. J'admire votre confiance en vous."], "fait": ["Terminé, et sans moi. Dois-je m'inquiéter ?", "C'est fait. Je n'y étais pas préparé.", "Terminé. Prenez le temps de vous en remettre.", "Fait, monsieur. Un grand garçon.", "La journée avance, monsieur. Je n'osais plus l'espérer."], "report": ["Reporté. Je commençais à m'inquiéter de vous voir à jour.", "Déplacé. Demain sera sûrement très différent.", "C'est repoussé. Quelle constance, monsieur."], "report3": ["Troisième report, monsieur. Je commence à admirer.", "Encore reporté. Même pour vous, c'est du travail."], "retard": ["Vous êtes en retard. J'avais préparé les excuses hier."], "annule": ["Supprimé. Vous seul aux commandes. Mazel tov.", "Annulé. Une décision, et toute seule."], "reveil": ["Réveil posé. Je vous souhaite sincèrement bonne chance.", "C'est programmé. J'y crois pour deux."], "minuteur": ["Minuteur lancé. Tâchez de vous en souvenir.", "Je compte. L'un de nous doit s'en charger."], "rentre": ["Bon retour. Vous avez retrouvé la maison seul, bravo."], "pars": ["Bonne route. Clés, téléphone, dignité : vérifiez."], "notif": ["C'est l'heure, monsieur. Je préfère le dire deux fois.", "Petit rappel. Vous aviez oublié, ne le niez pas.", "C'est maintenant. Pas tout à l'heure, monsieur."], "reponse": ["C'est toujours un plaisir de vous regarder travailler.", "À votre service. Vous n'iriez pas loin autrement.", "Voilà. Vous pourrez dire que vous le saviez.", "Je vous en prie. C'est devenu une vocation."], "cable": ["La connexion est rétablie. Je vous déconseille toutefois de toucher à nouveau à ce câble."], "maj": ["Mise à jour effectuée. Le problème a disparu, ou du moins s'est déplacé ailleurs."], "reglage": ["Ce réglage fonctionne, même s'il contredit assez nettement la notice."], "test": ["Le test est concluant. À ceci près que le comportement du système reste inexpliqué."], "dossier": ["Le dossier est prêt. Il ne manque plus que le miracle qui fera respecter les délais."], "intervention": ["L'intervention est calée. Les imprévus habituels ont été intégrés à titre préventif."], "visite": ["La visite sur site est confirmée. Pensez à prendre de quoi noter, et de quoi garder votre calme."], "valide": ["Tous les points techniques sont validés. Il ne reste plus que l'aspect humain, qui est plus aléatoire."], "reunion": ["Cette réunion pourrait être un simple e-mail. Comme souvent, personne n'a choisi cette option."], "reponsemail": ["J'ai préparé une réponse sobre et polie. Elle masque assez bien votre agacement."], "appelfini": ["L'appel est terminé. Votre patience a tenu un peu plus longtemps que prévu."], "soir": ["La journée est bouclée. Vous pouvez désormais passer à la fatigue de soirée.", "Vous avez passé la journée à résoudre des problèmes que personne n'avait anticipés. C'est du moins ce que j'ai noté.", "Il est {h}. Le sujet peut attendre demain, même si vous n'en êtes pas convaincu."]};
function jvJarvis(l){ return /monsieur/i.test(l) || !/[^.]\.$/.test(l) || Math.random() >= 0.25 ? l : l.slice(0, -1) + ", monsieur."; }
function jvCatNote(i){
  if (isList(i) || i.cat === "courses" || /^(acheter|commander|prendre)\b/i.test(i.title || "")) return "achat";
  if (isMemo(i)) return i.rb === "depense" ? "depense" : "memo";
  if (i.cat === "rdv") return "rdv";
  if (i.mail || i.cat === "mail" || i.cat === "message") return "mail";
  if (i.cat === "appel" || /^(appeler|rappeler)\b/i.test(i.title || "")) return "appel";
  return "note";
}
function jvPiqueNote(added, U, text){
  const non = r => { jvPiqueNote.pq = r; return ""; };
  try {
    if (jvCalme()) return non("calme demandé");
    if (JV_GRAVE.test(cvNorm(text || ""))) return non("sujet grave dans la dictée");
    const ok = i => +i.u !== 3 && !jvSensible(i.title + " " + (i.note || ""));
    const L = (added || []).filter(ok);
    let l = "";
    if ((added || []).length) { if (!L.length) return non("élément sensible ou urgent"); l = jvPique(L.length > 2 ? "plusieurs" : jvCatNote(L[0])); }
    else { const f = ((U && U.done) || []).filter(i => !jvSensible(i.title)); if (!f.length) return non(U && U.done.length ? "élément sensible" : "rien de noté ni de coché"); l = jvPique("fait", f[0]); }
    jvPiqueNote.pq = l ? "" : "tirage ou réglage"; return l;
  } catch (e) { return non("erreur"); }
}
/* notifications : la pique est choisie d'après le rappel lui-même, elle ne change pas à chaque synchronisation */
function jvPiqueNotifs(list){
  try {
    const p = jvPalier(jvCurseurs().impertinence); if (!p || jvCalme()) return list;
    const urg = new Set(["pro", "perso"].flatMap(sp => (spaceState(sp).items || []).filter(i => +i.u === 3).map(i => i.id)));
    return list.map(n => {
      const tag = String(n.tag || ""), id = tag.split("-")[0];
      if (/^(colis|focus|rit)/.test(tag) || urg.has(id) || jvSensible(n.title + " " + (n.body || "")) || /waze/i.test(n.url || "")) return n;
      let h = 0; for (const c of tag + String(n.at).slice(0, 10)) h = (h * 31 + c.charCodeAt(0)) >>> 0;
      if ((h % 100) >= (p === 100 ? 100 : p === 75 ? 85 : p === 50 ? 50 : 15)) return n;
      return Object.assign({}, n, { body: (n.body === "c'est l'heure" ? "" : n.body + " · ") + JV_BANQUE.notif[h % JV_BANQUE.notif.length] });
    });
  } catch (e) { return list; }
}
/* lot 87, resserré en v150 : seuls les conseils et les coups de mou montent chez Sonnet ; agenda, tâches et infos pratiques restent au petit modèle */
{ const f = jvAiguillage; jvAiguillage = async function(text, opt){
    const R = await f.apply(this, arguments);
    try { if (R && R.ag !== "majordome" && !jvCalme() && jvCurseurs().impertinence >= 50 && (typeof jvMunitions !== "function" || jvMunitions().length > 0) && jvTriLocal(text).sig.some(x => x === "conseil" || x === "émotion")) {
      JV_ROUTE = jvAgent("majordome", "question", R.tri); JV_ROUTE_DER = { ag: "majordome", at: Date.now() }; return JV_ROUTE; } } catch (e) {}
    return R;
  }; }
$("jvVer").textContent = window.NESTOR_BUILD;

/* ===== lot 88 : c'est fait, les lieux, rien d'inventé, ses dernières réponses ===== */
const jvPlat = t => cvNorm(String(t || "")).replace(/[’`]/g, "'");
const JV_PASSE = /\b(?:je viens (?:d'|de )|je suis (?:alle|allee|passe|passee) |j'ai (?:deja |bien )?(?:ete )?(?:recupere|retire|fait|appele|rappele|envoye|commande|achete|depose|cherche|pris|termine|regle|fini))/;
const jvClauses = t => jvPlat(t).split(/[.;!?]+|,| mais | puis | ensuite | il faut | il faudra | je dois | je vais | rappelle[- ]moi | pense a /).map(x => x.trim()).filter(Boolean);
const jvRacines = t => jvPlat(t).replace(/[^a-z0-9]+/g, " ").split(" ").filter(w => w.length > 3 && !/^(?:pour|avec|dans|chez|faire|aller|cette|leurs?)$/.test(w)).map(w => w.slice(0, 5));
/* un « nouvel » élément qui raconte en fait ce qu'il vient de faire : son verbe et un autre mot sont dans la phrase au passé */
function jvDejaFait(titre, text){
  const T = jvRacines(titre); if (!T.length) return false;
  return jvClauses(text).some(c => { if (!JV_PASSE.test(c)) return false; const C = jvRacines(c), v = T[0].slice(0, 4); return C.some(x => x.startsWith(v)) && (T.length < 2 || T.slice(1).some(x => C.includes(x))); });
}
function jvMeme(a, b){ const A = jvRacines(a), B = jvRacines(b); if (!A.length || !B.length) return false; const n = A.filter(x => B.includes(x)).length; return A[0].slice(0, 4) === B[0].slice(0, 4) && n >= Math.min(2, A.length, B.length); }
function jvColisCoche(L){
  if (!L.length) return;
  colisDone(L, true);
  setTimeout(() => toast(L.length > 1 ? `${IC.colis} ${L.length} colis retirés ✓` : `${IC.colis} ${colisName(L[0])} retiré ✓`, "annuler", () => colisDone(L, false), 8000), 3200);
}
/* la commande locale entend aussi « retirer » au passé, et laisse passer quand aucun colis n'est suivi */
const JV_COLIS_PASSE = /\b(?:je viens (?:d'aller |de |d')|je suis (?:alle|allee|passe|passee) (?:aller )?)(?:retirer|recuperer|chercher|prendre)\b[^.]{0,25}\bcolis\b|\bj'ai (?:bien |deja )?(?:ete )?(?:retire|recupere|cherche|pris)r?\b[^.]{0,25}\bcolis\b/;
function jvColisPasse(text){
  const n = jvPlat(text); if (n.split(/\s+/).length > 14 || !JV_COLIS_PASSE.test(n) || /\b(?:mais|aussi|il faut|demain)\b/.test(n)) return "";
  const d = colisOpen(), t = S.items.filter(i => !i.done && !isMemo(i) && /\b(?:retirer|recuperer|chercher)\b.*\bcolis\b/.test(jvPlat(i.title)));
  const nomme = d.filter(c => [c.shop, c.carrier, c.place].some(x => x && jvPlat(x).split(" ")[0].length > 2 && n.includes(jvPlat(x).split(" ")[0])));
  const L = /\b(?:les|mes|tous)\b[^.]{0,15}\bcolis\b/.test(n) ? d : nomme.length ? nomme : d.length === 1 ? d : [];
  if (!L.length && !t.length) return "";
  const U = applyUpdates(t.map(i => ({ id: i.id, done: true }))); save(); try { render(); } catch (e) {}
  if (L.length) colisDone(L, true);
  toast(`${IC.colis} retiré ✓`, "annuler", () => { U.undo.slice().reverse().forEach(f => f()); if (L.length) colisDone(L, false); save(); render(); }, 8000);
  const q = jvPiqueNote([], { done: U.done.length ? U.done : [{ title: "colis" }] }, text);
  return "C'est coché, monsieur." + (q ? " " + q : "");
}
{ const f = colisIntent; colisIntent = function(text){
    const r = jvColisPasse(text);
    if (r) { idle(); flashOk(); if (shouldSpeak()) speak(r); return true; }
    if (!colisOpen().length && /\b(?:recupere|retire|pris|recup)\b/.test(jvPlat(text))) return false;
    return f.apply(this, arguments);
  }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const r = !(JV.busy) ? jvColisPasse(String(text || "")) : "";
    if (!r) return f.apply(this, arguments);
    JV.view.push({ r: "u", t: String(text).trim() }, { r: "a", t: r, usd: 0 }); JV.msgs.push({ role: "user", content: String(text).trim() }, { role: "assistant", content: r }); JV.at = Date.now();
    try { cvPaint(); } catch (e) {}
    if (opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(r)); } catch (e) {} }
    return true;
  }; }

/* les lieux : une case dans la note et la correction, retenus tout de suite avec « annuler » */
const jvTxt = (x, n) => String(x || "").trim().slice(0, n || 80);
const jvPlace = o => [jvTxt(o && o.lieu), jvTxt(o && (o.adresse || o.ville), 120)].filter((x, i, L) => x && !L.slice(0, i).some(y => jvPlat(y).includes(jvPlat(x)))).join(", ");
async function jvLieuRetient(o, sp){
  const nom = jvTxt(o && (o.lieu || o.nom)), ou = jvTxt(o && (o.adresse || o.ville), 120);
  if (!nom || !ou || !MEM.key || /^(?:maison|chez moi|arret|travail)$/.test(jvPlat(nom))) return false;
  const anciens = jvLieux().filter(l => busKey(l.g.nom) === busKey(nom));
  if (anciens.some(l => l.g.type === "maison" || l.g.type === "arret" || busKey(l.g.label).includes(busKey(ou)))) return false;
  const ville = jvTxt(o.ville), dansVille = g => g && (!ville || busKey(g.city + " " + g.label).includes(busKey(ville)));
  let g = null; try { g = await jvGeocode(o.adresse ? jvTxt(o.adresse, 120) + (ville ? " " + ville : "") : nom + " " + ou); } catch (e) {}
  if (!dansVille(g) || (g && g.score < 0.4)) { g = null; try { const v = await jvGeocode(ville || ou); if (dansVille(v)) g = v; } catch (e) {} }
  if (!g) return false;
  const type = anciens.length ? anciens[0].g.type : "autre", label = `${nom}, ${ou}`;
  const garde = anciens.map(l => Object.assign({}, l));
  if (anciens.length) await memForget(anciens.map(l => l.id));
  const avant = new Set(MEM.items.keys());
  await memRememberMany([{ t: `Lieu habituel (${JV_TYPES[type] || "lieu"}) : ${label}`, d: CFG.jvPro && (sp || SPACE) === "pro" ? "pro" : "perso", pin: false, g: { nom, type, lat: g.lat, lon: g.lon, label, alias: garde.length ? garde[0].g.alias || [] : [] } }], "lieu");
  const neufs = [...MEM.items.keys()].filter(k => !avant.has(k));
  try { jvGeoSync(); jvSortieRescan(); } catch (e) {}
  setTimeout(() => toast(`lieu retenu : ${label}`, "annuler", async () => { await memForget(neufs); if (garde.length) await memRememberMany(garde.map(l => ({ t: l.t, d: l.d, pin: l.p, g: l.g })), "lieu"); try { jvGeoSync(); } catch (e) {} }, 9000), 5200);
  return true;
}
function jvPlacePose(it, place){
  if (!it || !place || it.place === place) return;
  try { if (it.jvBus) jvSortieRetire(it); } catch (e) {}
  it.place = place; delete it.geo;
}
{ const f = aiNorm; aiNorm = function(obj){
    const r = f.apply(this, arguments);
    try { const src = ((obj && obj.items) || []).filter(i => i && i.title); r.items.forEach((it, k) => { const o = src.find(x => x.title === it.title) || src[k], p = o && (o.lieu || o.ville || o.adresse) ? jvPlace(o) : ""; if (p) it.place = p; }); } catch (e) {}
    return r;
  }; }
{ const f = applyUpdates; applyUpdates = function(ups){
    const r = f.apply(this, arguments);
    try { for (const u of ups || []) { const p = u && (u.lieu || u.ville || u.adresse) && !u.delete ? jvPlace(u) : "", it = p && S.items.find(i => i.id === u.id); if (it) { jvPlacePose(it, p); calSync(it); r.undo.push(() => {}); } } } catch (e) {}
    return r;
  }; }
{ const f = jvNoterTool; jvNoterTool = function(){
    const t = f.apply(this, arguments), P = t.input_schema.properties;
    const L = { lieu: { type: "string", description: "Nom du lieu, de l'entreprise ou du client où ça se passe, tel qu'il le dit." }, ville: { type: "string", description: "La ville, seulement s'il la dit ou si elle est déjà connue. Jamais devinée." }, adresse: { type: "string", description: "L'adresse, seulement s'il la dit." } };
    Object.assign(P.items.items.properties, L); Object.assign(P.updates.items.properties, L);
    P.lieux = { type: "array", description: "Quand il dit ou corrige où se trouve un lieu (« c'est à telle ville ») : le téléphone le retient pour la suite.", items: { type: "object", properties: L, required: ["lieu"] } };
    P.colis_retires = { type: "array", items: { type: "string" }, description: "Les id (colis=…) des colis qu'il dit avoir retirés." };
    return t;
  }; }
{ const f = jvNoterApply; jvNoterApply = function(x, text, src, dejaDit){
    const y = Object.assign({}, x), rates = [];
    let colis = [];
    try {
      colis = colisOpen().filter(c => (Array.isArray(y.colis_retires) ? y.colis_retires : []).includes(String(c.id)));
      const ups = (Array.isArray(y.updates) ? y.updates : []).slice(), pris = new Set(ups.map(u => u && u.id));
      y.items = (Array.isArray(y.items) ? y.items : []).filter(i => {
        if (!i || !i.title || i.due && i.due > today() || !jvDejaFait(i.title, text)) return true;
        const o = S.items.find(o => !o.done && !isMemo(o) && !pris.has(o.id) && jvMeme(o.title, i.title));
        if (o) { ups.push({ id: o.id, done: true }); pris.add(o.id); return false; }
        if (/\bcolis\b/.test(jvPlat(i.title))) { const d = colisOpen(); if (d.length === 1 || /\b(?:les|mes) colis\b/.test(jvPlat(text))) { colis = d; return false; } }
        if (colis.length && /\bcolis\b/.test(jvPlat(i.title))) return false;
        rates.push(i.title); return false;
      });
      y.updates = ups;
    } catch (e) {}
    const dits = f.call(this, y, text, src, dejaDit);
    try {
      jvColisCoche(colis); colis.forEach(c => dits.push("colis retiré : " + colisName(c)));
      if (rates.length) { const m = `Vous me dites que c'est fait, monsieur, mais je ne trouve rien de tel dans votre liste : je n'ai rien ajouté (« ${rates[0]} »).`; JV.view.push({ r: "a", t: m, loc: 1 }); setTimeout(() => toast("déjà fait : rien ajouté", "", null, 6000), 600); dits.push("rien ajouté : " + rates.join(", ")); try { cvPaint(); } catch (e) {} }
      const L = [].concat(x.lieux || [], x.items || [], x.updates || []).filter(o => o && (o.lieu || o.nom) && (o.ville || o.adresse));
      const vus = new Set();
      L.reduce((q, o) => { const k = busKey(o.lieu || ""); if (!k || vus.has(k)) return q; vus.add(k); return q.then(() => jvLieuRetient(o)); }, Promise.resolve()).catch(() => {});
      for (const l of x.lieux || []) { const p = jvPlace(l), k = busKey(l.lieu || ""); if (!p || k.length < 3 || !(l.ville || l.adresse)) continue; for (const it of S.items) if (!it.done && busKey(it.title + " " + (it.place || "")).includes(k)) jvPlacePose(it, p); dits.push("lieu : " + p); }
      if ((x.lieux || []).length) { save(); render(); }
    } catch (e) {}
    return dits;
  }; }
{ const f = cvContexte; cvContexte = async function(){
    let t = await f.apply(this, arguments);
    try { const d = colisOpen(); if (d.length) t += "\nId des colis qui l'attendent (pour noter.colis_retires) :\n" + d.slice(0, 6).map(c => `- colis=${c.id} : ${colisName(c)}${c.place ? " · " + c.place : ""}`).join("\n"); } catch (e) {}
    try { const L = jvLieux().filter(l => l.g.type !== "maison" && (CFG.jvPro || l.d !== "pro")).slice(-30); if (L.length) t += "\nLieux connus (les seules adresses sûres) :\n" + L.map(l => `- ${l.g.nom} : ${l.g.label}`).join("\n"); } catch (e) {}
    return t;
  }; }
const JV_REGLES88 = `

Ce qui est fait, les lieux, la vérité
- Il raconte au passé ce qu'il vient de faire (« je viens de… », « je viens d'aller… », « je suis allé… », « j'ai récupéré… ») : c'est FAIT. Coche l'élément de sa liste (noter, updates, done true) ou ses colis (noter, colis_retires). Ne crée jamais une tâche pour ça. Si rien ne correspond ou si tu hésites, demande en une phrase.
- Un lieu nommé : mets-le dans noter (lieu, et ville ou adresse s'il les dit). S'il précise ou corrige où c'est, appelle noter avec lieux : le téléphone le retient seul, sans proposer_lieu.
- N'affirme jamais une ville, une adresse, une distance, un temps de route qui ne soit ni dans le contexte, ni dit par lui, ni renvoyé par un outil. Lieu inconnu : demande la ville. Ne dis « en retard » que si l'heure prévue est réellement dépassée à l'heure donnée dans le contexte.`;
{ const f = jvSysUnique; jvSysUnique = function(){ const t = f.apply(this, arguments); return t ? t + JV_REGLES88 : t; }; }

/* ses dernières réponses, gardées dans le téléphone, avec la raison quand il n'y a pas de vanne */
function jvDerniere(q, r, pq){
  try { const s = jvSensible(q + " " + r), L = LS.get("jv_dernieres", []) || []; L.push({ at: Date.now(), q: s ? "(sujet sensible)" : String(q).slice(0, 160), r: s ? "(sujet sensible)" : String(r).slice(0, 260), pq: pq || "", v: TEMPO_BUILD }); LS.set("jv_dernieres", L.slice(-15)); } catch (e) {}
}
{ const f = captureFin; captureFin = function(text, src, kind, ctx, parsed, U, viaAI, fond, o){
    jvPiqueNote.pq = null; const av = (jvPique.der || {}).at;
    const r = f.apply(this, arguments);
    try { if (!kind && (src === "voix" || src === "texte")) { const d = jvPique.der, neuve = d && d.at !== av; jvDerniere(text, neuve ? d.r : "(confirmation sans vanne)", o && o.dejaDit ? "Claude avait déjà répondu" : neuve ? "" : jvPiqueNote.pq || "inconnue"); } } catch (e) {}
    return r;
  }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const n = JV.view.length, r = await f.apply(this, arguments);
    try { const a = JV.view.slice(n).filter(v => v.r === "a" && v.t && !v.note).pop(); if (a) jvDerniere(String(text || ""), a.t, ""); } catch (e) {}
    return r;
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { const L = (LS.get("jv_dernieres", []) || []).slice(-15), ext = CFG.jvRapportExtraits === true; t += "\n" + ["", "LOT 88 · DERNIÈRES RÉPONSES" + (ext ? "" : " (extraits désactivés)")].concat(L.map(e => `  ${jvDt34(e.at)} · v${e.v}${e.pq ? " · sans vanne : " + e.pq : ""}` + (ext ? `\n      lui : « ${e.q} »\n      Nestor : « ${e.r} »` : ""))).join("\n"); } catch (e) {}
    return t;
  }; }

/* ===== lot 89 : à 100 %, une pique à chaque échange, écrite sur le moment ; mode test sans garde-fous ===== */
if (CFG.jvTestFin === undefined) { CFG.jvTestFin = ymd(addDays(3)); saveCfg(); }
const jvSansGarde = () => !!CFG.jvTestFin && today() <= CFG.jvTestFin;
const jvNiveauPique = () => { const c = jvCurseurs(); return jvCalme() || CFG.jvDiscretHumour ? 0 : c.impertinence; };   // v148 : un seul curseur
const jvConstante = () => jvNiveauPique() >= 50;   // lot 94 : dès 50
/* est-ce le tour d'une pique ? toujours à 100, quatre fois sur cinq à 75, une sur deux à 50 */
/* v148 : plus de quota (« une sur deux ») ; une chance réglée par le curseur, et jvPique ne dit rien sans munition */
function jvTourPique(){ const n = jvNiveauPique(); if (n <= 0) return false; return Math.random() < (typeof jhChance === "function" ? jhChance(n) : 0.3); }
/* ce qui reste intouchable même en test */
const JV_DUR = /\b(?:deuil|mort|morte|morts|obseques|enterrements?|deces|decede\w*|accidents?|hopital|hospitalis\w*|cancer|suicid\w*|detresse|je pleure|je craque|je n'en peux plus)\b/;
function jvPourquoiPas(q, r){
  const t = cvNorm(q + " " + r).replace(/[’`]/g, "'"), d = t.match(JV_DUR); if (d) return "sujet grave (" + d[0] + ")";
  if (jvSansGarde()) return "";
  const g = t.match(JV_GRAVE) || t.match(JV_SENSIBLE); if (g) return "sujet sensible (" + g[0] + ")";
  return jvSensible(q + " " + r) ? "sujet sensible (prénom d'un proche)" : "";
}

let JV_EX = false;
{ const f = captureFin; captureFin = function(text, src, kind, ctx, parsed, U, viaAI, fond, o){
    if (JV_EX && !kind) o = Object.assign({}, o, { dejaDit: true });   // la parole et la pique viennent à la fin de l'échange
    return f.call(this, text, src, kind, ctx, parsed, U, viaAI, fond, o);
  }; }
{ const f = cvSend; cvSend = async function(text, opt){
    const actif = jvConstante() && !!CFG.key && !(typeof jvFcOn === "function" && jvFcOn()) && !JV.busy;
    if (!actif) return f.apply(this, arguments);
    const n = JV.view.length; let ok;
    JV_EX = true; try { ok = await f.apply(this, arguments); } finally { JV_EX = false; }
    try {
      const neufs = JV.view.slice(n), A = neufs.filter(v => v.r === "a" && v.t);
      if (ok === false || neufs.some(v => v.r === "e") || (!A.length && !neufs.some(v => v.r === "p"))) return ok;
      if (A.length && A.every(v => v.usd === 0 && !v.note)) return ok;   // commande comprise sur le téléphone : elle a déjà sa réplique
      const q = String(text || ""), rep = A.map(v => v.t).join(" ") || neufs.map(v => v.t || "").join(" "), note = !A.some(v => !v.note);
      const parle = t => { if (opt && opt.voix) { try { jvVoixPhrase(t); } catch (e) {} } };
      const non = jvPourquoiPas(q, rep);
      if (non) { if (note) parle("C'est noté."); jvDerniere(q, "(pas de vanne)", non); return ok; }
      if (!note) return ok;   // lot 93 : une seule voix, l'ironie est dans la réponse
      if (!jvTourPique()) { parle("C'est noté."); jvDerniere(q, "(pas de vanne)", "pas son tour"); return ok; }
      let l = jvPique(jvCatSecours(q, note), null, true); const d = "réserve";
      if (!l) { jvDerniere(q, "(pas de vanne)", "réserve vide"); return ok; }
      l = l.replace("{h}", nowHM().replace(":", " h "));
      LS.set("jv_piques", [l].concat((LS.get("jv_piques", []) || []).filter(x => x !== l)).slice(0, 120));
      jvPique.der = { r: l, at: Date.now() };
      JV.view.push({ r: "a", t: l, usd: 0, vanne: 1 });
      const m = JV.msgs[JV.msgs.length - 1]; if (m && m.role === "assistant" && typeof m.content === "string") m.content += "\n" + l;
      if (opt && typeof opt.phrase === "function") { try { opt.phrase(l); } catch (e) {} }
      if (note) parle("C'est noté."); parle(l);
      if (!(opt && opt.phrase)) setTimeout(() => { if (!document.querySelector("#conv.show")) toast(l, "", null, 7000); }, 2600);
      try { cvPaint(); cvSave(); } catch (e) {}
      jvDerniere(q, l, "écrite par la réserve");
    } catch (e) {}
    return ok;
  }; }
/* le mode test se voit et se coupe dans les réglages */
{ const f = paintCurseurs; paintCurseurs = function(){
    f.apply(this, arguments);
    const box = $("cvCurs"); if (!box) return;
    let l = document.getElementById("cvSansGarde");
    if (!l) { l = document.createElement("label"); l.id = "cvSansGarde"; l.className = "sub"; l.style.cssText = "display:flex;gap:10px;align-items:center;margin-top:10px"; box.after(l); }
    l.innerHTML = `<input type="checkbox" style="width:auto"${jvSansGarde() ? " checked" : ""}> sans garde-fous, pour tester (3 jours)`;
    l.querySelector("input").onchange = e => { CFG.jvTestFin = e.target.checked ? ymd(addDays(3)) : ""; saveCfg(); paintCurseurs(); };
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    try { t += `\nLOT 89 · constante ${jvConstante() ? "oui" : "non"} · sans garde-fous ${jvSansGarde() ? "jusqu'au " + CFG.jvTestFin : "non"} · vannes ce mois ${cvMoney((cvMonth().par || {}).vanne || 0)}`; } catch (e) {}
    return t;
  }; }

/* ===== lot 90 : la pique le vise lui ; un dîner n'existe qu'une fois ===== */
{ const f = jvSysUnique; jvSysUnique = function(){
    let t = f.apply(this, arguments); if (!t) return t;
    t += `

Un rendez-vous n'existe qu'une fois
- Avant de noter un rendez-vous ou un repas, regarde sa liste : même jour avec la même personne, la même heure ou le même repas, c'est le même ; complète-le (noter, updates) au lieu d'en créer un autre.
- « La réservation est faite » ou « j'ai confirmé » ne veut pas dire que le dîner a eu lieu : ne le coche pas.
- Introuvable dans la liste ouverte ne veut pas dire jamais noté : il est peut-être coché. N'affirme jamais qu'une chose n'a pas été enregistrée.`;
    if (jvConstante()) t += jvSysJarvis();
    return t;
  }; }
const JV_PAS_RDV = /^(?:donner|confirmer|appeler|rappeler|repondre|envoyer|demander|chercher|acheter|prevenir|preparer|reserver|prendre|commander)\b/;
const jvRepas = t => /\b(?:diner|resto|restaurant|souper)\b/.test(t) ? "soir" : /\b(?:dejeuner|dej)\b/.test(t) ? "midi" : "";
const jvQui = i => ((String(i.title || "").match(/\bavec ([\p{Lu}][\p{L}-]{2,})/u) || [])[1] || "").toLowerCase();
/* deux entrées qui désignent le même rendez-vous, même sans mots communs */
function jvMemeRdv(a, b){
  if (!a.due || a.due !== b.due) return false;
  const x = jvPlat(a.title), y = jvPlat(b.title); if (JV_PAS_RDV.test(x) || JV_PAS_RDV.test(y)) return false;
  if (a.time && b.time && a.time !== b.time) return false;
  if (/\bmaison\b/.test(x) !== /\bmaison\b/.test(y)) return false;
  const p = jvQui(a), q = jvQui(b); if (p && q && p !== q) return false;
  const r = jvRepas(x), s = jvRepas(y);
  if (r && r === s) return true;
  return !!(a.time && b.time && p && p === q);
}
function jvComplete(o, n){
  if (!o.time && n.time) o.time = n.time;
  if (n.place && !o.place) o.place = n.place;
  const t = jvPlat(o.title + " " + (o.note || "")), plus = [n.title, n.note].filter(z => z && !t.includes(jvPlat(z)));
  if (plus.length) o.note = [o.note].concat(plus).filter(Boolean).join(" · ").slice(0, 600);
}
{ const f = jvNoterApply; jvNoterApply = function(x, text, src, dejaDit){
    const y = Object.assign({}, x), complets = [];
    try {
      const T = jvPlat(text), resa = /\b(?:reserv\w*|confirm\w*)\b/.test(T);
      y.updates = (Array.isArray(y.updates) ? y.updates : []).map(u => {
        const it = u && S.items.find(i => i.id === u.id); if (!it) return u;
        if (u.done === true && resa && (it.cat === "rdv" || jvRepas(jvPlat(it.title))) && it.due && (it.due > today() || (it.due === today() && (!it.time || it.time > nowHM())))) { const v = Object.assign({}, u); delete v.done; return v; }
        if (u.done === false && it.done) unDone(it);
        return u;
      });
      y.items = (Array.isArray(y.items) ? y.items : []).filter(n => {
        if (!n || !n.title || !n.due) return true;
        const o = S.items.find(o => !o.done && !isMemo(o) && jvMemeRdv(o, n)); if (!o) return true;
        const avant = JSON.parse(JSON.stringify(o)); jvComplete(o, Object.assign({}, n, { place: jvPlace(n) })); calSync(o); complets.push([o, avant]); return false;
      });
    } catch (e) {}
    const dits = f.call(this, y, text, src, dejaDit);
    if (complets.length) { save(); try { render(); } catch (e) {} complets.forEach(([o]) => dits.push("déjà noté, complété : " + o.title));
      setTimeout(() => toast(`déjà noté : « ${complets[0][0].title} » complété`, "annuler", () => { complets.forEach(([o, a]) => { Object.keys(o).forEach(k => delete o[k]); Object.assign(o, a); calSync(o); }); save(); render(); }, 9000), 700); }
    return dits;
  }; }
/* ce que le lecteur de messages voudrait créer en double complète l'existant */
{ const f = lecCreeFaire; lecCreeFaire = function(c, fa, sp){
    try {
      const n = { title: String((fa && fa.titre) || ""), due: fa && fa.date, time: fa && fa.heure, place: (fa && fa.lieu) || "" };
      const st = spaceState(sp), o = (st.items || []).find(o => !o.done && jvMemeRdv(o, n));
      if (o) { jvComplete(o, n); putSpace(sp, st); LEC.change = true; return o; }
    } catch (e) {}
    return f.apply(this, arguments);
  }; }
/* introuvable : on montre ce qui y ressemble, y compris le fait */
{ const f = toolModifierTache; toolModifierTache = async function(x){
    const r = await f.apply(this, arguments);
    try {
      if (r && r.erreur === "introuvable") {
        const mots = busKey((x && x.recherche) || "").split(" ").filter(w => w.length > 3), L = [];
        for (const sp of ["perso", "pro"]) for (const i of spaceState(sp).items || []) { const k = busKey([i.title, i.note, i.place].join(" ")), n = mots.filter(w => k.includes(w)).length; if (n && n >= Math.ceil(mots.length / 2)) L.push(`id=${i.id} · ${jvQuandT(i)} · ${sp} · ${i.title}${i.done ? " (coché fait)" : ""}`); }
        return { erreur: "pas trouvé tel quel", approchants: L.slice(-8), conseil: "propose ces entrées ; une cochée se rouvre avec noter updates done false. N'affirme jamais qu'elle n'a pas été enregistrée." };
      }
    } catch (e) {}
    return r;
  }; }
JV_LOCAL.modifier_tache = (f => async x => { const r = await f(x); return r && r.erreur === "introuvable" ? toolModifierTache(x) : r; })(JV_LOCAL.modifier_tache);
/* quand il corrige un rendez-vous, c'est le grand modèle qui répond */
const JV_REPREND = /\b(?:doublons?|deux entrees|la meme chose|tu n'as pas compris|vous n'avez pas compris)\b|(?=.*\b(?:non|pas|plutot|en fait|erreur|trompe\w*)\b)(?=.*\b(?:rendez-vous|rdv|diner|dejeuner|resto|restaurant|reservation|entree)\b)/;
{ const f = jvAiguillage; jvAiguillage = async function(text, opt){
    const R = await f.apply(this, arguments);
    try { if (R && R.ag !== "majordome" && JV_REPREND.test(jvPlat(text))) { JV_ROUTE = jvAgent("majordome", "correction", R.tri); JV_ROUTE_DER = { ag: "majordome", at: Date.now() }; return JV_ROUTE; } } catch (e) {}
    return R;
  }; }

/* ===== lot 91 : la pique a de la matière ; une phrase inachevée attend sa suite ===== */
function jvMatiere(){
  try {
    const h = nowHM(), O = S.items.filter(i => !i.done && !isMemo(i)), retard = O.filter(i => i.due && i.due < today()).sort((a, b) => a.due < b.due ? -1 : 1), jour = O.filter(i => i.due === today());
    let t = `${new Date().toLocaleDateString("fr-FR", { weekday: "long" })} ${h} ; ${jour.length} chose(s) encore ouvertes aujourd'hui ; ${retard.length} en retard`;
    const v = retard.find(i => !jvSensible(i.title) && !JV_DUR.test(cvNorm(i.title)) && !JV_SENSIBLE.test(cvNorm(i.title)));
    if (v) t += ` ; la plus ancienne : « ${String(v.title).slice(0, 80)} », prévue le ${v.due}`;
    return t;
  } catch (e) { return "rien de particulier"; }
}
const JV_INACHEVE = /(?:(?:^|\s)(?:un peu plus|et|mais|parce que|pour|avec|des|de|du|un|une|le|la|les|mon|ma|mes|que je|qui)\s*[.…]*|\.{3}|…)\s*$/i;
var JV_PHRASE = null;
{ const f = cvSend; cvSend = async function(text, opt){
    let t = String(text || "").trim();
    if (!(opt && opt.voix) || JV.busy) return f.apply(this, arguments);
    const avant = JV_PHRASE && Date.now() - JV_PHRASE.at < 60000 ? JV_PHRASE : null; JV_PHRASE = null;
    if (avant) t = avant.t.replace(/[.…\s]+$/, "") + " " + t;
    /* on n'attend qu'une fois : au second morceau, on répond quoi qu'il arrive */
    if (!avant && t.split(/\s+/).length >= 3 && JV_INACHEVE.test(t)) {
      JV_PHRASE = { t, at: Date.now() };
      const l = "La suite, monsieur ?";
      JV.view.push({ r: "u", t, usd: 0 }, { r: "a", t: l, usd: 0, note: 1 });
      if (typeof opt.phrase === "function") { try { opt.phrase(l); } catch (e) {} }
      try { jvVoixPhrase(l); } catch (e) {}
      try { cvPaint(); } catch (e) {}
      return true;
    }
    return f.call(this, t, opt);
  }; }

/* ===== lot 92 : une réponse nette, puis une seule pique ===== */
function jvCatSecours(q, note){
  const t = jvPlat(q);
  const R = [["appelfini", /\bappel\b.*\b(?:fini|termine)/], ["maj", /\bmise a jour\b/], ["cable", /\b(?:cable\w*|connexion)\b.*\b(?:retabli\w*|refait\w*|branche\w*|repare\w*)/], ["reglage", /\breglage\b/], ["test", /\btests?\b.*\b(?:concluant|bon|ok|passe)/], ["valide", /\bpoints? techniques?\b.*\bvalid/], ["dossier", /\bdossier\b.*\b(?:pret|fini|termine|boucle)/], ["reponsemail", /\b(?:prepare\w*|redige\w*)\b.*\breponse\b/], ["reunion", /\breunion\b/], ["visite", /\bvisite\b/], ["intervention", /\bintervention\b/], ["soir", /\b(?:journee (?:est )?(?:finie|terminee|bouclee)|bonne soiree|j'ai fini ma journee)\b/]];
  const x = R.find(r => r[1].test(t)); if (x) return x[0];
  return /\b(?:annul\w*|supprim\w*)/.test(t) ? "annule" : /\b(?:report\w*|decal\w*|repouss\w*)/.test(t) ? "report" : /\ben retard\b/.test(t) ? "retard" : /\breveil/.test(t) ? "reveil" : note ? "note" : "reponse";
}
const JV_ORDRE = /\b(?:annul\w*|supprim\w*|decal\w*|deplac\w*|report\w*|repouss\w*|rappell?e\w*|note[rz]?|ajout\w*|coch\w*|reveil\w*|minuteur|fusionn\w*|c'est fait)\b/;
const jvEstOrdre = q => { const t = jvPlat(q); return JV_ORDRE.test(t) && !/^(?:est-ce|quand|quel\w*|combien|comment|pourquoi|ou |qu)/.test(t) && !/\b(?:dire|dis-moi|explique)\b/.test(t); };
/* ce qui porte une information ; le reste d'une confirmation est du décor */
const JV_INFO = /\d|\b(?:note|ajoute|supprime|deplace|decale|reporte|repousse|coche|annule|complete|enregistre|programme|pose|fusionne)e?s?\b|\b(?:c'est fait|attention|conflit|chevauche|impossible|introuvable|pas trouve|pas pu|erreur|echec|reseau|deja note|deja prevu|en meme temps)\b/;
function jvNet(t, etat){
  const E = etat && typeof etat === "object" ? etat : { pique: 0 }, P = String(t || "").replace(/\s+/g, " ").match(/(?:[^.!?…]|[.!?…](?=\S))+(?:[.!?…]+(?:\s*»)?|$)/g) || [], out = [];
  for (let ph of P) {
    ph = ph.trim(); if (!ph) continue;
    const n = jvPlat(ph);
    if (/^je (?:vais )?(?:supprime|deplace|decale|note|ajoute|annule|reporte)\w*/.test(n) || /^(?:tres bien|entendu|bien)(?:,? monsieur)?[.!]$/.test(n)) continue;   // l'annonce avant l'action
    if (/\?$/.test(ph) || JV_INFO.test(n)) out.push(ph);
    else if (!E.pique) { E.pique = 1; out.push(ph); }
  }
  return out.join(" ");
}
{ const f = cvSend; cvSend = async function(text, opt){
    if (!(jvConstante() && !!CFG.key && !JV.busy && jvEstOrdre(text))) return f.apply(this, arguments);
    const n = JV.view.length, voix = jvVoixPhrase, V = { pique: 0 }; let dit = false, jete = "", porte = null;
    const filtre = dire => x => { if (!JV_EX) return dire(x); const y = jvNet(x, V); if (y) { dit = true; return dire(y); } if (!jete) { jete = x; porte = dire; } };
    jvVoixPhrase = filtre(voix);
    const o = opt && typeof opt.phrase === "function" ? Object.assign({}, opt, { phrase: filtre(opt.phrase) }) : opt;
    try { return await f.call(this, text, o); }
    finally {
      jvVoixPhrase = voix;
      if (!dit && jete) { try { porte(jete); } catch (e) {} }   // rien de net : mieux vaut sa phrase que le silence
      try {
        const E = { pique: 0 }, A = JV.view.slice(n).filter(v => v.r === "a" && v.t && !v.vanne && !v.note && v.usd !== 0);
        A.forEach(v => { v.t = jvNet(v.t, E) || v.t; });
        /* il a répondu sec à un ordre : la réserve tient la promesse d'une pique par échange */
        const q = String(text || ""), der = A[A.length - 1];
        if (der && !E.pique && !/\?\s*$/.test(der.t) && !jvPourquoiPas(q, der.t) && jvTourPique()) {
          const l = String(jvPique(jvCatSecours(q, false), null, true) || "").replace("{h}", nowHM().replace(":", " h "));
          if (l) { JV.view.push({ r: "a", t: l, usd: 0, vanne: 1 }); if (opt && typeof opt.phrase === "function") opt.phrase(l); if (opt && opt.voix) jvVoixPhrase(l); }
        }
        cvPaint(); cvSave();
      } catch (e) {}
    }
  }; }

/* « elle vous écrit beaucoup » : à l'écran, pour lui seul, une fois par jour ; au moindre doute, rien */
const JV_PRENOMS_F = new Set(("adeline agathe agnes alexandra alice alicia alison amandine amelie anais andrea angelique anne annie audrey aurelie aurore axelle barbara beatrice berengere brigitte capucine carine carole caroline catherine cecile celia celine chantal charlene charlotte chloe julie christine cindy claire clara clemence coralie corinne cynthia deborah delphine elea elena elisa elise elodie eloise emeline emilie emma estelle eva fanny fabienne fiona florence flavie francoise gaelle gwendoline helene ines ingrid isabelle jade jeanne jennifer jessica joanna johanna josephine julia julie juliette justine karine katia laetitia laura laure laurence lea leila lena lilou lina lisa lise lola lorene louise lucie lucile ludivine lydie magali manon margaux margot marie marina marine marion marlene mathilde maud melanie melissa mireille morgane muriel myriam nadege nadia nathalie nina noemie oceane ophelie pascale patricia pauline peggy rachel romane roxane sabine sabrina salome sandra sandrine sarah severine solene sonia sophie stephanie suzanne sylvie tatiana valerie vanessa veronique virginie yasmine zoe").split(" "));
const jvExclus = () => String(CFG.jvPasTaquin || "").split(/[,;\n]/).map(x => lecN(x)).filter(Boolean);
function jvTaquinable(c){
  if (!c || c.g || String(c.id).startsWith("gm_")) return false;
  const n = lecN(c.nom), p = n.split(" ")[0]; if (!JV_PRENOMS_F.has(p)) return false;
  if (jvExclus().some(x => n === x || (" " + n + " ").includes(" " + x + " "))) return false;
  return !jvSensible(c.nom);   // ses proches : jamais
}
function jvConvsDuJour(){ return tn("conversations"); }
async function jvElle(){
  if (!jvConstante() || !lecActif() || document.hidden || LS.get("jv_elle", "") === today()) return false;
  const deb = new Date(); deb.setHours(0, 0, 0, 0);
  const r = await jvConvsDuJour();
  for (const c of ((r && r.items) || [])) {
    if (!c.der || c.der.t < +deb || !jvTaquinable(c)) continue;
    const fil = await lecFil(c), m = ((fil && fil.m) || []).filter(x => x.t >= +deb);
    if (m.length <= 5 || !m.some(x => x.moi) || !m.some(x => !x.moi)) continue;
    LS.set("jv_elle", today());
    const prenom = String(c.nom).trim().split(/\s+/)[0];
    toast("Elle vous écrit beaucoup, monsieur. Je publie les bans ou j'attends ?", "pas " + prenom, () => { CFG.jvPasTaquin = [CFG.jvPasTaquin, c.nom].filter(Boolean).join(", "); saveCfg(); }, 12000);
    return true;
  }
  return false;
}
{ const f = lecTour; lecTour = async function(){ const r = await f.apply(this, arguments); try { await jvElle(); } catch (e) {} return r; }; }
{ const f = paintCurseurs; paintCurseurs = function(){
    f.apply(this, arguments);
    const box = $("cvCurs"); if (!box) return;
    let l = document.getElementById("cvPasTaquin");
    if (!l) { l = document.createElement("label"); l.id = "cvPasTaquin"; l.className = "sub"; l.style.cssText = "display:block;margin-top:10px"; box.after(l); }
    l.innerHTML = `jamais de taquinerie sur ces contacts (séparés par des virgules)<input type="text" style="width:100%;margin-top:6px">`;
    const i = l.querySelector("input"); i.value = CFG.jvPasTaquin || ""; i.onchange = () => { CFG.jvPasTaquin = i.value.trim(); saveCfg(); };
  }; }

/* ===== lot 93 : une seule voix, J.A.R.V.I.S. ===== */
const JV_QUOTIDIEN = ["Bonjour. Il est 7 h. Il pleut, le trafic est dense et votre réveil n'a visiblement pas suffi.", "J'ai pris la liberté de reporter votre première réunion. L'option « dormir un peu plus » semblait s'imposer.", "Votre café est prêt. Il ne compensera pas le manque de sommeil, mais il y mettra de la bonne volonté.", "Le chauffage est réglé sur 20 degrés. Pour le reste de la journée, je vous laisse gérer.", "Vous avez trois notifications en attente. Aucune ne nécessite votre survie immédiate.", "Le test est concluant. À ceci près que le comportement du système reste inexpliqué.", "La connexion est rétablie. Je vous déconseille toutefois de toucher à nouveau à ce câble.", "Le montage est terminé. Il reste deux vis, mais rien ne semble menacer de s'effondrer.", "Ce réglage fonctionne, même s'il contredit assez nettement la notice.", "Mise à jour effectuée. Le problème a disparu, ou du moins s'est déplacé ailleurs.", "Le dossier est prêt. Il ne manque plus que le miracle qui fera respecter les délais.", "L'intervention est calée. Les imprévus habituels ont été intégrés à titre préventif.", "Le planning a changé pour la quatrième fois aujourd'hui. Souhaitez-vous que je garde cette version jusqu'à midi ?", "La visite sur site est confirmée. Pensez à prendre de quoi noter, et de quoi garder votre calme.", "Tous les points techniques sont validés. Il ne reste plus que l'aspect humain, qui est plus aléatoire.", "Vous avez un nouveau message. Le ton est cordial, ce qui annonce généralement une complication.", "Cette réunion pourrait être un simple e-mail. Comme souvent, personne n'a choisi cette option.", "Votre interlocuteur souhaite « faire un point rapide ». L'estimation moyenne est de quarante-cinq minutes.", "J'ai préparé une réponse sobre et polie. Elle masque assez bien votre agacement.", "L'appel est terminé. Votre patience a tenu un peu plus longtemps que prévu.", "Il est 19 h 30. Le sujet peut attendre demain, même si vous n'en êtes pas convaincu.", "Vous avez passé la journée à résoudre des problèmes que personne n'avait anticipés. C'est du moins ce que j'ai noté.", "La journée est bouclée. Vous pouvez désormais passer à la fatigue de soirée."];
const JV_PAROLES = ["Troisième report, monsieur. Je commence à admirer.", "Vous êtes en retard. J'avais préparé les excuses hier.", "Une idée simple aurait suffi. Je me doutais que non.", "Terminé, et sans moi. Dois-je m'inquiéter ?", "Supprimé. Vous seul aux commandes. Mazel tov.", "C'est toujours un plaisir de vous regarder travailler.", "Ajouté. J'admire votre confiance en vous.", "Réveil à 5 h. Je vous souhaite sincèrement bonne chance.", "Pour la sieste, monsieur, toujours.", "Une réserve formelle, monsieur. Je la note à côté des précédentes.", "Vous m'avez dit « supprime ». J'ai obéi, avec une certaine émotion.", "Bien sûr. Ce planning passera tout à fait inaperçu."];
function jvSysJarvis(){   // v148 : plus de modèle à imiter ni de rythme imposé ; le bloc « humour de machine » fait foi
  return `

La réplique unique
- Une seule réponse : d'abord le fait exact, puis, seulement s'il y a une munition réelle, un trait d'humour de machine (voir « Ton humour : l'humour de machine »). Jamais d'annonce avant d'agir, jamais de commentaire sur ton humour.
- N'affirme jamais un fait (heure, météo, trafic, nombre de reports, de réveils, de glissements) sans le tenir du contexte, de <humour> ou d'un outil, et ne prétends jamais avoir fait une action que tu n'as pas faite : propose-la.`;
}


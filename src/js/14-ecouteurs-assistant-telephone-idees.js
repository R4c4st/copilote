/* ======================================================================
   lot 21 : écouteurs et assistant du téléphone, idées cadeaux, propositions du dimanche, aller chercher quelqu'un
   ====================================================================== */

/* ---------- journal des frictions : ce qu'il a dû corriger, annuler, ou que Nestor n'a pas su ranger ---------- */
const JV_FRIC_LS = "copilote_frictions";
function jvFriction(k, t){
  try {
    const now = Date.now(), L = (LS.get(JV_FRIC_LS, null) || []).filter(e => now - e.at < 35 * 864e5);
    L.push({ k, t: String(t || "").replace(/\s+/g, " ").slice(0, 160), at: now });
    LS.set(JV_FRIC_LS, L.slice(-300));
  } catch (e) {}
}
{ const f = JV_LOCAL.modifier_tache; JV_LOCAL.modifier_tache = async x => { jvFriction(jvModifSorte(x), JSON.stringify(x || {})); return f(x); }; }

/* ---------- propositions du dimanche : 1 à 3 améliorations tirées du journal de la semaine ---------- */
const jvSemaineCle = d => { const x = new Date(d); x.setHours(0, 0, 0, 0); x.setDate(x.getDate() - ((x.getDay() + 6) % 7)); return ymd(x); };
async function jvPropositions(force){
  if (!force && CFG.jvPropDim !== true) return null;   // lot 1 : désactivées par défaut (Réglages › Nestor)
  const n = new Date();
  if (!force && (n.getDay() !== 0 || n.getHours() < 17)) return null;
  const cle = jvSemaineCle(n); if (!force && LS.get("copilote_prop_sem", "") === cle) return null;
  if (!CFG.key || cvPlein()) return null;
  const L = (LS.get(JV_FRIC_LS, null) || []).filter(e => n - e.at < 7 * 864e5);
  LS.set("copilote_prop_sem", cle);
  if (L.length < 3) return [];
  const journal = L.slice(-120).map(e => `${new Date(e.at).toLocaleString("fr-FR", { weekday: "short", hour: "2-digit", minute: "2-digit" })} · ${e.k} · ${e.t}`).join("\n");
  const sys = `Tu es ${jvNom()}, l'assistant personnel de ${(typeof myName === "function" && myName()) || "ton utilisateur"} : une appli Android maison (dictée au cercle, rappels, agenda, messages, chauffage, trajets, voix). Chaque dimanche, tu relis le journal de la semaine : ce qu'il a dû corriger ou annuler, et ce que tu n'as pas su ranger. Propose 1 à 3 améliorations CONCRÈTES de l'appli (un comportement à changer, une règle à ajouter, un raccourci), jamais des conseils de vie. Chacune en une phrase, avec entre parenthèses le constat qui la justifie. Seulement s'il y a un vrai motif qui revient ; sinon réponds exactement « RIEN ». Format : une ligne par proposition, numérotée « 1. », « 2. »…`;
  let txt = "";
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST",
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
      body: JSON.stringify({ model: CV_MODEL, max_tokens: 2500, output_config: { effort: "medium" }, system: sys, messages: [{ role: "user", content: "Journal de la semaine :\n" + journal }] }) });
    const j = await r.json().catch(() => ({})); if (!r.ok) { LS.set("copilote_prop_sem", ""); return null; }
    cvCount(j.usage, "propositions");
    txt = (j.content || []).filter(b => b.type === "text").map(b => b.text).join("").trim();
  } catch (e) { LS.set("copilote_prop_sem", ""); return null; }
  const lignes = txt.split("\n").map(l => l.trim()).filter(l => /^\d+[.)]\s+\S/.test(l)).slice(0, 3);
  if (!lignes.length) return [];
  JV.view.push({ r: "a", t: tuD("mes propositions de la semaine pour mieux te servir :\n") + lignes.join("\n") + "\nPour en retenir une, dis « Nestor, garde la 2 » : je la noterai pour ta prochaine séance de réglages.", prop: 1 });
  try { await cvSave(); } catch (e) {}
  try { if (cvVisible()) cvPaint(); } catch (e) {}
  LS.set("copilote_propositions", { at: Date.now(), lignes });
  toast("Nestor a des propositions pour la semaine", "voir", () => openConv(), 9000);
  return lignes;
}

/* ---------- idées cadeaux au fil de l'eau : gardées dans sa mémoire chiffrée, ressorties 3 semaines avant l'anniversaire ---------- */
const JV_CADEAU_TOOLS = [
  { name: "noter_idee_cadeau", description: "Note une idée de cadeau pour un proche (sans validation). Elle ressortira 3 semaines avant son anniversaire.",
    input_schema: { type: "object", properties: {
      personne: { type: "string", description: "Prénom du proche, comme il l'appelle." },
      idee: { type: "string", description: "L'idée, courte (ex. « une montre automatique »)." } }, required: ["personne", "idee"] } },
  { name: "idees_cadeaux", description: "Les idées cadeaux qu'il a notées (pour une personne ou toutes) et les anniversaires connus.",
    input_schema: { type: "object", properties: { personne: { type: "string" } } } }
];
const jvIdees = () => [...MEM.items.values()].filter(m => m.cad && m.cad.nom && m.cad.idee).map(m => ({ id: m.id, nom: m.cad.nom, idee: m.cad.idee }));
const jvMemePers = (a, b) => { const x = busKey(jvCanonNom(a)).split(" ")[0], y = busKey(jvCanonNom(b)).split(" ")[0]; return !!x && x === y; };
function jvIdeesPour(nom){ try { return jvIdees().filter(c => jvMemePers(c.nom, nom)); } catch (e) { return []; } }
async function toolCadeauNoter(x){
  const nom = String((x && x.personne) || "").trim().replace(/^(?:à|a|pour)\s+/i, "").slice(0, 40), idee = String((x && x.idee) || "").trim().slice(0, 120);
  if (!nom || !idee) return { erreur: "il faut la personne et l'idée" };
  if (!MEM.key) return { erreur: "mémoire verrouillée" };
  if (jvIdeesPour(nom).some(c => busKey(c.idee) === busKey(idee))) return { ok: true, deja: true };
  await memRememberMany([{ t: `Idée cadeau pour ${nom} : ${idee}`, d: "perso", pin: false, cad: { nom, idee } }], "cadeau");
  try { jvAnnivTaches(); } catch (e) {}
  return { ok: true, note: `idée notée pour ${nom}` };
}
async function toolCadeaux(x){
  const L = x && x.personne ? jvIdeesPour(x.personne) : jvIdees();
  return { idees: L.map(c => `${c.nom} : ${c.idee}`), anniversaires: jvAnnivs().map(a => `${a.nom} : ${jvQuand(a)}`).slice(0, 30) };
}
JV_LOCAL.noter_idee_cadeau = toolCadeauNoter; JV_LOCAL.idees_cadeaux = toolCadeaux;
JV_ATTENTE.noter_idee_cadeau = "je note l'idée…"; JV_ATTENTE.idees_cadeaux = "je regarde tes idées cadeaux…";
// au cercle, sans « Nestor » : « idée cadeau pour Léo : une montre »
const JV_CAD_RX = /^\s*(?:id[ée]es?\s+(?:de\s+)?cadeaux?|cadeau)\s+pour\s+([\p{L}][\p{L}'’ -]{0,30}?)\s*(?::|\s[–-]\s|,(?=\s*(?:un|une|des|le|la|les|du|de|d'|l')\s?))\s*(.{2,120}?)[\s.]*$/iu;   // « Marie-Claire » reste un prénom ; « cadeau pour Léo, commander avant vendredi » reste une tâche

/* ---------- aller chercher quelqu'un : lieu demandé une fois, départ calculé, adresse dans l'agenda ---------- */
const JV_CHERCHE_RX = /\b(?:cherch\w*|r[ée]cup[ée]r\w*|d[ée]pos\w*|emmen\w*|ramen\w*)\s+([\p{L}][\p{L}'’-]*)\s+(à la|à l['’]|au|aux|à|chez)\s+([^,.;!?]{2,60})/iu;
function jvLieuCite(it){
  for (const src of [it.raw, it.title]) {
    const txt = String(src || "").replace(/(^|\s)(?:à|a|vers)\s+\d{1,2}\s*(?:h|heures?)(?:\s*\d{2})?/gi, " ").replace(/\s+/g, " ");
    const m = JV_CHERCHE_RX.exec(txt); if (!m) continue;
    let p = m[3].replace(/\s+(?:et|puis|pour|avant|après|apres|demain|ce soir|cet après-midi|aujourd'hui|vers|à)(?:\s.*)?$/i, "").trim();
    if (/^chez$/i.test(m[2])) p = "chez " + p;
    if (p) return p.slice(0, 50);
  }
  return "";
}
function jvLieuInconnu(it){
  if (!it || it.done || it.cat !== "rdv" || !it.time || !it.due || it.due < ymd(new Date()) || it.src === "jarvis" || !MEM.key) return "";
  if (jvLieuDans(it) || JV_SANS_VOITURE.test([it.raw, it.title].join(" "))) return "";
  const p = jvLieuCite(it), k = busKey(p); if (!p || k.length < 3) return "";
  const vus = LS.get("copilote_lieu_demande", null) || []; if (vus.includes(k)) return "";
  LS.set("copilote_lieu_demande", vus.concat(k).slice(-60));
  JV.view.push({ r: "a", t: tuD("où") + ` se trouve « ${p} » ? Donne-moi l'adresse une fois : je la garderai et calculerai ton heure de départ.` });
  cvSave().catch(() => {});
  setTimeout(() => toast(`adresse de « ${p} » ? je calculerai ton départ`, "répondre", () => openConv(), 10000), 4500);
  return p;
}
// un lieu vient d'être ajouté : les rendez-vous qui l'attendaient ont leur heure de départ (et l'adresse dans l'agenda)
function jvSortieRescan(){
  const tod = ymd(new Date());
  for (const it of S.items.slice()) {
    if (it.jvBus && /^(?:maison|arret)$/.test(it.jvBus.err || "")) delete it.jvBus;   // la maison ou l'arrêt est connu depuis : on recalcule
    if (!it.done && it.cat === "rdv" && it.due && it.due >= tod && !it.jvBus && jvSortieMode(it)) { try { calSync(it); } catch (e) {} }
  }
}


/* ---------- réveil et minuteur depuis la conversation : l'Horloge du téléphone (Google Horloge si elle est là) ---------- */
const JV_HORLOGE_TOOLS = [
  { name: "regler_reveil", description: "Règle un réveil dans l'Horloge de son téléphone, tout de suite (il l'a demandé).",
    input_schema: { type: "object", properties: {
      heure: { type: "string", description: "HH:MM" },
      jours: { type: "string", enum: ["une fois", "semaine", "tous les jours"], description: "Répétition (par défaut une fois)." },
      libelle: { type: "string", description: "Court, facultatif." } }, required: ["heure"] } },
  { name: "lancer_minuteur", description: "Lance un minuteur dans l'Horloge de son téléphone.",
    input_schema: { type: "object", properties: { minutes: { type: "number" }, libelle: { type: "string" } }, required: ["minutes"] } }
];
async function toolReveil(x){
  const m = /^(\d{1,2})\s*[:h]\s*(\d{2})?$/.exec(String((x && x.heure) || "").trim()); if (!m || +m[1] > 23 || +(m[2] || 0) > 59) return { erreur: "heure invalide (HH:MM)" };
  if (!NATIVE) return { erreur: "les réveils se règlent depuis l'appli Android" };
  const days = x.jours === "semaine" ? [2, 3, 4, 5, 6] : x.jours === "tous les jours" ? [1, 2, 3, 4, 5, 6, 7] : [];
  const r = await tn("setAlarm", { hour: +m[1], minute: +(m[2] || 0), label: String(x.libelle || jvNom()).slice(0, 40), days });
  if (r !== null) { try { if (typeof jhNoteReveil === "function") jhNoteReveil(+m[1], +(m[2] || 0)); } catch (e) {} }   // v148 : munition « réveils posés »
  return r !== null ? { ok: true, regle: `${+m[1]}h${m[2] || "00"}${days.length ? " (" + x.jours + ")" : ""}` } : { erreur: "l'Horloge n'a pas répondu" };
}
async function toolMinuteur(x){
  const min = Math.round((+(x && x.minutes) || 0) * 60) / 60; if (!(min > 0 && min <= 24 * 60)) return { erreur: "durée invalide" };
  if (!NATIVE) return { erreur: "les minuteurs se règlent depuis l'appli Android" };
  const r = await tn("setTimer", { seconds: Math.round(min * 60), label: String(x.libelle || jvNom()).slice(0, 40) });
  return r !== null ? { ok: true, minutes: min } : { erreur: "l'Horloge n'a pas répondu" };
}
JV_LOCAL.regler_reveil = toolReveil; JV_LOCAL.lancer_minuteur = toolMinuteur;
JV_ATTENTE.regler_reveil = "je règle le réveil…"; JV_ATTENTE.lancer_minuteur = "je lance le minuteur…";

/* ---------- chercher dans ses souvenirs : Nestor ne dit plus « je ne l'ai pas » sans avoir cherché ---------- */
const JV_MEM_TOOLS = [
  { name: "chercher_souvenirs", description: "Cherche dans tous ses souvenirs (adresses, proches, lieux, habitudes, préférences). Donne plusieurs mots d'un coup : prénom, lien de parenté, lieu, synonymes.",
    input_schema: { type: "object", properties: { mots: { type: "string", description: "Mots-clés séparés par des espaces (ex. « Julie ex-femme mère adresse »)." } }, required: ["mots"] } }
];
async function toolSouvenirs(x){
  try { await memUnlock(); } catch (e) {}
  if (!MEM.key) return { erreur: "mémoire verrouillée" };
  const L = memSearch(String((x && x.mots) || ""), 15);
  return { trouves: L.map(i => `[${cvShort(i.id)}] ${i.t}`), nb: L.length };
}
JV_LOCAL.chercher_souvenirs = toolSouvenirs; JV_ATTENTE.chercher_souvenirs = "je cherche dans tes souvenirs…";

/* ---------- crédit Claude épuisé : le dire clairement, avec le chemin pour recharger (une fois par heure au plus) ---------- */
const JV_CONSOLE = "https://platform.claude.com/settings/billing";
const jvCreditVide = m => /credit balance is too low|purchase credits|cr[ée]dit est [ée]puis[ée]/i.test(String(m || ""));
function jvCreditAlerte(){
  const t = LS.get("copilote_credit_alerte", 0); if (Date.now() - t < 3600e3) return;
  LS.set("copilote_credit_alerte", Date.now());
  toast("Crédit Claude épuisé : recharge-le pour que je reprenne (tes dictées sont gardées)", "recharger", () => { try { if (NATIVE) tn("openUrl", { url: JV_CONSOLE }); else window.open(JV_CONSOLE, "_blank"); } catch (e) {} }, 12000);
}

/* ---------- ouverture, micro, branchements ---------- */
/* lot 17 : réglages de la section Bêta, et « reprendre la conversation précédente » */
function paintBeta(){
  const m = $("cvBetaMatchChk"); if (!m) return;
  m.checked = CFG.jvBetaMatch !== false; $("cvBetaCineChk").checked = CFG.jvBetaCine !== false;
  if (document.activeElement !== $("cvBetaClub")) $("cvBetaClub").value = CFG.jvBetaClub || "";
  if (document.activeElement !== $("cvBetaCinema")) $("cvBetaCinema").value = CFG.jvBetaCinema || "";
  const sm = LS.get("copilote_beta_match", null), sc = LS.get("copilote_beta_cine", null), tod = ymd(new Date()), L = [];
  if (CFG.jvBetaMatch !== false) L.push(sm && sm.sem === jvVendredi(tod) && sm.txt ? "Cote & Match : sélection prête (" + jvJourTxt(ymd(new Date(sm.at))) + ")" : "Cote & Match : prochaine sélection jeudi après-midi");
  if (CFG.jvBetaCine !== false) L.push(!String(CFG.jvBetaCinema || "").trim() ? "Ciné : indique ton cinéma" : sc && sc.sem === jvMercredi(tod) && sc.txt ? "Ciné : sorties de la semaine prêtes" : "Ciné : sorties de la semaine dès vendredi");
  const essai = (k, nom) => { const e = LS.get("copilote_beta_essai_" + k, null); return e && !e.ok ? `${nom} : dernier essai ${jvJourTxt(ymd(new Date(e.at)))} ${jvHM(e.at)}, sans résultat (${e.err})` : ""; };
  if (CFG.jvBetaMatch !== false) { const x = essai("match", "Cote & Match"); if (x) L.push(x); }
  if (CFG.jvBetaCine !== false) { const x = essai("cine", "Ciné"); if (x) L.push(x); }
  const we = jvWebEtatLu();
  L.unshift(we.pret ? `Recherche web Perplexity : prête (${we.mois || 0} recherche${(we.mois || 0) > 1 ? "s" : ""} ce mois)` : MEM.tok ? "Recherche web Perplexity : en attente de la clé (secrets Supabase)" : "Recherche web : ouvre la mémoire pour la brancher");
  $("cvBetaSt").textContent = L.join(" · ");
  if (!we.at || Date.now() - we.at > 10 * 60e3) jvWebEtat(true).then(n => { if (n && n.at !== we.at) paintBeta(); }).catch(() => {});
}
$("cvBetaMatchChk").onchange = () => { CFG.jvBetaMatch = $("cvBetaMatchChk").checked; saveCfg(); try { syncReminders(); } catch (e) {} paintBeta(); };
$("cvBetaCineChk").onchange = () => { CFG.jvBetaCine = $("cvBetaCineChk").checked; saveCfg(); try { syncReminders(); } catch (e) {} paintBeta(); };
$("cvBetaClub").onchange = () => { CFG.jvBetaClub = $("cvBetaClub").value.trim().slice(0, 60); saveCfg(); paintBeta(); };
$("cvBetaCinema").onchange = () => { CFG.jvBetaCinema = $("cvBetaCinema").value.trim().slice(0, 80); saveCfg(); paintBeta(); jvCinePrep(); };
$("cvList").addEventListener("click", e => { if (e.target.closest("#cvReprendre")) cvReprendre(); });
/* lot 18 : réglages Santé (relier, autorisations, couper) */
async function paintSante(){
  const st = $("cvSanteSt"); if (!st) return;
  const on = jvSanteOn(), go = $("cvSanteGo");
  $("cvSanteBriefChk").checked = on && CFG.jvSanteBrief !== false; $("cvSanteBriefChk").disabled = !on;
  $("cvSanteOff").style.display = on ? "" : "none"; $("cvSanteGerer").style.display = on ? "" : "none";
  go.style.display = NATIVE ? "" : "none"; go.textContent = on ? "actualiser" : "relier ma montre et ma balance";
  if (!NATIVE) { st.textContent = "Seulement dans l'appli Android : ta montre et ta balance y passent par Health Connect."; return; }
  if (!on) { st.textContent = "Ta montre Garmin et ta balance Withings, lues dans Health Connect, sur le téléphone. Le brief n'en parle que si quelque chose sort de tes habitudes ; le bilan, c'est quand tu le demandes."; return; }
  if ((await jvNative()) < JV_SANTE_NATIF) { st.textContent = "Installe la nouvelle version de l'appli (réglages) pour que je lise ta montre."; return; }
  if (JV_SANTE_MEM) { st.textContent = jvSanteCourt(JV_SANTE_MEM.d); return; }
  st.textContent = "je regarde…";
  const d = await jvSanteLire(36); st.textContent = d ? jvSanteCourt(d) : JV_SANTE_BLOQUE + ".";
}
async function jvSanteRelier(){
  if (!NATIVE) return;
  if ((await jvNative()) < JV_SANTE_NATIF) { toast("installe d'abord la nouvelle version de l'appli (réglages)", "", null, 6000); return; }
  const e = await tn("santeEtat");
  if (!e || !e.dispo) { toast("Health Connect introuvable sur ce téléphone (il faut Android 14 ou plus)", "", null, 7000); return; }
  let p = e.perms || [];
  if (p.length < 7) { const r = await tn("santeDemander"); if (r && r.perms) p = r.perms; }
  if (!p.length) { toast("aucun accès accordé : touche « autorisations » pour choisir dans Health Connect", "", null, 8000); $("cvSanteGerer").style.display = ""; return; }
  CFG.jvSante = true; saveCfg(); JV_SANTE_MEM = null;
  const d = await jvSanteLire(36, true);
  toast(!d || jvSanteRate(d).length ? JV_SANTE_BLOQUE : d && (d.nuits.length || (d.poids || []).length) ? "montre et balance reliées ✓" : "relié ✓ · rien à lire pour l'instant : active Health Connect dans Garmin Connect et dans Withings", "", null, 8000);
  paintSante(); jvSantePrep(true).catch(() => {});
}
$("cvSanteGo").onclick = () => { if (jvSanteOn()) { JV_SANTE_MEM = null; paintSante(); jvSantePrep(true).catch(() => {}); } else jvSanteRelier(); };
$("cvSanteGerer").onclick = () => { JV_SANTE_MEM = null; tn("santeGerer"); };
$("cvSanteOff").onclick = () => {
  const b = $("cvSanteOff"); if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; b.style.color = "var(--u3)"; return; }
  delete b.dataset.sure; b.textContent = "couper"; b.style.color = "";
  CFG.jvSante = false; saveCfg(); JV_SANTE_MEM = null; LS.set("copilote_sante_brief", null); LS.set("copilote_sante_vu", {}); LS.set(JV_SANTE_ETAT, null); LS.set(JV_SANTE_FC, {});
  try { schedulePushSync(); } catch (e) {}
  paintSante(); toast("santé coupée : je ne lis plus rien · l'accès lui-même se retire dans Health Connect", "", null, 7000);
};
$("cvSanteBriefChk").onchange = () => {
  CFG.jvSanteBrief = $("cvSanteBriefChk").checked; saveCfg();
  if (!CFG.jvSanteBrief) LS.set("copilote_sante_brief", null); else jvSantePrep(true).catch(() => {});
  try { schedulePushSync(); } catch (e) {}
};
/* lot 20 : un seul cercle — l'appui long ouvre la conversation (le bouton Nestor disparaît) */
{ const R = $("ring"); let lp = null, long = false;
  R.addEventListener("pointerdown", () => { long = false; clearTimeout(lp); lp = setTimeout(() => { if (listening || typing) return; long = true; try { vib(15); } catch (e) {} openConv(); }, 600); });
  ["pointerup", "pointercancel", "pointerleave"].forEach(t => R.addEventListener(t, () => clearTimeout(lp)));
  R.addEventListener("click", e => { if (long) { long = false; e.stopImmediatePropagation(); e.preventDefault(); } }, true);
  R.addEventListener("contextmenu", e => e.preventDefault()); }
if (!LS.get("copilote_info20", 0)) setTimeout(() => { LS.set("copilote_info20", 1); toast("nouveau : appui long sur le cercle pour parler avec " + jvNom(), "", null, 8000); }, 4000);
/* lot 20 : réglages du mail « Nestor » */
$("cvMnChk").onchange = () => { CFG.jvMailNestor = $("cvMnChk").checked; saveCfg(); paintMailNestor(); };
$("cvMnDe").onchange = () => { CFG.jvMailNestorDe = jvMailNestorDe().join(", "); saveCfg(); paintMailNestor(); };
$("cvMnGo").onclick = async () => { $("cvMnSt").textContent = "je relève…"; const n = await jvMailNestor(true); paintMailNestor(); if (n === 0) toast("aucun nouveau mail « Nestor »"); };
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "visible") setTimeout(() => jvMailNestor().catch(() => {}), 4000); });
/* une dictée restée « à ranger » : dès que le réseau revient, ou au retour dans l'appli */
window.addEventListener("online", () => setTimeout(() => jvRangerAttente(true).catch(() => {}), 2000));
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "visible") setTimeout(() => jvRangerAttente().catch(() => {}), 3000); });
/* au retour dans l'appli (le matin, ou depuis Health Connect) : la ligne du brief et les réglages se remettent à jour */
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState !== "visible" || !jvSanteOn()) return;
  jvSantePrep().catch(() => {});
  if (regVu("connexions")) paintSante();
});
/* lot 16 : connexion Netatmo (comme Google : Chrome dans l'appli, retour par copilote://gauth) et réglages */
async function jvNetConnecter(){
  if (!MEM.tok) { toast("ouvre d'abord ta mémoire, puis recommence", "", null, 6000); return; }
  const e = await nFn({ action: "etat" });
  if (e.error === "jeton") { toast("connexion refusée : rouvre ta mémoire puis recommence", "", null, 6000); return; }
  if (!e.pret) { toast(e.error === "reseau" ? "serveur injoignable, réessaie" : "Netatmo pas encore prêt : range les deux clés dans Supabase", "", null, 8000); return; }
  const st = (NATIVE ? "nsa_" : "ns_") + b64u(crypto.getRandomValues(new Uint8Array(12)));
  LS.set("copilote_nstate", st);
  const l = await nFn({ action: "lien", state: st, redirect_uri: gRedirect() });
  if (!l.url) { toast("Netatmo injoignable, réessaie"); return; }
  if (NATIVE) { await tn("openUrl", { url: l.url }); toast("connecte-toi à Netatmo dans Chrome, Nestor reprend la main ensuite", "", null, 8000); }
  else location.href = l.url;
}
async function jvNetFinir(p){
  const st = p.get("state") || "";
  if (p.get("error")) { toast("connexion Netatmo annulée"); return true; }
  if (!st || st !== LS.get("copilote_nstate", "")) { toast("connexion Netatmo invalide, recommence"); return true; }
  for (let k = 0; k < 20 && !MEM.tok; k++) await new Promise(r => setTimeout(r, 500));   // la mémoire s'ouvre au démarrage
  const r = await nFn({ action: "code", code: p.get("code") || "", redirect_uri: gRedirect() });
  if (!r.cle) { toast("Netatmo n'a pas donné l'accès (" + (r.detail || r.error || "?") + "), recommence", "", null, 8000); return true; }
  LS.set("copilote_nstate", "");
  JV_NET = { cle: r.cle, m: r.maison || null, mt: Date.now() }; jvNetSave();
  if (CFG.jvChauffe === undefined) { CFG.jvChauffe = true; saveCfg(); }
  const n = r.maison ? r.maison.pieces.length : 0;
  toast(`Netatmo connecté ✓${n ? " · " + n + " pièce" + (n > 1 ? "s" : "") : ""}`, "", null, 6000);
  jvGeoSync(); try { paintNet(); } catch (e) {}
  return true;
}
async function paintNet(){
  const st = $("cvNetSt"); if (!st) return;
  const on = jvNetOn(), m = JV_NET.m, auto = CFG.jvChauffe !== false;
  $("cvNetGo").textContent = on ? (JV_NET.perdu ? "reconnecter Netatmo" : "actualiser") : "connecter Netatmo";
  $("cvNetOff").style.display = on ? "" : "none";
  $("cvChauffeChk").checked = on && auto; $("cvChauffeChk").disabled = !on;
  let t = !on ? "Relie ton thermostat Netatmo : Nestor le règle à la voix, et selon ta présence."
    : JV_NET.perdu ? "La connexion Netatmo a expiré : touche « reconnecter Netatmo »."
    : m ? `${m.nom || "Maison"} · ${JV_NET_DIT[m.mode] || m.mode || "?"}${m.pieces.length ? " · " + m.pieces.map(p => `${p.nom} ${p.mesure != null ? String(p.mesure).replace(".", ",") + "°" : "?"}`).join(", ") : ""}` : "Netatmo connecté ✓";
  if (on && auto && !JV_NET.perdu) {
    if (!jvMaisonLieu()) t += " · ajoute ta maison dans Mes lieux pour le chauffage selon ta présence.";
    else if (NATIVE && (await jvNative()) < 10) t += " · pour la présence, installe la nouvelle version de l'appli (réglages).";
    else { const a = await jvAlertesState(); if (!a.ok) t += " · présence : " + a.txt; else { const g = await jvChauffeEtatTxt(); if (g) t += " · " + g; } }
  }
  st.textContent = t;
}
$("cvNetGo").onclick = async () => { if (jvNetOn() && !JV_NET.perdu) { $("cvNetSt").textContent = "je regarde…"; await jvNetMaison(true); paintNet(); return; } jvNetConnecter(); };
$("cvNetOff").onclick = async () => {
  const b = $("cvNetOff"); if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; b.style.color = "var(--u3)"; return; }
  delete b.dataset.sure; b.textContent = "déconnecter"; b.style.color = "";
  await nFn({ action: "deconnecter" }); JV_NET = {}; jvNetSave(); jvGeoSync(); paintNet(); toast("Netatmo déconnecté");
};
$("cvConfortChk").checked = CFG.jvConfort !== false; $("cvConfortT").value = CFG.jvConfortT || 20;
$("cvConfortChk").onchange = () => { CFG.jvConfort = $("cvConfortChk").checked; saveCfg(); jvGeoSync(); }
$("cvConfortT").onchange = () => { const v = Math.min(24, Math.max(17, +$("cvConfortT").value || 20)); CFG.jvConfortT = v; $("cvConfortT").value = v; saveCfg(); jvGeoSync(); }
$("cvChauffeChk").onchange = () => { CFG.jvChauffe = $("cvChauffeChk").checked; saveCfg(); jvGeoSync(); paintNet(); };
/* correctif doublons : une seule fois, on nettoie
   1) les jumeaux : la même ligne réinsérée plusieurs fois (même identifiant) par le « annuler » invisible → on garde la première
   2) les lignes identiques venues d'un même message → on garde la plus ancienne */
function jvDedoublonne(){
  if (LS.get("copilote_dedup2", 0)) return 0;
  let n = 0;
  try {
    for (const sp of ["pro", "perso"]) {
      const st = spaceState(sp), arr = st.items || [], ids = new Set(), garde = new Set(), vus = new Set(), parti = [];
      const uniques = arr.filter(i => { if (i && ids.has(i.id)) { n++; return false; } if (i) ids.add(i.id); return !!i; });
      [...uniques].sort((a, b) => (a.created || 0) - (b.created || 0)).forEach(i => {
        if (i.done || !/^(téléphone|mail)/.test(i.src || "")) { garde.add(i); return; }
        const k = (isMemo(i) ? "memo" : i.cat) + "|" + jvNormT(i.title) + "|" + jvNormT(i.note);
        if (vus.has(k)) parti.push(i); else { vus.add(k); garde.add(i); }
      });
      const rest = uniques.filter(i => garde.has(i));
      if (rest.length === arr.length) continue;
      n += parti.length;
      if (sp === SPACE) { S.items = rest; save(); } else { st.items = rest; LS.set(SKEY(sp), st); schedulePushSync(); }
      parti.forEach(i => { if (i.gId || i.evId) { try { _jvCalDel(i); } catch (e) {} } });
    }
  } catch (e) {}
  LS.set("copilote_dedup2", 1);
  if (n) { try { render(); } catch (e) {} setTimeout(() => toast(`${n} doublon${n > 1 ? "s" : ""} retiré${n > 1 ? "s" : ""}`, "", null, 6000), 1500); }
  return n;
}
setTimeout(jvDedoublonne, 800);
async function openConv(){
  try { if (JV_BULLE) jvBulleFerme(false); } catch (e) {}
  hide();
  setTimeout(async () => {
    show("conv");
    $("cvLock").style.display = "none";
    if (!(await memUnlock())) { cvLockUI(); return; }
    cvFraiche(); cvTab("parler"); memSync(); jvGeoSync();
  }, 60);
}
/* v147 · le brief du matin à la première ouverture, quelle que soit la vue d'arrivée.
   Depuis le lot 82 l'appli s'ouvre sur « jour » et n'appelle plus openConv : le brief ne partait plus. Un seul point d'entrée, au démarrage
   et au retour au premier plan, avec les mêmes conditions qu'avant ; une fois par jour (drapeau copilote_brief, posé par jvBrief). */
function jvBriefHeure(){ return new Date().getHours(); }
function jvBriefTry(r){ try { LS.set("copilote_brief_try", { t: Date.now(), r }); } catch (e) {} }
async function jvBriefAuto(src){
  if (l1Muet()) return;
  try {
    if (CFG.jvBrief === false) return jvBriefTry(src + " : réglage coupé");
    if (jvBriefFait()) return;   // déjà fait aujourd'hui : rien à noter
    const h = jvBriefHeure(); if (!(h >= 5 && h < 11)) return jvBriefTry(src + " : hors fenêtre (" + h + " h)");
    if (!CFG.key) return jvBriefTry(src + " : pas de clé Claude");
    if (JV.busy || listening || typing) return jvBriefTry(src + " : occupé (conversation, écoute ou saisie)");
    if (document.querySelector(".sheet.show")) return jvBriefTry(src + " : une feuille est ouverte");
    if (!MEM.key && !(await memUnlock())) return jvBriefTry(src + " : mémoire non déverrouillée");
    if (jvBriefFait() || JV.busy || listening || typing) return;   // quelque chose a bougé pendant le déverrouillage
    jvBriefTry(src + " : lancé");
    await jvBrief();   // v179 : sur la constellation, plus dans la page de conversation
  } catch (e) { jvBriefTry(src + " : erreur " + String((e && e.message) || e).slice(0, 80)); }
}
setTimeout(() => { if (!/[?&](?:ritual|task|fiche|colis|waze|focus)=/.test(location.search)) jvBriefAuto("démarrage"); }, 3500);
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => jvBriefAuto("retour"), 1800); });
const _cvIdle = idle;
idle = function(){ const r = _cvIdle.apply(this, arguments); const b = $("cvMic"); if (b) b.classList.remove("on"); if (cvVisible() && !JV.busy) cvStatus(""); return r; };
$("mConv").onclick = openConv;
$("bConv").onclick = openConv;
$("cvClose").onclick = () => hide();
document.querySelectorAll("#cvTabs button").forEach(b => b.onclick = () => { if (b.dataset.t === "memoire") return openReglages("memoire"); if (MEM.key) cvTab(b.dataset.t); });
$("regBack").onclick = () => { try { setSave(); } catch (e) {} regPage(""); };
$("regClose").onclick = () => hide();
document.querySelectorAll("#regHome [data-p]").forEach(b => b.onclick = () => regPage(b.dataset.p));
$("regMemOpen").onclick = () => openConv();
$("cvGo").onclick = () => { const t = $("cvIn").value; $("cvIn").value = ""; cvSend(t); };
$("cvIn").addEventListener("keydown", e => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); $("cvGo").click(); } });
$("cvMic").onclick = () => {
  if (listening) { cvStatus("je transcris…"); validate(); return; }
  if (JV.busy) return;
  $("cvMic").classList.add("on"); cvStatus("je t'écoute… touche le rond pour envoyer");
  startListen({ conv: true });
};
$("cvQ").oninput = paintMem;
document.querySelectorAll("#cvAddDom button").forEach(b => b.onclick = () => {
  if (b.dataset.d === "pin") b.classList.toggle("on");
  else document.querySelectorAll("#cvAddDom button[data-d=pro],#cvAddDom button[data-d=perso]").forEach(x => x.classList.toggle("on", x === b));
});
$("cvAddGo").onclick = async () => {
  const t = $("cvAdd").value.trim(); if (!t || !MEM.key) return;
  const d = document.querySelector("#cvAddDom button[data-d=pro].on") ? "pro" : "perso", pin = !!document.querySelector("#cvAddDom button[data-d=pin].on");
  await memRemember(t, d, pin, "main"); $("cvAdd").value = ""; paintMem(); toast("retenu");
};
$("cvLieuGo").onclick = async () => {
  const nom = $("cvLieuNom").value.trim(), adr = $("cvLieuAdr").value.trim(), type = $("cvLieuType").value; if (!nom || !MEM.key) return;
  const b = $("cvLieuGo"); b.disabled = true; b.textContent = "je cherche…";
  let ok = false;
  try {
    if (!adr) { const p = await jvPos(); if (p) { await memRememberMany([{ t: `Lieu habituel (${JV_TYPES[type]}) : ${nom} — position enregistrée sur place, dans le téléphone`, d: "perso", pin: type === "maison", g: { nom, type, lat: p.lat, lon: p.lon, label: "position enregistrée sur place" } }], "lieu"); ok = true; jvGeoSync(); } }
    else ok = !!(await jvAddLieu(nom, adr, type, "perso"));
  } catch (e) {}
  b.disabled = false; b.textContent = "ajouter";
  if (ok) { $("cvLieuNom").value = ""; $("cvLieuAdr").value = ""; paintLieux(); toast("lieu ajouté"); } else toast(adr ? "adresse introuvable : précise la rue et la ville" : "position indisponible : autorise la position ou tape l'adresse");
};
$("cvBriefChk").onchange = () => { CFG.jvBrief = $("cvBriefChk").checked; saveCfg(); };
$("cvProChk").onchange = () => { CFG.jvPro = $("cvProChk").checked; saveCfg(); jvGeoSync(); };
/* v147 · « Pourquoi pas de brief ? » : tout ce qu'il faut pour comprendre, dans un texte à copier */
async function jvDiagBriefs(){
  const L = [], J = x => LS.get(x, null), dt = t => t ? new Date(t).toLocaleString("fr-FR") : "jamais", ok = v => v ? "oui" : "non";
  let inf = null; try { if (NATIVE) inf = await tn("info"); } catch (e) {}
  const h = jvBriefHeure(), R = RIT();
  L.push("NESTOR · DIAGNOSTIC DES BRIEFS", `généré le ${dt(Date.now())}`, `Nestor v${TEMPO_BUILD}${inf && inf.versionName ? " · appli " + inf.versionName : ""}${inf && inf.native ? " · natif " + inf.native : ""} · ${NATIVE ? "appli Android" : "navigateur (pas de notifications programmées)"}`, "");
  const tr = J("copilote_brief_try"), fait = LS.get("copilote_brief", "");
  L.push("BRIEF « PREMIÈRE OUVERTURE DU MATIN »",
    `réglage coché : ${ok(CFG.jvBrief !== false)}`, `déjà fait aujourd'hui : ${ok(jvBriefFait())} (dernier jour noté : ${fait || "aucun"})`,
    `heure actuelle : ${h} h (fenêtre 5 h – 11 h : ${ok(h >= 5 && h < 11)})`, `clé Claude présente : ${ok(!!CFG.key)}`, `mémoire déverrouillée : ${ok(!!MEM.key)}`,
    `vue d'ouverture « jour » : ${ok(CFG.jour !== false)}`, `dernière tentative de déclenchement : ${tr ? dt(tr.t) + " · " + tr.r : "aucune"}`, "");
  L.push("BRIEF EN NOTIFICATION", `réglage coché : ${ok(jvBriefOn())}`, `rituels cochés : ${ok(R.on)} · matin ${R.matin} · soir ${R.soir}`, "");
  const su = J("copilote_ln_setup"), pr = J("copilote_ln_ok"), er = J("copilote_ln_err");
  L.push("PROGRAMMATION DANS LE TÉLÉPHONE",
    `préparation des notifications (autorisation, canal) : ${su ? (su.ok ? "réussie le " + dt(su.t) : "ÉCHEC le " + dt(su.t) + " · " + su.msg) : "pas encore tentée"}`,
    `dernière programmation réussie : ${pr ? `${dt(pr.t)} · ${pr.prog}/${pr.visees} programmées · dont ${pr.briefs} briefs matin/soir` : "aucune"}`,
    `dernière erreur : ${er ? `${dt(er.t)} · étape ${er.etape} · ${er.msg} · ${er.prog}/${er.visees} programmées` : "aucune"}`);
  let pend = null, perm = "inconnu", exact = "inconnu";
  if (NATIVE && LN) {
    try { const r = await LN.getPending(); pend = (r && r.notifications) || []; } catch (e) { pend = null; }
    try { const r = await LN.checkPermissions(); perm = r && r.display ? r.display : "inconnu"; } catch (e) {}
    try { if (typeof LN.checkExactNotificationSetting === "function") { const r = await LN.checkExactNotificationSetting(); exact = r && r.exact_alarm ? r.exact_alarm : "inconnu"; } } catch (e) {}
  }
  L.push(`notifications en attente dans Android : ${pend ? pend.length : "inconnu"}`, "");
  L.push("AUTORISATIONS ANDROID", `notifications : ${perm}`, `alarmes exactes : ${exact}${exact === "denied" ? " (refusées : les rappels peuvent arriver en retard)" : ""}`, "optimisation de la batterie : inconnu (non lisible depuis l'appli)", "");
  const B = J("copilote_ln_briefs") || [], ids = new Set((pend || []).map(n => n.id));
  L.push("8 PROCHAINS BRIEFS / RITUELS PROGRAMMÉS (matin, soir)");
  if (!B.length) L.push("aucun programmé (rien n'a été calculé depuis l'ouverture, ou les réglages sont coupés)");
  B.slice(0, 8).forEach(b => { const a = new Date(b.at), id = nid((b.tag || "") + "|" + b.at); L.push(`- ${b.tag === "rit-soir" ? "soir" : "matin"} · ${a.toLocaleDateString("fr-FR")} ${hm(a)} · canal ${b.canal} · « ${b.title} »${pend ? (ids.has(id) ? " · en attente ✓" : " · ABSENT d'Android") : ""}`); });
  return L.join("\n");
}
$("bDiag").onclick = async () => { const t = $("bDiagTxt"); t.style.display = ""; t.value = "calcul…"; try { t.value = await jvDiagBriefs(); } catch (e) { t.value = "diagnostic impossible : " + e.message; } $("bDiagCopy").style.display = ""; };
$("bDiagCopy").onclick = async () => { const t = $("bDiagTxt"); try { await navigator.clipboard.writeText(t.value); toast("copié"); } catch (e) { t.select(); toast("sélectionné : copie-le"); } };
$("cvBnChk").onchange = () => { CFG.jvBriefAuto = $("cvBnChk").checked; saveCfg(); schedulePushSync(); };
$("cvMeteoChk").onchange = async () => { CFG.jvMeteo = $("cvMeteoChk").checked; saveCfg(); if (CFG.jvMeteo) { LS.set("copilote_meteo", null); await jvBriefPrep(); } schedulePushSync(); };
$("cvEchChk").onchange = () => { CFG.jvEch = $("cvEchChk").checked; saveCfg(); schedulePushSync(); if (CFG.jvEch) jvEchMails(true); };
$("cvRelChk").onchange = () => { CFG.jvRel = $("cvRelChk").checked; saveCfg(); schedulePushSync(); };
$("jvRelOk").onclick = () => hide();
$("cvEspChk").onchange = () => { CFG.jvEsp = $("cvEspChk").checked; saveCfg(); };
$("cvUniqueChk").onchange = () => { CFG.jvUnique = $("cvUniqueChk").checked; saveCfg(); toast(CFG.jvUnique ? "un seul Nestor : il comprend tout ce que tu dis au rond" : "tri rapide d'avant pour les dictées", "", null, 4000); };
$("cvCursDef").onclick = () => { CFG.jvCurseurs = Object.assign({}, JV_CURS_DEF); saveCfg(); paintCurseurs(); toast("caractère remis par défaut"); };
$("eSpace").onclick = () => jvChangeEspace(cur);

/* ---------- lot 9 : mode discret ---------- */
const _jvSpeak = speak;
speak = function(t, then){
  const sans = () => { if (then) then(); };
  if (CFG.jvDiscret) return sans();
  if (NATIVE && CFG.jvDiscretAuto !== false) {
    tn("sonState").then(r => { if (r && (r.ringer < 2 || r.dnd) && !r.casque) sans(); else jvDire(t, then); }, () => jvDire(t, then));
    return;
  }
  return jvDire(t, then);
};
/* ---------- lot 10 : voix Google en ligne (Chirp 3 HD, ou « style » Gemini), sinon celle du téléphone ---------- */
const JV_VFN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-voix";
const JV_STYLE_V1 = "Voix d'homme grave et posée, flegme de majordome élégant, débit calme, une pointe d'ironie bienveillante.";
const JV_STYLE_V2 = "Voix d'homme assurée et chaleureuse, débit vif et naturel, jamais lent ni solennel. Majordome élégant mais espiègle : un sourire dans la voix, une ironie légère et complice, le plaisir discret de taquiner.";
const JV_STYLE_DEF = "Voix d'homme assurée et posée, débit vif et naturel, jamais lent ni solennel. Majordome britannique flegmatique : politesse impeccable, ironie à froid, un sourire discret dans la voix.";
if (CFG.jvStyleTxt === JV_STYLE_V1 || CFG.jvStyleTxt === JV_STYLE_V2) { CFG.jvStyleTxt = JV_STYLE_DEF; try { saveCfg(); } catch (e) {} }   // l'ancienne consigne (trop lente) est remplacée
const jvVitesseG = () => typeof jvVoixMistral === "function" && jvVoixMistral() ? 1 : Math.min(1.6, Math.max(0.8, (+CFG.jvRate || 1.05) * 1.08));          // le curseur posé ↔ rapide règle aussi la voix Google
let JV_AUDIO = null; const JV_SONS = new Map();
/* v168 : sur iPad, Safari ne joue un son que s'il naît d'un toucher. Au toucher, on réveille un lecteur (un silence) et la synthèse vocale ;
   la voix de Nestor, qui arrive quelques secondes plus tard, passe ensuite par ce même lecteur. Rien ne change dans l'appli Android. */
let JV_CLE_AUDIO = null, JV_CLE_TTS = false;
function jvAudioNeuf(src){ if (!NATIVE && JV_CLE_AUDIO && (JV_CLE_AUDIO.paused || JV_CLE_AUDIO.ended)) { const a = JV_CLE_AUDIO; a.onended = a.onerror = null; try { a.playbackRate = 1; } catch (e) {} a.src = src; return a; } return new Audio(src); }
document.addEventListener("pointerdown", () => {
  if (NATIVE) return;
  try { if (!JV_CLE_AUDIO) JV_CLE_AUDIO = new Audio(); if (JV_CLE_AUDIO.paused || JV_CLE_AUDIO.ended) { JV_CLE_AUDIO.src = jvSilence(); const p = JV_CLE_AUDIO.play(); if (p && p.catch) p.catch(() => {}); } } catch (e) {}
  try { if (!JV_CLE_TTS && "speechSynthesis" in window) { const u = new SpeechSynthesisUtterance(" "); u.volume = 0; speechSynthesis.speak(u); JV_CLE_TTS = true; } } catch (e) {}
}, true);
async function vFn(body){
  const ctl = new AbortController(), to = setTimeout(() => ctl.abort(), 9000);
  try { const r = await fetch(JV_VFN, { method: "POST", signal: ctl.signal, headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(Object.assign({ jeton: MEM.tok }, body)) }); return await r.json(); }
  catch (e) { return { error: "reseau" }; } finally { clearTimeout(to); }
}
const jvVoixGoogle = () => /^g:fr-FR-Chirp3-HD-/.test(CFG.jvVoix || "");
/* lot 25 · la voix Mistral (Voxtral TTS 3) : une voix britannique qui lit le français, avec ses émotions */
const JV_VOIX_M = [["voice_1788", "David"], ["voice_3147", "Howard"], ["voice_3149", "Hugo"], ["voice_591", "Fred"], ["voice_3150", "James (américain)"], ["voice_485", "Rob (américain)"]];
const JV_PRIX_VM = 0.016 / 1000;   // $ par caractère (Voxtral TTS)
const JV_EMO_FOND = "[emotion=warm]";   // v59 : le ton de fond, posé et souriant, du début à la fin
function jvVoixMistral(){ return /^m:voice_\d+$/.test(CFG.jvVoix || "") && !cvPlein(); }   // au plafond : la voix du téléphone
function jvVoixEnLigne(){ return jvVoixGoogle() || (jvVoixMistral() && !!CFG.mkey); }
function jvExpr(){ return Math.min(5, Math.max(1, Math.round((+CFG.jvExpr || 2.8) * 10) / 10)); }
function jvVoixMCompte(n){
  try {
    const u = LS.get("copilote_mvoix", null), cur = u && u.m === curMonth() ? u.n : 0; LS.set("copilote_mvoix", { m: curMonth(), n: cur + n });
    const m = cvMonth(), usd = n * JV_PRIX_VM; m.usd += usd; m.par = m.par || {}; m.par["voix Mistral"] = (m.par["voix Mistral"] || 0) + usd; cvConsoEcrit(m);
    try { pfNote("voix Mistral", usd, null); } catch (e) {}
  } catch (e) {}
}
function jvVoixMErreur(r){
  const e = r && r.error; if (!e || LS.get("copilote_mverr", "") === ymd(new Date()) + e) return;
  LS.set("copilote_mverr", ymd(new Date()) + e);
  const why = e === "cle_mistral" ? "clé Mistral refusée" : e === "mistral_limit" ? "Mistral saturé" : e === "reseau" ? "pas de réseau" : "Mistral ne répond pas";
  try { toast(`voix Mistral : ${why}, je prends la voix du téléphone`, "", null, 6000); } catch (x) {}
}
if (!CFG.jvRegles58) { const L = (CFG.jvRegles || []).slice(); if (!L.some(r => /vinted/i.test(r.s))) L.push({ s: "Vinted", t: "seulement l'arrivée du colis au point de retrait, avec le code ; pas les autres étapes (expédié, en transit, en cours de livraison)", e: "essentiel", at: Date.now() }); CFG.jvRegles = L; CFG.jvRegles58 = 1; try { saveCfg(); } catch (e) {} }   // v58 : sa règle Vinted du 28/11
if (!CFG.jvExpr59) { if (!CFG.jvExpr || +CFG.jvExpr === 3.5 || +CFG.jvExpr === 3.9) CFG.jvExpr = 2.8; CFG.jvExpr59 = 1; CFG.jvExpr57 = 1; try { saveCfg(); } catch (e) {} }   // v59 : 2,8 par défaut
if (!CFG.jvExpr57) { if (!CFG.jvExpr || +CFG.jvExpr === 3.9) CFG.jvExpr = 3.5; CFG.jvExpr57 = 1; try { saveCfg(); } catch (e) {} }   // v57 : 3,5 par défaut
if (!CFG.jvVoix56) { if (CFG.mkey) { CFG.jvVoix = "m:voice_1788"; CFG.jvParle = true; } CFG.jvVoix56 = 1; try { saveCfg(); } catch (e) {} }   // v56 : David par défaut
/* v60 : la phrase d'attente de David est prête avant la première recherche (une prise, gardée 7 jours) */
setTimeout(() => { try { if (jvVoixMistral() && CFG.mkey && MEM.tok && navigator.onLine !== false && CFG.jvParle !== false) jvVoixAudio(JV_EMO_FOND + " Très bien, je regarde.").catch(() => {}); } catch (e) {} }, 9000);
function jvDire(t, then){
  if (!jvVoixEnLigne() || !MEM.tok || navigator.onLine === false) return jvSecours(jvSansEmo(t), then, "hors ligne");
  let fini = false; const done = () => { if (fini) return; fini = true; if (then) then(); };
  const repli = why => { if (fini) return; fini = true; jvSecours(jvSansEmo(t), then, typeof why === "string" ? why : "Mistral muet"); };
  const voix = CFG.jvVoix.slice(2), mode = CFG.jvStyle ? "style" : "hd", style = mode === "style" ? (CFG.jvStyleTxt || JV_STYLE_DEF) : "";
  const k = [mode, voix, style, t].join("|");
  const joue = src => jvChauffe().then(() => {
    try {
      try { if (JV_AUDIO) JV_AUDIO.pause(); } catch (e) {}
      const a = jvAudioNeuf(src); JV_AUDIO = a; try { jvHaloSon(a); jvSonVu(a); } catch (e) {}
      try { a.preservesPitch = true; a.playbackRate = jvVitesseG(); } catch (e) {}
      a.onended = done; a.onerror = () => repli("son illisible"); a.addEventListener("playing", () => jvVJ("m"), { once: true });
      const p = a.play(); if (p && p.catch) p.catch(() => repli("lecture refusée"));
      setTimeout(done, 6000 + t.length * 110);
    } catch (e) { repli(); }
  });
  if (jvVoixMistral()) { jvVoixAudio(t).then(src => src ? joue(src) : repli("Mistral muet"), () => repli("Mistral muet")); return; }
  if (JV_SONS.has(k)) { joue(JV_SONS.get(k)); return; }
  vFn({ action: "dire", texte: t, voix, mode, style }).then(r => {
    if (r && r.mois) LS.set("copilote_vmois", { m: curMonth(), u: r.mois });
    if (!r || !r.ok || !r.audio) {
      if (r && r.error === "plafond" && LS.get("copilote_vplaf", "") !== ymd(new Date())) { LS.set("copilote_vplaf", ymd(new Date())); toast("plafond du mois atteint pour la voix Google : je reprends celle du téléphone", "", null, 6000); }
      return repli();
    }
    const src = "data:" + (r.mime || "audio/mpeg") + ";base64," + r.audio;
    JV_SONS.set(k, src); if (JV_SONS.size > 30) JV_SONS.delete(JV_SONS.keys().next().value);
    joue(src);
  }, repli);
}
const _jvHush = hush;
hush = function(){ try { jvVoixDebut(); } catch (e) {} try { if (JV_AUDIO) { JV_AUDIO.pause(); JV_AUDIO = null; } } catch (e) {} return _jvHush.apply(this, arguments); };   // lot 20 : les phrases en attente se taisent aussi
$("cvDiscretChk").onchange = () => { CFG.jvDiscret = $("cvDiscretChk").checked; saveCfg(); if (CFG.jvDiscret) { try { hush(); } catch (e) {} } };
$("cvDiscretAutoChk").onchange = () => { CFG.jvDiscretAuto = $("cvDiscretAutoChk").checked; saveCfg(); };

/* ---------- lot 8 : son nom à l'écran, sa voix ---------- */
let JV_NOM_AFF = "Nestor";
const jvEscRx = s => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
function jvNomDom(){
  const n = jvNom(), T = jvTitre();
  /* le sigle en titre (onglet, pied de page, titre de la page) */
  document.querySelectorAll("[data-jvtitre]").forEach(e => { if (e.textContent !== T) e.textContent = T; });
  if (document.title !== T) document.title = T;
  /* on ne remplace que les anciens noms : réécrire un texte identique relancerait l'observateur sans fin */
  const old = [...new Set(["Jarvis", "Nestor", JV_NOM_AFF])].filter(x => x && x !== n && !n.includes(x));   // « Nestor 2 » ne boucle plus
  JV_NOM_AFF = n;
  if (!old.length) return;
  const src = `(?<![\\p{L}])(?:${old.map(jvEscRx).join("|")})(?![\\p{L}])`, has = new RegExp(src, "u"), rx = new RegExp(src, "gu");
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), hits = []; let t;
  while ((t = w.nextNode())) { const p = t.parentNode && t.parentNode.nodeName; if (p !== "SCRIPT" && p !== "STYLE" && p !== "TEXTAREA" && has.test(t.nodeValue)) hits.push(t); }
  hits.forEach(x => { const v = x.nodeValue.replace(rx, n); if (v !== x.nodeValue) x.nodeValue = v; });
  document.querySelectorAll("[placeholder]").forEach(e => { if (has.test(e.placeholder)) e.placeholder = e.placeholder.replace(rx, n); });
  document.querySelectorAll("[aria-label]").forEach(e => { const a = e.getAttribute("aria-label"); if (has.test(a)) e.setAttribute("aria-label", a.replace(rx, n)); });
}
/* ce qui change ensuite (bandeaux, listes, bulles) : on ne relit que les nœuds ajoutés ou modifiés, pas toute la page */
function jvNomNoeuds(recs){
  const n = jvNom(), old = [...new Set(["Jarvis", "Nestor", JV_NOM_AFF])].filter(x => x && x !== n && !n.includes(x));
  if (!old.length) return;
  const rx = new RegExp(`(?<![\\p{L}])(?:${old.map(jvEscRx).join("|")})(?![\\p{L}])`, "gu");
  const fix = t => { const p = t.parentNode && t.parentNode.nodeName; if (p === "SCRIPT" || p === "STYLE" || p === "TEXTAREA") return; rx.lastIndex = 0; const v = t.nodeValue.replace(rx, n); if (v !== t.nodeValue) t.nodeValue = v; };
  for (const m of recs) {
    const L = m.type === "characterData" ? [m.target] : [...m.addedNodes];
    for (const x of L) {
      if (x.nodeType === 3) fix(x);
      else if (x.nodeType === 1) { const w = document.createTreeWalker(x, NodeFilter.SHOW_TEXT); let t; while ((t = w.nextNode())) fix(t); }
    }
  }
}
try { new MutationObserver(recs => { try { jvNomNoeuds(recs); } catch (e) {} }).observe(document.body, { childList: true, subtree: true, characterData: true }); } catch (e) {}
setTimeout(jvNomDom, 300);
/* message d'erreur court et compréhensible (le texte brut de Google est long et en anglais) */
function jvVoixErreur(r){
  if (!r || !r.error || r.error === "reseau") return "";
  if (r.error === "config") return "voix Google : pas encore branchée (secret GOOGLE_TTS_SA dans Supabase)";
  const d = String(r.detail || "");
  if (/has not been used|is disabled|SERVICE_DISABLED/i.test(d)) return "voix Google : active « Cloud Text-to-Speech API » dans Google Cloud, puis attends 5 minutes";
  if (/permission|PERMISSION_DENIED|403/i.test(d) || r.status === 403) return "voix Google : le compte de service n'a pas le bon rôle (aiplatform.user)";
  if (/billing/i.test(d)) return "voix Google : la facturation n'est pas activée sur le projet";
  if (r.error === "plafond") return "voix Google : plafond du mois atteint";
  return "voix Google : refus de Google (" + (d.split(/[.:]/)[0] || r.status || "?").slice(0, 80) + ")";
}
async function jvVoixListe(){
  const sel = $("cvVoix"), st = $("cvVoixSt"); if (!sel) return;
  let L = []; st.textContent = "";
  try {
    if (NATIVE) {
      if ((await jvNative()) >= 7) { const r = await tn("voices"); L = ((r && r.voices) || []).map(v => ({ id: v.name, net: !!v.network, off: !!v.notInstalled })); }
      else st.textContent = "pour choisir sa voix : nouvelle version de l'appli (réglages → chercher une mise à jour)";
    } else if ("speechSynthesis" in window) L = speechSynthesis.getVoices().filter(v => /^fr/i.test(v.lang)).map(v => ({ id: v.name, net: false, off: false }));
  } catch (e) {}
  L.sort((a, b) => (a.off - b.off) || (a.net - b.net) || a.id.localeCompare(b.id));
  const court = id => id.replace(/^fr[-_]fr[-_]x[-_]/i, "").replace(/[-_](local|network)$/i, "");
  let GV = [], gInfo = "";
  if (MEM.tok) {
    const c = LS.get("copilote_gvoix", null);
    if (c && c.at > Date.now() - 864e5 && Array.isArray(c.v) && c.v.length) GV = c.v;
    else { const r = await vFn({ action: "voix" }); if (r && r.ok && Array.isArray(r.voix)) { GV = r.voix; LS.set("copilote_gvoix", { at: Date.now(), v: GV }); } else gInfo = jvVoixErreur(r); }
  }
  const gOpts = GV.slice().sort((a, b) => (a.genre === "homme" ? 0 : 1) - (b.genre === "homme" ? 0 : 1) || a.nom.localeCompare(b.nom))
    .map(v => `<option value="g:${esc(v.nom)}">${esc(v.nom.replace(/^fr-FR-Chirp3-HD-/, ""))} · ${v.genre} · Google</option>`).join("");
  const mOpts = CFG.mkey ? JV_VOIX_M.map(([id, n]) => `<option value="m:${id}">${esc(n)} · Mistral</option>`).join("") : "";
  sel.innerHTML = `<option value="">voix par défaut du téléphone</option>`
    + (mOpts ? `<optgroup label="Voix Mistral (accent anglais, elles lisent le français)">${mOpts}</optgroup>` : "")
    + (gOpts ? `<optgroup label="Voix Google (en ligne, naturelles)">${gOpts}</optgroup>` : "")
    + (L.length ? `<optgroup label="Voix du téléphone">` + L.map((v, k) => `<option value="${esc(v.id)}">voix ${k + 1} (${esc(court(v.id))})${v.net ? " · en ligne" : ""}${v.off ? " · à télécharger" : ""}</option>`).join("") + `</optgroup>` : "");
  sel.value = CFG.jvVoix || "";
  const u = LS.get("copilote_vmois", null), um = u && u.m === curMonth() ? u.u : null;
  const mv = LS.get("copilote_mvoix", null), mn = mv && mv.m === curMonth() ? mv.n : 0;
  if (jvVoixMistral()) { st.textContent = CFG.mkey ? `voix Mistral ce mois : ${mn.toLocaleString("fr-FR")} caractères (≈ ${cvMoney(mn * JV_PRIX_VM)})` : "les voix Mistral ont besoin de ta clé Mistral (réglages → dictée)"; return; }
  st.textContent = gInfo || (jvVoixGoogle() && um ? `voix Google ce mois : ${(um.hd || 0).toLocaleString("fr-FR")} caractères${um.style ? " + " + um.style.toLocaleString("fr-FR") + " en style Jarvis" : ""}` : (GV.length || L.length) && !CFG.jvVoix ? "écoute-les une par une et garde la voix d'homme qui te plaît" : "");
}
function jvVoixSave(){ CFG.jvVoix = $("cvVoix").value; CFG.jvPitch = +$("cvPitch").value || 1; CFG.jvRate = +$("cvRate").value || 1.05; CFG.jvExpr = +$("cvExpr").value || 2.8; CFG.jvStyle = $("cvStyleChk").checked; CFG.jvStyleTxt = $("cvStyleTxt").value.trim() || JV_STYLE_DEF; saveCfg(); $("cvStyleBox").style.display = jvVoixGoogle() ? "" : "none"; $("cvExprBox").style.display = jvVoixMistral() ? "flex" : "none"; $("cvPitch").parentElement.style.display = jvVoixMistral() ? "none" : "flex"; try { jvVoixListe(); } catch (e) {} }
function paintVoix(){
  $("cvNom").value = jvNom(); $("cvPitch").value = CFG.jvPitch || 1; $("cvRate").value = CFG.jvRate || 1.05; $("cvParleChk").checked = CFG.jvParle !== false; $("cvViteChk").checked = CFG.jvVoixVite !== false;
  $("cvDiscretChk").checked = !!CFG.jvDiscret; $("cvDiscretAutoChk").checked = CFG.jvDiscretAuto !== false;
  $("cvStyleChk").checked = !!CFG.jvStyle; $("cvStyleTxt").value = CFG.jvStyleTxt || JV_STYLE_DEF; $("cvStyleBox").style.display = jvVoixGoogle() ? "" : "none";
  $("cvExpr").value = jvExpr(); $("cvExprBox").style.display = jvVoixMistral() ? "flex" : "none"; $("cvPitch").parentElement.style.display = jvVoixMistral() ? "none" : "flex";
  jvVoixListe();
}
$("cvNom").onchange = () => { CFG.jvNom = $("cvNom").value.trim() || "Nestor"; saveCfg(); jvNomDom(); toast(`désormais, je m'appelle ${jvNom()}`); };
["cvVoix", "cvPitch", "cvRate", "cvExpr", "cvStyleChk", "cvStyleTxt"].forEach(id => $(id).onchange = jvVoixSave);
$("cvParleChk").onchange = () => { CFG.jvParle = $("cvParleChk").checked; saveCfg(); };
$("cvViteChk").onchange = () => { CFG.jvVoixVite = $("cvViteChk").checked; saveCfg(); };   // lot 38
$("cvVoixTest").onclick = () => { jvVoixSave(); jvVcVide(); try { hush(); } catch (e) {} jvDire(`Bonsoir${tuPre() ? " " + tuPre() : ""}. Ici ${jvNom()}. Ton bus passe à 18 heures 45 : je te laisse le temps de retrouver tes clés.`); };
const _jvOpenEdit = openEdit;
openEdit = function(it){ const r = _jvOpenEdit.apply(this, arguments); const b = $("eSpace"); if (b) b.textContent = "→ " + jvAutre(); return r; };
$("cvAlChk").onchange = async () => {
  CFG.jvAlertes = $("cvAlChk").checked; saveCfg();
  if (CFG.jvAlertes && (await jvNative()) >= 6) { const s = await jvAlertesState(); if (!s.ok) await tn("locAsk"); }
  paintLieux(); jvGeoSync();
};
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "visible" && MEM.key) { jvGeoSync(); if (regVu("memoire")) paintLieux(); } });
$("fiche").addEventListener("click", e => { if (e.target.closest("#fiWaze") && typeof FICHE !== "undefined" && FICHE && FICHE.it) jvWaze(FICHE.it.place); });
$("cvImpFile").onclick = () => $("cvImpIn").click();
$("cvImpIn").onchange = async e => { const f = e.target.files && e.target.files[0]; e.target.value = ""; if (!f) return; try { $("cvImpTxt").value = await f.text(); impRead(); } catch (err) { toast("fichier illisible"); } };
$("cvImpGo").onclick = impRead;
$("cvCapIn").onchange = () => { CFG.cvCap = Math.min(200, Math.max(1, Math.round(+$("cvCapIn").value) || 2)); saveCfg(); const m = cvMonth(); delete m.dit80; delete m.dit100; cvConsoEcrit(m); paintMem(); };
$("cvLockBtn").onclick = async () => { const b = $("cvLockBtn"); if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; return; } await memLock(); cvLockUI(); };
setTimeout(() => { memUnlock().then(ok => { if (ok) { memSync(); jvGeoSync(); } }).catch(() => {}).finally(() => setTimeout(jvJournalier, 3000)); }, 2500);
setInterval(jvJournalier, 30 * 60000);
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => { try { jvRelancesAuto(); } catch (e) {} }, 2500); });


/* ---------- lot 21 : branchements (messages, cercle, agenda, voix) ---------- */
// toutes les annulations passent par le bouton « annuler » d'un message en bas d'écran
const _jvToast21 = toast;
toast = function(msg, btn, fn, ms){
  if (typeof fn === "function" && /^annuler$/i.test(String(btn || ""))) { const f = fn; fn = function(){ jvFriction("annulé", msg); return f.apply(this, arguments); }; }
  return _jvToast21(msg, btn, fn, ms);
};
const _jvCapture21 = capture;
capture = async function(text, src, kind, ctx){
  const m = !kind && !(ctx && (ctx.reprise || ctx.cr)) && typeof text === "string" ? JV_CAD_RX.exec(text) : null;
  if (m && MEM.key) {
    const r = await toolCadeauNoter({ personne: m[1], idee: m[2] });
    if (r && r.ok) {
      try { idle(); flashOk(); vib(18); } catch (e) {}
      toast(r.deja ? `idée déjà notée pour ${m[1].trim()}` : `idée cadeau notée pour ${m[1].trim()} · elle ressortira avant son anniversaire`, "", null, 6000);
      try { if (src === "voix" && shouldSpeak()) speak(`Noté : ${m[2].trim()} pour ${m[1].trim()}.`); } catch (e) {}
      return true;
    }
  }
  return _jvCapture21.apply(this, arguments);
};
const _jvCalSync21 = calSync;
calSync = function(it){ try { jvLieuInconnu(it); } catch (e) {} return _jvCalSync21(it); };


/* ---------- écouteurs (appui long) et assistant du téléphone : Nestor écoute, mains libres ---------- */
let JV_ASSIST = null, JV_PARLE = 0;
const _jvSpeak21 = speak;
speak = function(t, then){
  try { t = jvSansMd(t); } catch (e) {}
  JV_PARLE++; let f = false;
  const fin = () => { if (!f) { f = true; JV_PARLE = Math.max(0, JV_PARLE - 1); } if (then) then(); };
  try { return _jvSpeak21(t, fin); } catch (e) { fin(); }
};
function jvBip(){
  try {
    const C = window.AudioContext || window.webkitAudioContext; if (!C) return;
    const c = jvBip.c || (jvBip.c = new C()); if (c.state === "suspended" && c.resume) c.resume();
    const o = c.createOscillator(), g = c.createGain(), t = c.currentTime;
    o.frequency.value = 880; g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.25, t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.18);
    o.connect(g); g.connect(c.destination); o.start(t); o.stop(t + 0.2);
  } catch (e) {}
}
/* écran verrouillé : rien de sa liste ne s'affiche, seulement Nestor et son cercle vivant (v66) —
   le même anneau de points que l'accueil : il bat avec ta voix, tourne quand il réfléchit, suit sa voix quand il répond. Aucun texte lisible. */
let JV_VOILE_RAF = 0, JV_VOILE_NIV = 0, JV_VOILE_MIC = 0;
function jvVoile(on){
  let v = $("jvVoile");
  if (on && !v) {
    const st = document.createElement("style");
    st.textContent = "#jvVoile{position:fixed;inset:0;z-index:2147483000;background:#0b0f14;color:#cfd6dd;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:18px;font-size:15px;letter-spacing:.08em}#jvVoile>*{transition:opacity .6s}#jvVoile.fondu>*{opacity:0}#jvVoile .n{font-size:22px;letter-spacing:.32em;color:#d69e3a}#jvVoileAn{position:relative;width:min(82vw,360px);height:min(82vw,360px)}#jvVoileCv{position:absolute;inset:0;width:100%;height:100%}#jvVoileAn .h-svg{position:absolute;inset:0;width:100%;height:100%}#jvVoileAn .h-svg .g{transform-box:fill-box;transform-origin:center}#jvVoileAn.const .h-svg,#jvVoileAn:not(.const) #jvVoileCv{display:none}#jvVoileS{min-height:1.4em;color:#8fa3ad}";
    document.head.appendChild(st);
    v = document.createElement("div"); v.id = "jvVoile"; v.innerHTML = `<div class="n">N.E.S.T.O.R.</div><div id="jvVoileAn" aria-hidden="true"><canvas id="jvVoileCv"></canvas>${jvHaloSvg()}</div><div id="jvVoileS">je t'écoute…</div>`;
    document.body.appendChild(v);
    // le niveau du micro fait battre les points (déjà branché si le halo a servi ; sans danger en double)
    try { if (!jvVoile.mic && typeof TN !== "undefined" && TN && TN.addListener) { jvVoile.mic = true; TN.addListener("srNiveau", e => jvHaloMic(e && e.rms)); } } catch (e) {}
  }
  if (v) { v.classList.remove("fondu"); v.style.display = on ? "flex" : "none"; if (on) jvVoileAnime(); }
  document.body.classList.toggle("verrou", !!on);
}
function jvVoileAnime(){
  if (JV_VOILE_RAF) return;
  const N = [...document.querySelectorAll("#jvVoileAn .n .g")], lv = N.map(() => 0), t0 = performance.now();
  const tour = now => {
    const v = $("jvVoile"), an = $("jvVoileAn"), cv = $("jvVoileCv");
    if (!v || !an || v.style.display === "none") { JV_VOILE_RAF = 0; if (!JV_BULLE) { window.JV_NIV = 0; try { $("ring").classList.remove("parle"); } catch (e) {} } return; }
    const t = now - t0, audio = !!(JV_AUDIO && !JV_AUDIO.paused && !JV_AUDIO.ended);
    const parle = audio || !!JV_VQ.joue || JV_PARLE > 0, ecoute = typeof listening !== "undefined" && listening;
    let niv = 0;
    if (parle && !ecoute) { const e = audio && JV_AUDIO._env; niv = e ? (e[Math.min(e.length - 1, Math.max(0, Math.floor((JV_AUDIO.currentTime || 0) / 0.04)))] || 0) : Math.max(0, 0.35 + 0.32 * Math.sin(t / 110) * Math.sin(t / 370)); }
    JV_VOILE_NIV = JV_VOILE_NIV * 0.7 + niv * 0.3;
    if (!JV_BULLE) { window.JV_NIV = JV_VOILE_NIV; try { $("ring").classList.toggle("parle", parle && !ecoute); } catch (e) {} }   // la constellation de l'accueil suit sa voix
    const cst = isConst(); an.classList.toggle("const", cst);
    if (cst) {
      try {
        const dpr = Math.min(3, window.devicePixelRatio || 1), W = Math.round((an.clientWidth || 340) * dpr);
        if (cv.width !== W) { cv.width = W; cv.height = W; }
        const c = cv.getContext("2d"); c.clearRect(0, 0, W, W); c.drawImage(CV, 0, 0, CV.width, CV.height, 0, 0, W, W);
      } catch (e) {}
    } else {
      const m = ecoute ? Math.max(now - JV_HALO_MIC.t < 260 ? JV_HALO_MIC.v : 0, typeof kickT !== "undefined" ? Math.max(0, 1 - (now - kickT) / 320) * 0.8 : 0) : 0;
      JV_VOILE_MIC = JV_VOILE_MIC * 0.75 + m * 0.25;
      const pense = !ecoute && !parle && ($("ring").classList.contains("think") || !!(JV && JV.busy)), tete = ((t / 1500) * 360) % 360, n = N.length;
      for (let i = 0; i < n; i++) {
        let x = 0;
        if (pense) { const d = (tete - i * 360 / n + 720) % 360; x = d < 100 ? 1 - d / 100 : 0; }
        else if (parle) x = JV_VOILE_NIV * (0.6 + 0.4 * Math.sin(t / 120 + i * 1.3));
        else if (ecoute) x = JV_VOILE_MIC * (0.65 + 0.35 * Math.sin(t / 140 + i * 0.8));
        else x = 0.15 + 0.1 * Math.sin(t / 900 + i);
        lv[i] = lv[i] * 0.6 + x * 0.4; const s2 = N[i].style; s2.transform = `scale(${(1 + lv[i] * 1.9).toFixed(3)})`; s2.opacity = (0.35 + lv[i] * 0.65).toFixed(3);
      }
    }
    JV_VOILE_RAF = requestAnimationFrame(tour);
  };
  JV_VOILE_RAF = requestAnimationFrame(tour);
}
document.addEventListener("visibilitychange", () => { try { if (document.visibilityState === "visible" && !JV_ASSIST) { const v = $("jvVoile"); if (v && v.style.display !== "none") jvVoile(false); } } catch (e) {} });   // voile oublié après une séance : il tombe au retour
/* la sortie douce : le cercle et son nom s'éteignent, le fond reste noir, puis l'écran retourne au verrouillage */
async function jvVoileFondu(){ const v = $("jvVoile"); if (!v || v.style.display === "none") return; v.classList.add("fondu"); await new Promise(r => setTimeout(r, 650)); }
const jvAssistOccupe = () => listening || typing || $("ring").classList.contains("think") || !!(JV && JV.busy) || JV_PARLE > 0 || !!JV_VQ.joue || !!(JV_AUDIO && !JV_AUDIO.paused && !JV_AUDIO.ended);
async function jvAssistant(d){
  d = d || {};
  if (JV_ASSIST) { if (listening) { try { validate(); } catch (e) {} } return; }   // deuxième appui : il a fini de parler
  const a = JV_ASSIST = { verrou: !!d.verrou, t0: Date.now(), mic: false, vues: JV.view.length };
  if (a.verrou) {
    jvVoile(true);
    try { await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r))); } catch (e) {}
    try { tn("voileOk"); } catch (e) {}   // le téléphone ne montre la page qu'une fois le voile posé
  }
  try { document.querySelectorAll(".sheet.show").forEach(s => s.classList.remove("show")); } catch (e) {}
  try { hush(); } catch (e) {}
  if ((await jvNative()) >= 14) { try { const r = await tn("micCasque", { on: true }); a.mic = a.micOuvert = !!(r && r.ok); } catch (e) {} }   // lot 50 : a.mic = les écouteurs ont un micro ; a.micOuvert = ils sont en mode appel
  if (a.mic) await new Promise(r => setTimeout(r, 600));   // le temps que le micro des écouteurs s'ouvre
  jvBip();
  for (let k = 0; k < 8 && !listening; k++) { const g0 = MIC_GEN; try { startListen({ auto: true, noSpeech: 8000 }); } catch (e) {} if (MIC_GEN !== g0) break; if (!listening) await new Promise(r => setTimeout(r, 400)); }   // une écoute lancée n'est plus relancée par-dessus
  jvAssistSuivi(a);
}
async function jvAssistSuivi(a){
  let calme = 0, tick = 0, sansEcoute = 0;
  try { while (JV_ASSIST === a && Date.now() - a.t0 < 150000) {
    await new Promise(r => setTimeout(r, 500)); tick++;
    // lot 50 : sa phrase est captée → les écouteurs quittent le mode appel (Nestor parle et la musique revient en bonne qualité)
    sansEcoute = listening ? 0 : sansEcoute + 1;
    if (a.micOuvert && !a.ouvrant && sansEcoute >= 2) { a.micOuvert = false; try { await tn("micCasque", { on: false }); } catch (e) {} }
    const occ = jvAssistOccupe() || (a.ouvrant && Date.now() - a.ouvrant < 3000);
    const s = $("jvVoileS"); if (s) s.textContent = listening ? "je t'écoute…" : $("ring").classList.contains("think") || (JV && JV.busy) ? "un instant…" : occ ? "…" : "";
    if (a.verrou && tick % 3 === 0 && NATIVE) { try { const v = await tn("verrou"); if (v && v.verrou === false) { a.verrou = false; jvVoile(false); } } catch (e) {} }   // déverrouillé entre-temps : il voit tout
    calme = occ ? 0 : calme + 1;
    if (calme >= 5 && Date.now() - a.t0 > 2500) break;
  } } catch (e) {}   // lot 50 : quoi qu'il arrive, la fin de l'échange rend les écouteurs
  await jvAssistFin(a);
}
async function jvAssistFin(a){
  if (JV_ASSIST !== a) return;
  if (a.mic) { a.micOuvert = false; try { await tn("micCasque", { on: false }); } catch (e) {} }
  if (a.verrou) {
    // une proposition à valider (message, mail…) : elle attend qu'il déverrouille
    const attend = JV.view.slice(a.vues).some(v => v.r === "p" && !v.st && !JV_AUTO.has(v.k));
    if (attend) {
      await new Promise(r => { try { speak("Une proposition t'attend. Déverrouille pour la valider.", r); } catch (e) { r(); } setTimeout(r, 8000); });
      try { const u = await tn("deverrouiller"); if (u && u.ok) { JV_ASSIST = null; jvVoile(false); try { await tn("finVerrou", { fond: false }); } catch (e) {} try { openConv(); } catch (e) {} return; } } catch (e) {}
    }
    await jvVoileFondu();
    try { if (JV_BULLE) jvBulleFerme(false); } catch (e) {} try { hide(); tiroirFerme(); } catch (e) {}   // lot 48 : en rouvrant l'appli, il retrouve l'accueil
    try { await tn("finVerrou", { fond: true }); } catch (e) {}
    jvVoile(false);   // une fois l'appli repartie derrière le verrouillage : rien de la liste n'a pu apparaître
  }
  JV_ASSIST = null;
}
/* lot 2 (15/12) · téléphone verrouillé (appui long) : ses messages et ses mails ne se lisent qu'une fois déverrouillé.
   Agenda, tâches, météo, musique, maison restent libres (en voiture). */
const jvVerrouille = () => !!(JV_ASSIST && JV_ASSIST.verrou);
for (const k of ["derniers_messages", "mails", "lire_mail"]) { const f = JV_LOCAL[k]; if (f) JV_LOCAL[k] = async function(){ if (jvVerrouille()) return { info: "Téléphone verrouillé : ses messages et ses mails ne se lisent qu'une fois déverrouillé. Dis-le-lui en une phrase." }; return f.apply(this, arguments); }; }
{ const f = jvEtatMessages; jvEtatMessages = async function(){ return jvVerrouille() ? ["(téléphone verrouillé : ses messages ne se lisent qu'une fois déverrouillé)"] : f.apply(this, arguments); }; }


/* ======================================================================
   lot 34 · les coulisses : l'aiguilleur, le secrétaire, la boîte noire, le chrono, le rapport technique du dimanche
   Un seul Nestor : chaque spécialiste a la même voix, les mêmes consignes, les mêmes souvenirs et le même fil de conversation.
   L'aiguilleur trie sur le téléphone ; le petit modèle n'est consulté qu'en cas de doute ; un seul passage de main.
   ====================================================================== */
var JV_SR_DER = 0, JV_ECOUTE = null, JV_ROUTE = null, JV_ROUTE_DER = null, JV_CACHE_R = 2, JV_RATE_ATT = null, JV_SRC34 = "";
const JV_BN_LS = "copilote_bn";
const JV_HAIKU = "claude-haiku-5-5";
const JV_AGENTS = {
  majordome: { nom: "majordome", model: null, outils: null, role: "conversation, conseils, actions" },
  secretaire: { nom: "secrétaire", model: JV_HAIKU, role: "tâches, rappels, agenda",
    outils: ["noter", "taches", "modifier_tache", "agenda", "proposer_rappel", "proposer_rappel_lieu", "proposer_courses", "proposer_lieu", "proposer_souvenir", "chercher_souvenirs", "chercher_contact", "noter_idee_cadeau", "idees_cadeaux", "regler_reveil", "couper_reveil", "lancer_minuteur", "retenir_mot", "regle_tri", "noter_evolution"] }
};
const jvAgentActif = k => !!JV_AGENTS[k] && (!JV_AGENTS[k].actif || JV_AGENTS[k].actif());
function jvAgent(k, pq, tri){ const a = JV_AGENTS[k] || JV_AGENTS.majordome; return { ag: JV_AGENTS[k] ? k : "majordome", nom: a.nom, model: a.model, outils: a.outils ? new Set(a.outils) : null, effort: a.effort || null, pq: pq || "", tri: tri || 0 }; }
const jvRouteAutre = () => JV_ROUTE && JV_ROUTE.model && JV_ROUTE.model !== CV_MODEL ? JV_ROUTE : null;
function jvOutilsRoute(){ const T = jvOutils(), o = JV_ROUTE && JV_ROUTE.outils; if (!o) return T; const L = T.filter(t => o.has(t.name)); return L.length ? L : T; }
const jvModeleCourt = m => /haiku/.test(m || "") ? "haiku" : /sonnet/.test(m || "") ? "sonnet" : /opus/.test(m || "") ? "opus" : /fable/.test(m || "") ? "fable" : String(m || "");
const jvNorm34 = t => cvNorm(String(t || "")).replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();   // apostrophes comprises : « qu'est-ce » → « qu est ce »

/* ---------- l'aiguilleur : le tri sur le téléphone ---------- */
const JV_TRI = {
  q: /^(?:(?:et|mais|alors|au fait|dis moi|dis|bon|ok|euh) )*(?:est ce qu|qu est ce|qu est ce|comment|pourquoi|combien|quel|quelle|quels|quelles|qui |ou est|ou sont|ou en|quand est ce|a quelle heure|c est quoi|c est qui|tu (?:penses|crois|sais|connais|peux me dire|pourrais|as vu|en penses|me conseilles|ferais|preferes)|que (?:penses|ferais|dois je|faire|me conseilles)|explique|raconte|conseille|aide moi a|ton avis|j aimerais savoir|je me demande|y a t il|est il|est elle|il fait|ca va)/,
  emo: /\b(?:je suis (?:fatigue|creve|epuise|stresse|deprime|triste|en colere|perdu|demotive|deborde|a bout|las)|j en ai marre|j ai pas le moral|je n ai pas le moral|je n en peux plus|j ai besoin de parler|motive moi|je procrastine|je n y arrive pas|j y arrive pas|je galere|ca me saoule|je doute|je stresse)\b/,
  salut: /^(?:bonjour|salut|bonsoir|coucou|merci|bonne nuit|bonne journee|hello|hey|ok merci|super merci|parfait|top|genial|bravo)\b/,
  act: /^(?:appelle|rappelle (?!moi|toi|nous)|telephone a|envoie|ecris|lis|lance|ouvre|cherche|trouve|montre|donne moi|fais moi|prepare moi|redige|allume|eteins|baisse|monte|traduis|resume|calcule|joue|regle le chauffage|mets le chauffage|ignore|retiens|souviens toi|oublie (?!pas)|apprends|augmente ton|diminue ton|baisse ton|sois plus|sois moins|arrete de|ne me (?:parle|dis))/,
  conseil: /\b(?:tu (?:penses|crois|me conseilles|ferais quoi)|ton avis|je devrais|vaut il mieux|vaut mieux|qu en penses tu)\b/,
  agenda: /\b(?:qu est ce que j ai|j ai quoi|j ai quelque chose|mon agenda|mes rendez vous|mes rdv|mes taches|ma liste|mes rappels|qu est ce qui m attend|suis je libre|je suis libre|mon programme)\b/,
  s: [/^(?:rappelle moi|rappelle toi|rappelle nous|pense a|pensez a|penser a|n oublie pas|noublie pas|faut pas oublier|il ne faut pas oublier|note|notes|note moi|ajoute|rajoute|inscris|programme|planifie|prends note|prend note|il faut que je|il faut que j |je dois|faut que je|faut que j |a faire|tache|memo|idee|depense|reveille moi|minuteur|mets (?:moi )?(?:un |une )?(?:rappel|rdv|rendez vous|tache|alarme|reveil)|mets .{1,40} (?:sur|dans) (?:la|ma) liste)\b/,
      /^(?:acheter|appeler|rappeler|envoyer|commander|payer|prendre|passer|reserver|ecrire|repondre|relancer|verifier|preparer|faire|aller|recuperer|deposer|chercher|ramener|emmener|nettoyer|ranger|reparer|changer|installer|contacter|telephoner|imprimer|signer|renouveler|resilier|demander|finir|terminer|confirmer|valider|planifier|organiser|regler|laver|sortir|donner|rendre|porter|amener)\b/,
      /\b(?:c est fait|c est regle|j ai (?:fini|fait|appele|envoye|paye|commande|achete|recupere|depose|termine|reserve|rappele)|coche|decoche|decale|deplace|reporte|supprime|efface)\b/],
  quand: /\b(?:demain|apres demain|ce soir|ce matin|cet apres midi|cette semaine|la semaine prochaine|le mois prochain|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|dans (?:une|deux|trois|\d+) (?:heure|minute|jour|semaine|mois)s?|a \d{1,2} ?h|\d{1,2} ?h(?: ?\d{2})?\b|le \d{1,2}\b|avant (?:midi|ce soir|vendredi|lundi))/,
  rdv: /\b(?:rendez vous|rdv|reunion|dentiste|medecin|kine|ophtalmo|garage|controle technique|courses|liste de courses|pharmacie|coiffeur|anniversaire)\b/
};
function jvTriLocal(text){
  const brut = String(text || "").trim(), n = jvNorm34(brut), mots = n ? n.split(" ").length : 0;
  let q = 0, s = 0; const sig = [];
  if (/\?\s*$/.test(brut)) { q += 3; sig.push("?"); }
  if (JV_TRI.q.test(n)) { q += 3; sig.push("question"); }
  const qq = q;   // le « ? » et la tournure de question, rien d'autre
  if (JV_TRI.emo.test(n)) { q += 4; sig.push("émotion"); }
  if (JV_TRI.salut.test(n) && mots <= 6) { q += 2; sig.push("politesse"); }
  if (JV_TRI.act.test(n)) { q += 2; sig.push("action"); }
  if (JV_TRI.conseil.test(n)) { q += 5; sig.push("conseil"); }
  if (JV_TRI.agenda.test(n)) { s += 6; q -= qq; sig.push("agenda"); }   // « qu'est-ce que j'ai demain ? » : une question pour le secrétaire
  const n2 = n.replace(/^(?:(?:bon|alors|euh|ok|et|donc|puis|ensuite|aussi|demain|apres demain|ce soir|ce matin|aujourd hui|tout a l heure|cet apres midi|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|matin|soir) )+/, "");   // « bon alors demain, il faut que… »
  if (JV_TRI.s.some(r => r.test(n) || r.test(n2))) { s += 3; sig.push("tâche"); }
  if (JV_TRI.quand.test(n)) { s += 1; sig.push("date"); }
  if (JV_TRI.rdv.test(n)) { s += 1; sig.push("rdv"); }
  for (const k of Object.keys(JV_TRI_PLUS)) { const p = JV_TRI_PLUS[k]; if (jvAgentActif(k) && p.rx.test(n)) { sig.push(k); return { q, s, sig, mots, n, spe: k, sp: p.poids }; } }
  return { q, s, sig, mots, n };
}
const JV_TRI_PLUS = {};   // lot 35 : les autres spécialistes y déclarent leurs signaux
function jvTriDecide(T){
  if (T.spe && T.sp >= 3 && T.s < 6) return { ag: T.spe, sur: .9 };
  if (T.spe) return { ag: null, sur: 0 };
  const d = T.s - T.q;
  if (T.s >= 2 && T.q === 0) return { ag: "secretaire", sur: 1 };
  if (T.q >= 1 && T.s === 0) return { ag: "majordome", sur: 1 };
  if (d >= 3) return { ag: "secretaire", sur: .8 };
  if (d <= -3) return { ag: "majordome", sur: .8 };
  if (!T.s && !T.q) return T.mots <= 3 ? { ag: "majordome", sur: .6 } : { ag: null, sur: 0 };
  return { ag: null, sur: 0 };
}
/* il répond à une question que le spécialiste vient de lui poser : la suite reste chez lui */
function jvTriSuite(){
  const d = JV_ROUTE_DER; if (!d || Date.now() - d.at > 3 * 60000) return null;
  for (let i = JV.view.length - 2; i >= 0; i--) { const v = JV.view[i]; if (v.r === "u") return null; if (v.r === "a") return /\?\s*\**\s*$/.test(String(v.t || "")) ? d.ag : null; }
  return null;
}
/* une suite simple (acquiescement, question courte sur ses tâches ou son agenda, chose à noter) : le secrétaire suffit, avec le même fil.
   Émotion, conseil, plusieurs étapes, « à fond », outil qu'il n'a pas, ou le moindre doute : le majordome. */
const JV_SUITE_MERCI = /^(?:(?:ok|oui|non) )?(?:merci(?: beaucoup| bien)?|parfait|super|tres bien|nickel|top|genial|c est bon|ca marche|entendu)(?: (?:merci|nestor|jarvis))?$/;
const JV_SUITE_OUI = /^(?:oui|ouais|non|ok|d accord|vas y|oui vas y|oui merci|non merci|pas la peine|laisse tomber)$/;
const JV_SUITE_RANGE = /\b(?:note|noter|ajoute|ajouter|rappel|rappelle|tache|agenda|liste|coche|deplace|reporte|programme|reveil|minuteur)\b/;   // ce que proposait sa question
const JV_SUITE_LOURD = /\b(?:mail|mails|courriel|message|messages|texto|sms|envoie|envoyer|envoi|reponds|repondre|redige|ecris|brief|bilan|analyse|conseil|conseilles|avis|penses|cherche|recherche|web|internet|chauffage|lampe|lumiere|sante|sommeil|pourquoi|comment|explique|compare|aide|aider|parler|puis|ensuite|et aussi|a fond|reflechis|reflechir)\b/;
const jvGrave = n => JV_TRI.emo.test(n) || JV_TRI.conseil.test(n) || (typeof JV_FOND_RX !== "undefined" && JV_FOND_RX.test(n));
function jvSuiteSimple(text){
  const d = JV_ROUTE_DER; if (!d || d.lourd || Date.now() - d.at > 3 * 60000 || !jvAgentActif("secretaire")) return false;
  const n = jvNorm34(text), mots = n ? n.split(" ").length : 0;
  if (!n || mots > 10 || jvGrave(n) || JV_SUITE_LOURD.test(n)) return false;
  if (JV_SUITE_MERCI.test(n)) return true;
  let q = ""; for (let i = JV.view.length - 1; i >= 0; i--) if (JV.view[i].r === "a") { q = String(JV.view[i].t || ""); break; }
  if (!/\?\s*\**\s*$/.test(q)) return false;
  const qn = jvNorm34(q);
  if (JV_SUITE_OUI.test(n)) return JV_SUITE_RANGE.test(qn) && !JV_SUITE_LOURD.test(qn);
  const T = jvTriLocal(text); if (T.spe || T.sig.includes("action") || T.sig.includes("lien")) return false;
  return JV_TRI.agenda.test(n) || (T.s >= 3 && T.q === 0);
}
const JV_TRI_SYS = () => "Tu tries une demande dictée à un assistant personnel. Réponds par une seule lettre, sans rien d'autre :\n"
  + "S : une chose à noter ou à gérer dans ses listes (tâche, rappel, rendez-vous, agenda, courses, mémo, « c'est fait », correction d'une tâche, ce qu'il a de prévu)\n"
  + Object.keys(JV_TRI_PLUS).filter(jvAgentActif).map(k => JV_TRI_PLUS[k].lettre + " : " + JV_TRI_PLUS[k].sys + "\n").join("")
  + "Réponds seulement la lettre majuscule, sans ponctuation ni mot autour.\n"
  + "M : tout le reste (question, conversation, conseil, émotion, action immédiate sur le téléphone, message à écrire)";
async function jvTriModele(text){
  let ctl = null; try { ctl = new AbortController(); } catch (e) {}
  const to = setTimeout(() => { try { ctl && ctl.abort(); } catch (e) {} }, 1800);
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST", signal: ctl ? ctl.signal : undefined,
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
      body: JSON.stringify({ model: JV_HAIKU, max_tokens: 160, thinking: { type: "disabled" }, output_config: { effort: "low" }, system: JV_TRI_SYS(), messages: [{ role: "user", content: String(text).slice(0, 700) }] }) });   // lot 66 : Haiku 5.5 réfléchit par défaut, même en effort bas : réflexion coupée, la lettre tout de suite
    if (!r.ok) { jvBN("erreur", "tri", "petit modèle " + r.status, { ag: "aiguilleur" }); return null; }
    const j = await r.json();
    try { cvCount(j.usage, "aiguilleur", CV_PRIX_HAIKU); } catch (e) {}
    const brut = String(((j.content || []).find(b => b.type === "text") || {}).text || "").trim();
    const c = jvTriLettre(brut);   // lot 38 : « S », « **S** », « Réponse : S », « Secrétaire »… tout se lit
    if (!c) jvBN("incompris", "tri", "petit modèle : « " + brut.replace(/\s+/g, " ").slice(0, 24) + " »" + (brut ? "" : ` · arrêt ${j.stop_reason || "?"} · blocs ${(j.content || []).map(b => b.type).join("+") || "aucun"} · ${String(text).length} car.`), { ag: "aiguilleur" });   // lot 47 : pourquoi rien
    if (c === "S") return "secretaire";
    if (c === "M") return "majordome";
    return Object.keys(JV_TRI_PLUS).find(k => JV_TRI_PLUS[k].lettre === c) || null;
  } catch (e) { jvBN("lenteur", "tri", "petit modèle hors délai", { ag: "aiguilleur" }); return null; }
  finally { clearTimeout(to); }
}
async function jvAiguillage(text, opt){
  const t0 = Date.now(); let k = null, pq = "";
  if (CFG.jvAiguille === false) { k = "majordome"; pq = "aiguilleur coupé"; }
  else if (/^(?:Mon brief du jour|Faisons connaissance)/i.test(String(text || ""))) { k = "majordome"; pq = "rituel"; }
  else {
    let st = jvTriSuite(); const der = JV_ROUTE_DER;
    if (st && der && der.de) st = der.de;   // la suite simple d'un échange du majordome : il le reprend dès que ça se complique
    if ((st === "majordome" || (!st && der && der.ag === "majordome" && JV_SUITE_MERCI.test(jvNorm34(text)))) && jvSuiteSimple(text)) { k = "secretaire"; pq = "suite simple"; }
    else if (st && jvGrave(jvNorm34(text))) { k = "majordome"; pq = "suite"; }
    else if (st) { k = st; pq = "suite"; }
    else {
      const T = jvTriLocal(text), d = jvTriDecide(T);
      if (d.ag) { k = d.ag; pq = "local"; }
      else if (CFG.key && navigator.onLine !== false) { k = await jvTriModele(text); pq = k ? "petit modèle" : "repli";
        if (!k) { const g = T.spe || (T.s > T.q ? "secretaire" : null); if (g && jvAgentActif(g)) { k = g; pq = "repli local"; } } }   // lot 53
    }
  }
  if (!k || !jvAgentActif(k)) { k = "majordome"; pq = pq || "repli"; }
  const prec = JV_ROUTE_DER;
  JV_ROUTE = jvAgent(k, pq, Date.now() - t0);
  JV_ROUTE_DER = { ag: JV_ROUTE.ag, at: Date.now() };
  if (pq === "suite simple") JV_ROUTE_DER.de = "majordome";
  if (jvGrave(jvNorm34(text)) || (pq === "suite" && prec && prec.lourd)) JV_ROUTE_DER.lourd = true;
  return JV_ROUTE;
}

/* ---------- le chrono : de la fin de sa phrase au premier son ---------- */
function jvEcouteFin(t, mode){ const n = Date.now(); JV_ECOUTE = { fin: t && n - t >= 0 && n - t < 60000 ? t : n, mode: mode || "", pret: 0 }; }
function jvEcoutePrete(){ const e = JV_ECOUTE; if (e && !e.pret && Date.now() - e.fin < 120000) e.pret = Date.now(); }
function jvChronoDebut(opt, fcm){
  const R = JV_ROUTE, e = JV_ECOUTE, n = Date.now();
  const o = { ag: fcm ? "entretien" : R ? R.ag : "majordome", pq: fcm ? "" : R ? R.pq : "", mo: jvModeleCourt(fcm ? JV_FC_MODEL : R && R.model || CV_MODEL), tri: R ? R.tri || 0 : 0,
    src: opt && (opt.cercle || opt.phrase) ? (opt.src === "texte" ? "rond (tapé)" : "rond") : opt && opt.voix ? "conversation (voix)" : "conversation" };
  if (e && e.pret && n - e.pret < 20000) { o.ec = Math.round((e.pret - e.fin) / 100) / 10; o.av = Math.round((n - e.pret) / 100) / 10; o.dic = e.mode; if (e.br != null) o.br = e.br; JV_ECOUTE = null; }
  return o;
}
const JV_SEUILS = { "écoute": 5, "réflexion": 6, "voix": 4 };
function jvLenteur(e, c){
  c.bnL = c.bnL || {};
  const vo = e.voix != null && e.premier != null ? Math.round((e.voix - e.premier) * 10) / 10 : null;
  for (const [k, v] of [["écoute", e.ec], ["réflexion", e.premier], ["voix", vo]])
    if (v != null && v > JV_SEUILS[k] && !c.bnL[k]) { c.bnL[k] = 1; jvBN("lenteur", k, String(v).replace(".", ",") + " s", { ag: e.ag }); }
}
const jvQuant = (a, q) => { const b = a.filter(v => v != null && isFinite(v)).sort((x, y) => x - y); return b.length ? b[Math.min(b.length - 1, Math.round(q * (b.length - 1)))] : null; };
const jvS = v => v == null ? "—" : String(Math.round(v * 10) / 10).replace(".", ",");
const jvVoixPure = e => { const b = e ? (e.premier != null ? e.premier : e.total) : null; return e && e.voix != null && b != null ? Math.max(0, Math.round((e.voix - b) * 10) / 10) : null; };

/* ---------- la boîte noire : ses ratés, sans le texte de ses dictées (sauf extraits gardés sur le téléphone) ---------- */
function jvBN(k, etape, detail, extra){
  try {
    const now = Date.now(), L = (LS.get(JV_BN_LS, null) || []).filter(x => now - x.at < 35 * 864e5);
    const d = String(detail == null ? "" : detail).replace(/\s+/g, " ").trim().slice(0, 140), ex = extra || {};
    const ag = ex.ag != null ? ex.ag : JV_CHRONO && now - (JV_CHRONO.at || 0) < 120000 ? JV_CHRONO.ag || "" : "";
    const der = L[L.length - 1];
    if (der && der.k === k && der.e === (etape || "") && der.d === d && !ex.x && !ex.q && now - der.at < 90000) { der.n = (der.n || 1) + 1; der.at = now; LS.set(JV_BN_LS, L); return der; }
    const x = Object.assign({ id: uid(), k, e: etape || "", d, at: now, v: TEMPO_BUILD }, ex, { ag });
    if (x.ref == null && JV_CHRONO && now - (JV_CHRONO.at || 0) < 120000) x.ref = JV_CHRONO.id;
    if (x.ref == null) delete x.ref;
    L.push(x); LS.set(JV_BN_LS, L.slice(-500));
    return x;
  } catch (er) { return null; }
}
{ const f = jvFriction; jvFriction = function(k, t){
  try { jvBN(k, k === "correction" ? "rangement" : k === "modification" ? "demandée" : k === "annulé" ? "action" : "réflexion", "", { x: String(t || "").replace(/\s+/g, " ").slice(0, 160) }); } catch (e) {}
  return f.apply(this, arguments);
}; }
{ const f = jvSecours; jvSecours = function(t, then, why){ try { if (jvVoixMistral()) jvBN("erreur", "voix", why ? "repli voix du téléphone : " + why : "repli voix du téléphone"); } catch (e) {} return f.apply(this, arguments); }; }
const JV_INCOMPRIS_RX = /(?:je n'ai pas (?:bien )?(?:compris|saisi|entendu)|(?:pouvez-vous|peux-tu|pourrais-tu) (?:r[ée]p[ée]ter|reformuler|pr[ée]ciser ce que)|que (?:vouliez-vous|voulais-tu) (?:dire|faire)|qu'(?:entendez-vous|entends-tu)|je ne suis pas s[ûu]r de (?:bien )?(?:vous |te )?comprendre|(?:vous pouvez|tu peux) r[ée]p[ée]ter)/i;
function jvApresReponse(txt){ if (txt && txt.length < 400 && JV_INCOMPRIS_RX.test(txt)) jvBN("incompris", "compréhension", ""); }

/* « Nestor, ça c'est raté » : la dernière réponse part dans la boîte noire, avec ce qu'il attendait */
function jvRateDemande(text, cercle){
  let n = jvNorm34(text); if (!n || n.length > 70) return false;
  let nom = false;
  const noms = [...new Set([jvNom(), "nestor", "jarvis"].map(jvNorm34).filter(Boolean))].join("|");
  n = n.replace(new RegExp("^(?:dis |eh |he |hey |bon |alors )?(?:" + noms + ") "), () => { nom = true; return ""; }).replace(new RegExp(" (?:" + noms + ")$"), () => { nom = true; return ""; }).trim();
  const rx = /^(?:(?:et|bon|alors|non|mais|eh bien|bah|ben) )*(?:(?:ca|ca la|la|cela|ce coup ci|cette fois) )?(?:c est|c est|c etait|t as|t as|tu as) (?:(?:completement|encore|vraiment|franchement|un peu|tout) )?(?:rate|faux|nul|a cote(?: de la plaque)?|pas ca|pas bon)(?: (?:la|ca|ce coup ci|cette fois|monsieur))?$|^(?:ca |ca c est |c est )?rate$|^mauvaise reponse$|^tu t es (?:plante|trompe)$|^tu (?:n as pas|as mal) compris$|^(?:note|signale|enregistre) (?:un|ce|le) rate$/;
  if (!rx.test(n)) return false;
  const fort = /(?:^| )rate$|^(?:note|signale|enregistre) (?:un|ce|le) rate$/.test(n);   // le mot « raté » lui-même
  if (!nom && !fort) return false;   // « c'est faux », « à côté »… sans son nom : une phrase ordinaire
  return nom || !cercle || !!(JV.at && Date.now() - JV.at < 3 * 60000);
}
const jvRateAttOn = () => !!JV_RATE_ATT && Date.now() < JV_RATE_ATT.until;
function jvNestorDit(question, msg, src, ecoute){
  const parleOn = CFG.jvParle !== false && CFG.vSay !== "0";
  if (cvVisible()) {
    JV.view.push({ r: "u", t: question, rate: 1 }, { r: "a", t: msg, usd: 0, rate: 1 });
    try { cvSave(); } catch (e) {} try { cvPaint(); } catch (e) {}
    if (src === "voix" && parleOn) { try { speak(jvPourVoix(msg)); } catch (e) {} }
    return;
  }
  try { idle(); } catch (e) {}
  const B = jvBulle(question); B.dire(msg); B.fin([]);
  const ouvre = () => { if (ecoute && src === "voix") { try { jvSuiteEcoute(null); } catch (e) {} } };
  if (parleOn) { try { speak(jvPourVoix(msg), ouvre); } catch (e) { ouvre(); } } else setTimeout(ouvre, 500);
}
async function jvRate(src, question){
  const now = Date.now(), V = JV.view;
  const chs = LS.get(JV_CHR_LS, null) || [], ch = chs[chs.length - 1], sur = ch && now - (ch.at || ch.id || 0) < 20 * 60000 ? ch : null;
  const li = typeof lastItems === "function" ? (lastItems() || []) : [], tLi = li.reduce((m, i) => Math.max(m, i.created || 0), 0);
  const viaSur = !!(sur && li.length && tLi >= (sur.at || 0) - 1000 && tLi - (sur.at || 0) < 120000);   // rangé par la réponse elle-même (outil noter)
  const capt = li.length && !viaSur && (!sur || tLi > (sur.at || 0)) ? li : [];
  let iu = -1; for (let i = V.length - 1; i >= 0; i--) if (V[i].r === "u" && !V[i].rate) { iu = i; break; }
  const ex = { ag: sur && !capt.length ? sur.ag || "" : capt.length ? "tri rapide" : "" };
  if (sur && !capt.length) { ex.ref = sur.id; if (iu >= 0) { ex.q = String(V[iu].t || "").slice(0, 300); ex.r = V.slice(iu + 1).filter(v => (v.r === "a" || v.r === "e") && !v.rate).map(v => String(v.t || "")).join(" ").slice(0, 400); } }
  if (viaSur) ex.r = ((ex.r ? ex.r + " · " : "") + "rangé : " + li.map(i => `${i.cat}${i.due ? " " + i.due : ""}${i.time ? " " + i.time : ""} : ${i.title}`).join(" · ")).slice(0, 500);
  if (capt.length) { ex.q = capt.map(i => i.raw || i.title).filter(Boolean).join(" · ").slice(0, 300); ex.r = capt.map(i => `${i.cat}${i.due ? " " + i.due : ""}${i.time ? " " + i.time : ""} : ${i.title}`).join(" · ").slice(0, 400); }
  const det = capt.length ? `${capt.length} élément${capt.length > 1 ? "s" : ""} rangé${capt.length > 1 ? "s" : ""} (${[...new Set(capt.map(i => i.cat))].join(", ")})`
    : sur ? `${sur.etapes || 1} étape${(sur.etapes || 1) > 1 ? "s" : ""}${sur.on ? " · outils : " + sur.on : ""} · ${sur.mo || ""}` : "rien de récent";
  const x = jvBN("raté", capt.length ? "rangement" : sur ? "réponse" : "inconnu", det, ex);
  JV_RATE_ATT = x ? { id: x.id, until: now + 120000 } : null;
  jvNestorDit(question || "ça c'est raté", "C'est consigné dans ma boîte noire. Dis-moi ce que tu attendais : je l'y ajoute.", src, true);
  return true;
}
function jvRateAttendu(text, src){
  const a = JV_RATE_ATT; JV_RATE_ATT = null;
  const t = String(text || "").trim(), n = jvNorm34(t);
  if (/^(?:non|rien|laisse tomber|laisse|oublie|pas grave|c est bon|annule|ca ira|non merci|tant pis)\b/.test(n) && n.split(" ").length <= 4) { jvNestorDit(t, "Entendu. Le raté reste noté tel quel.", src); return true; }
  try { const L = LS.get(JV_BN_LS, null) || [], x = a && L.find(e => e.id === a.id); if (x) { x.att = t.slice(0, 300); LS.set(JV_BN_LS, L); } } catch (e) {}
  jvNestorDit(t, "Bien noté. J'en tiendrai compte à la prochaine séance de réglages.", src);
  return true;
}
function jvConteste(text){   // « c'est faux », « tu as mal compris »… sans son nom : la phrase passe, la boîte noire le note
  try { if (jvFcOn() || !JV.at || Date.now() - JV.at > 5 * 60000) return; const n = jvNorm34(text); if (n.length < 60 && /^(?:(?:non|mais|bah|ben) )*(?:c est (?:faux|pas ca|pas bon|nul)|tu (?:as mal|n as pas) compris|tu t es (?:trompe|plante)|mauvaise reponse|t as tout faux)\b/.test(n)) jvBN("correction", "réponse", "réponse contestée", { x: String(text).slice(0, 160) }); } catch (e) {}
}
{ const f = jvCommandeVoix; jvCommandeVoix = function(text){ if (!jvFcOn() && jvRateDemande(text, true)) { jvRate(JV_SRC34 || "voix", text); return true; } jvConteste(text); return f.apply(this, arguments); }; }
{ const f = capture; capture = async function(text, src, kind, ctx){
  JV_SRC34 = src || "";
  if (src === "voix") jvEcoutePrete();
  if (!kind && !(ctx && ctx.cr) && (src === "voix" || src === "texte") && String(text || "").trim() && jvRateAttOn() && !jvFcOn() && typeof jvSuiteOn === "function" && jvSuiteOn()) { JV_SUITE = null; return jvRateAttendu(text, src); }
  return f.apply(this, arguments);
}; }
{ const f = cvSend; cvSend = async function(text, opt){
  const t = String(text || "").trim(), conv = !(opt && (opt.cercle || opt.phrase));
  if (t && conv && !JV.busy && !jvFcOn() && !/^(?:Mon brief du jour|Faisons connaissance)/i.test(t)) {
    if (jvRateAttOn() && cvVisible()) {
      const T = jvTriLocal(t);
      if (T.s >= 3 || T.q >= 3) JV_RATE_ATT = null;   // une nouvelle demande, pas ce qu'il attendait
      else return jvRateAttendu(t, opt && opt.voix ? "voix" : "texte");
    }
    if (jvRateDemande(t, false)) return jvRate(opt && opt.voix ? "voix" : "texte", t);
    jvConteste(t);
  }
  try { return await f.apply(this, arguments); }
  catch (e) { if (JV.busy) { JV.busy = false; try { cvStatus(""); cvPaint(); } catch (e2) {} } throw e; }   // une erreur avant la réponse ne laisse plus Nestor « occupé »
}; }

/* ---------- le rapport technique : un .txt chaque dimanche soir, à envoyer à Claude (rien de ses dictées par défaut) ---------- */
const jvDt34 = t => new Date(t).toLocaleString("fr-FR", { weekday: "short", day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });
function jvCompte(L, f){ const o = {}; L.forEach(e => { const k = f(e) || "?"; o[k] = (o[k] || 0) + 1; }); return o; }
const jvPct = (n, t) => t ? Math.round(n * 100 / t) + " %" : "—";
async function jvRapportTech(jours){
  jours = jours || 7;
  const now = Date.now(), dep = now - jours * 864e5, ext = false;   // 17/12 : jamais le texte de ses messages ni de ses phrases : des comptes, horaires, applis, longueurs
  const C = (LS.get(JV_CHR_LS, null) || []).filter(e => (e.at || e.id) >= dep), B = (LS.get(JV_BN_LS, null) || []).filter(e => e.at >= dep);
  let inf = null; try { if (NATIVE) inf = await tn("info"); } catch (e) {}
  const L = [], d0 = new Date(dep), j = x => x.toLocaleDateString("fr-FR");
  L.push("NESTOR · RAPPORT TECHNIQUE", `Du ${j(d0)} au ${j(new Date())} (${jours} jours) · généré le ${jvDt34(now)}`,
    `Nestor v${TEMPO_BUILD}${inf && inf.versionName ? " · appli " + inf.versionName : ""}${inf && inf.native ? " · natif " + inf.native : ""}`,
    "Mesures prises sur le téléphone. Seulement des comptes, horaires, applis et longueurs : aucun texte de ses messages, de ses phrases ni des réponses, aucune valeur de santé. Les personnes sont notées « contact 1 », les tâches « tâche 1 ».", "");
  // 1. volume
  const agK = e => e.ag || "avant le lot 34", parAg = jvCompte(C, agK), usdAg = {}; C.forEach(e => { usdAg[agK(e)] = (usdAg[agK(e)] || 0) + (e.usd || 0); });
  const pq = jvCompte(C.filter(e => e.ag !== "entretien"), e => e.pq || "avant le lot 34");
  L.push("1. VOLUME", `- ${C.length} réponse${C.length > 1 ? "s" : ""} de Claude` + (C.length ? " · " + Object.entries(parAg).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${(JV_AGENTS[k] || {}).nom || k} ${v} (${jvPct(v, C.length)})`).join(" · ") : ""));
  if (C.length) {
    L.push("- aiguillage : " + Object.entries(pq).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${v}`).join(" · "));
    L.push("- coût estimé : " + cvMoney(C.reduce((a, e) => a + (e.usd || 0), 0)) + " (" + Object.entries(usdAg).map(([k, v]) => `${(JV_AGENTS[k] || {}).nom || k} ${cvMoney(v)}`).join(", ") + ")");
    L.push(`- étapes par réponse : ${jvS(C.reduce((a, e) => a + (e.etapes || 1), 0) / C.length)} en moyenne · réponses en échec : ${C.filter(e => e.ok === false).length}`);
    const outs = {}; C.forEach(e => String(e.on || "").split(" ").filter(Boolean).forEach(o => { outs[o] = (outs[o] || 0) + 1; }));
    if (Object.keys(outs).length) L.push("- outils appelés : " + Object.entries(outs).sort((a, b) => b[1] - a[1]).slice(0, 14).map(([k, v]) => `${k} ${v}`).join(" · "));
  }
  // 2. temps
  L.push("", "2. TEMPS (médiane / 90 %, en secondes)");
  const ligne = (lib, f, F) => { const a = (F || C).map(f); const n = a.filter(v => v != null).length; return `- ${lib.padEnd(38, " ")} ${jvS(jvQuant(a, .5))} / ${jvS(jvQuant(a, .9))}  (${n} mesure${n > 1 ? "s" : ""})`; };
  if (C.length) {
    L.push(ligne("écoute (fin de sa phrase → texte)", e => e.ec), ligne("préparation (texte → envoi, tri compris)", e => e.av), ligne("tri de l'aiguilleur", e => e.tri ? e.tri / 1000 : 0),
      ligne("réflexion (envoi → premier mot)", e => e.premier), ligne("outils (pendant la réflexion)", e => e.ou || 0), ligne("voix (premier mot → premier son)", jvVoixPure),
      ligne("réponse complète (envoi → dernier mot)", e => e.total), ligne("PERÇU (fin de sa phrase → premier son)", e => e.pe));
    const dic = jvCompte(C.filter(e => e.dic), e => e.dic); if (Object.keys(dic).length) L.push("- dictée : " + Object.entries(dic).map(([k, v]) => `${k} ${v}`).join(" · ") + ` · silence de fin réglé à ${jvS(+CFG.silence || 0)} s`);
    for (const k of Object.keys(parAg)) { const F = C.filter(e => agK(e) === k); L.push(`- ${(JV_AGENTS[k] || {}).nom || k} : perçu ${jvS(jvQuant(F.map(e => e.pe), .5))} · réflexion ${jvS(jvQuant(F.map(e => e.premier), .5))} · complète ${jvS(jvQuant(F.map(e => e.total), .5))}`); }
    try { jvRapportVersions(C, L); } catch (e) {}   // lot 47
    try { jvRapportBruit(C, L); } catch (e) {}   // lot 51
    const lents = C.filter(e => e.pe != null || e.total != null).sort((a, b) => (b.pe || b.total || 0) - (a.pe || a.total || 0)).slice(0, 6);
    if (lents.length) { L.push("- les plus lentes :"); lents.forEach(e => L.push(`  ${jvDt34(e.at || e.id)} · ${e.ag ? (JV_AGENTS[e.ag] || {}).nom || e.ag : "avant le lot 34"} (${e.mo || "?"}, ${e.pq || "-"}) · ${e.etapes || 1} étape${(e.etapes || 1) > 1 ? "s" : ""}${e.on ? " [" + e.on + "]" : ""} · écoute ${jvS(e.ec)} · prépa ${jvS(e.av)} · réflexion ${jvS(e.premier)} · outils ${jvS(e.ou)} · voix ${jvS(jvVoixPure(e))} · perçu ${jvS(e.pe)} · ${e.src || ""}`)); }
  } else L.push("- aucune mesure sur la période");
  try { jvRapportDemarrage(dep, L); } catch (e) {}   // lot 2 de l'audit
  try { jvRapportJournal(dep, L); } catch (e) {}   // lot 3 de l'audit
  // 3. boîte noire
  L.push("", "3. BOÎTE NOIRE");
  const nb = {}; B.forEach(e => { nb[e.k] = (nb[e.k] || 0) + (e.n || 1); });
  L.push("- " + (B.length ? ["raté", "erreur", "lenteur", "incompris", "correction", "modification", "filet", "annulé", "à ranger"].filter(k => nb[k]).map(k => `${k} ${nb[k]}`).join(" · ") : "rien à signaler"));
  B.slice(-80).forEach(e => {
    let l = `  ${jvDt34(e.at)} · ${e.k}${e.n > 1 ? " ×" + e.n : ""} · ${e.e || "-"}${e.d ? " · " + e.d : ""}${e.ag ? " · " + ((JV_AGENTS[e.ag] || {}).nom || e.ag) : ""} · v${e.v || "?"}`;
    if (e.k === "raté") l += ext ? `\n      il a dit : « ${e.q || "—"} »\n      Nestor : « ${e.r || "—"} »\n      attendu : « ${e.att || "—"} »` : ` · attendu ${e.att ? "renseigné" : "non précisé"} (extraits désactivés)`;
    else if ((ext || (e.k === "erreur" && e.e === "outil")) && e.x) l += `\n      « ${e.x} »`;   // lot 53 : la raison d'une panne d'outil (pas sa dictée)
    L.push(l);
  });
  // 4. réglages
  const m = cvMonth();
  L.push("", "4. RÉGLAGES",
    `- modèles : majordome ${CV_MODEL} · ` + Object.keys(JV_AGENTS).filter(k => k !== "majordome").map(k => `${JV_AGENTS[k].nom} ${JV_AGENTS[k].model}${jvAgentActif(k) ? "" : " (inactif)"}`).join(" · ") + ` · tri ${JV_HAIKU}`,
    `- aiguilleur ${CFG.jvAiguille === false ? "coupé" : "actif"} · flux ${CFG.cvFlux === false ? "non" : "oui"} · effort ${CFG.cvEffort || "auto"} · dictée ${CFG.vMode || "google"} · voix ${typeof jvVoixMistral === "function" && jvVoixMistral() ? "Mistral" : "téléphone"} · un seul Nestor ${CFG.jvUnique === false ? "non" : "oui"}`,
    `- Claude ce mois : ${cvMoney(m.usd)} sur ${cvMoney(cvCap())}${m.haiku ? " · dictées Haiku " + cvMoney(m.haiku) : ""}`,
    jvRapportDepenses(m),
    `- seuils de lenteur : écoute ${JV_SEUILS["écoute"]} s · réflexion ${JV_SEUILS["réflexion"]} s · voix ${JV_SEUILS.voix} s`);
  L.push("", "6. POUR LA SÉANCE DE RÉGLAGES", "- Fichier à analyser avec Claude : en tirer les corrections par lot, à faire valider avant toute modification de Nestor.");
  return L.join("\n");
}
async function jvRapportEnvoi(jours){
  LS.set("copilote_rapport_attente", "");
  let txt = ""; try { txt = await jvRapportTech(jours || 7); } catch (e) { toast("le rapport n'a pas pu être préparé"); return; }
  const nom = "nestor-technique-" + ymd(new Date()) + ".txt";
  if (NATIVE) { tn("shareFile", { name: nom, text: txt, title: "Envoyer le rapport technique" }); return txt; }
  try { const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([txt], { type: "text/plain" })); a.download = nom; document.body.appendChild(a); a.click(); a.remove(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); } catch (e) {}
  return txt;
}
function jvRapportDimanche(){
  if (CFG.jvRapport === false) return;
  const n = new Date(); if (n.getDay() !== 0 || n.getHours() < 19) return;
  const cle = jvSemaineCle(n); if (LS.get("copilote_rapport_sem", "") === cle) return;
  LS.set("copilote_rapport_sem", cle); LS.set("copilote_rapport_attente", cle); LS.set("copilote_rapport_vu", 0);
  jvRapportSignale();
}
function jvRapportSignale(){
  if (l1Muet()) return;
  if (!LS.get("copilote_rapport_attente", "") || document.hidden) return;
  const vu = +LS.get("copilote_rapport_vu", 0) || 0; if (vu >= 2) return;
  LS.set("copilote_rapport_vu", vu + 1);
  toast("Ton rapport technique de la semaine est prêt", "envoyer", () => jvRapportEnvoi(7), 15000);
}
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => { try { jvRapportSignale(); } catch (e) {} }, 4000); });

/* ---------- réglages · les coulisses ---------- */
REG_P.coulisses = "Coulisses";
function jvCoulissesPeins(){
  if (!$("couChrono")) return;
  $("couAigChk").checked = CFG.jvAiguille !== false; $("couRapChk").checked = CFG.jvRapport !== false;
  const now = Date.now(), C = (LS.get(JV_CHR_LS, null) || []).filter(e => now - (e.at || e.id) < 7 * 864e5), B = (LS.get(JV_BN_LS, null) || []).filter(e => now - e.at < 7 * 864e5);
  // spécialistes
  const R = C.filter(e => e.pq), pa = jvCompte(R, e => e.ag), loc = R.filter(e => e.pq === "local" || e.pq === "suite").length, pm = R.filter(e => e.pq === "petit modèle").length;
  $("couAigSt").textContent = R.length ? "sur 7 jours : " + Object.entries(pa).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${(JV_AGENTS[k] || {}).nom || k} ${jvPct(v, R.length)}`).join(", ") + ` · tri sur le téléphone ${jvPct(loc, R.length)}, petit modèle ${jvPct(pm, R.length)}` : "Pas encore de demande aiguillée cette semaine.";
  // chrono
  const d = C.slice().reverse().find(e => e.total != null);
  let h = "";
  if (d) {
    const seg = [["écoute", d.ec, "rgba(var(--glow),.35)"], ["préparation", d.av, "var(--u1)"], ["réflexion", d.premier, "rgb(var(--glow))"], ["voix", jvVoixPure(d), "var(--u2)"]].filter(s => s[1] != null && s[1] > 0);
    const tot = seg.reduce((a, s) => a + s[1], 0) || 1;
    h += `<p class="small" style="margin:4px 0 6px">Dernière réponse · ${esc((JV_AGENTS[d.ag] || {}).nom || d.ag || "majordome")} (${esc(d.mo || "")}) · ${d.etapes || 1} étape${(d.etapes || 1) > 1 ? "s" : ""}${d.ou ? " · outils " + jvS(d.ou) + " s" : ""}</p>`;
    h += `<div style="display:flex;height:12px;border-radius:6px;overflow:hidden;background:var(--faint)">${seg.map(s => `<i style="display:block;flex:${s[1] / tot};background:${s[2]}"></i>`).join("")}</div>`;
    h += `<p class="small" style="margin:6px 0 0">${seg.map(s => `<span style="display:inline-block;width:8px;height:8px;border-radius:2px;background:${s[2]};margin-right:4px"></span>${s[0]} ${jvS(s[1])} s`).join(" · ")}${d.pe != null ? ` · <b>perçu ${jvS(d.pe)} s</b>` : ` · complète ${jvS(d.total)} s`}</p>`;
    const pe = C.map(e => e.pe);
    h += `<p class="small" style="margin:8px 0 0">Sur 7 jours (${C.length} réponse${C.length > 1 ? "s" : ""}) : perçu médian ${jvS(jvQuant(pe, .5))} s, 90 % sous ${jvS(jvQuant(pe, .9))} s · réflexion ${jvS(jvQuant(C.map(e => e.premier), .5))} s · voix ${jvS(jvQuant(C.map(jvVoixPure), .5))} s</p>`;
    const ags = Object.keys(jvCompte(C, e => e.ag || "avant le lot 34"));
    if (ags.length > 1) h += `<p class="small" style="margin:4px 0 0">${ags.map(k => `${esc((JV_AGENTS[k] || {}).nom || k)} ${jvS(jvQuant(C.filter(e => (e.ag || "avant le lot 34") === k).map(e => e.pe != null ? e.pe : e.total), .5))} s`).join(" · ")}</p>`;
  } else h = `<p class="small" style="margin:4px 0 0">Aucune réponse chronométrée pour l'instant.</p>`;
  $("couChrono").innerHTML = h;
  // boîte noire
  const nb = {}; B.forEach(e => { nb[e.k] = (nb[e.k] || 0) + (e.n || 1); });
  const res = ["raté", "erreur", "lenteur", "incompris", "correction", "modification", "filet", "annulé", "à ranger"].filter(k => nb[k]).map(k => `${k} ${nb[k]}`).join(" · ");
  $("couBN").innerHTML = `<p class="small" style="margin:0">${res ? "Sur 7 jours : " + esc(res) : "Rien à signaler cette semaine."}</p>` + B.slice(-6).reverse().map(e => `<p class="small" style="margin:4px 0 0;color:var(--mut)">${esc(jvDt34(e.at))} · ${esc(e.k)}${e.n > 1 ? " ×" + e.n : ""} · ${esc(e.e || "")}${e.d ? " · " + esc(e.d) : ""}${e.k === "raté" ? (e.att ? " · attendu précisé" : "") : ""}</p>`).join("");
  $("couRapAtt").style.display = LS.get("copilote_rapport_attente", "") ? "" : "none";
}
{ const f = regPage; regPage = function(p){ const r = f.apply(this, arguments); if (REG_CUR === "coulisses") { try { jvCoulissesPeins(); } catch (e) {} } return r; }; }
{ const f = regSubs; regSubs = function(){ const r = f.apply(this, arguments);
  try { const C = (LS.get(JV_CHR_LS, null) || []).filter(e => Date.now() - (e.at || e.id) < 7 * 864e5), B = (LS.get(JV_BN_LS, null) || []).filter(e => Date.now() - e.at < 7 * 864e5 && e.k === "raté");
    if (C.length) $("regSub-coulisses").textContent = `perçu médian ${jvS(jvQuant(C.map(e => e.pe), .5))} s · ${B.length} raté${B.length > 1 ? "s" : ""} signalé${B.length > 1 ? "s" : ""} · le rapport du dimanche`; } catch (e) {}
  return r; }; }
$("couAigChk").onchange = () => { CFG.jvAiguille = $("couAigChk").checked; saveCfg(); jvCoulissesPeins(); };
$("couRapChk").onchange = () => { CFG.jvRapport = $("couRapChk").checked; saveCfg(); };
$("couRapGo").onclick = () => jvRapportEnvoi(7);
$("couBNVide").onclick = () => { const b = $("couBNVide"); if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; return; } delete b.dataset.sure; b.textContent = "vider la boîte noire"; LS.set(JV_BN_LS, []); jvCoulissesPeins(); };

/* ======================================================================
   lot 35 · le majordome, le documentaliste, l'intendant — et une seule voix par-dessus
   Le majordome garde la conversation et les conseils (modèle fort, réflexion poussée quand il le demande).
   Le documentaliste cherche (Perplexity, déjà branché côté serveur) ; l'intendant tient la maison et les trajets.
   Tous lisent les mêmes consignes, les mêmes souvenirs, le même fil : c'est toujours Nestor qui parle.
   ====================================================================== */
Object.assign(JV_AGENTS, {
  documentaliste: { nom: "documentaliste", model: JV_HAIKU, role: "recherches sur le web", actif: () => typeof jvWebOn === "function" && jvWebOn(),
    outils: ["recherche_web", "chercher_souvenirs", "agenda", "noter", "proposer_souvenir", "proposer_rappel", "noter_evolution"] },
  intendant: { nom: "intendant", model: JV_HAIKU, role: "chauffage, colis, trajets, météo",
    outils: ["chauffage", "chauffage_regler", "chauffage_mode", "chauffage_planning", "meteo", "horaires_bus", "trajet_voiture", "proposer_vtc", "proposer_rappel", "proposer_rappel_lieu", "proposer_lieu", "agenda", "taches", "chercher_souvenirs", "noter", "telephone", "noter_evolution", "maison_etat", "maison_agir"] }
});
JV_AGENTS.majordome.role = "conversation, conseils, décisions, messages, tout le reste";
Object.assign(JV_TRI_PLUS, {
  documentaliste: { lettre: "D", poids: 3, sys: "une recherche d'information du monde extérieur (actualité, résultat sportif, horaires ou prix d'un lieu, documentation technique, comparatif)",
    rx: /\b(?:cherche (?:sur |dans )?(?:internet|le web|google|en ligne)|recherche (?:sur|moi)|fais une recherche|trouve moi (?:des infos|la doc|un comparatif)|sur internet|sur le web|actualite|actus|les infos du jour|qui a gagne|resultats? du match|resultats? (?:des|du) (?:elections?|course|tirage|loto|grand prix)|score du|horaires? d ouverture|est ce que .{2,40} est ouvert|ouvert (?:le dimanche|aujourd hui|ce soir)|combien coute|fiche technique|datasheet|documentation (?:de|du|technique)|compatible avec|comparatif|derniere version)\b/ },
  intendant: { lettre: "I", poids: 3, sys: "la maison et les déplacements : lampes, télé, Apple TV, chauffage, température chez lui, colis et livraisons, bus, trajets, heure de départ, météo",
    rx: /\b(?:chauffage|thermostat|radiateurs?|lampes?|lumieres?|tele|television|apple tv|home assistant|chaudiere|netatmo|temperature (?:a la maison|de la maison|du salon|chez moi|dans la maison)|il fait (?:froid|chaud) (?:a la maison|chez moi|dans la maison)|mode (?:absent|eco|hors gel)|colis|livraison|livre (?:quand|aujourd hui)|point relais|relais colis|mondial relay|chronopost|colissimo|prochain bus|horaires? du bus|mon bus|trajet|itineraire|bouchons|trafic|combien de temps (?:pour aller|de route|en voiture|pour rentrer)|a quelle heure (?:je dois|dois je|faut il|il faut) partir|heure de depart|meteo|quel temps|va t il pleuvoir|il va pleuvoir|pluie|parapluie|neige)\b/ }
});
/* l'aiguilleur : une tâche explicite reste au secrétaire, même si elle parle de colis ou de bus */
{ const f = jvTriDecide; jvTriDecide = function(T){
  if (T.spe) {
    if (T.sig.includes("émotion") || T.sig.includes("conseil")) return { ag: "majordome", sur: .9 };
    if (T.sig.includes("action")) {   // une action reste au majordome, sauf celles du spécialiste (régler le chauffage, chercher sur le web)
      const sienne = T.spe === "intendant" ? /\b(?:chauffage|thermostat|radiateurs?|temperature)\b/ : /^(?:cherche|trouve|recherche)\b/;
      return { ag: sienne.test(T.n || "") ? T.spe : "majordome", sur: .9 };
    }
    if (T.s >= 3 && T.q === 0 && !/^(?:chauffage|thermostat|mets le chauffage|regle le chauffage)/.test(T.n || "")) return { ag: "secretaire", sur: .9 };
    if (T.s < 3) return { ag: T.spe, sur: .9 };
    return { ag: null, sur: 0 };
  }
  return f.apply(this, arguments);
}; }
const jvEffortMax = (a, b) => { const o = ["low", "medium", "high"]; return o[Math.max(o.indexOf(a || "low"), o.indexOf(b || "low"), 0)]; };
/* le majordome : il réfléchit davantage quand on lui demande conseil, à fond quand on le lui demande */
const JV_FOND_RX = /\b(?:reflechis bien|reflechis y|prends? (?:ton|le) temps|analyse (?:bien|en profondeur|serieusement)|reflexion approfondie|pese le pour et le contre|aide moi a (?:decider|choisir|trancher)|fais le tour de la question|qu en penses tu vraiment)\b/;
{ const f = jvAiguillage; jvAiguillage = async function(text, opt){
  const R = await f.apply(this, arguments);
  try { if (R && R.ag === "majordome") { const n = jvNorm34(text); if (JV_FOND_RX.test(n)) { R.effort = "high"; R.pq += " · à fond"; } else if (JV_TRI.conseil.test(n) || JV_TRI.emo.test(n)) R.effort = "medium"; } } catch (e) {}
  return R;
}; }

/* ======================================================================
   lot 36 · le veilleur : la nuit, il relit ses tâches (faites, repoussées, en retard), ses habitudes, ses lieux, son agenda, son sommeil ;
   le matin, il propose UN seul pressentiment. « Bien vu » ou « à côté » : il apprend ce qui sert.
   Tout se calcule sur le téléphone ; une seule petite requête par jour, et aucune s'il n'y a rien qui vaille.
   ====================================================================== */
const JV_VEIL_LS = "copilote_veilleur", JV_VEIL_MODELE = CV_MODEL;
const JV_VEIL_KINDS = { report: "tâche repoussée", retard: "en retard", habitude: "habitude", rythme: "rythme", charge: "journée chargée", agenda: "agenda", sommeil: "sommeil", lieux: "lieux", anniv: "anniversaire" };
const jvVeilOn = () => CFG.jvVeilleur !== false && !!CFG.key;
function jvVeil(){ const v = LS.get(JV_VEIL_LS, null) || {}; v.w = v.w || {}; v.hist = Array.isArray(v.hist) ? v.hist : []; return v; }
const jvVeilJour = () => { const v = jvVeil(), j = ymd(new Date()); return v.hist.slice().reverse().find(h => h.j === j) || null; };
const jvVeilCle = t => jvNorm34(t).split(" ").filter(w => w.length > 2 && !/^(?:les|des|une|pour|avec|dans|sur|chez|aux|est|pas)$/.test(w)).slice(0, 3).join(" ");
/* un même sujet (une tâche) évoqué 3 fois : il ne le répète plus. Il propose une seule fois de trancher, puis se tait 7 jours,
   sauf vraie échéance à 2 jours ou moins. Rien n'est supprimé sans son geste. */
const jvVeilTaches = () => ["perso", "pro"].flatMap(sp => (spaceState(sp).items || []).filter(i => !isMemo(i) && !i.done && !estConfie(i)).map(i => Object.assign({ sp }, i)));
function jvVeilTu(i, v){
  const s = ((v || jvVeil()).suj || {})[i.id], auj = ymd(new Date());
  return !!s && s.jusque >= auj && !(i.due && i.due >= auj && i.due <= jvAjoute(auj, 2));
}
/* de quelle tâche parle la phrase : au moins deux mots de son titre (ou son seul mot) */
function jvVeilSujet(txt, L){
  const n = " " + jvNorm34(txt) + " "; let best = null, bn = 0;
  for (const i of L) {
    const M = jvNorm34(i.title).split(" ").filter(w => w.length > 3); if (!M.length) continue;
    const k = M.filter(w => n.includes(" " + w + " ")).length;
    if (k >= Math.min(2, M.length) && k > bn) { best = i; bn = k; }
  }
  return best;
}
function jvVeilChoix(j){
  const v = jvVeil(); v.suj = v.suj || {};
  for (const i of jvVeilTaches()) {
    const s = v.suj[i.id];
    if (s && s.jusque >= j) continue;
    if (v.hist.filter(h => h.suj === i.id && h.k !== "choix" && (!s || h.j > s.jusque)).length < 3) continue;
    v.suj[i.id] = { jusque: jvAjoute(j, 7) };
    if (s) { LS.set(JV_VEIL_LS, v); continue; }   // le choix n'est proposé qu'une fois : ensuite, juste le silence
    const h = { j, k: "choix", suj: i.id, sp: i.sp, t: `« ${i.title} » revient sans bouger. On lui donne une date ferme, on la découpe, ou on l'abandonne ?`, avis: null, livre: 0 };
    v.hist = v.hist.filter(x => x.j !== j || x.avis); v.hist.push(h); v.hist = v.hist.slice(-40); LS.set(JV_VEIL_LS, v);
    return h;
  }
  return null;
}
async function jvVeilleurSignaux(){
  const now = new Date(), auj = ymd(now), wd = now.getDay(), S = [], j7 = Date.now() - 7 * 864e5, j14 = Date.now() - 14 * 864e5;
  const items = ["perso", "pro"].flatMap(sp => (spaceState(sp).items || []).filter(i => !isMemo(i)).map(i => Object.assign({ sp }, i)));
  const veil = jvVeil(), ouv = items.filter(i => !i.done && !estConfie(i) && !jvVeilTu(i, veil));   // confié = il ne va pas y aller : ni retard, ni charge, ni trajet pour lui
  // tâches repoussées, en retard
  ouv.filter(i => (i.ppN || 0) >= 2).sort((a, b) => (b.ppN || 0) - (a.ppN || 0)).slice(0, 3)
    .forEach(i => S.push({ k: "report", p: 1 + Math.min(5, i.ppN), t: `« ${i.title} » (${i.sp}) repoussée ${i.ppN} fois${i.due ? ", prévue le " + i.due : ""}` }));
  const ret = ouv.filter(i => i.due && i.due < auj);
  if (ret.length) S.push({ k: "retard", p: 2 + Math.min(3, ret.length / 2), t: `${ret.length} tâche${ret.length > 1 ? "s" : ""} en retard, dont ${ret.slice(0, 3).map(i => "« " + i.title + " »").join(", ")}` });
  // ses habitudes du jour de la semaine (5 dernières semaines), absentes cette semaine
  const faits = items.filter(i => i.done && i.doneAt && Date.now() - i.doneAt < 36 * 864e5), lundi = jvSemaineCle(now), hab = new Map();
  faits.forEach(i => { const d = new Date(i.doneAt); if (d.getDay() !== wd || ymd(d) >= lundi) return; const k = jvVeilCle(i.title); if (!k) return; const h = hab.get(k) || { t: i.title, sem: new Set() }; h.sem.add(jvSemaineCle(d)); hab.set(k, h); });
  for (const [k, h] of hab) if (h.sem.size >= 3 && !items.some(i => jvVeilCle(i.title) === k && (!i.done || (i.doneAt && ymd(new Date(i.doneAt)) >= lundi))))
    S.push({ k: "habitude", p: 2 + h.sem.size / 2, t: `le ${WD[wd]}, il fait souvent « ${h.t} » (${h.sem.size} des 5 dernières semaines) ; rien de tel cette semaine` });
  // son rythme : tâches faites ces 7 jours contre les 7 d'avant
  const a = faits.filter(i => i.doneAt >= j7).length, b = faits.filter(i => i.doneAt >= j14 && i.doneAt < j7).length;
  if (b >= 6 && a < b * .5) S.push({ k: "rythme", p: 3, t: `rythme en baisse : ${a} tâches faites ces 7 derniers jours, contre ${b} la semaine d'avant` });
  else if (a >= 8 && a > b * 1.5) S.push({ k: "rythme", p: 1, t: `belle semaine : ${a} tâches faites, contre ${b} la semaine d'avant` });
  const duJour = ouv.filter(i => i.due === auj);   // (hors confiées)
  // l'agenda d'aujourd'hui et de demain
  let ev = [];
  try { if (typeof gOn === "function" && gOn()) { const r = await jvAuPlus(toolAgenda({ du: auj, au: jvAjoute(auj, 1) }), 8000); ev = (r && r.evenements) || []; } } catch (e) {}
  if (ev.length) S.push({ k: "agenda", p: 2, t: "agenda : " + ev.slice(0, 8).join(" ; ") });
  const evAuj = ev.filter(e => String(e).startsWith(jvJourTxt(auj)) || /aujourd/i.test(e));
  if (duJour.length + evAuj.length >= 6) S.push({ k: "charge", p: 2.5, t: `journée chargée : ${duJour.length} tâches prévues aujourd'hui et ${evAuj.length} rendez-vous` });
  else if (duJour.length) S.push({ k: "charge", p: .8, t: `prévu aujourd'hui : ${duJour.slice(0, 4).map(i => "« " + i.title + " »" + (i.time ? " à " + i.time : "")).join(", ")}` });
  // son sommeil (seulement s'il a branché sa montre)
  try {
    if (typeof jvSanteOn === "function" && jvSanteOn() && JV_SANTE_MEM && JV_SANTE_MEM.d) {
      const N = jvSanteNuits(JV_SANTE_MEM.d), n = N.find(x => x.jour === auj), med = jvQuant(N.filter(x => x.jour !== auj).slice(-14).map(x => x.dort), .5);
      if (n && med && n.dort < med - 60) S.push({ k: "sommeil", p: 3, t: "nuit nettement plus courte que d'habitude" });   // une tendance, sans chiffre de santé
      else if (n && med && n.dort > med + 60) S.push({ k: "sommeil", p: 1, t: "nuit nettement plus longue que d'habitude" });
    }
  } catch (e) {}
  // ses lieux du jour de la semaine (journal de bord, lieux connus seulement)
  try {
    if (MEM.key && CFG.jvJournal !== false && typeof jrPeriode === "function") {
      const { V } = await jvAuPlus(jrPeriode(jvAjoute(auj, -35), jvAjoute(auj, -1)), 8000) || { V: [] }, L = new Map();
      (V || []).forEach(v => { const d = new Date(v[0]); if (d.getDay() !== wd) return; const nom = jrConnu(v); if (!nom || /chez (?:toi|vous)/.test(nom)) return; const x = L.get(nom) || { j: new Set(), h: [] }; x.j.add(ymd(d)); x.h.push(d.getHours() * 60 + d.getMinutes()); L.set(nom, x); });
      for (const [nom, x] of L) if (x.j.size >= 3) { const m = jvQuant(x.h, .5); S.push({ k: "lieux", p: 1.5 + x.j.size / 3, t: `le ${WD[wd]}, il est souvent ${/^(?:au|à|a|chez|en)\b/i.test(nom) ? nom : "à " + nom} vers ${Math.floor(m / 60)} h${m % 60 ? " " + pad(m % 60) : ""} (${x.j.size} des 5 derniers)` }); }
    }
  } catch (e) {}
  // les anniversaires de la semaine
  try { (jvAnnivs() || []).forEach(an => { const d = jvProchain(an, auj), e = d ? jvEcart(auj, d) : 99; if (e >= 0 && e <= 6) S.push({ k: "anniv", p: 2 + (jvIdeesPour(an.nom).length ? 0 : 1), t: `anniversaire de ${an.nom} ${e === 0 ? "aujourd'hui" : e === 1 ? "demain" : "dans " + e + " jours"} (${jvQuand(an)})${jvIdeesPour(an.nom).length ? "" : ", aucune idée de cadeau notée"}` }); }); } catch (e) {}
  const w = jvVeil().w;
  return S.map(s => Object.assign(s, { sc: s.p * (w[s.k] || 1) })).sort((x, y) => y.sc - x.sc).slice(0, 8);
}
const JV_VEIL_SYS = () => `Tu es le veilleur de ${jvNom()}, le majordome personnel de ${(typeof myName === "function" && myName()) || "son maître"}. Chaque matin, tu lui offres UN seul pressentiment : une chose à laquelle il n'a pas pensé, utile aujourd'hui (ou demain), pour son temps ou sa motivation, déduite des signaux que son téléphone a relevés cette nuit.
- Croise les signaux plutôt que d'en répéter un (une habitude absente + une journée libre ; une nuit courte + un rendez-vous tôt + une tâche repoussée…). Le plus utile, pas le plus évident.
- Une ou deux phrases, 40 mots au plus. Tu le tutoies, sans « monsieur ». Ton de majordome anglais ; ${jvTonCourt()}, jamais sur la santé, la fatigue, la famille ou l'argent : là, tu es sobre.
- Concret : quoi, quand. Une proposition, pas un sermon.
- N'invente aucun fait absent des signaux. Ne répète pas un pressentiment récent.
- Tiens compte de ses avis : il apprécie ce qu'il a trouvé « bien vu », évite ce qu'il a jugé « à côté ».
- S'il n'y a rien qui vaille la peine ce matin, réponds exactement : RIEN
Réponds sur une seule ligne : le code du signal principal entre crochets, puis le pressentiment. Exemple : [report] …`;
async function jvVeilleurNuit(force){
  if (!jvVeilOn() && !force) return null;
  const now = new Date(), j = ymd(now);
  if (!force && now.getHours() < 3) return null;
  const v = jvVeil(); if (!force && v.hist.some(h => h.j === j)) return null;
  const essai = LS.get("copilote_veil_essai", null) || {}; if (!force && essai.j === j && (essai.n >= 3 || Date.now() - essai.at < 25 * 60000)) return null;
  if (navigator.onLine === false || cvMonth().usd >= cvCap()) return null;
  const choix = jvVeilChoix(j); if (choix) { try { jvVeilleurLivre(); } catch (e) {} return choix; }
  LS.set("copilote_veil_essai", { j, n: (essai.j === j ? essai.n || 0 : 0) + 1, at: Date.now() });
  const S = await jvVeilleurSignaux();
  if (!S.length) { v.hist.push({ j, k: "", t: "", rien: 1 }); v.hist = v.hist.slice(-40); LS.set(JV_VEIL_LS, v); return null; }
  const recents = v.hist.filter(h => h.t).slice(-7).map(h => `- ${h.j} [${h.k}] ${h.t}${h.avis ? " → " + (h.avis === "bien" ? "bien vu" : "à côté") : ""}`).join("\n");
  const av = {}; v.hist.slice(-30).forEach(h => { if (h.avis && h.k) { av[h.k] = av[h.k] || { bien: 0, cote: 0 }; av[h.k][h.avis]++; } });
  const avis = Object.entries(av).map(([k, x]) => `${k} : bien vu ${x.bien}, à côté ${x.cote}`).join(" · ");
  const user = `Aujourd'hui : ${now.toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long", year: "numeric" })}.\nSignaux de la nuit (du plus fort au plus faible) :\n${S.map((s, i) => `${i + 1}. [${s.k}] ${s.t}`).join("\n")}`
    + jvCtxPartage()
    + `\n\nSes avis sur tes pressentiments (30 jours) : ${avis || "aucun encore"}` + (recents ? `\nTes pressentiments récents (ne les répète pas) :\n${recents}` : "");
  let txt = "";
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST",
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
      body: JSON.stringify({ model: JV_VEIL_MODELE, max_tokens: 1600, output_config: { effort: "medium" }, system: JV_VEIL_SYS(), messages: [{ role: "user", content: user }] }) });   // lot 54 : 220 jetons partaient dans la réflexion
    const jj = await r.json().catch(() => ({}));
    if (!r.ok) { jvBN("erreur", "veilleur", "erreur " + r.status, { ag: "veilleur" }); return null; }
    try { cvCount(jj.usage, "veilleur"); } catch (e) {}
    txt = (jj.content || []).filter(b => b.type === "text").map(b => b.text).join(" ").replace(/\s+/g, " ").trim();
    if (!txt) jvBN("incompris", "veilleur", `réponse vide · arrêt ${jj.stop_reason || "?"} · blocs ${(jj.content || []).map(b => b.type).join("+") || "aucun"}`, { ag: "veilleur" });   // lot 54
  } catch (e) { jvBN("erreur", "veilleur", "pas de réseau", { ag: "veilleur" }); return null; }
  const m = /^\[([a-z]+)\]\s*(.+)$/i.exec(txt);
  const h = /^RIEN\b/i.test(txt) || !m ? { j, k: "", t: "", rien: 1, sig: S.map(s => s.k).join(" ") } : { j, k: JV_VEIL_KINDS[m[1].toLowerCase()] ? m[1].toLowerCase() : S[0].k, t: m[2].trim().slice(0, 400), avis: null, livre: 0, sig: S.map(s => s.k).join(" ") };
  const sujet = h.t ? jvVeilSujet(h.t, jvVeilTaches()) : null;
  if (sujet) { h.suj = sujet.id; if (jvVeilTu(sujet)) Object.assign(h, { k: "", t: "", rien: 1 }); }   // il en a reparlé pendant le silence : rien
  const v2 = jvVeil(); v2.hist = v2.hist.filter(x => x.j !== j || x.avis);   // un pressentiment déjà jugé reste dans son histoire
  v2.hist.push(h); v2.hist = v2.hist.slice(-40); LS.set(JV_VEIL_LS, v2);
  try { jvVeilleurLivre(); } catch (e) {}
  return h;
}
/* le matin, une fois : une carte dans la conversation et la bulle au rond, avec « bien vu » et « à côté » */
function jvVeilleurLivre(force){
  if (!force && l1Muet()) return false;   // lot 1 : suspendu ou heures calmes, il attend
  const h = jvVeilJour(); if (!h || !h.t || h.livre) return false;   // une seule fois par pressentiment
  const n = new Date(); if (!force && n.getHours() < 6) return false;
  if (!force && (document.hidden || JV.busy || JV_BULLE || document.querySelector(".sheet.show") || (typeof listening !== "undefined" && listening))) return false;   // pas par-dessus un écran ouvert
  if (!force && typeof jvBriefOn === "function" && jvBriefOn() && LS.get("copilote_brief", "") !== ymd(n) && n.getHours() < 10) return false;   // après le brief du matin, s'il y en a un
  const v = jvVeil(), x = v.hist.slice().reverse().find(e => e.j === h.j && e.t === h.t); if (x) { x.livre = Date.now(); LS.set(JV_VEIL_LS, v); }
  const card = h.k === "choix" ? { r: "p", k: "choix", t: h.t, st: "", j: h.j, suj: h.suj, sp: h.sp } : { r: "p", k: "pressent", t: h.t, st: "", j: h.j };
  if (cvVisible()) { JV.view.push(card); try { cvSave(); } catch (e) {} try { cvPaint(); } catch (e) {} return true; }
  let B = null; try { B = jvBulle(""); } catch (e) {}   // la bulle d'abord : ses boutons sont ceux des cartes ajoutées après elle
  JV.view.push(card); try { cvSave(); } catch (e) {}
  if (B && B.fin) { B.suite = true; B.dire(h.t); B.fin([card]); }   // il répond aux boutons, le micro reste fermé
  else toast("Un pressentiment", "voir", () => openConv(), 12000);
  return true;
}
function jvVeilleurAvis(avis, j){
  const v = jvVeil(), h = v.hist.slice().reverse().find(e => e.t && e.j === (j || ymd(new Date()))) || (!j && v.hist.slice().reverse().find(e => e.t && !e.avis));
  if (!h || !h.t) return false;
  const avant = h.avis; h.avis = avis;
  const F = { bien: 1.3, cote: .7 };
  if (h.k && avant !== avis) { let w = v.w[h.k] || 1; if (avant && F[avant]) w /= F[avant]; w *= F[avis] || 1; v.w[h.k] = Math.round(Math.max(.25, Math.min(3, w)) * 100) / 100; }
  LS.set(JV_VEIL_LS, v);
  JV.view.forEach(c => { if (c.r === "p" && c.k === "pressent" && c.j === h.j) c.st = avis === "bien" ? "ok" : "non"; });
  try { cvSave(); } catch (e) {}
  return true;
}
/* « bien vu » / « à côté », à la voix ou tapé, juste après le pressentiment */
function jvAvisDemande(text){
  const h = jvVeilJour(); if (!h || !h.t || !h.livre || h.avis) return null;
  let n = jvNorm34(text), nom = false; if (!n || n.length > 60) return null;
  const noms = [...new Set([jvNom(), "nestor", "jarvis"].map(jvNorm34).filter(Boolean))].join("|");
  n = n.replace(new RegExp("^(?:dis |eh |bon |alors )?(?:" + noms + ") "), () => { nom = true; return ""; }).replace(new RegExp(" (?:" + noms + ")$"), () => { nom = true; return ""; }).trim();
  const der = JV.view[JV.view.length - 1], juste = !!(der && der.k === "pressent" && !der.st);
  if (!nom && (!juste || Date.now() - h.livre > 30 * 60000)) return null;   // sinon « exactement » répondrait à autre chose
  const B = nom ? /^(?:(?:c est |ca c est |t as |tu as |alors la |la )?(?:bien vu|vu juste|bien joue|exact|exactement|pas faux|tout a fait|excellent|pile poil))(?: monsieur)?$/ : /^(?:(?:c est |ca c est |t as |tu as |la )?(?:bien vu|vu juste))(?: monsieur)?$/;
  const C = nom ? /^(?:(?:c est |t es |tu es |t as |tu as |la )?(?:tout )?(?:a cote|a cote de la plaque|rien a voir|pas du tout|non pas vraiment|faux|bof))(?: monsieur)?$/ : /^(?:(?:c est |t es |tu es |t as |tu as |la )?(?:tout )?(?:a cote|a cote de la plaque))(?: monsieur)?$/;
  if (B.test(n)) return "bien";
  if (C.test(n)) return "cote";
  return null;
}
function jvAvisRepond(avis, text, src){
  jvVeilleurAvis(avis);
  jvNestorDit(text, avis === "bien" ? "Je le note. J'aurai l'œil sur ce genre de choses." : "Noté. Je viserai mieux demain.", src);
  return true;
}
{ const f = jvCommandeVoix; jvCommandeVoix = function(text){ const a = jvFcOn() ? null : jvAvisDemande(text); if (a) return jvAvisRepond(a, text, JV_SRC34 || "voix"); return f.apply(this, arguments); }; }
{ const f = cvSend; cvSend = async function(text, opt){ const conv = !(opt && (opt.cercle || opt.phrase)), a = conv && !JV.busy && !jvFcOn() ? jvAvisDemande(text) : null; if (a) return jvAvisRepond(a, String(text || "").trim(), opt && opt.voix ? "voix" : "texte"); return f.apply(this, arguments); }; }
{ const f = cvDecide; cvDecide = async function(i, ok){
  const p = JV.view[i];
  if (p && p.r === "p" && p.k === "pressent") { if (!p.st) { jvVeilleurAvis(ok ? "bien" : "cote", p.j); p.st = ok ? "ok" : "non"; try { await cvSave(); } catch (e) {} } try { cvPaint(); } catch (e) {} try { if (JV_BULLE) jvBulleActions(JV_BULLE); } catch (e) {} return; }
  return f.apply(this, arguments);
}; }
/* ses trois choix : la fiche pour fixer la date, la conversation pour découper, la suppression (avec « annuler ») */
{ const f = cvDecide; cvDecide = async function(i, ok){
  const p = JV.view[i];
  if (!p || p.r !== "p" || p.k !== "choix") return f.apply(this, arguments);
  if (p.st || !ok) return;
  if (p.sp !== SPACE) switchSpace(p.sp);
  const it = (S.items || []).find(x => x.id === p.suj);
  p.st = it ? ok : "parti"; try { await cvSave(); } catch (e) {} try { cvPaint(); } catch (e) {}
  if (!it) return;
  if (ok === "abandon") return deleteItem(it);
  try { jvBulleFerme(false); } catch (e) {}
  if (ok === "date") { hide(); openEdit(it); }
  else { openConv(); cvSend(`Aide-moi à découper « ${it.title} » en petites étapes.`); }
}; }
const JV_CHOIX = [["date", "date ferme"], ["decoupe", "découper"], ["abandon", "abandonner"]];
const JV_CHOIX_FAIT = { date: "date ferme", decoupe: "on la découpe", abandon: "abandonnée", parti: "déjà réglée" };
/* Nestor sait ce qu'il a pressenti ce matin (s'il en parle) */
{ const f = cvContexte; cvContexte = async function(){
  let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
  try { const h = jvVeilJour(); if (h && h.t && h.livre) return c + `\nTon pressentiment de ce matin (le veilleur, n'y reviens que s'il en parle) : « ${h.t} »${h.avis ? " — son avis : " + (h.avis === "bien" ? "bien vu" : "à côté") : ""}`; } catch (e) {}
  return c;
}; }
const jvVeilTic = () => { if (l1Susp()) return; try { jvVeilleurNuit().then(() => jvVeilleurLivre()).catch(() => {}); } catch (e) {} };
setInterval(jvVeilTic, 20 * 60000); setTimeout(jvVeilTic, 30000);
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(jvVeilTic, 6000); });
/* réglages (page Nestor) et rapport technique */
function jvVeilleurPeins(){
  if (!$("cvVeilChk")) return;
  $("cvVeilChk").checked = CFG.jvVeilleur !== false;
  const v = jvVeil(), H = v.hist.filter(h => h.t), b = H.filter(h => h.avis === "bien").length, c = H.filter(h => h.avis === "cote").length, d = H[H.length - 1];
  $("cvVeilSt").innerHTML = (d ? `Dernier (${esc(d.j)}) : « ${esc(d.t)} »${d.avis ? " · " + (d.avis === "bien" ? "bien vu" : "à côté") : ""}` : "Pas encore de pressentiment.") + (b + c ? `<br>Tes avis : bien vu ${b}, à côté ${c}` : "")
    + (Object.keys(v.w).length ? `<br>Ce qu'il a appris : ${esc(Object.entries(v.w).sort((x, y) => y[1] - x[1]).map(([k, w]) => `${JV_VEIL_KINDS[k] || k} ${w >= 1.2 ? "↑" : w <= .8 ? "↓" : "="}`).join(", "))}` : "");
}
{ const f = paintMem; paintMem = function(){ const r = f.apply(this, arguments); try { if (REG_CUR === "nestor") jvVeilleurPeins(); } catch (e) {} return r; }; }
$("cvVeilChk").onchange = () => { CFG.jvVeilleur = $("cvVeilChk").checked; saveCfg(); };
$("cvVeilGo").onclick = async () => { const b = $("cvVeilGo"); b.textContent = "il réfléchit…"; try { const h = await jvVeilleurNuit(true); if (h && h.t) { try { hide(); } catch (e) {} setTimeout(() => jvVeilleurLivre(true), 350); } else toast("rien qui vaille un pressentiment pour l'instant"); } catch (e) {} b.textContent = "un pressentiment maintenant"; jvVeilleurPeins(); };
{ const f = jvRapportTech; jvRapportTech = async function(){
  const t = await f.apply(this, arguments), v = jvVeil(), dep = ymd(new Date(Date.now() - 7 * 864e5)), H = v.hist.filter(h => h.j >= dep);
  const L = ["", "5. LE VEILLEUR", `- ${H.filter(h => h.t).length} pressentiment(s), ${H.filter(h => h.rien).length} matin(s) sans · bien vu ${H.filter(h => h.avis === "bien").length} · à côté ${H.filter(h => h.avis === "cote").length} · sans avis ${H.filter(h => h.t && !h.avis).length}`,
    `- poids appris : ${Object.entries(v.w).map(([k, w]) => `${k} ${String(w).replace(".", ",")}`).join(" · ") || "aucun"}`];
  H.forEach(h => L.push(`  ${h.j} · ${h.t ? "[" + h.k + "]" : "rien"} · signaux : ${(CFG.jvRapportExtraits === true ? h.sig : String(h.sig || "").replace(/\bsommeil\b/g, "santé")) || "-"}${h.avis ? " · " + (h.avis === "bien" ? "bien vu" : "à côté") : ""}${CFG.jvRapportExtraits === true && h.t ? "\n      « " + h.t + " »" : ""}`));
  return t.replace("\n\n6. POUR LA SÉANCE", "\n" + L.join("\n") + "\n\n6. POUR LA SÉANCE");
}; }


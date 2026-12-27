/* ===================================================================================================
   Atelier voix : il lit un texte puis répond librement ; on en tire les mots que la dictée rate,
   la durée de ses pauses et ses tournures. L'audio n'est pas gardé ; le résultat reste dans le téléphone.
   =================================================================================================== */
const AV_LS = "copilote_atelier";
const AV_LECTURE = [
  "Bon, alors, je commence tranquillement. Ce matin je me suis levé un peu tôt, j'ai bu un café, et j'ai regardé ce que j'avais à faire dans la journée. Il y a deux ou trois choses urgentes, et puis le reste, on verra bien. Je vais te parler comme je parle d'habitude, sans chercher à bien articuler, parce que c'est comme ça que tu dois me comprendre.",
  "Rappelle-moi d'appeler le client demain matin, vers neuf heures et demie. Non, plutôt en début d'après-midi, quand je serai sorti de réunion. Et ajoute aussi qu'il faut que je lui envoie le devis avant la fin de la semaine. Si je ne l'ai pas fait jeudi soir, tu me le redis, parce que je risque d'oublier.",
  "Sur le chantier, j'ai vérifié la baie de brassage. Il manque un bandeau, deux cordons et un injecteur PoE. La borne Ubiquiti ne démarre pas, je pense que c'est l'alimentation ou alors le câble. Le pont radio Cambium, lui, fonctionne, mais le lien ePMP décroche de temps en temps quand il y a du vent.",
  "Pour le contrôle d'accès, il faut prévoir un lecteur de badge, une ventouse, un bouton poussoir et un déclencheur manuel. L'interphone deux N est déjà posé. Il me reste la mise en service, les réglages, et la formation des utilisateurs. Après ça je rédigerai le DOE, avec les photos et les plans.",
  "La visite technique de vendredi, je la garde. On doit regarder la vidéoprotection, compter les caméras, repérer les chemins de câbles et voir s'il faut une nacelle. Note aussi que le commercial veut un retour rapide, et que le responsable d'agence attend un point sur le dossier avant lundi.",
  "Note ça : la barrière automatique, le client fournit l'alimentation, moi je fais la pose sur le massif, j'ajoute le récepteur et les dix télécommandes. Il faut que je vérifie si c'est du douze ou du vingt-quatre volts avant de commander quoi que ce soit, sinon je vais me retrouver coincé sur place.",
  "Dimanche je vais au practice. Je veux travailler mon swing avec les bâtons d'alignement, surtout avec l'hybride quatre, parce qu'il part souvent à droite. Au fer huit je suis à peu près régulier. Avec le driver, par contre, c'est encore au petit bonheur. Si le temps le permet, je ferai neuf trous sur le par trois.",
  "À la maison, mets le chauffage à dix-neuf degrés et baisse-le à dix-sept pour la nuit. Éteins la lumière du salon, ferme les volets, et dis-moi la température de la chambre. Demain matin, réveille-moi à six heures quarante-cinq, et lance un minuteur de douze minutes pour les pâtes.",
  "Qu'est-ce que j'ai à l'agenda cette semaine ? Est-ce que j'ai des mails importants ? Lis-moi les derniers messages, et réponds que j'arrive dans un quart d'heure. Quel temps il fait demain, et est-ce qu'il y a des bouchons sur la route ? Sinon je prends le bus, donne-moi le prochain passage.",
  "Ajoute à la liste de courses du lait, des œufs, du café, de la lessive et du papier cuisson. Pense aussi au cadeau pour l'anniversaire, je n'ai toujours pas d'idée. Et puis, tiens, retiens que la voiture doit passer au contrôle technique, la personnelle, pas l'utilitaire. Je te dirai la date quand j'aurai pris le rendez-vous.",
  "Alors attends, je réfléchis. En fait non, annule ce que je viens de dire. Ce n'est pas mardi, c'est mercredi. Enfin, mercredi ou jeudi, ça dépend de la réunion. Bon, mets mercredi, et si ça change je te le dirai. Voilà, c'est à peu près comme ça que je parle quand je cherche mes idées.",
];
const AV_LIBRE = [
  "Raconte ta journée d'hier, comme ça vient.",
  "Explique un problème que tu as eu sur un chantier et comment tu t'en es sorti.",
  "Qu'est-ce que tu dois faire cette semaine ? Réfléchis à voix haute, prends ton temps.",
  "Dicte un message à quelqu'un de proche pour organiser un repas.",
  "Parle de ta dernière séance de golf : ce qui a marché, ce qui n'a pas marché.",
  "Demande à Nestor, à ta façon, trois choses que tu lui demandes souvent.",
];

/* les noms viennent du téléphone, jamais du code */
function avNoms(){
  const set = new Set(), add = s => { s = (s || "").trim(); if (s && s.length > 1 && s.length < 40 && !/\d/.test(s)) set.add(s); };
  (CFG.jvLexique || []).forEach(add);
  for (const sp of ["pro", "perso"]) {
    const c = sp === SPACE ? CFG : ((CFG.sp && CFG.sp[sp]) || {});
    (c.ch || "").split("\n").forEach(l => add(l.split(":")[0]));
    (c.team || "").split(",").forEach(add);
    (c.contacts || "").split("\n").forEach(l => add(l.split(":")[0]));
  }
  return [...set].slice(0, 30);
}
function avEtapes(){
  const n = avNoms(), L = AV_LECTURE.map(t => ({ k: "lire", t }));
  if (n.length) L.push({ k: "lire", t: "Voici les noms dont je parle souvent. " + n.join(", ") + "." });
  return L.concat(AV_LIBRE.map(t => ({ k: "libre", t })));
}

/* ---------- ce qu'il a lu contre ce qui a été compris ---------- */
/* les nombres et les heures s'écrivent en chiffres ou en lettres : ils ne comptent ni en juste ni en faux */
const AV_NOMBRE = /\d|^(?:zero|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze|treize|quatorze|quinze|seize|vingt|trente|quarante|cinquante|soixante|cent|mille|heures?|h|demie?|quart)$/;
const avMots = t => (String(t || "").match(/[\p{L}\p{N}]+/gu) || []).filter(m => !AV_NOMBRE.test(cvNorm(m)));
function avCompare(attendu, entendu){
  const A = avMots(attendu), B = avMots(entendu), a = A.map(cvNorm), b = B.map(cvNorm), n = a.length, m = b.length;
  const D = Array.from({ length: n + 1 }, (_, i) => { const r = new Int32Array(m + 1); r[0] = i; return r; });
  for (let j = 0; j <= m; j++) D[0][j] = j;
  for (let i = 1; i <= n; i++) for (let j = 1; j <= m; j++) D[i][j] = Math.min(D[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1), D[i - 1][j] + 1, D[i][j - 1] + 1);
  const erreurs = []; let i = n, j = m, justes = 0, x = [], y = [];
  const vide = () => {
    /* les mots recollés ne sont pas des erreurs */
    const vu = y.join(" "), dit = x.join(" "), v = cvNorm(y.join("")), d = cvNorm(x.join(""));
    if (x.length && y.length && x.length <= 4 && y.length <= 4 && v !== d && d.length > 2) erreurs.unshift([vu, dit]);
    x = []; y = [];
  };
  while (i || j) {
    if (i && j && a[i - 1] === b[j - 1] && D[i][j] === D[i - 1][j - 1]) { vide(); justes++; i--; j--; }
    else if (i && j && D[i][j] === D[i - 1][j - 1] + 1) { x.unshift(A[--i]); y.unshift(B[--j]); }
    else if (i && D[i][j] === D[i - 1][j] + 1) x.unshift(A[--i]);
    else y.unshift(B[--j]);
  }
  vide();
  return { justes, total: n, erreurs };
}
/* les silences entre deux moments de parole, en secondes (niveaux : un par tranche de `pas` secondes) */
function avPauses(niveaux, pas){
  if (niveaux.length < 8) return [];
  const tri = niveaux.slice().sort((a, b) => a - b), bruit = tri[Math.floor(tri.length * .1)], voix = tri[Math.floor(tri.length * .9)];
  const seuil = Math.max(.01, bruit + (voix - bruit) * .18), P = [];
  let parle = false, vide = 0;
  for (const v of niveaux) {
    if (v > seuil) { if (parle && vide * pas >= .4) P.push(Math.round(vide * pas * 10) / 10); parle = true; vide = 0; }
    else vide++;
  }
  return P;
}
/* le délai de fin de dictée qui laisse passer 9 pauses sur 10 */
function avDelai(pauses){
  if (!pauses.length) return null;
  const tri = pauses.slice().sort((a, b) => a - b), p90 = tri[Math.min(tri.length - 1, Math.floor(tri.length * .9))];
  return { p90, sil: [1, 1.5, 2, 3, 5].find(s => s >= p90 + .2) || 5 };
}
/* cochés d'office : seulement ses noms et son métier ; un mot courant mal entendu une fois ne doit pas devenir une règle */
function avSur(dit){
  const V = new Set(voxBias().slice(1).concat(avNoms()).flatMap(avMots).map(cvNorm).filter(m => m.length > 2 && !/^(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|midi|mails?|mets|des|les|une)$/.test(m)));
  return avMots(dit).some(m => V.has(cvNorm(m)));
}
function avBilan(R){
  let justes = 0, total = 0; const E = new Map(), P = [], libres = [];
  for (const r of R) {
    if (!r) continue;
    if (r.k === "lire") { const c = avCompare(r.attendu, r.texte); justes += c.justes; total += c.total;
      for (const [vu, dit] of c.erreurs) { const k = cvNorm(vu) + "|" + cvNorm(dit), e = E.get(k) || { vu, dit, n: 0 }; e.n++; E.set(k, e); } }
    else { P.push(...r.pauses); if (r.texte) libres.push(r.texte); }
  }
  return { score: total ? Math.round(justes / total * 100) : null, erreurs: [...E.values()].sort((a, b) => b.n - a.n).slice(0, 20), delai: avDelai(P), pauses: P.length, libres };
}

/* ---------- le micro : sans arrêt tout seul, c'est lui qui dit quand il a fini ---------- */
let AV = null;
async function avMicro(){
  const casque = await jvCasqueOuvre();
  let stream; try { stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: true, autoGainControl: true, channelCount: 1 } }); }
  catch (e) { jvCasqueRend(casque); toast("autorise le micro pour Nestor"); return null; }
  const AC = window.AudioContext || window.webkitAudioContext, ac = new AC(); if (ac.state === "suspended") { try { await ac.resume(); } catch (e) {} }
  const src = ac.createMediaStreamSource(stream), proc = ac.createScriptProcessor(4096, 1, 1), mute = ac.createGain(), niveaux = [], chunks = [];
  mute.gain.value = 0;
  proc.onaudioprocess = ev => { const x = ev.inputBuffer.getChannelData(0); let s = 0; for (let i = 0; i < x.length; i++) s += x[i] * x[i]; niveaux.push(Math.sqrt(s / x.length)); };
  src.connect(proc); proc.connect(mute); mute.connect(ac.destination);
  const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/ogg;codecs=opus", "audio/mp4"].find(m => MediaRecorder.isTypeSupported(m)) || "";
  const mr = new MediaRecorder(stream, mime ? { mimeType: mime, audioBitsPerSecond: 32000 } : undefined);
  mr.ondataavailable = e => { if (e.data && e.data.size) chunks.push(e.data); };
  mr.start(1000);
  const t0 = Date.now();
  return { t0, stop: () => new Promise(res => {
    let fait = false;
    const fin = () => {
      if (fait) return; fait = true;
      stream.getTracks().forEach(t => t.stop()); try { proc.disconnect(); ac.close(); } catch (e) {} jvCasqueRend(casque);
      const type = (mr.mimeType || mime || "audio/webm").split(";")[0];
      res({ blob: chunks.length ? new Blob(chunks, { type }) : null, type, dur: (Date.now() - t0) / 1000, niveaux, pas: 4096 / ac.sampleRate });
    };
    mr.onstop = fin; try { mr.stop(); } catch (e) { fin(); } setTimeout(fin, 1500);
  }) };
}
async function avTranscrit(r){
  const fd = new FormData(), ext = /mp4/.test(r.type) ? "m4a" : /ogg/.test(r.type) ? "ogg" : "webm";
  fd.append("key", CFG.mkey); fd.append("jeton", jetonMem()); fd.append("device", DEVICE); fd.append("dur", String(Math.ceil(r.dur)));
  fd.append("file", new File([r.blob], "atelier." + ext, { type: r.type }));
  voxBias().forEach(b => fd.append("bias", b));
  let j = null;
  try { const resp = await fetch(V_FN, { method: "POST", headers: { Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: fd }); j = await resp.json(); } catch (e) {}
  if (j && (j.ok || j.capped)) voxStore(j);
  return j && j.ok ? String(j.text || "").trim() : null;
}

/* ---------- l'écran ---------- */
const avLit = () => LS.get(AV_LS, null) || { i: 0, R: [] };
function avFerme(){
  if (!AV) return;
  clearInterval(AV.tick); if (AV.rec) AV.rec.stop(); AV.box.remove(); AV = null; screenOn(false);
}
function avOuvre(){
  if (AV) return;
  if (!voxOn()) { toast("l'atelier a besoin de Voxtral (Réglages › Reconnaissance vocale)", "", null, 6000); return; }
  if (listening) stopListen(); hide(); idle(); screenOn(true);
  const box = document.createElement("div"); box.id = "atelier";
  box.style.cssText = "position:fixed;inset:0;z-index:60;background:var(--bg);color:var(--fg);overflow:auto;padding:calc(20px + var(--sat)) 24px calc(30px + var(--sab))";
  document.body.appendChild(box); AV = { box, rec: null, E: avEtapes() };
  avPeint();
}
function avPeint(msg){
  if (!AV) return;
  const S0 = avLit(), E = AV.E, e = E[S0.i];
  const tete = `<div style="display:flex;justify-content:space-between;align-items:center"><div class="lab" style="margin:0">Atelier voix</div><button id="avX">fermer</button></div>`;
  if (!e) return avFin(tete);
  AV.box.innerHTML = tete + `<p class="small">${S0.i + 1} sur ${E.length} · ${e.k === "lire" ? "lis à voix haute, à ton rythme" : "réponds comme ça vient, les pauses comptent"}</p>`
    + `<p style="font-size:${e.k === "lire" ? 21 : 23}px;line-height:1.55;margin:18px 0 24px">${esc(e.t)}</p>`
    + `<p class="small" id="avSt">${esc(msg || "")}</p>`
    + `<div class="foot"><div class="l">${S0.i ? `<button id="avPrec">précédent</button>` : ""}<button id="avSaute">passer</button></div><button class="ok" id="avGo">je commence</button></div>`;
  $("avX").onclick = avFerme;
  if ($("avPrec")) $("avPrec").onclick = () => avVa(-1);
  $("avSaute").onclick = () => avVa(1);
  $("avGo").onclick = () => AV.rec ? avArrete() : avLance();
}
function avVa(d){ if (!AV || AV.rec || AV.occupe) return; const S0 = avLit(); S0.i = Math.max(0, S0.i + d); LS.set(AV_LS, S0); avPeint(); }
async function avLance(){
  const A = AV; if (A.occupe) return; A.occupe = true;
  const rec = await avMicro(); A.occupe = false;
  if (!rec) return;
  if (AV !== A) { rec.stop(); return; }
  A.rec = rec; $("avGo").textContent = "j'ai fini";
  A.tick = setInterval(() => { const s = (Date.now() - rec.t0) / 1000; $("avSt").textContent = "je t'écoute · " + fmtSec(s); if (s >= 120) avArrete(); }, 500);
}
async function avArrete(){
  const A = AV; if (!A || !A.rec || A.occupe) return;
  A.occupe = true; clearInterval(A.tick); const rec = A.rec; A.rec = null; $("avSt").textContent = "je transcris…"; $("avGo").disabled = true;
  const r = await rec.stop(), texte = r.blob && r.dur >= 1 ? await avTranscrit(r) : null;
  if (AV !== A) return;
  A.occupe = false;
  if (!texte) { avPeint("je n'ai pas pu transcrire : recommence cet écran"); return; }
  const S0 = avLit(), e = A.E[S0.i];
  S0.R[S0.i] = { k: e.k, attendu: e.k === "lire" ? e.t : "", texte, pauses: e.k === "libre" ? avPauses(r.niveaux, r.pas) : [] };
  S0.i++; LS.set(AV_LS, S0); avPeint();
}
function avFin(tete){
  const B = avBilan(avLit().R), avant = CFG.av && CFG.av.score;
  const ligne = (id, t, coche = true) => `<label class="small" style="display:flex;gap:10px;align-items:flex-start;margin-top:10px"><input type="checkbox" data-av="${id}"${coche ? " checked" : ""} style="width:auto"><span>${t}</span></label>`;
  AV.box.innerHTML = tete
    + (B.score == null ? "" : `<p style="font-size:21px;margin-top:18px">Il a bien compris ${B.score} mots sur 100${avant != null ? ` (la dernière fois : ${avant})` : ""}.</p>`)
    + (B.delai ? `<div class="lab">Ton rythme</div><p class="small">${B.pauses} pauses mesurées ; 9 sur 10 durent moins de ${String(B.delai.p90).replace(".", ",")} s.</p>` + ligne("sil", `attendre ${String(B.delai.sil).replace(".", ",")} s de silence avant de couper${CFG.vDirect ? " (et couper la dictée en direct)" : ""}`) : "")
    + `<div class="lab">Ce qu'il entend mal</div>` + (B.erreurs.length ? B.erreurs.map((e, k) => ligne(k, `tu dis <b>${esc(e.dit)}</b>, il écrit « ${esc(e.vu)} »${e.n > 1 ? " · " + e.n + " fois" : ""}`, avSur(e.dit))).join("") : `<p class="small">Rien à signaler.</p>`)
    + `<p class="small">Seuls tes noms et les mots du métier sont cochés d'office. En validant, Nestor retient aussi tes tournures à partir de tes réponses libres (Claude, moins d'un centime).</p>`
    + `<div class="foot"><div class="l"><button id="avZero">tout refaire</button></div><button class="ok" id="avOk">valider</button></div>`;
  $("avX").onclick = avFerme;
  $("avZero").onclick = () => { LS.set(AV_LS, { i: 0, R: [] }); avPeint(); };
  $("avOk").onclick = () => avApplique(B, [...AV.box.querySelectorAll("[data-av]")].filter(c => c.checked).map(c => c.dataset.av));
}
async function avApplique(B, choix){
  const corr = choix.filter(c => c !== "sil").map(c => [B.erreurs[+c].vu, B.erreurs[+c].dit]);
  if (B.delai && choix.includes("sil")) { CFG.silence = B.delai.sil; CFG.vDirect = false; }
  const mots = corr.map(c => c[1]), deja = new Set(mots.map(cvNorm));
  CFG.jvLexique = [...new Set(mots)].concat((CFG.jvLexique || []).filter(m => !deja.has(cvNorm(m)))).slice(0, 40);
  CFG.av = { at: Date.now(), score: B.score, p90: B.delai ? B.delai.p90 : null, corr, style: (CFG.av && CFG.av.style) || "" };
  saveCfg(); LS.set(AV_LS, { i: 0, R: [] });
  const libres = B.libres.join("\n\n").slice(0, 6000);
  avFerme(); toast("c'est retenu", "", null, 3000);
  if (CFG.key && libres) {
    try {
      CFG.av.style = (await claudeText("Voici des réponses dictées par une personne, transcrites automatiquement. En 5 lignes au plus, décris sa façon de PARLER, pour aider à comprendre ses demandes à la voix : tournures qui reviennent, mots qu'il emploie pour d'autres, manière de se corriger ou d'enchaîner. Rien sur sa vie, ses proches, sa santé ni sa personnalité. Réponds par les lignes seules.", libres, 300)).slice(0, 600);
      saveCfg();
    } catch (e) {}
  }
}

{ const f = jvSysApprend; jvSysApprend = function(){
    const A = CFG.av || {};
    return f.apply(this, arguments)
      + ((A.corr || []).length ? "\n\nErreurs habituelles de sa dictée (quand le contexte s'y prête, lis le second à la place du premier)\n" + A.corr.map(c => `« ${c[0]} » → ${c[1]}`).join(" ; ") : "")
      + (A.style ? "\n\nSa façon de parler\n" + A.style : "");
  }; }
{ const f = jvRapportTech; jvRapportTech = async function(){
    let t = await f.apply(this, arguments);
    const A = CFG.av; if (A) t += `\n\nATELIER VOIX\nfait le ${jvDt34(A.at)} · compris ${A.score} % · pauses 9/10 sous ${A.p90} s · ${(A.corr || []).length} correction(s) · silence réglé à ${CFG.silence} s`;
    return t;
  }; }
document.addEventListener("visibilitychange", () => { if (document.hidden && AV && AV.rec) { clearInterval(AV.tick); AV.rec.stop(); AV.rec = null; avPeint("enregistrement interrompu : recommence cet écran"); } });
{ const s = $("sSil"); if (s) { const b = document.createElement("button"); b.id = "avOuvrir"; b.className = "ghost"; b.style.cssText = "margin-top:12px;text-decoration:underline"; b.textContent = "Atelier voix : lui apprendre ma façon de parler (10 min)"; b.onclick = avOuvre; s.nextElementSibling.after(b); } }

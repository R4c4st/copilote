/* ===== écoute : Voxtral (enregistrement → transcription Mistral) ou reco Google du téléphone ===== */
let LISTEN_OPTS = {}, nsT = null;
const listenHint = o => o.cr ? "compte rendu · je t'écoute" : o.follow ? "une correction ? sinon je me tais" : "je t'écoute";
function startListen(opts){
  try { if (typeof jvChauffeHaiku === "function") jvChauffeHaiku(); } catch (e) {}   // lot 37 : Haiku se prépare pendant qu'il parle
  try { if (typeof jvChauffeDictee === "function") jvChauffeDictee(); } catch (e) {}   // lot vitesse : le majordome aussi
  opts = opts || {};
  if ($("ring").classList.contains("think") || !micAwake()) return;
  opts._gen = ++MIC_GEN;
  LISTEN_OPTS = opts;
  if (!opts.follow) FOLLOW = 0;
  if (opts.auto) HANDS_FREE = true; else if (!opts.keepHF) HANDS_FREE = false;
  hush();
  if (voxOn()) return startRec(opts);
  startListenSR(opts);
}
function startListenSR(opts){
  opts = opts || {};
  if (!SR) { startType(); return; }
  finalTxt = ""; interim = "";
  rec = new SR(); rec.lang = "fr-FR"; rec.continuous = true; rec.interimResults = true;
  clearTimeout(nsT);
  if (opts.noSpeech) nsT = setTimeout(() => { if (listening && !finalTxt && !interim) { stopListen(); idle(); } }, opts.noSpeech);
  rec.onresult = e => {
    clearTimeout(nsT); JV_SR_DER = Date.now(); srErr = 0;
    kickT = performance.now(); const R = $("ring"); R.classList.add("kick"); clearTimeout(R._k); R._k = setTimeout(() => R.classList.remove("kick"), 160);
    interim = "";
    for (let i = e.resultIndex; i < e.results.length; i++) {
      const r = e.results[i];
      if (r.isFinal) finalTxt += (finalTxt ? ". " : "") + r[0].transcript.trim(); else interim += r[0].transcript;
    }
    $("live").innerHTML = esc(finalTxt) + (interim ? ` <i>${esc(interim)}</i>` : "");
    const all = (finalTxt + " " + interim).trim();
    const endRx = /[\s.,]*(c'?est tout|fin de la note|over)[\s.!]*$/i;
    if (endRx.test(norm(all).replace(/é/g, "e")) || endRx.test(all)) {
      finalTxt = all.replace(endRx, "").trim(); interim = ""; clearTimeout(silT); validate(); return;
    }
    clearTimeout(silT);
    if (CFG.silence > 0 && all) silT = setTimeout(() => { if (listening) validate(); }, jvSilFin(all) * 1000);
  };
  let srErr = 0;   // hors ligne, la dictée Google ne redémarre plus en boucle
  rec.onend = () => { if (listening && micAwake() && srErr < 3) { try { rec.start(); } catch (e) {} } else if (listening) { listening = false; idle(); if (srErr >= 3) toast("la dictée ne répond pas · réseau ?"); } };
  rec.onerror = e => { if (e.error === "not-allowed") { listening = false; idle(); toast("autorisez le micro"); } else if (e.error === "network") srErr++; };
  listening = true; ringState("on"); hint(listenHint(opts)); screenOn(true);
  $("acts").classList.add("show"); $("alt").style.display = "none";
  try { rec.start(); } catch (e) {}
  vib(12);
}
function stopListen(){ listening = false; clearTimeout(silT); clearTimeout(nsT); try { rec && rec.stop(); } catch (e) {} rec = null; if (VOICE) stopRec(); }
function validate(){
  if (typing) { const t = $("typed").value; idle(); capture(t, "texte"); return; }
  const o = LISTEN_OPTS || {}, ctx = o.cr ? { cr: o.cr } : undefined;
  try { jvEcouteFin(VOICE ? VOICE.lastLoud : JV_SR_DER, VOICE ? "voxtral" : "google"); if (VOICE && JV_ECOUTE) { JV_ECOUTE.br = jvBruitDb(VOICE); JV_BRUIT = { db: JV_ECOUTE.br, at: Date.now(), casque: !!VOICE.casque }; } } catch (e) {}   // lot 34 : le chrono de l'écoute ; lot 51 : le bruit
  if (VOICE) { listening = false; clearTimeout(silT); $("acts").classList.remove("show"); vib(8); try { ringState("think"); } catch (e) {} stopRec().then(r => sendVox(r, o)); return; }
  const t = (finalTxt + " " + interim).trim(); stopListen(); $("acts").classList.remove("show"); capture(t, "voix", undefined, ctx);
}

/* --- Voxtral --- */
const V_FN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/tempo-voice";
const V_USD_MIN = 0.0035;
const curMonth = () => new Date().toLocaleString("sv-SE", { timeZone: "Europe/Paris" }).slice(0, 7);
const voxUse = () => { const u = LS.get("tempo_vox", null); return u && u.month === curMonth() ? u : { month: curMonth(), usd: 0, sec: 0, cap: +CFG.vCap || 2 }; };
/* plafond : on bascule sur Google dès qu'il ne reste plus de quoi payer une dictée max */
const voxCapped = () => { const u = voxUse(); return u.usd + V_USD_MIN * ((+CFG.vMax || 120) / 60) > (u.cap || +CFG.vCap || 2); };
const voxPaused = () => { const p = LS.get("tempo_voxoff", null); return p && p.until > Date.now() ? p : null; };
const voxOn = () => CFG.vMode === "voxtral" && !!CFG.mkey && !!(window.MediaRecorder || window.AudioContext) && !voxCapped() && !voxPaused();
/* le vrai message de Mistral, en clair */
function voxWhy(j){
  let m = (j && j.detail) || "";
  try { const o = JSON.parse(m); m = o.message || (o.error && (o.error.message || o.error)) || o.detail || m; if (typeof m !== "string") m = JSON.stringify(m); } catch (e) {}
  m = String(m).replace(/\s+/g, " ").trim();
  const t = /rate.?limit|too many|requests? per|per.?(second|minute)/i.test(m) ? "trop de demandes d'un coup"
    : /capacity|overload|tier|unavailable|busy/i.test(m) ? "Mistral saturé en ce moment"
    : /budget|spend|quota|credit|billing|payment|plan|subscription|exceeded|limit/i.test(m) ? "plafond, forfait ou paiement du compte Mistral"
    : "";
  return { t, raw: m.slice(0, 140) };
}
let VOICE = null, LAST_AUDIO = null;
const fmtSec = s => Math.floor(s / 60) + ":" + pad(Math.floor(s % 60));
async function startRec(opts){
  let stream, casque = false;
  const gen = opts && opts._gen;
  casque = await jvCasqueOuvre();   // lot 51 : le micro des écouteurs, collé à la bouche, s'ils sont là
  try { stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: true, autoGainControl: true, channelCount: 1 } }); }
  catch (e) { jvCasqueRend(casque); idle(); toast("autorisez le micro pour Nestor"); return; }
  if (!micAwake() || gen !== MIC_GEN) { stream.getTracks().forEach(t => t.stop()); jvCasqueRend(casque); return; }   // tu as quitté Jarvis pendant que le micro s'ouvrait
  const V = VOICE = { stream, chunks: [], pcm: [], pcmLen: 0, t0: Date.now(), spoke: false, loud: 0, lastLoud: Date.now(), floor: null, max: 0, opts, casque };
  const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/ogg;codecs=opus", "audio/mp4"].find(m => window.MediaRecorder && MediaRecorder.isTypeSupported && MediaRecorder.isTypeSupported(m)) || "";
  /* lot 51 : le graphe d'abord — un filtre de voix pour l'enregistrement, une mesure dans la bande de la voix pour la fin de phrase */
  let enreg = stream;
  try {
    const AC = window.AudioContext || window.webkitAudioContext; V.ac = new AC();
    if (V.ac.state === "suspended") { try { await V.ac.resume(); } catch (e) {} }
    const src = V.ac.createMediaStreamSource(stream);
    const hp = V.ac.createBiquadFilter(); hp.type = "highpass"; hp.frequency.value = 90; hp.Q.value = .7;    // grondements, basses de la musique
    const lp = V.ac.createBiquadFilter(); lp.type = "lowpass"; lp.frequency.value = 7600; lp.Q.value = .7;   // souffle, chocs aigus
    const bv = V.ac.createBiquadFilter(); bv.type = "bandpass"; bv.frequency.value = 1000; bv.Q.value = .55; // la bande de la voix (~300–3400 Hz) pour la mesure
    const an = V.ac.createAnalyser(); an.fftSize = 2048; V.an = an; V.anBuf = new Float32Array(an.fftSize);
    src.connect(hp); hp.connect(lp); lp.connect(bv); bv.connect(an);
    if (V.ac.state === "running" && V.ac.createMediaStreamDestination) { const d = V.ac.createMediaStreamDestination(); lp.connect(d); enreg = d.stream; V.filtre = true; }
    V.src = lp;
  } catch (e) { V.an = null; }
  try {
    V.mr = new MediaRecorder(enreg, mime ? { mimeType: mime, audioBitsPerSecond: 32000 } : undefined);
    V.mime = V.mr.mimeType || mime || "audio/webm";
    V.mr.ondataavailable = e => { if (e.data && e.data.size) V.chunks.push(e.data); };
    V.mr.start(1000);
  } catch (e) {
    V.filtre = false;
    try { V.mr = new MediaRecorder(stream, mime ? { mimeType: mime, audioBitsPerSecond: 32000 } : undefined); V.mime = V.mr.mimeType || mime || "audio/webm"; V.mr.ondataavailable = e2 => { if (e2.data && e2.data.size) V.chunks.push(e2.data); }; V.mr.start(1000); } catch (e2) { V.mr = null; }
  }
  /* niveau du micro : anime la constellation, détecte la fin de phrase, et garde une copie WAV 16 kHz (repli) */
  try {
    if (!V.ac) { const AC = window.AudioContext || window.webkitAudioContext; V.ac = new AC(); if (V.ac.state === "suspended") { try { await V.ac.resume(); } catch (e) {} } }
    const src = V.src || V.ac.createMediaStreamSource(stream), proc = V.ac.createScriptProcessor(4096, 1, 1), mute = V.ac.createGain();
    const ratio = V.ac.sampleRate / 16000; V.proc = proc; mute.gain.value = 0;
    proc.onaudioprocess = ev => {
      if (VOICE !== V) return;
      const x = ev.inputBuffer.getChannelData(0);
      let s = 0; for (let i = 0; i < x.length; i++) s += x[i] * x[i];
      let sv = null; if (V.an) { try { V.an.getFloatTimeDomainData(V.anBuf); let q = 0; for (let i = 0; i < V.anBuf.length; i++) q += V.anBuf[i] * V.anBuf[i]; sv = Math.sqrt(q / V.anBuf.length); } catch (e) {} }
      levelTick(V, Math.sqrt(s / x.length), sv);
      const n = Math.floor(x.length / ratio), out = new Int16Array(n);
      for (let i = 0; i < n; i++) { const a = Math.floor(i * ratio), b = Math.min(x.length, Math.floor((i + 1) * ratio)); let m = 0; for (let k = a; k < b; k++) m += x[k]; m /= Math.max(1, b - a); out[i] = Math.max(-1, Math.min(1, m)) * 0x7fff; }
      V.pcm.push(out); V.pcmLen += n;
    };
    src.connect(proc); proc.connect(mute); mute.connect(V.ac.destination);
  } catch (e) { V.proc = null; }
  if (!V.mr && !V.proc) { stream.getTracks().forEach(t => t.stop()); VOICE = null; jvCasqueRend(casque); startListenSR(opts); return; }
  if (!micAwake() || gen !== MIC_GEN || VOICE !== V) { if (VOICE === V) stopRec(); else { try { stream.getTracks().forEach(t => t.stop()); V.ac && V.ac.close(); } catch (e) {} } return; }
  listening = true; ringState("on"); hint(listenHint(opts)); $("live").innerHTML = ""; screenOn(true);
  $("acts").classList.add("show"); $("alt").style.display = "none";
  vib(12);
  V.tick = setInterval(() => recTick(V), 250);
}
function levelTick(V, rms, sv){
  /* lot 51 : la fin de phrase se cale sur l'ambiance (mesurée quand il ne parle pas) et sur le niveau de sa voix,
     mesurés dans la bande de la voix ; plus de seuil plafonné, qui ne voyait jamais le « silence » d'un magasin.
     Le niveau lissé monte lentement (une pointe de musique ne compte pas) et redescend vite (sa fin de phrase se voit tout de suite). */
  V.max = Math.max(V.max || 0, rms);
  const v = sv == null ? rms : sv, n = Date.now();
  if (V.amb == null) { V.amb = v; V.lis = v; V.voix = 0; V.lastFort = n; V.dans = 0; }
  V.lis = v < V.lis ? V.lis * .5 + v * .5 : V.lis * .85 + v * .15;
  const thrOn = Math.max(.012, V.amb * 1.6);                           // il parle
  const r = V.spoke ? .03 : .2;   // l'ambiance se mesure vite avant qu'il parle, puis lentement (~3 s)
  if (V.lis < thrOn && v < thrOn) V.amb = v < V.amb * .5 ? V.amb * .6 + v * .4 : Math.min(.3, V.amb * (1 - r) + v * r);   // son niveau habituel (musique comprise), vite vers le bas si tout se calme, jamais pendant sa voix
  else if (!V.voix || V.lis > V.voix * .7) V.voix = V.voix ? V.voix * .9 + V.lis * .1 : V.lis;   // le niveau de sa voix (pas celui d'une pointe de musique)
  const haut = Math.max(V.voix, thrOn), thrOff = Math.max(.011, V.amb * 1.8, V.amb + (haut - V.amb) * .35), thrFort = Math.max(V.amb * 2.2, V.amb + (haut - V.amb) * .6);
  V.floor = V.amb; V.thrOff = thrOff;
  if (V.voix && V.lis > thrFort) V.lastFort = n;
  if (V.lis > thrOff) V.lastLoud = n;
  V.dans = V.lis > thrOn ? V.dans + 1 : 0; if (V.dans >= 3) V.spoke = true;
  if (v > thrOn) {
    V.loud++;
    const t = performance.now(); if (t - kickT > 110) { kickT = t; const R = $("ring"); R.classList.add("kick"); clearTimeout(R._k); R._k = setTimeout(() => R.classList.remove("kick"), 140); }
  }
}
function recTick(V){
  if (VOICE !== V) return;
  const el = (Date.now() - V.t0) / 1000, max = +CFG.vMax || 120;
  hint(listenHint(V.opts) + " · " + fmtSec(el) + (el > max - 15 ? " · fin dans " + Math.max(0, Math.ceil(max - el)) + " s" : ""));
  if (el >= max) { vib([30, 60, 30]); toast("dictée max atteinte · j'envoie"); validate(); return; }
  if (V.proc && !V.spoke && V.opts.noSpeech && Date.now() - V.t0 > V.opts.noSpeech) { stopRec(); idle(); return; }
  if (V.proc && V.spoke && CFG.silence > 0 && (Date.now() - V.lastLoud > CFG.silence * 1000 || Date.now() - (V.lastFort || V.t0) > CFG.silence * 1000 + 1500)) validate();   // lot 51 : ou plus rien qui ressemble à sa voix depuis un moment
}
function stopRec(){
  const V = VOICE; if (!V) return Promise.resolve(null);
  VOICE = null; clearInterval(V.tick); jvCasqueRend(V.casque);   // lot 51
  const dur = (Date.now() - V.t0) / 1000;
  try { V.proc && V.proc.disconnect(); V.ac && V.ac.close(); } catch (e) {}
  return new Promise(res => {
    let done = false;
    const fin = () => {
      if (done) return; done = true;
      try { V.stream.getTracks().forEach(t => t.stop()); } catch (e) {}
      res({ blob: V.chunks.length ? new Blob(V.chunks, { type: V.mime }) : null, mime: V.mime || "", pcm: V.pcm, pcmLen: V.pcmLen, dur, spoke: V.spoke || !V.proc, hasLevel: !!V.proc, max: V.max || 0 });
    };
    if (V.mr && V.mr.state !== "inactive") { V.mr.onstop = fin; try { V.mr.requestData(); } catch (e) {} try { V.mr.stop(); } catch (e) { fin(); } setTimeout(() => { try { V.stream.getTracks().forEach(t => t.stop()); } catch (e) {} }, 60); setTimeout(fin, 1500); } else fin();
  });
}
function wavFrom(chunks, len){
  const buf = new ArrayBuffer(44 + len * 2), v = new DataView(buf);
  const w = (o, s) => { for (let i = 0; i < s.length; i++) v.setUint8(o + i, s.charCodeAt(i)); };
  w(0, "RIFF"); v.setUint32(4, 36 + len * 2, true); w(8, "WAVE"); w(12, "fmt "); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
  v.setUint32(24, 16000, true); v.setUint32(28, 32000, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true); w(36, "data"); v.setUint32(40, len * 2, true);
  let o = 44; for (const c of chunks) for (let i = 0; i < c.length; i++, o += 2) v.setInt16(o, c[i], true);
  return new Blob([buf], { type: "audio/wav" });
}
/* vocabulaire envoyé à Voxtral pour bien écrire tes chantiers, tes contacts et ton métier */
function voxBias(){
  const set = new Set(), add = s => { s = (s || "").trim(); if (s && s.length > 1 && s.length < 60) set.add(s); };
  (CFG.jvLexique || []).forEach(add);   // lot 25 : ses mots à lui, en premier
  for (const sp of ["pro", "perso"]) {
    const c = sp === SPACE ? CFG : ((CFG.sp && CFG.sp[sp]) || {});
    (c.ch || "").split("\n").forEach(l => add(l.split(":")[0]));
    (c.team || "").split(",").forEach(add);
    (c.contacts || "").split("\n").forEach(l => add(l.split(":")[0]));
  }
  ["2N", "VPI", "DOE", "SAV", "PoE", "baie de brassage", "contrôle d'accès", "vidéoprotection", "interphonie", "ventouse", "Ubiquiti", "Cambium", "ePMP", "nacelle", "devis", "Jarvis", "Nestor"].forEach(add);
  return [`Dictée en français de ${myName()}, qui note ses tâches, appels, mails et rendez-vous.`].concat([...set].slice(0, 70));
}
async function sendVox(r, o, forceWav){
  if (!r || (!r.blob && !r.pcmLen)) { idle(); return; }
  if (r.dur < 0.8 || (r.hasLevel && r.max < .005)) { idle(); if (r.dur >= 0.8) toast("je n'ai rien entendu"); return; }   // micro muet : rien envoyé, rien payé
  ringState("think"); hint("je transcris…");
  const useWav = forceWav || LS.get("tempo_voxfmt", "") === "wav" || !r.blob;
  const ext = /mp4/.test(r.mime) ? "m4a" : /ogg/.test(r.mime) ? "ogg" : "webm";
  const file = useWav ? new File([wavFrom(r.pcm, r.pcmLen)], "dictee.wav", { type: "audio/wav" }) : new File([r.blob], "dictee." + ext, { type: (r.mime || "audio/webm").split(";")[0] });
  const fd = new FormData();
  fd.append("key", CFG.mkey); fd.append("jeton", jetonMem()); fd.append("device", DEVICE); fd.append("dur", String(Math.ceil(r.dur))); fd.append("file", file);
  voxBias().forEach(b => fd.append("bias", b));
  let j = null;
  const pf0 = Date.now();
  try { const resp = await fetch(V_FN, { method: "POST", headers: { Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: fd }); j = await resp.json(); } catch (e) { j = null; }
  try { if (j && j.ok) pfNote("dictée", V_USD_MIN * (r.dur || 0) / 60, Date.now() - pf0, { hp: 1 }); } catch (e) {}   // lot D : budget Mistral, à part du plafond Claude
  if (j && j.error === "format" && !useWav && r.pcmLen) { LS.set("tempo_voxfmt", "wav"); return sendVox(r, o, true); }
  if (j && (j.ok || j.capped)) voxStore(j);
  if (j && j.ok) {
    const t = (j.text || "").replace(/[\s.,]*(c'?est tout|fin de la note)[\s.!]*$/i, "").trim();
    voxWarn();
    if (!t) { idle(); toast("je n'ai rien entendu"); return; }
    $("live").textContent = t;
    capture(t, "voix", undefined, o && o.cr ? { cr: o.cr } : undefined);
    return;
  }
  idle();
  try { jvBN("erreur", "écoute", "Voxtral : " + (!j ? "réseau" : j.capped ? "plafond du mois" : j.error || "serveur")); } catch (e) {}
  if (j && j.capped) { toast("Voxtral : plafond du mois atteint · je repasse sur Google", "redire", () => startListen(o), 9000); return; }
  LAST_AUDIO = { r, o };
  if (j && (j.error === "mistral_limit" || j.error === "key")) {
    /* Mistral refuse : on ne bloque pas les dictées, Jarvis repasse sur la voix du téléphone pendant 2 h */
    const w = voxWhy(j), why = j.error === "key" ? "clé Mistral refusée" : w.t || "Mistral refuse";
    LS.set("tempo_voxoff", { until: Date.now() + 2 * 3600e3, why, raw: w.raw, at: Date.now() });
    toast(`Voxtral : ${why} · je passe sur la voix du téléphone`, "redire", () => startListen(o), 12000);
    return;
  }
  const why = !j ? "réseau" : j.error === "format" ? "audio refusé" : j.error === "too_big" ? "dictée trop longue" : j.error === "mistral" ? "Mistral en erreur" : "erreur serveur";
  toast(`Voxtral : ${why}`, "réessayer", () => { const a = LAST_AUDIO; LAST_AUDIO = null; if (a) sendVox(a.r, a.o); }, 12000);
}
function voxStore(j){ LS.set("tempo_vox", { month: curMonth(), usd: +j.month_usd || 0, sec: +j.month_sec || 0, cap: +j.cap_usd || +CFG.vCap || 2, n: j.n }); }
function voxWarn(){
  const u = voxUse(), w = LS.get("tempo_voxwarn", "");
  if (u.cap && u.usd / u.cap >= .8 && w !== u.month) { LS.set("tempo_voxwarn", u.month); setTimeout(() => toast(`Voxtral : 80 % du plafond du mois (${eur(u.usd)} sur ${eur(u.cap)})`, "", null, 6000), 2800); }
}
async function voxSync(setcap){
  if (!CFG.mkey) return null;
  try {
    const r = await fetch(V_FN, { method: "POST", headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify({ action: setcap ? "setcap" : "usage", key: CFG.mkey, jeton: jetonMem(), cap: +CFG.vCap || 2 }) });
    const j = await r.json(); if (j.ok) { voxStore(j); return j; }
  } catch (e) {}
  return null;
}
function paintVox(){
  const on = $("vMode").value === "voxtral"; $("vBox").style.display = on ? "" : "none";
  if (!on) return;
  const u = voxUse(), min = u.sec / 60, cap = u.cap || +CFG.vCap || 2;
  $("vUse").innerHTML = (CFG.mkey ? `Ce mois-ci : ${min < 1 ? Math.round(u.sec) + " s" : Math.round(min) + " min"} dictées · ≈ ${eur(u.usd)} sur ${eur(cap)} de plafond.${voxCapped() ? " <b>Plafond atteint : Nestor est repassé sur Google jusqu'au 1er du mois.</b>" : ""}${voxPaused() ? ` <b>En pause jusqu'à ${hm(new Date(voxPaused().until))} : Mistral a refusé (${esc(voxPaused().why)}).</b> Message de Mistral : « ${esc(voxPaused().raw || "aucun")} ». Sauvegarder les réglages relance Voxtral.` : ""}<br>` : "") +
    `Tarif : 0,0035 $ la minute (≈ 0,35 centime). 10 min de dictée par jour ≈ 1 € par mois. Nestor compte 1 $ = 1 € pour garder de la marge, n'envoie rien si vous n'avez rien dit, et repasse tout seul sur Google quand le plafond approche.`;
}
function startType(){
  typing = true; ringState("on"); hint(""); $("alt").style.display = "none";
  $("typed").style.display = "block"; $("acts").classList.add("show"); setTimeout(() => $("typed").focus(), 60);
}
$("ring").onclick = () => { if (listening || typing) validate(); else { hush(); startListen(); } };
$("aYes").onclick = validate;
$("aNo").onclick = () => { stopListen(); idle(); };
$("bType").onclick = () => startType();   // l'enveloppe de startType (préparation du contexte) s'applique aussi
$("bPaste").onclick = async () => {
  try { const t = await navigator.clipboard.readText(); if (t && t.trim()) capture(t, "presse-papier"); else toast("rien à coller"); }
  catch (e) { startType(); }
};

/* ===== fx ===== */
function vib(p){ try { navigator.vibrate && navigator.vibrate(p); } catch (e) {} }
let tt = null;
function toast(msg, btn, fn, ms){
  $("tTxt").innerHTML = richText(msg); const b = $("tBtn");
  let used = false;
  b.textContent = btn || ""; b.style.display = btn ? "" : "none"; b.onclick = () => { if (used) return; used = true; b.onclick = null; fn && fn(); $("toast").classList.remove("show"); };
  // le temps de lire : plus le message est long, plus il reste
  const lire = String(msg || "").length > 60 ? Math.min(12000, 1200 + String(msg || "").length * 55) : 0;   // les messages courts gardent leur durée
  $("toast").classList.add("show"); clearTimeout(tt); tt = setTimeout(() => { $("toast").classList.remove("show"); b.onclick = null; }, Math.max(ms || (btn ? 4000 : 2200), lire));
}

/* ===== reminders ===== */
async function checkReminders(){
  const t = today(), hm = nowHM(), h = new Date().getHours();
  const due = S.items.filter(i => !i.done && !i.notified && i.due && (i.due < t || (i.due === t && (i.time ? i.time <= hm : h >= 8))));
  if (!due.length) return;
  if (!pushOn() && "Notification" in window && Notification.permission === "granted") {
    try { const reg = await navigator.serviceWorker.ready;
      for (const i of due.slice(0, 5)) reg.showNotification(i.title, { body: plainIco(whenLabel(i)), tag: i.id, icon: "icon-192.png", badge: "icon-192.png" });
    } catch (e) {}
  }
  due.forEach(i => i.notified = true); save(); render();
}

/* ===== A. RAPPELS QUI SONNENT (Web Push via Supabase) ===== */
let DEVICE = LS.get("tempo_dev", "");   // identifiant de l'appareil (dictée Voxtral)
if (!DEVICE) { DEVICE = b64u(crypto.getRandomValues(new Uint8Array(18))); LS.set("tempo_dev", DEVICE); }
function pushOn(){ return !!LS.get("tempo_push", false); }
/* appli : les rappels sont des notifications programmées dans le téléphone (alarmes exactes, sans réseau) */
let lnReady = false;
async function lnSetup(){
  if (!LN) return false; if (lnReady) return true;
  try {
    let p = await LN.checkPermissions(); if (p.display !== "granted") p = await LN.requestPermissions();
    if (p.display !== "granted") { LS.set("copilote_ln_setup", { t: Date.now(), ok: false, msg: "autorisation refusée (" + p.display + ")" }); return false; }
    await LN.createChannel({ id: "rappels", name: "Rappels " + jvNom(), description: "Rappels, rendez-vous et rituels", importance: 5, visibility: 1, vibration: true, lights: true, lightColor: "#2EB8C4" });
    lnReady = true; LS.set("copilote_ln_setup", { t: Date.now(), ok: true, msg: "" });
  } catch (e) { try { LS.set("copilote_ln_setup", { t: Date.now(), ok: false, msg: String((e && e.message) || e).slice(0, 200) }); } catch (x) {} }
  return lnReady;
}
const nid = s => { let h = 7; for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) | 0; return (Math.abs(h) % 2000000000) + 1; };
async function nativeSchedule(list){
  if (!(await lnSetup())) return;
  if (typeof lnTrie === "function") { try { list = lnTrie(list) || list; } catch (e) {} }   // lot 60 : niveaux, boutons, jours chargés, suivis
  let visees = 0, prog = 0, etape = "lecture";   // v147 : le journal de la programmation (diagnostic des briefs)
  const nowT = Date.now(), brs = list.filter(r => /^rit-(matin|soir)$/.test(String(r.tag || "")) && Date.parse(r.at) > nowT + 3000).sort((a, b) => Date.parse(a.at) - Date.parse(b.at));
  try { LS.set("copilote_ln_briefs", brs.slice(0, 8).map(r => ({ at: r.at, tag: r.tag, canal: r.canal || "rappels", title: r.title }))); } catch (e) {}
  try {
    const pend = await LN.getPending();
    etape = "annulation";
    if (pend && pend.notifications && pend.notifications.length) await LN.cancel({ notifications: pend.notifications.map(n => ({ id: n.id })) });
    const now = Date.now(), used = new Set(), cartes = [];   // v153 : la carte des notifications (Android ne rend pas les données jointes)
    const ns = list.filter(r => Date.parse(r.at) > now + 3000).slice(0, 250).map(r => {
      let id = nid((r.tag || "") + "|" + r.at); while (used.has(id)) id++; used.add(id);
      cartes.push({ id, at: r.at, it: r.it || "", tg: String(r.tag || "") });
      return { id, title: r.title, body: r.body || "", largeBody: r.body || "", schedule: { at: new Date(r.at), allowWhileIdle: true }, channelId: r.canal || "rappels", smallIcon: "ic_stat_tempo", iconColor: "#2EB8C4", autoCancel: true, ...(r.act ? { actionTypeId: r.act } : {}), ...(r.inbox ? { inboxList: r.inbox, summaryText: r.resume || "" } : {}), extra: { url: r.url || "./", it: r.it || "", sp: r.sp || "" } };
    });
    visees = ns.length; etape = "programmation";
    try { lnMapSave(cartes); } catch (e) {}
    if (ns.length) await LN.schedule({ notifications: ns });
    prog = ns.length;
    LS.set("copilote_ln_ok", { t: Date.now(), visees, prog, briefs: brs.length });
  } catch (e) { try { LS.set("copilote_ln_err", { t: Date.now(), etape, msg: String((e && e.message) || e).slice(0, 300), visees, prog, briefs: brs.length }); } catch (x) {} }
}
async function enablePush(){
  if (NATIVE) {
    if (!(await lnSetup())) return toast("autorisez les notifications pour Nestor", "réglages", () => tn("openAppSettings"), 8000);
    LS.set("tempo_push", true); paintPush(); syncReminders(true);
    try { await LN.schedule({ notifications: [{ id: 99, title: jvNom(), body: "Les rappels fonctionnent. Je sonnerai au bon moment.", schedule: { at: new Date(Date.now() + 4000), allowWhileIdle: true }, channelId: "rappels", smallIcon: "ic_stat_tempo" }] }); } catch (e) {}
    toast("rappels activés ✓ — une notification de test arrive", "", null, 6000);
    return;
  }
  toast("les rappels sonnent dans l'appli Android de Nestor");   // lot 41 : plus de notifications par le navigateur
}
function spaceState(sp){ return sp === SPACE ? (JREEL || S) : (LS.get(SKEY(sp), null) || { items: [], doneDays: [] }); }
function putSpace(sp, st){ if (sp === SPACE) { S = st; save(); } else { LS.set(SKEY(sp), st); schedulePushSync(); } }   // l'autre espace aussi : les rappels du téléphone suivent (plus de rappel fantôme)
const RIT = () => Object.assign({ on: true, matin: "08:00", soir: "18:30", semaine: "19:00" }, LS.get("tempo_ritcfg", {}));
var pushT = null;
function schedulePushSync(){ if (!NATIVE) return; clearTimeout(pushT); pushT = setTimeout(() => syncReminders(), 2500); }
async function syncReminders(){
  if (!NATIVE || TAB_NATIVE) return;
  const list = [], now = Date.now(), dt = (d, t) => new Date(`${normDue(d) || d}T${normTime(t) || t}:00`);   // lot 1 : « 9:30 » ou « 14h » déjà enregistrés passent aussi
  for (const sp of ["pro", "perso"]) {
    for (const i of spaceState(sp).items || []) {
      if (i.done || !i.due || !i.time || isMemo(i) || isList(i)) continue;
      if (sp === "pro" && reposCalme(i, i.due, i.time)) continue;   // lot 83 : le pro souple attend la reprise
      const at = dt(i.due, i.time); if (isNaN(at)) continue;   // lot 1 : une date mal formée ne bloque plus les autres rappels
      const tag = (sp === "perso" ? "Perso · " : "") + (i.ch ? i.ch : CATS_PRO[i.cat] || "");
      if (i.cat === "rdv") {
        const pre = i.book ? 60 : 30;
        list.push({ at: new Date(at.getTime() - pre * 60000).toISOString(), title: (i.book ? "Dans 1 h · " : "Dans 30 min · ") + i.title, body: (i.place ? i.place + " · " : tag ? tag + " · " : "") + "touchez pour votre fiche avant d'y aller", url: `./?fiche=${i.id}&sp=${sp}`, tag: i.id + "-" + pre });
        if (i.book) list.push({ at: dt(ymd(addDays(-1, new Date(i.due + "T12:00"))), "20:00").toISOString(), title: "Demain " + i.time.replace(":", "h") + " · " + i.title, body: i.place || tag || "réservation", url: `./?fiche=${i.id}&sp=${sp}`, tag: i.id + "-veille" });
      }
      list.push({ at: at.toISOString(), title: i.title, body: i.wz && i.place ? "touchez pour lancer Waze" : tag || "c'est l'heure", url: i.wz && i.place ? "./?waze=" + encodeURIComponent(i.place) : `./?task=${i.id}&sp=${sp}`, tag: i.id });
    }
  }
  const R = RIT(), rs = LS.get("tempo_rit", {}), BR = typeof jvBriefOn === "function" && jvBriefOn();
  try { if (BR) await jvBriefPrep(); } catch (e) {}
  if (R.on || BR) for (let k = 0; k < 8; k++) {
    const d = ymd(addDays(k)), dow = addDays(k).getDay(), bm = BR ? jvBriefNotif(d, "matin") : null, bs = BR ? jvBriefNotif(d, "soir") : null;
    if (!(k === 0 && rs.matin === d)) list.push({ at: dt(d, R.matin).toISOString(), title: bm ? bm.title : "Votre point du matin", body: bm ? bm.body : "1 minute pour choisir vos 3 priorités", url: R.on ? "./?ritual=matin" : "./", tag: "rit-matin", ...(bm ? { canal: "n_normal", brief: 1 } : {}) });
    if (dow === 0 && R.on) { if (!(k === 0 && rs.semaine === d)) list.push({ at: dt(d, R.semaine).toISOString(), title: "Votre bilan de la semaine", body: "Le chemin parcouru, en un coup d'œil", url: "./?ritual=semaine", tag: "rit-semaine" }); }
    if ((dow !== 0 && R.on) || bs) { if (!(k === 0 && rs.soir === d)) list.push({ at: dt(d, R.soir).toISOString(), title: bs ? bs.title : "On ferme la journée ?", body: bs ? bs.body : "1 minute : ce qui est fait, ce qui glisse à demain", url: R.on && dow !== 0 ? "./?ritual=soir" : "./", tag: "rit-soir", ...(bs ? { canal: "n_normal", brief: 1 } : {}) }); }
  }
  try { if (typeof jvRappelsEnPlus === "function") list.push(...jvRappelsEnPlus()); } catch (e) {}
  /* colis : 2 jours après l'arrivée, la veille de la date limite et le dernier jour (une seule fois par jour) */
  for (const c of colisOpen()) {
    const body = [c.code ? "code " + fmtCode(c.code) : "", c.place].filter(Boolean).join(" · ") || "touchez pour voir le colis", url = "./?colis=" + c.id, days = new Set();
    const slots = [[ymd(addDays(2, new Date(c.firstAt))), "18:00", "b"]];
    if (c.until) slots.unshift([ymd(addDays(-1, new Date(c.until + "T12:00"))), "18:00", "a"], [c.until, "09:00", "z"]);
    for (const [d, t, k] of slots) {
      const when = dt(d, t);
      if (when.getTime() <= now || days.has(d) || (c.until && d > c.until)) continue;
      days.add(d); list.push({ at: when.toISOString(), title: (k === "z" ? "Dernier jour · " : "À retirer · ") + colisName(c), body, url, tag: "colis-" + c.id + "-" + k });
    }
  }
  const F = LS.get("tempo_focus", null);
  if (F && F.end > now) list.push({ at: new Date(F.end).toISOString(), title: "Focus terminé", body: F.title, url: "./?focus=end", tag: "focus" });
  return nativeSchedule(jvPiqueNotifs(list));
}
function paintPush(){
  const b = $("sNotif"); if (!b) return;
  b.textContent = pushOn() || NATIVE ? "tester les rappels" : "activer les rappels";
}

/* ===== C. AGENDA DU JOUR (lecture Google) ===== */
async function gEvents(day){
  if (!gOn()) return [];
  const t = await gToken(); if (!t) return [];
  const a = new Date(day + "T00:00:00"), b = new Date(day + "T23:59:59");
  try {
    const r = await fetch(`https://www.googleapis.com/calendar/v3/calendars/primary/events?singleEvents=true&orderBy=startTime&timeMin=${encodeURIComponent(a.toISOString())}&timeMax=${encodeURIComponent(b.toISOString())}&maxResults=50`, { headers: { Authorization: "Bearer " + t } });
    if (!r.ok) return [];
    const j = await r.json();
    return (j.items || []).filter(e => e.status !== "cancelled" && !(e.summary || "").startsWith("✓ ")).map(e => ({
      title: e.summary || "(sans titre)", allDay: !!e.start.date, tempo: /— (?:Tempo|Jarvis|Nestor)(?![\p{L}])/u.test(e.description || "") || (e.description || "").includes("— " + jvNom()),
      s: e.start.dateTime ? new Date(e.start.dateTime) : null, e: e.end && e.end.dateTime ? new Date(e.end.dateTime) : null,
      lieu: e.location || "", fin: e.end && e.end.date ? e.end.date : ""   // lot 71
    }));
  } catch (e) { return []; }
}
const hm = d => pad(d.getHours()) + ":" + pad(d.getMinutes());
function freeSlots(events, from, to){
  const busy = events.filter(e => e.s && e.e).map(e => [e.s.getHours() * 60 + e.s.getMinutes(), e.e.getHours() * 60 + e.e.getMinutes()]).sort((x, y) => x[0] - y[0]);
  const out = []; let cur = from;
  for (const [s, e] of busy) { if (s > cur) out.push([cur, Math.min(s, to)]); cur = Math.max(cur, e); if (cur >= to) break; }
  if (cur < to) out.push([cur, to]);
  return out.filter(([s, e]) => e - s >= 30);
}

/* ===== B. RITUELS ===== */
const isWE = (d = new Date()) => d.getDay() === 0 || d.getDay() === 6;
/* jour ouvré suivant pour le pro (vendredi → lundi) */
function nextWorkDay(from){ let d = addDays(1); while (isWE(d)) d = new Date(d.getTime() + 86400000); return d; }
function allOpen(){
  const out = [];
  for (const sp of (isWE() ? ["perso"] : ["pro", "perso"])) for (const i of spaceState(sp).items || []) if (!i.done && !isMemo(i) && !isList(i)) out.push({ i, sp });
  return out;
}
async function claudeText(system, user, max){
  const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST",
    headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
    body: JSON.stringify({ model: "claude-haiku-5-5", max_tokens: max || 600, output_config: { effort: "low" }, system, messages: [{ role: "user", content: user }] }) });   // lot 54
  if (!r.ok) throw new Error("API " + r.status);
  const jr = await r.json(); try { if (typeof jvCountHaiku === "function") jvCountHaiku(jr.usage, "petits appels"); } catch (e) {}
  return (jr.content || []).map(c => c.text || "").join("").trim();
}
let RITUAL = null;
function openRitual(kind){
  RITUAL = { kind, plan: [] };
  $("ritBody").innerHTML = `<p class="small" style="margin-top:30px">un instant…</p>`;
  show("ritual");
  if (kind === "matin") ritMatin(); else if (kind === "soir") ritSoir(); else ritSemaine();
}
function ritDone(kind){ const rs = LS.get("tempo_rit", {}); rs[kind] = today(); LS.set("tempo_rit", rs); schedulePushSync(); }
async function ritMatin(){
  const d = new Date(), hello = (d.getHours() < 12 ? "Bonjour " : "Re-bonjour ") + myName();
  const evs = await gEvents(today());
  const cand = allOpen().filter(({ i }) => { const b = bucket(i); return ["now", "matin", "aprem", "soir", "today"].includes(b) || (i.u === 3) || (!i.due && i.u >= 2); });
  const nowMin = Math.max(d.getHours() * 60 + d.getMinutes() + 15, 8 * 60), slots = freeSlots(evs, Math.ceil(nowMin / 30) * 30, 18 * 60 + 30);
  let plan = null;
  if (CFG.key && cand.length) {
    try {
      const sys = `Tu prépares le point du matin de ${myName()} (il faut peu de choix, clairs, et un ordre). Il est ${WD[d.getDay()]} ${nowHM()}.
QUI IL EST : ${CFG.profile}
Choisis ses 3 PRIORITÉS du jour parmi les tâches (les plus importantes, urgentes ou qui débloquent quelqu'un) et place chacune à une heure réaliste DANS un créneau libre (évite les événements). Garde une tâche qui a déjà une heure à cette heure-là. ${isWE() ? "C'est le WEEK-END : uniquement de la vie perso (enfants, famille, amis, maison). Aucun ton boulot, rythme tranquille." : "Pro en journée, perso plutôt en fin de journée sauf urgence."}
Réponds UNIQUEMENT en JSON : {"msg":"une phrase courte et encourageante, vouvoiement à la manière de Jarvis (« monsieur » au plus une fois, pas d'exclamation), sans emoji","plan":[{"id":"…","time":"HH:MM","why":"5 mots max"}]}`;
      const usr = `CRÉNEAUX LIBRES : ${slots.map(([s, e]) => pad(Math.floor(s / 60)) + ":" + pad(s % 60) + "-" + pad(Math.floor(e / 60)) + ":" + pad(e % 60)).join(", ") || "aucun"}
ÉVÉNEMENTS : ${evs.filter(e => !e.tempo).map(e => (e.allDay ? "journée" : hm(e.s) + "-" + hm(e.e)) + " " + e.title).join(" | ") || "aucun"}
TÂCHES :
${cand.slice(0, 40).map(({ i, sp }) => `- id=${i.id} [${sp}] u${i.u} ${i.title}${i.ch ? " (" + i.ch + ")" : ""}${i.due ? " due " + i.due : ""}${i.time ? " à " + i.time : ""}`).join("\n")}`;
      const raw = await claudeText(sys, usr, 700);
      plan = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
    } catch (e) { plan = null; }
  }
  if (!plan) {
    const pick = cand.slice().sort((a, b) => (b.i.u - a.i.u) || (a.i.due || "9").localeCompare(b.i.due || "9")).slice(0, 3);
    let k = 0; const times = [];
    for (const [s, e] of slots) for (let m = s; m + 30 <= e && times.length < 6; m += 60) times.push(pad(Math.floor(m / 60)) + ":" + pad(m % 60));
    plan = { msg: cand.length ? "Trois choses, dans l'ordre. Le reste peut attendre." : "Rien d'urgent aujourd'hui. Profite de l'élan pour avancer sur ce qui compte.", plan: pick.map(({ i }) => ({ id: i.id, time: i.time || times[k++] || "", why: "" })) };
  }
  const byId = Object.fromEntries(allOpen().map(x => [x.i.id, x]));
  RITUAL.plan = (plan.plan || []).filter(p => byId[p.id]).slice(0, 3).map(p => Object.assign({}, p, byId[p.id]));
  const evHtml = evs.filter(e => !e.tempo).length ? evs.filter(e => !e.tempo).map(e => `<div class="it" style="padding:8px 0"><span class="dot" style="opacity:.5"></span><div class="tx"><div class="tt" style="font-size:15px">${esc(e.title)}</div><div class="sub">${e.allDay ? "toute la journée" : hm(e.s) + " – " + hm(e.e)}</div></div></div>`).join("") : `<p class="small">${gOn() ? "rien dans votre agenda aujourd'hui." : "connectez Google Agenda pour voir votre journée ici."}</p>`;
  $("ritBody").innerHTML = `
    <div class="ritH">${hello}</div>
    <p class="ritMsg">${esc(plan.msg || "")}</p>
    <div class="lab">Vos 3 priorités</div>
    ${RITUAL.plan.length ? RITUAL.plan.map((p, n) => `<div class="it u${p.i.u}" data-rp="${n}"><span class="ritN">${n + 1}</span><div class="tx"><div class="tt">${esc(p.i.title)}</div><div class="sub">${p.time && /^\d\d:\d\d$/.test(String(p.time)) ? p.time.replace(":", "h") : "dès que possible"}${p.why ? " · " + esc(p.why) : ""}${p.sp === "perso" ? " · perso" : ""}</div></div><button class="ritF" data-rf="${n}">focus</button></div>`).join("") : `<p class="small">aucune tâche en attente. vous pouvez dicter ce qui vous passe par la tête.</p>`}
    <div class="lab">Votre agenda aujourd'hui</div>${evHtml}
    <div class="foot"><div class="l"><button id="ritLater">plus tard</button></div><button class="ok" id="ritGo">${RITUAL.plan.length ? "c'est parti" : "OK"}</button></div>`;
}
async function ritSoir(){
  const t = today(), done = [], left = [];
  for (const sp of (isWE() ? ["perso"] : ["pro", "perso"])) for (const i of spaceState(sp).items || []) {
    if (isMemo(i) || isList(i)) continue;
    if (i.done && i.doneAt && ymd(new Date(i.doneAt)) === t) done.push({ i, sp });
    else if (!i.done && i.due && i.due <= t) left.push({ i, sp });
  }
  RITUAL.left = left;
  let msg = done.length ? `${done.length} chose${done.length > 1 ? "s" : ""} réglée${done.length > 1 ? "s" : ""} aujourd'hui.` : "Journée sans case cochée : ça arrive, demain on repart.";
  if (CFG.key && (done.length || left.length)) { try { msg = await claudeText(`Tu fais le bilan du soir de ${myName()} en UNE phrase de 20 mots max : reconnais ce qu'il a fait (concret), dédramatise ce qui reste. Vouvoiement, à la manière de Jarvis, le majordome de Tony Stark (« monsieur » au plus une fois, jamais son prénom, pas d'exclamation), sobre et attentionné, sans emoji, sans flatterie.`, `FAIT : ${done.map(x => x.i.title).join(" ; ") || "rien"}\nRESTE : ${left.map(x => x.i.title).join(" ; ") || "rien"}`, 120); } catch (e) {} }
  $("ritBody").innerHTML = `
    <div class="ritH">On ferme la journée</div>
    <p class="ritMsg">${esc(msg)}</p>
    ${done.length ? `<div class="lab">Réglé aujourd'hui · ${done.length}</div>` + done.map(({ i }) => `<div class="it done"><span class="dot"></span><div class="tx"><div class="tt">${esc(i.title)}</div></div></div>`).join("") : ""}
    ${left.length ? `<div class="lab">Encore ouvert · ${left.length}</div>` + left.map(({ i }) => `<div class="it u${i.u}"><span class="dot"></span><div class="tx"><div class="tt">${esc(i.title)}</div></div></div>`).join("") : ""}
    <div class="foot"><div class="l"><button id="ritLater">plus tard</button></div><button class="ok" id="ritGo">${left.length ? "tout glisser à demain" : "bonne soirée"}</button></div>`;
}
async function ritSemaine(){
  const since = Date.now() - 7 * 86400000, days = Array(7).fill(0), byCh = {}, sp2 = { pro: 0, perso: 0 }, stuck = [];
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
    if (isMemo(i) || isList(i)) continue;
    if (i.done && i.doneAt > since) { const k = 6 - Math.floor((Date.now() - i.doneAt) / 86400000); if (k >= 0) days[k]++; sp2[sp]++; const c = i.ch || (sp === "perso" ? "perso" : "sans chantier"); byCh[c] = (byCh[c] || 0) + 1; }
    if (!i.done && (i.ppN || 0) >= 2) stuck.push(i);
  }
  const total = sp2.pro + sp2.perso, mx = Math.max(1, ...days);
  const top = Object.entries(byCh).sort((a, b) => b[1] - a[1]).slice(0, 4);
  let msg = total ? `${total} chose${total > 1 ? "s" : ""} réglée${total > 1 ? "s" : ""} cette semaine.` : "Semaine calme côté cases cochées. On relance lundi, une chose à la fois.";
  if (CFG.key && total) { try { msg = await claudeText(`Tu fais le bilan de la semaine de ${myName()} en 2 phrases courtes (35 mots max) : ce qui avance bien, puis un seul conseil concret pour la semaine prochaine (par ex. sur les tâches repoussées ou l'équilibre pro/perso). Vouvoiement, à la manière de Jarvis, le majordome de Tony Stark (« monsieur » au plus une fois, jamais son prénom, pas d'exclamation), direct, bienveillant, sans emoji.`, `Réglées : ${total} (pro ${sp2.pro}, perso ${sp2.perso}). Par chantier/thème : ${top.map(([k, v]) => k + " " + v).join(", ")}. Repoussées plusieurs fois : ${stuck.map(i => i.title).join(" ; ") || "aucune"}.`, 160); } catch (e) {} }
  const lbl = Array.from({ length: 7 }, (_, k) => WD[addDays(k - 6).getDay()].slice(0, 1).toUpperCase());
  $("ritBody").innerHTML = `
    <div class="ritH">Votre semaine</div>
    <p class="ritMsg">${esc(msg)}</p>
    <div class="bars">${days.map((v, k) => `<div class="bar"><i style="height:${Math.round(8 + 80 * v / mx)}px;opacity:${v ? 1 : .25}"></i><b>${v || ""}</b><span>${lbl[k]}</span></div>`).join("")}</div>
    <div class="two" style="margin-top:20px"><div><div class="lab">Pro</div><div class="ritBig">${sp2.pro}</div></div><div><div class="lab">Perso</div><div class="ritBig">${sp2.perso}</div></div></div>
    ${STARS.length ? `<p class="small" style="margin-top:14px">votre constellation : ${STARS.length} étoile${STARS.length > 1 ? "s" : ""} dorée${STARS.length > 1 ? "s" : ""} allumée${STARS.length > 1 ? "s" : ""} depuis lundi. elle repart de zéro lundi matin.</p>` : ""}
    ${top.length ? `<div class="lab">Là où vous avez avancé</div><p style="font-size:15px;line-height:1.7">${top.map(([k, v]) => `${esc(k)} · ${v}`).join("<br>")}</p>` : ""}
    ${stuck.length ? `<div class="lab">Repoussées plusieurs fois</div>` + stuck.slice(0, 5).map(i => `<div class="it u${i.u}"><span class="dot"></span><div class="tx"><div class="tt">${esc(i.title)}</div><div class="sub">reportée ${i.ppN} fois</div></div></div>`).join("") : ""}
    <div class="foot"><div class="l"></div><button class="ok" id="ritGo">nouvelle semaine</button></div>`;
}
$("ritual").addEventListener("click", e => {
  const f = e.target.closest("[data-rf]");
  if (f) { const p = RITUAL.plan[+f.dataset.rf]; applyPlan(); ritDone("matin"); hide(); setTimeout(() => startFocus(p.i.id, p.sp), 200); return; }
  if (e.target.closest("#ritLater")) { hide(); return; }
  if (!e.target.closest("#ritGo") || !RITUAL) return;
  const k = RITUAL.kind;
  if (k === "matin") { applyPlan(); toast(RITUAL.plan.length ? "c'est parti · priorités placées" : "bonne journée"); }
  if (k === "soir" && RITUAL.left.length) {
    const tm = ymd(addDays(1)), touched = {};
    for (const { i, sp } of RITUAL.left) { i.due = sp === "pro" ? ymd(nextWorkDay()) : tm; i.notified = false; touched[sp] = true; }
    for (const sp of Object.keys(touched)) { const st = spaceState(sp); st.items = st.items.map(x => (RITUAL.left.find(l => l.i.id === x.id) || { i: x }).i); putSpace(sp, st); }
    RITUAL.left.forEach(({ i }) => gSync(i));
    toast(RITUAL.left.some(x => x.sp === "pro") && isWE(addDays(1)) ? "perso demain, pro lundi · bonne soirée" : "tout glisse à demain · bonne soirée");
  }
  ritDone(k); hide(); render();
});
function applyPlan(){
  if (!RITUAL || RITUAL.kind !== "matin") return;
  const touched = {};
  for (const p of RITUAL.plan) {
    const st = touched[p.sp] || (touched[p.sp] = spaceState(p.sp)), it = st.items.find(x => x.id === p.i.id); if (!it) continue;   // une seule copie par espace
    it.due = today(); if (p.time && /^\d\d:\d\d$/.test(p.time)) it.time = p.time; if (it.u < 2) it.u = 2; it.notified = false; it.prio = today();
    gSync(it).then(() => putSpace(p.sp, touched[p.sp]));
  }
  for (const sp of Object.keys(touched)) putSpace(sp, touched[sp]);
  render();
}
function autoRitual(){
  const R = RIT(); if (!R.on || document.querySelector(".sheet.show") || listening || typing) return;
  const rs = LS.get("tempo_rit", {}), shown = LS.get("tempo_ritshown", {}), t = today(), hmNow = nowHM(), dow = new Date().getDay();
  const want = hmNow >= R.matin && hmNow < "12:00" ? "matin" : dow === 0 && hmNow >= R.semaine ? "semaine" : hmNow >= R.soir && dow !== 0 ? "soir" : null;
  if (!want || rs[want] === t || shown[want] === t) return;
  shown[want] = t; LS.set("tempo_ritshown", shown);
  openRitual(want);
}

/* ===== D. MODE FOCUS ===== */
let FOC = null, focT = null, wake = null;
async function startFocus(id, sp, minutes){
  sp = sp || SPACE;
  const st = spaceState(sp), it = st.items.find(x => x.id === id); if (!it) return;
  const min = +(minutes || CFG.focusMin || 25);
  FOC = { id, sp, title: it.title, end: Date.now() + min * 60000, total: min * 60000, paused: 0 };
  LS.set("tempo_focus", { id, sp, title: it.title, end: FOC.end }); schedulePushSync();
  $("fTitle").textContent = it.title; $("fStep").textContent = "…"; $("fPause").textContent = "pause";
  $("focus").classList.add("show"); vib(15);
  try { wake = await navigator.wakeLock.request("screen"); } catch (e) {}
  clearInterval(focT); focT = setInterval(focTick, 250); focTick();
  const fallback = { appel: "Chercher le numéro et poser le pouce sur « appeler ».", mail: "Ouvrir le brouillon et écrire juste la première phrase.", message: "Ouvrir la conversation et taper le premier mot.", rdv: "Noter sur quoi être prêt, en une ligne.", materiel: "Lister les 3 références nécessaires.", facture: "Ouvrir l'appli de la banque, rien de plus." };
  let step = fallback[it.cat] || "Prendre 2 minutes : écrire la toute première action, la plus petite possible.";
  if (CFG.key) { try { step = await claudeText(`Donne à ${myName()} UN tout premier pas, concret et physique, faisable en 2 minutes maximum, pour démarrer cette tâche sans réfléchir. Une seule phrase, 15 mots max, à l'impératif et au vouvoiement (« Ouvrez… », « Notez… »), sans emoji ni exclamation.`, `Tâche : ${it.title}${it.ch ? " (" + it.ch + ")" : ""}${it.note ? " — " + it.note : ""}`, 80); } catch (e) {} }
  if (FOC && FOC.id === id) $("fStep").textContent = step;
}
function focTick(){
  if (!FOC) return;
  const left = FOC.paused ? FOC.paused : FOC.end - Date.now();
  const l = Math.max(0, left), m = Math.floor(l / 60000), s = Math.floor(l % 60000 / 1000);
  $("fTime").textContent = `${m}:${pad(s)}`;
  const C = 2 * Math.PI * 140; $("fArc").style.strokeDasharray = C; $("fArc").style.strokeDashoffset = C * (l / FOC.total);
  if (l <= 0 && !FOC.paused) { clearInterval(focT); vib([200, 120, 200, 120, 400]); $("fTime").textContent = "terminé"; $("fStep").textContent = "Bravo. C'est fait, ou on relance 5 minutes ?"; $("fPause").textContent = "+5 min"; FOC.over = true; }
}
function stopFocus(){ clearInterval(focT); FOC = null; LS.set("tempo_focus", null); schedulePushSync(); $("focus").classList.remove("show"); try { wake && wake.release(); } catch (e) {} wake = null; }
$("fPause").onclick = () => {
  if (!FOC) return;
  if (FOC.over) { FOC.over = false; FOC.end = Date.now() + 5 * 60000; FOC.total = 5 * 60000; $("fPause").textContent = "pause"; clearInterval(focT); focT = setInterval(focTick, 250); }
  else if (FOC.paused) { FOC.end = Date.now() + FOC.paused; FOC.paused = 0; $("fPause").textContent = "pause"; }
  else { FOC.paused = FOC.end - Date.now(); $("fPause").textContent = "reprendre"; }
  LS.set("tempo_focus", FOC.paused ? null : { id: FOC.id, sp: FOC.sp, title: FOC.title, end: FOC.end }); schedulePushSync();
};
$("fDone").onclick = () => {
  if (!FOC) return; const { id, sp } = FOC; stopFocus();
  const st = spaceState(sp), it = st.items.find(x => x.id === id);
  if (it) { if (sp === SPACE) markDone(it); else { it.done = true; it.doneAt = Date.now(); putSpace(sp, st); gSync(it); } flashOk(); render(); toast("réglé" + (jvSuite("fait", it) || " · bien joué")); }
};
$("fStop").onclick = stopFocus;

/* ===== RAPPORTS À LA DEMANDE ===== */
const NUMW = { un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, douze: 12, quinze: 15 };
const isReportReq = t => { const n = norm(t); return /\b(etat|rapport|recap\w*|bilan|historique|synthese)\b/.test(n) && /\b(sors|sort|sortir|fais|faire|genere|generer|prepare|preparer|donne|donner|montre|montrer|edite|editer|imprime|je veux|il me faut|envoie)\b/.test(n); };
function parsePeriod(n){
  const now = new Date(), end = new Date(now); end.setHours(23, 59, 59, 999);
  let from = null, to = end, label = "";
  const m = n.match(/\b(\d+|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|douze|quinze)\s+(derniers?\s+|dernieres?\s+)?(jours?|semaines?|mois|ans?|annees?)\b/);
  if (/\bmois dernier\b/.test(n)) { from = new Date(now.getFullYear(), now.getMonth() - 1, 1); to = new Date(now.getFullYear(), now.getMonth(), 0, 23, 59, 59); label = "le mois dernier"; }
  else if (/\bsemaine derniere\b/.test(n)) { const d = new Date(now); d.setDate(d.getDate() - ((d.getDay() + 6) % 7) - 7); d.setHours(0, 0, 0, 0); from = d; to = new Date(d.getTime() + 7 * 86400000 - 1); label = "la semaine dernière"; }
  else if (/\bannee derniere\b/.test(n)) { from = new Date(now.getFullYear() - 1, 0, 1); to = new Date(now.getFullYear() - 1, 11, 31, 23, 59, 59); label = "l'année dernière"; }
  else if (m) { const v = NUMW[m[1]] || +m[1], u = m[3]; from = new Date(now); if (/^jour/.test(u)) from.setDate(from.getDate() - v); else if (/^sem/.test(u)) from.setDate(from.getDate() - 7 * v); else if (/^mois/.test(u)) from.setMonth(from.getMonth() - v); else from.setFullYear(from.getFullYear() - v); label = `${v} ${u.replace(/s$/, "")}${v > 1 && !/s$/.test(u) && u !== "mois" ? "s" : ""}`; }
  else if (/\bcette semaine\b/.test(n)) { const d = new Date(now); d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); d.setHours(0, 0, 0, 0); from = d; label = "cette semaine"; }
  else if (/\bce mois\b/.test(n)) { from = new Date(now.getFullYear(), now.getMonth(), 1); label = "ce mois-ci"; }
  else if (/\bcette annee\b/.test(n)) { from = new Date(now.getFullYear(), 0, 1); label = "cette année"; }
  else if (/\bdepuis\b/.test(n)) {
    const mo = n.match(/\bdepuis (le )?(debut )?(janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre)\b/);
    let d = mo ? new Date(now.getFullYear(), MO.map(norm).indexOf(mo[3]), 1) : dateFromText(n.slice(n.indexOf("depuis")));
    if (d && d > now) d.setFullYear(d.getFullYear() - 1);
    if (d) { d.setHours(0, 0, 0, 0); from = d; label = "depuis le " + d.getDate() + " " + MO[d.getMonth()]; }
  } else if (/\b(tout|toutes|depuis le debut|tout l'historique)\b/.test(n)) { from = new Date(2000, 0, 1); label = "tout l'historique"; }
  if (!from) { from = new Date(now); from.setMonth(from.getMonth() - 1); label = "le dernier mois"; }
  return { from, to, label };
}
function parseReport(text){
  const n = norm(text), chs = chantiers();
  let ch = ""; for (const c of chs) if (c.keys.some(k => n.includes(k))) { ch = c.name; break; }
  const cats = [], kw = [];
  if (/\bsav\b/.test(n)) kw.push("sav");
  if (/\bappels?\b/.test(n)) cats.push("appel");
  if (/\b(mails?|courriels?)\b/.test(n)) cats.push("mail", "message");
  if (/\b(frais|depenses?|notes? de frais)\b/.test(n)) cats.push("memo:depense");
  if (/\b(rendez[- ]vous|rdv|reunions?)\b/.test(n)) cats.push("rdv");
  if (/\b(materiel|commandes?)\b/.test(n)) cats.push("materiel");
  if (!ch && !kw.length && !cats.length) {
    const m = n.match(/\b(sur|concernant|pour|du client|client|chantier|a propos de|au sujet de)\s+(le |la |les |l')?([a-z0-9\- ]{3,30}?)(\s+(sur|depuis|des|du|ce|cette|pendant|les)\b|$)/);
    if (m && !/^(les|des|la|le)$/.test(m[3].trim())) kw.push(m[3].trim());
  }
  const P = parsePeriod(n);
  const what = ch || (kw[0] ? kw[0].toUpperCase() === "SAV" ? "SAV" : kw[0] : "") || (cats.length ? { appel: "appels", mail: "mails", "memo:depense": "frais", rdv: "rendez-vous", materiel: "matériel" }[cats[0]] : "") || (SPACE === "perso" ? "vie perso" : "toutes les actions");
  return { ch, cats, kw, from: P.from, to: P.to, plabel: P.label, what };
}
function inRange(i, R){
  const ts = [i.created, i.doneAt, i.due ? Date.parse(i.due + "T12:00") : null].filter(Boolean);
  return ts.some(t => t >= R.from.getTime() && t <= R.to.getTime());
}
function matchReport(i, R){
  const hay = norm([i.title, i.note, i.raw, i.ch, i.mail && i.mail.body, i.mail && i.mail.subject].filter(Boolean).join(" "));
  if (R.ch && i.ch !== R.ch && !chantiers().find(c => c.name === R.ch).keys.some(k => hay.includes(k))) return false;
  if (R.kw.length && !R.kw.every(k => hay.includes(norm(k)))) return false;
  if (R.cats.length && !R.cats.some(c => c === "memo:depense" ? (isMemo(i) && i.rb === "depense") : i.cat === c)) return false;
  return true;
}
const fdt = ts => { const d = new Date(ts); return `${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${String(d.getFullYear()).slice(2)}`; };
let REPORT = null;
async function openReport(text){
  let R = parseReport(text);
  if (CFG.key) {
    ringState("think"); hint("je prépare le rapport…");
    try {
      const raw = await claudeText(`Tu transformes une demande de rapport de ${myName()} en filtre JSON. Aujourd'hui : ${ymd(new Date())}. Chantiers/thèmes connus : ${chantiers().map(c => c.name).join(", ")}.${typeof sejPourRapport === "function" ? sejPourRapport() : ""}
Réponds UNIQUEMENT en JSON : {"ch":"nom exact d'un chantier connu ou \\"\\"","kw":["mots-clés à chercher (ex. sav, nom de client inconnu)"],"cats":["appel|mail|message|rdv|materiel|memo:depense"],"from":"YYYY-MM-DD","to":"YYYY-MM-DD","what":"sujet court du rapport"}. Période par défaut : le dernier mois.`, text, 300);
      const j = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
      const f = new Date(j.from + "T00:00:00"), t = new Date(j.to + "T23:59:59");
      if (!isNaN(f) && !isNaN(t)) R = { ch: chantiers().find(c => c.name === j.ch) ? j.ch : "", kw: (j.kw || []).filter(Boolean).slice(0, 3), cats: (j.cats || []).filter(Boolean), from: f, to: t, plabel: "", what: j.what || R.what };
      if (j.dep && typeof sejRapport === "function") R = sejRapport(R, j.dep) || R;   // lot 64 : la période d'un déplacement
    } catch (e) {}
  }
  const items = S.items.filter(i => inRange(i, R) && matchReport(i, R));
  const done = items.filter(i => i.done && !isMemo(i)).sort((a, b) => (a.doneAt || 0) - (b.doneAt || 0));
  const open = items.filter(i => !i.done && !isMemo(i) && !isList(i)).sort((a, b) => (a.due || "9").localeCompare(b.due || "9"));
  const mails = items.filter(i => i.mail && i.mail.body && (i.mail.sent || i.done)).sort((a, b) => (a.doneAt || a.created) - (b.doneAt || b.created));
  const notes = items.filter(i => isMemo(i) && i.rb !== "depense"), frais = items.filter(i => isMemo(i) && i.rb === "depense");
  const calls = done.filter(i => i.cat === "appel").length, totF = frais.reduce((a, i) => a + (+i.amount || 0), 0);
  const per = `du ${R.from.getDate()} ${MO[R.from.getMonth()]} ${R.from.getFullYear()} au ${R.to.getDate()} ${MO[R.to.getMonth()]} ${R.to.getFullYear()}`;
  REPORT = { R, per, done, open, mails, notes, frais, calls, totF, summary: "" };
  idle();
  paintReport();
  show("report");
  if (CFG.key && items.length) {
    try {
      REPORT.summary = await claudeText(`Tu rédiges la synthèse d'un état d'activité pour ${fullName() || myName()} (${SPACE === "pro" ? (CFG.meSign || "usage professionnel") : "usage personnel"}). 3 à 5 phrases factuelles, claires, professionnelles, en français, sans inventer : ce qui a été fait, ce qui est en cours, points d'attention. Pas de titre, pas de liste, pas d'emoji.`,
        `Sujet : ${R.what} — période ${per}\nFAIT :\n${done.map(i => `- ${fdt(i.doneAt || i.created)} ${i.title}${i.note ? " (" + i.note + ")" : ""}`).join("\n") || "rien"}\nEN COURS :\n${open.map(i => `- ${i.title}${i.due ? " pour le " + i.due : ""}`).join("\n") || "rien"}\nNOTES :\n${notes.map(i => "- " + i.title).join("\n") || "rien"}\nFRAIS : ${frais.length} pour ${eur(totF)}`, 400);
      paintReport();
    } catch (e) {}
  }
}
function reportText(){
  const X = REPORT, L = [];
  L.push(`ÉTAT — ${X.R.what.toUpperCase()}`, X.per.charAt(0).toUpperCase() + X.per.slice(1), `Édité le ${fdt(Date.now())}${SPACE === "pro" && CFG.meSign ? " — " + CFG.meSign : ""}`, "");
  if (X.summary) L.push("SYNTHÈSE", X.summary, "");
  L.push(`EN CHIFFRES : ${X.done.length} action(s) réalisée(s) · ${X.calls} appel(s) · ${X.mails.length} mail(s) · ${X.open.length} en cours${X.frais.length ? " · frais " + eur(X.totF) : ""}`, "");
  if (X.done.length) { L.push("ACTIONS RÉALISÉES"); X.done.forEach(i => L.push(`${fdt(i.doneAt || i.created)}  ${i.title}${i.ch ? " [" + i.ch + "]" : ""}${i.note ? " — " + i.note : ""}`)); L.push(""); }
  if (X.mails.length) { L.push("MAILS ET MESSAGES"); X.mails.forEach(i => { L.push(`${fdt(i.mail.sent || i.doneAt || i.created)}  À ${i.mail.to || "?"} — ${i.mail.subject || i.title}`, ...i.mail.body.split("\n").map(l => "    " + l), ""); }); }
  if (X.open.length) { L.push("EN COURS / À VENIR"); X.open.forEach(i => L.push(`${i.due ? fdt(Date.parse(i.due + "T12:00")) : "  —   "}  ${i.title}${i.ch ? " [" + i.ch + "]" : ""}`)); L.push(""); }
  if (X.notes.length) { L.push("NOTES, INFOS ET IDÉES"); X.notes.forEach(i => L.push(`${fdt(i.created)}  ${i.title}${i.note ? " — " + i.note : ""}`)); L.push(""); }
  if (X.frais.length) { L.push("FRAIS"); sejFraisGroupes(X.frais).forEach(g => { if (g.titre) L.push(`— ${g.titre} : ${eur(g.tot)}`); g.items.forEach(i => L.push(`${fdt(Date.parse((i.due || today()) + "T12:00"))}  ${i.title}${i.ch ? " [" + i.ch + "]" : ""}  ${eur(i.amount)}${i.done ? " (remboursé)" : ""}`)); }); L.push(`TOTAL : ${eur(X.totF)}`, ""); }
  if (!X.done.length && !X.open.length && !X.notes.length && !X.frais.length) L.push("Aucune action trouvée sur cette période.");
  L.push("— " + jvNom());
  return L.join("\n");
}
function paintReport(){
  const X = REPORT, sec = (t, h) => h ? `<h3 class="rpH">${t}</h3>${h}` : "";
  const row = (d, t, s) => `<div class="rpR"><span class="rpD">${d}</span><div><div>${esc(t)}</div>${s ? `<div class="rpS">${esc(s)}</div>` : ""}</div></div>`;
  $("repBody").innerHTML = `
    <div class="rpTop">Nestor · état d'activité</div>
    <h1 class="rpT">${esc(X.R.what.charAt(0).toUpperCase() + X.R.what.slice(1))}</h1>
    <div class="rpP">${X.per}${SPACE === "pro" && CFG.meSign ? " · " + esc(CFG.meSign) : ""}</div>
    ${X.summary ? `<p class="rpSum">${esc(X.summary)}</p>` : (CFG.key ? `<p class="rpSum" style="color:var(--mut)">synthèse en cours…</p>` : "")}
    <div class="rpK"><div><b>${X.done.length}</b>réalisées</div><div><b>${X.calls}</b>appels</div><div><b>${X.mails.length}</b>mails</div><div><b>${X.open.length}</b>en cours</div>${X.frais.length ? `<div><b>${eur(X.totF).replace(",00", "")}</b>frais</div>` : ""}</div>
    ${sec("Actions réalisées", X.done.map(i => row(fdt(i.doneAt || i.created), i.title, [i.ch, i.note].filter(Boolean).join(" · "))).join(""))}
    ${sec("Mails et messages", X.mails.map(i => `<div class="rpR"><span class="rpD">${fdt(i.mail.sent || i.doneAt || i.created)}</span><div><div>À ${esc(i.mail.to || "?")} — ${esc(i.mail.subject || i.title)}</div><pre class="rpM">${esc(i.mail.body)}</pre></div></div>`).join(""))}
    ${sec("En cours / à venir", X.open.map(i => row(i.due ? fdt(Date.parse(i.due + "T12:00")) : "—", i.title, i.ch || "")).join(""))}
    ${sec("Notes, infos et idées", X.notes.map(i => row(fdt(i.created), i.title, i.note || "")).join(""))}
    ${sec("Frais", X.frais.length ? sejFraisGroupes(X.frais).map(g => (g.titre ? `<div class="rpG">${esc(g.titre)} · ${eur(g.tot)}</div>` : "") + g.items.map(i => row(fdt(Date.parse((i.due || today()) + "T12:00")), i.title + " — " + eur(i.amount), [i.ch, i.done ? "remboursé" : ""].filter(Boolean).join(" · "))).join("")).join("") + `<div class="rpR"><span class="rpD"></span><div><b>Total : ${eur(X.totF)}</b></div></div>` : "")}
    ${!X.done.length && !X.open.length && !X.notes.length && !X.frais.length ? `<p class="empty" style="margin-top:30px">Aucune action trouvée sur cette période.</p>` : ""}
    <div class="rpBtns noprint"><button id="rpPdf" class="ok">PDF</button><button id="rpTxt">texte</button><button id="rpMail">envoyer</button><button id="rpClose">fermer</button></div>`;
}
$("report").addEventListener("click", async e => {
  if (!REPORT) return;
  if (e.target.closest("#rpClose")) { hide(); return; }
  if (e.target.closest("#rpPdf") && NATIVE) { tn("print", { name: `Etat ${REPORT.R.what} ${fdt(Date.now()).replace(/\//g, "-")}` }); return; }
  if (e.target.closest("#rpPdf")) { document.title = `Etat ${REPORT.R.what} ${fdt(Date.now()).replace(/\//g, "-")}`; window.print(); setTimeout(() => document.title = jvTitre(), 1500); return; }
  const txt = reportText(), name = `etat-${norm(REPORT.R.what).replace(/[^a-z0-9]+/g, "-")}-${today()}.txt`;
  if (e.target.closest("#rpTxt") && NATIVE) { tn("shareFile", { name, text: txt, title: "Envoyer l'état" }); return; }
  if (e.target.closest("#rpTxt")) {
    const f = new File([txt], name, { type: "text/plain" });
    try { if (navigator.canShare && navigator.canShare({ files: [f] })) { await navigator.share({ files: [f], title: name }); return; } } catch (er) { if (er && er.name === "AbortError") return; }
    const a = document.createElement("a"); a.href = URL.createObjectURL(f); a.download = name; a.click(); toast("fichier texte téléchargé");
    return;
  }
  if (e.target.closest("#rpMail")) location.href = `mailto:?subject=${encodeURIComponent("État " + REPORT.R.what + " — " + REPORT.per)}&body=${encodeURIComponent(txt)}`;
});

/* ===== espaces pro / perso ===== */
function paintSpace(){
  document.body.dataset.space = SPACE;
  [...$("spc").children].forEach(b => b.classList.toggle("on", b.dataset.sp === SPACE));
}
function switchSpace(sp){
  if (sp === SPACE) return;
  if (listening || typing) { stopListen(); idle(); }
  hide(); save(); saveCfg();
  SPACE = sp; LS.set("zap_space", sp);
  Object.assign(CFG, CFG.sp[sp] || PERSO_DEFAULTS);
  CATS = sp === "perso" ? CATS_PERSO : CATS_PRO;
  S = nettoieHeures(LS.get(SKEY(sp), null) || { items: [], doneDays: [] });
  showFar = false; showDone = false; showListe = false;
  paintSpace(); applyVisual(); render(); vib(10);   // pas de pastille : le bouton et la couleur du fond suffisent
}
$("spc").onclick = e => { const b = e.target.closest("button"); if (b) switchSpace(b.dataset.sp); };


/* ---------- lot 20 : la réponse au fil de l'eau ----------
   Claude envoie sa réponse morceau par morceau : le texte s'affiche dès le premier mot, et la voix part dès la première phrase.
   Le message reconstitué est le même qu'avant (texte, outils, réflexion signée), le reste de la conversation ne change pas. */
const jvNow = () => typeof performance !== "undefined" && performance.now ? performance.now() : Date.now();
const jvEffort = t => CFG.cvEffort || (String(t || "").length > 400 || /\b(bilan|analys|compar|expliqu|pourquoi|strat[ée]gi|recherche|prépare|rédige|redige)/i.test(t || "") ? "medium" : "low");
async function cvCallFlux(extras, surTexte, effort){
  const R = jvFcOn() ? null : jvRouteAutre(), niv = R ? (extras === false ? 0 : typeof extras === "number" ? extras : JV_CACHE_R) : cvNiv(extras);   // lot 34 : le spécialiste a son modèle
  const from = JV.from != null && JV.from < JV.msgs.length ? JV.from : cvFenetre(), c = cvCorps(from, niv);
  const fc = jvFcOn();
  const body = fc ? { model: JV_FC_MODEL, max_tokens: 900, system: niv >= 1 ? [{ type: "text", text: JV_FC_SYS, cache_control: { type: "ephemeral" } }] : JV_FC_SYS, tools: JV_FC_TOOLS, messages: c.messages, stream: CFG.cvFlux !== false }
    : { model: R ? R.model : CV_MODEL, max_tokens: R ? 2000 : 4000, system: c.system, tools: jvOutilsRoute(), messages: c.messages, stream: CFG.cvFlux !== false };
  if (niv >= 1 && !fc && !R) body.output_config = { effort: jvEffortMax(JV_ROUTE && JV_ROUTE.effort, effort) };   // lot 35 : le majordome réfléchit plus quand on le lui demande
  else if (niv >= 1 && !fc && R && R.model === JV_HAIKU) body.output_config = { effort: "low" };   // lot 53 : le secrétaire, le documentaliste, l'intendant
  else if (niv >= 1 && fc && JV_FC_MODEL === JV_HAIKU) body.output_config = { effort: "low" };   // lot 54 : l'entretien ne réfléchit plus 7 s par question
  if (niv >= 2) body.cache_control = { type: "ephemeral" };
  let ac = null; try { ac = new AbortController(); } catch (e) {}
  let wd = 0; const garde = ms => { clearTimeout(wd); if (ac) wd = setTimeout(() => { try { ac.abort(); } catch (e) {} }, ms); };   // lot 40 : une connexion qui se fige n'immobilise plus Nestor
  garde(body.stream ? 45000 : 120000);
  const pf0 = jvNow();   // lot D : la durée de l'appel
  const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST", signal: ac ? ac.signal : undefined,
    headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
    body: JSON.stringify(body) });
  if (!r.ok) {
    clearTimeout(wd);
    let j = null; try { j = await r.json(); } catch (e) {}
    if (niv > 0 && r.status === 400 && /cache_control|output_config|effort|ttl/i.test(JSON.stringify(j || ""))) { if (R) { JV_CACHE_R = cvNivSuivant(niv, j); return cvCallFlux(JV_CACHE_R, surTexte, effort); } JV_CACHE = cvNivSuivant(niv, j); return cvCallFlux(JV_CACHE, surTexte, effort); }
    if (R && r.status !== 401) { try { jvBN("erreur", "réflexion", `${R.nom} ${r.status} → majordome · ${String(j && j.error && j.error.message || "").slice(0, 160)}`); } catch (e) {} JV_ROUTE = jvAgent("majordome", "repli"); JV_ROUTE_DER = { ag: "majordome", at: Date.now() }; if (JV_CHRONO) { JV_CHRONO.ag = "majordome"; JV_CHRONO.mo = jvModeleCourt(CV_MODEL); } return cvCallFlux(extras, surTexte, effort); }   // le spécialiste ne répond pas : le majordome reprend
    throw { status: r.status, j };
  }
  // pas de flux (réglage, ou réponse déjà entière) : comme avant
  if (!body.stream || !r.body || !r.body.getReader) { const j = await r.json(); clearTimeout(wd); (j.content || []).forEach(b => { if (b.type === "text" && b.text && surTexte) surTexte(b.text); }); return j; }
  const msg = { content: [], stop_reason: null, usage: {} }, json = {};
  const evenement = d => {
    if (d.type === "message_start") Object.assign(msg.usage, (d.message && d.message.usage) || {});
    else if (d.type === "content_block_start") { msg.content[d.index] = JSON.parse(JSON.stringify(d.content_block)); if (/tool_use$/.test(d.content_block.type)) json[d.index] = ""; }
    else if (d.type === "content_block_delta") {
      const b = msg.content[d.index], x = d.delta || {}; if (!b) return;
      if (x.type === "text_delta") { b.text = (b.text || "") + x.text; if (surTexte) surTexte(x.text); }
      else if (x.type === "input_json_delta") json[d.index] += x.partial_json || "";
      else if (x.type === "thinking_delta") b.thinking = (b.thinking || "") + x.thinking;
      else if (x.type === "signature_delta") b.signature = (b.signature || "") + x.signature;
      else if (x.type === "citations_delta") (b.citations = b.citations || []).push(x.citation);
    }
    else if (d.type === "content_block_stop") { if (d.index in json) { const b = msg.content[d.index]; try { b.input = json[d.index] ? JSON.parse(json[d.index]) : (b.input || {}); } catch (e) { b.input = {}; } delete json[d.index]; } }
    else if (d.type === "message_delta") { if (d.delta && d.delta.stop_reason) msg.stop_reason = d.delta.stop_reason; if (d.usage) Object.assign(msg.usage, d.usage); }
    else if (d.type === "error") throw { status: (d.error && d.error.type) === "overloaded_error" ? 529 : 500, j: { error: d.error } };
  };
  const rd = r.body.getReader(), dec = new TextDecoder(); let buf = "";
  for (;;) {
    const { value, done } = await rd.read();
    garde(45000);
    if (value) buf += dec.decode(value, { stream: true });
    let k;
    while ((k = buf.indexOf("\n\n")) >= 0) {
      const bloc = buf.slice(0, k); buf = buf.slice(k + 2);
      const data = bloc.split("\n").filter(l => l.startsWith("data:")).map(l => l.slice(5).trim()).join("");
      if (data) { let d = null; try { d = JSON.parse(data); } catch (e) {} if (d) evenement(d); }
    }
    if (done) break;
  }
  clearTimeout(wd);
  msg.content = msg.content.filter(Boolean);
  try { Object.defineProperty(msg.usage, "__ms", { value: jvNow() - pf0, enumerable: false, configurable: true }); } catch (e) {}
  return msg;
}
/* découpe le texte qui arrive en phrases à dire (pas après « M. », « Dr. »…) */
function jvDecoupe(voix){
  let tampon = "", nb = 0;
  const vite = () => nb === 0 && voix && typeof jvVoixMistral === "function" && jvVoixMistral() && CFG.jvVoixVite !== false;   // lot 38 : il parle dès la première phrase
  const prise = () => nb === 0 && voix && typeof jvVoixMistral === "function" && jvVoixMistral() && !vite();   // v64 : une seule prise tant que la réponse est courte
  const vm = () => nb > 0 && typeof jvVoixMistral === "function" && jvVoixMistral();
  const mini = () => vite() ? 60 : vm() ? 220 : 25;   // lot 26 : David lit par blocs, sans changer de voix à chaque phrase
  const reste = () => vite() || vm() ? 70 : 0;    // v60 : jamais de petit bout de fin tout seul (Voxtral déraille sur un texte trop court) : il reste collé au bloc d'avant
  const virgule = () => nb === 0 && voix && !(typeof jvVoixMistral === "function" && jvVoixMistral()) && CFG.jvVoixVirgule !== false;   // lot 73 : la voix du téléphone part dès la première virgule
  const sortir = fin => {
    const out = [];
    for (;;) {
      const premier = prise();
      if (premier && (fin || jvSansEmo(tampon).trim().length < 250)) break;   // courte : tout d'un bloc à la fin ; longue : premier bloc à 250 caractères
      const rx = virgule() ? /[.!?…,;](?=\s)|\n/g : /[.!?…](?=\s)|\n/g; let m, cut = -1;
      while ((m = rx.exec(tampon))) {
        const i = m.index + 1, avant = tampon.slice(0, i);
        if (jvSansEmo(avant).trim().length < (virgule() && /[,;]/.test(m[0]) ? 30 : mini())) continue;   // v60 : on compte les mots dits, pas les balises
        if (m[0] === "." && /(?:^|\s)(?:M|Mme|Mlle|Dr|St|Ste|cf|ex|etc|n°|[A-Z])\.$/.test(avant)) continue;
        if (reste() && jvSansEmo(tampon.slice(i)).trim().length < reste()) break;
        cut = i; if (!premier) break;   // premier bloc : jusqu'à la dernière fin de phrase disponible
      }
      if (cut < 0) break;
      out.push(tampon.slice(0, cut).trim()); tampon = tampon.slice(cut); nb++;
    }
    if (fin && tampon.trim()) { out.push(tampon.trim()); tampon = ""; nb++; }
    return out.filter(Boolean);
  };
  return { ajoute: t => { tampon += t; return sortir(false); }, fin: () => sortir(true) };
}
/* la voix phrase par phrase : chaque phrase est demandée tout de suite, et jouée à son tour */
const JV_VQ = { gen: 0, file: [], joue: false, ok: null, t0: 0, nq: 0, muet: false };
function jvVoixDebut(){
  JV_VQ.gen++; JV_VQ.chr = null; JV_VQ.emo = ""; JV_VQ.file = []; JV_VQ.joue = false; JV_VQ.ok = null; JV_VQ.t0 = 0; JV_VQ.nq = 0; JV_VQ.muet = false; JV_VQ.chaud = false;
  JV_VJ = { m: 0, t: 0, c: 0, r: 0, w: "" };
  try { if (JV_AUDIO) { JV_AUDIO.pause(); JV_AUDIO = null; } } catch (e) {}
}
/* v60 · le journal de la voix (qui a parlé à la dernière réponse : David ou le téléphone, et pourquoi) */
let JV_VJ = { m: 0, t: 0, c: 0, r: 0, w: "" };
function jvVJ(k, w){ try { JV_VJ[k] = (JV_VJ[k] || 0) + 1; if (w) JV_VJ.w = w; LS.set("copilote_vj", JV_VJ); } catch (e) {} }
function jvVJTxt(){
  const v = LS.get("copilote_vj", null); if (!v || !(v.m || v.t) || !jvVoixMistral()) return "";
  return `voix : David ${v.m}` + (v.t ? `, téléphone ${v.t} (${v.w || "?"})` : "") + (v.r ? `, ${v.r} refaite${v.r > 1 ? "s" : ""}` : "") + (v.c ? `, ${v.c} en mémoire` : "");
}
/* la voix du téléphone en secours : ton neutre (son curseur grave/aigu ne vaut que pour elle, pas pour David) */
function jvSecours(t, then, why){
  if (!jvVoixMistral()) return _jvSpeak(t, then);
  jvVJ("t", why);
  const p = CFG.jvPitch, v = CFG.jvVoix; CFG.jvPitch = 1; CFG.jvVoix = "";
  try { return _jvSpeak(t, then); } finally { CFG.jvPitch = p; CFG.jvVoix = v; }
}
/* les petites phrases de David qui reviennent (« Très bien, je regarde. ») : une bonne prise, gardée 7 jours et rejouée sans attendre */
const jvVcCle = async k => "vc|" + b64url(new Uint8Array(await crypto.subtle.digest("SHA-256", TE.encode(k)))).slice(0, 24);
async function jvVcGet(k){ try { const v = await kvGet(await jvVcCle(k)); return v && Date.now() - v.at < 7 * 864e5 ? v.s : null; } catch (e) { return null; } }
async function jvVcSet(k, s){
  try {
    const c = await jvVcCle(k), L = (LS.get("copilote_vc", null) || []).filter(x => x !== c); L.push(c);
    while (L.length > 20) kvDel(L.shift()).catch(() => {});
    LS.set("copilote_vc", L); await kvSet(c, { s, at: Date.now() });
  } catch (e) {}
}
function jvVcVide(){ try { (LS.get("copilote_vc", null) || []).forEach(c => kvDel(c).catch(() => {})); LS.set("copilote_vc", []); } catch (e) {} }
async function jvVoixPermise(){
  if (CFG.jvDiscret || CFG.jvParle === false || CFG.vSay === "0") return false;
  if (NATIVE && CFG.jvDiscretAuto !== false) { try { const r = await tn("sonState"); if (r && (r.ringer < 2 || r.dnd) && !r.casque) return false; } catch (e) {} }
  return true;
}
async function jvVoixAudio(t){
  if (jvVoixMistral()) {
    if (!/\[emotion=/i.test(t)) t = JV_EMO_FOND + " " + t;   // jamais sans émotion : sinon Voxtral improvise (ton aigu et enjoué)
    const r0 = +CFG.jvRate || 1.05, pace = r0 >= 1.2 ? "[pace=fast] " : r0 <= 0.85 ? "[pace=slow] " : "";
    if (pace && !/\[pace=/i.test(t)) t = pace + t;
    const voix = CFG.jvVoix.slice(2), ex = jvExpr(), k = ["m", voix, ex, t].join("|"), court = jvSansEmo(t).trim().length <= 60;
    if (JV_SONS.has(k)) return JV_SONS.get(k);
    if (court) { const s = await jvVcGet(k); if (s) { JV_SONS.set(k, s); jvVJ("c"); return s; } }
    if (!CFG.mkey) return null;
    const r = await vFn({ action: "mistral", texte: t, voix, expr: ex, cle: CFG.mkey });
    if (!r || !r.ok || !r.audio) { jvVoixMErreur(r); return null; }
    jvVoixMCompte(+r.n || t.length); if (r.relance) jvVJ("r");
    const src = "data:" + (r.mime || "audio/wav") + ";base64," + r.audio;
    JV_SONS.set(k, src); if (JV_SONS.size > 24) JV_SONS.delete(JV_SONS.keys().next().value);
    if (court && !r.long) jvVcSet(k, src);   // une prise jugée bonne : gardée pour la prochaine fois
    return src;
  }
  t = jvSansEmo(t);
  const voix = CFG.jvVoix.slice(2), mode = CFG.jvStyle ? "style" : "hd", style = mode === "style" ? (CFG.jvStyleTxt || JV_STYLE_DEF) : "";
  const k = [mode, voix, style, t].join("|");
  if (JV_SONS.has(k)) return JV_SONS.get(k);
  const r = await vFn({ action: "dire", texte: t, voix, mode, style });
  if (r && r.mois) LS.set("copilote_vmois", { m: curMonth(), u: r.mois });
  if (!r || !r.ok || !r.audio) return null;
  const src = "data:" + (r.mime || "audio/mpeg") + ";base64," + r.audio;
  JV_SONS.set(k, src); if (JV_SONS.size > 30) JV_SONS.delete(JV_SONS.keys().next().value);
  return src;
}
/* le court accusé de réception, avec la voix du téléphone : seulement si la voix est permise et qu'aucune phrase de la réponse n'est partie.
   La réponse attend qu'il soit fini : jamais l'un par-dessus l'autre. */
const JV_LENTS = new Set(["recherche_web", "sante_bilan", "horaires_bus", "meteo", "trajet_voiture", "mails", "lire_mail", "derniers_messages", "agenda", "chercher_souvenirs", "chercher_contact", "journal", "chauffage"]);
let JV_ACC = null;
function jvAccuse(){
  const g = JV_VQ.gen; let fait = false;
  const dit = async () => {
    if (fait) return; fait = true; clearTimeout(to);
    if (!(await jvVoixPermise()) || g !== JV_VQ.gen || JV_VQ.nq || !JV.busy) return;
    const p = CFG.jvPitch, v = CFG.jvVoix; if (jvVoixMistral()) { CFG.jvPitch = 1; CFG.jvVoix = ""; }
    try { JV_ACC = new Promise(fin => _jvSpeak("Je regarde.", fin)); } finally { CFG.jvPitch = p; CFG.jvVoix = v; }
  };
  const to = setTimeout(dit, 3000);
  return { dit, stop: () => { fait = true; clearTimeout(to); } };
}
function jvVoixPhrase(t){
  const brut = String(t || "");
  t = jvPourVoix(brut).trim(); if (!t || JV_VQ.muet) return;
  if (!JV_VQ.chr) JV_VQ.chr = JV_CHRONO;   // la réponse dont c'est la voix, même si une autre commence avant le premier son
  const g = JV_VQ.gen; let tm = jvVoixMistral() ? jvPourVoixEmo(brut) : t;
  if (jvVoixMistral()) {   // chaque morceau est lu à part : il reprend l'émotion en cours (sinon le ton de fond), pour une voix continue
    if (!/^\s*\[emotion=/i.test(tm)) tm = (JV_VQ.emo || JV_EMO_FOND) + " " + tm;
    const e = tm.match(/\[emotion=[a-z-]+\]/gi); if (e) JV_VQ.emo = e[e.length - 1];
  }
  JV_VQ.file.push({ t, i: JV_VQ.nq++, src: jvVoixEnLigne() && MEM.tok && navigator.onLine !== false ? jvVoixAudio(tm).catch(() => null) : null });
  if (!JV_VQ.joue) { JV_VQ.joue = true; jvVoixSuite(g); }
}
/* le premier son (null : pas de voix, téléphone discret ou voix coupée) est noté sur la réponse qui parle, même si une autre a pris le chrono entre-temps */
function jvVoixMesure(t){
  const c = JV_VQ.chr || JV_CHRONO; if (!c) return;
  const cur = JV_CHRONO; JV_CHRONO = c;
  try { jvChrono(t == null ? { mu: 1 } : { voix: t }); } finally { JV_CHRONO = cur; }
}
async function jvVoixSuite(g){
  if (JV_VQ.ok === null) JV_VQ.ok = jvVoixPermise();
  if (!(await JV_VQ.ok) || g !== JV_VQ.gen) { if (g === JV_VQ.gen) { jvVoixMesure(null); JV_VQ.file = []; JV_VQ.joue = false; try { jvBulleDit(Infinity); } catch (e) {} } return; }
  if (JV_ACC) { await JV_ACC; JV_ACC = null; if (g !== JV_VQ.gen) return; }
  const it = JV_VQ.file.shift(); if (!it) { JV_VQ.joue = false; return; }
  const suite = () => { if (g === JV_VQ.gen) jvVoixSuite(g); };
  let src = null; if (it.src) { try { src = await it.src; } catch (e) {} }
  if (g !== JV_VQ.gen) return;
  if (src && !JV_VQ.chaud) { JV_VQ.chaud = true; await jvChauffe(); if (g !== JV_VQ.gen) return; }
  try { jvBulleDit(it.i); } catch (e) {}   // la bulle fonce la phrase qui se dit
  if (!JV_VQ.t0) { JV_VQ.t0 = jvNow(); jvVoixMesure(JV_VQ.t0); }
  if (src) {
    try {
      if (JV_AUDIO) JV_AUDIO.pause();
      const a = jvAudioNeuf(src); JV_AUDIO = a; let fini = false; jvHaloSon(a); jvSonVu(a);
      const f = () => { if (!fini) { fini = true; suite(); } }, repli = why => { if (!fini) { fini = true; jvSecours(it.t, suite, why); } };
      try { a.preservesPitch = true; a.playbackRate = jvVitesseG(); } catch (e) {}
      a.onended = f; a.onerror = () => repli("son illisible"); a.addEventListener("playing", () => jvVJ("m"), { once: true });
      const p = a.play(); if (p && p.catch) p.catch(() => repli("lecture refusée"));
      setTimeout(f, 6000 + it.t.length * 110);
      return;
    } catch (e) {}
  }
  if (it.src) return jvSecours(it.t, suite, "voix en ligne muette");   // la synthèse en ligne a échoué : la voix du téléphone, sans redemander
  speak(it.t, suite);
}
/* le chronomètre : où passe le temps (Claude, voix) */
let JV_CHRONO = null;
const JV_CHR_LS = "copilote_chrono";
/* lot 34 : chaque réponse garde ses étapes (écoute, préparation, réflexion, outils, voix) et le spécialiste qui l'a faite */
function jvChrono(x){
  if (!JV_CHRONO) return;
  for (const k of Object.keys(x)) if (JV_CHRONO[k] == null) JV_CHRONO[k] = x[k];
  const c = JV_CHRONO, s = v => v == null ? null : Math.round((v - c.t0) / 100) / 10, now = Date.now();
  const L = (LS.get(JV_CHR_LS, null) || []).filter(e => e.id !== c.id && now - (e.at || e.id || 0) < 35 * 864e5);
  const e = { id: c.id, at: c.at || c.id, premier: s(c.premier), total: s(c.fin), voix: s(c.voix), etapes: c.etapes || 1, ag: c.ag || "", pq: c.pq || "", mo: c.mo || "", src: c.src || "",
    ec: c.ec == null ? null : c.ec, av: c.av == null ? null : c.av, br: c.br == null ? null : c.br, dic: c.dic || "", tri: c.tri || 0, ou: c.ou ? Math.round(c.ou / 100) / 10 : 0, on: c.on ? [...new Set(c.on)].join(" ") : "", usd: c.usd || 0, ok: c.ok !== false,
    mu: c.mu ? 1 : 0, pw: c.pw ? 1 : 0, cr: c.cr || 0, cw: c.cw || 0, ci: c.ci || 0, c1: c.c1 == null ? null : c.c1, cn: c.cn == null ? null : c.cn, v: TEMPO_BUILD };   // lot 37 : la mémoire des consignes ; lot 47 : la version
  const d = e.voix != null ? e.voix : e.premier != null ? e.premier : e.total;   // une simple note, sans un mot : jusqu'à ce qu'elle soit rangée
  e.pe = d == null ? null : Math.round(((e.ec || 0) + (e.av || 0) + d) * 10) / 10;   // perçu : de la fin de sa phrase au premier son (ou au premier mot, ou à la note rangée)
  L.push(e); LS.set(JV_CHR_LS, L.slice(-900));
  try { if (e.ok) jvLenteur(e, c); } catch (er) {}
  try { jvDiagMaj(e); } catch (er) {}
}
function jvChronoTxt(){
  const L = (LS.get(JV_CHR_LS, null) || []).filter(e => e.total != null); if (!L.length) return "";
  const d = L[L.length - 1], f = v => v == null ? "—" : String(v).replace(".", ",") + " s";
  return `dernière réponse : premier mot ${f(d.premier)}, complète ${f(d.total)}${d.voix != null ? ", voix " + f(d.voix) : ""}${d.pe != null ? ", perçu " + f(d.pe) : ""}` + (jvVJTxt() ? " · " + jvVJTxt() : "");
}
function cvCount(u, cat, P){
  if (!u) return 0;
  const CV_PRICE_ = P || CV_PRICE;
  const c1h = (u.cache_creation && u.cache_creation.ephemeral_1h_input_tokens) || 0, cw = (u.cache_creation_input_tokens || 0) - c1h;
  const usd = ((u.input_tokens || 0) * CV_PRICE_.in + cw * CV_PRICE_.cw + c1h * CV_PRICE_.cw1h + (u.cache_read_input_tokens || 0) * CV_PRICE_.cr + (u.output_tokens || 0) * CV_PRICE_.out) / 1e6;
  const m = cvMonth(); m.usd += usd; m.n++; m.par = m.par || {}; const k = cat || "autre"; m.par[k] = (m.par[k] || 0) + usd; LS.set("copilote_conso", m);
  try { pfNote(k, usd, u.__ms); } catch (e) {}   // lot D : vitesse et coût par jour
  return usd;
}
/* les dictées rangées par Haiku : comptées à part (hors plafond Sonnet), pour voir l'ensemble */
const CV_PRIX_HAIKU = { in: 0.10, cw: 0.125, cw1h: 0.20, cr: 0.01, out: 0.50 };
function jvCountHaiku(u, cat){
  if (!u) return 0;
  const usd = ((u.input_tokens || 0) * CV_PRIX_HAIKU.in + (u.cache_creation_input_tokens || 0) * CV_PRIX_HAIKU.cw + (u.cache_read_input_tokens || 0) * CV_PRIX_HAIKU.cr + (u.output_tokens || 0) * CV_PRIX_HAIKU.out) / 1e6;
  const m = cvMonth(); m.haiku = (m.haiku || 0) + usd; LS.set("copilote_conso", m);
  try { pfNote(cat || "tri", usd, u.__ms, { hp: 1 }); } catch (e) {}   // lot D : hors plafond, mais compté par jour
  return usd;
}
function cvDetailConso(){
  const m = cvMonth(), par = m.par || {}, L = Object.entries(par).filter(([, v]) => v >= 0.005).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${cvMoney(v)}`);
  const reste = m.usd - Object.values(par).reduce((a, b) => a + b, 0);
  if (reste >= 0.05) L.push(`avant le détail ${cvMoney(reste)}`);
  return (L.length ? "détail : " + L.join(", ") : "") + (m.haiku >= 0.005 ? (L.length ? " · " : "") + `dictées (Haiku, hors plafond) ${cvMoney(m.haiku)}` : "");
}
async function cvSend(text, opt){
  text = (text || "").trim(); if (!text || JV.busy) return false;
  const secours = !!(opt && opt.secours);
  cvFraiche();
  { const rc = !jvFcOn() && jvRaccourci(jvAppel(text) || text);   // « je pars », « je rentre » : tout de suite, sans Claude
    if (rc) {
      JV.busy = true; cvStatus("je m'en occupe…");
      try { const o = await jvFaireRaccourci(rc, text); if (!o.silence && opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(o.err || o.dit)); } catch (e) {} } }
      finally { JV.busy = false; cvStatus(""); cvPaint(); }
      return true;
    } }
  if (!jvFcOn() && jvAcroDemande(text, JV.at && Date.now() - JV.at < 3 * 60000)) {
    const r = jvAcro();
    JV.view.push({ r: "u", t: text }, { r: "a", t: r.ecrit, usd: 0 });
    JV.msgs.push({ role: "user", content: text }, { role: "assistant", content: r.ecrit });
    if (opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0") { try { speak(jvPourVoix(r.dit)); } catch (e) {} }
    JV.at = Date.now(); await cvSave(); cvPaint(); return true;
  }
  if (!jvFcOn() && jvFcDemande(text)) jvFcDebut();   // lot 28 : « faisons connaissance » → l'entretien, mené par Haiku
  if (jvFcOn()) { JV_FC.at = Date.now(); JV_FC.cible = JV_FC.piste || []; JV_FC.piste = []; }
  if (secours && (!CFG.key || cvMonth().usd >= cvCap())) return false;   // le tri rapide (Haiku, hors plafond) prend le relais
  if (!CFG.key) { JV.view.push({ r: "a", t: "Il me faut ta clé Claude : réglages > Claude." }); cvPaint(); return; }
  if (cvMonth().usd >= cvCap()) { JV.view.push({ r: "a", t: `J'ai bien peur que le plafond du mois soit atteint (${cvMoney(cvCap())}). Tu peux le changer dans l'onglet mémoire.` }); cvPaint(); return; }
  cvFraiche();
  const val = JV.notes.length ? `<validations>\n${JV.notes.join("\n")}\n</validations>\n` : "";
  JV.notes = [];
  const vu = { r: "u", t: text }; JV.view.push(vu);
  JV.busy = true; cvPaint(); cvStatus("je réfléchis…");
  const base = JV.msgs.length;
  let reussi = false;
  const fcm = jvFcOn();
  JV_ROUTE = null; const pAig = fcm ? null : jvAiguillage(text, opt).catch(() => null);   // lot 34 : l'aiguilleur, pendant que le contexte se prépare
  const fcPre = fcm ? await jvFcAvant(text) : "";   // lot 63 : un appel au lieu de trois, et plus de questions en boucle
  JV.msgs.push({ role: "user", content: fcm
    ? `<proches>\n${jvProchesListe() || "(aucune fiche encore)"}\n</proches>\n<pistes>\n${jvFcPistes()}\n</pistes>\n<souvenirs>\n${cvSouvenirs("famille sœur frère parents enfants ami amis golf collègue voisin médecin", 2500)}\n</souvenirs>\n${fcPre}${text}`
    : `<souvenirs>\n${cvSouvenirs(text, opt && opt.cercle ? 4500 : 7000)}\n</souvenirs>\n<contexte>\n${await cvContexte()}\n</contexte>\n${val}\n${text}` });
  JV.from = fcm ? Math.max(JV_FC.from, cvFenetre()) : cvFenetre();
  // lot 20 : la réponse s'affiche et se dit au fil de l'eau
  const voix = !!(opt && opt.voix && CFG.jvParle !== false && CFG.vSay !== "0"), dec = jvDecoupe(voix), effort = jvEffort(text);
  const bul = opt && typeof opt.phrase === "function" ? opt.phrase : null, dire = ps => ps.forEach(p => { if (bul) { try { bul(p); } catch (e) {} } if (voix) jvVoixPhrase(p); });
  if (voix) jvVoixDebut();
  const acc = voix ? jvAccuse() : null;   // rien de dit après 3 s, ou un outil lent : « Je regarde. », une seule fois
  try { await pAig; } catch (e) {}
  JV_CHRONO = Object.assign({ id: Date.now(), t0: jvNow(), at: Date.now() }, jvChronoDebut(opt, fcm));
  let vivant = null, peint = 0, etapes = 0, autresOutils = false;
  window.JV_MAISON_SILENCE = "";   // v145 : remis à zéro à chaque tour
  const maisonSil = () => (!autresOutils && window.JV_MAISON_SILENCE) || null;   // maison_agir réussi sans autre outil : pas de texte final de Claude
  const surTexte = t => {
    if (maisonSil()) return;
    if (JV_CHRONO && JV_CHRONO.premier == null) { JV_CHRONO.premier = jvNow(); cvStatus(""); }
    if (!vivant) { vivant = { r: "a", t: "", live: 1 }; JV.view.push(vivant); }
    vivant.t += t;
    if (voix || bul) dire(dec.ajoute(t));
    const n = jvNow(); if (n - peint > 120) { peint = n; cvPaint(); }
  };
  try {
    let usd = 0; const texts = [], tools = [], seen = new Set(), rech = [];   // lot 47 : ce que les recherches ont trouvé
    for (let step = 0; step < 6; step++) {
      etapes = step + 1;
      const j = await cvCallFlux(undefined, surTexte, effort);
      try { jvCacheNote(j.usage, step); } catch (e) {}   // lot 37
      usd += fcm ? cvCount(j.usage, "faire connaissance", CV_PRIX_HAIKU) : jvRouteAutre() ? cvCount(j.usage, JV_ROUTE.nom, CV_PRIX_HAIKU) : cvCount(j.usage, /^Mon brief du jour/.test(text) ? "brief" : /\bcheck\b/i.test(text) ? "check" : opt && opt.cercle ? "rond (dictées)" : "conversation");
      const content = j.content || [];
      const uses = content.filter(b => b.type === "tool_use");
      if (uses.some(u => u.name !== "maison_agir")) autresOutils = true;
      const t1 = content.filter(b => b.type === "text").map(b => b.text).join("\n").trim(); if (t1 && !(maisonSil() && !uses.length)) texts.push(t1);
      if (JV_CHRONO && uses.length) (JV_CHRONO.on = JV_CHRONO.on || []).push(...uses.map(u => u.name));
      for (const t of uses) if (!JV_LOCAL[t.name]) { const k = t.name + JSON.stringify(t.input || {}); if (!seen.has(k)) { seen.add(k); tools.push(t); } }
      // lot 57 : l'entretien — une fiche rangée (même avec « c'est noté ») sans question au bout : on lui rend la main pour la question suivante, sauf s'il vient de refermer
      const fcSuite = fcm && uses.length > 0 && !uses.some(t => t.name === "fin_entretien") && !/\?\s*[»"']?\s*$/.test(t1);
      if (j.stop_reason !== "tool_use" || !uses.some(t => JV_LOCAL[t.name]) && !fcSuite) break;
      if (t1 && vivant) vivant.t += "\n\n";
      if (uses.some(t => t.name === "maison_agir") && haRepMode() !== "normal") { dec.fin(); if (vivant) { JV.view.splice(JV.view.indexOf(vivant), 1); vivant = null; } }   // v145 : « je m'en occupe » avant maison_agir ne se dit pas quand il veut le silence
      else if (voix || bul) dire(dec.fin());   // la phrase d'attente (« je regarde ton agenda ») se dit tout de suite
      // il a besoin d'une info (bus, météo) : on la calcule ici et on la lui rend
      JV.msgs.push({ role: "assistant", content });
      const results = [];
      if (acc && !maisonSil() && uses.some(t => JV_LENTS.has(t.name))) acc.dit();
      for (const t of uses) {
        let out;
        if (JV_LOCAL[t.name]) { cvStatus(JV_ATTENTE[t.name] || "je regarde…"); const o0 = jvNow(); try { out = await JV_LOCAL[t.name](t.input || {}); } catch (e) { out = { erreur: "indisponible pour l'instant" }; try { jvBN("erreur", "outil", t.name, { x: "panne : " + String((e && e.message) || e).slice(0, 140) }); out.__bn = true; } catch (e2) {} } if (JV_CHRONO) JV_CHRONO.ou = (JV_CHRONO.ou || 0) + jvNow() - o0; if (out && out.erreur && !out.__bn) { try { jvBN("erreur", "outil", t.name, { x: String(out.erreur).slice(0, 160) }); } catch (e) {} } if (out) delete out.__bn; }
        else out = /^(proposer_(rappel|rappel_lieu|courses)|noter|noter_deplacement|veiller)$/.test(t.name) ? { ok: "ajouté tout de suite (il peut annuler)" } : /^(regler_curseur|partager|noter_evolution|regle_tri|retenir_mot|fiche_proche|gout_humour|fin_entretien|portrait|fil)$/.test(t.name) ? { ok: "fait" } : { ok: "proposé à l'utilisateur : il validera lui-même" };
        const js = JSON.stringify(out);
        if (t.name === "recherche_web" && out && !out.erreur) rech.push({ q: (t.input || {}).requete || "", o: out });
        results.push({ type: "tool_result", tool_use_id: t.id, content: (js.length > 8000 && out && out.consigne ? JSON.stringify(Object.assign({ consigne: out.consigne }, out)) : js).slice(0, 8000) });   // la consigne passe avant d'être coupée
      }
      JV.msgs.push({ role: "user", content: results });
      cvStatus("je réfléchis…");
    }
    // on ne garde dans l'historique que sa question et la réponse finale (les étapes intermédiaires servent une fois)
    JV.msgs.splice(base + 1);
    const sil = maisonSil();
    let txt = sil ? (sil.mode === "bref" ? sil.dit : "") : texts.join("\n\n").trim();   // v145 : silence = aucune bulle, aucune voix ; très bref = seulement la phrase locale
    if (sil && txt && (voix || bul)) dire(dec.ajoute(txt));
    const aMsg = { role: "assistant", content: txt || (sil ? "(fait, sans réponse parlée)" : "(je te propose quelque chose ci-dessous)") };
    try { aMsg.ag = fcm ? "entretien" : (JV_ROUTE && JV_ROUTE.ag) || "majordome"; const n = jvRechNote(rech); if (n) aMsg.rech = n; } catch (e) {}   // lot 47 : pour le chef d'orchestre
    JV.msgs.push(aMsg);
    if (txt) { if (vivant) { vivant.t = txt; delete vivant.live; vivant.usd = usd; vivant.ch = JV_CHRONO && JV_CHRONO.id; } else JV.view.push({ r: "a", t: txt, usd, ch: JV_CHRONO && JV_CHRONO.id }); }
    else if (vivant) JV.view.splice(JV.view.indexOf(vivant), 1);
    if (voix || bul) dire(dec.fin());
    JV_CHRONO.etapes = etapes; JV_CHRONO.usd = usd; jvChrono({ fin: jvNow() });
    try { jvApresReponse(txt); } catch (e) {}
    const v0 = JV.view.length, notes = [];
    for (const t of tools) {
      const x = t.input || {};
      // lot 24 : ce qu'il dicte se range, ses curseurs se règlent, une liste part, une demande va au carnet
      if (t.name === "noter") { try { notes.push(...jvNoterApply(x, text, opt && opt.src ? opt.src : opt && opt.voix ? "voix" : "texte", !!txt)); } catch (e) {} }
      if (t.name === "regler_curseur") { try { jvCurseurRegle(x); } catch (e) {} }
      if (t.name === "partager") { try { await jvPartager(x); } catch (e) {} }
      if (t.name === "noter_evolution") { try { jvEvolution(x); } catch (e) {} }
      if (t.name === "regle_tri") { try { jvRegleApply(x); } catch (e) {} }
      if (t.name === "retenir_mot") { try { jvMotApply(x); } catch (e) {} }
      if (t.name === "gout_humour") { try { jvHumourApply(x); } catch (e) {} }
      if (t.name === "fiche_proche") { try { if (await jvProcheApply(x)) JV_FC.n++; } catch (e) {} }
      if (t.name === "fin_entretien" && jvFcArretVoulu(text)) jvFcFin();
      if (t.name === "portrait") { try { if (await jvPortraitApply(x)) JV_FC.n++; } catch (e) {} }
      if (t.name === "fil") { try { jvFilApply(x); } catch (e) {} }   // lot 96
      if (t.name === "noter_deplacement") { try { jvSejApply(x); } catch (e) {} }   // lot 63
      if (t.name === "noter_planning") { try { jvPlanApply(x); } catch (e) {} }   // lot 98
      if (t.name === "veiller") { try { veilApply(x); } catch (e) {} }   // lot 71
      if (t.name === "proposer_souvenir" && x.texte) JV.view.push({ r: "p", k: "retenir", t: String(x.texte).slice(0, 2000), d: x.domaine === "pro" ? "pro" : "perso", pin: !!x.epingle, st: "" });
      if (t.name === "proposer_rappel" && x.titre && /^\d{4}-\d{2}-\d{2}$/.test(x.date || "") && /^\d{1,2}:\d{2}$/.test(x.heure || "")) JV.view.push({ r: "p", k: "rappel", t: String(x.titre).slice(0, 200), date: x.date, heure: x.heure.padStart(5, "0"), sp: x.espace === "pro" ? "pro" : "perso", rdv: !!x.rendez_vous, lieu: x.lieu || "", note: x.note || "", bus: x.bus_arret && /^\d{1,2}:\d{2}$/.test(x.bus_depart || "") ? { arret: x.bus_arret, dep: x.bus_depart.padStart(5, "0"), ligne: x.bus_ligne || "" } : null, st: "" });
      if (t.name === "proposer_courses" && Array.isArray(x.articles) && x.articles.length) JV.view.push({ r: "p", k: "courses", t: x.magasin ? String(x.magasin).slice(0, 80) : "", art: x.articles.slice(0, 80).map(a => ({ a: String(a.article || "").slice(0, 80), r: JV_RAYONS.includes(a.rayon) ? a.rayon : "autre" })).filter(a => a.a), st: "" });
      if (t.name === "proposer_lieu" && x.nom && x.adresse) JV.view.push({ r: "p", k: "lieu", t: String(x.nom).slice(0, 80), adresse: String(x.adresse).slice(0, 200), type: JV_TYPES[x.type] ? x.type : "autre", sp: x.espace === "pro" ? "pro" : "perso", alias: String(x.autres_noms || "").slice(0, 200), st: "" });
      if (t.name === "proposer_rappel_lieu" && x.titre && x.lieu) JV.view.push({ r: "p", k: "ici", t: String(x.titre).slice(0, 200), lieu: String(x.lieu).slice(0, 80), sp: x.espace === "pro" ? "pro" : "perso", st: "" });
      if (t.name === "proposer_vtc" && x.destination) JV.view.push({ r: "p", k: "vtc", t: String(x.destination).slice(0, 200), quand: x.quand || "", st: "" });
      if (t.name === "proposer_oubli") {
        const ids = (Array.isArray(x.ids) ? x.ids : []).map(cvFull).filter(Boolean);
        if (ids.length) JV.view.push({ r: "p", k: "oublier", ids, t: ids.map(id => (MEM.items.get(id) || {}).t).filter(Boolean).join(" · "), why: x.raison || "", st: "" });
      }
    }
    // délégué par lui : ce qui reste dans le téléphone s'ajoute sans validation, annulable d'un geste
    // (souvenirs, oublis et lieux habituels attendent toujours son accord : c'est sa mémoire)
    for (let i = v0; i < JV.view.length; i++) { const p = JV.view[i]; if (p.r === "p" && JV_AUTO.has(p.k)) { p.auto = true; try { await cvDecide(i, true); } catch (e) {} } }
    // une dictée simplement rangée : la conversation garde une trace lisible (« noté : … »), pour la suite de l'échange
    if (!txt && notes.length) { aMsg.content = "(noté : " + notes.join(" ; ") + ")"; JV.view.push({ r: "a", t: "Noté : " + notes.join(" · "), usd, note: 1, ch: JV_CHRONO && JV_CHRONO.id }); }
    JV.at = Date.now(); reussi = true;
  } catch (e) {
    const parlait = !!vivant;
    try { jvBN("erreur", "réflexion", (e && e.status ? "erreur " + e.status : "pas de réseau") + (secours && !parlait ? " · repli sur le tri rapide" : "")); if (JV_CHRONO) { JV_CHRONO.ok = false; jvChrono({ fin: jvNow() }); } } catch (e2) {}
    if (vivant && JV.view.includes(vivant)) JV.view.splice(JV.view.indexOf(vivant), 1);   // pas de réponse à moitié
    if (voix) jvVoixDebut();
    JV.msgs.splice(base);   // la question non répondue ne reste pas dans l'historique envoyé
    if (secours && !parlait) {   // rien n'a encore été dit : on rend la main au tri rapide, sans message d'erreur
      if (JV.view.includes(vu)) JV.view.splice(JV.view.indexOf(vu), 1);
      if (acc) acc.stop();
      JV.busy = false; cvStatus(""); cvPaint(); return false;
    }
    const s = e && e.status, m = e && e.j && e.j.error && e.j.error.message || "";
    const why = !s ? "pas de réseau" : s === 401 ? "clé Claude refusée" : s === 429 ? "Claude est saturé, réessaie dans un instant" : s === 529 ? "Claude est surchargé, réessaie dans un instant" : `erreur ${s}${m ? " : " + m.slice(0, 120) : ""}`;
    if (jvCreditVide(m)) { JV.view.push({ r: "e", t: "J'ai bien peur que le crédit Claude soit épuisé. Recharge ton compte dans la console Claude (Plans & Billing), puis réessaie.", retry: text }); jvCreditAlerte(); }
    else JV.view.push({ r: "e", t: `Je n'ai pas pu répondre (${why}).`, retry: text });
    try { if (s && s !== 401) jvBN("erreur", "réflexion", "détail " + s + " : " + m.slice(0, 160)); } catch (e2) {}
    try { if (voix && CFG.jvParle !== false && CFG.vSay !== "0") jvVoixPhrase(!s ? "Pas de réseau : je n'ai pas pu répondre." : "Je n'ai pas pu répondre. Vérifie que rien n'est resté à faire."); } catch (e2) {}   // v151 : jamais muet
  }
  if (acc) acc.stop();
  JV.busy = false; cvStatus(""); await cvSave(); cvPaint();
  return reussi;
}
const JV_AUTO = new Set(["rappel", "courses", "ici", "modif"]);
async function cvDecide(i, ok){
  const p = JV.view[i]; if (!p || p.r !== "p" || p.st) return;
  if (ok && p.k === "retenir") { await memRemember(p.t, p.d, p.pin, "conversation"); JV.notes.push(`retenu : « ${p.t} »`); }
  if (ok && p.k === "oublier") { await memForget(p.ids); JV.notes.push(`oublié : « ${p.t} »`); }
  if (ok && p.k === "rappel") { p.tid = jvAddTask(p).id; if (p.bus) await jvBusWatch(p); JV.notes.push(`${p.auto ? "ajouté automatiquement" : "rappel ajouté"} : « ${p.t} » le ${p.date} à ${p.heure}`); }
  if (ok && p.k === "lieu") {
    const l = await jvAddLieu(p.t, p.adresse, p.type, p.sp, p.alias);
    if (!l) { p.st = ""; await cvSave(); cvPaint(); toast("adresse introuvable : précise-la (rue, ville)"); return; }
    p.label = l.label; JV.notes.push(`lieu habituel ajouté : « ${p.t} » (${l.label})`);
    setTimeout(() => { try { jvSortieRescan(); } catch (e) {} }, 300);   // lot 21 : les rendez-vous qui l'attendaient ont leur heure de départ
  }
  if (ok && p.k === "courses") { const its = jvAddCourses(p); p.tids = its.map(x => x.id); JV.notes.push(`liste de courses créée (${its.length} articles${p.t ? ", " + p.t : ""})`); }
  if (ok && p.k === "ici") {
    const l = jvLieu(p.lieu);
    if (!l) { toast("ce lieu n'est pas encore dans tes lieux habituels"); return; }
    p.tid = jvAddTask({ t: p.t, sp: p.sp, lieuId: l.id, lieu: l.g.nom }).id; JV.notes.push(`rappel de lieu ajouté : « ${p.t} » à ${l.g.nom}`);
  }
  if (ok && p.k === "vtc") { jvVtc(ok, p.t); JV.notes.push(`VTC ouvert (${ok}) vers « ${p.t} »`); }
  if (!ok) JV.notes.push(`refusé (${p.k}) : « ${p.t} »`);
  p.st = ok ? (p.k === "vtc" ? ok : "ok") : "non";
  await cvSave(); cvPaint();
}

/* annuler ce qui s'est ajouté tout seul */
async function cvUndo(i){
  const p = JV.view[i]; if (!p || p.st !== "ok" || !JV_AUTO.has(p.k)) return;
  if (p.k === "modif") return jvModifAnnule(p);
  const ids = p.tids || (p.tid ? [p.tid] : []), sp = p.k === "courses" ? "perso" : p.sp;
  if (ids.length) {
    if (sp === SPACE) { const gone = S.items.filter(x => ids.includes(x.id)); S.items = S.items.filter(x => !ids.includes(x.id)); save(); try { render(); } catch (e) {} gone.forEach(x => { if (x.cat === "rdv") calDel(x); }); }
    else { const st = spaceState(sp); st.items = (st.items || []).filter(x => !ids.includes(x.id)); LS.set(SKEY(sp), st); schedulePushSync(); }
  }
  if (p.bus) { const w = "bus-" + new Date(`${p.date}T${p.bus.dep}:00`).getTime(); LS.set("copilote_bus_watch", (LS.get("copilote_bus_watch", []) || []).filter(x => x.id !== w)); }
  jvGeoSync();
  p.st = "non"; JV.notes.push(`annulé : « ${p.t || p.k} »`);
  await cvSave(); cvPaint();
}

/* ---------- outils : bus Stan, météo, rappels, VTC ---------- */
const BUS_URL = "https://raw.githubusercontent.com/R4c4st/copilote/main/donnees/stan.json";
let BUS = null;
const jvHeure = m => pad(Math.floor(m / 60) % 24) + ":" + pad(m % 60) + (m >= 1440 ? " (après minuit)" : "");
const tMin = s => { const m = /^(\d{1,2})\s*[:h]\s*(\d{2})?/.exec(String(s || "")); return m ? (+m[1]) * 60 + (+(m[2] || 0)) : null; };
async function busData(){
  if (BUS && Date.now() - BUS._lu < 6 * 3600e3) return BUS;
  let c = null; try { c = await kvGet("bus"); } catch (e) {}
  if (!c || Date.now() - (c._at || 0) > 3 * 864e5 || !(ymd(new Date()) in (c.jours || {}))) {
    try { const r = await fetch(BUS_URL + "?h=" + Math.floor(Date.now() / 36e5), { cache: "no-store" }); if (r.ok) { const n = await r.json(); n._at = Date.now(); c = n; try { await kvSet("bus", n); } catch (e) {} } } catch (e) {}
  }
  if (c) { BUS = c; BUS._lu = Date.now(); delete BUS._names; delete BUS._hubs; }
  return BUS;
}
const busKey = s => cvNorm(s).replace(/[^a-z0-9]+/g, " ").trim();
function busNames(D){
  if (!D._names) { const m = new Map(); D.arrets.forEach((a, i) => { const k = busKey(a[0]); if (!m.has(k)) m.set(k, { nom: a[0], ids: [] }); m.get(k).ids.push(i); }); D._names = m; }
  return D._names;
}
function busResolve(D, q){
  const k = busKey(q); if (!k) return [];
  const names = busNames(D); if (names.has(k)) return [names.get(k)];
  const words = k.split(" ").filter(w => w.length > 1);
  let hits = [...names.entries()].filter(([n]) => words.every(w => n.split(" ").some(x => x.startsWith(w)))).map(e => e[1]);
  if (!hits.length) hits = [...names.entries()].filter(([n]) => words.some(w => w.length > 3 && n.split(" ").some(x => x.startsWith(w)))).map(e => e[1]);
  return hits;
}
function busHubs(D){
  if (!D._hubs) {
    const n = new Map();
    for (const c of D.courses) for (const s of D.parcours[c[2]]) { const k = D.arrets[s][0]; n.set(k, (n.get(k) || 0) + 1); }
    D._hubs = [...n.entries()].sort((a, b) => b[1] - a[1]).slice(0, 10).map(e => e[0]);
  }
  return D._hubs;
}
/* trajets directs et avec une correspondance (même nom d'arrêt, 2 à 40 min d'attente) */
function busIndex(D, day){
  if (D._ix && D._ix.day === day) return D._ix;
  if (!D._keys) D._keys = D.arrets.map(a => busKey(a[0]));
  const svc = new Set(D.jours[day] || []), byStop = new Map();
  D.courses.forEach(c => {
    if (!svc.has(c[1])) return;
    const p = D.parcours[c[2]], times = new Array(p.length); let t = c[4];
    for (let i = 0; i < p.length; i++) { if (i > 0) t += c[4 + i]; times[i] = t; }
    const r = { c, p, times };
    p.forEach((s, i) => { const k = D._keys[s]; let l = byStop.get(k); if (!l) byStop.set(k, l = []); l.push([r, i]); });
  });
  return (D._ix = { day, byStop });
}
function busJourneys(D, aK, bK, day, from, to){
  const ix = busIndex(D, day), K = D._keys, out = [];
  const isB = typeof bK === "string" ? k => k === bK : k => bK.has(k);   // un arrêt, ou plusieurs (ex. tout le centre-ville)
  for (const [r, i] of ix.byStop.get(aK) || []) {
    if (r.times[i] < from || r.times[i] > to) continue;
    for (let j = i + 1; j < r.p.length; j++) {
      const kj = K[r.p[j]];
      if (isB(kj)) { out.push({ dep: r.times[i], arr: r.times[j], legs: [[r, i, j]] }); break; }
      if (kj === aK) continue;
      for (const [r2, i2] of ix.byStop.get(kj) || []) {
        if (r2.c[0] === r.c[0]) continue;
        const w = r2.times[i2] - r.times[j]; if (w < 2 || w > 40) continue;
        for (let j2 = i2 + 1; j2 < r2.p.length; j2++) if (isB(K[r2.p[j2]])) { out.push({ dep: r.times[i], arr: r2.times[j2], legs: [[r, i, j], [r2, i2, j2]] }); break; }
      }
    }
  }
  // on garde les trajets qu'aucun autre ne bat (partir plus tard ET arriver plus tôt), direct de préférence
  out.sort((x, y) => x.arr - y.arr || y.dep - x.dep || x.legs.length - y.legs.length);
  const best = [];
  for (const o of out) if (!best.some(b => b.dep >= o.dep && b.arr <= o.arr && b.legs.length <= o.legs.length)) best.push(o);
  return best.sort((x, y) => x.dep - y.dep || x.arr - y.arr);
}
async function toolBus(x){
  const D = await busData(); if (!D) return { erreur: "horaires indisponibles (pas de réseau ?)" };
  const day = /^\d{4}-\d{2}-\d{2}$/.test(x.date || "") ? x.date : ymd(new Date());
  if (!(day in D.jours)) return { erreur: `pas d'horaires chargés pour le ${day}` };
  const A = busResolve(D, x.depart), B = busResolve(D, x.arrivee);
  if (A.length !== 1 || B.length !== 1) return { erreur: "arrêt à préciser", arrets_depart_possibles: A.slice(0, 10).map(n => n.nom), arrets_arrivee_possibles: B.slice(0, 10).map(n => n.nom), grands_arrets: busHubs(D), conseil: "rappelle l'outil avec le nom exact d'un arrêt" };
  const aK = busKey(A[0].nom), bK = busKey(B[0].nom), n = new Date(), av = tMin(x.arriver_avant), ap = tMin(x.partir_apres);
  let from, to;
  if (av != null) { from = av - 150; to = av; } else { from = ap != null ? ap : (day === ymd(n) ? n.getHours() * 60 + n.getMinutes() : 300); to = from + 240; }
  const all = busJourneys(D, aK, bK, day, from, to);
  let pick;
  if (av != null) { pick = all.filter(o => o.arr <= av).slice(-3); const nx = all.filter(o => o.arr > av).sort((p, q) => p.arr - q.arr)[0]; if (nx) pick.push(Object.assign({ tard: true }, nx)); }
  else pick = all.slice(0, 4);
  const late = busJourneys(D, aK, bK, day, Math.max(from, 17 * 60), 30 * 60), last = late[late.length - 1];
  const nuit = "les services de nuit à la demande de Stan ne sont pas dans ces données : à vérifier sur l'appli Stan";
  if (!pick.length && !last) return { erreur: `aucun bus de « ${A[0].nom} » à « ${B[0].nom} » à ces heures-là, ni direct ni avec une correspondance`, remarque: nuit, grands_arrets: busHubs(D) };
  const f = o => Object.assign({ depart: jvHeure(o.dep), arrivee: jvHeure(o.arr), correspondances: o.legs.length - 1,
    trajet: o.legs.map(([r, i, j]) => `ligne ${D.lignes[r.c[0]][0]} (direction ${D.directions[r.c[3]]}) : ${jvHeure(r.times[i])} ${D.arrets[r.p[i]][0]} → ${jvHeure(r.times[j])} ${D.arrets[r.p[j]][0]}`).join(" ; puis ") },
    o.tard ? { attention: "arrive après l'heure voulue" } : {});
  return Object.assign({ date: day, trajets: pick.map(f), dernier_du_jour: last ? f(last) : null, source: `horaires théoriques Stan (données du ${D.maj || "?"})` }, pick.length ? {} : { remarque: "aucun bus à partir de l'heure demandée ; " + nuit });
}
/* ---------- lot 13 : ce qui t'arrive (messages, mails, agenda, tâches), lu à la demande ---------- */
/* historique des messages reçus : 3 jours, dans le téléphone seulement */
function jvHisto(list){
  const H = LS.get("copilote_histo", []) || [], seen = new Set(H.map(h => h.k)), lim = Date.now() - 72 * 3600e3;
  for (const e of list || []) {
    if (!e || !["sms", "whatsapp", "notif", "chat", "appel"].includes(e.kind)) continue;
    const at = Date.parse(e.at) || Date.now(), k = [e.kind, e.who, e.num, String(e.body || "").slice(0, 80), Math.round(at / 60000)].join("|");
    if (seen.has(k)) continue; seen.add(k);
    H.push({ k, kind: e.kind, who: e.who || "", num: e.num || "", app: e.app || "", body: String(e.body || "").slice(0, 600), at });
    if (["sms", "whatsapp", "appel"].includes(e.kind)) { try { jvFreqNote(e.who); } catch (er) {} }
  }
  LS.set("copilote_histo", H.filter(h => h.at > lim).sort((a, b) => a.at - b.at).slice(-300));
}
const jvQuandMsg = at => { const d = new Date(at), t = ymd(new Date()), j = ymd(d), h = pad(d.getHours()) + ":" + pad(d.getMinutes()); return j === t ? h : j === ymd(addDays(-1)) ? "hier " + h : d.toLocaleDateString("fr-FR", { weekday: "short", day: "numeric" }) + " " + h; };
async function toolMessages(x){
  const h = Math.min(72, Math.max(1, +x.heures || 24)), lim = Date.now() - h * 3600e3, de = busKey(x.de || ""), ty = x.type || "tout";
  const L = (LS.get("copilote_histo", []) || []).slice();
  for (const e of LS.get("tempo_iq", []) || []) L.push({ kind: e.kind, who: e.who || "", num: e.num || "", app: e.app || "", body: String(e.body || "").slice(0, 600), at: Date.parse(e.at) || Date.now() });
  const vu = new Set(), out = []; let nColis = 0, nIgn = 0;
  L.sort((a, b) => b.at - a.at).forEach(m => {
    if (m.at < lim) return;
    const kind = m.kind === "chat" || m.kind === "notif" ? "autre" : m.kind;
    if (ty !== "tout" && ty !== kind) return;
    if (de && !busKey([m.who, m.app, m.num].join(" ")).includes(de)) return;
    const k = [m.kind, m.who, m.body].join("|"); if (vu.has(k)) return; vu.add(k);
    if ((m.kind === "notif" && PARCEL_APP_RX.test(m.app || "")) || (m.kind === "sms" && isParcel([m.who, m.body].join(" ")))) { nColis++; return; }   // lot 25 : les colis ont leur boîte
    if (jvRegleIgnore(m)) { nIgn++; return; }
    const lab = m.kind === "sms" ? "SMS" : m.kind === "whatsapp" ? "WhatsApp" : m.kind === "appel" ? "Appel manqué" : (m.app || "Notification");
    out.push(`${jvQuandMsg(m.at)} · ${lab} · ${m.who || m.num || "?"}${m.body && m.kind !== "appel" ? " : " + m.body.slice(0, 300) : ""}`);
  });
  const co = (() => { try { return colisOpen().slice(0, 6).map(c => [colisName(c), c.place, c.code ? "code " + c.code : "", c.until ? "jusqu'au " + c.until : ""].filter(Boolean).join(" · ")); } catch (e) { return []; } })();
  return { periode: `${h} dernières heures`, messages: out.slice(0, 40), colis_a_retirer: co.length ? co : undefined,
    remarque: [out.length ? "" : "aucun message à signaler sur cette période", nColis ? `${nColis} notification${nColis > 1 ? "s" : ""} de colis non listée${nColis > 1 ? "s" : ""} : seuls comptent les colis à retirer (colis_a_retirer), ne cite pas les autres étapes` : "", nIgn ? `${nIgn} message${nIgn > 1 ? "s" : ""} écarté${nIgn > 1 ? "s" : ""} selon ses règles de tri` : ""].filter(Boolean).join(" ; ") || undefined };
}
async function jvGmail(path){
  if (!gMailOk()) return { erreur: "Gmail n'est pas autorisé : réglages > Colis > autoriser Gmail" };
  const t = await gToken(); if (!t) return { erreur: "Google injoignable" };
  const r = await fetch("https://gmail.googleapis.com/gmail/v1/users/me/" + path, { headers: { Authorization: "Bearer " + t } });
  if (!r.ok) return { erreur: "Gmail refuse (" + r.status + ")" };
  return r.json();
}
const jvHd = (m, k) => (((m.payload && m.payload.headers) || []).find(h => h.name.toLowerCase() === k) || {}).value || "";
async function toolMails(x){
  const q = String(x.recherche || "").trim() || "newer_than:2d", max = Math.min(10, Math.max(1, +x.max || 8));
  const l = await jvGmail("messages?maxResults=" + max + "&q=" + encodeURIComponent(q + " -in:spam -in:trash")); if (l.erreur) return l;
  const out = [];
  for (const { id } of l.messages || []) {
    const m = await jvGmail(`messages/${id}?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Date`); if (m.erreur) continue;
    out.push({ id, de: jvHd(m, "from").replace(/<[^>]*>/, "").replace(/"/g, "").trim(), objet: jvHd(m, "subject"), date: jvQuandMsg(+m.internalDate || Date.now()), non_lu: (m.labelIds || []).includes("UNREAD"), extrait: String(m.snippet || "").slice(0, 240) });
  }
  return { recherche: q, mails: out, remarque: out.length ? undefined : "aucun mail trouvé" };
}
async function toolLireMail(x){
  const id = String(x.id || ""); if (!/^[0-9a-f]{8,32}$/i.test(id)) return { erreur: "identifiant de mail inconnu" };
  const m = await jvGmail(`messages/${id}?format=full`); if (m.erreur) return m;
  return { de: jvHd(m, "from"), objet: jvHd(m, "subject"), date: jvQuandMsg(+m.internalDate || Date.now()), texte: String(gmText(m.payload) || m.snippet || "").slice(0, 5000) };
}
async function toolAgenda(x){
  if (!gOn()) return { erreur: "Google Agenda n'est pas connecté" };
  const du = /^\d{4}-\d{2}-\d{2}$/.test(x.du || "") ? x.du : ymd(new Date());
  let au = /^\d{4}-\d{2}-\d{2}$/.test(x.au || "") ? x.au : jvAjoute(du, 7); if (jvEcart(du, au) > 31) au = jvAjoute(du, 31); if (au < du) au = du;
  const t = await gToken(); if (!t) return { erreur: "Google injoignable" };
  const u = "https://www.googleapis.com/calendar/v3/calendars/primary/events?singleEvents=true&orderBy=startTime&maxResults=100&timeMin=" + encodeURIComponent(new Date(du + "T00:00:00").toISOString()) + "&timeMax=" + encodeURIComponent(new Date(au + "T23:59:59").toISOString());
  const r = await fetch(u, { headers: { Authorization: "Bearer " + t } }); if (!r.ok) return { erreur: "Google Agenda refuse (" + r.status + ")" };
  const ev = ((await r.json()).items || []).filter(e => e.status !== "cancelled").map(e => {
    const s = e.start || {}, d = s.date || String(s.dateTime || "").slice(0, 10), h = s.dateTime ? new Date(s.dateTime) : null;
    return `${jvJourTxt(d)}${h ? " " + pad(h.getHours()) + ":" + pad(h.getMinutes()) : " (journée)"} · ${e.summary || "(sans titre)"}${e.location ? " (" + e.location + ")" : ""}`;
  });
  return { du, au, evenements: ev, remarque: ev.length ? undefined : "rien dans l'agenda sur cette période" };
}
async function toolTaches(x){
  const q = busKey(x.recherche || ""), du = /^\d{4}-\d{2}-\d{2}$/.test(x.du || "") ? x.du : "", au = /^\d{4}-\d{2}-\d{2}$/.test(x.au || "") ? x.au : "";
  const sps = x.espace === "pro" ? ["pro"] : x.espace === "perso" ? ["perso"] : ["perso", "pro"], out = [];
  for (const sp of sps) for (const i of spaceState(sp).items || []) {
    if (!x.faites && i.done) continue;
    if (q && !busKey([i.title, i.note, i.ch].join(" ")).includes(q)) continue;
    if ((du || au) && (!i.due || (du && i.due < du) || (au && i.due > au))) continue;
    out.push({ i, sp });
  }
  out.sort((a, b) => (a.i.due || "9999").localeCompare(b.i.due || "9999") || (a.i.time || "").localeCompare(b.i.time || "") || (b.i.created || 0) - (a.i.created || 0));
  return { nombre: out.length, taches: out.slice(0, 40).map(({ i, sp }) => `id=${i.id} · ${i.due ? jvJourTxt(i.due) + (i.time ? " " + i.time : "") : "sans date"} · ${sp} · ${i.title}${i.ch ? " [" + i.ch + "]" : ""}${i.done ? " (fait)" : ""}`) };
}
/* ---------- correctif du 25/11 : corriger plutôt qu'ajouter ----------
   « Je me suis trompé, c'est jeudi 10 » : l'élément existant est déplacé (agenda compris), jamais recréé.
   Le rappel du bus lié est retiré (Nestor en propose un nouveau). Tout s'annule d'un geste. */
const jvHmMin = t => +String(t).slice(0, 2) * 60 + +String(t).slice(3, 5);
function jvTrouveTache(x){
  const tous = [];
  for (const sp of ["perso", "pro"]) for (const i of spaceState(sp).items || []) if (!i.done) tous.push({ i, sp });
  if (x.id) { const t = tous.find(o => o.i.id === String(x.id)); return t ? [t] : []; }
  const mots = busKey(x.recherche || "").split(" ").filter(w => w.length > 2);
  if (!mots.length) return [];
  let L = tous.filter(({ i }) => { const k = busKey([i.title, i.note, i.ch, i.place].join(" ")); return mots.every(w => k.includes(w)); });
  if (/^\d{4}-\d{2}-\d{2}$/.test(x.date_actuelle || "")) L = L.filter(o => o.i.due === x.date_actuelle);
  return L;
}
/* le rappel « Pars pour le bus… » posé pour ce rendez-vous : même jour, dans les 3 heures avant */
const jvBusLie = (sp, it) => !it.due || !it.time ? [] : (spaceState(sp).items || []).filter(b => b.id !== it.id && !b.done && b.due === it.due && /^pars pour le bus/i.test(b.title || "") && b.time && b.time <= it.time && jvHmMin(it.time) - jvHmMin(b.time) <= 180);
function jvBusOublie(b){
  const m = /bus de (\d{1,2})h(\d{2})/i.exec(b.title || ""); if (!m || !b.due) return;
  const id = "bus-" + new Date(`${b.due}T${m[1].padStart(2, "0")}:${m[2]}:00`).getTime();
  LS.set("copilote_bus_watch", (LS.get("copilote_bus_watch", []) || []).filter(w => w.id !== id));
}
const jvQuandT = i => i.due ? jvJourTxt(i.due) + (i.time ? " à " + i.time.replace(":", "h") : "") : "sans date";
async function toolModifierTache(x){
  const act = x.action;
  if (act === "fusionner") return jvFusionTool(x);   // lot 73
  if (!["deplacer", "supprimer", "renommer", "rattacher", "noter"].includes(act)) return { erreur: "action : deplacer, supprimer, renommer, rattacher, noter ou fusionner" };
  const L = jvTrouveTache(x);
  if (!L.length) return { erreur: "introuvable", conseil: "cherche-la avec l'outil taches (il donne l'id)" };
  if (L.length > 1) return { plusieurs: L.slice(0, 8).map(({ i, sp }) => `id=${i.id} · ${jvQuandT(i)} · ${sp} · ${i.title}`), conseil: "rappelle modifier_tache avec l'id du bon élément" };
  const { i: it, sp } = L[0];
  const nd = /^\d{4}-\d{2}-\d{2}$/.test(x.nouvelle_date || "") ? x.nouvelle_date : "", nh = /^\d{1,2}:\d{2}$/.test(x.nouvelle_heure || "") ? x.nouvelle_heure.padStart(5, "0") : "";
  if (act === "deplacer" && !nd && !nh) return { erreur: "il manque nouvelle_date (AAAA-MM-JJ) ou nouvelle_heure (HH:MM)" };
  if (act === "renommer" && !String(x.nouveau_titre || "").trim()) return { erreur: "il manque nouveau_titre" };
  if (act === "rattacher" && x.chantier == null) return { erreur: "il manque chantier" };
  if (act === "noter" && !String(x.note || "").trim()) return { erreur: "il manque note" };
  const avant = JSON.parse(JSON.stringify(it)), bus = ["renommer", "rattacher", "noter"].includes(act) ? [] : jvBusLie(sp, it), retires = [];
  let st = spaceState(sp);
  if (act === "supprimer") { st.items = st.items.filter(o => o.id !== it.id); retires.push(avant); try { await calDel(it); } catch (e) {} }
  else {
    const o = st.items.find(o => o.id === it.id);
    if (act === "deplacer") { if (nd) o.due = nd; if (nh) o.time = nh; o.notified = false; }
    else if (act === "rattacher") { const c = String(x.chantier || "").trim().slice(0, 80); if (c) o.ch = c; else delete o.ch; }
    else if (act === "noter") { const n = String(x.note).trim(); o.note = [String(o.note || "").trim(), n].filter(Boolean).join(" · ").slice(0, 900); }
    else o.title = String(x.nouveau_titre).trim().slice(0, 140);
  }
  for (const b of bus) { st.items = st.items.filter(o => o.id !== b.id); retires.push(JSON.parse(JSON.stringify(b))); jvBusOublie(b); try { await calDel(b); } catch (e) {} }
  putSpace(sp, st);
  if (act !== "supprimer") { st = spaceState(sp); const o = st.items.find(o => o.id === it.id); if (o) { try { await calSync(o); } catch (e) {} putSpace(sp, st); } }
  try { render(); } catch (e) {}
  schedulePushSync(); if (bus.length) jvGeoSync();
  const apres = (spaceState(sp).items || []).find(o => o.id === it.id);
  const t = act === "supprimer" ? `${avant.title} (${jvQuandT(avant)})` : act === "deplacer" ? `${avant.title} : ${jvQuandT(avant)} → ${jvQuandT(apres)}` : act === "rattacher" ? `${avant.title} → chantier « ${apres.ch || "aucun"} »` : act === "noter" ? `${avant.title} : note complétée` : `${avant.title} → ${apres.title}`;
  JV.view.push({ r: "p", k: "modif", act, st: "ok", auto: true, sp, tid: it.id, t, avant, retires, bus: bus.map(b => b.title) });
  JV.notes.push(`${act === "supprimer" ? "supprimé" : act === "deplacer" ? "déplacé" : act === "rattacher" ? "rattaché" : act === "noter" ? "complété" : "renommé"} : « ${t} »`);
  return { fait: (act === "supprimer" ? "supprimé : " : act === "deplacer" ? "déplacé : " : act === "rattacher" ? "rattaché : " : act === "noter" ? "complété : " : "renommé : ") + t + (act !== "supprimer" && apres && apres.cat === "rdv" ? " (agenda mis à jour)" : ""),
    ...(bus.length ? { rappel_bus_retire: bus.map(b => b.title).join(", "), conseil: act === "deplacer" ? "propose le bus pour la nouvelle date (horaires_bus puis proposer_rappel)" : "" } : {}) };
}
/* annuler une correction : tout revient comme avant */
async function jvModifAnnule(p){
  const st = spaceState(p.sp);
  if (p.act !== "supprimer") { const o = st.items.find(o => o.id === p.tid); if (o) { Object.keys(o).forEach(k => delete o[k]); Object.assign(o, p.avant); } }
  for (const r of p.retires || []) if (!st.items.some(o => o.id === r.id)) st.items.unshift(r);
  putSpace(p.sp, st);
  for (const id of [p.tid, ...(p.retires || []).map(r => r.id)]) { const o = (spaceState(p.sp).items || []).find(o => o.id === id); if (o) { try { await calSync(o); } catch (e) {} } }
  putSpace(p.sp, spaceState(p.sp));
  try { render(); } catch (e) {}
  schedulePushSync();
  p.st = "non"; JV.notes.push(`correction annulée : « ${p.t} »`);
  await cvSave(); cvPaint();
}
const METEO_CODE = c => c === 0 ? "ciel clair" : c <= 3 ? "nuageux" : c <= 48 ? "brouillard" : c <= 57 ? "bruine" : c <= 67 ? "pluie" : c <= 77 ? "neige" : c <= 82 ? "averses" : c <= 86 ? "averses de neige" : "orage";
/* un nom de lieu → coordonnées (Open-Meteo), gardées sur le téléphone ; null s'il est inconnu */
async function jvGeo(lieu){
  const geo = LS.get("copilote_geo", {}); let p = geo[busKey(lieu)];
  if (p) return p;
  const r = await fetch("https://geocoding-api.open-meteo.com/v1/search?count=5&language=fr&name=" + encodeURIComponent(lieu));
  const j = await r.json(); const h = (j.results || []).find(z => z.country_code === "FR") || (j.results || [])[0];
  if (!h) return null;
  p = { lat: h.latitude, lon: h.longitude, nom: h.name }; geo[busKey(lieu)] = p; LS.set("copilote_geo", geo);
  return p;
}
async function toolMeteo(x){
  const lieu = String(x.lieu || jvVille()).trim(), day = /^\d{4}-\d{2}-\d{2}$/.test(x.date || "") ? x.date : ymd(new Date());
  const home = lieu ? null : jvMaisonLieu();
  if (!lieu && !home) return { erreur: "ville inconnue : demande-lui sa ville (elle se règle dans réglages › Moi)" };
  const p = home ? { lat: home.g.lat, lon: home.g.lon, nom: "chez lui" } : await jvGeo(lieu);
  if (!p) return { erreur: "lieu inconnu" };
  const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m&timezone=Europe%2FParis&start_date=${day}&end_date=${day}`);
  const j = await r.json(), H = j.hourly; if (!H || !H.time) return { erreur: "météo indisponible" };
  const h0 = tMin(x.heure), lo = h0 != null ? Math.max(0, Math.floor(h0 / 60) - 2) : 7, hi = h0 != null ? Math.min(23, Math.floor(h0 / 60) + 5) : 23;
  const heures = [];
  H.time.forEach((t, i) => { const h = +t.slice(11, 13); if (h >= lo && h <= hi) heures.push(`${h}h : ${Math.round(H.temperature_2m[i])}°C, ${METEO_CODE(H.weather_code[i])}, pluie ${H.precipitation_probability[i] ?? "?"} % (${H.precipitation[i]} mm), vent ${Math.round(H.wind_speed_10m[i])} km/h`); });
  return { lieu: p.nom, date: day, heures, source: "Open-Meteo" };
}
const JV_LOCAL = { horaires_bus: toolBus, meteo: toolMeteo, trajet_voiture: toolVoiture, derniers_messages: toolMessages, mails: toolMails, lire_mail: toolLireMail, agenda: toolAgenda, taches: toolTaches, modifier_tache: toolModifierTache };
const JV_ATTENTE = { horaires_bus: "je regarde les bus…", meteo: "je regarde la météo…", trajet_voiture: "je calcule le trajet…", derniers_messages: "je regarde tes messages…", mails: "je regarde tes mails…", lire_mail: "je lis le mail…", agenda: "je regarde ton agenda…", taches: "je regarde tes tâches…" , modifier_tache: "je corrige…"};


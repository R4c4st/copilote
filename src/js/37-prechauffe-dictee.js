/* ======================================================================
   lot vitesse · la mémoire des consignes se réveille pendant qu'il parle
   Les consignes + outils restent 1 h chez Claude (cache), mais froides au premier appel après une longue pause : la réflexion coûte alors
   ~3 s de plus. Dès le début d'une dictée, une mini-requête (1 jeton) relit exactement le même préfixe que le vrai appel : outils puis consignes.
   Par défaut : le majordome (Sonnet). Seulement si le dernier contact de cet agent avec le cache date de plus de 50 min (1 h de validité),
   une seule à la fois. Coût : poste « préchauffe » du rapport. Réglage : CFG.jvPreDict = false pour la couper.
   ====================================================================== */
const JV_PD_LS = "copilote_chauffe_ag", JV_PD_PAUSE = 50 * 60000;
var JV_PD_ENCOURS = false, JV_PD_DER = null;
const jvPdTouche = k => (LS.get(JV_PD_LS, null) || {})[k] || 0;
function jvPdNote(k, t){ try { const m = LS.get(JV_PD_LS, null) || {}; m[k] = t; LS.set(JV_PD_LS, m); } catch (e) {} }
/* le préfixe du vrai appel, octet pour octet : mêmes outils (jvOutilsRoute de l'agent), mêmes consignes (jvSys), mêmes réglages */
function jvPdCorps(k){
  const R0 = JV_ROUTE;
  try {
    JV_ROUTE = k === "majordome" ? null : jvAgent(k, "chauffe");
    const R = jvRouteAutre(), niv = R ? JV_CACHE_R : JV_CACHE;
    if (niv < 1) return null;
    const body = { model: R ? R.model : CV_MODEL, max_tokens: 1, system: [{ type: "text", text: jvSys(), cache_control: { type: "ephemeral", ttl: "1h" } }], tools: jvOutilsRoute(), messages: [{ role: "user", content: "." }], output_config: { effort: "low" } };
    return body;
  } finally { JV_ROUTE = R0; }
}
async function jvPdEnvoie(k, pd){
  const body = jvPdCorps(k); if (!body) return null;
  const t0 = Date.now(), av = jvPdTouche(k); jvPdNote(k, t0);
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST",
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" }, body: JSON.stringify(body) });
    const j = await r.json().catch(() => ({})), u = j.usage || {};
    const L = LS.get("copilote_chauffe", null) || [];
    L.push({ at: t0, ok: r.ok ? 1 : 0, st: r.status, ms: Date.now() - t0, cw: u.cache_creation_input_tokens || 0, cr: u.cache_read_input_tokens || 0, ag: k, pd: pd ? 1 : 0 });
    LS.set("copilote_chauffe", L.filter(x => Date.now() - x.at < 35 * 864e5).slice(-300));
    if (r.ok) { try { cvCount(u, "préchauffe", body.model === JV_HAIKU ? CV_PRIX_HAIKU : undefined); } catch (e) {} }
    else { jvPdNote(k, av); jvBN("erreur", "préchauffe", (body.model === JV_HAIKU ? "Haiku " : "Sonnet ") + r.status, { ag: "aiguilleur" }); }
    return r.ok;
  } catch (e) { jvPdNote(k, av); return false; }
}
/* début de dictée : le majordome (Sonnet) se prépare */
async function jvChauffeDictee(){
  try {
    if (CFG.jvPreDict === false || !CFG.key || navigator.onLine === false || JV_PD_ENCOURS || JV.busy || jvFcOn()) return false;
    if (Date.now() - jvPdTouche("majordome") < JV_PD_PAUSE || cvMonth().usd >= cvCap()) return false;
    JV_PD_ENCOURS = true; JV_PD_DER = { k: "majordome", at: Date.now() };
    return await jvPdEnvoie("majordome", true);
  } catch (e) { return false; } finally { JV_PD_ENCOURS = false; }
}
/* un vrai appel touche aussi le cache : on s'en souvient, et le chrono note si une préchauffe de dictée venait de partir */
{ const f = jvCacheNote; jvCacheNote = function(u, step){
    f.apply(this, arguments);
    try {
      const k = (JV_CHRONO && JV_CHRONO.ag) || "majordome";
      if (u && ((u.cache_read_input_tokens || 0) + (u.cache_creation_input_tokens || 0)) > 0) jvPdNote(k, Date.now());
      if (step === 0 && JV_CHRONO) JV_CHRONO.pw = JV_PD_DER && JV_PD_DER.k === k && Date.now() - JV_PD_DER.at < 120000 ? 1 : 0;
    } catch (e) {}
  }; }

/* le rapport : préchauffes pendant la dictée, chaud au 1er appel avec / sans préchauffe, réponses sans voix */
{ const f = jvRapportTech; jvRapportTech = async function(jours){
  const t = await f.apply(this, arguments);
  try {
    const dep = Date.now() - (jours || 7) * 864e5, C = (LS.get(JV_CHR_LS, null) || []).filter(e => (e.at || e.id) >= dep), P = (LS.get("copilote_chauffe", null) || []).filter(x => x.at >= dep && x.pd);
    const L = [`- préchauffes pendant la dictée : ${P.length}${P.length ? ` (réussies ${P.filter(x => x.ok).length}, déjà chaudes ${P.filter(x => x.cr > 0).length}, durée médiane ${jvS(jvQuant(P.map(x => x.ms / 1000), .5))} s)` : ""}`];
    const F = C.filter(e => e.c1 != null && (e.ag || "majordome") === "majordome"), av = F.filter(e => e.pw === 1), sans = F.filter(e => e.pw !== 1);
    if (F.length) L.push(`  majordome chaud au 1er appel : avec préchauffe de dictée ${av.filter(e => e.c1 === 1).length}/${av.length} · sans ${sans.filter(e => e.c1 === 1).length}/${sans.length}`);
    const V = C.filter(e => e.voix != null), M = C.filter(e => e.mu === 1);
    L.push(`- voix : ${V.length} réponse${V.length > 1 ? "s" : ""} mesurée${V.length > 1 ? "s" : ""} · ${M.length} sans voix (téléphone en discret ou silencieux, ou voix coupée) · sur ${C.length}`);
    return t.replace("\n\n3. BOÎTE NOIRE", "\n" + L.join("\n") + "\n\n3. BOÎTE NOIRE");
  } catch (e) { return t; }
}; }

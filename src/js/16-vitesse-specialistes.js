/* ======================================================================
   lot 37 · la vitesse des spécialistes
   1. Les trois spécialistes Haiku partagent la même boîte à outils : une seule mémoire des consignes (cache) pour les trois.
      À l'ouverture du micro, une mini-requête la réveille (au plus une fois toutes les 50 min) : pendant qu'il parle, Haiku se prépare.
   2. Le chrono note la mémoire des consignes à chaque réponse (lue, écrite, chaude ou froide au premier appel).
   3. Le mode diagnostic (Coulisses, coupé par défaut) écrit en petit, sous chaque réponse, qui a répondu et en combien de temps.
   ====================================================================== */
var JV_CHAUD_H = 0, JV_DIAG_M = null;
const JV_OUTILS_HAIKU = [...new Set(["secretaire", "documentaliste", "intendant"].flatMap(k => JV_AGENTS[k].outils))];
["secretaire", "documentaliste", "intendant"].forEach(k => { JV_AGENTS[k].outils = JV_OUTILS_HAIKU; });
async function jvChauffeHaiku(){
  try {
    if (CFG.jvAiguille === false || !CFG.key || navigator.onLine === false || JV_CACHE_R < 1 || JV.busy || jvFcOn()) return false;
    if (Date.now() - JV_CHAUD_H < 50 * 60000 || cvMonth().usd >= cvCap()) return false;
    JV_CHAUD_H = Date.now();
    const S = new Set(JV_OUTILS_HAIKU), tools = jvOutils().filter(t => S.has(t.name));   // exactement le préfixe d'un spécialiste : outils, puis consignes
    const body = { model: JV_HAIKU, max_tokens: 1, output_config: { effort: "low" }, system: [{ type: "text", text: jvSys(), cache_control: { type: "ephemeral", ttl: "1h" } }], tools, messages: [{ role: "user", content: "." }] };   // lot 53 : même effort que les vraies réponses, la mémoire reste valable
    const t0 = Date.now();
    const r = await fetch("https://api.anthropic.com/v1/messages", { method: "POST",
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" }, body: JSON.stringify(body) });
    const j = await r.json().catch(() => ({})), u = j.usage || {};
    const L = LS.get("copilote_chauffe", null) || [];
    L.push({ at: t0, ok: r.ok ? 1 : 0, st: r.status, ms: Date.now() - t0, cw: u.cache_creation_input_tokens || 0, cr: u.cache_read_input_tokens || 0 });
    LS.set("copilote_chauffe", L.filter(x => Date.now() - x.at < 35 * 864e5).slice(-300));
    if (r.ok) { try { cvCount(u, "préchauffe", CV_PRIX_HAIKU); } catch (e) {} }
    else jvBN("erreur", "préchauffe", "Haiku " + r.status, { ag: "aiguilleur" });
    return r.ok;
  } catch (e) { return false; }
}
/* la mémoire des consignes, réponse par réponse */
function jvCacheNote(u, step){
  if (!JV_CHRONO || !u) return;
  const c = JV_CHRONO;
  c.cr = (c.cr || 0) + (u.cache_read_input_tokens || 0); c.cw = (c.cw || 0) + (u.cache_creation_input_tokens || 0); c.ci = (c.ci || 0) + (u.input_tokens || 0);
  if (step === 0) c.c1 = (u.cache_read_input_tokens || 0) > 0 ? 1 : 0;
  c.cn = jvRouteAutre() ? JV_CACHE_R : JV_CACHE;
}
/* le mode diagnostic */
const jvAgNom = e => e && e.ag ? ((JV_AGENTS[e.ag] || {}).nom || e.ag) : "avant le lot 34";
function jvDiagLib(e){
  if (!e) return "";
  const t = e.pe != null ? e.pe : e.total;
  return `${jvAgNom(e)} · ${e.mo || "?"}${t != null ? " · perçu " + jvS(t) + " s" : ""}${e.c1 === 1 ? " · cache chaud" : e.c1 === 0 ? " · cache froid" : ""}`;
}
function jvDiagTxt(id){
  if (!JV_DIAG_M) { JV_DIAG_M = new Map(); (LS.get(JV_CHR_LS, null) || []).forEach(e => JV_DIAG_M.set(e.id, jvDiagLib(e))); }
  return JV_DIAG_M.get(id) || "";
}
function jvDiagMaj(e){
  if (!JV_DIAG_M) jvDiagTxt(0);
  const lib = jvDiagLib(e); JV_DIAG_M.set(e.id, lib);
  if (!CFG.jvDiag) return;
  try {
    if (JV_BULLE && $("jvHaloBas") && /^rond/.test(e.src || "")) {
      let d = $("jvBulleDiag");
      if (!d) { d = document.createElement("p"); d.id = "jvBulleDiag"; d.style.cssText = "font-size:11px;color:var(--mut);text-align:center;margin:0 0 6px;opacity:.85"; $("jvHaloBas").prepend(d); }
      d.textContent = lib;
      const fl = $("jvDiagFlot"); if (fl) fl.style.opacity = "0";
    } else if (/^rond/.test(e.src || "")) {   // une note rangée sans un mot : pas de bulle, une étiquette discrète qui s'efface
      let d = $("jvDiagFlot");
      if (!d) { d = document.createElement("div"); d.id = "jvDiagFlot"; d.style.cssText = "position:fixed;left:50%;bottom:110px;transform:translateX(-50%);font-size:11px;padding:4px 10px;border-radius:10px;background:rgba(0,0,0,.55);color:#fff;z-index:9999;pointer-events:none;transition:opacity .4s;white-space:nowrap"; document.body.appendChild(d); }
      d.textContent = lib; d.style.opacity = "1"; clearTimeout(d._t); d._t = setTimeout(() => { d.style.opacity = "0"; }, 6000);
    }
  } catch (er) {}
  try { if (cvVisible()) cvPaint(); } catch (er) {}
}
$("couDiagChk").onchange = () => { CFG.jvDiag = $("couDiagChk").checked; saveCfg(); try { cvPaint(); } catch (e) {} };
{ const f = jvCoulissesPeins; jvCoulissesPeins = function(){ const r = f.apply(this, arguments); try { $("couDiagChk").checked = CFG.jvDiag === true; } catch (e) {} return r; }; }
/* le rapport : la mémoire des consignes par spécialiste, et les préchauffes */
{ const f = jvRapportTech; jvRapportTech = async function(jours){
  const t = await f.apply(this, arguments);
  try {
    const dep = Date.now() - (jours || 7) * 864e5, C = (LS.get(JV_CHR_LS, null) || []).filter(e => (e.at || e.id) >= dep && e.c1 != null), P = (LS.get("copilote_chauffe", null) || []).filter(x => x.at >= dep);
    const L = ["- mémoire des consignes (cache) :"];
    const ags = [...new Set(C.map(e => e.ag || ""))];
    if (!ags.length) L.push("  aucune mesure encore (arrive avec le lot 37)");
    ags.forEach(k => {
      const F = C.filter(e => (e.ag || "") === k), ch = F.filter(e => e.c1 === 1), fr = F.filter(e => e.c1 === 0);
      const cr = F.reduce((a, e) => a + (e.cr || 0), 0), cw = F.reduce((a, e) => a + (e.cw || 0), 0), ci = F.reduce((a, e) => a + (e.ci || 0), 0);
      L.push(`  ${jvAgNom(F[0])} : chaud au 1er appel ${ch.length}/${F.length} · lu ${jvPct(cr, cr + cw + ci)} des jetons d'entrée · niveau ${F[F.length - 1].cn == null ? "?" : F[F.length - 1].cn} · réflexion chaud ${jvS(jvQuant(ch.map(e => e.premier != null ? e.premier : e.total), .5))} s / froid ${jvS(jvQuant(fr.map(e => e.premier != null ? e.premier : e.total), .5))} s`);
    });
    L.push(`- préchauffes Haiku : ${P.length}${P.length ? ` (réussies ${P.filter(x => x.ok).length}, déjà chaudes ${P.filter(x => x.cr > 0).length}, durée médiane ${jvS(jvQuant(P.map(x => x.ms / 1000), .5))} s)` : ""} · coût ce mois ${cvMoney((cvMonth().par || {})["préchauffe"] || 0)}`);
    return t.replace("\n\n3. BOÎTE NOIRE", "\n" + L.join("\n") + "\n\n3. BOÎTE NOIRE");
  } catch (e) { return t; }
}; }

/* ======================================================================
   lot 38 · la réponse du petit modèle toujours comprise ; la voix dès la première phrase ; 1,5 s de silence
   ====================================================================== */
function jvTriLettre(brut){
  const t = String(brut || "");
  let m = /^\W*([SMDI])(?![A-Za-zÀ-ÿ'’])/.exec(t) || /(?:^|[^A-Za-zÀ-ÿ'’])([SMDI])(?![A-Za-zÀ-ÿ'’])/.exec(t);   // pas le « D » de « D'accord »
  if (m) return m[1];
  const n = jvNorm34(t);
  return /\b(?:secretaire|taches?|rappels?)\b/.test(n) ? "S" : /\bmajordome\b/.test(n) ? "M" : /\b(?:documentaliste|recherche)\b/.test(n) ? "D" : /\b(?:intendant|maison)\b/.test(n) ? "I" : /^[smdi]$/.test(n) ? n.toUpperCase() : "";
}
/* une seule fois : le silence de fin passe de 2 s à 1,5 s (il peut revenir à 2 s dans Voix et dictée) */
try { if (!LS.get("copilote_sil15", "") && +CFG.silence === 2) { CFG.silence = 1.5; saveCfg(); } LS.set("copilote_sil15", "1"); } catch (e) {}
try { if (!LS.get("copilote_sil10", "") && +CFG.silence === 1.5) { CFG.silence = 1; saveCfg(); } LS.set("copilote_sil10", "1"); } catch (e) {}

/* ======================================================================
   lot 39 · ce qui se rattache à autre chose va au majordome ; la date dite n'est jamais perdue
   « passer chercher à manger demain alors que je serai à l'Intermarché » : il faut retrouver le passage déjà prévu et l'y relier,
   un travail pour le modèle fort. Et si un spécialiste range une tâche sans date alors que la phrase en donne une, le téléphone la complète.
   ====================================================================== */
const JV_LIEN_RX = /\b(?:alors que je (?:serai|suis|vais|passe|passerai)|quand je (?:serai|passerai|vais|irai|suis|passe)|lorsque je|pendant que je|en passant (?:a|au|aux|chez|par)|au passage|en meme temps que|profites? en|profite de|ajoute (?:le |la |les |ca |cela |le tout )?(?:a|au|aux|dans) (?:la |le |ma |mon |mes |les )?(?:tache|liste|rendez vous|rdv|passage|course)|ajoute .{1,60} (?:a|au|dans) (?:la |le |ma |mon )?(?:tache|rendez vous|rdv|passage)\b|rattache|relie|dans la meme course|sur le chemin d|une fois (?:a|au|chez) )/;
{ const f = jvTriLocal; jvTriLocal = function(text){ const T = f.apply(this, arguments); try { if (JV_LIEN_RX.test(T.n || "") && !T.sig.includes("lien")) T.sig.push("lien"); } catch (e) {} return T; }; }
{ const f = jvTriDecide; jvTriDecide = function(T){ if (T && T.sig && T.sig.includes("lien")) return { ag: "majordome", sur: .9 }; return f.apply(this, arguments); }; }
{ const f = jvNoterApply; jvNoterApply = function(x, text, src, dejaDit){
  try {
    const R = JV_ROUTE;
    if (R && R.ag !== "majordome" && x && Array.isArray(x.items) && x.items.length) {
      const w = parseWhen(String(text || ""));
      const sans = x.items.filter(i => i && !i.due && !/^(?:memo|remarque)$/.test(String(i.cat || "")));
      if (w && w.due && sans.length && (x.items.length === 1 || x.items.every(i => !i.due))) {
        sans.forEach(i => { i.due = w.due; if (!i.time && w.time) i.time = w.time; });
        jvBN("filet", "date", "date complétée sur le téléphone", { ag: R.ag });
      }
    }
  } catch (e) {}
  return f.apply(this, arguments);
}; }
/* ---------- lot 44 · la nuit étoilée ----------
   Jamais, toujours, ou automatique : la nuit tombe au coucher du soleil et se lève avec lui (calculé ici, sur la maison ou Nancy).
   Le passage se fait en fondu ; les barres d'Android suivent (icônes claires la nuit). */
var NUIT_LS = "copilote_nuit", NUIT_ON = null, NUIT_FIL = null, NUIT_PRET = false;   // pas avant la fin du chargement
function nuitMode(){ const m = LS.get(NUIT_LS, "auto"); return m === "on" || m === "off" ? m : "auto"; }
/* lever et coucher du soleil (équation du lever du soleil, précise à la minute près) */
function soleil(d, lat, lon){
  const rad = Math.PI / 180, midi = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 12);
  const n = Math.round(midi.getTime() / 864e5 + 2440587.5 - 2451545.0 + 0.0008);
  const Js = n - lon / 360, M = (357.5291 + 0.98560028 * Js) % 360;
  const C = 1.9148 * Math.sin(M * rad) + 0.02 * Math.sin(2 * M * rad) + 0.0003 * Math.sin(3 * M * rad);
  const L = (M + C + 180 + 102.9372) % 360;
  const Jt = 2451545.0 + Js + 0.0053 * Math.sin(M * rad) - 0.0069 * Math.sin(2 * L * rad);
  const sd = Math.sin(L * rad) * Math.sin(23.4397 * rad), cd = Math.cos(Math.asin(sd));
  const cw = (Math.sin(-0.833 * rad) - Math.sin(lat * rad) * sd) / (Math.cos(lat * rad) * cd);
  if (cw > 1) return { lever: null, coucher: null, nuitPolaire: true };
  if (cw < -1) return { lever: null, coucher: null, jourPolaire: true };
  const w = Math.acos(cw) / rad / 360, ms = j => new Date((j - 2440587.5) * 864e5);
  return { lever: ms(Jt - w), coucher: ms(Jt + w) };
}
function nuitLieu(){ try { const h = jvMaisonLieu(); if (h) return h.g; } catch (e) {} return JV_CENTRE; }
function nuitAuto(d){
  d = d || new Date(); const g = nuitLieu(), S0 = soleil(d, g.lat, g.lon);
  if (S0.nuitPolaire) return true; if (S0.jourPolaire) return false;
  return d < S0.lever || d >= S0.coucher;
}
const nuitVoulue = d => { const m = nuitMode(); return m === "on" ? true : m === "off" ? false : nuitAuto(d); };
/* le ciel : des étoiles tirées toujours au même endroit, sur trois voiles ; une voie lactée très discrète */
function cielAlea(g){ return () => { g = (g + 0x6D2B79F5) | 0; let t = Math.imul(g ^ (g >>> 15), 1 | g); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
function cielMonte(){
  if ($("ciel")) return;
  const d = document.createElement("div"); d.id = "ciel"; d.setAttribute("aria-hidden", "true");
  d.innerHTML = "<canvas></canvas><canvas></canvas><canvas></canvas><i class=\"filante\"></i>";
  document.body.prepend(d); cielDessine();
  let tm = 0; addEventListener("resize", () => { clearTimeout(tm); tm = setTimeout(cielDessine, 300); });
}
function cielDessine(){
  const c = $("ciel"); if (!c) return;
  const w = innerWidth || 400, h = innerHeight || 800, dpr = Math.min(2, devicePixelRatio || 1), A = cielAlea(1976);
  const T = ["255,255,255", "255,255,255", "255,255,255", "214,226,255", "255,236,206"];
  [...c.querySelectorAll("canvas")].forEach((cv, k) => {
    cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr);
    const x = cv.getContext("2d"); x.setTransform(dpr, 0, 0, dpr, 0, 0); x.clearRect(0, 0, w, h);
    if (k === 0) {   // la voie lactée : une bande en biais, à peine visible
      const ang = -0.52, cx = w * 0.5, cy = h * 0.34, ux = Math.cos(ang), uy = Math.sin(ang);
      for (let i = 0; i < 6; i++) { const t = (i / 5 - .5) * w * 1.3, bx = cx + ux * t, by = cy + uy * t, r = w * (.22 + A() * .12);
        const gr = x.createRadialGradient(bx, by, 0, bx, by, r); gr.addColorStop(0, "rgba(170,190,255,.035)"); gr.addColorStop(1, "rgba(170,190,255,0)"); x.fillStyle = gr; x.fillRect(0, 0, w, h); }
      for (let i = 0; i < 420; i++) { const t = (A() - .5) * w * 1.5, o = ((A() + A() + A()) / 3 - .5) * w * .34;
        const px = cx + ux * t - uy * o, py = cy + uy * t + ux * o; if (px < 0 || py < 0 || px > w || py > h) continue;
        x.fillStyle = `rgba(225,232,255,${(.05 + A() * .22).toFixed(2)})`; x.beginPath(); x.arc(px, py, .35 + A() * .35, 0, 6.283); x.fill(); }
    }
    const nb = Math.round(w * h / (k === 0 ? 2600 : 4200));
    for (let i = 0; i < nb; i++) {
      const px = A() * w, py = A() * h * (A() < .8 ? .78 : 1), r = A() < .06 ? 1.1 + A() * .7 : .3 + A() * .65, al = .3 + A() * .65, col = T[Math.floor(A() * T.length)];
      if (r > 1) { const gr = x.createRadialGradient(px, py, 0, px, py, r * 5); gr.addColorStop(0, `rgba(${col},${(al * .35).toFixed(2)})`); gr.addColorStop(1, `rgba(${col},0)`); x.fillStyle = gr; x.fillRect(px - r * 5, py - r * 5, r * 10, r * 10); }
      x.fillStyle = `rgba(${col},${al.toFixed(2)})`; x.beginPath(); x.arc(px, py, r, 0, 6.283); x.fill();
    }
  });
}
/* une étoile filante de temps en temps (toutes les 1 à 3 minutes), seulement si l'appli est à l'écran */
function cielFilante(){
  clearTimeout(NUIT_FIL); if (!NUIT_ON) return;
  NUIT_FIL = setTimeout(() => {
    const f = document.querySelector("#ciel .filante");
    if (f && NUIT_ON && !document.hidden && !(matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches)) {
      const w = innerWidth || 400, h = innerHeight || 800;
      f.style.left = Math.round(w * (.15 + Math.random() * .5)) + "px"; f.style.top = Math.round(h * (.06 + Math.random() * .3)) + "px";
      f.style.setProperty("--a", (18 + Math.random() * 22).toFixed(0) + "deg");
      f.classList.remove("va"); void f.offsetWidth; f.classList.add("va");
    }
    cielFilante();
  }, 60e3 + Math.random() * 120e3);
}
function nuitBarres(on){
  try { const sb = CAP && CAP.Plugins && CAP.Plugins.SystemBars; if (sb && sb.setStyle) sb.setStyle({ style: on ? "DARK" : "LIGHT" }).catch(() => {}); } catch (e) {}
}
function nuitApplique(on, fondu){
  if (on === NUIT_ON) return; const avant = NUIT_ON; NUIT_ON = on;
  if (on) cielMonte();
  const b = document.body;
  if (fondu && avant !== null) { b.classList.add("fondu"); clearTimeout(b._fondu); b._fondu = setTimeout(() => b.classList.remove("fondu"), 2900); }
  b.classList.toggle("nuit", on); document.documentElement.classList.toggle("nuit", on);
  nuitBarres(on); cielFilante();
}
function nuitMaj(fondu){ if (!NUIT_PRET) return; nuitApplique(nuitVoulue(), fondu !== false); nuitPeint(); }
const nuitH = d => d ? `${d.getHours()} h ${String(d.getMinutes()).padStart(2, "0")}` : "";
function nuitPeint(){
  const sl = $("nuitSl"); if (!sl) return; const m = nuitMode();
  [...sl.children].forEach(x => x.classList.toggle("on", x.dataset.v === m));
  const st = $("nuitSt"); if (!st) return;
  if (m !== "auto") { st.textContent = m === "on" ? "Le ciel étoilé reste affiché jour et nuit." : "L'appli reste claire, même la nuit."; return; }
  const g = nuitLieu(), S0 = soleil(new Date(), g.lat, g.lon), n = new Date(), lieu = g === JV_CENTRE ? "à Nancy" : "chez vous";
  if (!S0.lever) { st.textContent = "La nuit suit le soleil."; return; }
  const dem = soleil(new Date(n.getTime() + 864e5), g.lat, g.lon);
  st.textContent = n < S0.lever ? `La nuit est là ; le jour se lève à ${nuitH(S0.lever)} ${lieu}.`
    : n < S0.coucher ? `La nuit tombera à ${nuitH(S0.coucher)} ${lieu}, et se lèvera à ${nuitH(dem.lever)}.`
    : `La nuit est là ; le jour se lève à ${nuitH(dem.lever)} ${lieu}.`;
}
$("nuitSl").onclick = e => { const b = e.target.closest("button[data-v]"); if (!b) return; LS.set(NUIT_LS, b.dataset.v); nuitMaj(true); vib(8); };
document.addEventListener("visibilitychange", () => { if (!document.hidden) { try { nuitMaj(true); } catch (e) {} } });
NUIT_PRET = true; nuitMaj(false);   // au démarrage : directement le bon ciel, sans fondu
/* ---------- lot 47 · Nestor chef d'orchestre ----------
   Les spécialistes répondent avec sa voix ; lui sait qui a préparé quoi, garde l'essentiel des recherches,
   et retrouve le fil quand la conversation reprend après une pause. Rien de tout ça ne s'affiche : c'est pour lui. */
function jvSysEquipe(){
  return "\n\nTon équipe (tu es le chef d'orchestre)"
    + "\n- Pour aller plus vite, certaines de ses demandes sont confiées à tes spécialistes, qui répondent à ta place et avec ta voix : le secrétaire (tâches, rappels, agenda), le documentaliste (recherches sur le web), l'intendant (maison, chauffage, colis, trajets, météo). Pour lui, c'est toujours toi, Nestor, qui réponds."
    + "\n- Leurs réponses dans ce fil sont donc les tiennes : assume-les. Si l'une est fausse, incomplète ou à côté de sa question, corrige-la simplement (« je reprends ce que je vous ai dit tout à l'heure… ») ; ne dis jamais que ce n'est pas toi, et ne parle ni de spécialistes ni de cloisonnement, sauf s'il t'interroge sur ton fonctionnement."
    + "\n- Le bloc <fil>, joint à sa dernière question, te dit qui a préparé quelle réponse, ce que les recherches avaient trouvé, et ce qui s'est dit plus tôt quand la conversation reprend après une pause. Sers-t'en sans le citer ; tu n'as pas à refaire une recherche dont le résultat y figure, sauf s'il le demande.";
}
/* l'essentiel d'une recherche : la réponse trouvée (raccourcie) et les sites, pour quelques échanges */
function jvRechNote(L){
  if (!L || !L.length) return "";
  return L.slice(-2).map(x => {
    const o = x.o || {}, rep = String(o.reponse || (Array.isArray(o.resultats) ? o.resultats.map(r => (r.titre || "") + " : " + (r.extrait || r.texte || "")).join(" · ") : "") || "").replace(/\s+/g, " ").trim();
    const src = (Array.isArray(o.sources) ? o.sources : Array.isArray(o.resultats) ? o.resultats : []).map(p => p.site || p.url || "").filter(Boolean).slice(0, 4);
    if (!rep && !src.length) return "";
    return `recherche « ${String(x.q).slice(0, 90)} » : ${rep.slice(0, 900)}${rep.length > 900 ? "…" : ""}${src.length ? " (sources : " + src.join(", ") + ")" : ""}`;
  }).filter(Boolean).join("\n");
}
const JV_AG_TXT = { secretaire: "ton secrétaire", documentaliste: "ton documentaliste", intendant: "ton intendant", entretien: "l'entretien « faisons connaissance »" };
const jvFilQ = c => cvSansBlocs(String(c || "")).replace(/\s+/g, " ").trim();
/* le bloc <fil> : seulement s'il y a quelque chose à savoir */
function jvFil(M, last){
  const L = [];
  // dans ce fil : les réponses préparées par un spécialiste, et ce que les recherches ont trouvé (les deux dernières)
  let q = ""; const rechs = [];
  for (let i = 0; i < M.length; i++) {
    const m = M[i];
    if (m.role === "user" && typeof m.content === "string") { if (i !== last) q = jvFilQ(m.content); continue; }
    if (m.role !== "assistant" || i > last || !(m.ag || m.rech)) continue;
    const qui = JV_AG_TXT[m.ag];
    if (qui) L.push(`- ta réponse à « ${q.slice(0, 80)}${q.length > 80 ? "…" : ""} » : préparée par ${qui}${m.rech ? " (recherche sur le web)" : ""}`);
    if (m.rech) rechs.push(m.rech);
  }
  rechs.slice(-2).forEach(x => L.push("- ce que tu avais trouvé, " + x));
  if (typeof JV_BRUIT !== "undefined" && JV_BRUIT && JV_BRUIT.db >= JV_BRUIT_FORT && Date.now() - JV_BRUIT.at < 90000) L.push("- sa dernière phrase a été dictée dans un endroit bruyant : des mots peuvent manquer, être déformés ou venir d'ailleurs (musique, annonce, voisins)");   // lot 51
  // la conversation a repris après une pause : ce qui s'est dit plus tôt (dernières 24 h), tant que la nouvelle est courte
  const p = JV.prev, dejaRep = M.filter((m, i) => i < last && m.role === "assistant" && typeof m.content === "string").length;
  if (p && Array.isArray(p.msgs) && p.msgs.length && Date.now() - (p.at || 0) < CV_GARDE && dejaRep < 2) {
    const E = []; let qq = null;
    for (const m of p.msgs) {
      if (m.role === "user" && typeof m.content === "string") qq = jvFilQ(m.content);
      else if (m.role === "assistant" && typeof m.content === "string" && qq != null) { E.push({ q: qq, r: m.content.replace(/\s+/g, " ").trim(), ag: m.ag, rech: m.rech }); qq = null; }
    }
    if (E.length) {
      const min = Math.round((Date.now() - (p.at || Date.now())) / 60000), quand = min < 60 ? `il y a ${Math.max(1, min)} min` : `il y a ${Math.round(min / 60)} h`;
      L.push(`Plus tôt (conversation précédente, ${quand}) :`);
      E.slice(-4).forEach(e => L.push(`- il a dit « ${e.q.slice(0, 120)}${e.q.length > 120 ? "…" : ""} » ; tu as répondu « ${e.r.slice(0, 240)}${e.r.length > 240 ? "…" : ""} »${JV_AG_TXT[e.ag] ? " (préparée par " + JV_AG_TXT[e.ag] + ")" : ""}`));
      const r1 = E.slice(-4).map(e => e.rech).filter(Boolean).slice(-1)[0]; if (r1) L.push("- ce que tu avais trouvé, " + r1);
    }
  }
  return L.length ? `<fil>\n${L.join("\n")}\n</fil>\n` : "";
}
/* le rapport : les temps par version (pour juger chaque lot), les dépenses du mois par usage */
function jvRapportVersions(C, L){
  const V = {}; C.forEach(e => { const k = e.v ? "v" + e.v : "avant v90"; (V[k] = V[k] || []).push(e); });
  const K = Object.keys(V); if (K.length < 2 && K[0] === "avant v90") return;
  L.push("- par version (médianes) :");
  K.sort((a, b) => (+a.slice(1) || 0) - (+b.slice(1) || 0)).forEach(k => { const F = V[k];
    L.push(`  ${k} · ${F.length} réponse${F.length > 1 ? "s" : ""} · perçu ${jvS(jvQuant(F.map(e => e.pe), .5))} · écoute ${jvS(jvQuant(F.map(e => e.ec), .5))} · réflexion ${jvS(jvQuant(F.map(e => e.premier), .5))} · voix ${jvS(jvQuant(F.map(jvVoixPure), .5))}`); });
}
function jvRapportDepenses(m){
  const par = Object.entries((m && m.par) || {}).filter(([, v]) => v >= 0.005).sort((a, b) => b[1] - a[1]);
  return "- dépenses du mois par usage : " + (par.length ? par.map(([k, v]) => `${k} ${cvMoney(v)}`).join(" · ") : "pas encore de détail");
}
/* ---------- lot 49 · ce qu'il écoute ----------
   Le téléphone note les lectures en cours (Apple Music, podcasts, YouTube…) grâce aux notifications de lecture :
   titre, artiste ou émission, album. Rien ne quitte le téléphone ; Nestor le consulte avec mes_ecoutes quand ça sert. */
var JV_ECOUTE_LS = "copilote_ecoutes";
function jvEcouteOn(){ return CFG.jvEcoute !== false; }
const JV_ECOUTE_PODCAST = new Set(["au.com.shiftyjelly.pocketcasts", "com.google.android.apps.podcasts", "fm.castbox.audiobook.radio.podcast", "com.bambuna.podcastaddict", "com.podcast.podcasts", "app.podcast.cosmos", "com.audible.application", "fr.radiofrance.android", "com.radiofrance.radio.radiofrance.android"]);
const JV_ECOUTE_VIDEO = new Set(["com.google.android.youtube", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus", "com.canal.android.canal", "fr.francetv.pluzz", "com.apple.atve.androidtv.appletv", "tv.molotov.app", "fr.m6.m6replay", "fr.tf1.mytf1"]);
function jvEcouteType(x){
  if (JV_ECOUTE_VIDEO.has(x.pkg)) return "vidéo";
  if (JV_ECOUTE_PODCAST.has(x.pkg) || (x.d || 0) >= 20 * 60000) return "podcast";   // plus de 20 minutes : rarement une chanson
  return "musique";
}
const jvEcoutes = () => { const L = LS.get(JV_ECOUTE_LS, null); return Array.isArray(L) ? L : []; };
async function jvEcouteSync(){
  if (!NATIVE || (await jvNative()) < 32) { jvEcoutePeint(); return; }
  try { const r = await tn("ecoute", { on: jvEcouteOn() }); JV_ECOUTE_ACCES = r ? r.notifAccess !== false : null; } catch (e) {}
  if (jvEcouteOn()) {
    const r = await tn("ecoutes", { vider: true }), L = jvEcoutes();
    for (const x of (r && r.items) || []) if (x && x.t) L.push({ at: x.at, app: x.app || "", pkg: x.pkg || "", t: x.t, a: x.a || "", al: x.al || "", d: x.d || 0, k: jvEcouteType(x) });
    const lim = Date.now() - 180 * 864e5; LS.set(JV_ECOUTE_LS, L.filter(e => e.at >= lim).slice(-4000));
  }
  jvEcoutePeint();
}
var JV_ECOUTE_ACCES = null;
/* le bilan qu'il consulte : les plus écoutés, par type, sur la période */
function jvEcouteBilan(jours, type){
  jours = Math.min(180, Math.max(1, +jours || 30)); type = type || "tout";
  const dep = Date.now() - jours * 864e5, E = jvEcoutes().filter(e => e.at >= dep && (type === "tout" || e.k === type));
  if (!E.length) return { rien: `aucune écoute relevée sur ${jours} jours${type !== "tout" ? " (" + type + ")" : ""}` };
  const top = (F, cle, n) => { const m = new Map(); F.forEach(e => { const k = cle(e); if (k) m.set(k, (m.get(k) || 0) + 1); }); return [...m.entries()].sort((a, b) => b[1] - a[1]).slice(0, n).map(([k, v]) => `${k} (${v})`); };
  const M = E.filter(e => e.k === "musique"), P = E.filter(e => e.k === "podcast"), V = E.filter(e => e.k === "vidéo"), o = { periode: jours === 1 ? "dernières 24 h" : `${jours} derniers jours`, ecoutes: E.length };
  if (M.length) Object.assign(o, { musique: M.length, artistes: top(M, e => e.a, 10), titres: top(M, e => e.t + (e.a ? " — " + e.a : ""), 10), albums: top(M, e => e.al && e.a ? e.al + " — " + e.a : e.al, 5) });
  if (P.length) Object.assign(o, { podcasts: P.length, emissions: top(P, e => e.a || e.al, 8), episodes_recents: P.slice(-5).reverse().map(e => `${e.t}${e.a ? " (" + e.a + ")" : ""}`) });
  if (V.length) Object.assign(o, { videos: V.length, videos_vues: top(V, e => e.t + " · " + e.app, 8) });
  o.applis = top(E, e => e.app, 6);
  o.dernieres = E.slice(-6).reverse().map(e => `${jvDt34(e.at)} · ${e.k} · ${e.t}${e.a ? " — " + e.a : ""}`);
  return o;
}
var JV_ECOUTE_TOOLS = [{ name: "mes_ecoutes", description: "Ce qu'il écoute sur son téléphone (Apple Music, podcasts, vidéos YouTube ou Netflix…), relevé sur place : artistes, titres, albums, émissions les plus écoutés et les dernières écoutes. Pour ses goûts musicaux, une ambiance, un long trajet, un cadeau, une sortie, ou quand il en parle.",
  input_schema: { type: "object", properties: { jours: { type: "integer", description: "Période en jours (30 par défaut, 180 au plus)." }, type: { type: "string", enum: ["tout", "musique", "podcast", "vidéo"] } } } }];
JV_LOCAL.mes_ecoutes = x => jvEcouteBilan((x || {}).jours, (x || {}).type);
JV_ATTENTE.mes_ecoutes = "je regarde ce que vous écoutez…";
function jvSysEcoute(){
  if (!(typeof jvEcouteOn === "function" && jvEcouteOn() && NATIVE)) return "";
  return "\n\nSes écoutes\n- L'outil mes_ecoutes te dit ce qu'il écoute (musique, podcasts, vidéos), relevé sur son téléphone. Sers-t'en quand ça change ta réponse : une ambiance, de la musique ou un podcast pour un long trajet, un cadeau, une sortie, ou quand il parle de ses goûts. Ne lui récite jamais ses écoutes sans raison.";
}
function jvEcoutePeint(){
  const ck = $("ecouteChk"), st = $("ecouteSt"); if (!ck || !st) return;
  ck.checked = jvEcouteOn();
  if (!NATIVE) { st.textContent = "Seulement dans l'appli Android."; return; }
  jvNative().then(nv => {
    if (nv < 32) { st.textContent = "Mettez l'appli Android à jour (0.9.10) pour l'activer : réglages › Appli."; return; }
    if (!jvEcouteOn()) { st.textContent = "Coupé : rien n'est relevé."; return; }
    if (JV_ECOUTE_ACCES === false) { st.textContent = "Il manque l'accès aux notifications : réglages › Connexions › téléphone."; return; }
    const b = jvEcouteBilan(30, "tout");
    if (b.rien) { st.textContent = "Rien de relevé pour l'instant : lancez une musique ou un podcast, Nestor le notera."; return; }
    const prem = L => (L || []).slice(0, 3).join(", ");
    st.textContent = `Sur 30 jours : ${b.ecoutes} écoute${b.ecoutes > 1 ? "s" : ""}` + (b.artistes ? ` · artistes : ${prem(b.artistes)}` : "") + (b.emissions ? ` · podcasts : ${prem(b.emissions)}` : "") + (b.videos_vues ? ` · vidéos : ${b.videos}` : "") + ". Tout reste sur le téléphone.";
  }).catch(() => {});
}
$("ecouteChk").onchange = () => { CFG.jvEcoute = $("ecouteChk").checked; saveCfg(); jvEcouteSync(); toast(CFG.jvEcoute ? "Nestor apprend ce que vous écoutez" : "relevé des écoutes coupé"); };
$("ecouteVide").onclick = async () => { LS.set(JV_ECOUTE_LS, []); try { await tn("ecoutes", { vider: true }); } catch (e) {} jvEcoutePeint(); toast("écoutes effacées"); };
document.addEventListener("click", e => { if (e.target.closest("#regHome button[data-p=moi]")) setTimeout(jvEcoutePeint, 50); });
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => jvEcouteSync().catch(() => {}), 4000); });
setTimeout(() => jvEcouteSync().catch(() => {}), 7000);
/* ---------- lot 50 · les écouteurs ne restent pas en mode appel ----------
   Le micro des écouteurs n'est tenu que pendant qu'il parle ; quand Nestor lui pose une question, on le rouvre avant d'écouter. */
{ const f = jvSuiteEcoute; jvSuiteEcoute = function(B){
  const a = JV_ASSIST;
  if (a && a.mic && !a.micOuvert && !a.ouvrant && !(typeof listening !== "undefined" && listening)) {
    a.ouvrant = Date.now();
    tn("micCasque", { on: true }).then(r => { a.micOuvert = !!(r && r.ok); }).catch(() => {}).finally(() => setTimeout(() => { a.ouvrant = 0; if (JV_ASSIST === a) { try { f(null); } catch (e) {} } }, 600));
    return true;
  }
  return f.apply(this, arguments);
}; }
/* ---------- lot 52 · la maison pour les heures de départ ----------
   Nestor connaît souvent l'adresse en texte ; le calcul a besoin d'un lieu localisé. Un bouton la fait enregistrer, une fois. */
function jvMaisonManque(){
  if (jvMaisonLieu()) return;
  const j = today(); if (LS.get("copilote_maison_dem", "") === j) return;   // au plus une fois par jour
  LS.set("copilote_maison_dem", j);
  setTimeout(() => toast("rendez-vous noté · je n'ai pas encore votre maison dans vos lieux pour calculer le départ", "l'enregistrer", () => {
    try { openConv(); cvSend("Enregistre mon adresse comme lieu habituel « maison » (type maison) avec proposer_lieu, pour calculer mes heures de départ.", {}); } catch (e) {}
  }, 9000), 4300);
}
/* ---------- lot 51 · la réduction de bruit ----------
   Le micro des écouteurs dans l'appli, rendu dès la phrase captée ; le bruit de chaque dictée au chrono et au rapport ;
   une consigne pour ne pas tourner en rond quand la dictée a pris des mots d'ailleurs. */
var JV_BRUIT = null;
const JV_BRUIT_FORT = -32, JV_BRUIT_CALME = -45;   // en dB : en dessous de -45 c'est calme, au-dessus de -32 c'est un magasin ou une rue
const jvBruitDb = V => { const a = V && V.amb != null ? V.amb : V && V.floor; return a > 0 ? Math.round(20 * Math.log10(a)) : null; };
async function jvCasqueOuvre(){
  if (!NATIVE || CFG.casqueMic === false || JV_ASSIST) return false;   // l'échange écran éteint gère déjà les écouteurs
  try {
    if ((await jvNative()) < 14) return false;
    const r = await tn("micCasque", { on: true });
    if (r && r.ok) { await new Promise(res => setTimeout(res, 600)); return true; }   // le temps que les écouteurs basculent
  } catch (e) {}
  return false;
}
function jvCasqueRend(c){ if (c && !JV_ASSIST) tn("micCasque", { on: false }).catch(() => {}); }
function jvSysBruit(){
  return "\n\nQuand il dicte dans le bruit"
    + "\n- Il te parle souvent à la voix, parfois dans un magasin ou dans la rue : la dictée peut contenir des mots qui ne viennent pas de lui (paroles d'une chanson, annonce, conversation voisine) ou des mots déformés. Ignore ce qui n'a manifestement rien à voir avec sa demande."
    + "\n- Si tu ne comprends pas ce qu'il veut, pose une seule question courte au lieu de deviner, de proposer plusieurs choses ou de tourner autour.";
}
function jvRapportBruit(C, L){
  const F = C.filter(e => e.br != null); if (!F.length) return;
  const cl = e => e.br >= JV_BRUIT_FORT ? "bruyant" : e.br > JV_BRUIT_CALME ? "moyen" : "calme";
  const G = { calme: [], moyen: [], bruyant: [] }; F.forEach(e => G[cl(e)].push(e));
  L.push("- bruit pendant la dictée (médianes) :");
  Object.entries(G).filter(([, X]) => X.length).forEach(([k, X]) => L.push(`  ${k} · ${X.length} dictée${X.length > 1 ? "s" : ""} · bruit ${jvQuant(X.map(e => e.br), .5)} dB · écoute ${jvS(jvQuant(X.map(e => e.ec), .5))} · perçu ${jvS(jvQuant(X.map(e => e.pe), .5))}`));
}
{ const ck = $("casqueChk"); if (ck) { ck.checked = CFG.casqueMic !== false; ck.onchange = () => { CFG.casqueMic = ck.checked; saveCfg(); }; }
  document.addEventListener("click", e => { if (e.target.closest("#regHome button")) setTimeout(() => { const c = $("casqueChk"); if (c) c.checked = CFG.casqueMic !== false; }, 50); }); }
/* ---------- lot 54 · une boîte noire juste ; les bus du week-end ----------
   Une modification qu'il demande n'est pas une correction : c'en est une quand Nestor reprend ce qu'il vient de noter (moins de 10 min). */
function jvModifSorte(x){
  try {
    const q = String((x && (x.recherche || "")) || "").toLowerCase(), L = (S.items || []).concat(((LS.get(SKEY(SPACE === "perso" ? "pro" : "perso"), null) || {}).items) || []);
    const it = (x && x.id && L.find(i => i.id === x.id)) || (q && L.find(i => !i.done && String(i.title || "").toLowerCase().includes(q)));
    return it && Date.now() - (it.created || 0) < 10 * 60e3 ? "correction" : "modification";
  } catch (e) { return "modification"; }
}
/* aucun bus à l'arrêt demandé ce jour-là (le dimanche, « Place Stanislas » n'est desservi que par la Citadine) : on essaie les arrêts à moins de 450 m */
async function jvBusVoisin(x, f){
  const D = await busData(); if (!D) return null;
  const A = busResolve(D, x.depart), B = busResolve(D, x.arrivee); if (A.length !== 1 || B.length !== 1) return null;
  const pos = nom => { const k = busKey(nom), a = D.arrets.find(s => busKey(s[0]) === k); return a ? { lat: a[1], lon: a[2] } : null; };
  const autour = nom => { const p = pos(nom), k = busKey(nom), M = new Map(); if (!p) return [];
    D.arrets.forEach(s => { const kk = busKey(s[0]); if (kk === k) return; const d = jvKm(p, { lat: s[1], lon: s[2] }) * 1000; if (d <= 450 && (!M.has(kk) || M.get(kk).d > d)) M.set(kk, { nom: s[0], d }); });
    return [...M.values()].sort((a, b) => a.d - b.d).slice(0, 4); };
  const vA = [{ nom: A[0].nom, d: 0 }].concat(autour(A[0].nom)), vB = [{ nom: B[0].nom, d: 0 }].concat(autour(B[0].nom));
  const minu = t => { const m = /(\d{1,2})\D+(\d{2})/.exec(String(t || "")); return m ? +m[1] * 60 + +m[2] : 9999; };
  let best = null;
  for (const a of vA) for (const b of vB) {
    if (!a.d && !b.d) continue;
    const r = await f(Object.assign({}, x, { depart: a.nom, arrivee: b.nom }));
    if (r && r.trajets && r.trajets.length) { const sc = minu(r.trajets[0].arrivee) + (a.d + b.d) / 80; if (!best || sc < best.sc) best = { a, b, r, sc }; }
  }
  if (!best) return null;
  const pied = d => Math.max(1, Math.round(d / 80));
  const dit = [best.a.d ? `départ de l'arrêt voisin « ${best.a.nom} », à ${pied(best.a.d)} min à pied de « ${A[0].nom} »` : "", best.b.d ? `arrivée à l'arrêt voisin « ${best.b.nom} », à ${pied(best.b.d)} min à pied de « ${B[0].nom} »` : ""].filter(Boolean).join(" ; ");
  return Object.assign(best.r, { arrets_voisins: `aucun bus ne relie exactement « ${A[0].nom} » et « ${B[0].nom} » à ces heures-là : ${dit}` });
}
{ const f = toolBus; JV_LOCAL.horaires_bus = async x => { const r = await f(x); if (!r || !r.erreur || !/^aucun bus/.test(r.erreur)) return r; try { return (await jvBusVoisin(x || {}, f)) || r; } catch (e) { return r; } }; }

/* ======================================================================
   lot 56 · répondre par Nestor
   Une seule fenêtre de réponse (bulle.html), trois façons de l'ouvrir : la bulle ronde (hors de Nestor),
   les « Répondre à… » de Nestor (feuille qui monte), la voix (repondre_message). Le texte part par le bouton
   « Répondre » de la notification d'origine, donc Nestor sait enfin ce qu'il a répondu. Rien ne part sans lui.
   ====================================================================== */
var REP = { convs: [], at: 0, nv: -1, en: false, sig: "", brouillon: null, it: null, cur: null, tap: false };
const REP_SVG = '<svg viewBox="0 0 24 24"><path d="M9 7 4 12l5 5"/><path d="M4 12h10a6 6 0 0 1 6 6v1"/></svg>';
const repOn = () => NATIVE && CFG.repOn !== false;
async function repNv(){ if (REP.nv < 0) REP.nv = await jvNative(); return REP.nv; }
const repN = s => cvNorm(String(s || "")).replace(/[^a-z0-9]+/g, " ").trim();
async function repConvs(){
  if (!repOn() || (await repNv()) < 36) { REP.convs = []; return REP.convs; }
  if (REP.en) return REP.convs; REP.en = true;
  try { const r = await tn("conversations"); REP.convs = (r && r.items) || []; REP.at = Date.now(); } catch (e) {} finally { REP.en = false; }
  repCoche();
  return REP.convs;
}
/* la conversation d'une personne : son nom exact d'abord, sinon son prénom ; celle qu'on peut joindre, la plus récente */
function repCherche(nom){
  const n = repN(nom); if (!n) return null; const p = n.split(" ")[0];
  const best = a => a.slice().sort((x, y) => ((y.peut ? 1 : 0) - (x.peut ? 1 : 0)) || ((y.maj || 0) - (x.maj || 0)))[0] || null;
  const ex = REP.convs.filter(c => repN(c.nom) === n);
  if (ex.length) return best(ex);
  return best(REP.convs.filter(c => !c.g && repN(c.nom).split(" ")[0] === p));
}
const REP_RX = /^(?:r[ée]pondre|envoyer\s+(?:un|une)\s+(?:petit\s+)?(?:message|texto|sms|mot|whatsapp|r[ée]ponse)|[ée]crire|(?:re)?donner des nouvelles)\s+(?:à|a)\s+(.+)$/i;
function repNomItem(it){
  if (!it || it.done) return "";
  const m = String(it.title || "").trim().match(REP_RX);
  if (m) return m[1].replace(/\s*[(:—–].*$/, "").replace(/\s+(?:pour|au sujet|concernant|sur|qui|que|qu')\b.*$/i, "").replace(/[.!]+$/, "").trim();
  if (it.cat === "message" && it.mail && it.mail.to && (!it.mail.via || it.mail.via === "wa" || it.mail.via === "sms")) return it.mail.to;
  return "";
}
function repLienItem(it){
  if (!repOn() || REP.nv < 36) return null;
  const n = repNomItem(it); if (!n) return null;
  const c = repCherche(n);
  return c && Date.now() - (c.maj || 0) < 14 * 864e5 ? c : null;
}
/* une réponse partie (par Nestor, ou par le bouton de la notification) après la tâche : « Répondre à … » se coche */
function repCoche(){
  if (!REP.convs.length) return;
  let n = 0;
  for (const sp of ["pro", "perso"]) {
    let st; try { st = spaceState(sp); } catch (e) { continue; }
    let ch = false;
    for (const it of st.items || []) {
      if (it.done || isMemo(it) || isList(it)) continue;
      const c = repLienItem(it); if (!c) continue;
      if (Math.max(c.env || 0, c.moi || 0) > (it.created || 0) + 1000) { markDone(it); ch = true; n++; }
    }
    if (ch) putSpace(sp, st);
  }
  if (n) { try { render(); } catch (e) {} }
}
function repEnvoye(id){
  const c = REP.convs.find(x => x.id === id); if (c) { c.env = Date.now(); c.moi = c.env; }
  if (REP.it) {
    for (const sp of ["pro", "perso"]) { const st = spaceState(sp), it = (st.items || []).find(i => i.id === REP.it && !i.done); if (it) { markDone(it); putSpace(sp, st); REP.it = null; break; } }
  }
  repCoche(); try { render(); } catch (e) {}
}
/* une promesse notée depuis la fenêtre : une tâche datée, dans l'espace du contact (perso sinon) */
function repNoter(o){
  if (!o || !o.titre) return false;
  let kc = null; try { kc = knownContact(o.nom || "", ""); } catch (e) {}
  const sp = (kc && kc.sp) || "perso", st = spaceState(sp);
  st.items.unshift({ id: uid(), created: Date.now(), done: false, doneAt: null, src: "messages", raw: String(o.source || "").slice(0, 400), title: String(o.titre).slice(0, 120), cat: "tache", ch: "", u: 2,
    due: /^\d{4}-\d{2}-\d{2}$/.test(o.date || "") ? o.date : today(), time: /^\d{1,2}:\d{2}$/.test(o.heure || "") ? String(o.heure).padStart(5, "0") : null, note: "" });
  putSpace(sp, st); try { render(); toast("noté : " + o.titre); } catch (e) {}
  return true;
}
/* celles notées depuis la bulle (l'appli était peut-être fermée) */
function repFile(){ const L = LS.get("copilote_rep_notes", []) || []; if (!L.length) return; LS.set("copilote_rep_notes", []); L.forEach(o => { try { repNoter(o); } catch (e) {} }); }
window.addEventListener("storage", e => { if (e.key === "copilote_rep_notes") repFile(); });
/* les couleurs de Nestor (jour, nuit, perso, pro), pour que la bulle les reprenne */
function repThemeVals(){ const cs = getComputedStyle(document.body), v = k => cs.getPropertyValue(k).trim(); return { sheet: v("--sheet"), fg: v("--fg"), mut: v("--mut"), faint: v("--faint"), nuit: document.body.classList.contains("nuit"), sp: SPACE, t: Date.now() }; }
function repTheme(){ try { LS.set("copilote_theme", repThemeVals()); } catch (e) {} }

/* ---------- la feuille : la même fenêtre que la bulle ---------- */
function repOuvre(c, it, texte){
  if (!c || !c.id) return;
  let sh = $("repSh");
  if (!sh) { sh = document.createElement("div"); sh.className = "sheet rep"; sh.id = "repSh"; sh.innerHTML = '<iframe id="repIf" title="répondre"></iframe>'; document.body.appendChild(sh); }
  document.querySelectorAll(".sheet.show").forEach(x => { if (x !== sh) x.classList.remove("show"); });
  REP.it = it ? it.id : null; REP.cur = c.id;
  const verre = false;
  sh.classList.toggle("verre", verre);
  $("repIf").src = `bulle.html?h=feuille&c=${encodeURIComponent(c.id)}${it ? "&tache=1" : ""}${texte ? "&t=" + encodeURIComponent(texte) : ""}${verre ? "&verre=1" : ""}&v=${TEMPO_BUILD}`;
  show("repSh");
}
async function repOuvreId(id){ await repConvs(); repOuvre(REP.convs.find(x => x.id === id) || { id, nom: "" }, null); }
window.NESTOR_REP = {
  tn: (m, a) => tn(m, a),
  ecoute: (ev, cb) => TN.addListener(ev, cb),
  stopEcoute(){ try { if (listening) stopListen(); } catch (e) {} },
  noter: o => repNoter(o),
  envoye: id => repEnvoye(id),
  ferme: () => hide(),
  modifier(){ const it = (S.items || []).find(i => i.id === REP.it); hide(); if (it) setTimeout(() => openEdit(it), 380); },
  theme: () => repThemeVals(),
  nom: () => myName()
};
{ const f = hide; hide = function(){
    const sh = $("repSh"), vu = !!(sh && sh.classList.contains("show"));
    const r = f.apply(this, arguments);
    if (vu) {
      try { const w = $("repIf").contentWindow; if (w && w.bulleFin) w.bulleFin(); } catch (e) {}
      setTimeout(() => { const s2 = $("repSh"); if (s2 && !s2.classList.contains("show")) $("repIf").src = "about:blank"; }, 450);
      REP.at = 0; repConvs().then(() => { try { render(); } catch (e) {} });
    }
    return r;
  }; }
/* la flèche sur les « Répondre à … » qu'on peut joindre ; un appui ouvre la fenêtre */
{ const f = itHTML; itHTML = function(i){ const h = f.apply(this, arguments), c = repLienItem(i); if (!c) return h; return h.replace('<div class="tx" data-a="edit">', `<span class="repf" data-a="rep" aria-label="répondre à ${esc(c.nom)}">${REP_SVG}</span><div class="tx" data-a="edit">`); }; }
document.addEventListener("click", e => { REP.tap = !!(e.target && e.target.closest && e.target.closest(".it [data-a='edit'], .it [data-a='rep']")); setTimeout(() => { REP.tap = false; }, 0); }, true);
{ const f = openEdit; openEdit = function(it){ const tap = REP.tap; REP.tap = false; const c = tap ? repLienItem(it) : null; if (c) { repOuvre(c, it, it && it.mail && it.mail.body ? it.mail.body : ""); return; } return f.apply(this, arguments); }; }
/* « WhatsApp → » sur un message préparé par Nestor : par la fenêtre, quand la conversation est joignable */
{ const f = sendSms; sendSms = function(it){ try { const m = it && it.mail; if (repOn() && REP.nv >= 36 && m && m.to && (!m.via || m.via === "wa" || m.via === "sms")) { const c = repCherche(m.to); if (c && c.peut) { repOuvre(c, it, m.body || ""); return; } } } catch (e) {} return f.apply(this, arguments); }; }
/* la bulle → « copilote://reponse?c=… » (raccourci de conversation) */
{ const f = appUrl; appUrl = function(url){ let u = null; try { u = new URL(url); } catch (e) {} const what = u ? (u.host || u.pathname.replace(/^\/+/, "")).toLowerCase() : ""; if (what === "reponse") { const id = (u.searchParams.get("c") || "").replace(/[^A-Za-z0-9_]/g, ""); if (id) repOuvreId(id); return; } return f.apply(this, arguments); }; }
/* les conversations se relisent d'elles-mêmes (au plus toutes les 20 s, quand l'écran se redessine) */
{ const f = render; render = function(){ const r = f.apply(this, arguments); if (repOn() && !REP.en && Date.now() - REP.at > 20000) { REP.at = Date.now(); repConvs().then(() => { const sig = REP.convs.map(c => c.id + (c.peut ? 1 : 0) + c.maj).join(","); if (sig !== REP.sig) { REP.sig = sig; try { render(); } catch (e) {} } }); } return r; }; }
{ const f = onVisible; onVisible = function(){ const r = f.apply(this, arguments); REP.at = 0; repFile(); setTimeout(repTheme, 3200); return r; }; }
{ const f = nuitApplique; nuitApplique = function(){ const r = f.apply(this, arguments); setTimeout(repTheme, 3200); return r; }; }
{ const f = switchSpace; switchSpace = function(){ const r = f.apply(this, arguments); setTimeout(repTheme, 700); return r; }; }

/* ---------- à la voix : « Nestor, réponds à Julie que j'arrive à 19 h » ---------- */
var JV_REP_TOOLS = [{ name: "repondre_message", description: "Répondre à quelqu'un qui lui a écrit sur WhatsApp ou par SMS, sans ouvrir l'appli : le texte part par le bouton « Répondre » de la notification. D'abord envoyer=false : tu reçois le texte exact ; lis-le-lui et demande « J'envoie ? ». Seulement après son accord clair (oui, envoie, vas-y), rappelle avec envoyer=true et le même texte. Sans texte : la conversation s'ouvre à l'écran pour qu'il écrive ou dicte. À préférer à une tâche « répondre à… » quand il veut répondre maintenant.",
  input_schema: { type: "object", properties: {
    a: { type: "string", description: "La personne (ou le groupe), comme il la nomme." },
    texte: { type: "string", description: "Le message, au plus près de ses mots, à la première personne : « dis-lui que j'arrive à 19 h » → « J'arrive à 19 h ». Tutoiement comme il le fait avec elle, aucun émoji ni formule qu'il n'a pas dits." },
    envoyer: { type: "boolean", description: "true seulement après son accord sur le texte relu." } }, required: ["a"] } }];
/* lot 2 (15/12) · « J'envoie ? » : le message ne part qu'après un vrai oui de sa part, dit ou tapé dans un tour suivant
   (l'IA ne peut plus préparer puis envoyer dans la même réponse ; un lien copilote://aide ne compte pas comme un oui) */
{ const f = cvSend; cvSend = function(text){ REP.tour = (REP.tour || 0) + 1; REP.tourT = String(text || ""); return f.apply(this, arguments); }; }
const repOui = t => /^\s*(oui|ouais|ok|okay|d'accord|vas[- ]?y|envoie|envoies|c'est bon|parfait|go|yes|valide|confirme|exactement)\b/i.test(t) && !/\b(non|pas|attends?|change|modifie|plut[ôo]t|corrige)\b/i.test(t);
JV_LOCAL.repondre_message = async x => {
  x = x || {};
  if (!NATIVE || (await repNv()) < 36) return { info: "Il faut la nouvelle version de l'appli Android (0.9.14) pour répondre d'ici." };
  REP.at = 0; await repConvs();
  const c = repCherche(x.a || "");
  if (!c) return { info: `Aucune conversation récente avec « ${x.a || "?"} » : je ne peux répondre qu'à un message WhatsApp ou SMS reçu, tant que sa notification est affichée.` };
  const t = String(x.texte || "").trim();
  if (!t) { repOuvre(c, null); return { ouvert: true, a: c.nom, app: c.app, consigne: "La conversation est ouverte à l'écran : il peut écrire ou dicter." }; }
  if (!c.peut) return { info: `La notification de ${c.nom} n'est plus affichée (déjà lue dans ${c.app}) : je ne peux plus répondre d'ici. Propose-lui d'ouvrir ${c.app}.`, a: c.nom };
  const b = REP.brouillon;
  if (x.envoyer && typeof JV_ASSIST !== "undefined" && JV_ASSIST && JV_ASSIST.verrou) return { info: "Le téléphone est verrouillé : qu'il le déverrouille, puis redise « envoie ».", brouillon: t, a: c.nom };
  if (!x.envoyer || !b || b.id !== c.id || Date.now() - b.t > 10 * 60e3 || repN(b.texte) !== repN(t) || !(REP.tour > b.tour) || !repOui(REP.tourT)) {
    REP.brouillon = { id: c.id, texte: t, t: Date.now(), tour: REP.tour || 0 };
    return { brouillon: t, a: c.nom, app: c.app, consigne: x.envoyer ? "Ce texte ne lui a pas encore été relu : lis-le-lui et demande « J'envoie ? » avant d'envoyer." : "Lis-lui ce texte mot pour mot et demande « J'envoie ? ». N'envoie qu'après un oui clair." };
  }
  const r = await tn("repondre", { id: c.id, texte: t });
  REP.brouillon = null;
  if (r && r.ok) { repEnvoye(c.id); return { envoye: true, a: c.nom, app: c.app, texte: t }; }
  return r && r.err === "notif" ? { info: `La notification de ${c.nom} vient de disparaître : je ne peux plus répondre d'ici.`, a: c.nom } : { erreur: "l'envoi n'est pas passé", a: c.nom };
};
JV_ATTENTE.repondre_message = "je regarde la conversation…";
try { JV_AGENTS.secretaire.outils.push("repondre_message"); } catch (e) {}
function jvSysRep(){
  if (!repOn()) return "";
  return "\n\nRépondre aux messages\n- Quand il veut répondre (ou écrire) maintenant à quelqu'un qui lui a écrit sur WhatsApp ou par SMS, utilise repondre_message plutôt que de noter une tâche. Écris au plus près de ses mots, relis-lui le texte, et n'envoie qu'après son oui. Si la conversation n'est pas joignable, dis-le simplement, sans détour technique.";
}
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + jvSysRep(); }; }

/* ---------- le réglage ---------- */
async function repSync(){ if (!NATIVE || (await repNv()) < 36) return; await tn("bullesRegle", { rep: CFG.repOn !== false }); }
setTimeout(async () => { try { await repSync(); repFile(); repTheme(); REP.at = 0; await repConvs(); REP.sig = REP.convs.map(c => c.id + (c.peut ? 1 : 0) + c.maj).join(","); if (REP.convs.length) render(); } catch (e) {} }, 2500);

/* ======================================================================
   lot 59 · les bulles reviennent : « aide-moi » depuis la fenêtre de réponse (le grand modèle, avec tout le fil)
   ====================================================================== */
async function repAide(id, texte){
  let f = null; try { f = await tn("fil", { id }); } catch (e) {}
  if (!f || !f.m || !f.m.length) { toast("je ne retrouve pas cette conversation"); return; }
  const qd = t => new Date(t).toLocaleString("fr-FR", { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });
  const L = f.m.slice(-30).map(o => `[${qd(o.t)}] ${o.moi ? "Moi" : (o.de || f.nom)} : ${o.x}`).join("\n");
  const court = `Aide-moi à répondre à ${f.nom}${texte ? ` : « ${texte} »` : "."}`;
  const msg = `Aide-moi à répondre à ${f.nom} (${f.app}${f.g ? ", groupe" : ""}). Le fil, du plus ancien au plus récent :\n${L}\n\n${texte ? `Ce que je veux répondre, en gros : « ${texte} »\n\n` : ""}Propose-moi une réponse prête à envoyer, écrite comme moi avec cette personne (tutoiement ou vouvoiement comme dans le fil, mes mots, pas de formule lissée). S'il y a un calcul ou une décision à peser, fais-le brièvement avant. Quand je dis « envoie », passe par repondre_message.`;
  try { hide(); } catch (e) {}
  try { await openConv(); } catch (e) {}
  const av = CFG.jvAiguille; CFG.jvAiguille = false;   // le majordome (Sonnet), pas le tri
  try {
    const p = cvSend(msg, { src: "texte" });
    const v = JV.view[JV.view.length - 1]; if (v && v.r === "u" && v.t === msg) { v.t = court; try { cvPaint(); } catch (e) {} }
    await p;
  } finally { CFG.jvAiguille = av; }
}
NESTOR_REP.aide = (id, t) => { repAide(id, t); };
{ const f = appUrl; appUrl = function(url){ let u = null; try { u = new URL(url); } catch (e) {} const what = u ? (u.host || u.pathname.replace(/^\/+/, "")).toLowerCase() : ""; if (what === "aide") { const id = (u.searchParams.get("c") || "").replace(/[^A-Za-z0-9_]/g, ""); if (id) repAide(id, u.searchParams.get("t") || ""); return; } return f.apply(this, arguments); }; }

/* ======================================================================
   lot 60 · des notifications qui ne le noient plus
   Trois niveaux (urgent qui sonne, rappel sans bandeau, info silencieuse), un jour chargé rend les rappels silencieux,
   les choses en attente arrivent groupées à 12 h 30 et 17 h 30, et chaque rappel de tâche porte Fait / Reporter / De côté.
   ====================================================================== */
var LN60 = false, LN_ACTIF = 0;
const LN_JOUR_CHARGE = 6;
{ const f = lnSetup; lnSetup = async function(){
    const ok = await f.apply(this, arguments);
    if (ok && !LN60) { LN60 = true; try {
      await LN.createChannel({ id: "n_urgent", name: "Urgent", description: "Rendez-vous imminents et choses urgentes : ça sonne", importance: 5, visibility: 1, vibration: true, lights: true, lightColor: "#2EB8C4" });
      await LN.createChannel({ id: "n_normal", name: "Rappels", description: "Les rappels du jour, sans bandeau", importance: 3, visibility: 1, vibration: true });
      await LN.createChannel({ id: "n_info", name: "Infos et jours chargés", description: "Points du jour, choses en attente, rappels d'un jour chargé : en silence", importance: 2, visibility: 1, vibration: false });
      await LN.registerActionTypes({ types: [
        { id: "tache", actions: [{ id: "fait", title: "Fait" }, { id: "reporter", title: "Reporter", foreground: true }, { id: "cote", title: "De côté" }] },
        { id: "suivi", actions: [{ id: "fait", title: "C'est fait" }, { id: "reporter", title: "Reporter", foreground: true }] } ] });
    } catch (e) { LN60 = false; } }
    return ok;
  }; }
const LN_RX = /[?&](?:task|fiche)=([^&]+)&sp=(pro|perso)/;
function lnIndex(){ const m = new Map(); for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) m.set(i.id, { it: i, sp }); return m; }
function lnTrie(list){
  const idx = lnIndex(), out = [], now = Date.now();
  for (const r of list) {
    const m = String(r.url || "").match(LN_RX), tg = String(r.tag || "");
    const pre = /-(?:\d+|veille)$/.test(tg);
    const o = idx.get(m ? decodeURIComponent(m[1]) : tg.replace(/-(?:\d+|veille)$/, ""));
    if (o && o.it.pour && o.it.pour !== "?") continue;   // lot 61 : confié à un technicien → pas de rappel à son heure, le suivi le remplace
    const x = Object.assign({}, r);
    if (o) {
      x.it = o.it.id; x.sp = o.sp;
      if (pre || o.it.u === 3) x.canal = "n_urgent";
      else x.canal = o.it.u === 1 ? "n_info" : "n_normal";
      if (!pre && o.it.cat !== "rdv") x.act = "tache";
    } else x.canal = r.canal || "n_info";   // rituels, brief, colis, minuteur (lot 63 : sauf s'ils ont choisi le leur)
    out.push(x);
  }
  // lot 61 : un seul rappel pour avoir le retour du technicien, 2 h après l'intervention (17 h s'il n'y a pas d'heure)
  for (const [, o] of idx) {
    const i = o.it; if (i.done || !i.pour || i.pour === "?" || !i.due || isMemo(i) || isList(i)) continue;
    const base = i.time ? new Date(`${i.due}T${i.time}:00`).getTime() + (lnEstSuivi(i) ? 0 : 2 * 3600e3) : new Date(`${i.due}T17:00:00`).getTime();   // lot 66 : « appeler Cédric », « compte rendu » : à l'heure dite
    const at = i.suiviA ? (Date.parse(i.suiviA) || base) : base;
    if (!(at > now)) continue;
    out.push({ at: new Date(at).toISOString(), title: `Retour de ${i.pour} · ${i.title}`, body: "Un appel pour savoir si tout s'est bien passé.", url: `./?task=${i.id}&sp=${o.sp}`, tag: i.id + "-suivi", it: i.id, sp: o.sp, canal: "n_normal", act: "suivi" });
  }
  // un jour chargé : au-delà de 6 rappels dans la journée, les rappels ordinaires passent en silence (Android les range dans le paquet Nestor)
  const parJour = {}; out.forEach(x => { if (x.canal === "n_normal" && !x.brief) { const d = ymd(new Date(x.at)); parJour[d] = (parJour[d] || 0) + 1; } });
  out.forEach(x => { if (x.canal === "n_normal" && !x.brief && parJour[ymd(new Date(x.at))] > LN_JOUR_CHARGE) x.canal = "n_info"; });   // v147 : un brief n'est jamais rangé en silence
  // ce qui attend : un récapitulatif à 12 h 30 et 17 h 30, plutôt qu'une relance par chose
  for (const h of ["12:30", "17:30"]) {
    const at = new Date(`${today()}T${h}:00`).getTime(); if (at <= now) continue;
    const L = [];
    for (const [, o] of idx) { const i = o.it; if (i.done || !i.due || !i.time || isMemo(i) || isList(i) || (i.pour && i.pour !== "?")) continue; const t = new Date(`${i.due}T${i.time}:00`).getTime(); if (t < at - 30 * 60e3 && t > at - 14 * 3600e3) L.push(i.title); }
    if (L.length >= 2) out.push({ at: new Date(at).toISOString(), title: `${jvNom()} · ${L.length} choses en attente`, body: L.slice(0, 3).join(" · "), inbox: L.slice(0, 6), resume: L.length > 6 ? `et ${L.length - 6} autres` : "", url: "./", tag: "attente-" + h, canal: "n_info" });
  }
  return out;
}
function lnTrouve(ex){
  let id = ex && ex.it, sp = ex && ex.sp;
  if (!id) { const m = String((ex && ex.url) || "").match(LN_RX); if (m) { id = decodeURIComponent(m[1]); sp = m[2]; } }
  if (!id) return null;
  for (const s of sp ? [sp] : ["pro", "perso"]) { const st = spaceState(s), it = (st.items || []).find(i => i.id === id); if (it) return { it, sp: s, st }; }
  return null;
}
function lnCote(o){ Object.assign(o.it, { due: null, time: null, u: 1, notified: false, cote: Date.now() }); putSpace(o.sp, o.st); try { render(); } catch (e) {} }
const lnRange = () => { if (Date.now() - LN_ACTIF < 2500 || performance.now() < 6000) setTimeout(() => { try { if (CAPP && CAPP.minimizeApp) CAPP.minimizeApp(); } catch (e) {} }, 1400); };
function lnAction(act, ex){
  const o = lnTrouve(ex); if (!o) return;
  if (act === "reporter") { lnReporter(o); return; }
  if (act === "fait") { markDone(o.it); putSpace(o.sp, o.st); try { render(); } catch (e) {} toast(`« ${o.it.title} » : fait ✓` + jvSuite("fait", o.it)); }
  if (act === "cote") { lnCote(o); toast(`« ${o.it.title} » : mis de côté`); }
  lnRange();   // ouverte par le bouton : l'appli se range d'elle-même
}
function lnReporter(o){
  let sh = $("lnRep"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "lnRep"; document.body.appendChild(sh); }
  const it = o.it, h = new Date().getHours(), suivi = it.pour && it.pour !== "?";
  const ch = [["1h", "Dans 1 h"], h < 17 ? ["soir", "Ce soir"] : ["demainMatin", "Demain matin"], ["demain", "Demain"], ["j2", "Dans 2 jours"]];
  sh.innerHTML = `<div class="lab">${suivi ? "Reporter le suivi" : "Reporter"}</div><p style="font-size:17px;line-height:1.35;margin:0 0 16px">${esc(suivi ? `Retour de ${it.pour} · ${it.title}` : it.title)}</p><div class="lnRepB">${ch.map(([k, l]) => `<button data-k="${k}">${l}</button>`).join("")}${suivi ? "" : `<button class="cote" data-k="cote">De côté, sans date</button>`}</div>`;
  sh.querySelectorAll("button[data-k]").forEach(b => b.onclick = () => { lnDecale(o, b.dataset.k); hide(); lnRange(); });
  document.querySelectorAll(".sheet.show").forEach(x => { if (x !== sh) x.classList.remove("show"); });
  show("lnRep");
}
function lnDecale(o, k){
  const it = o.it, hhmm = d => String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
  if (k === "cote") { lnCote(o); toast(`« ${it.title} » : mis de côté`); return; }
  let due, time;
  if (k === "1h") { const d = new Date(Date.now() + 3600e3); d.setMinutes(Math.ceil(d.getMinutes() / 5) * 5, 0, 0); due = ymd(d); time = hhmm(d); }
  else if (k === "soir") { due = today(); time = "19:00"; }
  else if (k === "demainMatin") { due = ymd(addDays(1)); time = "09:00"; }
  else { due = ymd(addDays(k === "j2" ? 2 : 1)); time = it.time || "09:00"; }
  if (it.pour && it.pour !== "?") it.suiviA = new Date(`${due}T${time}:00`).toISOString();
  else Object.assign(it, { due, time, notified: false });
  putSpace(o.sp, o.st); try { render(); } catch (e) {}
  toast(`« ${it.title} » : ${{ "1h": "dans 1 h", soir: "ce soir", demainMatin: "demain matin", demain: "demain", j2: "dans 2 jours" }[k]}`);
}
if (LN) LN.addListener("localNotificationActionPerformed", a => { try { if (a && ["fait", "reporter", "cote"].includes(a.actionId)) lnAction(a.actionId, (a.notification && a.notification.extra) || {}); } catch (e) {} });
if (CAPP) { try { CAPP.addListener("appStateChange", s => { if (s && s.isActive) LN_ACTIF = Date.now(); }); } catch (e) {} }


/* ---------- lot 23 · le halo : Nestor répond sans ouvrir la conversation ----------
   La constellation s'ouvre en anneau ; la réponse y défile comme un générique, au rythme de la voix.
   Dessous : ce qu'il a fait ou propose (avec son bouton), puis deux symboles : ouvrir en grand, répondre.
   S'il termine par une question, le micro s'ouvre tout seul : on lui répond sans redire son nom. */
let JV_BULLE = null, JV_SUITE = null;
const JV_BULLE_CSS = `#jvBulleVoile{position:fixed;inset:0;z-index:28;background:rgba(247,251,252,.8);-webkit-backdrop-filter:blur(6px);backdrop-filter:blur(6px);opacity:0;pointer-events:none;transition:opacity .4s}
body.jv-bulle #jvBulleVoile{opacity:1;pointer-events:auto}
#jvBulle{position:fixed;z-index:29;left:0;right:0;top:0;pointer-events:none;opacity:0;visibility:hidden;transition:opacity .35s,visibility 0s linear .35s}
body.jv-bulle #jvBulle{opacity:1;visibility:visible;transition:opacity .35s}
body:not(.jv-bulle) #jvBulle *{pointer-events:none!important}
#jvBulle .h-q{position:absolute;left:24px;right:24px;text-align:center;font-size:14px;font-style:italic;color:#56717a;line-height:1.4;max-height:2.8em;overflow:hidden}
#jvBulle .h-q.live{font-style:normal;color:var(--fg)}
#jvBulle .h-anneau{position:absolute;left:50%;transform:translateX(-50%);pointer-events:auto}
#jvBulle .h-svg{position:absolute;inset:0;transform:scale(.45) rotate(-30deg);opacity:.3;transition:transform .9s cubic-bezier(.2,.8,.2,1),opacity .6s}
body.jv-bulle #jvBulle .h-svg{transform:none;opacity:1}
#jvBulle .h-svg .n{animation:jvRespire 3.6s ease-in-out infinite}
#jvBulle .h-svg .n:nth-child(3n){animation-delay:.6s}#jvBulle .h-svg .n:nth-child(3n+1){animation-delay:1.2s}
#jvBulle .h-svg .bande{stroke:rgba(var(--glow),calc(.10 + var(--mic,0) * .3))}
#jvBulle .h-svg .l{stroke:rgba(var(--glow),calc(.6 + var(--mic,0) * .4))}
#jvBulle .h-svg .g{transform-box:fill-box;transform-origin:center}
#jvBulle .h-radar{position:absolute;inset:0;border-radius:50%;opacity:0;transition:opacity .5s;background:conic-gradient(from 0deg,transparent 0deg 250deg,rgba(var(--glow),0) 262deg,rgba(var(--glow),.6) 352deg,rgba(var(--glow),0) 360deg);-webkit-mask:radial-gradient(closest-side,transparent 79%,#000 84%,#000 93%,transparent 98%);mask:radial-gradient(closest-side,transparent 79%,#000 84%,#000 93%,transparent 98%)}
#jvBulle .h-anneau.pense .h-radar{opacity:1}
#jvBulle .h-cv{position:absolute;inset:0;width:100%;height:100%;display:none}
#jvBulle .h-anneau.const .h-cv{display:block}
#jvBulle .h-anneau.const .h-svg,#jvBulle .h-anneau.const .h-radar{display:none}
#jvBulle .h-fond{position:absolute;left:13%;right:13%;top:16%;bottom:16%;border-radius:50%;background:radial-gradient(closest-side,rgba(247,251,252,.92),rgba(247,251,252,.7) 55%,rgba(247,251,252,0) 100%);transition:opacity .5s}
#jvBulle .h-anneau.pense .h-fond{opacity:0}
#jvBulle .h-anneau:not(.const) .h-fond{display:none}
#jvBulle .h-anneau.fin .h-nom{opacity:0}
#jvBulle .h-nom{transition:opacity .5s;position:absolute;z-index:1;left:0;right:0;text-align:center;font-size:10px;font-weight:500;letter-spacing:.24em;color:#56717a}
#jvBulle .h-fen{position:absolute;z-index:1;left:50%;transform:translateX(-50%);overflow:hidden;touch-action:none;-webkit-mask-image:linear-gradient(transparent 0,#000 24%,#000 76%,transparent 100%);mask-image:linear-gradient(transparent 0,#000 24%,#000 76%,transparent 100%)}
#jvBulle .h-fen.fin{-webkit-mask-image:linear-gradient(transparent 0,#000 7%,#000 93%,transparent 100%);mask-image:linear-gradient(transparent 0,#000 7%,#000 93%,transparent 100%)}
#jvBulle .b-txt{position:absolute;left:0;right:0;top:0;text-align:center;font-size:20px;line-height:1.42;letter-spacing:-.01em;font-weight:300;color:#6a858d;will-change:transform}
#jvBulle .b-txt p{margin:0 0 .5em;text-wrap:balance}
#jvBulle .b-txt .dit{color:var(--fg);font-weight:400;transition:color .4s}
#jvBulle .b-txt.err .dit{color:#b23b3b}
#jvBulle .b-pts{display:flex;justify-content:center;gap:7px;padding-top:6px}
#jvBulle .b-pts i{width:7px;height:7px;border-radius:50%;background:rgb(var(--glow));animation:jvRespire 1.2s ease-in-out infinite}
#jvBulle .b-pts i:nth-child(2){animation-delay:.2s}#jvBulle .b-pts i:nth-child(3){animation-delay:.4s}
#jvBulle .h-bas{position:absolute;left:18px;right:18px;display:flex;flex-direction:column;align-items:center;gap:14px;pointer-events:auto}
#jvBulle .b-act{display:flex;flex-direction:column;align-items:center;gap:10px;width:100%;max-width:440px}
#jvBulle .b-act:empty{display:none}
#jvBulle .b-l{display:flex;align-items:center;justify-content:center;gap:8px;flex-wrap:wrap}
#jvBulle .b-chip{display:inline-flex;align-items:center;gap:7px;padding:9px 14px;border-radius:999px;background:rgba(var(--glow),.12);font-size:13px;font-weight:400;color:#135e66;line-height:1.3}
#jvBulle .b-chip.non{background:var(--faint);color:#56717a}
#jvBulle .b-prop{font-size:14px;line-height:1.4;color:var(--fg);width:100%;text-align:center}
#jvBulle .b-prop small{display:block;font-size:12px;color:#56717a;margin-bottom:2px}
#jvBulle .b-l button{min-height:44px;padding:0 18px;border-radius:999px;font-size:13px;font-weight:500;color:#56717a}
#jvBulle .b-l button.y{background:var(--fg);color:var(--bg);padding:0 22px}
#jvBulle .b-l button.g{border:1px solid #c3d3d8;background:rgba(255,255,255,.6)}
#jvBulle .h-sym{display:flex;gap:22px}
#jvBulle .h-sym button{width:52px;height:52px;border-radius:50%;display:grid;place-items:center;color:#2d4a52;background:rgba(255,255,255,.65);border:1px solid #fff;box-shadow:0 8px 24px rgba(var(--glow),.16)}
#jvBulle .h-sym button.on{background:rgb(var(--glow));color:#fff;box-shadow:0 0 0 8px rgba(var(--glow),.18),0 0 26px rgba(var(--glow),.6);animation:jvEcoute 1.4s ease-in-out infinite}
@keyframes jvRespire{0%,100%{opacity:.5;transform:scale(.85)}50%{opacity:1;transform:scale(1.15)}}
@keyframes jvEcoute{0%,100%{transform:scale(1)}50%{transform:scale(1.03)}}
#jvBulle .h-svg .n{transform-box:fill-box;transform-origin:center}
body.jv-bulle .ring{opacity:0;transform:scale(.6);transition:opacity .3s,transform .5s}
body.jv-bulle #hint,body.jv-bulle #live,body.jv-bulle #acts{opacity:0}`;
/* l'anneau : la constellation ouverte en cercle (points, liaisons voisines et croisées) */
function jvHaloSvg(){
  const n = 30, c = 170, R = 150, P = [];
  for (let i = 0; i < n; i++) { const a = 2 * Math.PI * i / n - Math.PI / 2, k = 1 + 0.025 * Math.sin(i * 2.3); P.push([c + R * Math.cos(a) * k, c + R * Math.sin(a) * k]); }
  const f = x => x.toFixed(1);
  let s = `<svg class="h-svg" aria-hidden="true" viewBox="0 0 340 340" width="100%" height="100%" style="overflow:visible"><circle class="bande" cx="170" cy="170" r="168" fill="none" stroke-width="18"/><g fill="none" stroke="rgba(var(--glow),.18)" stroke-width=".8">`;
  for (let i = 0; i < n; i += 2) { const q = P[(i + 3) % n]; s += `<line x1="${f(P[i][0])}" y1="${f(P[i][1])}" x2="${f(q[0])}" y2="${f(q[1])}"/>`; }
  s += `</g><g fill="none" stroke="rgba(var(--glow),.6)" stroke-width="1.2">`;
  for (let i = 0; i < n; i++) { const q = P[(i + 1) % n]; s += `<line class="l" x1="${f(P[i][0])}" y1="${f(P[i][1])}" x2="${f(q[0])}" y2="${f(q[1])}"/>`; }
  s += `</g><g>`;
  P.forEach((p, i) => { const r = i % 3 ? 2.2 : 3.6; s += `<g class="n"><circle class="g" cx="${f(p[0])}" cy="${f(p[1])}" r="${f(r * 2.8)}" fill="rgba(var(--glow),.16)"/><circle cx="${f(p[0])}" cy="${f(p[1])}" r="${r}" fill="${i % 3 ? "#8fd6dc" : "rgb(var(--glow))"}"/></g>`; });
  return s + `</g></svg>`;
}
const JV_SYM_GRAND = `<svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M14 4h6v6M10 20H4v-6M20 4l-7 7M4 20l7-7"/></svg>`;
const JV_SYM_MICRO = `<svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"/></svg>`;
const JV_BULLE_COCHE = `<svg aria-hidden="true" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>`;
/* l'anneau vivant : il réfléchit (une lueur tourne), il parle (les points suivent sa voix), il écoute (l'anneau suit la vôtre) */
let JV_HALO_MIC = { t: 0, v: 0 }, JV_HALO_RAF = 0, JV_DERNIER_SON = 0;
const JV_ENV = new Map();
/* le relief de sa voix, calculé à part à partir du même son (décodé hors lecture) : la lecture n'est jamais touchée */
function jvHaloSon(a){
  try {
    const src = a && a.src; if (!src || !/^data:audio/.test(src)) return;
    if (JV_ENV.has(src)) { a._env = JV_ENV.get(src); return; }
    const OAC = window.OfflineAudioContext || window.webkitOfflineAudioContext; if (!OAC) return;
    const b = atob(src.slice(src.indexOf(",") + 1)), u = new Uint8Array(b.length); for (let i = 0; i < b.length; i++) u[i] = b.charCodeAt(i);
    let fait = false;
    const ok = buf => {
      if (fait || !buf) return; fait = true;
      const d = buf.getChannelData(0), pas = Math.max(1, Math.round(buf.sampleRate * 0.04)), n = Math.ceil(d.length / pas), env = new Float32Array(n);
      let max = 0;
      for (let k = 0; k < n; k++) { let sm = 0; const f = Math.min(d.length, (k + 1) * pas); for (let i = k * pas; i < f; i++) sm += d[i] * d[i]; env[k] = Math.sqrt(sm / pas); if (env[k] > max) max = env[k]; }
      if (max > 0) for (let k = 0; k < n; k++) env[k] = Math.min(1, env[k] / (max * 0.8));
      JV_ENV.set(src, env); if (JV_ENV.size > 30) JV_ENV.delete(JV_ENV.keys().next().value);
      a._env = env;
    };
    const p = new OAC(1, 2, 22050).decodeAudioData(u.buffer, ok, () => {});
    if (p && p.then) p.then(ok, () => {});
  } catch (e) {}
}
/* le début coupé : la sortie audio (écouteurs Bluetooth surtout) se réveille sur un court silence avant la première phrase */
let JV_SILENCE = null;
function jvSilence(){
  if (JV_SILENCE) return JV_SILENCE;
  const sr = 24000, n = Math.round(sr * 0.32), buf = new ArrayBuffer(44 + n * 2), v = new DataView(buf);
  const w = (o, x) => { for (let i = 0; i < x.length; i++) v.setUint8(o + i, x.charCodeAt(i)); };
  w(0, "RIFF"); v.setUint32(4, 36 + n * 2, true); w(8, "WAVEfmt "); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
  v.setUint32(24, sr, true); v.setUint32(28, sr * 2, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true); w(36, "data"); v.setUint32(40, n * 2, true);
  let b = ""; const u = new Uint8Array(buf); for (let i = 0; i < u.length; i++) b += String.fromCharCode(u[i]);
  return (JV_SILENCE = "data:audio/wav;base64," + btoa(b));
}
function jvChauffe(){
  if (Date.now() - JV_DERNIER_SON < 3000) return Promise.resolve();   // la sortie est déjà réveillée
  return new Promise(r => {
    let fin = false; const ok = () => { if (!fin) { fin = true; r(); } };
    try { const x = jvAudioNeuf(jvSilence()); x.onended = ok; x.onerror = ok; const p = x.play(); if (p && p.catch) p.catch(ok); } catch (e) { ok(); }
    setTimeout(ok, 700);
  });
}
const jvSonVu = a => { try { a.addEventListener("playing", () => { JV_DERNIER_SON = Date.now(); }); a.addEventListener("ended", () => { JV_DERNIER_SON = Date.now(); }); } catch (e) {} };
/* le niveau de son micro (reconnaissance Google du téléphone, appli 0.3.9) ; sinon ses mots reconnus font l'affaire */
function jvHaloMic(rms){
  const v = Math.max(0, Math.min(1, ((+rms || 0) - 1) / 8));
  JV_HALO_MIC = { t: performance.now(), v };
  if (v > 0.35) { try { kickT = performance.now(); } catch (e) {} }
}
function jvHaloAnime(){
  if (JV_HALO_RAF) return;
  const N = [...document.querySelectorAll("#jvHalo .n .g")], halo = $("jvHalo"), radar = halo && halo.querySelector(".h-radar"), lv = N.map(() => 0), cvH = $("jvHaloCv");
  const t0 = performance.now();
  const tour = now => {
    const B = JV_BULLE; if (!B || !halo) { JV_HALO_RAF = 0; window.JV_NIV = 0; try { $("ring").classList.remove("parle"); } catch (e) {} return; }
    const t = now - t0, n = N.length;
    const audio = !!(JV_AUDIO && !JV_AUDIO.paused && !JV_AUDIO.ended);
    const parle = audio || !!JV_VQ.joue || (typeof JV_PARLE !== "undefined" && JV_PARLE > 0);
    const ecoute = typeof listening !== "undefined" && listening;
    const pense = !ecoute && !B.fini && !B.ph.length;
    halo.classList.toggle("pense", pense);
    let mic = 0;
    if (ecoute) {
      const r = now - JV_HALO_MIC.t < 260 ? JV_HALO_MIC.v : 0;
      const k = typeof kickT !== "undefined" ? Math.max(0, 1 - (now - kickT) / 320) : 0;
      mic = Math.max(r, k * 0.8);
    }
    halo.style.setProperty("--mic", (B.mic = (B.mic || 0) * 0.75 + mic * 0.25).toFixed(3));
    let envV = null;
    if (parle && audio && JV_AUDIO._env) { const e = JV_AUDIO._env, k = Math.floor((JV_AUDIO.currentTime || 0) / 0.04); envV = e[Math.min(e.length - 1, Math.max(0, k))] || 0; }
    // sa constellation (celle de l'accueil), qui s'élargit au rythme de sa voix
    let niv = 0;
    if (parle && !ecoute) {
      if (envV != null) niv = envV;
      else niv = Math.max(0, 0.35 + 0.32 * Math.sin(t / 110) * Math.sin(t / 370));
    }
    B.niv = (B.niv || 0) * 0.7 + niv * 0.3; window.JV_NIV = B.niv;
    const cst = typeof isConst === "function" && isConst() && typeof CV !== "undefined" && !!cvH;
    halo.classList.toggle("const", cst);
    try { $("ring").classList.toggle("parle", parle && !ecoute && !pense); } catch (e) {}
    if (cst) {
      try {
        const dpr = Math.min(3, window.devicePixelRatio || 1), W = Math.round((halo.clientWidth || 340) * dpr);
        if (cvH.width !== W) { cvH.width = W; cvH.height = W; }
        const c = cvH.getContext("2d"); c.clearRect(0, 0, W, W); c.drawImage(CV, 0, 0, CV.width, CV.height, 0, 0, W, W);
      } catch (e) {}
      JV_HALO_RAF = requestAnimationFrame(tour); return;
    }
    const tete = ((t / 1500) * 360 + 350) % 360;
    for (let i = 0; i < n; i++) {
      let v = 0;
      if (pense) { const d = (tete - i * 360 / n + 720) % 360; v = d < 100 ? 1 - d / 100 : 0; }
      else if (parle) {
        if (envV != null) v = envV * (0.6 + 0.4 * Math.sin(t / 120 + i * 1.3));
        else v = Math.max(0, 0.3 + 0.35 * Math.sin(t / 95 + i * 1.7) * Math.sin(t / 330 + i * 0.9));   // voix du téléphone : on mime
      } else if (ecoute) v = B.mic * (0.65 + 0.35 * Math.sin(t / 140 + i * 0.8));
      lv[i] = lv[i] * 0.6 + v * 0.4;
      const s = N[i].style; s.transform = `scale(${(1 + lv[i] * 1.9).toFixed(3)})`; s.opacity = (0.35 + lv[i] * 0.65).toFixed(3);
    }
    if (radar && pense) radar.style.transform = `rotate(${((t / 1500) * 360) % 360}deg)`;
    JV_HALO_RAF = requestAnimationFrame(tour);
  };
  JV_HALO_RAF = requestAnimationFrame(tour);
}
function jvBulleDom(){
  let b = $("jvBulle"); if (b) return b;
  const st = document.createElement("style"); st.id = "jvBulleCss"; st.textContent = JV_BULLE_CSS; document.head.appendChild(st);
  const v = document.createElement("div"); v.id = "jvBulleVoile"; document.body.appendChild(v);
  b = document.createElement("div"); b.id = "jvBulle"; b.setAttribute("role", "dialog");
  b.innerHTML = `<p class="h-q" id="jvBulleQ"></p><div class="h-anneau" id="jvHalo"><canvas class="h-cv" id="jvHaloCv" aria-hidden="true"></canvas><div class="h-radar" aria-hidden="true"></div>${jvHaloSvg()}<div class="h-fond" aria-hidden="true"></div><span class="h-nom" id="jvBulleNom"></span><div class="h-fen" id="jvHaloFen"><div class="b-txt" id="jvBulleTxt" aria-live="polite"></div></div></div><div class="h-bas" id="jvHaloBas"><div class="b-act" id="jvBulleAct"></div><div class="h-sym"><button id="jvBulleConv" aria-label="ouvrir la conversation en grand">${JV_SYM_GRAND}</button><button id="jvBulleMic" aria-label="répondre à la voix">${JV_SYM_MICRO}</button></div></div>`;
  document.body.appendChild(b);
  v.addEventListener("click", () => jvBulleFerme(true));
  $("jvBulleConv").addEventListener("click", e => { e.stopPropagation(); jvBulleFerme(false); openConv(); });
  $("jvBulleMic").addEventListener("click", e => { e.stopPropagation(); jvBulleMicro(); });
  $("jvBulleAct").addEventListener("click", jvBulleClic);
  $("jvHalo").addEventListener("click", () => jvBulleSursis());
  jvBulleGlisse();
  try { if (typeof TN !== "undefined" && TN && TN.addListener) TN.addListener("srNiveau", e => jvHaloMic(e && e.rms)); } catch (e) {}
  return b;
}
/* à la place de la constellation : centré sur elle, le plus grand possible */
function jvBullePlace(){
  try {
    const r = $("ring").getBoundingClientRect(), W = window.innerWidth || 390, H = window.innerHeight || 800;
    const D = Math.round(Math.max(240, Math.min(W * 0.9, 390, H * 0.5)));
    const bloc = 46 + D + 16 + 140;                                           // question, anneau, actions et symboles
    const cy = Math.max(r.top + r.height / 2, 64 + D / 2, (H - bloc) / 2 + 46 + D / 2), top = Math.round(Math.min(cy, H - D / 2 - 170) - D / 2);
    const h = $("jvHalo"); h.style.top = top + "px"; h.style.width = h.style.height = D + "px";
    $("jvBulleQ").style.top = Math.max(8, top - 46) + "px";
    $("jvBulleNom").style.top = Math.round(D * 0.15) + "px";
    const f = $("jvHaloFen"); f.style.width = Math.round(D * 0.66) + "px"; f.style.height = Math.round(D * 0.56) + "px"; f.style.top = Math.round(D * 0.24) + "px";
    $("jvHaloBas").style.top = (top + D + 16) + "px";
  } catch (e) {}
}
const jvBulleHeure = h => { const [a, b] = String(h || "").split(":"); return +a + " h" + (b && b !== "00" ? " " + b : ""); };
function jvBulleJour(d){
  const t = ymd(new Date()); if (d === t) return "aujourd'hui"; if (d === ymd(addDays(1))) return "demain";
  return new Date(d + "T12:00").toLocaleDateString("fr-FR", { weekday: "short", day: "numeric" });
}
const jvBulleDuree = t => Math.max(1400, Math.min(15000, String(t).length * 62 / (+CFG.jvRate || 1.05)));
function jvBulle(question, n0){
  const vide = { phrase(){}, dire(){}, fin(){} };
  if (typeof document === "undefined" || !document.body) return vide;
  try { jvBulleDom(); } catch (e) { return vide; }
  if (JV_BULLE) { clearTimeout(JV_BULLE.to); clearTimeout(JV_BULLE.lit); clearInterval(JV_BULLE.veille); }
  const B = JV_BULLE = { ph: [], dit: -1, muet: !(CFG.jvParle !== false && CFG.vSay !== "0"), fini: false, err: false, to: null, lit: null, n0: n0 != null ? n0 : JV.view.length, q: String(question || "").trim(), suite: false };
  $("jvBulleNom").textContent = jvEstNestor() ? "N.E.S.T.O.R." : String(jvNom()).toUpperCase();
  $("jvBulle").setAttribute("aria-label", "Réponse de " + jvNom());
  const x = $("jvBulleTxt"); x.className = "b-txt"; x.style.transition = "none"; x.style.fontSize = ""; $("jvHaloFen").classList.remove("fin"); $("jvHalo").classList.remove("fin"); x.innerHTML = `<span class="b-pts" aria-label="un instant"><i></i><i></i><i></i></span>`;
  $("jvBulleAct").innerHTML = "";
  jvBullePlace(); jvBulleQ(B);
  x.style.transform = `translateY(${Math.round($("jvHaloFen").clientHeight * 0.4)}px)`;
  document.body.classList.add("jv-bulle");
  B.veille = setInterval(() => jvBulleVeille(B), 250);
  try { jvHaloAnime(); } catch (e) {}
  B.phrase = p => { const t = jvPourVoix(p).trim(); if (!t || JV_BULLE !== B) return; B.ph.push(t); jvBullePeins(B); if (B.muet) jvBulleLecture(B); };
  B.dire = t => { B.muet = true; B.phrase(t); };
  B.fin = nv => jvBulleFin(B, nv || []);
  return B;
}
/* la ligne du haut : sa question, ou ce qu'il est en train de dire */
function jvBulleQ(B){
  const q = $("jvBulleQ"); if (!q) return;
  const live = listening ? String(($("live") && $("live").textContent) || "").trim() : "";
  q.classList.toggle("live", !!listening);
  q.textContent = listening ? (live || "je t'écoute…") : B.q ? "« " + B.q.slice(0, 160) + " »" : "";
}
/* toutes les 250 ms : l'écoute (anneau qui pulse, micro allumé, ses mots en haut) */
function jvBulleVeille(B){
  if (JV_BULLE !== B) { clearInterval(B.veille); return; }
  const ec = !!listening;
  $("jvHalo").classList.toggle("ecoute", ec); $("jvBulleMic").classList.toggle("on", ec);
  $("jvBulleMic").setAttribute("aria-label", ec ? "j'ai fini de parler" : "répondre à la voix");
  if (ec || B.ecoutait) jvBulleQ(B);
  if (B.ecoutait && !ec) { B.ecoutait = false; jvBulleRange(B); }   // il a fini (ou rien dit) : on reprend le rangement
  if (ec && !B.ecoutait) { B.ecoutait = true; clearTimeout(B.to); if (B.fini) B.to = setTimeout(() => jvBulleRange(B), 400); }
}
function jvBullePeins(B){
  if (!B || JV_BULLE !== B) return;
  const x = $("jvBulleTxt"); if (!x) return;
  x.classList.toggle("err", B.err);
  const nb = t => String(t).replace(/(\d+) h (\d{2})\b/g, "$1\u00a0h\u00a0$2").replace(/(\d+) h\b/g, "$1\u00a0h").replace(/(\d) (€|%|km|min)\b/g, "$1\u00a0$2");
  x.innerHTML = B.ph.map((t, i) => `<p class="${i <= B.dit ? "dit" : ""}">${esc(nb(t))}</p>`).join("");
  jvBulleDefile(B, false);
}
/* le générique : la phrase qui se dit monte lentement vers le centre, pendant le temps qu'elle se dit */
function jvBulleDefile(B, anime){
  const x = $("jvBulleTxt"), f = $("jvHaloFen"); if (!x || !f || B.main || B.pose) return;
  const H = f.clientHeight || 200, P = x.querySelectorAll("p");
  if (!P.length) return;
  const i = Math.min(Math.max(B.dit, -1), P.length - 1);
  let y;
  if (i < 0) y = H * 0.55 - P[0].offsetTop;                                  // en attente, juste sous le centre
  else y = H * 0.5 - (P[i].offsetTop + P[i].offsetHeight);                  // la phrase dite finit au centre
  if (anime) x.style.transition = `transform ${anime}ms linear`;
  x.style.transform = `translateY(${Math.round(y)}px)`;
}
/* la voix a fini : la réponse entière au centre si elle tient, sinon son début (le reste au doigt) */
function jvBullePose(B){
  const x = $("jvBulleTxt"), f = $("jvHaloFen"); if (!x || !f || JV_BULLE !== B) return;
  const D = ($("jvHalo") && $("jvHalo").clientWidth) || 340;
  f.style.top = Math.round(D * 0.2) + "px"; f.style.height = Math.round(D * 0.6) + "px";
  const H = f.clientHeight || 200; let T = x.scrollHeight || x.offsetHeight || 0;
  if (T > H * 0.86) { x.style.fontSize = "17px"; T = x.scrollHeight || T; }
  f.classList.add("fin"); $("jvHalo").classList.add("fin");
  const y = T <= H * 0.86 ? (H - T) / 2 : H * 0.08;
  x.style.transition = "transform .9s cubic-bezier(.2,.8,.2,1)"; x.style.transform = `translateY(${Math.round(y)}px)`; B.y = y;
}
/* glisser le doigt dans l'anneau : le texte monte ou descend */
function jvBulleGlisse(){
  const f = $("jvHaloFen"), x = $("jvBulleTxt"); let y0 = null, b0 = 0;
  const cur = () => { try { const m = getComputedStyle(x).transform; if (m && m !== "none" && typeof DOMMatrixReadOnly !== "undefined") return new DOMMatrixReadOnly(m).m42; } catch (e) {} const r = /translateY\((-?[\d.]+)px\)/.exec(x.style.transform); return r ? +r[1] : 0; };
  f.addEventListener("pointerdown", e => { if (!JV_BULLE) return; y0 = e.clientY; b0 = cur(); x.style.transition = "none"; x.style.transform = `translateY(${Math.round(b0)}px)`; JV_BULLE.main = true; jvBulleSursis(); try { f.setPointerCapture(e.pointerId); } catch (er) {} });
  f.addEventListener("pointermove", e => { if (y0 == null || !JV_BULLE) return; const H = f.clientHeight || 200, T = x.scrollHeight || 0; const y = Math.max(Math.min(H * 0.3, H - T - H * 0.3), Math.min(H * 0.3, b0 + e.clientY - y0)); x.style.transform = `translateY(${Math.round(y)}px)`; });
  const fin = () => { y0 = null; jvBulleSursis(); };
  f.addEventListener("pointerup", fin); f.addEventListener("pointercancel", fin);
}
/* la voix a commencé la phrase i (Infinity : tout est dit, ou la voix est coupée) */
function jvBulleDit(i){
  const B = JV_BULLE; if (!B || i <= B.dit) return;
  if (i === Infinity) { if (!B.muet) { B.muet = true; jvBulleLecture(B); } return; }   // la voix ne parlera pas : le générique avance seul
  B.dit = i; const P = $("jvBulleTxt").querySelectorAll("p");
  P.forEach((p, k) => p.classList.toggle("dit", k <= i));
  jvBulleDefile(B, jvBulleDuree(B.ph[i] || ""));
}
/* sans voix : le générique avance à la vitesse de lecture */
function jvBulleLecture(B){
  if (!B || JV_BULLE !== B || B.lit) return;
  const pas = () => {
    B.lit = null; if (JV_BULLE !== B) return;
    if (B.dit >= B.ph.length - 1) return;
    const i = B.dit + 1; B.dit = i;
    const P = $("jvBulleTxt").querySelectorAll("p"); P.forEach((p, k) => p.classList.toggle("dit", k <= i));
    const d = Math.max(1200, Math.min(12000, B.ph[i].length * 48));
    jvBulleDefile(B, d); B.lit = setTimeout(pas, d);
  };
  pas();
}
function jvBulleLigne(v, i){
  const q = v.date && v.heure ? jvBulleJour(v.date) + " · " + jvBulleHeure(v.heure) : "";
  const chip = (t, non) => `<span class="b-chip${non ? " non" : ""}">${non ? "" : JV_BULLE_COCHE}${esc(t)}</span>`;
  const annule = cvUndoBtn(v, i) ? `<button data-bundo="${i}">annuler</button>` : "";
  if (v.k === "maison") return v.st ? `<div class="b-l">${chip(v.st === "ok" ? "Confirmé" : v.st === "exp" ? "Expiré" : "Laissé de côté", v.st !== "ok")}</div>` : `<div class="b-l"><div class="b-prop"><small>Maison</small>${esc(String(v.t).slice(0, 220))}</div><button class="y" data-bok="${i}">Confirmer</button><button class="g" data-bno="${i}">Non</button></div>`;   // lot F
  if (v.k === "choix") return v.st ? `<div class="b-l">${chip(JV_CHOIX_FAIT[v.st])}</div>` : `<div class="b-l"><div class="b-prop"><small>Le veilleur · à trancher</small></div>${JV_CHOIX.map(c => `<button class="y" data-bvch="${c[0]}" data-bi="${i}">${c[1]}</button>`).join("")}</div>`;
  if (v.st === "non") return `<div class="b-l">${chip(v.k === "pressent" ? "à côté · noté" : v.auto ? "annulé" : "laissé de côté", true)}</div>`;
  if (v.st) {
    const lab = v.k === "rappel" ? (v.rdv ? "Rendez-vous ajouté" : "Rappel posé") + (q ? " · " + q : "")
      : v.k === "courses" ? "Liste de courses créée" + (v.t ? " · " + v.t : "")
      : v.k === "ici" ? "En passant · " + v.lieu
      : v.k === "modif" ? (v.act === "supprimer" ? "Supprimé" : v.act === "deplacer" ? "Déplacé" : v.act === "fusionner" ? "Fusionné" : "Corrigé") + " · " + v.t
      : v.k === "pressent" ? "Bien vu · noté" : v.k === "retenir" ? "Retenu" : v.k === "oublier" ? "Effacé" : v.k === "lieu" ? "Lieu ajouté · " + v.t : v.k === "vtc" ? v.st + " ouvert" : "C'est fait";
    return `<div class="b-l">${chip(lab)}${v.k === "rappel" && v.lieu ? `<button data-bwaze="${i}">Waze</button>` : ""}${annule}</div>`;
  }
  const P = v.k === "pressent" ? ["Le veilleur · pressentiment du jour", "", "Bien vu"] : v.k === "retenir" ? ["Je retiens", v.t, "Retenir"] : v.k === "oublier" ? ["J'efface de ta mémoire", v.t, "Effacer"]
    : v.k === "lieu" ? ["Lieu habituel", v.t + " · " + v.adresse, "Ajouter"] : v.k === "rappel" ? [v.rdv ? "Rendez-vous" : "Rappel", v.t + (q ? " · " + q : ""), "Ajouter"]
    : v.k === "courses" ? ["Courses", v.art.length + " article" + (v.art.length > 1 ? "s" : "") + (v.t ? " · " + v.t : ""), "Créer"]
    : v.k === "ici" ? ["En passant · " + v.lieu, v.t, "Ajouter"] : v.k === "vtc" ? ["VTC", v.t, null] : [null, v.t || "", null];
  const btn = v.k === "vtc" ? `<button class="y" data-bvtc="${i}" data-app="Uber">Uber</button><button class="y" data-bvtc="${i}" data-app="Bolt">Bolt</button>` : P[2] ? `<button class="y" data-bok="${i}">${P[2]}</button>` : `<button class="g" data-bvoir="1">voir</button>`;
  return `<div class="b-l"><div class="b-prop">${P[0] ? `<small>${esc(P[0])}</small>` : ""}${esc(String(P[1]).slice(0, 220))}</div>${btn}<button class="g" data-bno="${i}">${v.k === "retenir" ? "Non merci" : v.k === "pressent" ? "À côté" : "Non"}</button></div>`;
}
function jvBulleActions(B){
  if (!B || JV_BULLE !== B) return;
  const L = [];
  for (let i = B.n0; i < JV.view.length; i++) {
    const v = JV.view[i];
    if (v.r === "p") L.push(jvBulleLigne(v, i));
    if (v.r === "e" && v.retry) L.push(`<div class="b-l"><button class="y" data-bretry="${i}">Réessayer</button></div>`);
  }
  $("jvBulleAct").innerHTML = L.join("");
}
const jvBulleAttend = B => !!B && JV.view.slice(B.n0).some(v => v.r === "p" && !v.st);
async function jvBulleClic(e){
  const t = e.target.closest("button"); if (!t) return;
  e.stopPropagation(); const B = JV_BULLE; jvBulleSursis();
  const d = t.dataset;
  try {
    if (d.bok) await cvDecide(+d.bok, true);
    else if (d.bno) await cvDecide(+d.bno, false);
    else if (d.bvtc) await cvDecide(+d.bvtc, d.app);
    else if (d.bvch) await cvDecide(+d.bi, d.bvch);
    else if (d.bundo) await cvUndo(+d.bundo);
    else if (d.bwaze) { const v = JV.view[+d.bwaze]; if (v && v.lieu) jvWaze(v.lieu); }
    else if (d.brejoue) { if (B) { try { jvVoixDebut(); hush(); } catch (er) {} speak(jvPourVoix(B.ph.join(" "))); } return; }
    else if (d.bvoir) { jvBulleFerme(false); openConv(); return; }
    else if (d.bretry) {
      const i = +d.bretry, v = JV.view[i]; if (!v) return;
      JV.view.splice(i, 1); const u = JV.view.length && JV.view[JV.view.length - 1]; if (u && u.r === "u" && u.t === v.retry) JV.view.pop();
      jvAuCercle(v.retry).catch(() => {}); return;
    }
  } catch (err) {}
  try { await cvSave(); } catch (err) {}
  jvBulleActions(B); jvBulleRange(B);
}
function jvBulleFin(B, nv){
  if (!B || JV_BULLE !== B) return;
  B.fini = true;
  const e = nv.find(v => v.r === "e");
  if (!B.ph.length) {
    const t = nv.filter(v => v.r === "a").map(v => v.t).join(" ").trim();
    B.muet = true;
    if (t) B.phrase(t);
    else if (e) { B.err = true; B.phrase(e.t); }
    else if (!nv.some(v => v.r === "p")) B.phrase("C'est fait.");
    if (!B.ph.length) $("jvBulleTxt").innerHTML = "";
  } else if (e) { B.err = true; B.ph.push(jvPourVoix(e.t)); B.muet = true; jvBullePeins(B); jvBulleLecture(B); }
  jvBulleActions(B); jvBulleRange(B);
}
/* une question à la fin : il attend sa réponse */
const jvFinitParQuestion = B => !!B && !B.err && B.ph.length > 0 && /\?\s*[»"”)]?\s*$/.test(B.ph[B.ph.length - 1]);
/* on range quand la voix a fini (ou on écoute sa réponse), après le temps de lire */
function jvBulleRange(B){
  if (!B) return; clearTimeout(B.to);
  if (JV_BULLE !== B || !B.fini) return;
  const parle = !!JV_VQ.joue || JV_VQ.file.length > 0 || (typeof JV_PARLE !== "undefined" && JV_PARLE > 0) || !!(JV_AUDIO && !JV_AUDIO.paused && !JV_AUDIO.ended);
  const defile = !!B.lit || (B.muet && B.dit < B.ph.length - 1);
  if (parle || defile || listening) { B.to = setTimeout(() => jvBulleRange(B), 400); return; }
  if (B.dit < B.ph.length - 1) { B.dit = Infinity; jvBullePeins(B); }
  if (!B.pose) { B.pose = true; jvBullePose(B); }
  if (!B.suite && jvFinitParQuestion(B)) { B.suite = true; jvSuiteEcoute(B); B.to = setTimeout(() => jvBulleRange(B), 600); return; }
  if (B.brief && !B.rejoue) { B.rejoue = true; $("jvBulleAct").insertAdjacentHTML("beforeend", `<div class="b-l"><button class="g" data-brejoue="1">réécouter</button></div>`); }
  const n = B.ph.join(" ").length, ms = B.brief ? 120000 : jvBulleAttend(B) || B.err ? 30000 : Math.min(25000, 8000 + Math.max(0, n - 140) * 35);
  B.to = setTimeout(() => jvBulleFerme(false), ms);
}
function jvBulleSursis(){ const B = JV_BULLE; if (B && B.fini) jvBulleRange(B); }   // il la touche : le compte repart
/* le micro : sa réponse ira à Nestor, sans redire son nom */
const jvSuiteOn = () => !!JV_SUITE && typeof MIC_GEN !== "undefined" && JV_SUITE.gen === MIC_GEN && Date.now() < JV_SUITE.until;
function jvSuiteEcoute(B){
  if (B && JV_BULLE !== B) return false;
  if (typeof listening !== "undefined" && listening) { if (!jvSuiteOn()) JV_SUITE = { gen: MIC_GEN, until: Date.now() + 120000 }; return true; }
  try { if ($("ring").classList.contains("think")) return false; } catch (e) {}
  try { if (typeof jvBip === "function") jvBip(); } catch (e) {}
  const g0 = MIC_GEN;
  try { startListen({ noSpeech: jvFcOn() ? 20000 : 8000 }); } catch (e) { return false; }   // lot 94 : l'entretien lui laisse le temps de réfléchir
  if (MIC_GEN === g0) return false;   // le micro n'a pas démarré
  JV_SUITE = { gen: MIC_GEN, until: Date.now() + 120000 };   // avec Voxtral, le micro s'ouvre un instant après : sa réponse ira quand même à Nestor
  return true;
}
function jvBulleMicro(){
  const B = JV_BULLE;
  if (listening) { try { validate(); } catch (e) {} return; }   // il a fini de parler
  try { jvVoixDebut(); hush(); } catch (e) {} JV_VQ.muet = true;   // Nestor se tait pour l'écouter (hush relance la file : le silence se pose après)
  if (B) { B.suite = true; clearTimeout(B.to); }
  jvSuiteEcoute(B);
}
function jvBulleFerme(stop){
  try { setTimeout(() => { if (!listening && !typing && !JV_BULLE) { $("live").innerHTML = ""; $("acts").classList.remove("show"); $("alt").style.display = ""; } }, 400); } catch (e) {}   // v168 : ses mots ne restent pas affichés sous la constellation
  const B = JV_BULLE; if (B) { clearTimeout(B.to); clearTimeout(B.lit); clearInterval(B.veille); }
  JV_BULLE = null; window.JV_NIV = 0;
  try { document.body.classList.remove("jv-bulle"); $("ring").classList.remove("parle"); } catch (e) {}
  if (stop) {
    try { jvVoixDebut(); hush(); } catch (e) {} JV_VQ.muet = true;
    if (jvSuiteOn() && listening) { JV_SUITE = null; try { stopListen(); idle(); } catch (e) {} }
  }
  if (jvBulleAttend(B)) { try { toast("une proposition t'attend", "voir", () => openConv(), 9000); } catch (e) {} }
}
/* la mise en forme Markdown ne se lit pas : *mot*, **mot**, _mot_, `mot`, titres # (sinon la voix dit « astérisque ») */
/* lot 25 · balises d'émotion de la voix Mistral ([emotion=…], [pace=…]) : jamais affichées, jamais lues par une autre voix */
function jvSansEmo(t){ return String(t || "").replace(/\[(?:emotion|pace)=[a-z-]+\]\s*/gi, "").replace(/\[(?:e|em|emo|emot|emoti|emotio|emotion|p|pa|pac|pace)(?:=[a-z-]*)?$/i, ""); }
function jvPourVoixEmo(t){ return jvPourVoix(String(t || "").replace(/\[emotion=(?!(?:warm|calm|urgent)\])[a-z-]+\]/gi, "[emotion=warm]").replace(/\[(emotion|pace)=([a-z-]+)\]/gi, "⟦$1=$2⟧")).replace(/⟦(emotion|pace)=([a-z-]+)⟧/g, "[$1=$2]").trim(); }   // v64 : seuls le ton de fond, la mauvaise nouvelle et l'urgence
const jvSansMd = t => jvSansEmo(t).replace(/\*\*([^*]+)\*\*/g, "$1").replace(/__([^_\n]+)__/g, "$1")
  .replace(/(^|[\s(«"'’\-])[*_]([^*_\n]+)[*_](?=[\s).,;:!?»"'’\-]|$)/g, "$1$2").replace(/`([^`\n]*)`/g, "$1").replace(/^\s*#{1,6}\s+/gm, "").replace(/\*/g, "");
const jvPourVoix = t => jvSansMd(t).replace(/\b(?:[A-Z]\.\s?){3,}[A-Z]?\.?/g, m => m.replace(/[.\s]/g, "").toLowerCase() === cvNorm(jvNom()) ? jvNom() + (/\s$/.test(m) ? " " : "") : m).replace(/^\s*[-•]\s*/gm, "").replace(/https?:\/\/\S+/g, "").replace(/\s*\n+\s*/g, " ").trim().slice(0, 900);
const _jvVoxBias = voxBias;
voxBias = function(){ const r = _jvVoxBias.apply(this, arguments) || []; try { const have = new Set(r), lieux = []; jvLieux().forEach(l => { lieux.push(l.g.nom); String(l.g.alias || "").split(/[,;]/).forEach(a => lieux.push(a)); const v = /\b\d{5}\s+([A-ZÉÈÀ][\wÀ-ÿ'-]+(?:[ -][A-ZÉÈÀa-zà-ÿ'-]+){0,3})/.exec(String(l.t || "") + " " + String(l.g.adresse || "")); if (v) lieux.push(v[1]); }); [jvNom(), ...jvNoms(), ...lieux].map(n => String(n || "").trim()).filter(n => n.length > 1 && n.length < 60).forEach(n => { if (!have.has(n) && r.length < 80) { have.add(n); r.push(n); } }); } catch (e) {} return r; };

/* ---------- brief du jour ---------- */
const jvBriefFait = () => LS.get("copilote_brief", "") === ymd(new Date());
async function jvBrief(){
  if (JV.busy) return;
  LS.set("copilote_brief", ymd(new Date()));
  const nB = JV.view.length;   // lot 1 : en cas d'échec (pas de réseau…), le brief se refera plus tard
  const we = [0, 6].includes(new Date().getDay());
  let sante = ""; try { sante = await jvSantePrep(); } catch (e) {}
  // v179 : le brief se joue sur la constellation (halo), à voix haute même sans écouteurs ; muet seulement en discret ou voix coupée
  const voix = CFG.jvBriefVoix !== false && CFG.jvParle !== false && CFG.vSay !== "0" && !CFG.jvDiscret;
  const q = "Mon brief du jour." + (we ? " C'est le week-end : rien de pro." : reposA(today(), nowHM()) ? " Je suis de repos : côté pro, seulement l'urgent et l'heure fixe." : "");
  if (cvVisible()) await cvSend(q, voix ? { voix: true } : undefined);   // demandé depuis la conversation : il y reste
  else {
    const n0 = JV.view.length, B = jvBulle("Mon brief du jour", n0); B.brief = true; if (!voix) B.muet = true;
    await cvSend(q, { voix, phrase: B.phrase });
    try { idle(); } catch (e) {}
    B.fin(JV.view.slice(n0));
  }
  if (JV.view.slice(nB).some(v => v && v.r === "e")) LS.set("copilote_brief", "");
  if (sante) { JV.view.push({ r: "a", t: sante.replace(/^Santé · /, "**Santé** · "), loc: 1 }); cvPaint(); }
}

/* ---------- affichage ---------- */
const cvHtml = t => esc(t).replace(/\*\*(.+?)\*\*/g, "<b>$1</b>").replace(/(^|[\s(«"'’])[*_]([^*_\n]+)[*_](?=[\s).,;:!?»"'’]|$)/g, "$1<i>$2</i>").replace(/`([^`\n]+)`/g, "$1").replace(/^#{1,6}\s+/gm, "");
function cvStatus(t){ const e = $("cvStat"); if (e) e.textContent = t || ""; }
const cvUndoBtn = (v, i) => v.auto && (v.tid || (v.tids && v.tids.length)) ? `<button data-undo="${i}">annuler</button>` : "";
function cvPaint(){
  if (!cvVisible()) return;
  const L = $("cvList");
  if (!JV.view.length) L.innerHTML = (JV.prev && Date.now() - JV.prev.at < CV_GARDE && (JV.prev.view || []).length ? `<button class="cv-new" id="cvReprendre" style="align-self:flex-start;margin:0 0 12px">reprendre la conversation précédente</button>` : "") + `<p class="small" style="margin:0">Parle-moi de ce que tu veux : une idée à creuser, une décision, ta journée… Je m'appuie sur ta mémoire et je te dis franchement ce que j'en pense. Touche le rond pour dicter.</p>`;
  else L.innerHTML = JV.view.map((v, i) => {
    if (v.r === "u") return `<div class="cv-m u">${esc(v.t)}</div>`;
    if (v.r === "a") return `<div class="cv-m a">${cvHtml(jvSansEmo(v.t))}${CFG.jvDiag && v.ch && typeof jvDiagTxt === "function" && jvDiagTxt(v.ch) ? `<div style="font-size:11px;opacity:.6;margin-top:6px">${esc(jvDiagTxt(v.ch))}</div>` : ""}</div>`;
    if (v.r === "e") return `<div class="cv-m a cv-e">${esc(v.t)}${v.retry ? ` <button data-retry="${i}">réessayer</button>` : ""}</div>`;
    if (v.k === "maison" && typeof haCarte === "function") return haCarte(v, i);   // lot F
    if (v.k === "carnet" && typeof jhCarte === "function") return jhCarte(v, i);   // v148 : le carnet de blagues
    if (v.k === "choix") {
      const act = v.st ? `<div class="act">${JV_CHOIX_FAIT[v.st]} ✓</div>` : `<div class="act">${JV_CHOIX.map(c => `<button data-vch="${c[0]}" data-i="${i}">${c[1]}</button>`).join("")}</div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">Le veilleur · à trancher</div><div>${esc(v.t)}</div>${act}</div>`;
    }
    if (v.k === "pressent") {   // lot 36 : le pressentiment du veilleur
      const act = v.st === "ok" ? `<div class="act">bien vu, noté ✓</div>` : v.st === "non" ? `<div class="act">à côté, noté</div>` : `<div class="act"><button data-no="${i}">à côté</button><button class="y" data-ok="${i}">bien vu</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">Le veilleur · pressentiment du jour</div><div>${esc(jvSansEmo(v.t))}</div>${act}</div>`;
    }
    if (v.k === "rappel") {
      const quand = new Date(v.date + "T12:00").toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long" }) + " à " + v.heure.replace(":", "h");
      const wz = v.lieu ? `<button class="y" data-waze="${esc(v.lieu)}">Waze</button>` : "";
      const act = v.st === "ok" ? `<div class="act">${wz}<span>${v.rdv && gOn() ? "ajouté, et dans l'agenda" : "ajouté, il sonnera"} ✓</span>${cvUndoBtn(v, i)}</div>` : v.st === "non" ? `<div class="act">${v.auto ? "annulé" : "laissé de côté"}</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-ok="${i}">oui, ajouter</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">${v.rdv ? "Rendez-vous" : "Rappel"} · ${v.sp} · ${quand}</div><div>${esc(v.t)}</div>${v.lieu ? `<div class="sub">${esc(v.lieu)}</div>` : ""}${act}</div>`;
    }
    if (v.k === "modif") {
      const act = v.st === "ok" ? `<div class="act"><span>${v.act === "supprimer" ? "supprimé" : "corrigé"}${v.act !== "renommer" ? ", agenda compris" : ""} ✓</span>${cvUndoBtn(v, i)}</div>` : `<div class="act">annulé</div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">${v.act === "supprimer" ? "Supprimé" : v.act === "deplacer" ? "Déplacé" : "Renommé"} · ${v.sp}</div><div>${esc(v.t)}</div>${v.bus && v.bus.length ? `<div class="sub">rappel retiré : ${esc(v.bus.join(", "))}</div>` : ""}${act}</div>`;
    }
    if (v.k === "lieu") {
      const act = v.st === "ok" ? `<div class="act">ajouté ✓${v.label ? " · " + esc(v.label) : ""}</div>` : v.st === "non" ? `<div class="act">laissé de côté</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-ok="${i}">oui, ajouter</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">Lieu habituel · ${JV_TYPES[v.type]} · ${v.sp}</div><div>${esc(v.t)}</div><div class="sub">${esc(v.adresse)}</div>${act}</div>`;
    }
    if (v.k === "courses") {
      const g = JV_RAYONS.map(r => [r, v.art.filter(a => a.r === r).map(a => a.a)]).filter(e => e[1].length);
      const act = v.st === "ok" ? `<div class="act"><span>liste créée ✓</span>${cvUndoBtn(v, i)}</div>` : v.st === "non" ? `<div class="act">${v.auto ? "annulée" : "laissée de côté"}</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-ok="${i}">oui, crée la liste</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 6px">Courses${v.t ? " · " + esc(v.t) : ""} · ${v.art.length} article${v.art.length > 1 ? "s" : ""}</div>${g.map(([r, l]) => `<div style="margin-top:4px"><span class="sub" style="margin:0">${esc(r)} : </span>${esc(l.join(", "))}</div>`).join("")}${act}</div>`;
    }
    if (v.k === "ici") {
      const act = v.st === "ok" ? `<div class="act"><span>ajouté, je te préviens sur place ✓</span>${cvUndoBtn(v, i)}</div>` : v.st === "non" ? `<div class="act">${v.auto ? "annulé" : "laissé de côté"}</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-ok="${i}">oui, ajouter</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">En passant · ${esc(v.lieu)}</div><div>${esc(v.t)}</div>${act}</div>`;
    }
    if (v.k === "vtc") {
      const act = v.st && v.st !== "non" ? `<div class="act">${esc(v.st)} ouvert ✓</div>` : v.st === "non" ? `<div class="act">laissé de côté</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-vtc="${i}" data-app="Uber">Uber</button><button class="y" data-vtc="${i}" data-app="Bolt">Bolt</button></div>`;
      return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">En secours · VTC${v.quand ? " · " + esc(v.quand) : ""}</div><div>${esc(v.t)}</div>${act}</div>`;
    }
    const head = v.k === "retenir" ? `Je retiens${v.pin ? " (épinglé)" : ""} · ${v.d}` : "J'efface de ta mémoire";
    const act = v.st === "ok" ? `<div class="act">${v.k === "retenir" ? "retenu ✓" : "effacé ✓"}</div>` : v.st === "non" ? `<div class="act">laissé de côté</div>` : `<div class="act"><button data-no="${i}">non</button><button class="y" data-ok="${i}">${v.k === "retenir" ? "oui, retenir" : "oui, effacer"}</button></div>`;
    return `<div class="cv-p"><div class="sub" style="margin:0 0 4px">${head}</div><div>${esc(v.t)}</div>${v.why ? `<div class="sub">${esc(v.why)}</div>` : ""}${act}</div>`;
  }).join("") + `<div style="display:flex;justify-content:center;gap:22px">${JV.view.length ? `<button class="cv-new" id="cvNew">nouvelle conversation</button>` : ""}<button class="cv-new" id="cvBrief">brief du jour</button></div>`;
  const m = cvMonth();
  $("cvCost").textContent = `Claude Sonnet · ce mois : ${cvMoney(m.usd)} sur ${cvMoney(cvCap())} · ${MEM.items.size} souvenir${MEM.items.size > 1 ? "s" : ""}` + (jvChronoTxt() ? " · " + jvChronoTxt() : "") + (cvDetailConso() ? " · " + cvDetailConso() : "");
  L.querySelectorAll("[data-ok]").forEach(b => b.onclick = () => cvDecide(+b.dataset.ok, true));
  L.querySelectorAll("[data-no]").forEach(b => b.onclick = () => cvDecide(+b.dataset.no, false));
  L.querySelectorAll("[data-vtc]").forEach(b => b.onclick = () => cvDecide(+b.dataset.vtc, b.dataset.app));
  L.querySelectorAll("[data-vch]").forEach(b => b.onclick = () => cvDecide(+b.dataset.i, b.dataset.vch));
  L.querySelectorAll("[data-waze]").forEach(b => b.onclick = () => jvWaze(b.dataset.waze));
  L.querySelectorAll("[data-undo]").forEach(b => b.onclick = () => cvUndo(+b.dataset.undo));
  L.querySelectorAll("[data-retry]").forEach(b => b.onclick = () => { const v = JV.view[+b.dataset.retry]; JV.view.splice(+b.dataset.retry, 1); const u = JV.view.length && JV.view[JV.view.length - 1]; if (u && u.r === "u" && u.t === v.retry) JV.view.pop(); cvSend(v.retry); });
  const nb = $("cvNew"); if (nb) nb.onclick = () => cvNew();
  const bb = $("cvBrief"); if (bb) bb.onclick = () => jvBrief();
  requestAnimationFrame(() => { const s = $("conv"); s.scrollTop = s.scrollHeight; });
}
let MEM_F = "";   // lot A : « déposé par Claude »
function paintMem(){
  try { paintLieux(); } catch (e) {}
  try { paintProches(); } catch (e) {}
  const q = $("cvQ").value.trim();
  const all = [...MEM.items.values()].sort((a, b) => (b.p - a.p) || ((Date.parse(b.q) || 0) - (Date.parse(a.q) || 0)));
  const nCl = all.filter(i => i.s === "claude").length; if (!nCl) MEM_F = "";
  const F = $("cvMemF"); F.hidden = !nCl;
  F.innerHTML = nCl ? `<button data-f="" class="${MEM_F ? "" : "on"}">tous</button><button data-f="claude" class="${MEM_F ? "on" : ""}">déposé par Claude<i>${nCl}</i></button>` : "";
  F.querySelectorAll("[data-f]").forEach(b => b.onclick = () => { MEM_F = b.dataset.f; paintMem(); });
  let list = q ? memSearch(q, 50) : all;
  if (MEM_F === "claude") list = list.filter(i => i.s === "claude");
  const S2 = s => esc(String(s == null ? "" : s));
  const jj = d => /^\d{4}-\d{2}-\d{2}$/.test(d || "") ? d.slice(8, 10) + "/" + d.slice(5, 7) : S2(d);
  const btns = i => `<div class="sub" style="display:flex;gap:18px;margin-top:6px"><button data-pin="${i.id}">${i.p ? "désépingler" : "épingler"}</button><button data-del="${i.id}">oublier</button></div>`;
  const ligne = i => i.s === "claude" && i.cl ? `<div class="it memCl" style="padding:10px 0"><span class="dot" style="opacity:${i.p ? 1 : .45}"></span><div class="tx" style="flex:1"><div class="tt">${S2(i.cl.sujet)}</div><div class="sub"><span class="st${i.cl.statut === "terminé" ? "" : " en"}">${S2(i.cl.statut)}</span>${jj(i.cl.date)} · ${S2(i.d)}${i.p ? " · épinglé" : ""}</div><q>${S2(i.t.replace(/^Synthèse de Claude · [^:]*: /, ""))}</q>${btns(i)}</div></div>`
    : `<div class="it" style="padding:10px 0"><span class="dot" style="opacity:${i.p ? 1 : .45}"></span><div class="tx" style="flex:1"><div class="tt" style="font-size:15.5px">${S2(i.t)}</div><div class="sub">${(i.q || "").slice(0, 10)} · ${i.d}${i.p ? " · épinglé" : ""}${i.s === "conversation" ? " · vu en conversation" : i.s === "import" ? " · importé" : i.s === "claude" ? " · déposé par Claude" : ""}</div>${btns(i)}</div></div>`;
  $("cvMemList").innerHTML = list.length ? list.map(ligne).join("")
    : `<p class="small">${q ? "rien trouvé." : "Ta mémoire est vide. Ajoute ce que tu veux ci-dessous, ou parle avec Nestor : il te proposera quoi retenir."}</p>`;
  $("cvMemList").querySelectorAll("[data-del]").forEach(b => b.onclick = () => { const it = MEM.items.get(b.dataset.del); if (!it) return; if (b.dataset.sure) { const o = Object.assign({}, it); memForget([it.id]).then(() => { paintMem(); toast("oublié", "annuler", () => memRestore(o.id, o).then(paintMem), 6000); }); } else { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; b.style.color = "var(--u3)"; } });
  $("cvMemList").querySelectorAll("[data-pin]").forEach(b => b.onclick = () => memPin(b.dataset.pin).then(paintMem));
  $("cvCapIn").value = cvCap();
}
let JIMP = [];
function impRead(){ JIMP = memParse($("cvImpTxt").value); if (!JIMP.length) toast("je n'ai trouvé aucune ligne à retenir"); paintImp(); }
function paintImp(){
  const box = $("cvImpList");
  if (!JIMP.length) { box.innerHTML = ""; return; }
  const n = JIMP.filter(x => x.on).length, all = JIMP.every(x => x.on || x.dup), dups = JIMP.filter(x => x.dup).length;
  box.innerHTML = `<p class="small">${JIMP.length} ligne${JIMP.length > 1 ? "s" : ""} trouvée${JIMP.length > 1 ? "s" : ""}${dups ? ` · ${dups} déjà en mémoire (décochée${dups > 1 ? "s" : ""})` : ""}. Décoche ce que tu ne veux pas garder.</p>
    <div class="foot" style="margin-top:12px"><div class="l"><button id="cvImpAll">${all ? "tout décocher" : "tout cocher"}</button><button id="cvImpNo">annuler</button></div><button class="ok" id="cvImpOk">${n ? `retenir ${n} souvenir${n > 1 ? "s" : ""}` : "rien de coché"}</button></div>
    <div style="margin-top:8px">${JIMP.map((x, i) => `<label class="it" style="padding:9px 0;cursor:pointer"><input type="checkbox" data-i="${i}" ${x.on ? "checked" : ""} style="width:auto;margin:5px 0 0;flex:none"><div class="tx"><div class="tt" style="font-size:15px;${x.on ? "" : "color:var(--mut)"}">${esc(x.t)}</div><div class="sub">${x.d}${x.pin ? " · épinglé" : ""}${x.dup ? " · déjà en mémoire" : ""}</div></div></label>`).join("")}</div>`;
  box.querySelectorAll("input[data-i]").forEach(c => c.onchange = () => { JIMP[+c.dataset.i].on = c.checked; paintImp(); });
  $("cvImpAll").onclick = () => { JIMP.forEach(x => { x.on = !all && !x.dup; }); paintImp(); };
  $("cvImpNo").onclick = () => { JIMP = []; $("cvImpTxt").value = ""; paintImp(); };
  $("cvImpOk").onclick = async () => {
    const sel = JIMP.filter(x => x.on), b = $("cvImpOk"); if (!sel.length || !MEM.key || b.disabled) return;
    b.disabled = true; b.textContent = "je chiffre…";
    const n = await memRememberMany(sel, "import", k => { b.textContent = `je chiffre… ${k}/${sel.length}`; });
    JIMP = []; $("cvImpTxt").value = ""; paintImp(); paintMem();
    toast(`${n} souvenir${n > 1 ? "s" : ""} retenu${n > 1 ? "s" : ""}, chiffré${n > 1 ? "s" : ""} sur ton téléphone`);
  };
}
function cvTab(t){
  JV.tab = t;
  document.querySelectorAll("#cvTabs button").forEach(b => b.classList.toggle("on", b.dataset.t === t));
  $("cvChat").style.display = t === "parler" ? "" : "none";
  $("cvMem").style.display = t === "memoire" ? "" : "none";
  if (t === "memoire") paintMem(); else cvPaint();
}

/* ---------- phrase secrète ---------- */
async function cvLockUI(){
  const box = $("cvLock"); box.style.display = ""; $("cvChat").style.display = "none"; $("cvMem").style.display = "none";
  box.innerHTML = `<p class="small" style="margin-top:24px">J'ouvre ta mémoire…</p>`;
  let st = null; try { st = await memApi({ action: "etat" }); } catch (e) {}
  if (!st || !st.ok) { box.innerHTML = `<p style="margin-top:24px;line-height:1.5">Pas de réseau : je ne peux pas ouvrir ta mémoire pour l'instant.</p><div class="foot"><span></span><button class="ok" id="cvRetry">réessayer</button></div>`; $("cvRetry").onclick = cvLockUI; return; }
  const first = !st.init;
  box.innerHTML = first
    ? `<p style="margin-top:20px;font-size:18px;line-height:1.45">Choisis ta phrase secrète.</p>
       <p class="small">Elle chiffre ta mémoire sur ce téléphone : sans elle, personne ne peut la lire, ni le serveur, ni Claude. Elle ne te sera redemandée que sur un nouvel appareil. <b>Si tu la perds, ta mémoire est perdue</b> : garde-la dans ton gestionnaire de mots de passe. Plusieurs mots, au moins 14 caractères.</p>
       <input type="password" id="cvP1" placeholder="phrase secrète" autocomplete="new-password">
       <input type="password" id="cvP2" placeholder="encore une fois" autocomplete="new-password">
       <p class="small" id="cvPMsg"></p>
       <div class="foot"><span></span><button class="ok" id="cvPGo">créer ma mémoire</button></div>`
    : `<p style="margin-top:20px;font-size:18px;line-height:1.45">Ta phrase secrète</p>
       <p class="small">Pour ouvrir ta mémoire sur cet appareil. Elle reste ici, elle ne part nulle part.</p>
       <input type="password" id="cvP1" placeholder="phrase secrète" autocomplete="current-password">
       <p class="small" id="cvPMsg"></p>
       <div class="foot"><span></span><button class="ok" id="cvPGo">ouvrir</button></div>`;
  const msg = t => { $("cvPMsg").textContent = t; };
  $("cvPGo").onclick = async () => {
    const p1 = $("cvP1").value;
    if (first) {
      if (p1.trim().length < 14) return msg("Au moins 14 caractères : plusieurs mots, c'est le plus simple à retenir.");
      if (p1 !== $("cvP2").value) return msg("Les deux phrases ne sont pas identiques.");
    } else if (!p1.trim()) return msg("");
    $("cvPGo").disabled = true; msg("je fabrique la clé… (quelques secondes)");
    try {
      const sel = first ? b64e(crypto.getRandomValues(new Uint8Array(16))) : st.sel;
      const k = await memDerive(p1, sel);
      const j = await memApi(first ? { action: "init", jeton: k.tok, sel } : { action: "ouvrir", jeton: k.tok });
      if (!j.ok) { $("cvPGo").disabled = false; return msg(j.error === "phrase" ? "Ce n'est pas la bonne phrase." : j.error === "rate" ? "Trop d'essais : réessaie dans une heure." : j.error === "deja" ? "Une mémoire existe déjà : ferme et rouvre pour entrer ta phrase." : "Le serveur refuse (" + (j.error || "?") + ")."); }
      await kvSet("cle", { key: k.key, tok: k.tok });
      MEM.key = k.key; MEM.tok = k.tok;
      await memLoad();
      box.style.display = "none"; box.innerHTML = "";
      cvTab("parler"); memSync();
    } catch (e) { $("cvPGo").disabled = false; msg("Pas de réseau, réessaie."); }
  };
}


/* ===== boot ===== */
/* import de contacts par lien : …/zap/#contacts=<lignes> (rien n'est stocké en ligne) */
function importContacts(text, space){
  const sp = space || "pro";
  const cur0 = sp === SPACE ? CFG.contacts : (CFG.sp[sp] || {}).contacts || "";
  const parse = t => t.split("\n").map(l => l.trim()).filter(Boolean).map(l => {
    const parts = l.split(":").map(x => (x || "").trim()), name = parts.shift();
    const email = parts.find(p => p.includes("@")) || "", phone = parts.find(p => /^[+\d][\d .\-()]{7,}$/.test(p)) || "";
    return { name, email, phone, role: parts.filter(p => p && p !== email && p !== phone).join(" ") };
  }).filter(c => c.name);
  const all = parse(cur0); let n = 0;
  for (const c of parse(text)) {
    const full = norm(c.name), first = full.split(" ")[0];
    let e = all.find(x => norm(x.name) === full) || all.find(x => !x.name.includes(" ") && norm(x.name) === first);
    if (e) { if (!e.name.includes(" ")) e.name = c.name; if (c.email) e.email = c.email; if (c.phone && !e.phone) e.phone = c.phone; if (c.role) e.role = c.role; }
    else all.push(c);
    n++;
  }
  const out = all.map(contactLine).join("\n");
  if (sp === SPACE) { CFG.contacts = out; saveCfg(); } else { CFG.sp[sp] = Object.assign({}, CFG.sp[sp], { contacts: out }); saveCfg(); }
  return n;
}
function handleImport(){
  const h = location.hash || "";
  const m = h.match(/^#(contacts|contacts-perso)=(.+)$/); if (!m) return false;
  let txt = ""; try { txt = decodeURIComponent(m[2]); } catch (e) { return false; }
  history.replaceState(null, "", location.pathname + location.search);
  const sp = m[1] === "contacts-perso" ? "perso" : "pro";   // lot 2 (15/12) : un lien peut venir de n'importe où, rien ne change sans son oui
  setTimeout(() => toast(`importer des contacts ${sp} depuis ce lien ?`, "oui", () => { const n = importContacts(txt, sp); toast(`${n} contact${n > 1 ? "s" : ""} ${sp} ajouté${n > 1 ? "s" : ""}`); }, 15000), 400);
  return true;
}
function handleShare(){
  const p = new URLSearchParams(location.search);
  const parts = [p.get("title"), p.get("text"), p.get("url")].filter(Boolean);
  if (parts.length) { history.replaceState(null, "", location.pathname); capture(parts.join(" — "), "partage"); }
  else if (p.get("quick")) { history.replaceState(null, "", location.pathname); startListen({ auto: true }); }
  else if (p.get("fiche")) {
    history.replaceState(null, "", location.pathname);
    const sp = p.get("sp") === "perso" ? "perso" : "pro"; if (sp !== SPACE) switchSpace(sp);
    const it = S.items.find(i => i.id === p.get("fiche")); if (it) setTimeout(() => openFiche(it), 300);
  }
  else if (p.get("colis")) { history.replaceState(null, "", location.pathname); setTimeout(() => openColis(p.get("colis")), 300); }
  else if (p.get("ritual")) { history.replaceState(null, "", location.pathname); setTimeout(() => openRitual(p.get("ritual")), 300); }
  else if (p.get("task")) {
    history.replaceState(null, "", location.pathname);
    const sp = p.get("sp") === "perso" ? "perso" : "pro"; if (sp !== SPACE) switchSpace(sp);
    const it = S.items.find(i => i.id === p.get("task")); if (it) setTimeout(() => openEdit(it), 300);
  }
  else if (p.get("focus")) { history.replaceState(null, "", location.pathname); const F = LS.get("tempo_focus", null); if (F) { startFocus(F.id, F.sp); } }
  else if (p.get("waze")) { history.replaceState(null, "", location.pathname); const q = p.get("waze"); setTimeout(() => jvWaze(q), 300); }
  else if (p.get("chauffe")) { history.replaceState(null, "", location.pathname); const m = p.get("chauffe"); setTimeout(() => toast(m === "absent" ? "passer le chauffage en mode absent ?" : "remettre le chauffage sur ton planning ?", "oui", () => jvChauffeLien(m), 12000), 300); }   // lot 2 : confirmation
  else return false;
  return true;
}
if (!NATIVE && "serviceWorker" in navigator && location.protocol.startsWith("http")) navigator.serviceWorker.register("sw.js", { updateViaCache: "none" }).catch(() => {});
const autoMail = () => {
  if (CFG.msId && MS.rt) bookingsOutlook(false);
  if (SPACE === "perso" && CFG.msId && MS.rt && CFG.key && Date.now() - (S.lastMailCheck || 0) > 20 * 60000) checkMail(false);
};
/* week-end : on ouvre en perso ; lundi on repasse au boulot */
function autoSpace(){
  const t = today(), a = LS.get("tempo_autosp", {});
  if (a.day === t) return;
  if (isWE()) { if (SPACE !== "perso") switchSpace("perso"); a.we = true; }
  else if (a.we) { if (SPACE !== "pro") switchSpace("pro"); a.we = false; }
  a.day = t; LS.set("tempo_autosp", a);
}
paintSpace(); applyVisual(); try { render(); } catch (e) { console.error(e); } paintMailBtn(); paintPush();   // lot 1 : une tâche abîmée n'empêche plus le démarrage
gHandleRedirect();
autoSpace();
handleImport();
window.addEventListener("hashchange", handleImport);
/* ouvrir Jarvis = il t'écoute (réglage), sauf si on revient d'une action ou qu'une fenêtre est ouverte */
var DEBRIEF_AT = 0;
const autoListenOK = () => Date.now() - DEBRIEF_AT > 8000 && CFG.vAuto && !listening && !typing && !S.pendingAck && !FOC && !document.querySelector(".sheet.show") && !$("ring").classList.contains("think");
msHandleRedirect().then(was => {
  if (!was) {
    const had = handleShare(); autoMail();
    if (!had) { const F = LS.get("tempo_focus", null); if (F && F.end > Date.now()) startFocus(F.id, F.sp); else if (autoListenOK()) setTimeout(() => { if (autoListenOK()) startListen({ auto: true, noSpeech: 7000 }); }, 350); else setTimeout(autoRitual, 900); }
  }
  paintMailBtn(); if (NATIVE) syncReminders();
  pullInbox();
});
checkReminders();
setInterval(() => { checkReminders(); if (!listening && !typing && !cur) render(); pullInbox(); }, 60000);
let hiddenAt = 0, isAway = false;
function onHidden(){
  if (isAway) return; isAway = true;
  hiddenAt = Date.now();
  /* tu quittes Jarvis en pleine dictée : on envoie ce qui a été dit, sinon on coupe le micro */
  if (listening && !typing) { if ((VOICE && VOICE.spoke) || (!VOICE && (finalTxt || interim))) validate(); else { stopListen(); idle(); } }
  MIC_GEN++; if (NATIVE) tn("srCancel"); screenOn(false);   // une écoute qui démarrait est annulée, la reconnaissance Google est rendue
  hush();
}
function onVisible(){
  if (!isAway) return; isAway = false;
  const away = hiddenAt ? Date.now() - hiddenAt : 0, wantAuto = away > 45000 && autoListenOK();
  autoSpace(); render(); checkReminders(); autoMail(); askAck(); pullInbox(); if (CFG.gmail) gmailColis(false);
  try { if (MEM.tok) depSync(); } catch (e) {}   // lot A : les synthèses déposées par Claude
  if (wantAuto) setTimeout(() => { if (autoListenOK()) startListen({ auto: true, noSpeech: 7000 }); }, 300);
  else setTimeout(autoRitual, 700);
}
document.addEventListener("visibilitychange", () => { if (document.hidden) onHidden(); else onVisible(); });

/* ===== APPLI ANDROID : liens copilote://, partage, notifications touchées, bouton retour, mises à jour ===== */
async function paintApp(){
  if (NATIVE) {
    const r = (await tn("info")) || {};
    $("appState").textContent = `Appli ${r.versionName || ""} · Nestor v${TEMPO_BUILD}${r.web ? " (mis à jour)" : ""}. Les nouveautés de l'écran arrivent toutes seules ; quand l'appli elle-même change, Nestor te propose de l'installer.`;
    $("appGet").style.display = "none"; $("appUpd").style.display = ""; $("appUpd").textContent = "chercher une mise à jour";
    return;
  }
  $("appState").textContent = "Nestor existe en vraie appli Android : widget, réveils, appels manqués et messages lus directement, rappels même sans réseau. Une fois l'appli installée, coupe ici les rappels de Chrome pour ne pas les recevoir en double.";
  $("appGet").style.display = ""; $("appUpd").style.display = ""; $("appUpd").textContent = "couper les rappels ici";
}
$("appGet").onclick = () => { location.href = APK_URL; toast("téléchargement de Nestor… ouvre-le depuis la notification", "", null, 8000); };
$("appUpd").onclick = async () => {
  if (NATIVE) { webUpdate(true); return; }
  LS.set("tempo_push", false); paintPush();
  toast("rappels coupés dans Chrome · l'appli prend le relais");
};
/* l'intérieur de l'appli se met à jour tout seul (version.json), l'appli elle-même quand il faut */
async function webUpdate(manual){
  if (!NATIVE) return;
  const info = (await tn("webReady")) || {};
  let v = null; try { v = await (await fetch(PWA_URL + "version.json?t=" + Date.now(), { cache: "no-store" })).json(); } catch (e) {}
  if (!v) { if (manual) toast("pas de réseau"); return; }
  /* d'abord l'intérieur (si l'appli installée le supporte), puis on propose la nouvelle appli au démarrage suivant */
  if (v.build > TEMPO_BUILD && (info.native || 0) >= (v.minNative || 0)) {
    const go = () => { if (listening || typing || document.querySelector(".sheet.show") || $("ring").classList.contains("think")) { setTimeout(go, 20000); return; } toast("mise à jour de Nestor…"); Promise.resolve(TN && TN.updateWeb({ base: PWA_URL, files: ["index.html", "bulle.html"], version: String(v.build) })).catch(e => { if (/signature|empreinte/.test(String((e && e.message) || e))) toast("mise à jour refusée : elle n'est pas signée par Nestor", "", null, 9000); }); };
    go(); return;
  }
  if (v.apk && (info.native || 0) < v.apk && (manual || LS.get("tempo_apkask", "") !== today())) {
    LS.set("tempo_apkask", today()); toast("nouvelle version de l'appli", "installer", () => tn("openUrl", { url: APK_URL }), 12000); return;
  }
  if (manual) toast("Nestor est à jour ✓");
}
/* audit, lot 1 (13/12/2026) : un lien copilote://ouvrir peut venir de n'importe quelle appli ou page web. Jamais de texte à ranger
   par là (le partage Android a son propre chemin) ; le chauffage demande une confirmation. Tâches, fiches, colis : ça ne fait qu'ouvrir. */
function openInternal(url){ try {
  const u = new URL(url || "./", location.href); ["text", "title", "url"].forEach(k => u.searchParams.delete(k));
  const ch = u.searchParams.get("chauffe");
  if (ch) { u.searchParams.delete("chauffe"); setTimeout(() => toast(ch === "absent" ? "passer le chauffage en mode absent ?" : "remettre le chauffage sur ton planning ?", "oui", () => jvChauffeLien(ch), 12000), 400); }
  history.replaceState(null, "", location.pathname + u.search); handleShare(); } catch (e) {} }
function appUrl(url){
  let u; try { u = new URL(url); } catch (e) { return; }
  const what = (u.host || u.pathname.replace(/^\/+/, "")).toLowerCase();
  if (what === "ecoute") { if (FOC) return; hide(); if (!listening && !typing) setTimeout(() => startListen({ auto: true, noSpeech: 8000 }), 250); }
  else if (what === "gauth") { if ((u.searchParams.get("state") || "").startsWith("nsa_")) jvNetFinir(u.searchParams); else gFinish(u.searchParams); }
  else if (what === "msauth") msFinish(u.searchParams);
  else if (what === "google") { CFG.gmail = true; saveCfg(); LS.set("copilote_msg_mails_retour", Date.now()); setTimeout(() => gLogin(), 500); }   // lot 74 : depuis Messages
  else if (what === "debrief") l2Debrief(+u.searchParams.get("t"));   // lot 2 : rien d'autre que l'heure de fin de l'appel
  else if (what === "ouvrir") openInternal(u.searchParams.get("u") || "./");
}
if (NATIVE) {
  document.body.classList.add("native");
  CAPP.addListener("appUrlOpen", d => d && d.url && appUrl(d.url));
  CAPP.getLaunchUrl().then(d => { if (d && d.url && sessionStorage.getItem("tempo_launch") !== d.url) { sessionStorage.setItem("tempo_launch", d.url); appUrl(d.url); } }).catch(() => {});
  CAPP.addListener("appStateChange", st => st && st.isActive ? onVisible() : onHidden());
  CAPP.addListener("backButton", () => {
    if (FOC) return;
    if (document.querySelector(".sheet.show")) { hide(); return; }
    if (document.body.classList.contains("tiroir-ouvert")) { tiroirFerme(); return; }
    if (listening || typing) { stopListen(); idle(); return; }
    CAPP.minimizeApp();
  });
  TN.addListener("shared", d => { if (d && d.text) capture(d.text, "partage"); });
  TN.addListener("repFile", () => { try { repFile(); } catch (e) {} });   // lot 69 : une tâche ou un rappel noté dans Messages
  TN.addListener("assistant", d => { try { if (typeof jvAssistant === "function") jvAssistant(d || {}); } catch (e) {} });   // lot 21 : appui long sur l'écouteur, assistant du téléphone
  if (LN) LN.addListener("localNotificationActionPerformed", a => { if (a && ["fait", "reporter", "cote"].includes(a.actionId)) return; openInternal(a && a.notification && a.notification.extra && a.notification.extra.url); });   // lot 60 : les boutons ont leur propre traitement
  setTimeout(webUpdate, 1500);
  /* et à chaque retour dans l'appli (au plus une fois tous les 10 min) : plus besoin de la fermer pour se mettre à jour */
  let updLast = Date.now();
  document.addEventListener("visibilitychange", () => { if (!document.hidden && Date.now() - updLast > 10 * 60000) { updLast = Date.now(); setTimeout(webUpdate, 1500); } });
  tn("info").then(r => { NV = (r && r.native) || 0; if (NV >= 3) watchInit(); });
}
if (CFG.gmail) setTimeout(() => gmailColis(false), 4000);

/* ===================================================================================================
   Jarvis — lot c : mémoire chiffrée + conversation (Claude Sonnet)
   - La phrase secrète ne quitte jamais le téléphone. Elle donne la clé de chiffrement (gardée ici,
     non exportable) et un jeton d'accès au serveur, qui ne voit que du chiffré.
   - La recherche dans la mémoire se fait ici ; seuls les souvenirs utiles à la question partent chez Claude.
   - Claude propose de retenir ou d'oublier ; rien n'est gardé ni effacé sans ton OK.
   =================================================================================================== */
const M_FN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-memoire";
const CV_MODEL = "claude-sonnet-5-5";
const CV_PRICE = { in: 2, cw: 2.5, cw1h: 4, cr: 0.10, out: 10 };   // $ par million de jetons, tarif Anthropic de Claude Sonnet 5.5 (nov. 2026)
const CV_HIST = 13;                                       // messages gardés dans la conversation envoyée (6 échanges + la question)
const CV_PAUSE = 30 * 60e3, CV_GARDE = 24 * 3600e3;      // 30 min sans échange : écran vierge ; l'ancienne reste 24 h à reprendre
const TE = new TextEncoder(), TD = new TextDecoder();
const cvVisible = () => { const e = document.getElementById("conv"); return !!(e && e.classList.contains("show")); };
const MEM = { key: null, tok: null, items: new Map(), jrn: new Map(), mo: new Map(), last: "1970-01-01T00:00:00Z", busy: false, again: false };
const JV = { tab: "parler", msgs: [], view: [], notes: [], at: 0, busy: false, loaded: false };

/* ---------- petits outils ---------- */
const b64e = u8 => { let s = ""; for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000)); return btoa(s); };
const b64d = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
const b64url = u8 => b64e(u8).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const uuid4 = () => (crypto.randomUUID ? crypto.randomUUID() : ([1e7] + -1e3 + -4e3 + -8e3 + -1e11).replace(/[018]/g, c => (c ^ crypto.getRandomValues(new Uint8Array(1))[0] & 15 >> c / 4).toString(16)));
const idbReq = r => new Promise((res, rej) => { r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
let IDBP = null;
function idb(){
  return IDBP || (IDBP = new Promise((res, rej) => {
    const r = indexedDB.open("copilote", 1);
    r.onupgradeneeded = () => { const d = r.result; if (!d.objectStoreNames.contains("kv")) d.createObjectStore("kv"); if (!d.objectStoreNames.contains("rows")) d.createObjectStore("rows", { keyPath: "id" }); };
    r.onsuccess = () => res(r.result); r.onerror = () => { IDBP = null; rej(r.error); };
  }));
}
async function kvGet(k){ const d = await idb(); return idbReq(d.transaction("kv").objectStore("kv").get(k)); }
async function kvSet(k, v){ const d = await idb(); return idbReq(d.transaction("kv", "readwrite").objectStore("kv").put(v, k)); }
async function kvDel(k){ const d = await idb(); return idbReq(d.transaction("kv", "readwrite").objectStore("kv").delete(k)); }
async function rowsAll(){ const d = await idb(); return idbReq(d.transaction("rows").objectStore("rows").getAll()); }
async function rowsDo(fn){ const d = await idb(); const t = d.transaction("rows", "readwrite"); fn(t.objectStore("rows")); return new Promise((res, rej) => { t.oncomplete = () => res(); t.onerror = () => rej(t.error); }); }
const rowsPut = list => rowsDo(s => list.forEach(r => s.put(r)));
const rowsDel = ids => rowsDo(s => ids.forEach(id => s.delete(id)));

/* ---------- chiffrement ---------- */
async function memDerive(pass, sel){
  const base = await crypto.subtle.importKey("raw", TE.encode(pass.normalize("NFC").trim()), "PBKDF2", false, ["deriveBits"]);
  const bits = new Uint8Array(await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: b64d(sel), iterations: 600000 }, base, 512));
  const key = await crypto.subtle.importKey("raw", bits.slice(0, 32), { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
  const tok = b64url(bits.slice(32)); bits.fill(0);
  return { key, tok };
}
async function memSeal(id, obj, key){
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv, additionalData: TE.encode(id) }, key || MEM.key, TE.encode(JSON.stringify(obj))));
  return { id, iv: b64e(iv), ct: b64e(ct) };
}
async function memOpenRow(r, key){
  const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: b64d(r.iv), additionalData: TE.encode(r.id) }, key || MEM.key, b64d(r.ct));
  return JSON.parse(TD.decode(pt));
}
async function memApi(body){
  const r = await fetch(M_FN, { method: "POST", headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(body) });
  let j = null; try { j = await r.json(); } catch (e) {}
  if (!j) throw new Error("réseau");
  return j;
}

/* ---------- mémoire : ouverture, synchro, retenir, oublier ---------- */
async function memUnlock(){
  if (MEM.key) return true;
  // v161 : sur iPad, la base du navigateur peut refuser au lancement de l'appli : on réessaie avant de renoncer, et on garde la raison
  let saved = null; window.__keyErr = "";
  for (let n = 0; n < 4; n++) {
    try { saved = await kvGet("cle"); window.__keyErr = saved ? "" : "clé absente du stockage"; break; }
    catch (e) { window.__keyErr = "stockage : " + ((e && (e.name || e.message)) || "erreur"); await new Promise(r => setTimeout(r, 500 * (n + 1))); }
  }
  try { if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {}); } catch (e) {}   // demande à iOS de ne pas vider le stockage
  if (!saved || !saved.key || !saved.tok) return false;
  MEM.key = saved.key; MEM.tok = saved.tok;
  await memLoad();
  return true;
}
async function memLoad(){
  MEM.items.clear();
  try { MEM.last = (await kvGet("last")) || "1970-01-01T00:00:00Z"; } catch (e) {}
  MEM.jrn.clear(); MEM.mo.clear();
  for (const r of await rowsAll().catch(() => [])) { try { memPlace(r.id, await memOpenRow(r)); } catch (e) {} }
  await cvLoad();
  jrnFlush();
}
async function memLock(){
  MEM.key = null; MEM.tok = null; MEM.items.clear(); MEM.jrn.clear(); MEM.mo.clear(); MEM.last = "1970-01-01T00:00:00Z";
  JV.msgs = []; JV.view = []; JV.loaded = false;
  try { await kvDel("cle"); await kvDel("last"); await kvDel("conv"); await rowsDo(s => s.clear()); } catch (e) {}
}
async function memQueue(){ let q = null; try { q = await kvGet("file"); } catch (e) {} return q && Array.isArray(q.w) ? q : { w: [], o: [] }; }
// la file d'envoi n'est modifiée que par un seul à la fois (sinon un ajout pendant une synchro peut se perdre)
let MEMQ = Promise.resolve();
function memQ(fn){ const p = MEMQ.then(async () => { const q = await memQueue(); await fn(q); await kvSet("file", q); }); MEMQ = p.catch(() => {}); return p; }
async function memSync(){
  if (!MEM.tok) return;
  if (MEM.busy) { MEM.again = true; return; }
  MEM.busy = true; MEM.again = false;
  try {
    let q = null; await memQ(x => { q = { w: [...x.w], o: [...x.o] }; });
    const sent = new Map();   // id → iv envoyé : ce qui a changé pendant l'envoi reste dans la file
    if (q.w.length) {
      const want = new Set(q.w), rows = (await rowsAll()).filter(r => want.has(r.id) && r.ct);
      rows.forEach(r => sent.set(r.id, r.iv));
      for (let i = 0; i < rows.length; i += 100) {   // par paquets : le serveur en prend 200 au plus par envoi
        const j = await memApi({ action: "ecrire", jeton: MEM.tok, items: rows.slice(i, i + 100).map(r => ({ id: r.id, iv: r.iv, ct: r.ct })) }); if (!j.ok) throw j;
      }
    }
    for (let i = 0; i < q.o.length; i += 100) { const j = await memApi({ action: "oublier", jeton: MEM.tok, ids: q.o.slice(i, i + 100) }); if (!j.ok) throw j; }
    const ivNow = new Map(sent.size ? (await rowsAll()).map(r => [r.id, r.iv]) : []);
    await memQ(q2 => { q2.w = [...new Set(q2.w.filter(id => !q.w.includes(id) || (sent.has(id) && ivNow.get(id) !== sent.get(id))))]; q2.o = q2.o.filter(id => !q.o.includes(id)); });   // ce qui a été ajouté ou modifié pendant l'envoi reste dans la file
    for (let n = 0, plus = true; plus && n < 10; n++) {
      const j = await memApi({ action: "liste", jeton: MEM.tok, depuis: MEM.last });
      if (!j.ok) { if (j.error === "phrase") { await memLock(); if (cvVisible()) cvLockUI(); } throw j; }
      const put = [], del = [], pend = new Set((await memQueue()).w);   // modifié ici et pas encore envoyé : la version locale gagne
      for (const r of j.rows) {
        if (!r.supprime && pend.has(r.id)) { MEM.last = r.maj; continue; }
        if (r.supprime) { del.push(r.id); MEM.items.delete(r.id); MEM.jrn.delete(r.id); MEM.mo.delete(r.id); }
        else { try { memPlace(r.id, await memOpenRow(r)); put.push({ id: r.id, iv: r.iv, ct: r.ct }); } catch (e) {} }
        MEM.last = r.maj;
      }
      if (put.length) await rowsPut(put);
      if (del.length) await rowsDel(del);
      await kvSet("last", MEM.last);
      plus = !!j.plus;
    }
  } catch (e) { window.__memErr = (e && (e.error || e.message)) || "erreur"; /* hors ligne ou serveur indisponible : la file attend, on réessaiera */
    try { if (e && e.error) memRefus(e.error); } catch (er) {} }
  window.__memFin = Date.now();
  MEM.busy = false;
  if (regVu("memoire")) paintMem();
  if (MEM.again) memSync(); else depSync();
}
async function memRemember(t, d, pin, src){
  const id = uuid4(), o = { t: String(t).trim().slice(0, 2000), d: d === "pro" ? "pro" : "perso", p: !!pin, q: new Date().toISOString(), s: src || "main" };
  await rowsPut([await memSeal(id, o)]);
  MEM.items.set(id, Object.assign(o, { id }));
  await memQ(q => { q.w.push(id); });
  memSync();
  return id;
}
async function memRememberMany(list, src, onStep){
  const now = new Date().toISOString(), rows = [], ids = [];
  for (let i = 0; i < list.length; i++) {
    const x = list[i], id = uuid4(), o = { t: String(x.t).trim().slice(0, 2000), d: x.d === "pro" ? "pro" : "perso", p: !!x.pin, q: now, s: src || "import" };
    if (x.g) o.g = x.g;
    if (x.an) o.an = x.an;
    if (x.cad) o.cad = x.cad;
    if (x.pe) o.pe = x.pe;
    if (x.po) o.po = x.po;
    rows.push(await memSeal(id, o)); MEM.items.set(id, Object.assign(o, { id })); ids.push(id);
    if (onStep && (i % 10 === 9 || i === list.length - 1)) onStep(i + 1);
  }
  await rowsPut(rows);
  await memQ(q => { q.w.push(...ids); });
  memSync();
  return ids.length;
}
/* une liste collée ou un fichier .txt : une ligne « - … » = un souvenir ; repères (pro) (perso) [épingle] */
function memParse(txt){
  const lines = String(txt || "").replace(/\r/g, "").split("\n");
  let out = lines.filter(l => /^\s*[-•*]\s+/.test(l)).map(l => l.replace(/^\s*[-•*]\s+/, ""));
  if (!out.length) out = lines.map(l => l.trim()).filter(l => l.length >= 12 && !/^(=|#|bloc\b|retiens\b)/i.test(l));
  const key = t => cvNorm(t).replace(/\s+/g, " ").trim();
  const seen = new Set([...MEM.items.values()].map(i => key(i.t)));
  const res = [];
  for (const l of out) {
    let t = l, pin = false, d = "perso";
    if (/\[\s*[ée]pingl[ée]s?\s*\]/i.test(t)) { pin = true; t = t.replace(/\[\s*[ée]pingl[ée]s?\s*\]/ig, ""); }
    const m = t.match(/\((pro|perso)\)/i); if (m) { d = m[1].toLowerCase(); t = t.replace(m[0], ""); }
    t = t.replace(/\s+/g, " ").trim();
    if (t.length < 3) continue;
    const k = key(t), dup = seen.has(k); seen.add(k);
    res.push({ t, d, pin, dup, on: !dup });
  }
  return res.slice(0, 1000);
}
async function memForget(ids){
  ids = ids.filter(id => MEM.items.has(id));
  if (!ids.length) return;
  ids.forEach(id => MEM.items.delete(id));
  await rowsDel(ids);
  await memQ(q => { q.w = q.w.filter(id => !ids.includes(id)); q.o.push(...ids); });
  memSync();
}
async function memPin(id){
  const it = MEM.items.get(id); if (!it) return;
  const o = Object.assign({}, it, { p: !it.p }); delete o.id;   // épingler garde la fiche, l'anniversaire et l'idée cadeau
  await rowsPut([await memSeal(id, o)]);
  MEM.items.set(id, Object.assign(o, { id }));
  await memQ(q => { if (!q.w.includes(id)) q.w.push(id); });
  memSync();
}

/* ---------- journal chiffré de ses retours : « c'est fait », « pas pertinent », règles, corrections d'espace ----------
   Un objet par jour { k: "jrn", j, n, e: [...] }, chiffré et synchronisé comme un souvenir, mais rangé à part (MEM.jrn) :
   jamais dans la recherche, chez Claude, la liste, les comptes ni « oublier ». Nouvelle part avant ~12 ko (le serveur
   refuse plus de 24000 caractères chiffrés). Sans mémoire ouverte, les entrées attendent (au plus 300) puis partent. */
const JRN_MAX = 12000, JRN_ATT = "copilote_jrn_att";
let JRNQ = Promise.resolve();
/* lot B : la fiche profil, les propositions du mémorialiste, la trace des refus et les souvenirs archivés vivent à part (MEM.mo) */
const MO_K = new Set(["profil", "memo", "refus", "archive", "skill", "lexique", "veille", "veillesuj", "maison", "humour"]);   // v148 : le répertoire d'humour   // lot C ; lot F : la liste blanche de la maison : skills, lexique, carnet de veille et ses sujets
function memPlace(id, o){
  if (o && o.k === "etat") { MEM.items.delete(id); MEM.jrn.delete(id); MEM.mo.delete(id); (MEM.etat || (MEM.etat = new Map())).set(id, o); }   // v157 : état des tâches/colis pour l'écran maison, pas un souvenir
  else if (o && o.k === "ordre") { MEM.items.delete(id); MEM.jrn.delete(id); MEM.mo.delete(id); (MEM.ordres || (MEM.ordres = new Map())).set(id, o); }   // v163 : un changement fait sur l'écran maison, pour le téléphone
  else if (o && o.k === "jrn") { MEM.items.delete(id); MEM.mo.delete(id); MEM.jrn.set(id, Object.assign(o, { id })); }
  else if (o && MO_K.has(o.k)) { MEM.items.delete(id); MEM.jrn.delete(id); MEM.mo.set(id, Object.assign(o, { id })); }
  else { MEM.jrn.delete(id); MEM.mo.delete(id); MEM.items.set(id, Object.assign(o, { id })); }
}
const jrnSrc = it => String((it && (it.convApp || (it.mail ? "mail" : "") || it.src)) || "tache").toLowerCase();
function jrnAdd(type, info){
  try {
    const i = info || {}, cut = (s, n) => String(s == null ? "" : s).replace(/\s+/g, " ").trim().slice(0, n);
    const e = { t: Date.now(), ty: cut(type, 24) || "?" };
    const so = cut(i.src, 20), r = cut(i.raison, 60), x = cut(i.x, 160);
    if (so) e.so = so; if (i.sp === "pro" || i.sp === "perso") e.sp = i.sp; if (r) e.r = r; if (x) e.x = x;
    const id = cut(i.id, 40), av = cut(i.av, 20), ap = cut(i.ap, 20), or = cut(i.or, 20);   // lot 3 : quoi, avant → après, d'où vient la tâche
    if (id) e.id = id; if (av) e.av = av; if (ap) e.ap = ap; if (or) e.or = or; if (+i.n > 0) e.n = +i.n;
    LS.set(JRN_ATT, (LS.get(JRN_ATT, []) || []).concat([e]).slice(-300));
    jrnFlush();
  } catch (e) {}
}
function jrnFlush(){ JRNQ = JRNQ.then(jrnVide).catch(() => {}); return JRNQ; }
async function jrnVide(){
  if (!MEM.key) return;
  const att = LS.get(JRN_ATT, []) || []; if (!att.length) return;
  const parts = new Map(), taille = o => TE.encode(JSON.stringify(o)).length;
  for (const e of att) {
    const j = ymd(new Date(e.t || Date.now()));
    const aMoi = o => o.j === j && (o.dv || "") === DEVICE;   // lot 3 : une ligne par jour ET par appareil (les anciennes, sans appareil, ne sont plus réécrites)
    let cur = [...parts.values()].filter(aMoi).sort((a, b) => b.n - a.n)[0];
    if (!cur) { const m = [...MEM.jrn.values()].filter(aMoi).sort((a, b) => b.n - a.n)[0]; if (m) { cur = JSON.parse(JSON.stringify(m)); parts.set(m.id, cur); } }
    if (!cur || taille(cur) + taille(e) + 1 > JRN_MAX) { const n = cur ? cur.n + 1 : 0; cur = { id: uuid4(), k: "jrn", j, dv: DEVICE, n, e: [] }; parts.set(cur.id, cur); }
    cur.e.push(e);
  }
  const rows = [];
  for (const o of parts.values()) { const c = Object.assign({}, o); delete c.id; rows.push(await memSeal(o.id, c)); }
  await rowsPut(rows);
  parts.forEach(o => MEM.jrn.set(o.id, o));
  LS.set(JRN_ATT, (LS.get(JRN_ATT, []) || []).slice(att.length));
  await memQ(q => { parts.forEach((o, id) => { if (!q.w.includes(id)) q.w.push(id); }); });
  memSync();
}

/* ---------- lot A · boîte de dépôt chiffrée : Claude (ailleurs) → Nestor ----------
   Le téléphone garde une clé privée RSA (non exportable, dans IndexedDB) et publie la clé publique. Un assistant extérieur
   y chiffre ses synthèses (outils/depot) ; le serveur ne voit que du chiffré. À chaque synchro : vérifier, déchiffrer,
   ranger en souvenir (s: "claude", un seul par sujet, mis à jour sur place si la révision est plus récente), puis seulement
   demander au serveur d'effacer le dépôt. Le contenu est une DONNÉE : il devient du texte de mémoire, jamais une consigne. */
const D_FN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-depot";
const DEP = { busy: false, at: 0, kp: null, pub: false };
const DEP_SU = /^[A-Za-z0-9._-]{1,80}$/;
/* le lecteur de l'enveloppe (outils/depot/envelope.md) : RSA-OAEP-SHA256 enveloppe une clé AES-256-GCM tirée au hasard */
const DEPOT = (() => {
  const subtle = crypto.subtle, ALG = { name: "RSA-OAEP", hash: "SHA-256" };
  const d64 = s => { if (typeof s !== "string" || !/^[A-Za-z0-9_-]*$/.test(s)) throw new Error("base64url"); const b = atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4)); return Uint8Array.from(b, c => c.charCodeAt(0)); };
  const kidOf = async spki => b64url(new Uint8Array((await subtle.digest("SHA-256", spki)).slice(0, 16)));
  async function paire(){   // clé privée NON exportable ; la publique l'est toujours
    const kp = await subtle.generateKey(Object.assign({}, ALG, { modulusLength: 3072, publicExponent: new Uint8Array([1, 0, 1]) }), false, ["encrypt", "decrypt"]);
    return { kid: await kidOf(await subtle.exportKey("spki", kp.publicKey)), priv: kp.privateKey, jwk: await subtle.exportKey("jwk", kp.publicKey) };
  }
  async function ouvre(env, cles){
    if (!env || env.v !== 1 || env.alg !== "RSA-OAEP-256+A256GCM") throw new Error("enveloppe");
    for (const f of ["kid", "id", "subject"]) if (typeof env[f] !== "string" || !env[f]) throw new Error(f);
    if (!Number.isInteger(env.rev) || env.rev < 1) throw new Error("rev");
    const priv = cles[env.kid]; if (!priv) throw new Error("kid");
    const iv = d64(env.iv); if (iv.length !== 12) throw new Error("iv");
    const brut = await subtle.decrypt(ALG, priv, d64(env.ek));
    const cek = await subtle.importKey("raw", brut, "AES-GCM", false, ["decrypt"]); new Uint8Array(brut).fill(0);
    const aad = TE.encode(`depot|v${env.v}|${env.kid}|${env.id}|${env.subject}|${env.rev}`);
    const pt = await subtle.decrypt({ name: "AES-GCM", iv, additionalData: aad, tagLength: 128 }, cek, d64(env.ct));
    const rec = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(pt));
    if (!rec || rec.subject !== env.subject || rec.rev !== env.rev) throw new Error("entête");
    return rec;
  }
  return { paire, ouvre };
})();
async function depCles(){
  if (DEP.kp) return DEP.kp;
  let K = null; try { K = await kvGet("depot_cles"); } catch (e) {}
  if (!K || !K.cur || !K.cles || !K.cles[K.cur]) {
    const p = await DEPOT.paire();
    K = { cur: p.kid, cles: Object.assign({}, (K && K.cles) || {}, { [p.kid]: p.priv }), pub: { [p.kid]: p.jwk }, publie: "" };
    await kvSet("depot_cles", K);
    try { if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {}); } catch (e) {}   // que le téléphone ne vide pas IndexedDB
  }
  return (DEP.kp = K);
}
async function depApi(body){
  const ctl = new AbortController(), to = setTimeout(() => ctl.abort(), 15000);
  try {
    const r = await fetch(D_FN, { method: "POST", signal: ctl.signal, headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(body) });
    let j = null; try { j = await r.json(); } catch (e) {}
    return j || {};
  } finally { clearTimeout(to); }
}
/* une synthèse (déposée ou partagée) → des champs propres : texte simple, courts, sans caractères de contrôle */
const depNet = (v, n) => (typeof v === "string" || typeof v === "number" ? String(v) : "").replace(/[\u0000-\u001f\u007f-\u009f​-‏‪-‮⁦-⁩-]/g, " ").replace(/\s+/g, " ").trim().slice(0, n);
function depChamps(rec){
  const cut = depNet;
  const su = String(rec.subject || ""), rev = rec.rev;
  if (!DEP_SU.test(su) || !Number.isInteger(rev) || rev < 1 || rev > 2e9) return null;
  const date = cut(rec.date, 20), liens = (Array.isArray(rec.liens) ? rec.liens : []).map(l => cut(l && typeof l === "object" ? l.url || l.titre : l, 200)).filter(Boolean).slice(0, 6);
  return { su, rev, sujet: cut(rec.sujet, 120) || su, statut: /termin/i.test(cut(rec.statut, 20)) ? "terminé" : "en cours", date: /^\d{4}-\d{2}-\d{2}/.test(date) ? date.slice(0, 10) : date,
    espace: cut(rec.espace, 10) === "pro" ? "pro" : "perso", resume: cut(rec.resume, 900), resultat: cut(rec.resultat, 500), suite: cut(rec.suite, 400), liens };
}
const depTexte = f => (`Synthèse de Claude · ${f.sujet} (${f.statut}${f.date ? ", " + f.date : ""}) : ${f.resume}` + (f.resultat ? ` Résultat : ${f.resultat}` : "") + (f.suite ? ` Suite : ${f.suite}` : "") + (f.liens.length ? ` Liens : ${f.liens.join(", ")}` : "")).slice(0, 2000);
const depDe = su => [...MEM.items.values()].find(i => i.s === "claude" && i.su === su);
/* ranger : un seul souvenir par sujet ; une révision plus ancienne ou égale (rejouée) est ignorée. Lève une erreur si l'écriture locale échoue. */
async function depRange(rec, via){
  if (rec && rec.type === "rdv") return depRdv(rec);
  const f = depChamps(rec || {}); if (!f) return { st: "rejet" };
  const ex = depDe(f.su);
  if (ex && (+ex.rev || 0) >= f.rev) return { st: "vieux", id: ex.id };
  const id = ex ? ex.id : uuid4(), avant = ex ? Object.assign({}, ex) : null;
  const o = { t: depTexte(f), d: f.espace, p: !!(ex && ex.p), q: new Date().toISOString(), s: "claude", su: f.su, rev: f.rev, via: via || "depot",
    cl: { sujet: f.sujet, statut: f.statut, date: f.date, liens: f.liens } };
  await rowsPut([await memSeal(id, o)]);
  memPlace(id, o);
  await memQ(q => { q.w.push(id); });
  if (avant) delete avant.id;
  return { st: "ok", id, avant, f };
}
/* un rendez-vous déposé (type "rdv") : un élément « rdv » dans son espace, un seul par sujet ; une révision plus récente le met à jour.
   Seul le téléphone le prend (lui seul publie la liste) ; ailleurs le dépôt reste au serveur. */
const DEP_RDV = "copilote_dep_rdv";   // sujet → { rev, id } : un rendez-vous supprimé ne revient pas avec un dépôt rejoué
function depRdv(rec){
  const su = String(rec.subject || ""), rev = rec.rev, titre = depNet(rec.titre, 160), date = depNet(rec.date, 10), lieu = depNet(rec.lieu, 120);
  const h = /^(\d{1,2})[:h](\d{2})$/.exec(depNet(rec.heure, 5)), heure = h && +h[1] < 24 && +h[2] < 60 ? pad(+h[1]) + ":" + h[2] : null;
  const d = new Date(date + "T12:00");
  if (!DEP_SU.test(su) || !Number.isInteger(rev) || rev < 1 || rev > 2e9 || !titre || !/^\d{4}-\d{2}-\d{2}$/.test(date) || isNaN(d) || ymd(d) !== date || (rec.heure && !heure)) return { st: "rejet" };
  if (!etatPubliant()) return { st: "attente" };
  const sp = depNet(rec.espace, 10) === "pro" ? "pro" : "perso", M = LS.get(DEP_RDV, {}), vu = M[su];
  if (vu && vu.rev >= rev) return { st: "vieux" };
  const ou = vu && ["pro", "perso"].find(x => (spaceState(x).items || []).some(i => i.id === vu.id));
  let it;
  if (!ou) it = jvAddTask({ t: titre, date, heure, sp, lieu, rdv: true, extra: { src: "texte", depSu: su } });
  else {
    const st = spaceState(ou); it = st.items.find(i => i.id === vu.id);
    Object.assign(it, { title: titre, due: date, time: heure, place: lieu, cat: "rdv", done: false, doneAt: null, notified: false });
    if (ou !== sp) { st.items = st.items.filter(i => i !== it); putSpace(ou, st); const n = spaceState(sp); (n.items || (n.items = [])).unshift(it); putSpace(sp, n); }
    else putSpace(sp, st);
    try { render(); } catch (e) {}
    if (sp === SPACE) calSync(it); else jvApresDeplacement(it.id, sp);
  }
  M[su] = { rev, id: it.id }; LS.set(DEP_RDV, M);
  toast(`${ou ? "rendez-vous mis à jour" : "rendez-vous noté"} · ${titre}, ${dayLab(date)}${heure ? " à " + heure.replace(":", "h") : ""}`, "", null, 5000);
  return { st: "ok" };
}
/* remettre un souvenir tel qu'il était (annuler) : même identifiant, renvoyé au serveur */
async function memRestore(id, o){
  const c = Object.assign({}, o); delete c.id;
  await rowsPut([await memSeal(id, c)]);
  memPlace(id, c);
  await memQ(q => { q.o = q.o.filter(x => x !== id); q.w.push(id); });
  memSync();
}
async function depIngere(r, K){
  let env = null; try { env = JSON.parse(r.env); } catch (e) {}
  if (!env || env.id !== r.id || env.kid !== r.kid || env.subject !== r.subject || env.rev !== r.rev || !DEP_SU.test(String(env.subject))) return { st: "rejet" };
  let rec = null; try { rec = await DEPOT.ouvre(env, K.cles); } catch (e) { return { st: "rejet" }; }
  return depRange(rec, "depot");
}
async function depSync(force){
  if (!MEM.key || !MEM.tok || DEP.busy || !navigator.onLine && !force) return;
  if (!force && Date.now() - DEP.at < 120e3) return;
  DEP.busy = true; DEP.at = Date.now();
  let neufs = 0;
  try {
    const K = await depCles();
    if (K.publie !== K.cur || !DEP.pub) { const j = await depApi({ action: "cle", jeton: MEM.tok, kid: K.cur, jwk: K.pub[K.cur] }); if (j.ok) { DEP.pub = true; if (K.publie !== K.cur) { K.publie = K.cur; await kvSet("depot_cles", K); } } }   // une fois par ouverture : la clé reste publiée même si le serveur a été remis à zéro
    for (let n = 0; n < 5; n++) {
      const j = await depApi({ action: "liste", jeton: MEM.tok, kids: Object.keys(K.cles) });
      if (!j.ok || !Array.isArray(j.rows) || !j.rows.length) break;
      const fini = [];
      for (const r of j.rows.slice().sort((a, b) => (+a.rev || 0) - (+b.rev || 0))) {
        let x = null; try { x = await depIngere(r || {}, K); } catch (e) { continue; }   // l'écriture locale a échoué : le dépôt reste au serveur
        if (x.st === "attente") continue;
        if (x.st === "ok") neufs++;
        if (x.st === "rejet") jrnAdd("depot_rejete", { src: "depot", x: String((r && r.subject) || "").slice(0, 80) });
        fini.push(r.id);
      }
      if (fini.length) { const d = await depApi({ action: "supprimer", jeton: MEM.tok, ids: fini }); if (!d.ok) break; }
      if (!j.plus || !fini.length) break;
    }
  } catch (e) { /* hors ligne, fonction pas encore déployée : rien ne change pour l'appli */ }
  finally { DEP.busy = false; }
  if (neufs) { memSync(); try { if (regVu("memoire")) paintMem(); } catch (e) {} }
  return neufs;
}

/* ---------- lot A · étape 3 : une synthèse partagée depuis Android (« NESTOR-SYNTHESE v1 » puis des lignes « clé: valeur ») ----------
   Même chemin que les dépôts : un souvenir par sujet, mis à jour sur place. Sans « rev », la minute courante (comme deposer.mjs). */
const DEP_ENTETE = /(?:^|\n|\s—\s)NESTOR-SYNTHESE v1[ \t]*(?:\r?\n|$)/;
const depEstSynthese = t => { const m = DEP_ENTETE.exec(String(t || "")); return !!m && m.index < 200; };
function depLitSynthese(t){
  const m = DEP_ENTETE.exec(String(t || "")); if (!m) return null;
  const CLES = { sujet: "sujet", subject: "subject", rev: "rev", statut: "statut", date: "date", espace: "espace", resume: "resume", resultat: "resultat", suite: "suite", liens: "liens", lien: "liens" };
  const o = {}; let k = "";
  for (const l of String(t).slice(m.index + m[0].length).replace(/\r/g, "").split("\n")) {
    const x = /^\s*([A-Za-zÀ-ÿ]{3,10})\s*:\s?(.*)$/.exec(l), c = x && CLES[cvNorm(x[1])];
    if (c) { k = c; o[k] = (o[k] ? o[k] + "\n" : "") + x[2]; }
    else if (k && l.trim()) o[k] += "\n" + l;
  }
  const sujet = String(o.sujet || "").trim(); if (!sujet) return null;
  const su = (String(o.subject || "").trim() || cvNorm(sujet).replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "")).slice(0, 80);
  const ex = depDe(su);   // sans « rev » : c'est lui qui partage, la plus récente gagne
  const rev = /^\s*\d{1,10}\s*$/.test(o.rev || "") ? +o.rev : Math.max(Math.floor(Date.now() / 60000), ex ? (+ex.rev || 0) + 1 : 1);
  const liens = String(o.liens || "").split(/\s*[,;\n]\s*|\s+(?=https?:\/\/)/).map(x => x.replace(/^[-*•]\s*/, "").trim()).filter(Boolean);
  return { subject: su, rev, sujet, statut: o.statut, date: String(o.date || "").trim(), espace: String(o.espace || "").trim().toLowerCase(), resume: o.resume, resultat: o.resultat, suite: o.suite, liens };
}
async function depPartage(text){
  try { idle(); } catch (e) {}
  const rec = depLitSynthese(text);
  if (!rec || !depChamps(rec)) { toast("synthèse illisible : il faut au moins « sujet: … »", "", null, 5000); return true; }
  try { await memUnlock(); } catch (e) {}
  if (!MEM.key) { toast("mémoire verrouillée : synthèse non rangée", "", null, 5000); return true; }
  let x = null; try { x = await depRange(rec, "partage"); } catch (e) { toast("je n'ai pas pu la ranger", "", null, 5000); return true; }
  if (x.st === "vieux") { toast("déjà à jour · " + ((MEM.items.get(x.id) || {}).cl || {}).sujet, "", null, 4000); return true; }
  memSync(); flashOk(); vib(14);
  try { if (regVu("memoire")) paintMem(); } catch (e) {}
  const id = x.id, avant = x.avant;
  toast((avant ? "synthèse mise à jour · " : "synthèse rangée · ") + x.f.sujet, "annuler", () => { (avant ? memRestore(id, avant) : memForget([id])).then(() => { try { if (regVu("memoire")) paintMem(); } catch (e) {} }); }, 7000);
  return true;
}

/* ---------- recherche locale ---------- */
const cvNorm = s => (s || "").normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase();
const CV_STOP = new Set(cvNorm("les des une un le la de du et en au aux pour par sur dans avec que qui quoi est sont pas plus mon ma mes ton ta tes son sa ses nos vos leur leurs ce cet cette ces il elle ils elles je tu nous vous on se ne y à été être avoir fait faire comme mais ou donc car quand où dit tout tous toute toutes moi toi lui eux sans sous chez vers très bien aussi alors encore déjà oui non ça cela ceci quel quelle quels quelles dont peux peut veux veut faut").split(" "));
const cvToks = s => cvNorm(s).split(/[^a-z0-9]+/).filter(w => w.length > 2 && !CV_STOP.has(w));
const cvStem = w => w.length > 5 ? w.slice(0, 5) : w;   // pluriels, conjugaisons : on compare le début du mot
function memSearch(q, k){
  const all = [...MEM.items.values()]; if (!all.length) return [];
  const qs = [...new Set(cvToks(q).map(cvStem))]; if (!qs.length) return [];
  const docs = all.map(it => ({ it, ts: new Set(cvToks(it.t).map(cvStem)) }));
  const df = new Map(qs.map(w => [w, docs.filter(d => d.ts.has(w)).length]));
  const N = docs.length, now = Date.now();
  return docs.map(d => {
    let s = 0; qs.forEach(w => { if (d.ts.has(w)) s += Math.log(1 + N / (df.get(w) || 1)); });
    if (s > 0) s += 0.3 * Math.exp(-(now - (Date.parse(d.it.q) || 0)) / (86400e3 * 90));
    return { it: d.it, s };
  }).filter(x => x.s > 0).sort((a, b) => b.s - a.s).slice(0, k || 10).map(x => x.it);
}
const cvShort = id => id.slice(0, 8);
const cvFull = s => { s = String(s || "").replace(/[^0-9a-f]/gi, "").toLowerCase(); if (s.length < 6) return null; for (const id of MEM.items.keys()) if (id.replace(/-/g, "").startsWith(s)) return id; return null; };
function cvSouvenirs(q, max){
  const byDate = (a, b) => (Date.parse(b.q) || 0) - (Date.parse(a.q) || 0);
  const all = [...MEM.items.values()];
  const picked = new Map();
  all.filter(i => i.p).sort(byDate).slice(0, 15).forEach(i => picked.set(i.id, i));                 // épinglés : toujours
  all.filter(i => i.g && i.g.nom).slice(0, 25).forEach(i => picked.set(i.id, i));                    // ses lieux habituels (adresses) : toujours, ils sont peu nombreux
  const lastU = JV.view.filter(v => v.r === "u").slice(-2).map(v => v.t).join(" ");
  memSearch(q + " " + lastU, 10).forEach(i => picked.set(i.id, i));                                  // utiles à la question
  all.filter(i => !i.p).sort(byDate).slice(0, 3).forEach(i => picked.set(i.id, i));                 // les plus récents
  let size = 0; const lines = [];
  for (const i of picked.values()) {
    const l = `[${cvShort(i.id)}] ${(i.q || "").slice(0, 10)} · ${i.d}${i.p ? " · épinglé" : ""} : ${i.t}`;
    if (size + l.length > (max || 7000)) break; size += l.length; lines.push(l);
  }
  return lines.length ? lines.join("\n") : "(aucun souvenir pour l'instant)";
}


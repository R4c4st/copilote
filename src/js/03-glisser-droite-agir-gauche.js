/* ===== glisser : droite = agir, gauche = reporter ===== */
let swipedAt = 0, sw = null;
document.addEventListener("pointerdown", e => {
  const row = e.target.closest(".sw .it"); if (!row || e.button > 0) return;
  sw = { row, x: e.clientX, y: e.clientY, dx: 0, on: false, id: e.pointerId };
  /* appui long = reporter */
  const me = sw; row.classList.add("press");
  me.lp = setTimeout(() => {
    row.classList.remove("press");
    if (sw !== me || me.on) return;
    sw = null; swipedAt = Date.now(); vib(15);
    const it = S.items.find(i => i.id === row.dataset.id); if (it) openPostpone(it);
  }, 520);
});
document.addEventListener("contextmenu", e => { if (e.target.closest(".sw")) e.preventDefault(); });
function deleteItem(it0){
  let idx = S.items.indexOf(it0); if (idx < 0 && it0) idx = S.items.findIndex(i => i.id === it0.id); if (idx < 0) return;
  const it = S.items[idx];
  S.items = S.items.filter(i => i !== it && i.id !== it.id); save(); render(); calDel(it); vib(12);
  toast("supprimé", "annuler", () => { if (S.items.some(i => i.id === it.id)) return; S.items.splice(Math.min(idx, S.items.length), 0, it); save(); render(); calSync(it); });
}
document.addEventListener("pointermove", e => {
  if (!sw || e.pointerId !== sw.id) return;
  const dx = e.clientX - sw.x, dy = e.clientY - sw.y;
  if (!sw.on) {
    if (Math.abs(dy) > 12 && Math.abs(dy) > Math.abs(dx)) { clearTimeout(sw.lp); sw.row.classList.remove("press"); sw = null; return; }
    if (Math.abs(dx) < 14) return;
    sw.on = true; clearTimeout(sw.lp); sw.row.classList.remove("press"); sw.row.style.transition = "none";
    try { sw.row.setPointerCapture(sw.id); } catch (er) {}
  }
  sw.dx = dx;
  sw.row.style.transform = `translateX(${dx * (Math.abs(dx) > 110 ? 0.6 : 1) + (Math.abs(dx) > 110 ? Math.sign(dx) * 44 : 0)}px)`;
  const bg = sw.row.parentNode;
  bg.classList.toggle("goR", dx > 90); bg.classList.toggle("goL", dx < -90);
  bg.classList.toggle("dirR", dx > 0); bg.classList.toggle("dirL", dx < 0);
  if ((dx > 90 || dx < -90) && !sw.buzz) { vib(10); sw.buzz = true; } else if (Math.abs(dx) < 90) sw.buzz = false;
});
function endSwipe(){
  if (!sw) return; const s = sw; sw = null;
  clearTimeout(s.lp); s.row.classList.remove("press");
  if (!s.on) return;
  swipedAt = Date.now();
  s.row.style.transition = ""; s.row.style.transform = "";
  s.row.parentNode.classList.remove("goR", "goL", "dirR", "dirL");
  const it = S.items.find(i => i.id === s.row.dataset.id); if (!it) return;
  if (s.dx > 90) act(it); else if (s.dx < -90) deleteItem(it);
}
document.addEventListener("pointerup", endSwipe);
document.addEventListener("pointercancel", endSwipe);

/* répertoire du téléphone (Contact Picker, Chrome Android) */
const PICK = NATIVE || !!(navigator.contacts && navigator.contacts.select);
function upsertContact(name, email, phone){
  const all = contacts(), first = norm(name).split(" ")[0];
  let c = all.find(x => norm(x.name).split(" ")[0] === first);
  if (c) { if (email && !c.email) c.email = email; if (phone && !c.phone) c.phone = phone; }
  else { c = { name, email: email || "", phone: phone || "", role: "" }; all.push(c); }
  CFG.contacts = all.map(contactLine).join("\n"); saveCfg(); return c;
}
function fromPicked(k, wanted){
  const full = (k.name && k.name[0]) || wanted || "";
  const name = wanted && norm(full).includes(norm(wanted).split(" ")[0]) ? wanted : full.split(" ")[0] || full;
  return upsertContact(name, (k.email || [])[0] || "", (k.tel || [])[0] || "");
}
async function pickOne(wanted){
  if (NATIVE) {
    const r = await tn("pickContact"); if (!r || r.cancelled || !r.name) return null;
    let em = []; try { em = (await phoneEmails(r.name)).filter(o => norm(o.name) === norm(r.name)).map(o => o.email); } catch (e) {}
    const c = fromPicked({ name: [r.name], tel: r.phone ? [r.phone] : [], email: em }, wanted); toast(`${c.name} ajouté à tes contacts`); return c;
  }
  try { const r = await navigator.contacts.select(["name", "email", "tel"], { multiple: false }); if (!r || !r.length) return null; const c = fromPicked(r[0], wanted); toast(`${c.name} ajouté à tes contacts`); return c; }
  catch (e) { return null; }
}
async function pickMany(){
  if (NATIVE) { const c = await pickOne(""); if (c) $("sContacts").value = CFG.contacts; return; }
  try {
    const r = await navigator.contacts.select(["name", "email", "tel"], { multiple: true });
    (r || []).forEach(k => fromPicked(k));
    $("sContacts").value = CFG.contacts; if (r && r.length) toast(`${r.length} contact${r.length > 1 ? "s" : ""} ajouté${r.length > 1 ? "s" : ""}`);
  } catch (e) {}
}

function sendSms(it, picked){
  const m = it.mail || { to: "", body: "" }, c = findContact(m.to || "");
  const num = (m.phone || (c && c.phone) || "").replace(/[^\d+]/g, "");
  if (m.via && m.via !== "wa" && m.via !== "sms") {
    const pkg = m.via === "snap" ? "com.snapchat.android" : (LS.get("tempo_apppkg", {})[m.via] || "");
    if (NATIVE && pkg) { tnOk("openApp", { pkg }).then(ok => { if (ok) waitAck(it, viaName(m.via), m.to); else toast("ouvre " + viaName(m.via) + " pour répondre à " + (m.to || "")); }); return; }
    toast("ouvre " + viaName(m.via) + " pour répondre" + (m.to ? " à " + m.to : "")); return;
  }
  if (m.via === "wa") {
    const intl = num.replace(/^\+/, "").replace(/^0(\d{9})$/, "33$1");
    location.href = NATIVE ? `whatsapp://send?phone=${intl}&text=${encodeURIComponent(m.body || "")}` : `https://wa.me/${intl}?text=${encodeURIComponent(m.body || "")}`;
    waitAck(it, "WhatsApp", m.to);
    return;
  }
  if (!num && NATIVE && !picked && m.to) {
    tn("searchContacts", { q: m.to.split(" ")[0] }).then(r => {
      const l = ((r && r.contacts) || []).filter(x => x.phones && x.phones.length), f = norm(m.to).split(" ")[0];
      const one = l.length === 1 ? l[0] : l.filter(x => norm(x.name).split(" ")[0] === f)[0];
      if (one) { m.phone = one.phones[0]; upsertContact(m.to, (one.emails || [])[0] || "", one.phones[0]); save(); }
      sendSms(it, true);
    });
    return;
  }
  if (!num && PICK && !picked) {
    hide();
    toast(`pas de numéro pour ${m.to || "ce texto"}`, "choisir le contact", async () => { const k = await pickOne(m.to || ""); if (k && k.phone) m.phone = k.phone; save(); sendSms(it, true); });
    return;
  }
  location.href = `sms:${num}?body=${encodeURIComponent(m.body || "")}`;
  waitAck(it, "texto", m.to);
}
function act(it){
  if (it.cat === "appel") {
    const tx = it.title + " " + (it.note || ""), c = contactOf(it), num = (c && c.phone) || (tx.match(/(?:\+33|0)[1-9](?:[ .-]?\d{2}){4}/) || tx.match(/\+\d{8,15}/) || [])[0];
    if (!num && NATIVE) { callFromPhoneBook(it, c); return; }
    if (!num && PICK) {
      toast(c ? `pas de numéro pour ${c.name}` : "à qui ?", "choisir le contact", async () => {
        const k = await pickOne(c ? c.name : ""); if (!k || !k.phone) return;
        S.pendingAck = { id: it.id, at: Date.now(), who: k.name }; save();
        location.href = "tel:" + k.phone.replace(/[^\d+]/g, "");
      });
      return;
    }
    S.pendingAck = { id: it.id, at: Date.now(), who: c ? c.name : "" }; save();
    if (!num) toast(c ? `pas de numéro pour ${c.name} — ajoute-le dans ··· contacts` : "aucun numéro trouvé");
    location.href = "tel:" + (num ? num.replace(/[^\d+]/g, "") : "");
    return;
  }
  if (it.cat === "rdv" && gOn()) { openEdit(it); return; }
  if (it.cat === "rdv" && !it.inCal) { addToAgenda(it); toast("ajouté à l'agenda"); return; }
  if (isList(it)) { markDone(it); vib([12, 50, 18]); flashOk(); render(); toast("✓ " + it.title, "annuler", () => { unDone(it); render(); }); return; }
  if (it.cat === "message" && it.mail) { sendSms(it); return; }
  if (it.cat === "message") { openEdit(it); makeMail(); return; }
  if (it.mail) { cur = it; sendMail(it); return; }
  if (it.cat === "mail") { openEdit(it); makeMail(); return; }
  openEdit(it);
}
/* appli : « Appeler Julie » sans numéro → on cherche dans le répertoire du téléphone */
async function callFromPhoneBook(it, c){
  const who = c ? c.name : ((it.title.match(/(?:[aA]ppeler|[rR]appeler|[jJ]oindre|[tT][ée]l[ée]phoner [àa]|[rR][ée]pondre [àa])\s+([A-ZÀ-ÖØ-Þ][\p{L}'-]+(?:\s+[A-ZÀ-ÖØ-Þ][\p{L}'-]+)?)/u) || [])[1] || "");
  const dial = (name, phone) => { S.pendingAck = { id: it.id, at: Date.now(), who: name }; save(); location.href = "tel:" + phone.replace(/[^\d+]/g, ""); };
  const pick = async () => { const k = await pickOne(who); if (k && k.phone) dial(k.name, k.phone); };
  if (!who) { toast("à qui ?", "choisir le contact", pick); return; }
  const r = await tn("searchContacts", { q: who.split(" ")[0] });
  const list = ((r && r.contacts) || []).filter(x => x.phones && x.phones.length);
  const f = norm(who), exact = list.filter(x => norm(x.name) === f || norm(x.name).split(" ")[0] === f.split(" ")[0]);
  const one = list.length === 1 ? list[0] : exact.length === 1 ? exact[0] : null;
  if (one) { const k = upsertContact(who.includes(" ") ? who : who.split(" ")[0], (one.emails || [])[0] || "", one.phones[0]); dial(k.name, one.phones[0]); return; }
  toast(list.length ? `plusieurs « ${who} » dans ton répertoire` : `« ${who} » introuvable dans ton répertoire`, "choisir", pick, 8000);
}
/* on ne coche qu'après confirmation : la tâche reste tant que tu n'as pas dit « oui » */
function waitAck(it, kind, who){ S.pendingAck = { id: it.id, at: Date.now(), who: who || "", kind }; save(); hide(); render(); }
function askAck(){
  const p = S.pendingAck; if (!p || Date.now() - p.at < 2500) return;
  const it = S.items.find(i => i.id === p.id); S.pendingAck = null; save();
  if (!it || it.done) return;
  if (!p.kind) { setTimeout(() => openAck(it, p), 350); return; }   // retour d'un appel : on boucle
  const q = `${p.kind}${p.who ? " à " + p.who : ""} envoyé ?`;
  setTimeout(() => toast(q, "oui, réglé", () => { if (it.mail) it.mail.sent = Date.now(); markDone(it); render(); flashOk(); }, 10000), 400);
}
/* retour d'appel : réglé, réglé + compte rendu dicté, ou pas joint → on replanifie */
const nextHalf = ms => { const d = new Date(Date.now() + ms); d.setSeconds(0, 0); d.setMinutes(d.getMinutes() <= 30 ? 30 : 60); return d; };
function openAck(it, p){
  p = p || {};
  $("ackLab").textContent = "Retour d'appel" + (p.who ? " · " + p.who : "");
  $("ackTitle").textContent = it.title;
  const retry = (d, lab) => () => {
    const before = { due: it.due, time: it.time, note: it.note };
    it.due = ymd(d); it.time = pad(d.getHours()) + ":" + pad(d.getMinutes()); it.notified = false; it.tries = (it.tries || 0) + 1;
    it.note = ((it.note ? it.note + " · " : "") + "pas joint " + nowHM().replace(":", "h")).slice(-600);
    save(); render(); calSync(it);
    toast("je te le remets " + lab, "annuler", () => { Object.assign(it, before); save(); render(); calSync(it); });
  };
  const ch = [
    ["c'est réglé", () => { markDone(it); render(); flashOk(); vib([12, 50, 18]); toast("réglé" + jvSuite("fait", it), "annuler", () => { unDone(it); render(); }); }],
    ["réglé · je dicte le compte rendu", () => setTimeout(() => startListen({ cr: { id: it.id, title: it.title, who: p.who || "" }, keepHF: true }), 150)],
    ["pas joint · je rappelle dans 1 h", retry(nextHalf(3600000), "dans 1 h")],
    ["pas joint · demain matin", retry(new Date(ymd(isWE(addDays(1)) && SPACE === "pro" ? nextWorkDay() : addDays(1)) + "T09:00"), "demain 9h")],
    ["plus tard", () => {}]
  ];
  $("ackList").innerHTML = ch.map(([l], n) => `<button data-n="${n}"${n === 1 ? ' style="color:rgb(var(--glow))"' : ""}>${l}</button>`).join("");
  $("ackList").onclick = e => { const b = e.target.closest("button"); if (!b) return; hide(); ch[+b.dataset.n][1](); };
  show("ack");
}

/* ===== NOTIFICATIONS DU TÉLÉPHONE (lues par l'appli, rien ne passe par un serveur) ===== */
let NOTIF_OK = null;
async function paintInbox(){
  if (NATIVE) {
    const r = await tn("info"); NOTIF_OK = !!(r && r.notifAccess);
    $("iState").textContent = NOTIF_OK
      ? "Activé ✓ Nestor lit tes appels manqués, SMS et WhatsApp, directement dans le téléphone (rien ne passe par un serveur). Appel manqué → « Rappeler … » ; message → Claude ne garde que ce qui demande une action."
      : "Pour que Nestor voie tes appels manqués, SMS et WhatsApp : touche « activer », puis allume Nestor dans la liste « Accès aux notifications ».";
    $("iGo").textContent = NOTIF_OK ? "réglages Android" : "activer";
    return;
  }
  $("iState").textContent = "Seulement dans l'appli Android : Nestor y lit tes appels manqués, SMS et WhatsApp, directement dans le téléphone.";
  $("iGo").style.display = "none";
}
$("iGo").onclick = () => { if (NATIVE) tn("openNotifAccess"); };
let inboxBusy = false;
async function pullInbox(){
  if (inboxBusy || document.hidden || !NATIVE || l1Susp()) return;   // lot 1 : suspendu, les messages attendent dans le téléphone
  inboxBusy = true;
  try { await pullNativeInbox(); } catch (e) {}
  inboxBusy = false;
  await processInbox();
}
/* Snapchat, Messenger, Instagram… : un message écrit d'une personne, jamais les « en train d'écrire », Snaps photo, stories */
const FIXED_APPS = ["Téléphone", "Messages", "WhatsApp"];
const CHAT_RX = /snapchat|messenger|instagram|telegram|signal|teams|discord|viber|skype|google chat/i;
const CHAT_NOISE = /^(?:\W{0,3}\s*)?(?:(?:est\s+)?en\s+train\s+d['’][ée]crire|is\s+typing|typing|[ée]crit…|(?:t['’]|vous\s+)?a\s+envoy[ée]\s+(?:un|une|des)\s+(?:snap|chat|photo|vid[ée]o|message\s+vocal|sticker)|sent\s+(?:you\s+)?an?\s+(?:snap|chat)|nouveaux?\s+(?:snaps?|chats?)|new\s+(?:snaps?|chats?)|a\s+r[ée]agi|reacted|a\s+fait\s+une\s+capture|took\s+a\s+screenshot|(?:t['’]|vous\s+)?a\s+ajout[ée]|added\s+you|a\s+publi[ée]|posted|a\s+mentionn[ée]|mentioned|(?:t['’]|vous\s+)?appelle|is\s+calling|appel\s+(?:vocal\s+|vid[ée]o\s+)?manqu|missed|story|stories|spotlight|souvenirs?|memories|\d+\s+nouveaux?\s+(?:snaps?|chats?|messages?)|(?:snap|chat|photo|vid[ée]o)s?$)/i;
function fromChatApp(app, title, text){
  title = (title || "").trim(); text = (text || "").trim();
  let who = title, m;
  if (!who || norm(who) === norm(app)) { m = text.match(/^([^:\n]{2,40}):\s*([\s\S]+)$/); if (!m) return null; who = m[1].trim(); text = m[2].trim(); }
  else if ((m = text.match(/^([^:\n]{2,30}):\s*([\s\S]+)$/)) && (knownContact(m[1].trim(), "") || chatWho().includes(norm(m[1].trim()).split(/\s+/)[0]))) { who = m[1].trim(); text = m[2].trim(); }   // groupe : « Léa: … »
  who = who.replace(/\s+(?:dans|in|sur|@)\s+.+$/i, "").replace(/\s*\(\d+\)$/, "").replace(/^(?:de|from)\s+/i, "").trim();
  if (!who || !text || CHAT_NOISE.test(text)) return null;
  return { kind: "chat", who, num: "", body: text, app };
}
const chatWho = () => (CFG.chatWho || "").split(/[,;\n]/).map(x => norm(x.trim()).split(/\s+/)[0]).filter(x => x && x.length > 1);
const viaName = v => v === "wa" ? "WhatsApp" : v === "snap" ? "Snapchat" : !v || v === "sms" ? "texto" : v;
const chatVia = app => /snapchat/i.test(app || "") ? "snap" : (app || "sms");
/* appli : les notifications lues par le téléphone, mises au format des événements */
async function pullNativeInbox(){
  const r = await tn("getInbox"); if (!r) return;
  NOTIF_OK = !!r.notifAccess;
  const pk = LS.get("tempo_apppkg", {});
  const evs = (r.events || []).map(e => {
    if (e.pkg && e.app) pk[e.app] = e.pkg;
    const v = FIXED_APPS.includes(e.app) ? fromNotification(e.app, e.title, e.text) : CHAT_RX.test(e.app || "") ? fromChatApp(e.app, e.title, e.text) : (e.title || e.text ? { kind: "notif", who: e.title || "", num: "", body: e.text || "", app: e.app || "" } : null);
    return v ? Object.assign(v, { at: new Date(+e.at || Date.now()).toISOString() }) : null;
  }).filter(Boolean).filter(e => !l1Piege(e.body) || (l1PiegeNote(e.app, e.who), false));   // lot 1 : un message piégé ne devient ni tâche ni action
  LS.set("tempo_apppkg", pk);
  if (!evs.length) return;
  const now = Date.now(), seen = LS.get("tempo_isig", []).filter(x => now - x.t < 15 * 60000), keep = [];
  for (const e of evs) { const sg = [e.kind, e.who, e.num, e.body].join("|"); if (seen.some(x => x.s === sg)) continue; seen.push({ s: sg, t: now }); keep.push(e); }
  LS.set("tempo_isig", seen.slice(-80));
  if (keep.length) { try { cvbVoit(keep); } catch (e) {} LS.set("tempo_iq", LS.get("tempo_iq", []).concat(keep).slice(-150)); LS.set("tempo_ilast", new Date().toISOString()); }
}
function parseContactsTxt(t){
  return (t || "").split("\n").map(l => l.trim()).filter(Boolean).map(l => {
    const parts = l.split(":").map(x => (x || "").trim()), name = parts.shift();
    return { name, phone: (parts.find(p => /^[+\d][\d .\-()]{7,}$/.test(p)) || "").replace(/[^\d+]/g, "") };
  }).filter(c => c.name);
}
const last9 = n => (n || "").replace(/[^\d]/g, "").slice(-9);
function knownContact(name, num){
  for (const sp of [SPACE, SPACE === "pro" ? "perso" : "pro"]) {
    const txt = sp === SPACE ? CFG.contacts : ((CFG.sp && CFG.sp[sp]) || {}).contacts;
    for (const c of parseContactsTxt(txt)) {
      const f = norm(c.name).split(" ")[0];
      if ((num && c.phone && last9(c.phone) === last9(num)) || (name && f.length > 2 && norm(name).split(" ")[0] === f)) return { sp, name: c.name };
    }
  }
  return null;
}
const isNumLike = s => /^[+\d\s.()-]{6,}$/.test(s || "");
const fmtNum = n => { const d = (n || "").replace(/[^\d+]/g, "").replace(/^\+33/, "0").replace(/^0033/, "0"); return /^0\d{9}$/.test(d) ? d.replace(/(\d{2})(?=\d)/g, "$1 ").trim() : d; };
const hhmm = iso => { const d = new Date(iso); return pad(d.getHours()) + "h" + pad(d.getMinutes()); };
/* appels étiquetés spam par le téléphone (« Suspicion de spam », « Démarchage »…) : jamais à rappeler */
const SPAM_RX = /spam|indesirable|demarchage|arnaque|fraud|escroqu|telemarketing|teleprospect|appel suspect|numero suspect|robocall/;
const estSpam = e => SPAM_RX.test(norm(String((e && e.who) || "")));
function missedCall(e){
  if (estSpam(e)) return null;
  const num = (e.num || "").replace(/[^\d+]/g, ""), raw = e.who && !isNumLike(e.who) ? e.who : "";
  const kc = knownContact(raw, num), name = (kc && kc.name) || raw;
  if (!name && !num) return null;                                   // numéro masqué : rien à rappeler
  const sp = kc ? kc.sp : (isWE() ? "perso" : SPACE), st = spaceState(sp);
  const f = name ? norm(name).split(" ")[0] : "";
  const ex = st.items.find(i => !i.done && i.cat === "appel" && ((f && norm(i.title).includes(f)) || (num && last9(num) && (i.title + " " + (i.note || "")).replace(/\D/g, "").includes(last9(num)))));
  if (ex) { ex.note = ((ex.note ? ex.note + " · " : "") + "t'a appelé à " + hhmm(e.at)).slice(-600); ex.u = Math.max(ex.u, 2); ex.notified = false; putSpace(sp, st); return sp; }
  const label = name || fmtNum(num);
  const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "téléphone", raw: "appel manqué " + label, title: "Rappeler " + label, cat: "appel", ch: "", u: 2, due: today(), time: null, note: `appel manqué à ${hhmm(e.at)}${num && name ? " · " + fmtNum(num) : ""}`, orig: null };
  st.items.unshift(it); putSpace(sp, st); if (sp === SPACE) calSync(it);
  return sp;
}
function menageSpam(){
  if (LS.get("copilote_menage_spam", 0)) return;
  for (const sp of ["pro", "perso"]) {
    const st = spaceState(sp), sale = (st.items || []).filter(i => !i.done && i.cat === "appel" && SPAM_RX.test(norm(String(i.title || "").replace(/^rappeler\s+/i, ""))));
    if (!sale.length) continue;
    st.items = st.items.filter(i => !sale.includes(i)); putSpace(sp, st);
    sale.forEach(i => { try { calDel(i); } catch (e) {} });
  }
  LS.set("copilote_menage_spam", 1);
}
let inboxRunning = false;
async function processInbox(){
  try { menageSpam(); } catch (e) {}
  if (inboxRunning) return;
  let q = LS.get("tempo_iq", []); if (!q.length) return;
  if (listening || typing || document.querySelector(".sheet.show") || $("ring").classList.contains("think")) return;   // on attend un moment calme
  inboxRunning = true;
  try {
  const q0 = q.slice(), clef = e => [e.kind, e.who, e.num, e.body, e.at].join("|");
  const old = Date.now() - 3 * 86400000;
  q = q.filter(e => Date.parse(e.at) > old);
  const seen = new Set();   // même notification reçue deux fois (WhatsApp la met souvent à jour) : une seule
  q = q.filter(e => { const k = [e.kind, e.who, e.num, e.body].join("|"); if (seen.has(k)) return false; seen.add(k); return true; });
  try { if (typeof jvHisto === "function") jvHisto(q); } catch (er) {}   // Jarvis : 3 jours d'historique, dans le téléphone, pour « fais un check »
  const calls = q.filter(e => e.kind === "appel" && !estSpam(e)), ends = q.filter(e => e.kind === "fin_appel" && !estSpam(e));
  let msgs = q.filter(e => ["sms", "whatsapp", "notif", "chat"].includes(e.kind));
  let nCalls = 0; const callNames = [];
  for (const e of calls) { const sp = missedCall(e); if (sp) { nCalls++; callNames.push(e.who && !isNumLike(e.who) ? e.who : fmtNum(e.num)); } }
  let keep = [];
  /* colis : SMS des transporteurs et notifications des applis de colis, avant le filtre « gens connus ». Un colis = une ligne. */
  const rest = [];
  for (const e of msgs) {
    const fromKnown = e.kind === "sms" && knownContact(isNumLike(e.who) ? "" : e.who, e.num);
    if ((e.kind === "sms" && !fromKnown) || e.kind === "notif") { let c = false; try { c = await colisIn(e.body, e.who, e.app || "SMS", Date.parse(e.at), e.kind === "sms" ? "sms" : "notif"); } catch (er) {} if (c) continue; }
    if (e.kind === "notif" && PARCEL_APP_RX.test(e.app || "")) continue;   // applis de colis : le reste (pubs, favoris…) ne sert à rien
    rest.push(e);
  }
  msgs = rest;
  try { if (typeof jvEchMessages === "function") await jvEchMessages(rest.filter(e => e.kind === "sms" && !knownContact(isNumLike(e.who) ? "" : e.who, e.num))); } catch (er) {}
  if (typeof lecActif === "function" && lecActif()) {   // lot 75 : le lecteur lit ces conversations en entier (et voit ses réponses)
    const L = msgs.filter(lecPourLui);
    if (L.length) { try { if (typeof jvMsgVus === "function") jvMsgVus(L); } catch (er) {} msgs = msgs.filter(e => !lecPourLui(e)); setTimeout(() => { try { lecTour(true); } catch (er) {} }, 1500); }
  }
  /* seulement les gens que tu connais : tes contacts Jarvis, ou un nom enregistré dans le téléphone (pas un numéro, pas « ~pseudo ») */
  const scope = CFG.msgScope || "connus";
  const known = e => { const w = (e.who || "").trim(); if (knownContact(isNumLike(w) ? "" : w, e.num)) return true; return !!w && !isNumLike(w) && !/^~/.test(w) && !/^\d{3,6}$/.test(w) && !(e.kind === "sms" && /^[A-Z0-9 .&_-]{2,11}$/.test(w)); };
  const chatOk = e => { const w = (e.who || "").trim(); return !!w && (!!knownContact(w, "") || chatWho().includes(norm(w).split(/\s+/)[0])); };
  msgs = scope === "aucun" ? [] : scope === "tous" ? msgs : msgs.filter(e => e.kind === "chat" ? chatOk(e) : e.kind === "notif" ? NATIVE : known(e));   // notif : une appli que tu as cochée toi-même
  if (typeof jvRegleIgnore === "function") msgs = msgs.filter(e => !jvRegleIgnore(e));   // lot 25 : ce qu'il a dit d'ignorer ne part même pas chez Claude
  if (msgs.length) {
    let neufs = typeof jvMsgNeufs === "function" ? jvMsgNeufs(msgs) : msgs;   // déjà traité (même supprimé depuis) : on ne le renvoie pas à Claude
    /* par paquets de 20 (les plus anciens d'abord) : la suite au prochain passage, sans faire attendre */
    const plus = CFG.key ? neufs.slice(20) : []; if (CFG.key) neufs = neufs.slice(0, 20);
    const pause = LS.get("tempo_iq_pause", null);
    if (CFG.key && neufs.length && pause && pause.until > Date.now()) keep = neufs.concat(plus);   // Claude n'a pas répondu il y a peu : on attend
    else if (CFG.key && neufs.length) {
      const txt = neufs.map(e => `[${e.kind === "whatsapp" ? "WHATSAPP" : e.kind === "sms" ? "SMS" : e.kind === "chat" ? (e.app || "MESSAGERIE").toUpperCase() : "NOTIFICATION " + (e.app || "")}] De : ${e.who || fmtNum(e.num) || "?"}${e.num && e.who && !isNumLike(e.who) ? " (" + fmtNum(e.num) + ")" : ""} — reçu ${new Date(e.at).toLocaleString("fr-FR", { weekday: "long", hour: "2-digit", minute: "2-digit" })}\n${String(e.body || "(vide)").slice(0, 600)}`).join("\n\n");
      let ok = false; try { ok = await capture(txt, "téléphone", "phone"); } catch (er) { ok = "erreur"; }
      if (ok === false) {
        // Claude injoignable : on réessaiera dans 10, puis 20 min ; au troisième échec, on laisse tomber ces messages-là
        const n = ((pause && pause.n) || 0) + 1;
        if (n >= 3) { if (typeof jvMsgVus === "function") jvMsgVus(neufs); LS.set("tempo_iq_pause", null); toast(`${neufs.length} message${neufs.length > 1 ? "s" : ""} pas lu${neufs.length > 1 ? "s" : ""} : Claude ne répond pas`, "", null, 6000); }
        else { keep = neufs; LS.set("tempo_iq_pause", { n, until: Date.now() + n * 10 * 60e3 }); }
      } else { LS.set("tempo_iq_pause", null); if (typeof jvMsgVus === "function") jvMsgVus(neufs); }   // traité (ou planté après coup) : jamais une deuxième fois
      keep = keep.concat(plus);
    } else if (!CFG.key) {
      /* sans Claude : seulement les messages de tes contacts connus → « Répondre à … » */
      if (typeof jvMsgVus === "function") jvMsgVus(neufs);
      for (const e of neufs) {
        if (e.kind === "notif") continue;
        const kc = knownContact(e.who && !isNumLike(e.who) ? e.who : "", e.num); if (!kc && e.kind !== "chat") continue;
        const sp = kc ? kc.sp : "perso", name = kc ? kc.name : e.who, st = spaceState(sp), via = e.kind === "whatsapp" ? "wa" : e.kind === "chat" ? chatVia(e.app) : "sms";
        st.items.unshift({ id: uid(), created: Date.now(), done: false, doneAt: null, src: "téléphone", raw: e.body || "", title: "Répondre à " + name, cat: "message", ch: "", u: 2, due: today(), time: null, note: (viaName(via) + " : " + (e.body || "")).slice(0, 220), mail: { to: name, subject: "", body: "", via }, orig: null });
        putSpace(sp, st);
      }
    }
  }
  // ce qui est arrivé pendant qu'on lisait reste dans la file
  { const vus = new Set(q0.map(clef)); LS.set("tempo_iq", keep.concat((LS.get("tempo_iq", []) || []).filter(e => !vus.has(clef(e))))); }
  render();
  if (COLIS_NEWS.length) setTimeout(colisToast, nCalls ? 5400 : 200);
  if (nCalls) toast(nCalls === 1 ? `${IC.tel} appel manqué · ${callNames[0]} → à rappeler` : `${IC.tel} ${nCalls} appels manqués → à rappeler`, "", null, 5000);
  /* fin d'appel passé depuis le téléphone : on propose le compte rendu (si c'est un contact connu) */
  const end = ends.filter(e => Date.now() - Date.parse(e.at) < 30 * 60000).pop();
  if (end && !S.pendingAck) {
    const raw = end.who && !isNumLike(end.who) ? end.who : "", kc = knownContact(raw, end.num);
    if (kc || raw) {
      const who = (kc && kc.name) || raw, sp = (kc && kc.sp) || SPACE, f = norm(who).split(" ")[0];
      const task = spaceState(sp).items.find(i => !i.done && i.cat === "appel" && norm(i.title).includes(f));
      setTimeout(() => Date.now() - DEBRIEF_AT < 60000 || toast(task ? `appel avec ${who} · « ${task.title} » c'est réglé ?` : `appel avec ${who} · un compte rendu ?`, "dicter", () => startListen({ cr: { id: task ? task.id : null, title: task ? task.title : "", who, sp } }), 12000), nCalls ? 5400 : 300);
    }
  }
  } finally { inboxRunning = false; }   // une erreur ne bloque plus la file jusqu'au redémarrage
}


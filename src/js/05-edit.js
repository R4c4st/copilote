/* ===== edit ===== */
let cur = null;
const SLOT_SET = {
  now: i => { i.due = today(); i.time = null; i.u = 3; },
  matin: i => { i.due = today(); i.time = "09:00"; },
  aprem: i => { i.due = today(); i.time = "14:00"; },
  soir: i => { i.due = today(); i.time = "17:30"; },
  demain: i => { i.due = ymd(addDays(1)); i.time = i.time || null; },
  semaine: i => { i.due = null; i.time = null; i.u = 2; },
  tard: i => { i.due = null; i.time = null; i.u = 1; }
};
function draft(){ return { u: +$("eUrg").dataset.v, due: $("eDate").value || null, time: $("eTime").value || null }; }
function paintSlots(){
  const b = bucket(draft());
  $("eSlot").innerHTML = SLOTS.filter(s => s[0] !== "today").map(([k, l]) => `<button data-s="${k}" class="${b === k ? "on" : ""}">${l}</button>`).join("");
}
function setU(u){ $("eUrg").dataset.v = u; [...$("eUrg").children].forEach(b => b.classList.toggle("on", +b.dataset.u === u)); paintSlots(); }
$("eSlot").onclick = e => {
  const b = e.target.closest("button"); if (!b) return;
  const d = draft(); SLOT_SET[b.dataset.s](d);
  $("eDate").value = d.due || ""; $("eTime").value = d.time || ""; setU(d.u);
};
$("eUrg").onclick = e => { const b = e.target.closest("button"); if (b) setU(+b.dataset.u); };
$("eDate").onchange = $("eTime").onchange = paintSlots;
$("eCat").onchange = () => { $("eMemoRow").style.display = $("eCat").value === "memo" ? "" : "none"; };
function openEdit(it){
  cur = it;
  $("eCat").innerHTML = Object.entries(CATS).map(([k, v]) => `<option value="${k}">${v}</option>`).join("");
  const names = [...new Set([...chantiers().map(c => c.name), ...S.items.map(i => i.ch).filter(Boolean)])];
  $("eCh").innerHTML = `<option value="">—</option>` + names.map(n => `<option>${esc(n)}</option>`).join("");
  $("eTitle").value = it.title; $("eCat").value = it.cat; $("eCh").value = it.ch || "";
  $("eRec").value = it.rec || "";
  $("eRb").innerHTML = Object.entries(RB()).map(([k, v]) => `<option value="${k}">${v}</option>`).join("");
  $("eRb").value = it.rb || "info"; $("eAmt").value = it.amount != null ? String(it.amount).replace(".", ",") : "";
  $("eMemoRow").style.display = isMemo(it) ? "" : "none";
  const hideM = isMemo(it) ? "none" : "";
  [$("eSlot"), $("eSlot").previousElementSibling, $("eUrg"), $("eUrg").previousElementSibling, $("eRec"), $("eRec").previousElementSibling, $("eTime").parentNode, $("eMk")].forEach(e => e.style.display = hideM);
  $("eDate").value = it.due || ""; $("eTime").value = it.time || ""; $("eNote").value = it.note || "";
  $("lCh").textContent = SPACE === "perso" ? "Thème" : "Chantier";
  setU(it.u); paintMail(); if (isMemo(it)) $("eMk").style.display = "none"; show("edit");
}
function paintMail(){
  const m = cur && cur.mail;
  $("eMailBox").style.display = m ? "" : "none"; $("eMk").style.display = m ? "none" : "";
  if (!m) return;
  const c = findContact(m.to || ""), sms = cur.cat === "message";
  $("eTo").value = sms ? (m.phone || (c && c.phone) || "") : (m.email || (c && c.email) || "");
  $("eTo").placeholder = (sms ? "numéro de " : "adresse de ") + (m.to || "…");
  $("eSubj").style.display = sms ? "none" : ""; $("eBody").rows = sms ? 4 : 7;
  $("eSend").textContent = sms ? "texto" : "envoyer le mail";
  $("eWa").style.display = sms ? "" : "none";
  $("eSubj").value = m.subject || ""; $("eBody").value = m.body || "";
}
function keepMail(){ if (cur && cur.mail) Object.assign(cur.mail, cur.cat === "message" ? { phone: $("eTo").value.trim(), body: $("eBody").value } : { email: $("eTo").value.trim(), subject: $("eSubj").value, body: $("eBody").value }); }
async function makeMail(){
  if (!cur) return;
  const draftIt = Object.assign({}, cur, { title: $("eTitle").value, ch: $("eCh").value, note: $("eNote").value });
  let m = null;
  if (CFG.key) { $("eMk").textContent = "Claude rédige…"; $("eReMail").textContent = "…"; try { m = await aiMail(draftIt); } catch (e) { toast("Claude injoignable"); } }
  if (!m) m = localMail(draftIt.raw || draftIt.title, draftIt.title) || { to: (contacts()[0] || {}).name || "", subject: draftIt.title, body: `Bonjour,\n\n${draftIt.title}.\n\nMerci,\n${myName()}` };
  cur.mail = { to: m.to || "", subject: m.subject || draftIt.title, body: m.body || "" };
  if (cur.cat !== "message") { cur.cat = "mail"; $("eCat").value = "mail"; }
  $("eMk").innerHTML = icoSvg(IC.mail) + "préparer un message"; $("eReMail").textContent = "réécrire";
  save(); paintMail();
}
$("eMk").onclick = makeMail;
$("eMk").innerHTML = icoSvg(IC.mail) + "préparer un message";
$("eReMail").onclick = makeMail;
$("eCopy").onclick = async () => { try { await navigator.clipboard.writeText($("eSubj").value + "\n\n" + $("eBody").value); toast("copié"); } catch (e) {} };
$("eSend").onclick = () => { if (!cur) return; keepMail(); if (cur.cat === "message") { cur.mail.via = "sms"; sendSms(cur); } else sendMail(cur); };
$("eWa").onclick = () => { if (!cur) return; keepMail(); cur.mail.via = "wa"; sendSms(cur); };
/* choix simple dans une petite feuille (réutilise celle du retour d'appel) */
function choose(lab, title, opts){
  return new Promise(res => {
    $("ackLab").textContent = lab; $("ackTitle").textContent = title;
    $("ackList").innerHTML = opts.map((l, n) => `<button data-n="${n}">${esc(l)}</button>`).join("") + `<button data-n="-1" style="color:var(--mut)">annuler</button>`;
    $("ackList").onclick = e => { const b = e.target.closest("button"); if (!b) return; hide(); const n = +b.dataset.n; res(n < 0 ? null : n); };
    show("ack");
  });
}
const PERSO_MAIL = /@(gmail|googlemail|hotmail|outlook|live|msn|yahoo|ymail|orange|wanadoo|free|sfr|neuf|bbox|laposte|icloud|me|mac|aol|gmx|proton(mail)?)\./i;
/* l'adresse d'un contact dans le répertoire du téléphone : la pro en espace pro, la perso en espace perso */
async function phoneEmails(who){
  const first = (who || "").trim().split(/\s+/)[0] || ""; if (first.length < 2) return [];
  const words = norm(who).split(/\s+/).filter(Boolean), out = [];
  for (const q of [...new Set([first, norm(first)])]) {
    const r = await tn("searchContacts", { q });
    for (const c of ((r && r.contacts) || [])) {
      const n = norm(c.name); if (!words.every(w => n.includes(w))) continue;
      for (const e of (c.emails || [])) if (!out.some(o => o.email.toLowerCase() === e.toLowerCase())) out.push({ name: c.name, email: e });
    }
    if (out.length) break;
  }
  const pref = out.filter(o => (SPACE === "pro") !== PERSO_MAIL.test(o.email));
  return pref.length ? pref.concat(out.filter(o => !pref.includes(o))) : out;
}
async function sendMail(it, picked){
  const m = it.mail, c = findContact(m.to || "");
  let to = ((m.email || "") || (c && c.email) || "").trim();
  if (!to && NATIVE && m.to && !picked) {
    const found = await phoneEmails(m.to);
    const best = found.filter(o => (SPACE === "pro") !== PERSO_MAIL.test(o.email));
    if (found.length === 1 || best.length === 1) to = (found.length === 1 ? found[0] : best[0]).email;
    else if (found.length > 1) {
      const n = await choose("Adresse de " + m.to, "Laquelle ?", found.map(o => o.email + (found.some(x => x.name !== o.name) ? " · " + o.name : "")));
      if (n == null) return; to = found[n].email;
    }
    if (to) { m.email = to; if (c) setContact(c.name, { email: to }); else upsertContact(m.to, to, ""); save(); toast(`adresse de ${m.to} retenue · ${to}`, "", null, 3500); }
  }
  if (!to && PICK && !picked) {
    hide();
    toast(`pas d'adresse pour ${m.to || "ce mail"}`, "choisir le contact", async () => {
      const k = await pickOne(m.to || ""); if (k && k.email) m.email = k.email; save(); sendMail(it, true);
    });
    return;
  }
  if (to && c && !c.email) setContact(c.name, { email: to });
  location.href = `mailto:${encodeURIComponent(to).replace(/%40/g, "@")}?subject=${encodeURIComponent(m.subject || "")}&body=${encodeURIComponent(m.body || "")}`;
  if (!to) setTimeout(() => toast(`pas d'adresse pour ${m.to || "ce mail"} : tape-la dans Outlook`), 300);
  waitAck(it, "mail", m.to);
}
$("eSave").onclick = () => {
  if (!cur) return;
  keepMail();
  const d = draft();
  Object.assign(cur, { title: $("eTitle").value.trim() || cur.title, cat: $("eCat").value, ch: $("eCh").value, u: d.u, due: d.due, time: d.time, note: $("eNote").value.trim(), notified: false, rec: $("eRec").value || null });
  if (isMemo(cur)) { cur.rb = $("eRb").value; const a = parseFloat(($("eAmt").value || "").replace(",", ".")); cur.amount = isNaN(a) ? undefined : a; if (!cur.due) cur.due = today(); }
  if (cur.rec && !cur.due) cur.due = today();
  if (cur.time && !cur.due) cur.due = today();
  const o = cur.orig;
  if (o && (o.cat !== cur.cat || o.ch !== cur.ch || o.u !== cur.u || o.slot !== bucket(cur))) {
    CFG.learn = (CFG.learn || []).filter(l => l.id !== cur.id);
    CFG.learn.push({ id: cur.id, t: (cur.raw && cur.raw.length < 160 ? cur.raw : cur.title), cat: cur.cat, ch: cur.ch, u: cur.u, slot: SLOTS.find(s => s[0] === bucket(cur))[1] });
    CFG.learn = CFG.learn.slice(-40); saveCfg();
  }
  const edited = cur; save(); closeEdit(); render(); calSync(edited);
};
$("eDel").onclick = () => {
  if (!cur) return; const it0 = cur; let idx = S.items.indexOf(it0); if (idx < 0) idx = S.items.findIndex(i => i.id === it0.id);
  if (idx < 0) { closeEdit(); render(); return; }   // déjà parti : on ne retire jamais une autre ligne à sa place
  const it = S.items[idx];
  S.items = S.items.filter(i => i !== it && i.id !== it.id); save(); closeEdit(); render(); calDel(it);
  toast("supprimé", "annuler", () => { if (S.items.some(i => i.id === it.id)) return; S.items.splice(Math.min(idx, S.items.length), 0, it); save(); render(); if ($("memos").classList.contains("show")) paintMemos(); if ($("hist").classList.contains("show")) paintHist(); calSync(it); });
};
/* agenda Outlook : ouvre l'événement pré-rempli */
function agendaUrl(o){
  const dv = o.due || today(), t = o.time;
  let st, en;
  const dur = o.cat === "rdv" ? 60 : 30;
  if (t) { const [H, M] = t.split(":").map(Number), e = new Date(2000, 0, 1, H, M + dur); st = `${dv}T${t}:00`; en = `${dv}T${pad(e.getHours())}:${pad(e.getMinutes())}:00`; }
  else { st = dv; en = ymd(addDays(1, new Date(dv + "T12:00"))); }
  const q = new URLSearchParams({ path: "/calendar/action/compose", rru: "addevent", subject: (o.ch ? "[" + o.ch + "] " : "") + o.title, body: o.note || "", startdt: st, enddt: en, allday: t ? "false" : "true" });
  return "https://outlook.live.com/calendar/0/deeplink/compose?" + q.toString();
}
/* Android : ouvre directement l'appli agenda du téléphone (Outlook, Samsung Agenda, Google Agenda…) */
const IS_ANDROID = /Android/i.test(navigator.userAgent);
function agendaIntent(o){
  const dv = o.due || today(), dur = o.cat === "rdv" ? 60 : 30;
  let b, e, all = !o.time;
  if (o.time) { b = new Date(`${dv}T${o.time}:00`); e = new Date(b.getTime() + dur * 60000); }
  else { b = new Date(`${dv}T00:00:00`); e = new Date(b.getTime() + 86400000); }
  const x = v => encodeURIComponent(v || "");
  return "intent://#Intent;action=android.intent.action.INSERT;type=vnd.android.cursor.dir/event"
    + ";S.title=" + x((o.ch ? "[" + o.ch + "] " : "") + o.title)
    + ";S.description=" + x(o.note || "")
    + ";l.beginTime=" + b.getTime() + ";l.endTime=" + e.getTime() + ";B.allDay=" + (all ? "true" : "false")
    + ";end";
}
function icsFile(o){
  const dv = (o.due || today()).replace(/-/g, ""), dur = o.cat === "rdv" ? 60 : 30;
  const esc2 = t => (t || "").replace(/[\\,;]/g, m => "\\" + m).replace(/\n/g, "\\n");
  let when;
  if (o.time) { const [H, M] = o.time.split(":").map(Number), e = new Date(2000, 0, 1, H, M + dur);
    when = `DTSTART;TZID=Europe/Paris:${dv}T${pad(H)}${pad(M)}00\r\nDTEND;TZID=Europe/Paris:${dv}T${pad(e.getHours())}${pad(e.getMinutes())}00`; }
  else when = `DTSTART;VALUE=DATE:${dv}\r\nDTEND;VALUE=DATE:${ymd(addDays(1, new Date((o.due || today()) + "T12:00"))).replace(/-/g, "")}`;
  const ics = ["BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Rc4st//Jarvis//FR", "BEGIN:VEVENT", "UID:" + uid() + "@tempo",
    "DTSTAMP:" + new Date().toISOString().replace(/[-:]/g, "").slice(0, 15) + "Z", when, "SUMMARY:" + esc2((o.ch ? "[" + o.ch + "] " : "") + o.title),
    "DESCRIPTION:" + esc2(o.note || ""), "BEGIN:VALARM", "TRIGGER:-PT15M", "ACTION:DISPLAY", "DESCRIPTION:Rappel", "END:VALARM", "END:VEVENT", "END:VCALENDAR"].join("\r\n");
  return new File([ics], "rdv.ics", { type: "text/calendar" });
}
async function agendaFile(o){
  const f = icsFile(o);
  try { if (navigator.canShare && navigator.canShare({ files: [f] })) { await navigator.share({ files: [f], title: o.title }); return; } } catch (e) { if (e && e.name === "AbortError") return; }
  const a = document.createElement("a"); a.href = URL.createObjectURL(f); a.download = "rdv.ics"; a.click();
  toast("fichier agenda téléchargé · ouvre-le depuis la notification");
}
function openAgenda(o){
  if (NATIVE) {
    const dv = o.due || today(), dur = o.cat === "rdv" ? 60 : 30, b = o.time ? new Date(`${dv}T${o.time}:00`) : new Date(`${dv}T00:00:00`);
    tn("calendarInsert", { title: (o.ch ? "[" + o.ch + "] " : "") + o.title, description: o.note || "", begin: b.getTime(), end: b.getTime() + (o.time ? dur * 60000 : 86400000), allDay: !o.time });
    return;
  }
  if (!IS_ANDROID) { window.open(agendaUrl(o), "_blank"); return; }
  let left = false; const mark = () => { left = true; };
  document.addEventListener("visibilitychange", mark, { once: true });
  try { location.href = agendaIntent(o); } catch (e) {}
  setTimeout(() => {
    document.removeEventListener("visibilitychange", mark);
    if (!left && document.visibilityState === "visible") toast("l'agenda ne s'est pas ouvert", "autre méthode", () => agendaFile(o), 9000);
  }, 1800);
}
function addToAgenda(it){ openAgenda(it); it.inCal = Date.now(); save(); render(); }
const wantsAgenda = i => i.due && !i.done && !i.inCal && (i.cat === "rdv" || (i.time && i.cat !== "courses" && i.cat !== "memo" && /\b(rdv|rendez|reunion|visite|vpi|coiffeur|medecin|dentiste|garage|rappel)\b/.test(norm(i.title))));
$("eCal").onclick = () => {
  if (!cur) return;
  const o = { title: $("eTitle").value, ch: $("eCh").value, note: $("eNote").value, due: $("eDate").value || today(), time: $("eTime").value, cat: $("eCat").value };
  if (gOn()) { const it = cur; Object.assign(it, { title: o.title, ch: o.ch, note: o.note, due: o.due, time: o.time || null, gForce: true }); save(); gSync(it); toast("envoyé dans Google Agenda"); return; }
  openAgenda(o); cur.inCal = Date.now(); save();
};
$("eFocus").onclick = () => { if (!cur) return; const id = cur.id; hide(); setTimeout(() => startFocus(id, SPACE), 150); };
$("eShare").onclick = async () => {
  const txt = ($("eCh").value ? "[" + $("eCh").value + "] " : "") + $("eTitle").value + ($("eNote").value ? "\n" + $("eNote").value : "");
  if (NATIVE) { tn("share", { text: txt, title: "Envoyer" }); return; }
  try { if (navigator.share) await navigator.share({ text: txt }); else { await navigator.clipboard.writeText(txt); toast("copié"); } } catch (e) {}
};

/* ===== settings ===== */
$("bSet").onclick = () => show("menu");
$("mHist").onclick = () => { hide(); setTimeout(openHist, 60); };
$("mMemo").onclick = () => { hide(); setTimeout(openMemos, 60); };

/* mémos & frais */
let mRb = "depense", mShowPaid = false;
function openMemos(){ const has = k => S.items.some(i => isMemo(i) && i.rb === k); mRb = has("depense") ? "depense" : has("info") ? "info" : has("idee") ? "idee" : "depense"; paintMemos(); show("memos"); }
function paintMemos(){
  const rb = RB();
  $("mTabs").innerHTML = Object.entries(rb).map(([k, v]) => `<button data-r="${k}" class="${mRb === k ? "on" : ""}" style="font-size:18px">${k === "depense" ? (SPACE === "pro" ? "frais" : "dépenses") : v}</button>`).join("");
  const all = S.items.filter(i => isMemo(i) && (i.rb || "info") === mRb).sort((a, b) => (b.due || "").localeCompare(a.due || "") || b.created - a.created);
  let head = "", list = all;
  if (mRb === "depense") {
    const open = all.filter(i => !i.done), paid = all.filter(i => i.done);
    const tot = open.reduce((a, i) => a + (+i.amount || 0), 0);
    head = `<div style="font-size:13px;letter-spacing:1.6px;text-transform:uppercase;color:var(--mut)">${SPACE === "pro" ? "à te faire rembourser" : "en cours"}</div>
      <div style="font-size:40px;font-weight:200;margin:4px 0 14px">${eur(tot)}</div>
      ${open.length ? `<div style="display:flex;flex-wrap:wrap;gap:10px 22px;font-size:14px;white-space:nowrap"><button id="mSend" style="color:rgb(var(--glow));font-weight:500">envoyer la note de frais</button><button id="mCopy" style="color:var(--mut)">copier</button><button id="mPaid" style="color:var(--mut)">tout remboursé</button></div>` : ""}`;
    list = mShowPaid ? open.concat(paid) : open;
    if (paid.length) head += `<button id="mTogglePaid" class="farbar" style="margin-top:20px">${mShowPaid ? "masquer" : "voir"} les remboursés · ${paid.length}</button>`;
  }
  $("mHead").innerHTML = head;
  $("mList").innerHTML = list.length ? list.map(i => {
    const d = i.due ? new Date(i.due + "T12:00") : null;
    const MA = ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."];
    const sub = [d ? d.getDate() + " " + MA[d.getMonth()] : "", ...(i.rb === "depense" && typeof sejFraisSub === "function" ? sejFraisSub(i) : [i.ch]), i.note].filter(Boolean).join(" · ");
    return `<div class="it${i.done ? " done" : ""}" data-id="${i.id}">${i.rb === "depense" ? `<button class="dot" data-a="done" aria-label="remboursé"></button>` : `<span class="dot" style="opacity:.5"></span>`}
      <div class="tx" data-a="edit"><div class="tt">${esc(i.title)}</div>${sub ? `<div class="sub">${esc(sub)}</div>` : ""}</div>
      ${i.rb === "depense" ? `<div style="font-size:17px;font-weight:300;white-space:nowrap">${eur(i.amount)}</div>` : ""}</div>`;
  }).join("") : `<p class="empty" style="margin-top:30px">${mRb === "depense" ? "aucun frais en attente. dis « j'ai payé 45 € d'essence pour Ville Lambda »." : mRb === "info" ? "aucune info. dis « note que… »." : "aucune idée. dis « idée : … »."}</p>`;
}
function noteDeFrais(){
  const open = S.items.filter(i => isMemo(i) && i.rb === "depense" && !i.done).sort((a, b) => (a.due || "").localeCompare(b.due || ""));
  const tot = open.reduce((a, i) => a + (+i.amount || 0), 0);
  const lines = open.map(i => { const d = new Date((i.due || today()) + "T12:00"); return `${pad(d.getDate())}/${pad(d.getMonth() + 1)} · ${i.title}${typeof sejFraisLieu === "function" ? sejFraisLieu(i) : i.ch ? " · " + i.ch : ""}${i.note ? " (" + i.note + ")" : ""} · ${eur(i.amount)}`; });
  const d = new Date();
  return { subject: `Note de frais — ${fullName()} — ${MO[d.getMonth()]} ${d.getFullYear()}`,
    body: `Bonjour,\n\nVoici mes frais à rembourser :\n\n${lines.join("\n")}\n\nTotal : ${eur(tot)}\n\nLes justificatifs suivent.\n\nMerci,\n${myName()}` };
}
$("memos").addEventListener("click", e => {
  const t = e.target.closest("[data-r]"); if (t) { mRb = t.dataset.r; mShowPaid = false; paintMemos(); return; }
  if (e.target.closest("#mTogglePaid")) { mShowPaid = !mShowPaid; paintMemos(); return; }
  if (e.target.closest("#mSend")) { const n = noteDeFrais(); location.href = `mailto:?subject=${encodeURIComponent(n.subject)}&body=${encodeURIComponent(n.body)}`; return; }
  if (e.target.closest("#mCopy")) { const n = noteDeFrais(); navigator.clipboard.writeText(n.subject + "\n\n" + n.body).then(() => toast("copié")).catch(() => {}); return; }
  if (e.target.closest("#mPaid")) {
    const open = S.items.filter(i => isMemo(i) && i.rb === "depense" && !i.done);
    open.forEach(i => { i.done = true; i.doneAt = Date.now(); }); save(); paintMemos(); render();
    toast(`${open.length} remboursé${open.length > 1 ? "s" : ""}`, "annuler", () => { open.forEach(i => { i.done = false; i.doneAt = null; }); save(); paintMemos(); render(); });
  }
}, true);
$("mClose").onclick = hide;
/* réglages · colis et applis lues */
function paintColisSet(){
  const n = colisOpen().length;
  $("cState").textContent = (n ? `${n} colis à retirer. ` : "") + "Nestor lit les SMS et notifications des transporteurs (Mondial Relay, InPost, Relais Colis, Vinted Go, Amazon…) et ne note chaque colis qu'une fois, avec son code ; les relances mettent juste la ligne à jour."
    + (gMailOk() ? " Gmail : lu ✓ (seulement les mails de colis)." : CFG.gmail ? (gOn() ? " Gmail : touche « autoriser Gmail » et coche l'accès aux e-mails." : " Gmail : connecte d'abord Google (plus haut).") : "");
  $("cGm").checked = !!CFG.gmail; $("cGmGo").style.display = CFG.gmail && !gMailOk() ? "" : "none";
}
$("cGm").onchange = () => { CFG.gmail = $("cGm").checked; saveCfg(); paintColisSet(); if (CFG.gmail && !gMailOk()) toast("touche « autoriser Gmail »"); };
$("cGmGo").onclick = () => { CFG.gmail = true; saveCfg(); gLogin(); };
$("cSee").onclick = () => openColis();
const APP_SUGG = /snapchat|vinted|amazon|mondial|relay|inpost|relais|colis|chronopost|colissimo|la poste|laposte|dpd|\bgls\b|\bups\b|dhl|fedex|pickup|cainiao|leboncoin|temu|shein|aliexpress|cdiscount|outlook|teams|messenger|instagram|telegram|signal|doctolib|sncf|17track|parcel/i;
const APP_DEFAULT = /snapchat|vinted|amazon|mondial|relay|inpost|relais colis|chronopost|colissimo|la poste|laposte|\bdpd\b|\bgls\b|\bups\b|pickup/i;
let appsAll = false, appsList = [];
async function loadApps(){
  if (NV < 3) return [];
  const r = await tn("getApps"); appsList = ((r && r.apps) || []).sort((a, b) => (b.watched - a.watched) || (b.seen - a.seen) || a.label.localeCompare(b.label));
  LS.set("tempo_apps", appsList.filter(a => APP_SUGG.test(a.label) || a.watched).map(a => ({ pkg: a.pkg, label: a.label })));
  return appsList;
}
/* première fois avec l'appli 1.0.3 : on coche d'office Snapchat et les applis de colis installées */
async function watchInit(){
  if (NV < 3 || CFG.watchInit) return;
  const apps = await loadApps(); if (!apps.length) return;
  const pkgs = apps.filter(a => APP_DEFAULT.test(a.label)).map(a => a.pkg);
  await tn("setWatch", { pkgs }); CFG.watch = pkgs; CFG.watchInit = true; saveCfg(); loadApps();
}
async function paintApps(){
  $("aBox").style.display = NV >= 3 ? "" : "none"; if (NV < 3) return;
  const apps = await loadApps(), wk = Date.now() - 7 * 864e5;
  const show = appsAll ? apps : apps.filter(a => a.watched || APP_SUGG.test(a.label) || a.seen > wk);
  $("aList").innerHTML = show.map(a => `<label class="small aRow"><input type="checkbox" data-pkg="${esc(a.pkg)}" style="width:auto"${a.watched ? " checked" : ""}> ${esc(a.label)}${a.seen > wk ? ` <span style="opacity:.6">· notifie</span>` : ""}</label>`).join("") || `<p class="small">aucune appli trouvée.</p>`;
  $("aMore").textContent = appsAll ? "seulement les suggestions" : "voir toutes mes applis";
}
$("aList").onchange = async () => {
  const on = new Set([...document.querySelectorAll("#aList input:checked")].map(x => x.dataset.pkg));
  const off = new Set([...document.querySelectorAll("#aList input:not(:checked)")].map(x => x.dataset.pkg));
  const pkgs = [...new Set((CFG.watch || []).filter(p => !off.has(p)).concat([...on]))];
  await tn("setWatch", { pkgs }); CFG.watch = pkgs; CFG.watchInit = true; saveCfg(); loadApps();
};
$("aMore").onclick = () => { appsAll = !appsAll; paintApps(); };
$("mSet").onclick = () => openReglages();
const openSettings = () => {
  $("sKey").value = CFG.key || ""; $("sTmdb").value = CFG.tkey || ""; $("sVille").value = CFG.ville || ""; $("sProfile").value = CFG.profile; $("sSign").value = CFG.meSign || ""; $("sCh").value = CFG.ch; $("sTeam").value = CFG.team;
  $("sMsId").value = CFG.msId || ""; $("sBook").value = CFG.bookWords == null ? "golf" : CFG.bookWords; $("sCal").checked = CFG.calSync !== false; paintG();
  $("sMsState").textContent = MS.rt || MS.at ? `connecté : ${MS.user || "Outlook"}. En espace perso, Nestor relève tes mails à l'ouverture (toutes les 20 min max) et via « mails » sous le rond. Les réservations sont lues dans tous les cas.` : "Colle l'ID de ton autorisation Microsoft (voir le guide), puis « connecter Outlook ». Nestor lit tes mails sans jamais en envoyer, déplacer ni supprimer.";
  const P = SPACE === "perso";
  $("lProf").textContent = (P ? "Qui je suis — vie privée" : "Qui je suis — travail") + " (lu par Claude à chaque tri)";
  $("lChs").textContent = P ? "Mes thèmes — Nom : mots-clés" : "Mes chantiers — Nom : mots-clés";
  $("lTeam").textContent = P ? "Mes proches (Nestor complète avec ta mémoire)" : "Mon équipe";
  $("lStyle").textContent = P ? "Ma façon d'écrire mes textos et mails perso" : "Ma façon d'écrire mes mails";
  $("sContacts").value = CFG.contacts; $("sPick").style.display = PICK ? "" : "none"; $("sStyle").value = CFG.style; $("sSil").value = String(CFG.silence); { const R = RIT(); $("rOn").checked = R.on; $("rM").value = R.matin; $("rS").value = R.soir; $("rW").value = R.semaine; $("sFoc").value = String(CFG.focusMin || 25); } $("sVis").value = CFG.visual === "rond" ? "rond" : "const"; $("sAg").checked = CFG.agenda !== false;
  const n = (CFG.learn || []).length; $("sLearn").textContent = n ? `Nestor a retenu ${n} correction${n > 1 ? "s" : ""} de ta part.` : "Quand tu corriges un classement, Nestor le retient pour la suite.";
  $("vMode").value = CFG.vMode === "voxtral" ? "voxtral" : "google"; $("vKey").value = CFG.mkey || ""; $("vCap").value = String(CFG.vCap || 2); $("vMax").value = String(CFG.vMax || 120);
  $("vSay").value = ["auto", "1", "0"].includes(CFG.vSay) ? CFG.vSay : "auto"; $("vAuto").checked = !!CFG.vAuto;
  paintVox(); if (CFG.mkey) voxSync().then(paintVox);
  paintInbox(); paintApp(); $("sMsg").value = CFG.msgScope || "connus"; $("sChat").value = CFG.chatWho || ""; paintColisSet(); paintApps();
  try { paintFond(); } catch (e) {}
};
$("vMode").onchange = paintVox;
const setSave = () => { const claudeWas = CFG.key; CFG.key = $("sKey").value.trim(); CFG.tkey = $("sTmdb").value.trim(); CFG.ville = $("sVille").value.trim(); CFG.profile = $("sProfile").value.trim() || DEFAULT_PROFILE; CFG.meSign = $("sSign").value.trim(); CFG.ch = $("sCh").value; CFG.team = $("sTeam").value; CFG.contacts = $("sContacts").value; CFG.style = $("sStyle").value.trim() || DEFAULT_STYLE; CFG.silence = +$("sSil").value; LS.set("tempo_ritcfg", { on: $("rOn").checked, matin: $("rM").value || "08:00", soir: $("rS").value || "18:30", semaine: $("rW").value || "19:00" }); CFG.focusMin = +$("sFoc").value; schedulePushSync(); CFG.visual = $("sVis").value; applyVisual(); CFG.agenda = $("sAg").checked; CFG.msId = $("sMsId").value.trim(); CFG.bookWords = $("sBook").value.trim(); CFG.calSync = $("sCal").checked; CFG.gAll = $("gAll").checked;
  const capWas = CFG.vCap, keyWas = CFG.mkey;
  CFG.msgScope = $("sMsg").value; CFG.chatWho = $("sChat").value.trim(); CFG.vMode = $("vMode").value; CFG.mkey = $("vKey").value.trim(); LS.set("tempo_voxoff", null); CFG.vCap = +$("vCap").value || 2; CFG.vMax = +$("vMax").value || 120; CFG.vSay = $("vSay").value; CFG.vAuto = $("vAuto").checked;
  if (CFG.mkey && (CFG.vCap !== capWas || CFG.mkey !== keyWas)) voxSync(true);
  saveCfg(); paintMailBtn(); render(); nuitMaj(true); jvVilleSitue();
  const msg = CFG.vMode === "voxtral" && CFG.mkey && CFG.mkey !== keyWas ? "Voxtral branché · plafond " + eur(CFG.vCap) + " par mois" : CFG.key && CFG.key !== claudeWas ? "Claude est branché" : ""; if (msg) toast(msg); };
$("sPick").onclick = pickMany;
$("rTry1").onclick = () => { hide(); setTimeout(() => openRitual("matin"), 150); };
$("rTry2").onclick = () => { hide(); setTimeout(() => openRitual("soir"), 150); };
$("rTry3").onclick = () => { hide(); setTimeout(() => openRitual("semaine"), 150); };
$("sForget").onclick = () => { CFG.learn = []; saveCfg(); $("sLearn").textContent = "Corrections oubliées."; };
$("sNotif").onclick = async () => {
  if (NATIVE) { lnReady = false; LS.set("tempo_push", false); return enablePush(); }
  enablePush();
};
$("sExp").onclick = () => {
  const json = JSON.stringify({ S, CFG: Object.assign({}, CFG, { key: "", mkey: "", tkey: "" }) }, null, 1);
  if (NATIVE) { tn("shareFile", { name: "tempo-" + today() + ".json", text: json, mime: "application/json", title: "Enregistrer la sauvegarde" }); return; }
  const b = new Blob([json], { type: "application/json" });
  const a = document.createElement("a"); a.href = URL.createObjectURL(b); a.download = "tempo-" + today() + ".json"; a.click();
};
$("sImp").onclick = () => $("sFile").click();
$("sFile").onchange = async e => {
  const f = e.target.files[0]; if (!f) return;
  try { const j = JSON.parse(await f.text()); if (j.S && j.S.items) { S = j.S; if (j.CFG) CFG = Object.assign(CFG, j.CFG, { key: CFG.key, mkey: CFG.mkey, tkey: CFG.tkey }); save(); saveCfg(); hide(); render(); toast("restauré"); } }
  catch (err) { toast("fichier illisible"); }
};

function show(id){ $("mask").classList.add("show"); $(id).classList.add("show"); }
/* ---------- réglages rangés comme ceux du téléphone : une page d'accueil, une page par thème ----------
   Les champs sont ceux d'avant, déplacés : chacun garde son rôle. Tout s'enregistre en revenant à l'accueil ou en fermant. */
var REG_CUR = "";
const REG_P = { nestor: "Nestor", voix: "Voix et dictée", memoire: "Mémoire et journal", journee: "Ma journée", moi: "Moi", connexions: "Connexions", appli: "Appli" };
function regVu(p){ const r = $("reg"); return !!(r && r.classList.contains("show") && (!p || REG_CUR === p)); }
function regPage(p){
  REG_CUR = REG_P[p] ? p : "";
  $("regHome").style.display = REG_CUR ? "none" : "";
  Object.keys(REG_P).forEach(k => { $("regP-" + k).style.display = k === REG_CUR ? "" : "none"; });
  $("regT").textContent = REG_CUR ? REG_P[REG_CUR] : "réglages";
  $("regBack").style.display = REG_CUR ? "" : "none";
  if (REG_CUR) { try { paintMem(); } catch (e) {} } else regSubs();
  regMemLock(); $("reg").scrollTop = 0;
}
function regMemLock(){ const b = $("regMemLock"); if (b) b.style.display = MEM.key ? "none" : ""; }
function regSubs(){
  try { const c = jvCurseurs(); $("regSub-nestor").textContent = `impertinence ${c.impertinence} % · ce qu'il a appris, carnet de blagues, bêta, carnet`; } catch (e) {}   // v148 : un seul curseur
  try { const o = $("cvVoix") && $("cvVoix").selectedOptions[0]; $("regSub-voix").textContent = (o ? o.textContent.trim() + " · " : "") + "quand il parle, la dictée"; } catch (e) {}
  try { if (MEM.key) { const n = MEM.items.size, l = jvLieux().length; $("regSub-memoire").textContent = `${l} lieu${l > 1 ? "x" : ""}, ${n} souvenir${n > 1 ? "s" : ""} · le journal de bord`; } } catch (e) {}
}
function openReglages(p){
  hide();
  setTimeout(async () => {
    try { openSettings(); } catch (e) {}
    regPage(p || ""); show("reg");
    try { if (await memUnlock()) { regMemLock(); if (REG_CUR) paintMem(); else regSubs(); } } catch (e) {}
  }, 60);
}
function hide(){ if (regVu()) { try { setSave(); } catch (e) {} } $("mask").classList.remove("show"); document.querySelectorAll(".sheet").forEach(s => s.classList.remove("show")); cur = null; }
function closeEdit(){
  const under = ["memos", "hist"].find(id => $(id).classList.contains("show"));
  if (!under) { hide(); return; }
  $("edit").classList.remove("show"); cur = null;
  if (under === "memos") paintMemos(); else paintHist();
}
$("mask").onclick = hide;

/* ===== voice ===== */
const SR = NATIVE ? NativeSR : (window.SpeechRecognition || window.webkitSpeechRecognition);
let rec = null, finalTxt = "", interim = "", listening = false, typing = false, silT = null;
const hint = t => { $("hint").textContent = t; };
/* pulsar : des vagues de lumière à un rythme libre, comme des pensées */
const rnd = (a, b) => a + Math.random() * (b - a);
function spawnPulse(strong){
  const R = $("ring"); if (!R || document.hidden || CFG.visual !== "rond") return;
  const p = document.createElement("span"); p.className = "pulse";
  const big = strong ? rnd(1.6, 2.25) : rnd(1.25, 2.0), dx = rnd(-7, 7), dy = rnd(-7, 7);
  R.insertBefore(p, R.querySelector(".core"));
  const dur = strong ? rnd(1600, 2600) : rnd(3200, 6200), peak = strong ? rnd(.75, 1) : rnd(.45, .95);
  p.animate([
    { transform: `translate(0,0) scale(${rnd(.08, .22)})`, opacity: 0 },
    { transform: `translate(${dx * .4}px,${dy * .4}px) scale(${big * .35})`, opacity: peak, offset: rnd(.12, .25) },
    { transform: `translate(${dx}px,${dy}px) scale(${big})`, opacity: 0 }
  ], { duration: dur, easing: "cubic-bezier(.2,.6,.3,1)" }).onfinish = () => p.remove();
}
(function pulseLoop(){
  const R = $("ring"), st = R && R.classList.contains("think") ? "think" : R && R.classList.contains("on") ? "on" : "idle";
  spawnPulse(st !== "idle");
  if (st === "idle" && Math.random() < .28) setTimeout(() => spawnPulse(false), rnd(180, 600));
  const next = st === "think" ? rnd(220, 620) : st === "on" ? rnd(350, 1100) : rnd(700, 3200);
  setTimeout(pulseLoop, next);
})();

/* constellation : des points de lumière épars qui se rassemblent quand tu parles et se relient quand Claude réfléchit */
const CV = $("constel"), CX = CV.getContext("2d"), CW = 320, CC = CW / 2;
let PTS = [], kickT = -1e9, glowRGB = "46,184,196", cvDpr = 0;
var CVK = 1, cvR = 1, cvStarK = 1;   // v163 : l'écran maison agrandit l'écart (CVK) ; points et fils gardent la finesse du téléphone (cvR)
const isConst = () => CFG.visual !== "rond";
function applyVisual(){ document.body.classList.toggle("const", isConst()); glowRGB = getComputedStyle(document.body).getPropertyValue("--glow").trim() || glowRGB; }
/* la sphère : u = hauteur (-1 à 1), l = tour ; rend l'écart au centre, la profondeur z (devant > 0) et le grossissement */
let cvTx = 0, cvTy = 0, cvPx = 0, cvPy = 0, cvG0 = null, cvB0 = null;
function cvProj(u, l, r, yaw, pitch){
  const q = Math.sqrt(Math.max(0, 1 - u * u)), x = q * Math.cos(l + yaw), z0 = -q * Math.sin(l + yaw);
  const y = u * Math.cos(pitch) - z0 * Math.sin(pitch), z = (u * Math.sin(pitch) + z0 * Math.cos(pitch)) * r / 142, k = 1 + z * .14;
  return { x: x * r * .94 * k, y: y * r * .94 * k, z, k, dp: Math.max(.3, Math.min(1.25, .85 + z * .6)) };
}
/* l'inclinaison du téléphone : le point neutre suit doucement la façon dont il le tient */
if (!matchMedia("(prefers-reduced-motion: reduce)").matches) window.addEventListener("deviceorientation", e => {
  if (e.gamma == null || e.beta == null) return;
  if (CFG.fondGyro === false) { cvTx = cvTy = 0; cvG0 = null; return; }
  if (cvG0 == null || Math.abs(e.gamma - cvG0) > 60 || Math.abs(e.beta - cvB0) > 60) { cvG0 = e.gamma; cvB0 = e.beta; }
  cvG0 += (e.gamma - cvG0) * .008; cvB0 += (e.beta - cvB0) * .008;
  cvTx = Math.max(-1.2, Math.min(1.2, (e.gamma - cvG0) / 22)); cvTy = Math.max(-1, Math.min(1, (e.beta - cvB0) / 22));
});
/* la constellation éclatée (vue jour) : au repos, toute la largeur, du sommet de l'arc jusqu'au texte du bas */
let cvE = 0, cvBox = null, cvBoxN = 0;
const frac = x => x - Math.floor(x);
function cvCadre(){
  const large = document.body.classList.contains("cielOn") && !document.body.classList.contains("maison");
  const h = $("hint"), repos = large && !listening && !typing && !$("acts").classList.contains("show") && !$("live").textContent && !/\b(on|think|parle)\b/.test($("ring").className);
  if (cvBoxN-- > 0 && cvBox && repos === cvBox.repos) return cvBox;
  cvBoxN = 20;
  const G = large && cielGeo();
  if (!G) { h.style.top = ""; if (cvBox) { cvBox = null; cvDpr = 0; CV.style.cssText = ""; } return null; }
  const sr = document.querySelector(".stage").getBoundingClientRect(), alt = $("alt").getBoundingClientRect(), hr = h.getBoundingClientRect(), dec = parseFloat(h.style.top) || 0;
  const bas0 = hr.bottom - sr.top - dec, saut = repos && alt.height ? Math.max(0, alt.top - sr.top - bas0 - 14) : 0;
  h.style.position = "relative"; h.style.top = saut + "px";
  const top = G.cy - G.ry + 8, bas = repos ? hr.top - sr.top - dec + saut - 6 : Math.max(G.cy + 160, cvBox ? cvBox.bas : 0);
  const dpr = window.devicePixelRatio || 1, r = $("ring"), W = G.W, H = Math.round(bas - top), sig = [W, H, G.cx, G.cy, top, dpr].join();
  if (!cvBox || cvBox.sig !== sig) {
    CV.width = Math.round(W * dpr); CV.height = Math.round(H * dpr); CX.setTransform(dpr, 0, 0, dpr, (G.cx - CC) * dpr, (G.cy - top - CC) * dpr);
    CV.style.cssText = `width:${W}px;height:${H}px;transform:none;left:${r.offsetWidth / 2 - G.cx}px;top:${r.offsetHeight / 2 - (G.cy - top)}px`;
  }
  return cvBox = { sig, repos, bas: repos ? 0 : bas, hw: W / 2 - 12, hh: H / 2 - 10, dy: top + H / 2 - G.cy };
}
/* place à l'écran : le disque de la sphère, étiré vers les coins */
function cvPlace(o, q){
  let x = q.x, y = q.y;
  if (cvBox && cvE > .001) {
    const d = Math.hypot(x, y) || 1, f = Math.pow(Math.max(Math.abs(x), Math.abs(y)) / d || 1, -.65) / 134, c = v => Math.max(-1, Math.min(1, v));
    x += (c(x * f) * cvBox.hw - x) * cvE; y += (c(y * f) * cvBox.hh + cvBox.dy - y) * cvE;
  }
  o.x = CC + x; o.y = CC + y;
}
function cvInit(){
  const dpr = window.devicePixelRatio || 1, k = dpr * CVK;
  if (!cvBox && k !== cvDpr) { cvDpr = k; CV.width = Math.round(CW * k); CV.height = Math.round(CW * k); CX.setTransform(k, 0, 0, k, 0, 0); CV.style.width = CV.style.height = CVK === 1 ? "" : Math.round(CW * CVK) + "px"; }
  if (!PTS.length) for (let i = 0; i < 84; i++) {
    const a = i * 2.39996, r = 30 + Math.sqrt(frac(i * .7549 + .2)) * 112;   // suite dorée : pas d'amas
    PTS.push({ x: CC, y: CC, z: 0, k: 1, dp: 1, u: frac(i * .5698 + .1) * 2 - 1, sr: r, su: 0, a, r, s: .6 + Math.random() * 1.6, ph: Math.random() * 6.283, sp: (Math.random() - .5) * .0022, orb: i % 3 });
  }
  for (let i = 0; i < PTS.length; i++) if (!PTS[i].dd) PTS[i].dd = cvDendrites(i, PTS[i].s);
}
/* les fines ramifications d'un neurone, comme sur le fond d'écran : des branches courbes, parfois fourchues (écarts au centre du point) */
function cvDendrites(i, s){
  const h = k => frac(Math.sin(i * 91.7 + k * 47.3) * 43758.5), n = s > 1.6 ? 6 : s > 1.1 ? 4 : 2, out = [];
  for (let b = 0; b < n; b++) {
    const a = h(1) * 6.283 + b * 6.283 / n + (h(b * 7 + 2) - .5) * 1.1, L = (3.5 + h(b * 7 + 3) * 6) * (.7 + s * .25), t = (h(b * 7 + 4) - .5) * 1.3;
    const mx = Math.cos(a) * L * .55, my = Math.sin(a) * L * .55, ex = Math.cos(a + t * .6) * L, ey = Math.sin(a + t * .6) * L;
    out.push([0, 0, Math.cos(a - t * .35) * L * .32, Math.sin(a - t * .35) * L * .32, mx, my], [mx, my, (mx + ex) / 2, (my + ey) / 2, ex, ey]);
    if (h(b * 7 + 5) > .4) { const c = a - (t < 0 ? -.8 : .8); out.push([mx, my, mx + Math.cos(c) * L * .2, my + Math.sin(c) * L * .2, mx + Math.cos(c - t * .5) * L * .42, my + Math.sin(c - t * .5) * L * .42]); }
  }
  return out;
}
/* les dendrites ne bougent pas : dessinées une fois par neurone à la résolution de l'écran, puis recopiées */
function cvBuisson(p, ech, rgb){
  const cle = [rgb, ech].join();
  if (p.bCle !== cle) {
    const E = Math.ceil(Math.max(...p.dd.map(q => Math.max(Math.abs(q[4]), Math.abs(q[5]))))) + 1, c = p.b || (p.b = document.createElement("canvas"));
    c.width = c.height = Math.ceil(E * 2 * ech); const g = c.getContext("2d"); g.setTransform(ech, 0, 0, ech, c.width / 2, c.width / 2);
    g.strokeStyle = `rgb(${rgb})`; g.lineWidth = .34; g.lineCap = "round"; g.beginPath();
    for (const q of p.dd) { g.moveTo(q[0], q[1]); g.quadraticCurveTo(q[2], q[3], q[4], q[5]); }
    g.stroke(); p.bCle = cle; p.bE = c.width / 2 / ech;
  }
  return p.b;
}
/* traits fins regroupés par intensité : un seul tracé par niveau, pour le coût */
const CV_NIV = 8;
function cvTrace(paths, rgb, max, w){
  CX.lineWidth = w;
  paths.forEach((p, i) => { if (!p) return; CX.strokeStyle = `rgba(${rgb},${max * (i + .5) / CV_NIV})`; CX.stroke(p); });
}
const cvBac = (paths, v) => paths[Math.min(CV_NIV - 1, v * CV_NIV | 0)] ||= new Path2D();
/* halo très léger, dessiné une fois par couleur puis recopié */
const cvHalos = {};
function cvHalo(x, y, r, rgb, al){
  let c = cvHalos[rgb];
  if (!c) {
    c = cvHalos[rgb] = document.createElement("canvas"); c.width = c.height = 64;
    const g = c.getContext("2d"), d = g.createRadialGradient(32, 32, 0, 32, 32, 32);
    d.addColorStop(0, `rgba(${rgb},1)`); d.addColorStop(.3, `rgba(${rgb},.35)`); d.addColorStop(1, `rgba(${rgb},0)`); g.fillStyle = d; g.fillRect(0, 0, 64, 64);
  }
  const a0 = CX.globalAlpha; CX.globalAlpha = Math.max(0, Math.min(1, al)); CX.drawImage(c, x - r, y - r, r * 2, r * 2); CX.globalAlpha = a0;
}
function cvFrame(t){
  if (window.__cvPause) { requestAnimationFrame(cvFrame); return; }   // v169 : écran noir, rien ne se dessine
  requestAnimationFrame(cvFrame);
  if (!isConst() || document.hidden) return;
  cvCadre(); cvInit();
  cvE += ((cvBox && cvBox.repos ? 1 : 0) - cvE) * .09;
  const R = $("ring"), st = R.classList.contains("think") ? "think" : R.classList.contains("on") ? "on" : R.classList.contains("ok") ? "ok" : R.classList.contains("parle") ? "parle" : "idle";
  const kick = Math.max(0, 1 - (t - kickT) / 320), niv = st === "parle" ? +window.JV_NIV || 0 : 0;   // parle : Nestor répond, la constellation suit sa voix
  CX.clearRect(-CW, -CW, CW * 3, CW * 3);
  // v237 : en clair, des teintes d'encre et plus d'opacité ; en sombre, un rien plus lumineux (les épaisseurs ne bougent pas)
  const cl = document.body.classList, clair = !cl.contains("nuit") && !cl.contains("maison"), sombre = cl.contains("nuit") && !cl.contains("maison");
  const rgb = glowRGB.split(",").map(v => Math.round(clair ? v * .5 : sombre ? +v + (255 - v) * .12 : +v)).join();
  const fo = clair ? 1.9 : sombre ? 1.15 : 1, or = clair ? "160,102,8" : STAR_RGB, oo = clair ? 1.6 : 1;
  // lueur centrale
  const gl = CX.createRadialGradient(CC, CC, 0, CC, CC, (st === "idle" ? 70 : 95) * (1 + cvE * .9));
  gl.addColorStop(0, `rgba(${glowRGB},${st === "idle" ? .10 : .20 + kick * .2 + niv * .3})`); gl.addColorStop(1, `rgba(${glowRGB},0)`);
  CX.fillStyle = gl; const gr = (st === "idle" ? 70 : 95) * (1 + cvE * .9);
  CX.fillRect(CC - gr, CC - gr, gr * 2, gr * 2);
  cvPx += (cvTx - cvPx) * .08; cvPy += (cvTy - cvPy) * .08;
  const yaw = t * .00014 + cvPx * .9, pitch = .22 - cvPy * .7;
  const suivi = st === "idle" ? .03 : st === "think" ? .09 : st === "ok" ? .18 : .12;
  for (const p of PTS) {
    p.a += p.sp * (st === "think" ? 7 : st === "on" ? 2.2 : st === "parle" ? 1.8 : 1);
    let tr, u = p.u;
    if (st === "idle") tr = p.r + Math.sin(t / 1900 + p.ph) * 8;
    else if (st === "on") tr = 42 + (p.r - 34) * .36 - kick * 16;
    else if (st === "parle") tr = p.r * .9 + Math.sin(t / 1500 + p.ph) * 6 + niv * 30 * (.55 + .45 * Math.sin(p.ph * 5 + t / 160));
    else if (st === "think") { tr = [44, 76, 108][p.orb]; u = p.u * [.35, .6, .85][p.orb]; p.a += (p.orb % 2 ? -1 : 1) * 16.7 / (700 + p.orb * 420); }
    else tr = 5 + p.r * .06;
    p.sr += (tr - p.sr) * suivi; p.su += (u - p.su) * suivi;
    const q = cvProj(p.su, p.a, p.sr, yaw, pitch);
    cvPlace(p, q); p.z = q.z; p.k = q.k; p.dp = q.dp;
  }
  for (const s of STARS) { const q = cvProj(s.su, s.l, s.r, yaw, pitch); cvPlace(s, q); s.k = q.k; s.dp = q.dp; }
  // fils entre les pensées proches : des filaments courbes, et les dendrites de chaque neurone
  const maxD = st === "think" ? 42 : st === "on" ? 32 : st === "parle" ? 34 : 28, la = st === "think" ? .6 : st === "on" ? .48 + kick * .2 : st === "parle" ? .4 + niv * .35 : .36;
  const mD = maxD * (1 + cvE * .95), fils = [], ech = (window.devicePixelRatio || 1) * CVK * cvR, da = st === "idle" ? .36 : .48;
  for (let i = 0; i < PTS.length; i++) {
    const a = PTS[i];
    for (let j = i + 1; j < PTS.length; j++) {
      const b = PTS[j], dx = a.x - b.x, dy = a.y - b.y, d2 = dx * dx + dy * dy;
      if (d2 >= mD * mD || Math.abs(a.z - b.z) >= .7) continue;
      const v = Math.pow(1 - Math.sqrt(d2) / mD, .6) * Math.max(.45, Math.min(1.2, 1 + (a.z + b.z) * .55)), c = ((i * 7 + j * 13) % 9 - 4) * .045;
      if (v < .06) continue;
      const p = cvBac(fils, v); p.moveTo(a.x, a.y); p.quadraticCurveTo((a.x + b.x) / 2 - dy * c, (a.y + b.y) / 2 + dx * c, b.x, b.y);
    }
  }
  cvTrace(fils, rgb, Math.min(1, la * 1.25 * fo), cvR / (window.devicePixelRatio || 1));   // un pixel de l'écran
  for (const p of PTS) {
    const c = cvBuisson(p, ech, rgb), e = p.bE * p.k * cvR;
    CX.globalAlpha = Math.min(1, da * fo) * Math.min(1, p.dp); CX.drawImage(c, p.x - e, p.y - e, e * 2, e * 2);
  }
  CX.globalAlpha = 1;
  // points de lumière : un noyau minuscule et net, un halo léger sur les plus gros seulement
  for (const p of PTS) {
    const al = Math.max(0, Math.min(1, (.66 + .3 * Math.sin(t / 650 + p.ph) + (st === "idle" ? 0 : .2) + kick * .4 + niv * .35) * p.dp * (clair ? 1.45 : fo)));
    const rr = (.3 + p.s * .39) * p.k * cvR * (st === "on" ? 1.1 + kick * .9 : st === "think" ? 1.15 : st === "parle" ? 1 + niv * .9 : 1);
    if (p.s > 1.82) cvHalo(p.x, p.y, rr * 7, rgb, al * .42);
    CX.fillStyle = `rgba(${rgb},${al})`; CX.beginPath(); CX.arc(p.x, p.y, rr, 0, 6.283); CX.fill();
    if (p.s > 1.25 && !clair) { CX.fillStyle = `rgba(225,250,255,${al * .75})`; CX.beginPath(); CX.arc(p.x, p.y, rr * .5, 0, 6.283); CX.fill(); }
  }
  // ta semaine : chaque chose réglée allume une étoile dorée, reliée à la précédente
  if (STARS.length) {
    const dim = st === "on" || st === "think" || st === "parle" ? .3 : 1;
    for (let k = 1; k < STARS.length; k++) {   // des influx d'une étoile à l'autre, sans tracer le lien
      const a = STARS[k - 1], b = STARS[k];
      if (Math.hypot(a.x - b.x, a.y - b.y) < 120 * (1 + cvE * .5)) cvInflux(a, b, (t / 2600 + k * .37) % 1, or, Math.min(1, .9 * oo) * dim);
    }
    for (const s of STARS) {
      const age = (t - s.born) / 1000, birth = age >= 0 && age < 1.8 ? 1 - age / 1.8 : 0;
      const tw = .72 + .28 * Math.sin(t / 1100 + s.ph), rr = (s.u === 3 ? 1.35 : 1.05) * (1 + birth * 2.4) * cvR * cvStarK * s.k, dimS = dim * Math.min(1, s.dp);
      if (s.u === 3 || birth || s.ph > 4.4) cvHalo(s.x, s.y, rr * 6, or, (.34 + birth * .6) * oo * dimS);
      if (s.u === 3 || birth || s.ph > 5.4) {   // une minuscule étincelle
        const l = rr * 3.2; CX.strokeStyle = `rgba(${or},${Math.min(1, .5 * tw * oo) * dimS})`; CX.lineWidth = .34 * cvR; CX.beginPath();
        CX.moveTo(s.x - l, s.y); CX.lineTo(s.x + l, s.y); CX.moveTo(s.x, s.y - l); CX.lineTo(s.x, s.y + l); CX.stroke();
      }
      CX.fillStyle = `rgba(${or},${Math.min(1, (tw + .1 + birth) * oo) * dimS})`; CX.beginPath(); CX.arc(s.x, s.y, rr, 0, 6.283); CX.fill();
    }
  }
  // v144 : éclat de réussite : une courte vague dorée traverse les étoiles
  const ea = t - eclatT;
  if (ea >= 0 && ea < ECLAT_MS) {
    const f = ea / ECLAT_MS;
    if (eclatRed) { const g2 = CX.createRadialGradient(CC, CC, 0, CC, CC, 150); g2.addColorStop(0, `rgba(${STAR_RGB},${.22 * (1 - f)})`); g2.addColorStop(1, `rgba(${STAR_RGB},0)`); CX.fillStyle = g2; CX.fillRect(0, 0, CW, CW); }
    else {
      const front = f * 190, env = Math.sin(Math.PI * f);
      CX.strokeStyle = `rgba(${STAR_RGB},${.22 * env})`; CX.lineWidth = 1 * cvR; CX.beginPath(); CX.arc(CC, CC, front, 0, 6.283); CX.stroke();
      for (const p of PTS.concat(STARS)) {
        const w = Math.exp(-Math.pow((Math.hypot(p.x - CC, p.y - CC) - front) / 26, 2)); if (w < .05) continue;
        CX.fillStyle = `rgba(${STAR_RGB},${w * .22 * env})`; CX.beginPath(); CX.arc(p.x, p.y, ((p.s || 2) * 2) * cvR, 0, 6.283); CX.fill();
        CX.fillStyle = `rgba(${STAR_RGB},${Math.min(1, w * .95 * env + .05)})`; CX.beginPath(); CX.arc(p.x, p.y, ((p.s || 1.6) * .55 * (1 + w * .9)) * cvR, 0, 6.283); CX.fill();
      }
    }
  }
}
requestAnimationFrame(cvFrame);
/* étoiles de la semaine (lundi → dimanche, pro + perso) */
const STAR_RGB = "232,180,88";
let STARS = [], starsSig = "", starsInit = false;
function weekStart(){ const d = new Date(); d.setHours(0, 0, 0, 0); d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); return d.getTime(); }
function hashN(s){ let h = 2166136261; for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); } return (h >>> 0) / 4294967296; }
function refreshStars(){
  const ws = weekStart(), arr = [];
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) if (i.done && i.doneAt >= ws && !isList(i) && !isMemo(i)) arr.push(i);
  arr.sort((a, b) => a.doneAt - b.doneAt);
  const sig = arr.map(i => i.id).join(","); if (sig === starsSig) return;
  starsSig = sig;
  const old = new Map(STARS.map(s => [s.id, s])), now = performance.now();
  let fresh = false;
  STARS = arr.slice(-70).map((i, k) => {
    const o = old.get(i.id); if (o) return o;
    const a = k * 2.39996 + 1.2, r = 46 + Math.sqrt(frac(k * .7549 + .55)) * 94;   // réparties, sans paquets
    if (starsInit) fresh = true;
    return { id: i.id, x: CC, y: CC, k: 1, dp: 1, r, l: a, su: frac(k * .5698 + .35) * 1.8 - .9, born: starsInit ? now : -1e9, u: i.u, ph: hashN(i.id + "p") * 6.283 };
  });
  starsInit = true;
  if (fresh) kickT = now;
}

/* un point lumineux qui file de a vers b, avec sa courte traîne */
function cvInflux(a, b, u, rgb, al){
  for (let j = 0; j < 6; j++) {
    const v = u - j * .032; if (v < 0) break;
    CX.fillStyle = `rgba(${rgb},${al * Math.sin(Math.PI * u) * (1 - j / 6)})`; CX.beginPath(); CX.arc(a.x + (b.x - a.x) * v, a.y + (b.y - a.y) * v, (.75 - j * .09) * cvR, 0, 6.283); CX.fill();
  }
}
function ringState(s){ const r = $("ring"); r.classList.remove("on", "think", "ok"); if (s) r.classList.add(s); }
function flashOk(){ ringState("ok"); setTimeout(() => { if (!listening) ringState(""); }, 900); }
/* v144 : l'éclat de réussite des commandes maison (à la place de la phrase parlée) : jamais d'erreur, jamais de clic bloqué.
   1) un voile doré plein écran (canvas fixe, pointer-events:none), sur n'importe quel écran ; 2) en plus, la constellation (vague dorée) ou le rond (pulsation) s'ils sont visibles.
   Compteurs de test : window.JV_ECLATS (appels), window.JV_ECLAT_DERN (« voile+const », « voile+rond », « voile »…, « -reduit » si mouvement réduit). */
const ECLAT_MS = 800;
let eclatT = -1e9, eclatRed = false, eclatRaf = 0;
window.JV_ECLATS = 0; window.JV_ECLAT_DERN = "";
function eclatVoile(reduit){
  let v = document.getElementById("eclatVoile");
  if (!v) { v = document.createElement("canvas"); v.id = "eclatVoile"; v.setAttribute("aria-hidden", "true"); document.body.appendChild(v); }
  const W = innerWidth || 360, H = innerHeight || 640, dpr = Math.min(2, window.devicePixelRatio || 1);
  v.width = Math.round(W * dpr); v.height = Math.round(H * dpr);
  const c = v.getContext("2d"); if (!c) return;
  c.setTransform(dpr, 0, 0, dpr, 0, 0);
  const t0 = performance.now(), DUR = reduit ? 600 : 750, N = 26, pts = [];
  for (let i = 0; i < N; i++) pts.push({ x: Math.random() * W, y: H * (.15 + Math.random() * .7), s: .8 + Math.random() * 1.8, ph: Math.random() * .25 });
  cancelAnimationFrame(eclatRaf);
  const dessine = now => {
    const f = Math.min(1, (now - t0) / DUR);
    c.clearRect(0, 0, W, H);
    if (f >= 1) { v.style.opacity = "0"; return; }
    if (reduit) { v.style.opacity = String(.35 * Math.sin(Math.PI * f)); c.fillStyle = `rgba(${STAR_RGB},.35)`; c.fillRect(0, 0, W, H); eclatRaf = requestAnimationFrame(dessine); return; }
    v.style.opacity = "1";
    const x0 = -80 + f * (W + 160), env = Math.sin(Math.PI * f);
    const g = c.createLinearGradient(x0 - 90, 0, x0 + 90, 0);
    g.addColorStop(0, `rgba(${STAR_RGB},0)`); g.addColorStop(.5, `rgba(${STAR_RGB},${.16 * env})`); g.addColorStop(1, `rgba(${STAR_RGB},0)`);
    c.fillStyle = g; c.fillRect(x0 - 90, 0, 180, H);
    for (const p of pts) {
      const w = Math.exp(-Math.pow((p.x - x0) / 60, 2)) * env; if (w < .04) continue;
      c.fillStyle = `rgba(${STAR_RGB},${w * .25})`; c.beginPath(); c.arc(p.x, p.y, p.s * 4, 0, 6.283); c.fill();
      c.fillStyle = `rgba(255,224,150,${Math.min(1, w)})`; c.beginPath(); c.arc(p.x, p.y, p.s, 0, 6.283); c.fill();
    }
    eclatRaf = requestAnimationFrame(dessine);
  };
  eclatRaf = requestAnimationFrame(dessine);
}
function eclatMaison(){
  window.JV_ECLATS = (window.JV_ECLATS || 0) + 1;
  let mode = "";
  try {
    const reduit = !!(window.matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches);
    try { eclatVoile(reduit); mode = "voile"; } catch (e) {}
    try {
      const R = $("ring"), vu = R && !document.hidden && R.offsetParent !== null && !cvVisible() && !(typeof JV_BULLE !== "undefined" && JV_BULLE);
      if (vu) {
        if (isConst()) { eclatT = performance.now(); eclatRed = reduit; mode += "+const"; }
        else { R.classList.remove("eclat"); void R.offsetWidth; R.classList.add("eclat"); setTimeout(() => R.classList.remove("eclat"), 900); mode += "+rond"; }
      }
    } catch (e) {}
    if (reduit) mode += "-reduit";
  } catch (e) {}
  try { if (!document.hidden && !document.body.classList.contains("maison")) toast("fait ✓", "", null, 1600); } catch (e) {}   // v179 : un « fait » discret, en plus de l'éclat
  window.JV_ECLAT_DERN = mode;
}
/* écran allumé pendant une dictée : sinon la mise en veille couperait la phrase en cours */
let micWake = null;
async function screenOn(on){
  if (NATIVE) tn("keepScreen", { on: !!on || (TAB_NATIVE && document.body.classList.contains("maison")) });
  try {
    if (on && !micWake && navigator.wakeLock) micWake = await navigator.wakeLock.request("screen");
    if (!on && micWake) { const w = micWake; micWake = null; await w.release(); }
  } catch (e) { micWake = null; }
}
function idle(){
  listening = false; typing = false; ringState(""); screenOn(false);
  $("live").innerHTML = ""; $("acts").classList.remove("show"); $("alt").style.display = "";
  $("typed").style.display = "none"; $("typed").value = ""; idleHint();
}

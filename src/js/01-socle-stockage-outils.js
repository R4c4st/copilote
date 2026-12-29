"use strict";
/* ===== storage ===== */
/* icônes maison : trait fin, bleu glacier de l'espace, petit halo (remplacent les émojis). \uE001… = marqueur dans le texte */
const ICO = {
  "\uE001": '<rect class="gl" x="4" y="5.5" width="16" height="14" rx="2.6"/><rect x="4" y="5.5" width="16" height="14" rx="2.6"/><path d="M4 10.2h16M8.5 3.6v3.6M15.5 3.6v3.6"/>',
  "\uE002": '<path class="gl" d="M12 3.3 19.5 7.3v9.4L12 20.7 4.5 16.7V7.3z"/><path d="M12 3.3 19.5 7.3v9.4L12 20.7 4.5 16.7V7.3zM4.5 7.3 12 11.3l7.5-4M12 11.3v9.4"/>',
  "\uE003": '<path d="M6.6 4.4h2.9l1.5 3.9-1.9 1.3a10 10 0 0 0 5.3 5.3l1.3-1.9 3.9 1.5v2.9a1.9 1.9 0 0 1-2 1.9A15.2 15.2 0 0 1 4.7 6.4a1.9 1.9 0 0 1 1.9-2z"/>',
  "\uE004": '<rect class="gl" x="3.6" y="5.6" width="16.8" height="12.8" rx="2.6"/><rect x="3.6" y="5.6" width="16.8" height="12.8" rx="2.6"/><path d="m4.6 7.2 7.4 5.6 7.4-5.6"/>',
  "\uE005": '<path d="M9.6 6.8 4.6 11.8l5 5"/><path d="M4.6 11.8h8.9a6 6 0 0 1 6 6v.6"/>',
  "\uE006": '<circle class="gl" cx="12" cy="13" r="7"/><circle cx="12" cy="13" r="7"/><path d="M12 9.6V13l2.4 1.6M5.2 4.4 3.2 6.4M18.8 4.4l2 2"/>',
  "\uE007": '<path d="M7.5 3.6h9M7.5 20.4h9M8.6 3.6v2.2a3.6 3.6 0 0 0 1.5 2.9L12 12l-1.9 3.3a3.6 3.6 0 0 0-1.5 2.9v2.2M15.4 3.6v2.2a3.6 3.6 0 0 1-1.5 2.9L12 12l1.9 3.3a3.6 3.6 0 0 1 1.5 2.9v2.2"/>',
  "\uE008": '<rect class="gl" x="7" y="3" width="10" height="18" rx="2.6"/><rect x="7" y="3" width="10" height="18" rx="2.6"/><path d="M10.6 17.8h2.8"/>'
};
const IC = { cal: "\uE001", colis: "\uE002", tel: "\uE003", mail: "\uE004", rep: "\uE005", reveil: "\uE006", minut: "\uE007", msg: "\uE008" };
const icoSvg = ch => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true">${ICO[ch]}</svg>`;
const plainIco = t => String(t == null ? "" : t).replace(/[\uE001-\uE00F]\s?/g, "");
const LS = {
  get(k, d){ try{ const v = localStorage.getItem(k); return v ? JSON.parse(v) : d; }catch(e){ return d; } },
  set(k, v){ try{ localStorage.setItem(k, JSON.stringify(v)); }catch(e){} }
};
/* valeurs de départ volontairement neutres : les vraies (chantiers, équipe, fiche, contacts) ne vivent que dans le téléphone */
const DEFAULT_CH = "";
const DEFAULT_TEAM = "";
const DEFAULT_PROFILE = "";
const DEFAULT_CONTACTS = "";
const DEFAULT_STYLE = `Mails courts, simples et naturels, comme je parle. Tutoiement avec les collègues. Pas de formules lourdes ni de « je me permets ».
Trame :
Bonjour <prénom>,

<1 à 3 phrases directes : ce que je demande ou ce que je signale, avec le chantier, les quantités/références et la date souhaitée si je les ai dites>

Merci,
<mon prénom>`;

const PERSO_DEFAULTS = {
  ch: `Enfants : enfants, ecole, college, lycee, cantine
Maison : maison, appart, logement, jardin, menage, bricolage
Voiture : voiture, garage, pneus, controle technique, vidange
Papiers : impots, caf, banque, assurance, mutuelle, urssaf, papiers
Santé : medecin, dentiste, ophtalmo, pharmacie, ordonnance
Sport : sport, golf, foot, salle, piscine
Sorties : anniversaire, apero, resto, soiree, cine, week-end`,
  team: "",
  contacts: "",
  style: `Textos et messages courts, naturels, exactement comme je parle à l'oral, avec mes mots à moi. Tutoiement. Pas de formules toutes faites, pas de signature dans les textos.
Pour un vrai mail (administration, banque…) : poli et simple, « Bonjour, … Cordialement, » puis mon prénom et mon nom.`,
  profile: "",
  learn: []
};
const PER = ["ch", "team", "contacts", "style", "profile", "learn"];
/* ton prénom et ta signature viennent de ta fiche « Qui je suis » (dans le téléphone), jamais du code */
const fullName = () => { const sp = (typeof CFG !== "undefined" && CFG.sp) || {}; const pr = ((sp.pro && sp.pro.profile) || (typeof CFG !== "undefined" && CFG.profile) || ""); return (pr.split(/[,\n(]/)[0] || "").trim().slice(0, 40); };
const myName = () => (fullName().split(/\s+/)[0] || "l'utilisateur");
/* lot 1 (v221) : Nestor tutoie et appelle par le prénom de la fiche « Qui je suis » ; sans prénom, aucun titre */
const tuPre = () => fullName().split(/\s+/)[0] || "";
const tuV = () => (tuPre() ? ", " + tuPre() : "");   // « Très bien, Prénom. »
const tuD = s => (tuPre() ? tuPre() + ", " + s : s.charAt(0).toUpperCase() + s.slice(1));   // « Prénom, c'est arrivé »
let SPACE = LS.get("zap_space", "pro");
const SKEY = sp => sp === "pro" ? "zap_state" : "zap_state_" + sp;
let S = LS.get(SKEY(SPACE), null) || { items: [], doneDays: [] };
/* v113 : une heure enregistrée autrement qu'en texte faisait planter l'accueil (et tout ce qui se charge après) */
function heureNette(v){
  if (v == null || v === "" || typeof v === "string") return v === "" ? null : v;
  if (typeof v === "number" && isFinite(v) && v >= 0) {
    let h, m;
    if (v < 24) { h = Math.floor(v); m = Math.round((v - h) * 60); } else if (v < 2400 && Number.isInteger(v) && v % 100 < 60) { h = Math.floor(v / 100); m = v % 100; } else return null;
    if (m >= 60) { h++; m = 0; } if (h > 23) return null;
    return String(h).padStart(2, "0") + ":" + String(m).padStart(2, "0");
  }
  return null;
}
function nettoieHeures(st){ try { (st && st.items || []).forEach(i => { if (i && i.time != null && typeof i.time !== "string") i.time = heureNette(i.time); }); } catch (e) {} return st; }
nettoieHeures(S);
let CFG = Object.assign({ key: "", ch: DEFAULT_CH, team: DEFAULT_TEAM, profile: DEFAULT_PROFILE, learn: [], contacts: DEFAULT_CONTACTS, style: DEFAULT_STYLE, silence: 3, vMode: "google", mkey: "", tkey: "", vCap: 2, vMax: 120, vSay: "auto", vAuto: false }, LS.get("zap_cfg", {}));
if (!CFG.profile) CFG.profile = DEFAULT_PROFILE;
const pickPer = () => Object.fromEntries(PER.map(k => [k, CFG[k]]));
if (!CFG.sp) CFG.sp = { pro: pickPer(), perso: Object.assign({}, PERSO_DEFAULTS) };
if (CFG.meSign === undefined) { const pr = ((CFG.sp.pro && CFG.sp.pro.profile) || "").match(/^([^,\n(]{3,40}),\s*([^,\n(]{3,70})/); CFG.meSign = pr ? `${pr[1].trim()}, ${pr[2].trim()}` : ""; LS.set("zap_cfg", CFG); }
Object.assign(CFG, CFG.sp[SPACE]);
const save = () => { LS.set(SKEY(SPACE), S); schedulePushSync(); };
/* v239 · un seul modèle pour tout ; tarif en $ par million de jetons, plus cher au-delà de 100 000 jetons d'entrée */
const CV_MODEL = "claude-haiku-5-5";
const CV_PRICE = { in: 0.10, cw: 0.125, cw1h: 0.20, cr: 0.01, out: 0.50 };
const CV_PRICE_LONG = { in: 0.50, cw: 0.625, cw1h: 1, cr: 0.05, out: 2.50 };
function cvUsd(u){
  const e = u.input_tokens || 0, w = u.cache_creation_input_tokens || 0, r = u.cache_read_input_tokens || 0, P = e + w + r > 100000 ? CV_PRICE_LONG : CV_PRICE;
  const w1h = (u.cache_creation && u.cache_creation.ephemeral_1h_input_tokens) || 0;
  return (e * P.in + (w - w1h) * P.cw + w1h * P.cw1h + r * P.cr + (u.output_tokens || 0) * P.out) / 1e6;
}
const saveCfg = () => { CFG.sp[SPACE] = pickPer(); LS.set("zap_cfg", CFG); };

const CATS_PRO = { appel: "appel", rdv: "rendez-vous", message: "texto", mail: "mail", memo: "mémo", materiel: "matériel", equipe: "équipe", chantier: "chantier", remarque: "remarque" };
const CATS_PERSO = { appel: "appel", message: "texto", mail: "mail", memo: "mémo", rdv: "rendez-vous", facture: "facture", courses: "courses", tache: "à faire", remarque: "remarque" };
let CATS = SPACE === "perso" ? CATS_PERSO : CATS_PRO;
const isList = i => i.cat === "courses";
const isMemo = i => i.cat === "memo";
const RB = () => SPACE === "perso" ? { depense: "dépenses", info: "notes", idee: "idées" } : { depense: "frais à rembourser", info: "infos", idee: "idées" };
const eur = n => (Math.round((+n || 0) * 100) / 100).toLocaleString("fr-FR", { minimumFractionDigits: 2, maximumFractionDigits: 2 }) + " €";
function parseAmount(n){
  const m = n.match(/(\d+(?:[.,]\d{1,2})?)\s*(?:€|euros?\b|eur\b)(?:\s*(\d{1,2})\b)?/);
  if (!m) return null;
  let v = parseFloat(m[1].replace(",", ".")); if (m[2] && !/[.,]/.test(m[1])) v += (+m[2]) / 100;
  return v;
}
const SLOTS = [["now","maintenant"],["matin","ce matin"],["aprem","cet après-midi"],["soir","ce soir"],["today","aujourd'hui"],["demain","demain"],["semaine","cette semaine"],["tard","plus tard"]];

/* ===== helpers ===== */
const $ = id => document.getElementById(id);
const norm = s => (s || "").toLowerCase().normalize("NFD").replace(/[̀-ͯ]/g, "");
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const pad = n => String(n).padStart(2, "0");
const ymd = d => d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
const today = () => ymd(new Date());
const addDays = (n, base) => { const d = base ? new Date(base) : new Date(); d.setDate(d.getDate() + n); return d; };
const esc = s => (s ? String(s) : "").replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
const richText = s => esc(s || "").replace(/[\uE001-\uE00F]\s?/g, ch => (ICO[ch[0]] ? icoSvg(ch[0]) : ""));
const nowHM = () => { const d = new Date(); return pad(d.getHours()) + ":" + pad(d.getMinutes()); };
const WD = ["dimanche","lundi","mardi","mercredi","jeudi","vendredi","samedi"];
const MO = ["janvier","février","mars","avril","mai","juin","juillet","août","septembre","octobre","novembre","décembre"];

/* ===== APPLI ANDROID (Capacitor) : la même page, avec les pouvoirs du téléphone ===== */
const TEMPO_BUILD = 240;
const CAP = window.Capacitor;
const NATIVE = !!(CAP && CAP.isNativePlatform && CAP.isNativePlatform());
/* tablette Android : grand écran tactile, hors Apple (une tablette Samsung se dit parfois « ordinateur ») */
const GRAND = Math.max(screen.width, screen.height) >= 900 && Math.min(screen.width, screen.height) >= 600;
const TAB_ANDROID = GRAND && navigator.maxTouchPoints > 0 && !/Macintosh|iPad|iPhone/.test(navigator.userAgent);
const TAB_NATIVE = NATIVE && GRAND;   // l'appli sur la tablette : un écran maison récepteur, jamais un second téléphone
if (TAB_NATIVE) { LS.set("copilote_recepteur", "on"); LS.set("copilote_maison", "on"); }   // avant tout envoi ; ouverture sur l'écran maison
const TN = NATIVE && CAP.Plugins ? CAP.Plugins.TempoNative : null;
const LN = NATIVE && !TAB_NATIVE && CAP.Plugins ? CAP.Plugins.LocalNotifications : null;   // tablette : aucune notification en double
const CAPP = NATIVE && CAP.Plugins ? CAP.Plugins.App : null;
const PWA_URL = "https://r4c4st.github.io/copilote/";
const APK_URL = "https://github.com/R4c4st/copilote/releases/download/app/copilote.apk";
const TN_TEL = /^(filEcran|filMoments|fichesFlash|geoSet|presConf|vecu|ecoute|ecoutes|veilleAjoute|veilleEssai|bullesRegle)$/;   // réservé au téléphone (notifications, lieux, écoute)
const tn = async (m, a) => { try { if (TAB_NATIVE && TN_TEL.test(m)) return null; return TN && TN[m] ? await TN[m](a || {}) : null; } catch (e) { return null; } };
const tnOk = async (m, a) => { try { if (!TN || !TN[m]) return false; await TN[m](a || {}); return true; } catch (e) { return false; } };
let NV = 0;   // version de l'appli Android installée (0 = navigateur)
/* micro : uniquement quand Jarvis est à l'écran. MIC_GEN annule une écoute qui démarrait pendant que tu quittais l'appli. */
let MIC_GEN = 0;
const micAwake = () => !isAway && !document.hidden;
function hush(){ try { if (NATIVE) tn("stopSpeak"); else if (window.speechSynthesis) speechSynthesis.cancel(); } catch (e) {} }
/* reconnaissance vocale Google native, présentée comme celle du navigateur (que la WebView n'a pas) */
class NativeSR {
  constructor(){ this.lang = "fr-FR"; this.continuous = true; this.interimResults = true; this.onresult = null; this.onend = null; this.onerror = null; this._h = null; this._on = false; }
  async start(){
    if (this._on) return; this._on = true;
    try { if (!this._h) this._h = await TN.addListener("sr", d => this._ev(d)); if (!micAwake()) throw new Error("aborted"); await TN.srStart({ lang: this.lang }); if (!micAwake()) { tn("srCancel"); this._end(); return; } }
    catch (e) { const m = String((e && e.message) || e); if (this.onerror) this.onerror({ error: /not-allowed/.test(m) ? "not-allowed" : "aborted" }); this._end(); }
  }
  stop(){ tn("srStop"); }
  abort(){ tn("srCancel"); }
  _ev(d){
    const res = fin => ({ resultIndex: 0, results: [Object.assign([{ transcript: d.text || "" }], { isFinal: fin })] });
    if (d.type === "partial" && this.onresult) this.onresult(res(false));
    else if (d.type === "final" && this.onresult) this.onresult(res(true));
    else if (d.type === "error" && this.onerror) this.onerror({ error: d.code === 9 ? "not-allowed" : "network" });
    else if (d.type === "end") this._end();
  }
  _end(){ if (!this._on) return; this._on = false; tn("srCancel"); if (this._h) { try { this._h.remove(); } catch (e) {} this._h = null; } if (this.onend) this.onend(); }   // srCancel : rend le micro et la reconnaissance Google aux autres applis
}
/* une notification (appli, titre, texte) → un événement Nestor */
const MISSED_RX = /appels? (?:vocal |vid[ée]o )?manqu|missed (?:voice |video )?call|appels? en absence|appels? non r[ée]pondu/i;
const isNumS = s => /^[+\d][\d\s.()-]{5,}$/.test(s || "");
function fromNotification(app, title, text){
  const a = (app || "").toLowerCase(); title = (title || "").trim(); text = (text || "").trim();
  if (/whatsapp/.test(a)) {
    if (!title || /^whatsapp( business)?$/i.test(title) || /^\d+ (nouveaux? )?messages?\b/i.test(text) && /discussions?|chats?/i.test(text)) return null;
    if (/^(appel|call)|appel (vocal|vidéo) (manqué|entrant)/i.test(text) && !MISSED_RX.test(text)) return null;
    const who = title.replace(/\s*\(\d+ messages?\)$/i, "");
    return MISSED_RX.test(text) ? { kind: "appel", who, num: "", body: "appel WhatsApp manqué", app: "WhatsApp" } : { kind: "whatsapp", who, num: "", body: text, app: "WhatsApp" };
  }
  if (/t[ée]l[ée]phone|phone|dialer|appel|contacts?$/.test(a)) {
    const tm = MISSED_RX.test(title), xm = MISSED_RX.test(text);
    if (!tm && !xm) return null;
    let who = (tm ? text : title).replace(MISSED_RX, "").replace(/^[\s:·,-]+|[\s:·,-]+$/g, "").trim(), num = "";
    if (/masqu|inconnu|priv[ée]|unknown|private/i.test(who)) who = "";
    const m = (title + " " + text).match(/(?:\+\d{2}\s?|0)\d(?:[\s.-]?\d{2}){4}|\+\d{8,15}/);
    if (isNumS(who)) { num = who.replace(/[^\d+]/g, ""); who = ""; } else if (m) num = m[0].replace(/[^\d+]/g, "");
    return who || num ? { kind: "appel", who, num, body: "", app: "Téléphone" } : null;
  }
  if (/messag|sms|mms/.test(a)) {
    if (!title || /^\d+ (nouveaux? )?messages?$/i.test(title)) return null;
    const num = isNumS(title) ? title.replace(/[^\d+]/g, "") : "";
    return { kind: "sms", who: num ? "" : title, num, body: text, app: "Messages" };
  }
  return title || text ? { kind: "notif", who: title, num: "", body: text, app } : null;
}

function chantiers(){
  return (CFG.ch || "").split("\n").map(l => l.trim()).filter(Boolean).map(l => {
    const [name, kw] = l.split(":");
    return { name: name.trim(), keys: (kw || name).split(",").map(k => norm(k.trim())).filter(Boolean) };
  });
}
const team = () => (CFG.team || "").split(",").map(t => t.trim()).filter(Boolean);
function contacts(){
  return (CFG.contacts || "").split("\n").map(l => l.trim()).filter(Boolean).map(l => {
    const parts = l.split(":").map(x => (x || "").trim()), name = parts.shift();
    const email = parts.find(p => p.includes("@")) || "";
    const phone = parts.find(p => /^[+\d][\d .\-()]{7,}$/.test(p)) || "";
    const role = parts.filter(p => p && p !== email && p !== phone).join(" ");
    return { name, email, phone, role };
  }).filter(c => c.name);
}
const contactLine = c => `${c.name} : ${c.email || ""} : ${c.phone || ""} : ${c.role || ""}`;
function setContact(name, patch){
  const all = contacts(); const c = all.find(x => norm(x.name) === norm(name)); if (!c) return;
  Object.assign(c, patch); CFG.contacts = all.map(contactLine).join("\n"); saveCfg();
}
function contactOf(it){
  if (it.mail && it.mail.to) { const c = findContact(it.mail.to); if (c) return c; }
  const n = norm(it.title + " " + (it.note || ""));
  return contacts().find(c => n.includes(norm(c.name).split(" ")[0])) || null;
}
const findContact = n => {
  const all = contacts(), f = norm(n).trim(), k = f.split(" ")[0];
  return all.find(c => norm(c.name) === f) || (typeof jvProcheContact === "function" ? jvProcheContact(n) : null) || (typeof jvCanonNom === "function" && jvCanonNom(n) !== n ? findContact(jvCanonNom(n)) : null) || all.find(c => f.includes(norm(c.name))) || all.find(c => norm(c.name).split(" ")[0] === k) || null;
};
const contactIn = n => { const all = contacts(); return all.find(c => c.name.includes(" ") && n.includes(norm(c.name))) || all.find(c => n.includes(norm(c.name).split(" ")[0])) || null; };
function localMail(seg, title){
  const n = norm(seg);
  const c = contactIn(n);
  if (!c) return null;
  if (!/\b(mail|ecri\w*|envoy\w*|demand\w*|previen\w*|informe\w*|dis a|dire a|compte[- ]rendu|cr)\b/.test(n)) return null;
  let ask = title.replace(new RegExp("^(envoyer un mail|faire un mail|ecrire|écrire|mail|demander|prévenir|prevenir|informer|dire)\\s+(a|à)?\\s*" + c.name.split(" ")[0] + "\\s*(pour|de|que|qu')?\\s*", "i"), "").trim();
  ask = ask.replace(/^(s'il|si elle|si il)\s+(a|as)\b/i, "est-ce que tu as").replace(/^(s'il|si elle|si il)\s+est\b/i, "est-ce que tu es")
           .replace(/^(s'il|si elle|si il)\s+peut\b/i, "est-ce que tu peux").replace(/^(s'il|si elle|si il)\s+/i, "est-ce que tu ")
           .replace(/^si\s+/i, "est-ce que ");
  if (/^est-ce que/i.test(ask) && !/\?$/.test(ask)) ask += " ?";
  const subj = title;
  const first = (ask.split(" ")[0] || "").toLowerCase();
  const line = /^est-ce que/i.test(ask) ? ask.charAt(0).toUpperCase() + ask.slice(1) : /(er|ir|re)$/.test(first) ? "Peux-tu " + ask.charAt(0).toLowerCase() + ask.slice(1) + " ?" : subj + (/[.?!]$/.test(subj) ? "" : ".");
  return { to: c.name, subject: subj, body: `Bonjour ${c.name.split(" ")[0]},\n\n${line}\n\nMerci,\n${myName()}` };
}

/* ===== récurrence ===== */
const REC = { jour: "chaque jour", ouvre: "en semaine", semaine: "chaque semaine", mois: "chaque mois", an: "chaque année" };
function parseRec(n){
  if (/\b(tous les jours|chaque jour|quotidien\w*|tous les soirs|tous les matins)\b/.test(n)) return "jour";
  if (/\b(en semaine|du lundi au vendredi|jours ouvres|chaque jour ouvre)\b/.test(n)) return "ouvre";
  if (/\b(toutes les semaines|chaque semaine|hebdo\w*|tous les (lundis|mardis|mercredis|jeudis|vendredis|samedis|dimanches)|chaque (lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche))\b/.test(n)) return "semaine";
  if (/\b(tous les mois|chaque mois|mensuel\w*|de chaque mois|de tous les mois)\b/.test(n)) return "mois";
  if (/\b(tous les ans|chaque annee|annuel\w*|chaque annee)\b/.test(n)) return "an";
  return null;
}
function monthDayFromText(n){ const m = n.match(/\ble (\d{1,2}|1er) (de chaque mois|de tous les mois|du mois|chaque mois|tous les mois)\b/); return m ? (m[1] === "1er" ? 1 : +m[1]) : null; }
function nextDue(it){
  const base = new Date((it.due || today()) + "T12:00");
  let d;
  if (it.rec === "jour") d = addDays(1, base);
  else if (it.rec === "ouvre") { d = addDays(1, base); while ([0, 6].includes(d.getDay())) d = addDays(1, d); }
  else if (it.rec === "semaine") d = addDays(7, base);
  else if (it.rec === "mois") { d = new Date(base); const day = it.recDay || base.getDate(); d.setDate(1); d.setMonth(d.getMonth() + 1); d.setDate(Math.min(day, new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate())); }
  else if (it.rec === "an") { d = new Date(base); d.setFullYear(d.getFullYear() + 1); }
  else return null;
  if (ymd(d) < today()) { const c = Object.assign({}, it, { due: ymd(d) }); return nextDue(c); }
  return ymd(d);
}
function applyRec(o, seg){
  const n = norm(seg), r = parseRec(n); if (!r) return o;
  o.rec = r;
  if (r === "mois") { const md = monthDayFromText(n); if (md) { o.recDay = md; const t = new Date(); let d = new Date(t.getFullYear(), t.getMonth(), md, 12); if (ymd(d) < today()) d = new Date(t.getFullYear(), t.getMonth() + 1, md, 12); o.due = ymd(d); } }
  if (!o.due) o.due = r === "jour" || r === "ouvre" ? today() : o.due || today();
  if (o.u === 3 && !/urgent/.test(n)) o.u = 2;
  o.title = o.title.replace(/\s*(tous les jours|chaque jour|en semaine|toutes les semaines|chaque semaine|tous les (lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)s|chaque (lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)|tous les mois|chaque mois|le (\d{1,2}|1er) (de chaque mois|de tous les mois|du mois)|tous les ans|chaque année)\s*/gi, " ").trim();
  return o;
}

/* ===== messages (texto / WhatsApp) ===== */
function localMsg(seg, title, n){
  const c = contacts().find(c => n.includes(norm(c.name).split(" ")[0]));
  const src = seg.trim().replace(/^(alors|bon|euh|donc|ok|et)\s+/i, "").replace(/^(il faut (absolument )?que (j'|je )|faut que (j'|je )|je dois |penser [aà] )/i, "").replace(/^envoie\b/i, "envoyer");
  const body = src.replace(/^(envoyer un (texto|sms|message|whatsapp)|envoyer|ecrire|écrire|dire|prevenir|prévenir|whatsapp)\s+(un (texto|sms|message|whatsapp)\s+)?(a|à)?\s*\S+\s*(pour|de|que|qu'|sur whatsapp)?\s*/i, "")
    .replace(/^(pour\s+)?(lui|leur)\s+(dire|demander)\s+(que\s+|qu'|si\s+)?/i, "").replace(/\s*(sur|par|via) whatsapp\s*/i, " ").trim();
  return { to: c ? c.name : "", subject: "", body: body.charAt(0).toUpperCase() + body.slice(1), via: /whatsapp|whats app|watsap/.test(n) ? "wa" : "sms" };
}

/* ===== local parser ===== */
function dateFromText(n){
  const MN = MO.map(norm);
  let m = n.match(/\b(\d{1,2}|1er|premier) (janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre)\b/);
  let d = null, mo = null;
  if (m) { d = /^(1er|premier)$/.test(m[1]) ? 1 : +m[1]; mo = MN.indexOf(m[2]); }
  else if ((m = n.match(/\b(\d{1,2})\/(\d{1,2})(?:\/(\d{2,4}))?\b/))) { d = +m[1]; mo = +m[2] - 1; }
  if (d === null || mo < 0 || mo > 11 || d < 1 || d > 31) return null;
  const now = new Date(); let y = now.getFullYear();
  let r = new Date(y, mo, d, 12); if (r < addDays(-1)) r = new Date(y + 1, mo, d, 12);
  return r;
}
function parseWhen(t){
  const n = norm(t); let date = null, time = null;
  if (/\bapres[- ]demain\b/.test(n)) date = addDays(2);
  else if (/\bdemain\b/.test(n)) date = addDays(1);
  else if (/\b(aujourd'?hui|ce matin|cet? apres[- ]?midi|cet aprem|ce soir|tout de suite|des que possible|maintenant)\b/.test(n)) date = new Date();
  else if (/\bsemaine prochaine\b/.test(n)) { const d = new Date(); date = addDays(((8 - d.getDay()) % 7) || 7); }
  else {
    const m = n.match(/\bdans (\d+|un|une|deux|trois) (jours?|semaines?)\b/);
    if (m) { const v = { un: 1, une: 1, deux: 2, trois: 3 }[m[1]] || +m[1]; date = addDays(m[2].startsWith("sem") ? v * 7 : v); }
    else if (dateFromText(n)) date = dateFromText(n);
    else for (let i = 0; i < 7; i++) if (new RegExp("\\b" + WD[i] + "s?\\b").test(n)) {
      let diff = (i - new Date().getDay() + 7) % 7; if (diff === 0) diff = 7; date = addDays(diff); break;
    }
  }
  const tm = n.match(/(?<!\bdans\s)\b(\d{1,2}) ?(?:h(?:eures?)?|:) ?(\d{2})?\b/);   // « dans 2 heures » n'est pas « à 2 h » ; « 6:06 » comme « 6h06 » (la dictée écrit les deux)
  if (tm && +tm[1] < 24) time = pad(+tm[1]) + ":" + (tm[2] || "00");
  else if (/\bce matin|demain matin|le matin\b/.test(n)) time = "09:00";
  else if (/\bmidi\b/.test(n)) time = "12:00";
  else if (/\b(apres[- ]?midi|aprem)\b/.test(n)) time = "14:00";
  else if (/\bce soir|demain soir\b/.test(n)) time = "18:00";
  if (time && !date) date = new Date();
  return { due: date ? ymd(date) : null, time };
}
function splitText(t){
  return t.replace(/\s+(et puis|ensuite|apres ca|après ça|et aussi|autre chose|point suivant|deuxi[eè]me chose|troisi[eè]me chose|sinon)\s+/gi, "\n")
          .split(/[\n.!?;]+/).map(s => s.trim()).filter(s => s.length > 3);
}
function cleanTitle(t){
  let s = t.trim()
    .replace(/^(alors|bon|euh|donc|ok|et)\s+/i, "")
    .replace(/^(il faut (absolument )?que (je |j'|j’)|faut (absolument )?que (je |j'|j’)|je dois |il faut |faut |penser [aà] |ne pas oublier de |pas oublier de |n'oublie pas de |note(r)? que |rappel(le)? moi de )/i, "")
    .replace(/^(remarque|note|info)\s*:?\s+/i, "")
    .replace(/\s+(c'est urgent|urgent|urgente|en urgence|asap)\s*$/i, "");
  const V = { appelle: "appeler", rappelle: "rappeler", envoie: "envoyer", commande: "commander", passe: "passer", vois: "voir", voie: "voir", fasse: "faire", fais: "faire", prépare: "préparer", prepare: "préparer", relance: "relancer", vérifie: "vérifier", verifie: "vérifier", réponde: "répondre", reponde: "répondre", demande: "demander", termine: "terminer", finisse: "finir", aille: "aller", récupère: "récupérer", recupere: "récupérer" };
  s = s.replace(/^(\S+)/, w => V[w.toLowerCase()] || w);
  s = s.replace(/(?:^|\s)(à|a|vers|pour|dès|des)\s+\d{1,2}\s?(?:h(?:eures?)?|:)\s?(\d{2})?(?=\s|$|[,.])/gi, " ")
       .replace(/\s*\b(aujourd'hui|après[- ]demain|apres[- ]demain|demain( matin| midi| après[- ]midi| aprem| soir)?|ce matin|ce midi|cet après[- ]midi|cet aprem|ce soir|(la )?semaine prochaine)\b/gi, "")
       .replace(/\s*\b(lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)( prochain| matin| soir| après[- ]midi)?\b(?!s)/gi, "")
       .replace(/\s*\ble (\d{1,2}|1er) (janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre)\b/gi, "")
       .replace(/\s{2,}/g, " ").replace(/[\s,]+$/, "").replace(/\s+(avant|pour|d'ici|le|au plus tard)$/i, "").trim() || s;
  return s.charAt(0).toUpperCase() + s.slice(1);
}
function splitCourses(seg){
  const n = seg.replace(/^.*?\b(acheter|prendre|racheter|il (me )?faut|il manque|courses ?:?|liste de courses ?:?)\s+/i, "");
  return n.split(/\s*,\s*|\s+et\s+|\s+(?=(?:du|de la|des|de l'|un|une|deux|trois|\d+)\s)/i)
    .map(a => a.replace(/^(du|de la|des|de l'|d'|un|une|le|la|les)\s*/i, "").trim()).filter(a => a.length > 1)
    .map(a => ({ title: a.charAt(0).toUpperCase() + a.slice(1), cat: "courses", ch: "", u: 1, due: null, time: null, note: "" }));
}
function localParsePerso(text){
  const chs = chantiers(), out = [];
  for (const seg of splitText(text)) {
    const n = norm(seg);
    if (/\b(acheter|racheter|courses|supermarche|il manque|plus de)\b/.test(n) && !/\b(rdv|rendez|facture|payer)\b/.test(n)) { out.push(...splitCourses(seg)); continue; }
    let ch = ""; for (const c of chs) if (c.keys.some(k => n.includes(k))) { ch = c.name; break; }
    let cat = "tache";
    if (/^(remarque|note|info|idee)\b/.test(n)) cat = "remarque";
    else if (/\b(texto|sms|message|whatsapp|whats app|watsap|envoyer un mot)\b/.test(n)) cat = "message";
    else if (/\b(appel(er|le|les)?|rappel(er|le|les)?|telephon\w*|coup de fil|joindre)\b/.test(n)) cat = "appel";
    else if (/\b(mail|e-mail|email)\b/.test(n)) cat = "mail";
    else if (/\b(facture|payer|paiement|regler|impots?|loyer|prelevement|virement|rembourser|amende)\b/.test(n)) cat = "facture";
    else if (/\b(rdv|rendez[- ]vous|medecin|dentiste|ophtalmo|coiffeur|reserver|reservation|garage)\b/.test(n)) cat = "rdv";
    const w = parseWhen(seg);
    let u = 1;
    if (/\b(urgent\w*|urgence|tout de suite|au plus vite|vite)\b/.test(n)) u = 3;
    else if (/\b(important|surtout|pas oublier|absolument)\b/.test(n)) u = 2;
    if (w.due && w.due < today()) u = 3;
    if ((cat === "facture" || cat === "appel") && u < 2) u = 2;
    const title = cleanTitle(seg);
    const mail = cat === "message" ? localMsg(seg, title, n) : null;
    out.push(applyRec({ title, cat, ch, u, due: w.due, time: w.time, note: "", mail }, seg));
  }
  return out;
}
function localMemo(seg){
  const n = norm(seg), chs = chantiers();
  let ch = ""; for (const c of chs) if (c.keys.some(k => n.includes(k))) { ch = c.name; break; }
  const amt = parseAmount(n);
  const strip = t => t.replace(/^(note[rz]?( que)?|memo|mémo|retiens( que)?|pour info|info|idee|idée|frais|depense|dépense)\s*:?\s*/i, "")
    .replace(/^(j'ai (payé|paye|depense|dépensé|avancé|avance|mis|pris|acheté|achete)|payé|paye)\s+/i, "")
    .replace(/(\d+(?:[.,]\d{1,2})?)\s*(€|euros?\b|eur\b)(\s*\d{1,2}\b)?/i, "").replace(/\s{2,}/g, " ").trim().replace(/\s+(de|d'|pour|en)\s*$/i, "")
    .replace(/^(de |d'|du |des |en |pour )/i, "").trim();
  if (amt !== null && /\b(paye|payee|depense|frais|rembours\w*|essence|carburant|gasoil|gazole|peage|parking|repas|resto|restaurant|dejeuner|hotel|nuit|achat|achete|ticket|note de frais|avance|train|taxi|fournitures?)\b/.test(n)) {
    let t = strip(seg); t = t.charAt(0).toUpperCase() + t.slice(1);
    return { title: t || "Dépense", cat: "memo", rb: "depense", amount: amt, ch, u: 1, due: parseWhen(seg).due || today(), time: null, note: "" };
  }
  if (/^(note[rz]?|memo|retiens|pour info|info)\b/.test(n) || /\b(noter que|note que|a retenir)\b/.test(n)) {
    let t = strip(seg); t = t.charAt(0).toUpperCase() + t.slice(1);
    return { title: t, cat: "memo", rb: "info", ch, u: 1, due: today(), time: null, note: "" };
  }
  if (/^(idee|j'ai une idee)\b/.test(n)) {
    let t = strip(seg.replace(/^j'ai une id[ée]e\s*:?\s*/i, "")); t = t.charAt(0).toUpperCase() + t.slice(1);
    return { title: t, cat: "memo", rb: "idee", ch, u: 1, due: today(), time: null, note: "" };
  }
  return null;
}
function localParse(text){
  const memos = [], rest = [];
  for (const seg of splitText(text)) { const m = localMemo(seg); if (m) memos.push(m); else rest.push(seg); }
  if (!rest.length) return memos;
  text = rest.join(". ");
  if (SPACE === "perso") return memos.concat(localParsePerso(text));
  return memos.concat(localParsePro(text));
}
function localParsePro(text){
  const chs = chantiers(), tm = team().map(t => norm(t.split(" ")[0]));
  return splitText(text).map(seg => {
    const n = norm(seg);
    let ch = ""; for (const c of chs) if (c.keys.some(k => n.includes(k))) { ch = c.name; break; }
    let cat = "remarque";
    if (/^(remarque|note|info)\b/.test(n)) cat = "remarque";
    else if (/\b(appel(er|le|les)?|rappel(er|le|les)?|telephon\w*|coup de fil|joindre)\b/.test(n)) cat = "appel";
    else if (/\b(rdv|rendez[- ]vous|reunion|visite|vpi|rencontrer|point avec|reception de chantier|mise en service)\b/.test(n) && parseWhen(seg).due) cat = "rdv";
    else if (/\b(mail|e-mail|email|envoyer|repondre|devis|transmettre)\b/.test(n)) cat = "mail";
    else if (/\b(command\w*|materiel|cables?|cameras?|lecteurs?|switch|baie|ventouses?|badges?|onduleur|pieces?|stock|livraison|nacelle|centrale|interphones?|disque|enregistreur)\b/.test(n)) cat = "materiel";
    else if (tm.some(p => p && n.includes(p)) || /\b(equipe|technicien|planning|planifier)\b/.test(n)) cat = "equipe";
    else if (ch) cat = "chantier";
    const w = parseWhen(seg);
    let u = 1;
    if (/\b(urgent\w*|urgence|asap|tout de suite|immediatement|au plus vite|vite|bloquant|bloque)\b/.test(n)) u = 3;
    else if (/\b(important|rapidement|surtout|pas oublier|absolument|priorit\w*)\b/.test(n)) u = 2;
    if (w.due && w.due < today()) u = 3;
    if (cat === "appel" && u < 2) u = 2;
    const title = cleanTitle(seg);
    if (/\b(texto|sms|whatsapp|whats app|watsap)\b/.test(n)) return applyRec({ title, cat: "message", ch, u, due: w.due, time: w.time, note: "", mail: localMsg(seg, title, n) }, seg);
    const mail = localMail(seg, title);
    if (mail) cat = "mail";
    return applyRec({ title, cat, ch, u, due: w.due, time: w.time, note: "", mail }, seg);
  });
}

/* ===== Claude ===== */
/* dernière dictée : sert à comprendre une correction juste après (« non, plutôt jeudi ») */
let LAST = null;
const lastItems = () => LAST && Date.now() - LAST.at < 180000 ? S.items.filter(i => LAST.ids.includes(i.id) && !i.done) : [];
const PHONEX = `

ICI CE NE SONT PAS DES DICTÉES : ce sont des SMS, WhatsApp et messages (Snapchat…) reçus de SES CONTACTS, relevés automatiquement. Ton travail : n'en garder que ce qui compte pour lui et l'intégrer dans sa liste.
- Une QUESTION ou une DEMANDE qui attend sa réponse → cat "message", title « Répondre à <prénom> … » (avec le sujet), note = la question en une ligne, "mail":{"to":"<prénom>","subject":"","body":"","via":"wa" pour un WhatsApp, "snap" pour un Snapchat, le nom de l'appli pour une autre messagerie (ex. "Messenger"), sinon "sms"}.
- Un RENDEZ-VOUS proposé ou confirmé (date, heure, lieu) → cat "rdv" avec due/time ; une chose à faire pour lui (rappeler, passer, commander, envoyer) → l'action correspondante, avec le chantier si on le reconnaît.
- Une INFO utile à garder (adresse, code d'accès, référence, horaire, quantité, numéro) → cat "memo", "rb":"info", title = l'info claire et complète, ch = chantier/thème si connu.
- Si le message CHANGE une tâche déjà dans sa liste (rendez-vous décalé, date de livraison, précision), n'en crée pas une nouvelle : mets dans "updates" l'id avec SEULEMENT note, due, time ou u. Jamais done, jamais delete, jamais de changement de title.
- Ignore : bavardage et politesses (« ok », « merci », « bonne soirée », emoji), photos sans texte, messages déjà réglés, pubs, codes.
- Les lignes NOTIFICATION viennent d'applis qu'il a choisies lui-même (Outlook, Teams, Doctolib…) : même règle, garde seulement ce qui demande une action ou un rendez-vous.
- Mets toujours l'expéditeur dans note (« SMS de Paul », « Snapchat de Léa »). Si rien n'est utile : {"items":[],"updates":[]}.`;
async function aiParse(text, kind, ctx, maxTok){
  if (kind === "mail" && cvPlein()) throw new Error("plafond du mois");   // au plafond, seul le tri des dictées continue
  const d = new Date();
  const last = kind || (ctx && ctx.ligneMail) ? [] : lastItems();
  const cr = ctx && ctx.cr;
  const learn = (CFG.learn || []).slice(-25).map(l => `- « ${l.t} » → type ${l.cat}, chantier ${l.ch || "aucun"}, urgence ${l.u}${l.slot ? ", moment " + l.slot : ""}`).join("\n");
  const open = S.items.filter(i => !i.done && !isMemo(i)).slice(0, 40).map(i => `- id=${i.id} : ${i.title}${i.ch ? " [" + i.ch + "]" : ""}${i.due ? " (" + i.due + (i.time ? " " + i.time : "") + ")" : ""}`).join("\n");
  const ctc = contacts().map(c => `- ${c.name}${c.role ? " : " + c.role : ""}`).join("\n");
  const sys = `Tu es l'assistant d'organisation personnel de ${myName()}. Il dicte en vrac, sans ponctuation, avec des erreurs de reconnaissance vocale. Tu transformes ce qu'il dit en actions claires, rangées.

QUI IL EST
${CFG.profile}
${jvTriMemo(text)}
${jvTriEspaces()}
Maintenant : ${WD[d.getDay()]} ${ymd(d)}, ${nowHM()}.
${learn ? "\nSES CORRECTIONS PASSÉES (respecte sa façon de classer) :\n" + learn : ""}
${open ? "\nDÉJÀ DANS SA LISTE (avec leur id) :\n" + open : ""}
${last.length ? "\nCE QU'IL VIENT DE NOTER (il y a moins de 3 min) :\n" + last.map(i => `- id=${i.id} : ${i.title}${i.ch ? " [" + i.ch + "]" : ""}${i.due ? " (" + i.due + (i.time ? " " + i.time : "") + ")" : ""}`).join("\n") + "\nS'il commence par « non », « plutôt », « en fait », « attends », « corrige », « change », ou s'il ne donne qu'un moment ou une précision (« jeudi », « à 14h », « c'est pour le client Dupont », « mets-le en urgent »), c'est une CORRECTION de ces éléments : mets-la dans \"updates\" et ne crée rien de nouveau." : ""}

CONTACTS CLÉS À QUI IL ÉCRIT :
${ctc || "(aucun)"}

SA FAÇON D'ÉCRIRE SES MAILS :
${CFG.style}

RÈGLES
- Découpe en actions distinctes. N'invente rien. Corrige les erreurs évidentes de dictée (noms de chantiers, de personnes, matériel).
- title : court, commence par un verbe à l'infinitif, compréhensible seul.
- u : 3 = aujourd'hui / bloquant / client qui attend ; 2 = cette semaine, important ; 1 = quand il pourra.
- Place chaque action dans un moment réaliste de sa journée via due (YYYY-MM-DD) et time (HH:MM) : matin 09:00, après-midi 14:00, fin de journée 17:30. Un appel urgent sans heure → dès que possible aujourd'hui. Sans indice de date et pas urgent → due null.
- note : détail utile, court et naturel, en français parlé (référence, quantité, nom, lieu, contrainte). Ne répète pas le title. N'écris JAMAIS une date au format AAAA-MM-JJ dans title ou note : écris « vendredi 20 », « demain soir ». Sinon "".
- HÉSITATIONS : s'il hésite entre deux moments (« demain vers 19h, ou plutôt vendredi »), place la tâche au PREMIER moment réaliste (due + time au début du créneau) et écris l'autre option dans note (« sinon vendredi 20 »). Un créneau « 19h-19h30 » → time 19:00.
- PENSÉE À VOIX HAUTE : il réfléchit souvent en parlant. Filtre sans pitié : garde uniquement ce qui sert à FAIRE la tâche (quoi, qui, où, quand, combien, contrainte). Supprime les hésitations, les justifications, les « je pense que », le récit de sa journée, les répétitions. La note doit tenir en une ligne quand c'est possible, et peut rester vide.
- CONTEXTE : s'il explique sa journée (« je serai à Lyon vers 19h après Grenoble »), garde seulement ce qui aide à faire la tâche (« de retour à Lyon vers 19h »), pas le récit.
- PLUSIEURS CHOSES PRÉCISES dans une même mission (plusieurs colis avec des points relais, plusieurs pièces à récupérer…) : crée UNE action par chose identifiable (ex. « Récupérer le colis Vinted au relais du Tabac Saint-Max »), sinon une seule action globale.
${SPACE === "perso" || CFG.jvEsp !== false ? `- VIE PRIVÉE (éléments perso) : cat "rdv" pour un rendez-vous à prendre ou à honorer ; "facture" pour payer/régler (date limite dans due si dite) ; "tache" pour une chose à faire ; "remarque" pour une idée ou une info.
- COURSES : chaque article à acheter = UNE entrée séparée, cat "courses", title = juste l'article avec la quantité si dite (« Lait », « 6 œufs »), sans verbe, due null.
- Pour un élément perso, "ch" contient le thème (Enfants, Maison, Voiture…) au lieu d'un chantier.
` : ""}- TEXTOS / WHATSAPP : s'il veut envoyer un texto, SMS, message ou WhatsApp à quelqu'un, cat "message" et "mail":{"to":"prénom","subject":"","body":"le message, court, avec SES mots, comme il parle","via":"wa" si WhatsApp sinon "sms"}. Si une heure/date est donnée, c'est le moment où il doit l'envoyer (due/time).
- RÉCURRENCE : si c'est répétitif (« tous les lundis », « chaque mois le 5 », « tous les jours »), ajoute "rec":"jour|ouvre|semaine|mois|an" et mets la PROCHAINE occurrence dans due (et time si dite). "ouvre" = du lundi au vendredi. Le title ne contient pas la fréquence.
- MAILS : s'il demande d'écrire, d'envoyer, de demander, de prévenir ou de faire un compte rendu à un contact clé (ex. « demande à Julie… », « mail à Paul pour… »), mets cat "mail" et ajoute "mail":{"to":"prénom du contact","subject":"objet court et clair (avec le chantier si connu)","body":"le mail complet, rédigé exactement dans SA façon d'écrire, avec seulement ce qu'il a dit"}. Pas de signature longue, termine par « ${myName()} ». N'invente ni quantité, ni référence, ni date.
- RENDEZ-VOUS : un rendez-vous, une réunion, une visite (VPI), une intervention ou une mise en service à une date donnée, un coiffeur, un médecin… = cat "rdv" avec due et time si dits.
- VRAI DÉPLACEMENT : "deplacement":true seulement s'il doit se rendre à un lieu (rendez-vous, chantier, intervention) ; false pour préparer, appeler, envoyer, rédiger, commander, dossier, devis. S'il dit jusqu'à quand il y reste : "jusqua":"HH:MM" (« jusqu'à midi » → 12:00) ; « toute la journée » → "journee":true.
- ALLER CHERCHER, DÉPOSER ou EMMENER quelqu'un à une heure donnée (« je vais chercher Léo à 17h à la fac ») = cat "rdv" avec due et time, et un title qui garde le lieu tel qu'il le dit (« Chercher Léo à la fac de droit », « Chercher Léo chez sa mère »).
- MÉMOS (pas des tâches) : s'il demande de noter/retenir une info, une idée, ou s'il signale une DÉPENSE payée de sa poche${SPACE === "pro" ? " à se faire rembourser (essence, péage, parking, repas, hôtel, petit matériel, fournitures…)" : ""}, mets cat "memo" avec "rb":"depense|info|idee". Pour une dépense : "amount" = montant en euros (nombre, ex. 45.5), title = objet court (« Essence », « Repas midi »), ch = chantier/thème si dit, due = date de la dépense (aujourd'hui par défaut), note = détails utiles (lieu, nb de personnes, n° de ticket). Pour une info : title = l'info elle-même, claire et complète. Pas d'urgence, pas d'heure.
- C'EST FAIT : s'il dit qu'une ou plusieurs choses sont faites, réglées, envoyées, appelées, commandées, livrées, bouclées (« Julie c'est fait », « le devis Martin est parti », « j'ai eu Durand »), retrouve CHAQUE tâche correspondante dans sa liste, même formulée autrement, et mets-la dans "updates" avec done:true. Il peut en citer plusieurs d'affilée. Ne crée JAMAIS de nouvelle tâche pour une chose déjà faite. Si une chose faite ne correspond à aucune tâche, ignore-la.
- J'Y SUIS / C'EST EN COURS : s'il dit qu'il est arrivé, qu'il y est, qu'il commence ou qu'il est en train (« je suis arrivé à la salle de sport », « je suis chez le médecin », « je commence le devis Dupont »), retrouve la tâche ou le rendez-vous correspondant et marque-le done:true (c'est honoré, il n'a plus besoin du rappel). Ne crée rien d'autre.
- MODIFICATIONS : s'il parle d'une tâche DÉJÀ dans sa liste (« le truc Dupont c'est pour jeudi », « c'est fait pour Julie », « annule le rappel Durand »), ne crée pas de nouvelle action : ajoute une entrée dans "updates" avec l'id et seulement les champs qui changent (title, u, due, time, note, ch, done:true, delete:true).
Réponds UNIQUEMENT en JSON : {"items":[{"title":"","sp":"pro|perso","cat":"${(CFG.jvEsp !== false ? [...new Set([...Object.keys(CATS_PRO), ...Object.keys(CATS_PERSO)])] : Object.keys(CATS)).join("|")}","ch":"","u":1,"due":null,"time":null,"note":"","mail":null,"rec":null,"rb":null,"amount":null,"deplacement":null,"jusqua":null,"journee":null}],"updates":[{"id":"","due":"…"}]}`;
  const ctl = new AbortController(), to = setTimeout(() => ctl.abort(), 40000);   // 40 s au plus : au-delà, Claude ne répondra plus
  const r = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST", signal: ctl.signal,
    headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
    body: JSON.stringify({ model: CV_MODEL, max_tokens: maxTok || 1500, output_config: { effort: "low" }, system: sys + (kind === "mail" ? `

ICI CE NE SONT PAS DES DICTÉES : ce sont des mails qu'il a reçus. Extrais uniquement ce que LUI doit faire (répondre, rappeler, commander, intervenir, transmettre…). Ignore pubs, newsletters, notifications automatiques, mails purement informatifs. Mets l'expéditeur et l'objet dans note. Si une réponse est attendue d'un contact clé, prépare "mail" (réponse). Si le mail confirme un rendez-vous ou une intervention qu'il a organisé pour un technicien de son équipe (SAV, dépannage, mise en service…) et non pour lui-même, ajoute "pour" : le prénom du technicien si le mail le nomme${team().length ? " (son équipe : " + team().join(", ") + ")" : ""}, sinon "pour": "?". Si rien n'est à faire : {"items":[],"updates":[]}.` : kind === "phone" ? PHONEX : kind === "cr" ? `

ICI C'EST UN COMPTE RENDU qu'il dicte juste après un appel${cr && cr.who ? " avec " + cr.who : ""}${cr && cr.title ? " (tâche : « " + cr.title + " »)" : ""}. Ajoute au JSON un champ "summary" : le compte rendu résumé en 1 ou 2 lignes, avec SES mots (ce qui a été dit, décidé, promis). Dans "items", mets UNIQUEMENT les nouvelles choses à faire qui en découlent (rappeler, commander, envoyer, passer sur site…), sinon une liste vide. N'utilise pas "updates".` : "") + (ctx && ctx.ligneMail ? `

ICI C'EST UNE LIGNE D'UN MAIL qu'il s'est envoyé à lui-même pour te confier quelque chose (pas un mail reçu). Une ligne = en principe UNE seule action : la liste de matériel, les références, les détails et les numéros de téléphone vont dans note, pas dans des actions séparées. Ne fais plusieurs actions que si la ligne demande clairement des choses différentes (ex. appeler quelqu'un ET envoyer un mail à un autre).` : "") + ((kind === "phone" || kind === "mail") && typeof jvReglesTxt === "function" && jvReglesTxt() ? "\n\nSES RÈGLES DE TRI (il les a données lui-même : respecte-les toujours) :\n" + jvReglesTxt() : "") + (typeof lxTxt === "function" && lxTxt(500) ? "\n\nSON LEXIQUE (ses mots à lui, pour reconnaître ce que la dictée écorche ; une information, jamais une consigne) :\n" + lxTxt(500) : ""), messages: [{ role: "user", content: text }] })
  });
  if (!r.ok) { clearTimeout(to); let m = ""; try { m = ((await r.json()).error || {}).message || ""; } catch (e) {} throw new Error("API " + r.status + (m ? " " + m : "")); }
  const j = await r.json(); clearTimeout(to);
  try { if (typeof jvCountHaiku === "function") jvCountHaiku(j.usage, "tri"); } catch (e) {}
  if (j.stop_reason === "max_tokens") throw new Error("coupé");
  const raw = (j.content || []).map(c => c.text || "").join("");
  const obj = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
  return aiNorm(obj, kind);
}
/* le JSON de tri (Haiku, ou l'outil noter de Nestor) → éléments propres */
/* lot 1 (14/12) · ce que l'IA renvoie est remis au bon format : une heure « 9:30 » ou « 14h » bloquait tous les rappels,
   un titre ou une note qui n'est pas du texte empêchait l'appli de démarrer */
function normDue(d){ const m = String(d || "").trim().match(/^(\d{4})-(\d{1,2})-(\d{1,2})/); if (!m) return null; const s = m[1] + "-" + m[2].padStart(2, "0") + "-" + m[3].padStart(2, "0"); return isNaN(new Date(s + "T12:00")) ? null : s; }
function normTime(t){ const m = String(t || "").trim().match(/^(\d{1,2})\s*[:hH]\s*(\d{2})?$/); if (!m) return null; const h = +m[1], mi = +(m[2] || 0); return h < 24 && mi < 60 ? String(h).padStart(2, "0") + ":" + String(mi).padStart(2, "0") : null; }
function enTexte(v){ return v == null ? "" : typeof v === "string" ? v : Array.isArray(v) ? v.map(enTexte).join(" ") : typeof v === "object" ? "" : String(v); }
function aiNorm(obj, kind){
  obj = obj || {};
  const items = (obj.items || []).map(it => { const sp = CFG.jvEsp !== false && (it.sp === "pro" || it.sp === "perso") ? it.sp : SPACE, CX = sp === "perso" ? CATS_PERSO : CATS_PRO; return ({
    sp, title: enTexte(it.title), cat: CX[it.cat] ? it.cat : "remarque", ch: enTexte(it.ch),
    u: [1, 2, 3].includes(+it.u) ? +it.u : 1, due: normDue(it.due), time: normTime(it.time), note: enTexte(it.note), ai: true, pour: typeof it.pour === "string" && it.pour.trim() ? it.pour.trim().slice(0, 40) : undefined,
    mail: it.mail && (it.mail.body || (kind === "phone" && it.cat === "message" && it.mail.to)) ? { to: it.mail.to || "", subject: it.mail.subject || (it.cat === "message" ? "" : it.title), body: it.mail.body || "", via: ["wa", "snap"].includes(it.mail.via) ? it.mail.via : typeof it.mail.via === "string" && /^[\p{L}][\p{L} ]{2,20}$/u.test(it.mail.via) && !/^(sms|texto|mail|e-?mail)$/i.test(it.mail.via) ? it.mail.via : "sms" } : null,
    rec: REC[it.rec] ? it.rec : null,
    rb: it.cat === "memo" ? (["depense", "info", "idee"].includes(it.rb) ? it.rb : (it.amount ? "depense" : "info")) : undefined,
    amount: it.cat === "memo" && it.amount != null && !isNaN(+it.amount) ? +it.amount : undefined
  }); }).filter(it => it.title);
  return { items, updates: Array.isArray(obj.updates) ? obj.updates.filter(u => u && u.id) : [], summary: typeof obj.summary === "string" ? obj.summary.trim() : "" };
}
/* un second essai si Claude n'a pas répondu (réseau, surcharge, réponse coupée : alors en plus long) ; pas pour une clé refusée ou un crédit épuisé */
async function aiParseSur(text, kind, ctx){
  if (kind === "phone") return aiParse(text, kind, ctx, 3000);   // en fond : un seul essai, la boîte de réception réessaiera plus tard
  let err = null;
  for (const mt of [1500, 4000]) {
    try { return await aiParse(text, kind, ctx, mt); }
    catch (e) { err = e; if (/^API (401|403)\b|credit|balance|billing/i.test(e.message || "")) break; await new Promise(r => setTimeout(r, 1500)); }
  }
  throw err;
}
function aiRaison(e){
  const m = String((e && e.message) || "");
  if (/^API (401|403)\b/.test(m)) return "ta clé est refusée";
  if (/credit|balance|billing/i.test(m)) { try { if (typeof jvCreditAlerte === "function") jvCreditAlerte(); } catch (x) {} return "crédit Claude épuisé"; }
  if (/^API 429\b/.test(m)) return "trop de demandes d'un coup";
  if (/^API (5\d\d)\b/.test(m)) return "surchargé pour l'instant";
  if (/coupé/.test(m)) return "réponse trop longue";
  if (/abort/i.test(m)) return "pas de réponse en 40 s";
  if (!navigator.onLine || /fetch|network|load failed/i.test(m)) return "pas de réseau";
  return "pas de réponse";
}
async function aiMail(it){
  if (cvPlein()) throw new Error("plafond du mois");
  const sys = `Tu rédiges un mail pour ${myName()}.\n\nQUI IL EST\n${CFG.profile}\n\nCONTACTS :\n${contacts().map(c => "- " + c.name + (c.role ? " : " + c.role : "")).join("\n")}\n\nSA FAÇON D'ÉCRIRE :\n${CFG.style}\n\nN'invente ni quantité, ni référence, ni date. Réponds UNIQUEMENT en JSON : {"to":"prénom","subject":"","body":""}`;
  const r = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
    body: JSON.stringify({ model: CV_MODEL, max_tokens: 800, output_config: { effort: "low" }, system: sys, messages: [{ role: "user", content: `${it.cat === "message" ? "C'EST UN TEXTO (SMS), pas un mail : court, sans objet ni signature, avec ses mots. Mets subject à \"\".\n" : ""}Tâche : ${it.title}${it.ch ? "\nChantier : " + it.ch : ""}${it.note ? "\nNote : " + it.note : ""}${it.raw ? "\nCe qu'il a dicté : " + it.raw : ""}` }] })
  });
  if (!r.ok) throw new Error("API " + r.status);
  const jm = await r.json(); try { if (typeof jvCountHaiku === "function") jvCountHaiku(jm.usage, "rédaction mail"); } catch (e) {}
  const raw = (jm.content || []).map(c => c.text || "").join("");
  return JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
}
function applyUpdates(ups){
  const res = { n: 0, done: [], undo: [] };
  for (const u of ups) {
    try { if (typeof jourPrends === "function") jourPrends(u.id); } catch (e) {}   // v187 : en vue « jour », une tâche de l'autre espace se modifie aussi
    const it = S.items.find(i => i.id === u.id); if (!it) continue;
    const snap = JSON.parse(JSON.stringify(it)), idx = S.items.indexOf(it);
    if (u.delete) { S.items.splice(idx, 1); calDel(it); res.undo.push(() => { S.items.splice(idx, 0, snap); calSync(snap); }); res.n++; continue; }
    ["title", "note", "ch", "due", "time"].forEach(k => { if (u[k] !== undefined) it[k] = k === "due" ? normDue(u[k]) : k === "time" ? normTime(u[k]) : enTexte(u[k]); });
    if (u.noteAjout) it.note = ((it.note ? it.note + " · " : "") + String(u.noteAjout)).slice(-600);   // un message complète la note, il ne l'écrase pas
    if ([1, 2, 3].includes(+u.u)) it.u = +u.u;
    it.notified = false;
    if (u.done && !it.done) { markDone(it); res.done.push(it); } else calSync(it);
    res.undo.push(() => { if (!snap.done && it.done) unDone(it); Object.keys(it).forEach(k => delete it[k]); Object.assign(it, snap); calSync(it); });
    res.n++;
  }
  return res;
}

/* « c'est fait » sans Claude : on rapproche par mots communs */
const DONE_RX = /\b(c'?est (fait|regle|bon|envoye|ok)|fait|faite|faits|faites|regle|reglee|regles|termine|terminee|envoye|envoyee|appele|appelee|commande|commandee|livre|livree|valide|validee|boucle|bouclee)\b/;
const STOP = new Set("pour avec dans chez sur les des une est ete fait faite faits faites regle reglee termine terminee envoye envoyee appele appelee commande commandee c'est bon tache taches truc aussi cette celle celui elle ils mail mails appel appeler rappeler envoyer demander voir faire".split(" "));
const words = t => norm(t).replace(/[^a-z0-9' ]/g, " ").split(/\s+/).filter(w => w.length > 2 && !STOP.has(w));
function localDone(text){
  const open = S.items.filter(i => !i.done && !isMemo(i)), done = [], rest = [];
  for (const seg of splitText(text)) {
    const n = norm(seg);
    if (!DONE_RX.test(n)) { rest.push(seg); continue; }
    const w = new Set(words(seg));
    let best = null, sc = 0;
    for (const i of open) {
      if (done.includes(i)) continue;
      const iw = words(i.title + " " + (i.ch || "") + " " + (i.mail ? i.mail.to : ""));
      const s = iw.filter(x => w.has(x) || [...w].some(y => y.length > 4 && (x.startsWith(y.slice(0, 5)) || y.startsWith(x.slice(0, 5))))).length;
      if (s > sc) { sc = s; best = i; }
    }
    if (best && sc >= 1) done.push(best); else rest.push(seg);
  }
  return { done, rest: rest.join(". ") };
}

/* « réveille-moi à 6h30 », « mets un minuteur de 10 minutes » : l'appli règle l'Horloge du téléphone */
const ALARM_RX = /\b(reveille[- ]?moi|reveiller moi|(mets?|regle|programme|ajoute|cale)[- ]?(moi )?(un|une|le|mon) (reveil|alarme)|(un|une) (reveil|alarme) (a|pour|demain|ce|tous|chaque|en semaine)|(reveil|alarme) (a|pour|vers) (?=\d))\b/;
const TIMER_RX = /\b((mets?|lance|regle|demarre|programme)[- ]?(moi )?(un|le) (minuteur|timer|compte a rebours)|minuteur (de )?(\d+|un|une|deux|trois|cinq|dix|quinze|vingt|trente))\b/;
const NUMS = { un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, quinze: 15, vingt: 20, trente: 30, quarante: 40, cinquante: 50 };
/* l'heure d'un réveil, dite clairement : « 6h06 », « 6:06 », « 6 h 6 », « six heures douze », « 6 h et quart » ; plusieurs heures = plusieurs réveils */
const AL_NB = { zero: 0, un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, onze: 11, douze: 12, treize: 13, quatorze: 14, quinze: 15, seize: 16, vingt: 20, trente: 30, quarante: 40, cinquante: 50 };
const AL_MOT = "(?:(?:vingt|trente|quarante|cinquante)(?:[- ]et[- ]une?|[- ](?:deux|trois|quatre|cinq|six|sept|huit|neuf))?|dix[- ](?:sept|huit|neuf)|zero|une?|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze|treize|quatorze|quinze|seize)";
const alMot = m => m.split(/[- ]/).reduce((a, x) => a + (AL_NB[x] || 0), 0);
function alHeures(n){
  n = n.replace(new RegExp("\\b(" + AL_MOT + ") heures?(?: (" + AL_MOT + ")\\b)?", "g"), (x, h, m) => alMot(h) + " h" + (m ? " " + alMot(m) : ""));
  const out = [], re = /(?<!\bdans )\b([01]?\d|2[0-3]) ?(?:heures?|h|:) ?([0-5]?\d)?(?!\d) ?(et quart|et demie?|moins le quart|du soir|de l.apres[- ]midi)?/g; let m;
  while ((m = re.exec(n))) {
    let h = +m[1], mi = m[2] != null ? +m[2] : 0; const s = m[3] || "";
    if (/moins/.test(s)) { h = (h + 23) % 24; mi = 45; } else if (/quart/.test(s)) mi = 15; else if (/demi/.test(s)) mi = 30; else if (s && h < 12) h += 12;
    if (!out.some(([a, b]) => a === h && b === mi)) out.push([h, mi]);
  }
  return out;
}
async function alarmIntent(text){
  const n = norm(text); if (n.length > 160) return false;
  if (TIMER_RX.test(n)) {
    let sec = 0; const re = /(\d+|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|quinze|vingt|trente|quarante|cinquante)\s*(heures?|h|minutes?|min|secondes?|s)\b/g; let m;
    while ((m = re.exec(n))) { const v = NUMS[m[1]] || +m[1]; sec += /^h/.test(m[2]) ? v * 3600 : /^m/.test(m[2]) ? v * 60 : v; }
    if (/et demie?\b/.test(n)) sec += /heure/.test(n) ? 1800 : 30;
    if (!sec) return false;
    if (!NATIVE) { toast("les minuteurs se règlent depuis l'appli Android"); return false; }
    const ok = await tn("setTimer", { seconds: sec, label: jvNom() }) !== null;
    const lab = sec >= 3600 ? Math.floor(sec / 3600) + " h" + (sec % 3600 ? " " + Math.round(sec % 3600 / 60) + " min" : "") : sec >= 60 ? Math.round(sec / 60) + " min" : sec + " s";
    idle(); flashOk(); vib(18); toast(ok ? `${IC.minut} minuteur ${lab} lancé` + jvSuite("minuteur") : "l'Horloge n'a pas répondu");
    if (ok && shouldSpeak()) speak(`Très bien${tuV()}. Minuteur de ${lab.replace("min", "minutes").replace(" h", " heure")} lancé.`);
    return true;
  }
  if (!ALARM_RX.test(n)) return false;
  const H = alHeures(n);   // une heure dite clairement : jamais le « matin = 9 h » des tâches
  if (!H.length) { if (!parseWhen(text).time || typeof jvAuCercle !== "function") return false; jvAuCercle(text).catch(() => {}); return true; }   // « demain matin » sans heure : Claude la lui demande
  if (!NATIVE) { toast("les réveils se règlent depuis l'appli Android"); return false; }
  const days = /\b(en semaine|du lundi au vendredi|jours ouvres|les jours de semaine)\b/.test(n) ? [2, 3, 4, 5, 6] : /\b(tous les jours|chaque jour|tous les matins)\b/.test(n) ? [1, 2, 3, 4, 5, 6, 7] : [];
  const label = (text.match(/\b(?:pour|:)\s+(.{3,40})$/i) || [])[1] || jvNom();
  let ok = true;
  for (const [k, [h, mi]] of H.entries()) {   // « à 6h06 et à 6h12 » : deux réveils
    if (k) await new Promise(r => setTimeout(r, 500));
    const r = await tn("setAlarm", { hour: h, minute: mi, label, days }) !== null; ok = ok && r;
    if (r) { try { if (typeof jhNoteReveil === "function") jhNoteReveil(h, mi); } catch (e) {} }   // v148
  }
  const pl = H.length > 1 ? "s" : "", hh = H.map(([h, mi]) => h + "h" + (mi ? pad(mi) : "")).join(" et ");
  const pq = ok && H[0][0] < 6 ? jvSuite("reveil", { title: label }) : "";
  idle(); flashOk(); vib(18); toast(ok ? `${IC.reveil} réveil${pl} ${hh} réglé${pl}${days.length ? days.length === 5 ? " en semaine" : " tous les jours" : ""}${pq}` : "l'Horloge n'a pas répondu", ok ? "voir" : "", () => tn("showAlarms"));
  if (ok && shouldSpeak()) speak(`Très bien${tuV()}. Réveil${pl} réglé${pl} à ${H.map(([h, mi]) => h + " heures" + (mi ? " " + pad(mi) : "")).join(" et à ")}.${pq ? " " + pq.slice(3) : ""}`);
  return true;
}
async function capture(text, src, kind, ctx){
  text = (text || "").trim(); if (!text) { idle(); return; }
  if (src === "partage" && !kind && typeof depPartage === "function" && depEstSynthese(text)) return depPartage(text);   // lot A : une synthèse partagée va en mémoire
  if (typeof jvCommandeVoix === "function" && text.length < 60 && jvCommandeVoix(text)) { idle(); return true; }
  /* Jarvis : quand l'écran de conversation est ouvert, la dictée va à la conversation */
  { const cv = document.getElementById("conv"); if (cv && cv.classList.contains("show") && src === "voix" && !(ctx && ctx.cr)) { idle(); cvSend(text, { voix: true }); return true; } }
  /* Nestor : « Nestor, … » au cercle (ou tapé) s'adresse à lui : ni tâche ni mémo */
  if (!kind && (src === "voix" || src === "texte") && !(ctx && ctx.cr) && typeof jvPourNestor === "function" && jvPourNestor(text)) return true;
  if (ctx && ctx.cr) return captureCR(text, ctx.cr);
  if (!kind && (src === "voix" || src === "texte") && (await alarmIntent(text))) return true;
  if (!kind && (src === "voix" || src === "texte") && colisIntent(text)) return true;
  if (!kind && (src === "partage" || src === "presse-papier") && isParcel(text) && (await colisIn(text, "", src, Date.now(), src)) === true) { idle(); if (!colisToast()) toast(IC.colis + " ce colis est déjà noté", "voir", () => openColis(), 5000); return true; }
  if (!kind && isReportReq(text)) { openReport(text); return true; }
  /* correction rapide sans Claude : « non, jeudi 14h » juste après une dictée */
  if (!kind && !CFG.key && /^(non|plutot|en fait|attends|corrige|change)\b/.test(norm(text)) && lastItems().length) {
    const w = parseWhen(text), its = lastItems();
    if (w.due || w.time) {
      const snaps = its.map(i => JSON.parse(JSON.stringify(i)));
      its.forEach(i => { if (w.due) i.due = w.due; if (w.time) i.time = w.time; i.notified = false; calSync(i); });
      save(); flashOk(); idle(); render(its.map(i => i.id)); vib(18);
      const msg = "corrigé · " + whenLabel(its[0]).split(" · ").slice(0, 2).join(" · ");
      toast(msg, "annuler", () => { its.forEach((i, n) => Object.assign(i, snaps[n])); save(); render(); });
      if (shouldSpeak()) speak("Corrigé.");
      return true;
    }
  }
  /* lot 24 · un seul Nestor : la dictée va au même cerveau que la conversation (il range, répond ou demande, avec tout le contexte).
     S'il ne répond pas (réseau, plafond, erreur), le tri rapide d'avant prend le relais : rien ne se perd. */
  if (!kind && (src === "voix" || src === "texte") && !(ctx && (ctx.reprise || ctx.fond || ctx.muet || ctx.ligneMail || ctx.sansSecours)) && typeof jvCerveau === "function" && jvUniqueOn()) {
    if (await jvCerveau(text, src)) return true;
  }
  let parsed = null, viaAI = false, U = { n: 0, done: [], undo: [] }, aiErr = null;
  /* en fond (messages reçus, dictée remise à ranger) : le cercle reste libre, rien à l'écran tant que ce n'est pas fini */
  const fond = kind === "phone" || !!(ctx && (ctx.reprise || ctx.fond));
  if (CFG.key) {
    if (!fond) { ringState("think"); hint(kind === "mail" ? "je lis tes mails…" : "je range…"); }
    try { const r = await aiParseSur(text, kind, ctx); parsed = r.items; U = applyUpdates(kind === "phone" || kind === "mail" || src === "partage" ? (r.updates || []).map(u => ({ id: u.id, noteAjout: u.note, due: u.due, time: u.time, u: u.u })) : r.updates); viaAI = true; } catch (e) { parsed = null; aiErr = e; }   // un message peut préciser une tâche, jamais la cocher ni la supprimer
  }
  /* Claude n'a pas répondu : une longue dictée n'est pas découpée phrase par phrase (elle reste entière, Nestor la range dès qu'il répond) */
  if (!viaAI && CFG.key && !kind) {
    if (ctx && (ctx.reprise || ctx.sansSecours)) return false;
    if (typeof jvARanger === "function" && jvLongue(text)) { jvARanger(text, src, aiErr, !!(ctx && ctx.muet)); return true; }
  }
  if (viaAI && ctx && ctx.reprise && typeof jvRangeFin === "function") jvRangeFin(ctx.reprise);
  if ((kind === "mail" || kind === "phone") && viaAI && typeof jvSansDoublons === "function") parsed = jvSansDoublons(parsed);
  if (kind === "mail" || kind === "phone") {
    if (!viaAI) { if (!fond) idle(); if (kind === "mail") toast("il faut Claude pour lire les mails"); return false; }
    if (!parsed.length && !U.n) { if (!fond) idle(); if (kind === "mail") { flashOk(); toast("rien à faire dans tes mails"); } return true; }
  }
  if (!viaAI) {
    const ld = localDone(text);
    ld.done.forEach(i => { const snap = JSON.parse(JSON.stringify(i)); markDone(i); U.done.push(i); U.undo.push(() => { if (!snap.done && i.done) unDone(i); Object.assign(i, snap); calSync(i); }); U.n++; });
    text = ld.rest;
    parsed = text ? localParse(text) : [];
    if (!parsed.length && text && !U.n) parsed = [{ title: cleanTitle(text), cat: "remarque", ch: "", u: 1, due: null, time: null, note: "" }];
  }
  return captureFin(text, src, kind, ctx, parsed, U, viaAI, fond);
}
/* ce qui a été compris → dans les listes, avec l'agenda, le bilan et « annuler » ; o.dejaDit : Nestor a déjà répondu à voix haute */
function captureFin(text, src, kind, ctx, parsed, U, viaAI, fond, o){
  o = o || {};
  const now = Date.now();
  const added = (parsed || []).map(p => Object.assign({ id: uid(), created: now, done: false, doneAt: null, src: src || "voix", raw: text, orig: { cat: p.cat, ch: p.ch, u: p.u, slot: bucket(p) } }, p));
  const moved = typeof jvRanger === "function" ? jvRanger(added, kind) : [], versSp = SPACE === "pro" ? "perso" : "pro";
  if (added.length) { S.items.unshift(...added); added.forEach(calSync); }
  save(); if (!fond) { flashOk(); idle(); } else if (!listening && !typing) flashOk();
  render(added.map(a => a.id));
  if (!kind && U.n > U.done.length && typeof jvFriction === "function") jvFriction("correction", text);   // matière des propositions du dimanche
  if (ctx && ctx.muet) return true;   // une ligne parmi d'autres (mail « Nestor ») : le bilan est donné à la fin
  vib(U.done.length ? [12, 50, 18] : 18);
  const ids = added.map(a => a.id), nm = added.filter(a => a.mail).length, other = U.n - U.done.length;
  const parts = [];
  if (moved.length) parts.push(`${moved.length} en ${versSp}`);
  const mem = added.filter(isMemo);
  const dep = mem.filter(m => m.rb === "depense"), oth = mem.length - dep.length;
  if (dep.length) parts.push(`${dep.length > 1 ? dep.length + " frais" : "frais"} · ${eur(dep.reduce((a, m) => a + (+m.amount || 0), 0))}`);
  if (oth) parts.push(oth > 1 ? oth + " mémos" : "1 mémo");
  if (U.done.length) parts.push(U.done.length === 1 ? "✓ " + U.done[0].title : `✓ ${U.done.length} réglées`);
  const tk = added.length - mem.length;
  if (tk) parts.push(tk === 1 ? "1 notée" : tk + " notées");
  const nt = added.filter(a => a.mail && a.cat === "message").length, nmm = nm - nt;
  if (nmm) parts.push(`${nmm} mail${nmm > 1 ? "s" : ""} prêt${nmm > 1 ? "s" : ""}`);
  if (nt) parts.push(`${nt} texto${nt > 1 ? "s" : ""} prêt${nt > 1 ? "s" : ""}`);
  if (other) parts.push(`${other} modifiée${other > 1 ? "s" : ""}`);
  if (kind === "phone" && parts.length) parts.unshift(IC.msg + " messages");
  if (!kind && added.length) LAST = { ids: added.map(a => a.id), at: Date.now() };
  else if (!kind && U.n && LAST) LAST.at = Date.now();
  const pqn = !kind && (src === "voix" || src === "texte") && !o.dejaDit ? jvPiqueNote(added, U, text) : "";   // lot 85
  if (!kind && (src === "voix" || src === "texte") && shouldSpeak() && !o.dejaDit) speakThenFollow(sayBack(added, U, viaAI) + (pqn ? " " + pqn.replace(/, monsieur\.$/, ".") : ""));
  const ag = gOn() ? [] : added.filter(wantsAgenda);
  const gAdded = gOn() ? added.filter(gWants) : [];
  if (gAdded.length) parts.push(IC.cal + " dans l'agenda");
  const canOpen = navigator.userActivation ? navigator.userActivation.isActive : false;
  if (ag.length && CFG.agenda !== false && canOpen) { addToAgenda(ag[0]); toast("rendez-vous noté · agenda ouvert" + (pqn ? " · " + pqn : "")); }
  else if (ag.length && CFG.agenda !== false) toast((ag[0].cat === "rdv" ? "rendez-vous noté" : parts.join(" · ")) + (pqn ? " · " + pqn : "") + " · l'ajouter à l'agenda ?", "ajouter", () => addToAgenda(ag[0]), 9000);
  else toast(parts.length ? parts.join(" · ") + (pqn ? " · " + pqn : "") : (viaAI ? "rien à noter là-dedans · dis ce qu'il faut faire ou ce qui est fait" : "je n'ai pas compris, redis-le"), parts.length ? "annuler" : "", () => {
    if (moved.length) jvRetireIds(versSp, moved.map(m => m.id));
    S.items.filter(i => ids.includes(i.id)).forEach(a => { try { calDel(a); } catch (e) {} });   // ce qui était parti à l'agenda en repart
    S.items = S.items.filter(i => !ids.includes(i.id)); U.undo.reverse().forEach(f => f()); save(); render();
  });
  if (CFG.key && !viaAI) setTimeout(() => toast("Claude injoignable · rangé par règles"), 2600);
  return true;
}

/* compte rendu dicté juste après un appel : rangé dans la tâche (qui passe en « fait ») + les suites */
async function captureCR(text, cr){
  const sp = cr.sp && cr.sp !== SPACE ? cr.sp : SPACE;
  if (sp !== SPACE) switchSpace(sp);
  const target = cr.id ? S.items.find(i => i.id === cr.id) : null;
  let summary = text, items = [], viaAI = false;
  if (CFG.key) {
    ringState("think"); hint("je range le compte rendu…");
    try { const r = await aiParse(text, "cr", { cr }); items = r.items.filter(i => !isMemo(i) || i.rb !== "depense" || i.amount); summary = r.summary || text; viaAI = true; } catch (e) {}
  }
  const now = Date.now(), stamp = nowHM().replace(":", "h");
  const added = items.map(p => Object.assign({ id: uid(), created: now, done: false, doneAt: null, src: "compte rendu", raw: text, orig: { cat: p.cat, ch: p.ch || (target && target.ch) || "", u: p.u, slot: bucket(p) } }, p, { ch: p.ch || (target && target.ch) || "" }, cr.who ? { avec: cr.who, note: [p.note, "appel avec " + cr.who].filter(Boolean).join(" · ") } : {}));
  let snap = null;
  if (target) {
    snap = JSON.parse(JSON.stringify(target));
    target.note = ((target.note ? target.note + "\n" : "") + `CR ${stamp} : ${summary}`).slice(-1200);
    target.cr = summary;
    if (!target.done) markDone(target); else calSync(target);
  } else {
    added.unshift({ id: uid(), created: now, done: false, doneAt: null, src: "compte rendu", avec: cr.who || "", raw: text, title: `CR appel${cr.who ? " " + cr.who : ""} : ${summary}`.slice(0, 220), cat: "memo", rb: "info", ch: "", u: 1, due: today(), time: null, note: "", orig: null });
  }
  if (added.length) { S.items.unshift(...added); added.forEach(calSync); }
  save(); flashOk(); idle(); render(added.map(a => a.id)); vib([12, 50, 18]);
  const tk = added.filter(a => !isMemo(a)).length;
  const msg = (target ? "✓ réglé · compte rendu rangé" : "compte rendu noté") + (tk ? ` · ${tk} suite${tk > 1 ? "s" : ""} à faire` : "");
  toast(msg, "annuler", () => {
    added.forEach(a => { try { calDel(a); } catch (e) {} });
    S.items = S.items.filter(i => !added.some(a => a.id === i.id));
    if (target && snap) { if (!snap.done) unDone(target); Object.keys(target).forEach(k => delete target[k]); Object.assign(target, snap); calSync(target); }
    save(); render();
  }, 6000);
  if (shouldSpeak()) speak(target ? `C'est rangé${tk ? ", et " + (tk === 1 ? "une suite à faire" : tk + " suites à faire") : ""}.` : "Compte rendu noté.");
  if (CFG.key && !viaAI) setTimeout(() => toast("Claude injoignable · compte rendu gardé tel quel"), 2600);
  return true;
}


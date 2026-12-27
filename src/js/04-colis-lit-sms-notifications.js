/* ===== COLIS : on lit les SMS / notifications / mails des transporteurs, un colis = une seule ligne ===== */
const C_CARRIERS = [
  ["Vinted Go", /vinted\s*go\b/i], ["Mondial Relay", /mondial\s*relay|mondialrly|point\s+relais\s*®/i], ["InPost", /\binpost\b/i],
  ["Relais Colis", /relais\s*colis/i], ["Chronopost", /chronopost|shop\s*2\s*shop/i], ["DPD", /\bdpd\b/i], ["Pickup", /\bpickup\b/i],
  ["Colissimo", /colissimo/i], ["La Poste", /la\s*poste|laposte/i], ["Amazon Locker", /amazon\s*(?:hub|locker|counter)|locker\s+amazon/i],
  ["GLS", /\bgls\b/i], ["UPS", /\bups\b/i], ["DHL", /\bdhl\b/i], ["FedEx", /fedex/i], ["Colis Privé", /colis\s*priv[ée]/i], ["Cainiao", /cainiao/i]
];
const C_SHOPS = [["Vinted", /vinted/i], ["Amazon", /amazon/i], ["Leboncoin", /leboncoin|le\s*bon\s*coin/i], ["Temu", /\btemu\b/i], ["Shein", /\bshein\b/i], ["AliExpress", /aliexpress/i], ["Cdiscount", /cdiscount/i], ["Fnac", /\bfnac\b/i], ["Zalando", /zalando/i], ["Decathlon", /decathlon/i], ["Back Market", /back\s*market/i], ["Darty", /\bdarty\b/i], ["Boulanger", /\bboulanger\b/i], ["Leroy Merlin", /leroy\s*merlin/i]];
const C_PROMO = /(?:^|\s)-\s?\d{1,2}\s?%|\bpromo|\br[ée]duction|\bsoldes\b|black\s*friday|\boffres?\b|parrain|bon\s+d['’]achat|\d{1,2}\s?%\s+(?:de\s+)?r[ée]duc|\bgagne[rz]?\b|jeu[- ]concours|newsletter|d[ée]couvre[sz]?\s+nos/i;
const C_KW = /\bcolis\b|\bparcel\b|\bpackage\b|\blocker\b|\bconsigne\b|point\s+relais|\brelais\b|code\s+(?:de\s+)?retrait|\bretrait\b|\blivr[ée]|\blivraison\b|exp[ée]di[ée]|\bpickup\b|en\s+cours\s+d['’]acheminement/i;
const C_ST = {
  retire: /(?:a|ont)\s+(?:bien\s+)?[ée]t[ée]\s+(?:r[ée]cup[ée]r[ée]|retir[ée])s?|r[ée]cup[ée]r[ée]\s+avec\s+succ[eè]s|colis\s+r[ée]cup[ée]r[ée]|merci\s+d['’]avoir\s+r[ée]cup[ée]r[ée]|picked\s+up|collected/i,
  dispo: /disponible|vous\s+attend|t['’]attend|est\s+arriv[ée]|arriv[ée]e?\s+(?:au|dans|à|a|chez|en)\b|pr[êe]t\s+(?:à|a)\s+[êe]tre\s+retir|peut\s+[êe]tre\s+retir|(?:à|a)\s+retirer|en\s+attente\s+de\s+retrait|d[ée]pos[ée]\s+(?:dans|au|en|chez)\s+(?:le\s+|la\s+|votre\s+|ton\s+)?(?:locker|consigne|point|relais|casier)|code\s+(?:de\s+)?retrait|(?:r[ée]cup[ée]rer|retirer)\s+(?:ton|votre|le|vos|tes|les)\s+colis|ready\s+for\s+pick/i,
  livre: /(?:a|ont)\s+(?:bien\s+)?[ée]t[ée]\s+livr[ée]|\blivr[ée]e?s?\s+(?:aujourd|ce\s+|dans\s+(?:votre|ta)\s+bo[iî]te|en\s+bo[iî]te|chez\s+vous|à\s+(?:votre|ton)\s+domicile|devant|au\s+gardien)|\bdelivered\b|d[ée]pos[ée]\s+dans\s+(?:votre|ta)\s+bo[iî]te/i,
  route: /exp[ée]di[ée]|en\s+route|en\s+cours\s+de\s+livraison|en\s+cours\s+d['’]acheminement|pris\s+en\s+charge|en\s+transit|sera\s+livr[ée]|arrive(?:ra)?\s+(?:demain|aujourd|bient[ôo]t|le\s)|livraison\s+pr[ée]vue|\bshipped\b|on\s+its\s+way|out\s+for\s+delivery|vient\s+de\s+partir/i
};
const C_AT_RELAY = /point\s+relais|\brelais\b|\blocker\b|\bconsigne\b|\bpickup\b|bureau\s+de\s+poste|point\s+(?:de\s+)?retrait|casier|vinted\s*go/i;
function colisStatus(t){
  if (C_ST.retire.test(t)) return "retire";
  if (C_ST.livre.test(t) && C_AT_RELAY.test(t) && !/bo[iî]te\s+aux\s+lettres|domicile/i.test(t)) return "dispo";   // « livré au point relais » = à retirer
  if (C_ST.dispo.test(t)) return "dispo";
  if (C_ST.livre.test(t)) return "livre";
  if (C_ST.route.test(t)) return "route";
  return null;
}
const C_CODE_RX = /\b(?:code|pin)(?:\s+(?:de\s+|d['’]\s*)?(?:retrait|r[ée]cup[ée]ration|collecte|ouverture|d[ée]verrouillage|secret|confidentiel|acc[eè]s|s[ée]curit[ée]|livraison))?\s*(?:est|sera)?\s*(?:le|:|=|n°)?\s*[:\-–]?\s*((?:\d{2,4}[ \-]){1,3}\d{2,4}\b|[A-Z0-9]{4,10}\b)/gi;
function colisCode(t){
  let m, best = "", bestScore = -1;
  C_CODE_RX.lastIndex = 0;
  while ((m = C_CODE_RX.exec(t))) {
    const before = t.slice(Math.max(0, m.index - 12), m.index).toLowerCase(), head = m[0].toLowerCase();
    if (/promo|postal|r[ée]duc/.test(before + head)) continue;
    const c = m[1].replace(/[ \-]/g, "").toUpperCase();
    if (c.length < 4 || c.length > 10 || !/\d/.test(c)) continue;
    if (/^(19|20)\d\d$/.test(c) && /\b(19|20)\d\d\b/.test(t.slice(m.index - 8, m.index + m[0].length + 2)) && !/retrait/.test(head)) continue;
    const score = (/retrait|r[ée]cup|collecte|ouverture|d[ée]verrou/.test(head) ? 3 : 0) + (/^\d+$/.test(c) ? 1 : 0);
    if (score > bestScore) { best = c; bestScore = score; }
  }
  return best;
}
function colisRef(t){
  const m = t.match(/\b(?:n[°o]|num[ée]ro|suivi|colis|tracking|envoi)\s*(?:de\s+suivi\s*)?[:\s]*([A-Z]{0,2}\d[A-Z0-9]{7,21})\b/i);
  return m ? m[1].toUpperCase() : "";
}
const C_MON = { janv: 1, fevr: 2, mars: 3, avr: 4, mai: 5, juin: 6, juil: 7, aout: 8, sept: 9, oct: 10, nov: 11, dec: 12 };
function colisUntil(t, base){
  base = base || new Date();
  const mk = (d, mo, y) => {
    let yy = y ? (+y < 100 ? 2000 + +y : +y) : base.getFullYear();
    let dt = new Date(yy, mo - 1, d, 12);
    if (!y && dt < new Date(base.getTime() - 30 * 864e5)) dt = new Date(yy + 1, mo - 1, d, 12);
    return isNaN(dt) || mo < 1 || mo > 12 || d < 1 || d > 31 ? "" : `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, "0")}-${String(dt.getDate()).padStart(2, "0")}`;
  };
  const cue = "(?:jusqu['’]?\\s?(?:au|à|a)|avant\\s+le|au\\s+plus\\s+tard\\s+le|d['’]ici\\s+(?:au|le)|date\\s+limite\\s*:?\\s*(?:le)?|limite\\s*:\\s*|until)";
  const wd = "(?:(?:lun|mar|mer|jeu|ven|sam|dim)[a-z]*\\.?\\s+)?";
  let m = t.match(new RegExp(cue + "\\s+" + wd + "(\\d{1,2})[\\/.\\-](\\d{1,2})(?:[\\/.\\-](\\d{2,4}))?", "i"));
  if (m) return mk(+m[1], +m[2], m[3]);
  const n = norm(t).replace(/[’]/g, "'");
  m = n.match(new RegExp("(?:jusqu'?\\s?(?:au|a)|avant\\s+le|au\\s+plus\\s+tard\\s+le|d'ici\\s+(?:au|le)|date\\s+limite\\s*:?\\s*(?:le)?|until)\\s+" + wd + "(\\d{1,2})(?:er)?\\s+(janv|fevr|mars|avr|mai|juin|juil|aout|sept|oct|nov|dec)[a-z]*\\.?(?:\\s+(\\d{4}))?", "i"));
  if (m) return mk(+m[1], C_MON[m[2]], m[3]);
  m = t.match(/(?:pendant|sous|durant|dans\s+les|encore|reste\s+disponible|avez|as|disposez\s+de|dispose\s+de|d[ée]lai\s+de)\s+(\d{1,2})\s+jours?/i);
  if (m) { const d = new Date(base.getTime() + +m[1] * 864e5); return mk(d.getDate(), d.getMonth() + 1, d.getFullYear()); }
  return "";
}
const C_PLACE_KW = "(?:point\\s+relais\\s*®?|relais\\s+(?:colis|pickup)\\s*®?|relais|locker(?:\\s+(?:inpost|amazon(?:\\s+hub)?|vinted\\s*go))?|amazon\\s+hub(?:\\s+locker|\\s+counter)?|consigne(?:\\s+(?:pickup|inpost))?|point\\s+(?:vinted\\s*go|pickup|de\\s+retrait|retrait|de\\s+collecte)|pickup(?:\\s+station)?|bureau\\s+de\\s+poste|casier)";
function colisPlace(t){
  const tail = "\\s*(?:®|:|-|–)?\\s*([^\\n.;!—|]{3,90})";
  const tries = [new RegExp("(?:dans|au|aux|à|a|en|vers|sur)\\s+(?:votre\\s+|ton\\s+|le\\s+|la\\s+|l['’]\\s*|ce\\s+)?" + C_PLACE_KW + tail, "gi"),
    new RegExp("chez\\s+(?:votre\\s+|ton\\s+)?(?:commer[çc]ant\\s+|" + C_PLACE_KW + "\\s*)?" + tail, "gi"), new RegExp(C_PLACE_KW + tail, "gi")];
  for (const rx of tries) for (const m of t.matchAll(rx)) {
    let p = m[1].replace(/\s+(?:jusqu|avant\s+le|(?:à|a)\s+retirer|(?:à|a)\s+r[ée]cup[ée]rer|à\s+partir|a\s+partir|avec\s+|muni|munie|pr[ée]sente|code|pour\s+|d[èe]s\s+|ouvert|horaires|https?:|www\.|il\s+t|elle\s+t|il\s+sera|disponible|qui\s+|pendant|sous\s+\d|retire|r[ée]cup[ée]re|n['’]oublie|infos?\b|plus\s+d)[\s\S]*$/i, "").replace(/^(?:votre|ton|le|la|du|de\s+la|:|-|–|®)\s+/i, "").replace(/^(?:votre|ton|le|la)\s+/i, "").replace(/[,\s\-–:]+$/, "").trim();
    if (/^(?:votre|ton|le|la|les|vos|tes|de|du)$/i.test(p) || p.length < 3) continue;
    return p.length > 60 ? p.slice(0, 60).replace(/\s+\S*$/, "") + "…" : p;
  }
  return "";
}
function colisArt(t){
  const m = t.match(/[«"“]\s*([^»"”]{3,60}?)\s*[»"”]/);
  return m ? m[1].trim() : "";
}
function isParcel(t){
  if (!C_KW.test(t)) return false;
  if (C_PROMO.test(t) && !/code\s+(?:de\s+)?retrait|disponible|vous\s+attend|t['’]attend|exp[ée]di|livr[ée]/i.test(t)) return false;
  return C_CARRIERS.some(([, r]) => r.test(t)) || C_SHOPS.some(([, r]) => r.test(t)) || /\bcolis\b|\bparcel\b|\bpackage\b/i.test(t);
}
/* un message → un colis (ou rien) */
function parseColis(text, who, app, at){
  const all = [app, who, text].filter(Boolean).join(" ");
  if (!isParcel(all)) return null;
  const st = colisStatus(text + " " + (who || ""));
  if (!st) return { st: null, parcel: true };
  const base = at ? new Date(at) : new Date();
  const carrier = (C_CARRIERS.find(([, r]) => r.test(all)) || [""])[0];
  let shop = (C_SHOPS.find(([, r]) => r.test(all)) || [""])[0];
  if (!shop && carrier === "Vinted Go") shop = "Vinted";
  if (!shop && carrier === "Amazon Locker") shop = "Amazon";
  return {
    st, carrier: carrier === "Amazon Locker" && shop === "Amazon" ? "Locker" : carrier, shop,
    code: st === "dispo" || st === "retire" ? colisCode(text) : "", ref: colisRef(text),
    until: st === "dispo" ? colisUntil(text, base) : "", place: st === "dispo" ? colisPlace(text) : "",
    art: colisArt(text), urgent: /dernier\s+jour|derni[eè]re\s+chance|sera\s+retourn[ée]|retour\s+(?:à|a)\s+l['’]exp[ée]diteur|dernier\s+rappel/i.test(text)
  };
}
/* la boîte à colis : commune aux deux espaces, un colis = une ligne, les relances ne font que la mettre à jour */
const C_OPEN = c => c.st === "dispo" || c.st === "route";
const C_RANK = { route: 1, dispo: 2, retire: 3, livre: 3, expire: 3 };
/* v152 : « locker ALDI Villeneuve » dit par Vinted et « ALDI Villeneuve » dit par Mondial Relay sont le même lieu : on compare les mots utiles, pas le début de la phrase */
const C_PL_STOP = new Set(["locker", "point", "relais", "consigne", "pickup", "24", "7", "rue", "avenue", "de", "du", "la", "le", "les", "des", "au", "aux", "a", "et", "bd", "boulevard", "place", "chemin"]);
const colisPlaceTok = t => new Set(norm(t || "").replace(/[^a-z0-9 ]+/g, " ").split(/\s+/).filter(w => w && !C_PL_STOP.has(w)));
function colisPlaceSame(a, b){
  if (!a || !b) return false;
  const A = colisPlaceTok(a), B = colisPlaceTok(b), [sm, lg] = A.size <= B.size ? [A, B] : [B, A];
  if (sm.size < 2) return false;
  for (const w of sm) if (!lg.has(w)) return false;
  return true;
}
function colisMerge(list, p, src, at){
  at = at || Date.now();
  const same = c => (p.shop && c.shop === p.shop) || (p.carrier && c.carrier === p.carrier);
  const samePlace = c => colisPlaceSame(c.place, p.place);
  const near = (c, min) => Math.abs(at - c.firstAt) <= min * 60000;
  const bare = p.st === "dispo" && !p.code && !p.ref && !p.carrier;   // le « ton achat t'attend » d'un site : ni code, ni numéro, ni transporteur
  const artOk = c => !(p.art && c.art && norm(p.art) !== norm(c.art));
  const open = list.filter(C_OPEN).sort((a, b) => a.firstAt - b.firstAt);
  let ex = null;
  if (p.code) ex = list.find(c => c.code === p.code && at - c.firstAt < 45 * 864e5);
  if (!ex && p.ref) ex = list.find(c => c.ref === p.ref);
  if (!ex && p.st === "dispo" && p.code) {   // le code arrive : il prend la fiche sans code du même lieu (la plus proche dans le temps, sinon la plus ancienne des 48 h)
    const cand = open.filter(c => c.st === "dispo" && !c.code && !c.ref && artOk(c) && at - c.firstAt < 48 * 36e5 && (samePlace(c) || (same(c) && (!c.place || !p.place))));
    ex = cand.find(c => near(c, 15)) || cand[0] || null;
    if (ex && cand.length > 1 && !near(ex, 15) && !p.shop) ex.shop = "";   // plusieurs possibles : l'origine n'est pas sûre, on ne l'affiche pas
  }
  if (!ex && p.st === "dispo" && bare) ex = open.find(c => c.st === "dispo" && artOk(c) && samePlace(c) && near(c, 15) && (!c.shop || c.shop === p.shop)) || null;   // même notification reçue par deux voies, ou juste après le code
  else if (!ex && p.st === "dispo" && !p.code) ex = open.find(c => c.st === "dispo" && (samePlace(c) || (same(c) && !p.place))) || null;   // relance d'un transporteur sans code
  if (!ex && (p.st === "retire" || p.st === "livre") && !p.code && !p.ref) {
    const cand = open.filter(c => (p.st === "retire" ? c.st === "dispo" : true) && (same(c) || samePlace(c)) && artOk(c));
    ex = cand[0] || (open.filter(c => p.st === "retire" ? c.st === "dispo" : c.st === "route").length === 1 && !p.shop && !p.carrier ? open.find(c => p.st === "retire" ? c.st === "dispo" : c.st === "route") : null);
  }
  if (!ex && p.st === "route" && !p.ref) ex = open.find(c => c.st === "route" && same(c) && artOk(c) && p.art && c.art) || null;
  if (ex) {
    if (!C_OPEN(ex)) return { c: ex, what: "old" };                         // vieux rappel d'un colis déjà retiré : on ignore
    const up = C_RANK[p.st] > C_RANK[ex.st];
    if (up) { ex.st = p.st; if (!C_OPEN(ex)) ex.doneAt = at; }
    const gotCode = !!(p.code && !ex.code);
    for (const k of ["code", "ref", "place", "art", "shop", "carrier"]) if (p[k] && !ex[k]) ex[k] = p[k];
    if (p.until && (!ex.until || p.st === "dispo")) ex.until = p.until;
    if (p.urgent) ex.urgent = true;
    ex.n = (ex.n || 1) + 1; ex.lastAt = at; if (src && !(ex.src || []).includes(src)) ex.src = (ex.src || []).concat(src);
    return { c: ex, what: up ? (ex.st === "dispo" ? "arrive" : ex.st) : gotCode ? "code" : "repeat" };
  }
  if (!C_OPEN(p)) return { c: null, what: "none" };                           // « livré » / « retiré » d'un colis qu'on ne suivait pas
  const c = { id: Date.now().toString(36) + Math.random().toString(36).slice(2, 6), st: p.st, shop: p.shop || "", carrier: p.carrier || "", code: p.code || "", ref: p.ref || "", place: p.place || "", until: p.until || "", art: p.art || "", urgent: !!p.urgent, firstAt: at, lastAt: at, n: 1, src: src ? [src] : [] };
  list.unshift(c);
  return { c, what: c.st === "dispo" ? "arrive" : "new" };
}
/* les colis trop vieux sortent tout seuls */
/* v152 : les doublons déjà dans la liste (une fiche sans code + celle qui porte le code, au même lieu, à quelques minutes) ne font plus qu'une */
function colisDedupe(list){
  const out = [];
  for (const c of list) {
    const k = c.st === "dispo" && c.code ? out.find(o => o.st === "dispo" && o.code === c.code) : null;
    if (k) { k.n = (k.n || 1) + (c.n || 1); k.firstAt = Math.min(k.firstAt, c.firstAt); for (const f of ["ref", "place", "art", "shop", "carrier", "until"]) if (c[f] && !k[f]) k[f] = c[f]; continue; }
    out.push(c);
  }
  for (const a of out.slice()) {
    if (!(a.st === "dispo" && !a.code && !a.ref && !a.carrier)) continue;
    const b = out.filter(o => o !== a && o.st === "dispo" && o.code && !o.shop && colisPlaceSame(o.place, a.place) && Math.abs(o.firstAt - a.firstAt) <= 15 * 60000)
      .sort((x, y) => Math.abs(x.firstAt - a.firstAt) - Math.abs(y.firstAt - a.firstAt))[0];
    if (b) { b.shop = a.shop; b.n = (b.n || 1) + (a.n || 1); b.firstAt = Math.min(b.firstAt, a.firstAt); out.splice(out.indexOf(a), 1); }
  }
  return out;
}
function colisTidy(list, now){
  now = now || Date.now();
  list = colisDedupe(list);
  const td = new Date(now); const t = `${td.getFullYear()}-${String(td.getMonth() + 1).padStart(2, "0")}-${String(td.getDate()).padStart(2, "0")}`;
  for (const c of list) {
    if (c.st === "dispo" && ((c.until && c.until < t && now - c.lastAt > 864e5) || (!c.until && now - c.firstAt > 16 * 864e5))) { c.st = "expire"; c.doneAt = now; }
    if (c.st === "dispo" && !c.code && !c.ref && !c.carrier && now - c.firstAt > 72 * 36e5) { c.st = "expire"; c.doneAt = now; }   // v152 : un « ton achat t'attend » dont le code n'est jamais venu
    if (c.st === "route" && now - c.lastAt > 21 * 864e5) { c.st = "expire"; c.doneAt = now; }
  }
  return list.filter(c => C_OPEN(c) || now - (c.doneAt || c.lastAt) < 10 * 864e5).slice(0, 60);
}
function colisName(c){ return [c.shop, c.carrier && c.carrier !== c.shop ? c.carrier : ""].filter(Boolean).join(" · ") || "Colis"; }

let COLIS = colisTidy(LS.get("tempo_colis", []));
let saveColis = () => LS.set("tempo_colis", COLIS);
const colisOpen = () => COLIS.filter(c => c.st === "dispo").sort((a, b) => (a.until || "9").localeCompare(b.until || "9") || a.firstAt - b.firstAt);
const colisWay = () => COLIS.filter(c => c.st === "route").sort((a, b) => b.lastAt - a.lastAt);
const colisHot = c => c.urgent || (c.until && c.until <= ymd(addDays(1)));
const fmtCode = c => /^\d{6}$/.test(c) ? c.slice(0, 3) + " " + c.slice(3) : /^\d{8}$/.test(c) ? c.slice(0, 4) + " " + c.slice(4) : c;
const dayLab = d => { if (!d) return ""; const x = new Date(d + "T12:00"), k = Math.round((x - new Date(today() + "T12:00")) / 864e5); return k === 0 ? "aujourd'hui" : k === 1 ? "demain" : WD[x.getDay()].slice(0, 3) + ". " + x.getDate() + (x.getMonth() !== new Date().getMonth() ? " " + MO[x.getMonth()].slice(0, 4) + "." : ""); };
const agoLab = ts => { const k = Math.round((new Date(today() + "T12:00") - new Date(ymd(new Date(ts)) + "T12:00")) / 864e5); return k <= 0 ? "aujourd'hui" : k === 1 ? "hier" : "il y a " + k + " jours"; };
const C_DIG = /disponible|vous\s+attend|t['’]attend|arriv|retrait|exp[ée]di|livr|\bcode\b/i;
const PARCEL_APP_RX = /vinted|amazon|mondial|relay|inpost|relais|colis|chronopost|poste|dpd|\bgls\b|\bups\b|dhl|fedex|pickup|cainiao|temu|shein|aliexpress|cdiscount|17track|parcel/i;
async function colisAI(text){
  if (!CFG.key) return null;
  try {
    const raw = await claudeText(`Tu lis un message de livraison de colis (SMS, notification ou mail) reçu par ${myName()}. Réponds UNIQUEMENT en JSON : {"st":"dispo|route|livre|retire|aucun","code":"","place":"","until":"","ref":"","shop":"","carrier":"","art":""}.
dispo = le colis l'attend dans un point relais, un locker ou un bureau de poste ; route = expédié ou en chemin ; livre = livré chez lui ; retire = déjà récupéré ; aucun = pub, avis, autre chose.
code = le code de retrait exact (jamais un code promo ni un code postal). place = le nom du point relais (+ ville). until = date limite de retrait AAAA-MM-JJ ou "". shop = Vinted, Amazon… ; carrier = Mondial Relay, InPost… Aujourd'hui : ${today()}.`, text.slice(0, 2500), 220);
    const o = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
    if (!["dispo", "route", "livre", "retire"].includes(o.st)) return { st: null };
    const s = (v, n) => String(v || "").trim().slice(0, n);
    return { st: o.st, code: s(o.code, 12).replace(/[\s-]/g, "").toUpperCase(), place: s(o.place, 60), until: /^\d{4}-\d\d-\d\d$/.test(o.until || "") ? o.until : "", ref: s(o.ref, 24).toUpperCase(), shop: s(o.shop, 20), carrier: s(o.carrier, 20), art: s(o.art, 60) };
  } catch (e) { return null; }
}
let COLIS_NEWS = [];
/* un message de colis → la boîte à colis. Renvoie true s'il parlait de colis (il ne va alors pas dans la liste de tâches) */
async function colisIn(text, who, app, at, src){
  let p = parseColis(text || "", who || "", app || "", at);
  if (!p) return false;
  const weak = !p.st || (p.st === "dispo" && !p.code && /\bcode\b/i.test(text || "") && !/qr\s*code|dans\s+l['’]app/i.test(text || ""));
  if (weak && C_DIG.test(text || "")) {
    const a = await colisAI([who, text].filter(Boolean).join(" — "));
    if (a && a.st) p = Object.assign({}, p, Object.fromEntries(Object.entries(a).filter(([, v]) => v)));
  }
  if (!p.st) return "bruit";   // pas un colis suivi : le texte n'est pas perdu (« déposer le colis Vinted demain » reste une tâche)
  const r = colisMerge(COLIS, p, src, at || Date.now());
  if (r.what === "arrive" || r.what === "code" || (r.c && r.c.urgent && !r.c.urgentSaid && r.c.st === "dispo")) { COLIS_NEWS.push(r); if (r.c.urgent) r.c.urgentSaid = true; }
  saveColis(); return true;
}
function colisToast(){
  if (!COLIS_NEWS.length) return false;
  const n = COLIS_NEWS.splice(0), c = n[n.length - 1].c;
  render(); schedulePushSync(); if ($("colis").classList.contains("show")) paintColis();
  const msg = n.length > 1 ? `${IC.colis} ${n.length} colis mis à jour` : c.urgent && n[0].what !== "arrive" ? `${IC.colis} dernier jour · ${colisName(c)}` : `${IC.colis} ${colisName(c)} à retirer${c.code ? " · code " + fmtCode(c.code) : ""}`;
  toast(msg, "voir", () => openColis(c.id), 7000);
  return true;
}
function appFor(c){
  const apps = LS.get("tempo_apps", []), keys = [c.shop, c.carrier].filter(Boolean).map(k => norm(k).split(" ")[0]).filter(k => k.length > 2);
  for (const k of keys) { const a = apps.find(x => norm(x.label).includes(k)); if (a) return a; }   // d'abord la boutique (Vinted), puis le transporteur
  return null;
}
function colisSection(){
  const d = colisOpen(); if (!d.length) return "";
  return `<section class="grp colis" id="g-colis"><h3>colis à retirer · ${d.length}</h3>${d.map(c => `<div class="cl${colisHot(c) ? " hot" : ""}" data-cid="${c.id}"><div class="tx"><div class="tt">${esc(colisName(c))}</div><div class="sub">${esc([c.place, c.until ? "jusqu'à " + dayLab(c.until) : ""].filter(Boolean).join(" · ") || "à retirer")}</div></div><b>${esc(fmtCode(c.code) || "—")}</b></div>`).join("")}</section>`;
}
function paintColis(focusId){
  const d = colisOpen(), w = colisWay(), past = COLIS.filter(c => c.st === "retire" || c.st === "livre").sort((a, b) => (b.doneAt || 0) - (a.doneAt || 0)).slice(0, 6);
  let h = "";
  if (!d.length && !w.length) h += `<p style="font-size:17px;margin:10px 0 4px">aucun colis en attente.</p>`;
  if (d.length) h += `<div class="lab" style="margin-top:4px">à retirer · ${d.length}</div>` + d.map(c => { const ap = appFor(c);
    return `<div class="cc${colisHot(c) ? " hot" : ""}" data-c="${c.id}"><div class="ccN">${esc(colisName(c))}${c.art ? " · " + esc(c.art) : ""}</div>${c.code ? `<button class="ccC" data-ca="copy">${esc(fmtCode(c.code))}</button>` : `<div class="ccC none">pas de code dans le message${ap ? " · il est dans " + esc(ap.label) : ""}</div>`}<div class="small">${esc([c.place, c.until ? "jusqu'à " + dayLab(c.until) : "", "arrivé " + agoLab(c.firstAt), c.n > 1 ? "prévenu " + c.n + " fois" : ""].filter(Boolean).join(" · "))}</div><div class="foot"><div class="l"><button data-ca="done" style="color:var(--fg)">retiré ✓</button>${ap ? `<button data-ca="app">ouvrir ${esc(ap.label)}</button>` : ""}${c.place ? `<button data-ca="map">y aller</button>` : ""}<button data-ca="del">supprimer</button></div></div></div>`; }).join("");
  if (w.length) h += `<div class="lab">en route · ${w.length}</div>` + w.map(c => `<div class="cc dim" data-c="${c.id}"><div class="ccN">${esc(colisName(c))}${c.art ? " · " + esc(c.art) : ""}</div><div class="small">expédié ${esc(agoLab(c.firstAt))}${c.ref ? " · n° " + esc(c.ref) : ""} · <button data-ca="del" style="font-size:12.5px;color:var(--mut)">supprimer</button></div></div>`).join("");
  if (past.length) h += `<div class="lab">retirés · livrés</div>` + past.map(c => `<div class="cc dim" data-c="${c.id}"><div class="ccN">${esc(colisName(c))}${c.art ? " · " + esc(c.art) : ""}</div><div class="small">${c.st === "livre" ? "livré" : "retiré"} ${esc(agoLab(c.doneAt || c.lastAt))} · <button data-ca="undo" style="font-size:12.5px;color:var(--mut)">pas encore retiré</button></div></div>`).join("");
  h += `<p class="small" style="margin-top:20px">Nestor lit les SMS${NATIVE ? " et les notifications" : ""} des transporteurs${gMailOk() ? " et tes mails Gmail" : ""}. Un colis = une ligne : les relances la mettent juste à jour. Touche le code pour le copier. Dis « j'ai récupéré le colis » pour le cocher.</p>`;
  $("cBody").innerHTML = h;
  $("cGmail").style.display = gMailOk() ? "" : "none";
  if (focusId) { const el = document.querySelector(`#cBody [data-c="${focusId}"]`); if (el) setTimeout(() => el.scrollIntoView({ block: "center", behavior: "smooth" }), 350); }
}
function openColis(id){ COLIS = colisTidy(COLIS); saveColis(); hide(); paintColis(id); show("colis"); }
function colisDone(cs, on){
  cs.forEach(c => { c.st = on ? "retire" : "dispo"; c.doneAt = on ? Date.now() : null; });
  saveColis(); render(); schedulePushSync(); if ($("colis").classList.contains("show")) paintColis();
}
$("cBody").onclick = async e => {
  const b = e.target.closest("[data-ca]"); if (!b) return;
  const card = b.closest("[data-c]"), c = card && COLIS.find(x => x.id === card.dataset.c); if (!c) return;
  const a = b.dataset.ca;
  if (a === "copy") {
    let ok = false; try { await navigator.clipboard.writeText(c.code); ok = true; } catch (er) {}
    if (!ok) { const t = document.createElement("textarea"); t.value = c.code; document.body.appendChild(t); t.select(); try { ok = document.execCommand("copy"); } catch (er) {} t.remove(); }
    vib(12); toast(ok ? "code copié · " + fmtCode(c.code) : fmtCode(c.code));
  }
  else if (a === "done") { colisDone([c], true); vib([12, 50, 18]); toast(`${IC.colis} ${colisName(c)} retiré ✓`, "annuler", () => colisDone([c], false)); }
  else if (a === "undo") colisDone([c], false);
  else if (a === "del") { const i = COLIS.indexOf(c); COLIS.splice(i, 1); saveColis(); paintColis(); render(); schedulePushSync(); toast("colis supprimé", "annuler", () => { COLIS.splice(i, 0, c); saveColis(); paintColis(); render(); schedulePushSync(); }); }
  else if (a === "app") { const ap = appFor(c); if (ap && !(await tnOk("openApp", { pkg: ap.pkg }))) toast("impossible d'ouvrir " + ap.label); }
  else if (a === "map") { const url = "https://www.google.com/maps/search/?api=1&query=" + encodeURIComponent(c.place + (c.carrier ? " " + c.carrier : "")); if (NATIVE) tn("openUrl", { url }); else window.open(url, "_blank"); }
};
$("cClose").onclick = hide;
$("cAddGo").onclick = async () => {
  const t = $("cAdd").value.trim(); if (!t) return;
  const ok = (await colisIn(t, "", "collé", Date.now(), "collé")) === true;
  if (!ok || !colisToast()) {
    const code = (t.match(/\b[A-Z0-9]{4,10}\b/i) || [])[0];
    if (!ok && code && /\d/.test(code)) { colisMerge(COLIS, { st: "dispo", code: code.toUpperCase(), shop: "", carrier: "", place: "", until: "", ref: "", art: "" }, "collé", Date.now()); saveColis(); render(); schedulePushSync(); toast(IC.colis + " colis ajouté · code " + fmtCode(code.toUpperCase())); }
    else if (ok) toast("ce colis est déjà noté"); else toast("pas de colis ni de code reconnu");
  }
  $("cAdd").value = ""; paintColis();
};
$("cGmail").onclick = () => gmailColis(true);
/* à la voix : « j'ai récupéré le colis », « c'est quoi le code du colis » */
function colisIntent(text){
  const n = norm(text).replace(/[’]/g, "'"), d = colisOpen();
  if (n.split(/\s+/).length > 12) return false;
  if (/\b(?:recupere|retire|pris|recup)\b[^.]{0,25}\bcolis\b|\bcolis\b[^.]{0,20}\b(?:recupere|retire|recup)\b/.test(n) && !/\b(?:a|à)\s+(?:recuperer|retirer)\b/.test(n)) {
    if (!d.length) { idle(); toast("aucun colis en attente"); return true; }
    const named = d.filter(c => [c.shop, c.carrier, c.place].some(x => x && norm(x).split(" ")[0].length > 2 && n.includes(norm(x).split(" ")[0])));
    const all = /\b(?:les|mes|tous|deux|trois)\b[^.]{0,15}\bcolis\b/.test(n);
    const pick = all ? d : named.length ? named : d.length === 1 ? d : null;
    if (!pick) { idle(); openColis(); toast("lequel ? touche « retiré ✓ »"); if (shouldSpeak()) speak("Lequel ?"); return true; }
    colisDone(pick, true); flashOk(); idle(); vib([12, 50, 18]);
    toast(pick.length > 1 ? `${IC.colis} ${pick.length} colis retirés ✓` : `${IC.colis} ${colisName(pick[0])} retiré ✓`, "annuler", () => colisDone(pick, false));
    if (shouldSpeak()) speak(pick.length > 1 ? "C'est noté, colis retirés." : "C'est noté, colis retiré.");
    return true;
  }
  if (/\bcode\b[^.]{0,30}\bcolis\b|\bcolis\b[^.]{0,30}\bcode\b|\bquels?\s+colis\b|\bmes\s+colis\b|\bcolis\s+(?:a|à)\s+(?:retirer|recuperer)\b/.test(n)) {
    idle(); openColis();
    if (shouldSpeak()) speak(d.length ? d.map(c => colisName(c).replace(" · ", ", ") + (c.code ? ", code " + c.code.split("").join(" ") : "")).join(". ") : "Aucun colis en attente.");
    return true;
  }
  return false;
}
/* Gmail : seulement les mails de colis (lecture seule, jamais rien d'envoyé ni de supprimé) */
function gmText(p){
  if (!p) return "";
  const dec = d => { try { return new TextDecoder().decode(Uint8Array.from(atob(d.replace(/-/g, "+").replace(/_/g, "/")), ch => ch.charCodeAt(0))); } catch (e) { return ""; } };
  const parts = [], walk = x => { if (!x) return; if (x.parts) x.parts.forEach(walk); else if (x.body && x.body.data) parts.push({ t: x.mimeType || "", d: x.body.data }); };
  walk(p);
  const plain = parts.find(x => x.t === "text/plain"), html = parts.find(x => x.t === "text/html");
  if (plain) return dec(plain.d).replace(/\s+/g, " ").trim();
  if (html) { const doc = new DOMParser().parseFromString(dec(html.d), "text/html"); doc.querySelectorAll("style,script,head").forEach(x => x.remove()); return ((doc.body && doc.body.textContent) || "").replace(/\s+/g, " ").trim(); }
  return "";
}
const GM_Q = 'subject:colis OR subject:retrait OR subject:"point relais" OR subject:locker OR subject:livraison OR subject:livré OR subject:expédié OR from:vinted OR from:mondialrelay OR from:inpost OR from:relaiscolis OR from:chronopost OR from:colissimo OR from:laposte OR from:dpd OR from:gls OR from:ups OR from:amazon';
async function gmailBookings(t, cache){
  const w = bookWords(); if (!w.length) return;
  try {
    const H = { Authorization: "Bearer " + t }, seen = LS.get("tempo_bkseen", []);
    const q = `newer_than:21d -in:spam -in:trash (${w.map(x => `"${x}"`).join(" OR ")})`;
    const r = await fetch("https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=20&q=" + encodeURIComponent(q), { headers: H }); if (!r.ok) return;
    const ids = ((await r.json()).messages || []).map(m => m.id).filter(id => !seen.includes("g:" + id)).reverse();
    for (const id of ids.slice(-10)) {
      let m = cache && cache.get(id);
      if (!m) { const mr = await fetch(`https://gmail.googleapis.com/gmail/v1/users/me/messages/${id}?format=full`, { headers: H }); if (!mr.ok) continue; m = await mr.json(); }
      const hd = k => (((m.payload && m.payload.headers) || []).find(h => h.name.toLowerCase() === k) || {}).value || "";
      const body = gmText(m.payload) || m.snippet || "";
      seen.push("g:" + id);
      if (!isBooking(hd("subject"), hd("from"), body)) continue;
      let evs = [];
      const parts = [], walk = x => { if (!x) return; if (x.parts) x.parts.forEach(walk); if ((/\.ics$/i.test(x.filename || "") || /text\/calendar/i.test(x.mimeType || "")) && x.body) parts.push(x.body); };
      walk(m.payload);
      for (const b of parts) {
        let d = b.data;
        if (!d && b.attachmentId) { const ar = await fetch(`https://gmail.googleapis.com/gmail/v1/users/me/messages/${id}/attachments/${b.attachmentId}`, { headers: H }); if (ar.ok) d = (await ar.json()).data; }
        if (d) evs = evs.concat(parseICS(b64txt(d)));
      }
      if (!evs.length) evs = (await bookingAI(hd("subject"), body)) || [];
      if (evs.length) bookingIn(evs, hd("subject"));
    }
    LS.set("tempo_bkseen", seen.slice(-300));
    bookingToast();
  } catch (e) {}
}
let gmBusy = false;
async function gmailColis(manual){
  if (!manual && l1Susp()) return;
  if (!gMailOk()) { if (manual) toast(gOn() ? "autorise Gmail : ··· > réglages > Colis" : "connecte Google : ··· > réglages"); return; }
  if (gmBusy || (!manual && Date.now() - LS.get("tempo_gmlast", 0) < 20 * 60000)) return;
  gmBusy = true; LS.set("tempo_gmlast", Date.now());
  try {
    const t = await gToken(); if (!t) return;
    const H = { Authorization: "Bearer " + t }, old = LS.get("tempo_gmseen", null), seen = new Set(old || []), gmCache = new Map();
    const q = `newer_than:${old ? 3 : 5}d -in:spam -in:trash -category:promotions (${GM_Q})`;
    const r = await fetch("https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=25&q=" + encodeURIComponent(q), { headers: H });
    if (r.status === 401 || r.status === 403) {
      let why = ""; try { why = ((await r.json()).error || {}).message || ""; } catch (er) {}
      const api = /has not been used|is disabled|not enabled|SERVICE_DISABLED/i.test(why);
      G.lastErr = "Gmail " + r.status + (api ? " (API Gmail pas activée)" : ""); saveG();
      if (manual) toast(api ? "active « Gmail API » dans la console Google (voir le mémo)" : "Gmail refusé : reconnecte Google en cochant Gmail", "", null, 9000);
      return;
    }
    if (!r.ok) return;
    const ids = ((await r.json()).messages || []).map(m => m.id).filter(id => !seen.has(id)).reverse();
    let n = 0;
    for (const id of ids.slice(-15)) {
      const mr = await fetch(`https://gmail.googleapis.com/gmail/v1/users/me/messages/${id}?format=full`, { headers: H }); if (!mr.ok) continue;
      const m = await mr.json(); seen.add(id); gmCache.set(id, m);
      const hd = k => (((m.payload && m.payload.headers) || []).find(h => h.name.toLowerCase() === k) || {}).value || "";
      const who = hd("from").replace(/<[^>]*>/, "").replace(/"/g, "").trim();
      const gbody = gmText(m.payload) || m.snippet || "";
      if (isBooking(hd("subject"), hd("from"), gbody)) continue;
      if (await colisIn((hd("subject") + " — " + gbody).slice(0, 3000), who, "Gmail", +m.internalDate || Date.now(), "mail")) n++;
    }
    LS.set("tempo_gmseen", [...seen].slice(-300));
    await gmailBookings(t, gmCache);
    if (!colisToast() && manual) toast(n ? "colis à jour ✓" : "rien de nouveau côté colis");
    if ($("colis").classList.contains("show")) paintColis();
  } catch (e) { if (manual) toast("Gmail injoignable"); }
  finally { gmBusy = false; }
}

/* ===== FICHE AVANT D'Y ALLER : tout ce qui touche ce chantier / ce contact ===== */
function related(it, items){
  const c = contactOf(it), first = c ? norm(c.name).split(" ")[0] : "";
  const chK = it.ch ? (chantiers().find(x => x.name === it.ch) || { keys: [] }).keys : [];
  const hay = i => norm([i.title, i.note, i.ch, i.mail && i.mail.to, i.mail && i.mail.subject].filter(Boolean).join(" "));
  return items.filter(i => i.id !== it.id && ((it.ch && (i.ch === it.ch || chK.some(k => k.length > 2 && hay(i).includes(k)))) || (first.length > 2 && hay(i).includes(first))));
}
let FICHE = null;
async function openFiche(it){
  const rel = related(it, S.items), c = contactOf(it);
  const open = rel.filter(i => !i.done && !isMemo(i) && !isList(i)).sort((a, b) => ((a.due || "9") + (a.time || "")).localeCompare((b.due || "9") + (b.time || ""))).slice(0, 8);
  const done = rel.filter(i => i.done && !isMemo(i)).sort((a, b) => (b.doneAt || 0) - (a.doneAt || 0)).slice(0, 6);
  const infos = rel.filter(i => isMemo(i) && i.rb !== "depense").sort((a, b) => b.created - a.created).slice(0, 6);
  FICHE = { it, c, sum: "" };
  const when = it.due ? (d => WD[d.getDay()] + " " + d.getDate() + " " + MO[d.getMonth()])(new Date(it.due + "T12:00")) + (it.time ? " · " + it.time.replace(":", "h") : "") : "";
  const row = (d, t, s) => `<div class="rpR"><span class="rpD">${d}</span><div><div>${esc(t)}</div>${s ? `<div class="rpS">${esc(s)}</div>` : ""}</div></div>`;
  const sec = (t, h) => h ? `<h3 class="rpH">${t}</h3>${h}` : "";
  const paint = () => {
    $("ficheBody").innerHTML = `
      <div class="rpTop">Nestor · avant d'y aller</div>
      <h1 class="rpT">${esc(it.title)}</h1>
      <div class="rpP">${[when, it.ch, c && c.name].filter(Boolean).map(esc).join(" · ")}</div>
      ${it.note ? `<p class="rpSum" style="font-size:15px">${esc(it.note)}</p>` : ""}
      ${FICHE.sum ? `<p class="rpSum">${esc(FICHE.sum)}</p>` : (CFG.key && rel.length ? `<p class="rpSum" style="color:var(--mut)">je regarde ce qu'il faut avoir en tête…</p>` : "")}
      ${sec("Encore ouvert sur ce sujet", open.map(i => row(i.due ? fdt(Date.parse(i.due + "T12:00")) : "—", i.title, i.note || "")).join(""))}
      ${sec("Ce qui a déjà été fait", done.map(i => row(fdt(i.doneAt || i.created), i.title, i.note || "")).join(""))}
      ${sec("Infos notées", infos.map(i => row(fdt(i.created), i.title, i.note || "")).join(""))}
      ${!rel.length ? `<p class="empty" style="margin-top:30px">rien d'autre dans Nestor sur ce sujet pour l'instant.</p>` : ""}
      <div class="rpBtns">${c && c.phone ? `<button id="fiCall" class="ok">appeler ${esc(c.name.split(" ")[0])}</button>` : ""}${it.place ? `<button id="fiWaze" class="ok">y aller (Waze)</button>` : ""}<button id="fiEdit">ouvrir la tâche</button><button id="fiClose">fermer</button></div>`;
  };
  paint(); show("fiche");
  if (CFG.key && rel.length) {
    try {
      FICHE.sum = await claudeText(`Prépare ${myName()} avant ce rendez-vous ou cette tâche, en 2 phrases courtes (35 mots max) : ce qu'il doit avoir en tête et la question ou la chose à ne pas oublier. Uniquement à partir des éléments fournis, n'invente rien. Tutoiement, à la manière de Jarvis, le majordome de Tony Stark (jamais « monsieur » ni de vouvoiement, pas d'exclamation), direct, sans emoji, texte brut.`,
        `À VENIR : ${it.title}${it.ch ? " (" + it.ch + ")" : ""}${it.note ? " — " + it.note : ""}\nENCORE OUVERT :\n${open.map(i => "- " + i.title + (i.note ? " (" + i.note + ")" : "")).join("\n") || "rien"}\nDÉJÀ FAIT :\n${done.map(i => "- " + fdt(i.doneAt || i.created) + " " + i.title + (i.note ? " (" + i.note + ")" : "")).join("\n") || "rien"}\nINFOS :\n${infos.map(i => "- " + i.title).join("\n") || "rien"}`, 160);
    } catch (e) { FICHE.sum = ""; }
    if (FICHE && FICHE.it === it && $("fiche").classList.contains("show")) paint();
  }
}
$("fiche").addEventListener("click", e => {
  if (!FICHE) return;
  if (e.target.closest("#fiClose")) { hide(); return; }
  if (e.target.closest("#fiEdit")) { const it = FICHE.it; hide(); setTimeout(() => openEdit(it), 120); return; }
  if (e.target.closest("#fiCall") && FICHE.c) { const it = FICHE.it; S.pendingAck = { id: it.id, at: Date.now(), who: FICHE.c.name }; save(); hide(); location.href = "tel:" + FICHE.c.phone.replace(/[^\d+]/g, ""); }
});
$("eFiche").onclick = () => { if (!cur) return; const it = cur; hide(); setTimeout(() => openFiche(it), 120); };

/* reporter */
let pp = null;
function postponeChoices(){
  const h = new Date().getHours(), c = [];
  c.push(["dans 1 h", i => { const d = new Date(Date.now() + 3600000); i.due = ymd(d); i.time = pad(d.getHours()) + ":" + pad(d.getMinutes() < 30 ? 0 : 30); }]);
  if (h < 13) c.push(["cet après-midi", i => { i.due = today(); i.time = "14:00"; }]);
  if (h < 17) c.push(["ce soir", i => { i.due = today(); i.time = "17:30"; }]);
  c.push(["demain matin", i => { i.due = ymd(addDays(1)); i.time = "09:00"; }]);
  c.push(["demain après-midi", i => { i.due = ymd(addDays(1)); i.time = "14:00"; }]);
  const nd = new Date().getDay(), toMon = ((8 - nd) % 7) || 7;
  c.push(["lundi prochain", i => { i.due = ymd(addDays(toMon)); i.time = "09:00"; if (i.u === 3) i.u = 2; }]);
  c.push(["dans 2 semaines", i => { i.due = ymd(addDays(14)); i.time = null; if (i.u === 3) i.u = 2; }]);
  c.push(["plus tard, sans date", i => { i.due = null; i.time = null; i.u = 1; }]);
  return c;
}
function openPostpone(it){
  pp = it; const ch = postponeChoices(), n0 = it.ppN || 0; ppPqPeint();
  $("ppTitle").innerHTML = esc(it.title) + (n0 >= 2 ? `<span style="display:block;font-size:14px;color:var(--mut);margin-top:8px">déjà reportée ${n0} fois. et si on la démarrait juste 2 minutes ?</span>` : "");
  $("ppList").innerHTML = (n0 >= 2 ? `<button data-n="go2" style="color:rgb(var(--glow))">2 minutes, maintenant</button><button data-n="cut" style="color:rgb(var(--glow))">la découper : juste le 1er pas</button>` : "")
    + ch.map(([l], n) => `<button data-n="${n}">${l}</button>`).join("") + `<button data-n="date">choisir une date…</button>`;
  $("ppList").onclick = e => {
    const b = e.target.closest("button"); if (!b || !pp) return;
    const it2 = pp; hide();
    if (b.dataset.n === "go2") { setTimeout(() => startFocus(it2.id, SPACE, 2), 150); return; }
    if (b.dataset.n === "cut") { cutTask(it2); return; }
    if (b.dataset.n === "date") { openEdit(it2); setTimeout(() => { try { $("eDate").showPicker(); } catch (er) { $("eDate").focus(); } }, 350); return; }
    const before = { due: it2.due, time: it2.time, u: it2.u, ppN: it2.ppN };
    jrnDe("toucher", PP_RAISON); ch[+b.dataset.n][1](it2); it2.notified = false; it2.ppN = (it2.ppN || 0) + 1; save(); render(); calSync(it2);
    toast("reporté · " + ch[+b.dataset.n][0] + (PP_RAISON ? " · " + PP_RAISON : "") + jvSuite("report", it2), "annuler", () => { jrnDe("annulation"); Object.assign(it2, before); save(); render(); calSync(it2); });
  };
  show("pp");
}
/* tâche qui traîne : on n'en garde que le tout premier pas, pour maintenant */
async function cutTask(it){
  toast("je cherche le 1er pas…", "", null, 2500);
  let step = "";
  if (CFG.key) { try { step = await claudeText(`${myName()} repousse cette tâche depuis plusieurs jours. Donne LE tout premier pas, concret, faisable en 5 minutes maximum, formulé comme une tâche courte qui commence par un verbe à l'infinitif (8 mots max). Texte brut, sans guillemets ni point final.`, `Tâche : ${it.title}${it.ch ? " (" + it.ch + ")" : ""}${it.note ? " — " + it.note : ""}`, 60); } catch (e) {} }
  if (!step) step = { appel: "Trouver le numéro et noter les 2 questions", mail: "Écrire juste l'objet et la première phrase", message: "Écrire le premier mot du message", materiel: "Lister les 3 références nécessaires", facture: "Ouvrir l'appli de la banque", rdv: "Chercher le numéro pour prendre rendez-vous" }[it.cat] || "Ouvrir le dossier et noter la toute première action";
  step = step.replace(/^["«\s-]+|["»\s.]+$/g, "");
  const nx = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "découpe", raw: "", title: step.charAt(0).toUpperCase() + step.slice(1), cat: it.cat === "appel" ? "appel" : SPACE === "perso" ? "tache" : (it.ch ? "chantier" : "remarque"), ch: it.ch || "", u: 3, due: today(), time: null, note: "1er pas de : " + it.title, orig: null, parent: it.id };
  const before = { due: it.due, time: it.time };
  it.due = ymd(SPACE === "pro" ? nextWorkDay() : addDays(1)); it.time = null; it.notified = false;
  S.items.unshift(nx); save(); render([nx.id]); calSync(it); vib(15);
  toast("1er pas ajouté pour maintenant", "annuler", () => { S.items = S.items.filter(i => i.id !== nx.id); Object.assign(it, before); save(); render(); calSync(it); }, 6000);
}

/* historique & chantiers */
let hMode = "done", hCh = "";
function openHist(){ hMode = "done"; hCh = ""; paintHist(); show("hist"); }
function paintHist(){
  const pool = S.items.filter(i => !isMemo(i) && (hMode === "done" ? i.done : !i.done));
  const names = [...new Set(pool.map(i => i.ch).filter(Boolean))].sort();
  $("hTabs").innerHTML = `<button data-m="done" class="${hMode === "done" ? "on" : ""}">fait</button><button data-m="open" class="${hMode === "open" ? "on" : ""}">à faire</button>`;
  $("hChips").innerHTML = `<button data-c="" class="${!hCh ? "on" : ""}">tout · ${pool.length}</button>` + names.map(n => `<button data-c="${esc(n)}" class="${hCh === n ? "on" : ""}">${esc(n)} · ${pool.filter(i => i.ch === n).length}</button>`).join("") + (pool.some(i => !i.ch) ? `<button data-c="__none" class="${hCh === "__none" ? "on" : ""}">sans chantier</button>` : "");
  let arr = pool.filter(i => !hCh || (hCh === "__none" ? !i.ch : i.ch === hCh));
  let h = "";
  if (hMode === "done") {
    arr.sort((a, b) => (b.doneAt || 0) - (a.doneAt || 0));
    const g = {};
    arr.forEach(i => { const k = i.doneAt ? ymd(new Date(i.doneAt)) : "?"; (g[k] = g[k] || []).push(i); });
    for (const k of Object.keys(g)) {
      const lab = k === today() ? "aujourd'hui" : k === ymd(addDays(-1)) ? "hier" : k === "?" ? "—" : (d => WD[d.getDay()] + " " + d.getDate() + " " + MO[d.getMonth()])(new Date(k + "T12:00"));
      h += `<section class="grp"><h3>${lab} · ${g[k].length}</h3>${g[k].map(i => itHTML(i, false, true)).join("")}</section>`;
    }
  } else {
    arr.sort((a, b) => ((a.due || "9") + (a.time || "")).localeCompare((b.due || "9") + (b.time || "")) || sortIn(a, b));
    h = arr.map(i => itHTML(i, false, true)).join("");
  }
  $("hList").innerHTML = h || `<p class="empty" style="margin-top:30px">rien ici.</p>`;
}
$("hTabs").onclick = e => { const b = e.target.closest("button"); if (b) { hMode = b.dataset.m; hCh = ""; paintHist(); } };
$("hChips").onclick = e => { const b = e.target.closest("button"); if (b) { hCh = b.dataset.c; paintHist(); } };
$("hClose").onclick = hide;
function markDone(it){
  it.done = true; it.doneAt = Date.now();
  if (it.rec === "mois" && !it.recDay && it.due) it.recDay = +it.due.slice(8, 10);   // le 31 reste le 31 (ou le dernier jour du mois)
  if (it.rec && !it.nextId) {
    const nd = nextDue(it);
    if (nd) {
      const nx = JSON.parse(JSON.stringify(it));
      Object.assign(nx, { id: uid(), created: Date.now(), done: false, doneAt: null, due: nd, notified: false, evId: null, nextId: null, gId: null, msId: null, inCal: false });   // l'occurrence suivante a son propre événement
      if (nx.mail) delete nx.mail.sent;
      it.nextId = nx.id; S.items.unshift(nx); calSync(nx);
    }
  }
  if (!S.doneDays.includes(today())) S.doneDays.push(today()); S.doneDays = S.doneDays.slice(-400);
  if (S.pendingAck && S.pendingAck.id === it.id) S.pendingAck = null;
  save(); calSync(it);
}
function unDone(it){
  it.done = false; it.doneAt = null;
  if (it.nextId) { const nx = S.items.find(i => i.id === it.nextId); if (nx && !nx.done) { S.items.splice(S.items.indexOf(nx), 1); calDel(nx); } it.nextId = null; }
  save(); calSync(it);
}
function done(it, row){
  if (isMemo(it)) {
    it.done = !it.done; it.doneAt = it.done ? Date.now() : null; save(); vib(12); paintMemos(); render();
    toast(it.done ? "remboursé" : "remis en attente", "annuler", () => { it.done = !it.done; it.doneAt = it.done ? Date.now() : null; save(); paintMemos(); render(); });
    return;
  }
  const inHist = !!row.closest("#hist");
  if (!it.done) {
    markDone(it); vib([12, 50, 18]); flashOk();
    row.classList.add("done");
    setTimeout(() => { row.classList.add("bye"); setTimeout(() => { render(); if (inHist) paintHist(); }, 480); }, 420);
    const left = S.items.filter(i => !i.done && bucket(i) === "now").length;
    toast((it.u === 3 && !left ? "plus rien d'urgent" : "réglé") + jvSuite("fait", it), "annuler", () => { unDone(it); render(); if (inHist) paintHist(); });
  } else { unDone(it); render(); if (inHist) paintHist(); toast("remis à faire"); }
}


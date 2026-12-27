/* ======================================================================
   lot doublons · un colis = une fiche ; une chose = une entrée (fusion sûre, question si probable, ménage de l'existant)
   Tout est posé par-dessus les fonctions existantes (surcharge) : rien d'autre à modifier.
   ====================================================================== */
const DBL_NON = "copilote_dbl_non";

/* ---------- petite feuille de choix, commune ---------- */
function dblFeuille(titre, html, onClick){
  let f = document.getElementById("dblFeuille");
  if (!f) {
    f = document.createElement("div"); f.id = "dblFeuille";
    f.style.cssText = "position:fixed;left:0;right:0;bottom:0;max-height:75vh;overflow:auto;z-index:90;background:var(--sheet,#fff);color:inherit;border-radius:22px 22px 0 0;padding:20px 18px 28px;box-shadow:0 -8px 40px rgba(0,0,0,.35);display:none";
    document.body.appendChild(f);
  }
  f.innerHTML = `<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px"><b>${esc(titre)}</b><button data-dbl="x" style="font-size:20px;background:none;border:0;color:inherit">✕</button></div>${html}`;
  f.style.display = "block";
  f.onclick = e => { const b = e.target.closest("[data-dbl]"); if (!b) return; if (b.dataset.dbl === "x") { f.style.display = "none"; return; } onClick && onClick(b, f); };
  return f;
}
const dblFerme = () => { const f = document.getElementById("dblFeuille"); if (f) f.style.display = "none"; };
const dblBtn = (k, txt, id) => `<button data-dbl="${k}" data-i="${esc(id)}" style="margin:4px 6px 0 0;padding:8px 12px;border-radius:12px;border:1px solid rgba(128,128,128,.4);background:none;color:inherit">${txt}</button>`;

/* ======================= A. COLIS ======================= */
const dblColOuvert = c => c.st === "dispo" || c.st === "route";
/* « a changé », « expédié »… n'est pas un lieu */
const dblLieuVrai = pl => { const t = String(pl || "").trim(); return t.length >= 5 && !/chang[ée]|mis\s+(?:à|a)\s+jour|statut|exp[ée]di|en\s+route|en\s+cours|livr[ée]/i.test(t); };
{ const f = colisPlace; colisPlace = function(){ const r = f.apply(this, arguments); return dblLieuVrai(r) ? r : ""; }; }
const dblColNu = p => !p.code && !p.ref && !dblLieuVrai(p.place) && !p.art;   // un simple statut : ni code, ni numéro, ni lieu, ni article
const dblArtOk = (a, b) => !(a.art && b.art && norm(a.art) !== norm(b.art));
/* « 24/7 ELEPHANT BLEU VILLENEUVE CENTRE » et « LOCKER 24/7 ELEPHANT BLEU VILLENEUVE, AVENUE DU BON CURE… » : trois mots utiles en commun suffisent */
{ const f = colisPlaceSame; colisPlaceSame = function(a, b){
    if (!dblLieuVrai(a) || !dblLieuVrai(b)) return false;
    if (f(a, b)) return true;
    const A = colisPlaceTok(a), B = colisPlaceTok(b); let n = 0; A.forEach(w => { if (B.has(w)) n++; });
    return n >= 3 && n / Math.min(A.size, B.size) >= .75;
  }; }
/* verse b dans a (a reste la fiche), sans retirer b de la liste */
function dblColFond(a, b){
  for (const k of ["code", "ref", "place", "art", "shop", "carrier", "until"]) if (b[k] && !a[k]) a[k] = b[k];
  if ((C_RANK[b.st] || 0) > (C_RANK[a.st] || 0)) a.st = b.st;
  a.n = (a.n || 1) + (b.n || 1); a.firstAt = Math.min(a.firstAt, b.firstAt); a.lastAt = Math.max(a.lastAt || 0, b.lastAt || 0);
  if (b.urgent) a.urgent = true;
  a.src = [...new Set([...(a.src || []), ...(b.src || [])])];
}
function dblColAbsorbe(ex, p, src, at){
  const up = C_RANK[p.st] > C_RANK[ex.st], gotCode = !!(p.code && !ex.code);
  if (up) { ex.st = p.st; if (!C_OPEN(ex)) ex.doneAt = at; }
  for (const k of ["code", "ref", "place", "art", "shop", "carrier"]) if (p[k] && !ex[k]) ex[k] = p[k];
  if (p.until && (!ex.until || p.st === "dispo")) ex.until = p.until;
  if (p.urgent) ex.urgent = true;
  ex.n = (ex.n || 1) + 1; ex.lastAt = at; if (src && !(ex.src || []).includes(src)) ex.src = (ex.src || []).concat(src);
  return { c: ex, what: up ? (ex.st === "dispo" ? "arrive" : ex.st) : gotCode ? "code" : "repeat" };
}
/* deux fiches ouvertes qui parlent du même colis */
function dblColMeme(a, b){
  if (a.code && a.code === b.code) return true;
  if (a.ref && a.ref === b.ref) return true;
  if (a.code && b.code && a.code !== b.code) return false;
  if (a.ref && b.ref && a.ref !== b.ref) return false;
  if (!dblArtOk(a, b)) return false;
  if (dblLieuVrai(a.place) && dblLieuVrai(b.place)) { if (colisPlaceSame(a.place, b.place)) return true; return false; }
  return !!(a.shop && a.shop === b.shop && a.carrier && a.carrier === b.carrier && Math.abs(a.firstAt - b.firstAt) < 10 * 864e5);
}
{ const f = colisMerge; colisMerge = function(list, p, src, at){
    at = at || Date.now();
    const open = list.filter(C_OPEN).sort((a, b) => b.lastAt - a.lastAt);
    /* b. un simple statut ne crée jamais de fiche : il met à jour le colis de la même boutique, sinon du même transporteur */
    if ((p.st === "route" || p.st === "dispo") && dblColNu(p) && !p.code) {
      const ex = (p.shop && open.find(c => c.shop === p.shop)) || (p.carrier && open.find(c => c.carrier === p.carrier)) || null;
      if (ex) { const r = dblColAbsorbe(ex, p, src, at); ex.n = Math.max(1, (ex.n || 2) - 1); return r; }
      if (p.st === "route") return { c: null, what: "none" };
    }
    if ((p.st === "dispo" || p.st === "route") && !(p.code && list.some(c => c.code === p.code)) && !(p.ref && list.some(c => c.ref === p.ref))) {
      const old = open.slice().sort((a, b) => a.firstAt - b.firstAt);
      /* a. sans code mais au même lieu qu'un colis ouvert : c'est lui, même s'il a déjà son code */
      let ex = p.st === "dispo" && !p.code && p.place ? old.find(c => c.place && colisPlaceSame(c.place, p.place) && dblArtOk(c, p) && (!c.shop || !p.shop || c.shop === p.shop)) : null;
      /* c. même boutique + même transporteur, moins de 10 jours, rien de contradictoire */
      if (!ex && p.shop && p.carrier) ex = old.find(c => c.shop === p.shop && c.carrier === p.carrier && at - c.firstAt < 10 * 864e5 && dblColMeme(c, Object.assign({ firstAt: at }, p)));
      if (ex) return dblColAbsorbe(ex, p, src, at);
    }
    return f.apply(this, arguments);
  }; }
/* e. les fiches déjà là : mêmes règles, automatiquement */
{ const f = colisDedupe; colisDedupe = function(list){
    for (const c of list) if (c.place && !dblLieuVrai(c.place)) c.place = "";
    const out = f(list);
    const ouverts = () => out.filter(dblColOuvert).sort((a, b) => a.firstAt - b.firstAt);
    const fond = (a, b) => { dblColFond(a, b); out.splice(out.indexOf(b), 1); };
    for (let go = true; go;) {
      go = false;
      const O = ouverts().filter(c => !dblColNu(c));
      for (let i = 0; i < O.length && !go; i++) for (let j = i + 1; j < O.length && !go; j++) if (dblColMeme(O[i], O[j])) { fond(O[i], O[j]); go = true; }
    }
    for (const b of ouverts().filter(dblColNu)) {   // un statut sans rien d'autre rejoint la fiche la plus récente de la même boutique, sinon du même transporteur
      const O = out.filter(c => c !== b && dblColOuvert(c) && !dblColNu(c)).sort((x, y) => y.lastAt - x.lastAt);
      const t = (b.shop && O.find(c => c.shop === b.shop)) || (b.carrier && O.find(c => c.carrier === b.carrier)) || null;
      if (t) fond(t, b);
    }
    return out;
  }; }
{ const f = colisIn; colisIn = async function(text, who, app, at, src){
    const p = parseColis(text || "", who || "", app || "", at);
    if ((p ? !p.st : PARCEL_APP_RX.test([app, who].join(" "))) && /(?:statut|[ée]tat)[^.]{0,40}chang|\ba\s+chang[ée]\b|mis\s+(?:à|a)\s+jour/i.test(text || "")) {   // « le statut de ta commande a changé » : jamais une fiche, ni une tâche
      const all = [app, who, text].filter(Boolean).join(" ");
      const shop = (C_SHOPS.find(([, r]) => r.test(all)) || [""])[0], carrier = (C_CARRIERS.find(([, r]) => r.test(all)) || [""])[0];
      colisMerge(COLIS, { st: "route", shop, carrier, code: "", ref: "", place: "", until: "", art: "", urgent: false }, src, at || Date.now());
      saveColis(); return true;
    }
    return f.apply(this, arguments);
  }; }
/* d. fusion à la main */
function colisFusion(ida, idb){
  const a = COLIS.find(c => c.id === ida), b = COLIS.find(c => c.id === idb); if (!a || !b || a === b) return null;
  const [k, o] = a.firstAt <= b.firstAt ? [a, b] : [b, a];
  dblColFond(k, o); COLIS.splice(COLIS.indexOf(o), 1);
  saveColis(); try { render(); schedulePushSync(); if ($("colis").classList.contains("show")) paintColis(); } catch (e) {}
  return k;
}
function colisFusionChoix(c){
  const autres = COLIS.filter(x => x !== c && dblColOuvert(x));
  if (!autres.length) { toast("pas d'autre colis ouvert"); return; }
  dblFeuille("Fusionner « " + colisName(c) + " » avec…", autres.map(x => `<div style="padding:8px 0;border-top:1px solid rgba(128,128,128,.25)"><div>${esc(colisName(x))}${x.art ? " · " + esc(x.art) : ""}</div><div class="small">${esc([x.place, x.code ? "code " + fmtCode(x.code) : "", agoLab(x.firstAt)].filter(Boolean).join(" · "))}</div>${dblBtn("col", "c'est le même colis", x.id)}</div>`).join(""),
    b => { const k = colisFusion(c.id, b.dataset.i); dblFerme(); if (k) toast(`${IC.colis} fusionné · ${colisName(k)}`); });
}
/* appui long sur une fiche colis */
{ const cb = $("cBody"); let t = 0, lp = 0;
  const fin = () => { clearTimeout(t); };
  cb.addEventListener("pointerdown", e => { const el = e.target.closest("[data-c]"); if (!el || e.target.closest("[data-ca]")) return; fin(); t = setTimeout(() => { lp = Date.now(); const c = COLIS.find(x => x.id === el.dataset.c); if (c) { vib(15); colisFusionChoix(c); } }, 650); });
  ["pointerup", "pointerleave", "pointercancel", "pointermove"].forEach(ev => cb.addEventListener(ev, fin));
  cb.addEventListener("click", e => { if (Date.now() - lp < 500) { e.stopPropagation(); e.preventDefault(); } }, true);
  cb.addEventListener("contextmenu", e => e.preventDefault()); }
/* ce qui était déjà là au chargement */
try { COLIS = colisTidy(COLIS); saveColis(); } catch (e) {}

/* ======================= B. TÂCHES / RENDEZ-VOUS ======================= */
const DBL_STOP = new Set("pour avec dans chez sur les des une aux est que qui pas par mais faire fait voir aller prevoir rappel rappeler tache rdv rendez vous mon mes son ses ton tes lundi mardi mercredi jeudi vendredi samedi dimanche matin midi soir apres demain aujourd repondre reponse envoyer message sms texto appeler appel mail notre votre leur cette ces plus tout tous avoir etre sera prendre mettre".split(" "));
const DBL_SYN = { resto: "restaurant", restau: "restaurant", anniv: "anniversaire", aprem: "", dej: "dejeuner", cine: "cinema", docteur: "medecin", dr: "medecin", tel: "telephone" };
const dblMots = t => new Set(norm(t || "").replace(/[^a-z0-9 ]+/g, " ").split(/\s+/).map(w => Object.prototype.hasOwnProperty.call(DBL_SYN, w) ? DBL_SYN[w] : w).filter(w => w.length > 2 && !DBL_STOP.has(w)));
const dblPropres = t => new Set(String(t || "").split(/\s+/).slice(1).map(w => w.replace(/^[^A-Za-zÀ-ÿ]+|[^A-Za-zÀ-ÿ0-9]+$/g, "")).filter(w => /^[A-ZÀ-Ý]/.test(w) && w.length > 2).map(w => norm(w)));
const dblMin = h => { const m = /^(\d{1,2}):(\d{2})/.exec(h || ""); return m ? +m[1] * 60 + +m[2] : null; };
const dblFil = it => { const m = /De\s*:\s*([^(—\n]+?)\s*(?:\(|—|\n|$)/.exec(it.raw || ""); return m ? norm(m[1]).trim() : ""; };
const dblExclu = i => !i || i.done || /^répondre à\s*[«"“]/i.test(i.title || "") || isMemo(i) || i.cat === "courses" || i.rec || /^(?:Départ à|Pars pour)(?=\s)/.test(i.title || "") || !i.title;
/* 0 = rien, 1 = probable, 2 = sûr */
function dblCmp(a, b){
  if (!a || !b || a.id === b.id || dblExclu(a) || dblExclu(b)) return 0;
  const dd = a.due && b.due ? Math.abs(Math.round((new Date(a.due + "T12:00") - new Date(b.due + "T12:00")) / 864e5)) : null;
  const ta = dblMin(a.time), tb = dblMin(b.time), tOk = ta == null || tb == null || Math.abs(ta - tb) < 120;
  const A = dblMots(a.title + " " + (a.place || "")), B = dblMots(b.title + " " + (b.place || ""));
  let n = 0, long = 0; A.forEach(w => { if (B.has(w)) { n++; if (w.length > 3) long++; } });
  const PA = dblPropres(a.title), PB = dblPropres(b.title); let propre = false; PA.forEach(w => { if (PB.has(w) || B.has(w)) propre = true; }); PB.forEach(w => { if (A.has(w)) propre = true; });
  const m = Math.min(A.size, B.size) || 1, fort = n >= 2 && (n / m >= .5 || (propre && n / m >= .34));
  if (!tOk) return 0;
  if (dd === 0 && fort) return 2;
  const fa = dblFil(a), fb = dblFil(b);
  if (fa && fa === fb && Math.abs((a.created || 0) - (b.created || 0)) < 48 * 36e5 && n >= 1 && (dd === null || dd <= 1)) return 2;
  if ((dd === 0 && long >= 1) || ((dd === null || dd === 1) && fort)) return 1;
  return 0;
}
function dblAbsorbe(keep, o){
  if (!keep.due && o.due) keep.due = o.due;
  if (!keep.time && o.time && (!o.due || !keep.due || o.due === keep.due)) keep.time = o.time;
  for (const k of ["place", "ch", "pour"]) if (!keep[k] && o[k]) keep[k] = o[k];
  if (!keep.mail && o.mail) keep.mail = o.mail;
  const notes = [keep.note, o.note].map(z => String(z || "").trim()).filter(Boolean);
  const Mk = dblMots(keep.title + " " + notes.join(" "));
  if (o.title && norm(o.title) !== norm(keep.title) && [...dblMots(o.title)].some(w => !Mk.has(w))) notes.push(o.title);
  keep.note = [...new Set(notes)].join(" · ").slice(0, 600);
  if (+o.u > +(keep.u || 0)) keep.u = o.u;
  keep.liens = (keep.liens || []).concat({ src: o.src || "", raw: String(o.raw || "").slice(0, 300), at: o.created || Date.now() }).slice(-6);   // les liens de source de l'absorbée
  if (o.raw && !keep.raw) keep.raw = o.raw;
  keep.notified = false;
}
/* fusionne deux entrées d'un espace dans la plus ancienne ; l'autre disparaît (agenda compris, et de l'autre appareil par la synchro) */
function dblFusionne(sp, ida, idb){
  const st = spaceState(sp), a = st.items.find(i => i.id === ida), b = st.items.find(i => i.id === idb);
  if (!a || !b || a === b) return null;
  const [k, o] = (a.created || 0) <= (b.created || 0) ? [a, b] : [b, a];
  const sk = JSON.parse(JSON.stringify(k)), so = JSON.parse(JSON.stringify(o)), idx = st.items.indexOf(o);
  dblAbsorbe(k, o); st.items = st.items.filter(i => i.id !== o.id);
  putSpace(sp, st);
  try { calDel(o); } catch (e) {}
  try { calSync(k); } catch (e) {}
  try { render(); } catch (e) {}
  return { keep: k, undo(){
    const s2 = spaceState(sp), kk = s2.items.find(i => i.id === sk.id);
    if (kk) { Object.keys(kk).forEach(x => delete kk[x]); Object.assign(kk, sk); }
    if (!s2.items.some(i => i.id === so.id)) s2.items.splice(Math.min(idx, s2.items.length), 0, so);
    putSpace(sp, s2); try { calSync(so); } catch (e) {} try { render(); } catch (e) {}
  } };
}
const dblQuand = i => { try { return jvQuandT(i); } catch (e) { return i.due || ""; } };
/* a-b-c. à la capture : sûr → fusion avec « annuler » ; probable → on garde et on demande */
{ const f = captureFin; captureFin = function(text, src, kind, ctx, parsed, U, viaAI, fond, o){
    const fus = [], ques = [], av = new Set(dblIds());
    try {
      if (Array.isArray(parsed) && parsed.length) {
        const garde = [];
        for (const p of parsed) {
          const sp = p.sp === "pro" || p.sp === "perso" ? p.sp : SPACE;
          if (dblExclu(p) || p.mail || p.cat === "message") { garde.push(p); continue; }
          const st = spaceState(sp);
          let best = null, lvl = 0;
          for (const it of st.items) { const l = dblCmp(it, p); if (l > lvl || (l === lvl && l && best && (it.created || 0) < (best.created || 0))) { best = it; lvl = l; } }
          if (lvl === 2) {
            const snap = JSON.parse(JSON.stringify(best));
            dblAbsorbe(best, Object.assign({ created: Date.now(), src: src || "" }, p, { raw: p.raw || text }));
            putSpace(sp, st); try { calSync(best); } catch (e) {}
            fus.push({ sp, id: best.id, snap, p, titre: best.title });
          } else { if (lvl === 1) ques.push({ sp, id: best.id, p }); garde.push(p); }
        }
        if (fus.length) {
          parsed = garde;
          const msg = `fusionné avec « ${fus[0].titre} »` + (fus.length > 1 ? ` (+${fus.length - 1})` : "");
          const annule = () => fus.forEach(x => { const st = spaceState(x.sp), it = st.items.find(i => i.id === x.id); if (it) { Object.keys(it).forEach(k => delete it[k]); Object.assign(it, x.snap); } st.items.unshift(Object.assign({ id: uid(), created: Date.now(), done: false, doneAt: null, src: src || "voix", raw: text }, x.p)); putSpace(x.sp, st); try { calSync(it); } catch (e) {} try { render(); } catch (e) {} });
          const dit = () => toast(msg, "annuler", annule, 9000);
          if (!parsed.length && !(U && U.n)) { save(); try { if (!fond) { flashOk(); idle(); } render(); } catch (e) {} setTimeout(dit, 50); return true; }
          setTimeout(dit, 700);
        }
        if (ques.length) {
          const q = ques[0];
          setTimeout(() => {
            const st = spaceState(q.sp), ex = st.items.find(i => i.id === q.id), nv = st.items.find(i => i.id !== q.id && i.title === q.p.title && !i.done && (i.created || 0) >= Date.now() - 60e3);
            if (ex && nv) toast(`C'est le même que « ${ex.title}, ${dblQuand(ex)} » ?`, "fusionner", () => { const r = dblFusionne(q.sp, ex.id, nv.id); if (r) toast("fusionné", "annuler", r.undo, 7000); }, 10000);
          }, fus.length ? 10200 : 1000);
        }
      }
    } catch (e) {}
    try { return f.call(this, text, src, kind, ctx, parsed, U, viaAI, fond, o); } finally { try { dblIds().forEach(id => { if (!av.has(id)) DBL_CONNUS.add(id); }); } catch (e) {} }
  }; }

/* d. les doublons déjà enregistrés : une proposition, jamais une fusion toute seule */
function dblScan(){
  const non = new Set(LS.get(DBL_NON, [])), P = [], vus = new Set();
  for (const sp of ["pro", "perso"]) {
    const L = (spaceState(sp).items || []).filter(i => !dblExclu(i));
    for (let i = 0; i < L.length; i++) for (let j = i + 1; j < L.length; j++) {
      const a = L[i], b = L[j], key = [a.id, b.id].sort().join("|");
      if (non.has(key) || vus.has(a.id) || vus.has(b.id)) continue;
      const l = dblCmp(a, b); if (l) { P.push({ sp, a, b, key, l }); vus.add(a.id); vus.add(b.id); }
    }
  }
  return P.slice(0, 15);
}
/* la section « Doublons probables · N » en tête de la journée, tant qu'il en reste */
let DBL_P = [];
function dblSection(){
  try {
    let d = document.getElementById("dblSec"); const p = $("point");
    const P = DBL_P.filter(x => x.sp === SPACE);
    if (!d) { if (!p) return; d = document.createElement("div"); d.id = "dblSec"; d.style.cssText = "margin:8px 14px;padding:10px 12px;border-radius:14px;border:1px solid rgba(128,128,128,.35)"; p.parentNode.insertBefore(d, p); d.onclick = dblClic; }
    if (!P.length) { d.hidden = true; d.innerHTML = ""; return; }
    d.hidden = false;
    d.innerHTML = `<div style="font-weight:600;margin-bottom:4px">Doublons probables · ${P.length}</div>` + P.slice(0, 3).map(x => `<div data-row="${esc(x.key)}" style="padding:6px 0;border-top:1px solid rgba(128,128,128,.25)"><div>« ${esc(x.a.title)} » · ${esc(dblQuand(x.a))}</div><div>« ${esc(x.b.title)} » · ${esc(dblQuand(x.b))}</div>${dblBtn("fus", "Fusionner", x.key)}${dblBtn("non", "Garder les deux", x.key)}</div>`).join("") + (P.length > 3 ? `<div class="small">+ ${P.length - 3} autres</div>` : "");
  } catch (e) {}
}
function dblClic(e){
  const b = e.target.closest("[data-dbl]"); if (!b) return;
  const x = DBL_P.find(z => z.key === b.dataset.i); if (!x) return;
  if (b.dataset.dbl === "non") LS.set(DBL_NON, [...new Set([...LS.get(DBL_NON, []), x.key])].slice(-300));
  else { const r = dblFusionne(x.sp, x.a.id, x.b.id); if (r) toast("fusionné avec « " + r.keep.title + " »", "annuler", () => { r.undo(); dblRescan(); }, 8000); }
  dblRescan();
}
function dblRescan(){ try { DBL_P = dblScan(); } catch (e) { DBL_P = []; } dblSection(); return DBL_P; }
{ const f = render; render = function(){ const r = f.apply(this, arguments); dblSection(); return r; }; }
const dblDemarre = dblRescan;   // à chaque démarrage et à chaque ajout
setTimeout(dblRescan, 3000);

/* tous les chemins d'ajout (Nestor, lecteur WhatsApp, mails, SMS…) passent par schedulePushSync : on y repère les entrées nouvelles */
const DBL_CONNUS = new Set(), dblIds = () => { const L = []; for (const sp of ["pro", "perso"]) (spaceState(sp).items || []).forEach(i => L.push(i.id)); return L; };
dblIds().forEach(id => DBL_CONNUS.add(id));
let dblT = 0;
function dblApres(){
  const fus = [], ques = [], recep = recepteur();
  for (const sp of ["pro", "perso"]) {
    const st = spaceState(sp), neufs = (st.items || []).filter(i => !DBL_CONNUS.has(i.id));
    neufs.forEach(i => DBL_CONNUS.add(i.id));
    if (recep) continue;
    for (const n of neufs) {
      if (dblExclu(n) || n.mail || n.cat === "message") continue;
      let best = null, lvl = 0;
      for (const it of spaceState(sp).items) { const l = dblCmp(it, n); if (l > lvl || (l === lvl && l && best && (it.created || 0) < (best.created || 0))) { best = it; lvl = l; } }
      if (lvl === 2) { const r = dblFusionne(sp, best.id, n.id); if (r) fus.push(r); }
      else if (lvl === 1) ques.push({ sp, a: best, n });
    }
  }
  if (fus.length) setTimeout(() => toast(`fusionné avec « ${fus[0].keep.title} »` + (fus.length > 1 ? ` (+${fus.length - 1})` : ""), "annuler", () => { fus.forEach(r => r.undo()); dblRescan(); }, 9000), 1500);
  else if (ques.length) { const q = ques[0]; setTimeout(() => toast(`C'est le même que « ${q.a.title}, ${dblQuand(q.a)} » ?`, "fusionner", () => { const r = dblFusionne(q.sp, q.a.id, q.n.id); if (r) toast("fusionné", "annuler", () => { r.undo(); dblRescan(); }, 7000); dblRescan(); }, 10000), 1500); }
  dblRescan();
}
{ const f = schedulePushSync; schedulePushSync = function(){ try { clearTimeout(dblT); dblT = setTimeout(dblApres, 300); } catch (e) {} return f.apply(this, arguments); }; }

/* e. fusion à la main, dans la fiche d'édition */
try {
  const bt = document.createElement("button"); bt.id = "eFusion"; bt.textContent = "fusionner avec…";
  $("eFiche").insertAdjacentElement("afterend", bt);
  bt.onclick = () => {
    const it = cur; if (!it) return;
    const sp = SPACE, L = (spaceState(sp).items || []).filter(i => i.id !== it.id && !i.done && !dblExclu(i)).map(i => [i, dblCmp(it, i)]).sort((x, y) => y[1] - x[1]).slice(0, 12);
    if (!L.length) { toast("rien à fusionner"); return; }
    dblFeuille("Fusionner « " + it.title + " » avec…", L.map(([i]) => `<div style="padding:8px 0;border-top:1px solid rgba(128,128,128,.25)"><div>« ${esc(i.title)} » · ${esc(dblQuand(i))}</div>${dblBtn("ent", "c'est le même", i.id)}</div>`).join(""),
      b => { const r = dblFusionne(sp, it.id, b.dataset.i); dblFerme(); try { closeEdit(); } catch (e) {} if (r) toast("fusionné avec « " + r.keep.title + " »", "annuler", r.undo, 8000); });
  };
} catch (e) {}

/* outils de Nestor : « c'est le même que… » */
CV_TOOLS.push(
  { name: "meme_entree", description: "Deux entrées (tâches, rendez-vous) de sa liste parlent de la même chose : il dit « c'est le même que… », « c'est un doublon ». Les fusionne en une seule (la plus ancienne reste, elle reçoit heure, lieu et notes de l'autre). Donne les id (outil taches) ou des mots du titre + la date.",
    input_schema: { type: "object", properties: { ids: { type: "array", items: { type: "string" }, description: "les id des entrées identiques (deux ou plus)" }, recherche: { type: "string", description: "sinon des mots de leur titre" }, date_actuelle: { type: "string", description: "AAAA-MM-JJ pour départager" } } } },
  { name: "meme_colis", description: "Deux fiches de la boîte à colis sont en fait le même colis (« c'est le même colis », « fusionne mes colis Vinted ») : les fusionne. Sans précision, fusionne les colis ouverts ; sinon filtre avec des mots (boutique, transporteur, lieu).",
    input_schema: { type: "object", properties: { mots: { type: "string", description: "boutique, transporteur ou lieu, ex. « Vinted »" } } } });
try { JV_AGENTS.secretaire.outils.push("meme_entree", "meme_colis"); } catch (e) {}
JV_LOCAL.meme_entree = async x => {
  let L = Array.isArray(x.ids) && x.ids.length >= 2 ? x.ids.map(id => jvTrouveTache({ id })[0]).filter(Boolean) : jvTrouveTache(x);
  if (L.length < 2) return { erreur: "il faut au moins deux entrées", conseil: "cherche-les avec l'outil taches puis rappelle avec ids" };
  const sp = L[0].sp; if (L.some(o => o.sp !== sp)) return { erreur: "les entrées sont dans deux espaces (pro et perso)" };
  const ids = L.map(o => o.i.id).sort((a, b) => ((L.find(o => o.i.id === a).i.created || 0) - (L.find(o => o.i.id === b).i.created || 0)));
  let r = null; for (const id of ids.slice(1)) r = dblFusionne(sp, ids[0], id) || r;
  return r ? { fait: "fusionné : " + r.keep.title, garde: r.keep.title } : { erreur: "rien à fusionner" };
};
JV_LOCAL.meme_colis = async x => {
  const mots = norm(x.mots || "").split(/\s+/).filter(w => w.length > 2);
  const L = COLIS.filter(c => dblColOuvert(c) && (!mots.length || mots.every(w => norm([c.shop, c.carrier, c.place, c.art].join(" ")).includes(w))));
  if (L.length < 2) return { erreur: "il faut au moins deux colis ouverts", colis: COLIS.filter(dblColOuvert).map(c => colisName(c) + (c.place ? " · " + c.place : "")) };
  L.sort((a, b) => a.firstAt - b.firstAt); let k = null; for (const c of L.slice(1)) k = colisFusion(L[0].id, c.id) || k;
  return k ? { fait: "fusionné : " + colisName(k) + (k.code ? " (code " + k.code + ")" : "") } : { erreur: "rien à fusionner" };
};
JV_ATTENTE.meme_entree = "je fusionne…"; JV_ATTENTE.meme_colis = "je fusionne…";

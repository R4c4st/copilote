/* ---------- lot 3 de l'audit (13/12/2026) · le journal unique ----------
   Un seul point de passage : chaque écriture d'un espace (pro, perso), quel que soit le chemin (toucher, voix, Nestor,
   notification, glissement du Fil, écran maison), est comparée à la précédente. Ce qui a changé devient une ligne datée du
   journal chiffré : créée, planifiée / reportée / avancée, faite / rouverte, supprimée, avec avant → après, d'où ça vient et
   la raison si elle a été donnée. Le compteur de reports (ppN) monte sur tous les chemins.
   Seul le téléphone tient ce journal : l'écran maison passe par des ordres que le téléphone applique. */
const JRN_VU = {}, PP_RAISONS = ["pas le temps", "j'attends quelqu'un", "pas prioritaire", "pas envie", "trop flou"];
let JRN_SRC = null, PP_RAISON = "";
function jrnDe(s, r){ JRN_SRC = { s, r: r || "", at: Date.now() }; }
const jrnProj = it => ({ t: it.title || "", d: it.due || "", h: it.time || "", f: !!it.done, p: +it.ppN || 0 });
const jrnQuand = p => p.d + (p.h ? " " + p.h : "");
function jrnType(a, b){
  if (!a.d) return "planifie";
  if (!b.d) return "deplanifie";
  if (a.d !== b.d) return b.d > a.d ? "reporte" : "avance";
  if (a.h && b.h) return b.h > a.h ? "reporte" : "avance";
  return "heure";
}
function jrnEcrit(sp, st){
  try {
    if (JREEL && st === S && sp === SPACE) st = JREEL;   // vue « jour » : on compare la vraie liste, pas la liste mêlée des deux espaces
    if (recepteur() || !st || !Array.isArray(st.items)) return;
    const av = JRN_VU[sp] || new Map(((LS.get(SKEY(sp), null) || {}).items || []).filter(i => i && i.id).map(i => [i.id, jrnProj(i)]));
    const src = JRN_SRC && Date.now() - JRN_SRC.at < 20000 ? JRN_SRC : null, so = src ? src.s : "appli", r = src ? src.r : "";
    const nv = new Map(); let n = 0;
    const note = (ty, it, plus) => { n++; jrnAdd(ty, Object.assign({ src: so, sp, id: it.id, x: it.title, or: jrnSrc(it) }, plus || {})); };
    for (const it of st.items) {
      if (!it || !it.id) continue;
      const a = av.get(it.id), b = jrnProj(it);
      if (!a) note("cree", it, { ap: jrnQuand(b) });
      else if (a.f !== b.f) note(b.f ? "fait" : "rouvert", it);
      else if (!b.f && (a.d !== b.d || a.h !== b.h)) {
        const ty = jrnType(a, b);
        if (ty === "reporte" && b.p === a.p) { it.ppN = a.p + 1; b.p = it.ppN; }   // le compteur monte sur tous les chemins
        if (ty === "reporte" && b.p >= 3 && b.p - (+it.ppAsk || 0) >= 3 && !it.fixe && !estConfie(it)) { it.ppAsk = b.p; setTimeout(() => { try { ppTroisFois(it.id, sp); } catch (e) {} }, 1500); }   // lot rapport 17/12 : une seule question au 3e report, pas avant 3 de plus
        note(ty, it, { av: jrnQuand(a), ap: jrnQuand(b), n: ty === "reporte" ? b.p : 0, raison: ty === "reporte" ? r : "" });
      }
      nv.set(it.id, b);
    }
    for (const [id, a] of av) if (!nv.has(id)) { n++; jrnAdd("supprime", { src: so, sp, id, x: a.t }); }
    JRN_VU[sp] = nv;
    if (n) JRN_SRC = null;
  } catch (e) {}
}
{ const set = LS.set; LS.set = function(k, v){ if (k === SKEY("pro")) jrnEcrit("pro", v); else if (k === SKEY("perso")) jrnEcrit("perso", v); return set.call(LS, k, v); }; }

/* purge unique : les fausses paires « créée puis supprimée » (même tâche, même espace, source appli) nées de la vue mêlée du jour */
const JRN_PURGE = "copilote_jrn_purge1";
function jrnFausse(E){
  const c = new Map();
  for (const e of E) if (e && e.id && e.so === "appli" && (e.ty === "cree" || e.ty === "supprime")) { const k = e.id + "|" + (e.sp || ""), o = c.get(k) || {}; o[e.ty] = 1; c.set(k, o); }
  return e => { if (!e || !e.id || e.so !== "appli" || (e.ty !== "cree" && e.ty !== "supprime")) return false; const o = c.get(e.id + "|" + (e.sp || "")); return !!(o && o.cree && o.supprime); };
}
async function jrnPurge(){
  if (LS.get(JRN_PURGE, false) || !MEM.key || recepteur()) return false;
  const ids = [], att = LS.get(JRN_ATT, []) || [], tous = [...att, ...[...MEM.jrn.values()].flatMap(o => o.e || [])], fausse = jrnFausse(tous), rows = [];
  LS.set(JRN_ATT, att.filter(e => !fausse(e)));
  for (const o of MEM.jrn.values()) {
    if (!(o.e || []).some(fausse)) continue;
    o.e = o.e.filter(e => !fausse(e));
    const c = Object.assign({}, o); delete c.id; rows.push(await memSeal(o.id, c)); ids.push(o.id);
  }
  if (rows.length) { await rowsPut(rows); await memQ(q => { ids.forEach(id => { if (!q.w.includes(id)) q.w.push(id); }); }); memSync(); }
  LS.set(JRN_PURGE, true); return true;
}
{ const t = setInterval(() => { try { if (MEM.key && MEM.jrn.size) { clearInterval(t); jrnPurge().catch(() => {}); } } catch (e) {} }, 6000); }

/* d'où vient le changement : les chemins connus le disent le temps de leur passage (s'ils n'ont rien changé, l'étiquette d'avant revient) */
function jrnAvec(s, f){
  return function(){
    const avant = JRN_SRC, moi = { s: typeof s === "function" ? s.apply(this, arguments) : s, r: "", at: Date.now() };
    JRN_SRC = moi; const fin = () => { if (JRN_SRC === moi) JRN_SRC = avant; };
    let r; try { r = f.apply(this, arguments); } catch (e) { fin(); throw e; }
    if (r && typeof r.then === "function") return r.finally(fin);
    fin(); return r;
  };
}
jvNoterApply = jrnAvec((x, text, src) => "nestor-" + (src || "texte"), jvNoterApply);
for (const k of Object.keys(JV_LOCAL)) JV_LOCAL[k] = jrnAvec("nestor", JV_LOCAL[k]);
lnAction = jrnAvec("notification", lnAction);
{ const f = lnReporter; lnReporter = function(){ jrnDe("notification"); return f.apply(this, arguments); }; }   // le choix vient après, d'un toucher sur la feuille
filGlisse = jrnAvec("fil-auto", filGlisse);
ordresApplique = jrnAvec("ecran-maison", ordresApplique);
capture = jrnAvec((text, src) => src === "voix" ? "voix" : src || "texte", capture);

/* la raison d'un report au toucher : facultative, un toucher sur une pastille avant de choisir la date */
function ppPqPeint(){
  PP_RAISON = "";
  const el = $("ppPq"); if (!el) return;
  el.innerHTML = PP_RAISONS.map(r => `<button data-r="${esc(r)}">${esc(r)}</button>`).join("");
  el.onclick = e => { const b = e.target.closest("button"); if (!b) return; const on = !b.classList.contains("on"); el.querySelectorAll("button").forEach(x => x.classList.remove("on")); if (on) b.classList.add("on"); PP_RAISON = on ? b.dataset.r : ""; };
}

/* le rapport du dimanche dit ce que le journal a vu dans la semaine (de quoi vérifier qu'aucun report n'échappe) */
function jvRapportJournal(dep, L){
  const E = [...(LS.get(JRN_ATT, []) || []), ...[...MEM.jrn.values()].flatMap(o => o.e || [])].filter(e => (e.t || 0) >= dep && e.id);
  const R = E.filter(e => e.ty === "reporte"), c = (A, f) => Object.entries(jvCompte(A, f)).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ${v}`).join(" · ");
  L.push("", "2 ter. JOURNAL DES TÂCHES (lot 3)");
  if (!E.length) { L.push("- rien de noté sur la période"); return; }
  L.push(`- ${E.length} changements : ${c(E, e => e.ty)}`);
  if (R.length) L.push(`- reports par chemin : ${c(R, e => e.so || "?")}`, `- raisons données : ${c(R.filter(e => e.r), e => e.r) || "aucune"}`);
  const top = Object.entries(jvCompte(R, e => e.x || "?")).filter(([, v]) => v >= 2).sort((a, b) => b[1] - a[1]).slice(0, 5);
  if (top.length) L.push("- reportées plusieurs fois cette semaine : " + top.map(([k, v]) => `« ${k} » ×${v}`).join(", "));
}

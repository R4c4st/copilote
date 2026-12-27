/* ---------- surnoms : une personne, un vrai prénom, un ou plusieurs surnoms ----------
   Rangés dans sa fiche « proche » (pe.nom = le vrai prénom, pe.surnom et pe.alias = les autres noms) : dans sa mémoire chiffrée, jamais ailleurs. */
function jvSurnoms(pe){ return [pe.surnom, ...(pe.alias || [])].filter(Boolean); }
/* le vrai nom derrière un surnom (anniversaires, idées cadeaux, contacts). Jamais sur une simple ressemblance. */
function jvCanonNom(nom){
  let L = []; try { L = jvProches(); } catch (e) { return nom; }
  const k = busKey(nom || ""); if (!k || !L.length) return nom;
  const p1 = k.split(" ")[0], a = (i, x) => jvSurnoms(i.pe).some(s => busKey(s) === x);
  let f = L.find(i => busKey(i.pe.nom) === k || a(i, k)) || L.find(i => a(i, p1));
  if (!f && k === p1) { const C = L.filter(i => jvSurnoms(i.pe).length && busKey(i.pe.nom).split(" ")[0] === k); if (C.length === 1) f = C[0]; }
  return f ? f.pe.nom : nom;
}
const JV_SUR_STOP = /^(?:quoi|qui|comment|ca|ce|c|il|elle|on|je|tu|quel|quelle|le|la|les|un|une|des|pas|aussi|bien)(?: |$)/;
const JV_SUR_LIEN = "(?:fille|fils|soeur|sœur|frere|frère|femme|mari|ami|amie|mere|mère|pere|père|copain|copine|collegue|collègue|voisin|voisine|compagne|compagnon)";
/* « ma fille Léa » → Léa ; « ma fille » seule → la fiche qui porte ce lien, s'il n'y en a qu'une */
function jvSurNom(s){
  let t = String(s || "").replace(/[«»"]/g, "").trim().replace(/[,;:]+$/, "");
  t = t.replace(new RegExp("^(?:ma|mon) (?:petite? |grande? )?" + JV_SUR_LIEN + " (?=\\p{L})", "iu"), "");
  const l = new RegExp("^(?:ma|mon) (" + JV_SUR_LIEN + ")$", "iu").exec(t);
  if (l) { const C = jvProches().filter(i => cvNorm(i.pe.lien || "").split(/\W+/).includes(cvNorm(l[1]))); return C.length === 1 ? C[0].pe.nom : ""; }
  if (!/^\p{L}[\p{L}'’ -]{1,29}$/u.test(t) || t.split(/\s+/).length > 3 || JV_SUR_STOP.test(cvNorm(t))) return "";
  return t.charAt(0).toUpperCase() + t.slice(1);
}
function jvSurnomDemande(text){
  let t = String(text || "").replace(/[’`]/g, "'").trim(); if (/\?\s*$/.test(t)) return null;
  t = t.replace(/[.!…]+$/, "").replace(/^(?:(?:nestor|jarvis|au fait|alors|bon|note|retiens|sache|souviens[- ]toi)(?: (?:que|qu'))?[\s,:]+)+/i, "").trim();
  const des = "(?:de |d'|à |que je donne à )", sur = "(?:surnom|petit nom)";
  let m;
  if ((m = new RegExp("^(?:oublie|retire|enl[eè]ve|supprime) le " + sur + " (.+?)(?: (?:de |d')(.+))?$", "i").exec(t)) || (m = new RegExp("^(.+?),? (?:n'est (?:pas|plus)|ce n'est (?:pas|plus)|c'est pas) (?:le|un) " + sur + " " + des + "(.+)$", "i").exec(t))) {
    const s = jvSurNom(m[1]); return s ? { t: "retire", sur: s } : null;
  }
  if ((m = new RegExp("^(.+?),? (?:c'est |c est |est )(?:aussi )?(?:le|un|l'autre) (?:petit )?" + sur + " " + des + "(.+)$", "i").exec(t))) { const s = jvSurNom(m[1]), v = jvSurNom(m[2]); return s && v ? { t: "pose", vrai: v, sur: s } : null; }
  if ((m = new RegExp("^(?:le |un )?" + sur + " (?:de |d')(.+?),? (?:c'est|c est|est) (.+)$", "i").exec(t))) { const v = jvSurNom(m[1]), s = jvSurNom(m[2]); return s && v ? { t: "pose", vrai: v, sur: s } : null; }
  if ((m = /^(.+?) et (.+?),? (?:c'est|c est|sont|est)(?: bien)? (?:la m[eê]me|une seule(?: et m[eê]me)?) personne$/i.exec(t))) { const a = jvSurNom(m[1]), b = jvSurNom(m[2]); return a && b ? { t: "meme", a, b } : null; }
  return null;
}
async function jvSurnomPose(vrai, sur){
  if (!MEM.key) return "Ma mémoire est verrouillée : je ne peux pas le ranger.";
  const kv = busKey(vrai), ks = busKey(sur); if (!kv || kv === ks) return "Il me faut deux noms différents.";
  const exact = k => jvProches().find(i => busKey(i.pe.nom) === k || jvSurnoms(i.pe).some(s => busKey(s) === k));
  const fv = exact(kv) || jvProcheTrouve(vrai), fs = exact(ks), old = fv || fs, autre = fv && fs && fv !== fs ? fs : null;
  const pe = Object.assign({}, autre ? autre.pe : {}, old ? old.pe : {});
  const on = old ? busKey(old.pe.nom) : "";
  pe.nom = on && (on === kv || on.split(" ")[0] === kv) ? old.pe.nom : old && on !== ks && !jvSurnoms(old.pe).some(s => busKey(s) === kv) ? old.pe.nom : vrai;
  const vus = new Set([busKey(pe.nom), kv]);
  const L = [sur, ...(old ? jvSurnoms(old.pe) : []), ...(autre ? [...jvSurnoms(autre.pe), autre.pe.nom] : [])].filter(s => { const k = busKey(s); if (!k || vus.has(k)) return false; vus.add(k); return true; });
  pe.surnom = L[0]; pe.alias = L.slice(1, 8); if (!pe.alias.length) delete pe.alias;
  const a = (old && old.an) || (autre && autre.an) || jvAnnivLit(pe.anniv);
  const row = { t: jvProcheTxt(pe), d: old ? old.d : "perso", pin: old ? !!old.p : false, pe };
  if (a) row.an = { nom: pe.nom, j: a.j, m: a.m };
  const ids = [old, autre].filter(Boolean).map(i => i.id); if (ids.length) await memForget(ids);
  await memRememberMany([row], "proches");
  try { jvSurnomTaches(pe); paintProches(); } catch (e) {}
  return `C'est noté : ${sur}, c'est ${pe.nom}. Si je me trompe : « ${sur} n'est pas le surnom de ${pe.nom} ».`;
}
async function jvSurnomRetire(sur){
  if (!MEM.key) return "Ma mémoire est verrouillée.";
  const k = busKey(sur), f = jvProches().find(i => jvSurnoms(i.pe).some(s => busKey(s) === k));
  if (!f) return "Je n'avais pas ce surnom.";
  const pe = Object.assign({}, f.pe), L = jvSurnoms(pe).filter(s => busKey(s) !== k);
  delete pe.surnom; delete pe.alias; if (L[0]) pe.surnom = L[0]; if (L.length > 1) pe.alias = L.slice(1);
  const row = { t: jvProcheTxt(pe), d: f.d, pin: !!f.p, pe }; if (f.an) row.an = Object.assign({}, f.an, { nom: pe.nom });
  await memForget([f.id]); await memRememberMany([row], "proches");
  try { paintProches(); } catch (e) {}
  return `Retiré : ${sur} n'est plus un surnom de ${pe.nom}.`;
}
/* les rappels d'anniversaire déjà créés sous un surnom : repris sous le vrai nom, le double automatique retiré */
function jvSurnomTaches(pe){
  const de = jvSurnoms(pe).map(busKey), vers = busKey(pe.nom), cles = new Set(LS.get("copilote_cles", []));
  const neuve = c => { const p = String(c || "").split("|"); return p[0] === "an" && de.includes(p[1]) ? ["an", vers, p[2], p[3]].join("|") : ""; };
  const st = SPACE === "perso" ? S : spaceState("perso"), L = st.items || []; let n = 0;
  for (const it of [...L]) {
    const k = neuve(it.jvAn); if (!k || it.done) continue;
    if (L.some(x => x !== it && x.jvAn === k)) L.splice(L.indexOf(it), 1);
    else { const s = jvSurnoms(pe).find(x => busKey(x) === it.jvAn.split("|")[1]); if (s) it.title = it.title.replace(new RegExp(jvEscRx(s), "i"), pe.nom); it.jvAn = k; }
    n++;
  }
  [...cles].forEach(c => { const k = neuve(c); if (k) cles.add(k); });
  LS.set("copilote_cles", [...cles].slice(-400));
  if (n) { LS.set(SKEY("perso"), st); schedulePushSync(); try { render(); } catch (e) {} }
}
async function jvSurnomFait(d, text, src){
  let msg = "";
  try {
    if (d.t === "retire") msg = await jvSurnomRetire(d.sur);
    else if (d.t === "pose") msg = await jvSurnomPose(d.vrai, d.sur);
    else {   // « la même personne » : le vrai prénom est celui de sa fiche ou de ses contacts, sinon le premier dit
      const fiche = n => jvProches().some(i => busKey(i.pe.nom).split(" ")[0] === busKey(n)), contact = n => contacts().some(c => busKey(c.name).split(" ")[0] === busKey(n));
      const inv = !fiche(d.a) && (fiche(d.b) || (!contact(d.a) && contact(d.b)));
      msg = await jvSurnomPose(inv ? d.b : d.a, inv ? d.a : d.b);
    }
  } catch (e) { msg = "Je n'ai pas réussi à le ranger."; }
  jvNestorDit(text, msg, src);
}
{ const f = jvCommandeVoix; jvCommandeVoix = function(text){ const d = jvFcOn() ? null : jvSurnomDemande(text); if (d) { jvSurnomFait(d, String(text).trim(), JV_SRC34 || "voix"); return true; } return f.apply(this, arguments); }; }
{ const f = cvSend; cvSend = async function(text, opt){ const d = !(opt && (opt.cercle || opt.phrase)) && !JV.busy && !jvFcOn() ? jvSurnomDemande(text) : null; if (d) { await jvSurnomFait(d, String(text).trim(), opt && opt.voix ? "voix" : "texte"); return true; } return f.apply(this, arguments); }; }
/* deux anniversaires le même jour avec des prénoms proches : une seule question, jamais de fusion tout seul */
function jvProches2(a, b){
  const x = busKey(a).split(" ")[0], y = busKey(b).split(" ")[0]; if (x.length < 3 || y.length < 3 || busKey(a) === busKey(b)) return false;
  if (x.startsWith(y) || y.startsWith(x)) return true;
  if (x.length < 4 || y.length < 4 || x.slice(0, 2) !== y.slice(0, 2)) return false;
  let p = Array.from({ length: y.length + 1 }, (_, j) => j);
  for (let i = 1; i <= x.length; i++) { const c = [i]; for (let j = 1; j <= y.length; j++) c[j] = Math.min(c[j - 1] + 1, p[j] + 1, p[j - 1] + (x[i - 1] === y[j - 1] ? 0 : 1)); p = c; }
  return p[y.length] <= 2;
}
function jvSurnomQuestion(){
  if (!MEM.key || document.hidden || JV.busy || l1Muet() || (typeof listening !== "undefined" && listening)) return false;
  const A = jvAnnivs(), vu = LS.get("copilote_surnom_vu", []) || [];
  for (let i = 0; i < A.length; i++) for (let j = i + 1; j < A.length; j++) {
    const a = A[i], b = A[j]; if (a.j !== b.j || a.m !== b.m || !jvProches2(a.nom, b.nom)) continue;
    const k = [busKey(a.nom), busKey(b.nom)].sort().join("|"); if (vu.includes(k)) continue;
    LS.set("copilote_surnom_vu", [...vu, k].slice(-40));
    const msg = `Deux anniversaires le ${jvQuand(a)} : « ${a.nom} » et « ${b.nom} ». La même personne ? Si oui, dis « ${b.nom} c'est le surnom de ${a.nom} » (ou l'inverse). Sinon ne dis rien, je ne redemanderai pas.`;
    JV.view.push({ r: "a", t: msg }); try { cvSave(); } catch (e) {}
    if (cvVisible()) cvPaint(); else toast("Une question sur deux anniversaires", "voir", () => openConv(), 12000);
    return true;
  }
  return false;
}
setTimeout(() => { try { jvSurnomQuestion(); } catch (e) {} }, 40000);
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => { try { jvSurnomQuestion(); } catch (e) {} }, 9000); });

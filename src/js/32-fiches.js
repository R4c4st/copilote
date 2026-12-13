/* ---------- lot 4 de l'audit (13/12/2026) · des fiches reliées ----------
   Une fiche = un identifiant stable, un nom, des surnoms. Elles naissent de ce qui existe déjà, sans rien convertir :
   - personne : ses proches (souvenir avec pe : nom, surnom, alias, lien) ; « ma mère » et « maman » mènent à la même fiche ;
   - chantier : chaque nom de chantier de ses tâches (ch) ; « Martin » et « l'EPSM » mènent à « Martin » ;
   - lieu : ses lieux habituels (souvenirs avec g).
   Les surnoms qu'il ajoute (« Martin, c'est aussi l'hôpital ») sont rangés chiffrés (MEM.mo, k « fiches »).
   Tout se reconnaît sur le téléphone, sans réseau : la recherche des souvenirs et le contexte de Nestor s'en servent,
   et les souvenirs déjà là sont reliés d'un coup (le lien se calcule, rien n'est réécrit). */
MO_K.add("fiches");
const fiKey = s => busKey(String(s || "").replace(/œ/gi, "oe").replace(/æ/gi, "ae"));   // « sœur » = « soeur » (la ligature n'a pas d'accent à retirer)
const FI_PARENTE = [   // le lien d'un proche → les mots qu'il emploie pour lui (les plus longs d'abord)
  ["grand mere", "mamie", "mamy", "meme", "ma grand mere"], ["grand pere", "papi", "papy", "pepe", "mon grand pere"],
  ["belle mere", "ma belle mere"], ["beau pere", "mon beau pere"], ["demi soeur", "ma demi soeur"], ["demi frere", "mon demi frere"],
  ["mere", "maman", "ma mere", "moman"], ["pere", "papa", "mon pere"], ["soeur", "ma soeur", "frangine"], ["frere", "mon frere", "frangin"],
  ["fils", "mon fils", "fiston"], ["fille", "ma fille"], ["enfant", "mon enfant"], ["ex", "mon ex"], ["ex femme", "mon ex femme", "mon ex"],
  ["compagne", "ma compagne", "ma copine"], ["tante", "ma tante", "tatie", "tata"], ["oncle", "mon oncle", "tonton"],
  ["cousin", "mon cousin"], ["cousine", "ma cousine"], ["neveu", "mon neveu"], ["niece", "ma niece"], ["parrain", "mon parrain"], ["marraine", "ma marraine"]
].sort((a, b) => b[0].length - a[0].length);
const FI_GENERIQUE = new Set(cvToks("chantier site client clients agence societe sarl sas rue avenue route place mise service services projet baie cameras camera controle acces video alarme interphone interphones installation maintenance reprise nouveau nouvelle batiment local bureau bureaux golf maison").map(busKey));
let FI_CACHE = null;
function fiSurnoms(){ const o = [...MEM.mo.values()].find(x => x && x.k === "fiches"); return o && o.m ? o.m : {}; }
function fiParente(lien){
  let reste = " " + fiKey(lien) + " "; const out = [];
  for (const g of FI_PARENTE) if (reste.includes(" " + g[0] + " ")) { out.push(...g.slice(1)); reste = reste.replace(" " + g[0] + " ", " "); }   // pas le mot nu : « mère » est aussi dans « grand-mère »
  return out;
}
function fiMots(nom){ return fiKey(nom).split(" ").filter(w => w.length >= 3 && !CV_STOP.has(w) && !FI_GENERIQUE.has(w)); }
function fiches(){
  if (FI_CACHE && Date.now() - FI_CACHE.at < 5000) return FI_CACHE.L;
  const L = [], plus = fiSurnoms(), add = (f, alias) => { f.alias = [...new Set(alias.concat(plus[f.id] || []).map(busKey).filter(a => a.length >= 2))]; L.push(f); };
  try { jvProches().forEach(i => { const pe = i.pe, pr = fiKey(pe.nom).split(" ")[0];
    add({ id: i.id, ty: "personne", nom: pe.nom, lien: pe.lien || pe.cat || "" }, [pe.nom, pe.surnom || "", ...(pe.alias || []), pr && pr.length >= 3 ? pr : "", ...fiParente(pe.lien || "")]); }); } catch (e) {}
  try { [...MEM.items.values()].filter(i => i && i.g && i.g.nom).forEach(i => add({ id: i.id, ty: "lieu", nom: i.g.nom }, [i.g.nom, ...fiMots(i.g.nom)])); } catch (e) {}
  const ch = new Map();
  ["pro", "perso"].forEach(sp => (spaceState(sp).items || []).forEach(it => { const c = String(it.ch || "").trim(); if (c && !ch.has(fiKey(c))) ch.set(fiKey(c), c); }));
  const n = new Map(); [...ch.values()].forEach(c => fiMots(c).forEach(w => n.set(w, (n.get(w) || 0) + 1)));
  ch.forEach((c, k) => add({ id: "ch:" + k, ty: "chantier", nom: c }, [c, ...fiMots(c).filter(w => n.get(w) < 3)]));   // un mot que 3 chantiers partagent ne désigne plus personne
  FI_CACHE = { at: Date.now(), L };
  return L;
}
/* les fiches citées dans un texte, la plus précise d'abord (sans réseau) */
function fichesDans(texte){
  const t = " " + fiKey(texte) + " ", vu = new Map();
  if (t.trim() === "") return [];
  for (const f of fiches()) { const a = f.alias.filter(x => t.includes(" " + x + " ")).sort((x, y) => y.length - x.length)[0]; if (a && (!vu.has(f.id) || vu.get(f.id).a.length < a.length)) vu.set(f.id, { f, a }); }
  return [...vu.values()].sort((x, y) => y.a.length - x.a.length);
}
function fiTaches(f){
  const out = [];
  ["pro", "perso"].forEach(sp => (spaceState(sp).items || []).forEach(it => {
    const lie = f.ty === "chantier" ? fiKey(it.ch || "") === f.id.slice(3) || fichesDans(it.title + " " + (it.ch || "")).some(x => x.f.id === f.id)
      : fichesDans(it.title + " " + (it.note || "") + " " + (it.pour || "")).some(x => x.f.id === f.id);
    if (lie) out.push(Object.assign({ sp }, it));
  }));
  return out;
}
/* ce que Nestor reçoit quand sa phrase cite une fiche : qui ou quoi, et ce qui s'y rattache */
function fiContexte(q){
  const F = fichesDans(q).slice(0, 4); if (!F.length) return "";
  const L = ["Fiches citées dans sa phrase (reconnues sur le téléphone) et ce qui s'y rattache :"];
  for (const { f, a } of F) {
    const T = fiTaches(f), ouv = T.filter(i => !i.done), faites = T.filter(i => i.done).sort((x, y) => (y.doneAt || 0) - (x.doneAt || 0)).slice(0, 3);
    L.push(`- ${f.ty} « ${f.nom} »${f.lien ? " (" + f.lien + ")" : ""}${a !== fiKey(f.nom) ? ` · il a dit « ${a} »` : ""}`);
    if (ouv.length) L.push("  à faire : " + ouv.slice(0, 8).map(i => `${i.title} (${i.sp}${i.due ? ", " + i.due + (i.time ? " " + i.time : "") : ""}${(+i.ppN || 0) >= 2 ? ", reportée " + i.ppN + " fois" : ""})`).join(" ; "));
    if (faites.length) L.push("  fait récemment : " + faites.map(i => i.title).join(" ; "));
    if (!ouv.length && !faites.length) L.push("  aucune tâche liée");
  }
  return L.join("\n").slice(0, 1800);
}
{ const f = memSearch; memSearch = function(q, k){ let x = ""; try { x = fichesDans(q).slice(0, 4).map(o => [o.f.nom, ...o.f.alias].join(" ")).join(" "); } catch (e) {} return f.call(this, x ? q + " " + x : q, k); }; }
{ const f = cvSouvenirs; cvSouvenirs = function(q, max){ let c = ""; try { c = fiContexte(q + " " + JV.view.filter(v => v.r === "u").slice(-1).map(v => v.t).join(" ")); } catch (e) {} const s = f.apply(this, arguments); return c ? c + "\n\n" + s : s; }; }

/* un surnom de plus pour une fiche, à la voix (« Martin, c'est aussi l'hôpital ») */
async function fiSurnomAjoute(x){
  const cible = fichesDans((x && x.fiche) || "")[0], s = String((x && x.surnom) || "").trim().slice(0, 40);
  if (!cible) return { erreur: "je ne reconnais pas cette fiche", fiches_connues: fiches().slice(0, 40).map(f => f.ty + " : " + f.nom) };
  if (fiKey(s).length < 2) return { erreur: "surnom vide" };
  if (!MEM.key) return { erreur: "mémoire verrouillée" };
  const o = [...MEM.mo.values()].find(y => y && y.k === "fiches"), m = Object.assign({}, o && o.m);
  m[cible.f.id] = [...new Set((m[cible.f.id] || []).concat([s]))].slice(-20);
  await moEcrit(o ? o.id : uuid4(), { k: "fiches", v: 1, m }); FI_CACHE = null;
  return { ok: true, fiche: cible.f.ty + " « " + cible.f.nom + " »", surnom: s };
}
JV_PROCHE_TOOLS.push({ name: "fiche_surnom", description: "Ajoute un surnom à une fiche (personne, chantier, lieu) quand il dit comment il l'appelle aussi : « Martin, c'est l'EPSM », « l'hôpital, c'est le chantier de Martin ». Les fiches citées dans sa phrase sont listées au début des souvenirs.",
  input_schema: { type: "object", properties: { fiche: { type: "string", description: "Le nom ou un surnom déjà connu de la fiche." }, surnom: { type: "string", description: "Le nouveau mot qu'il emploie." } }, required: ["fiche", "surnom"] } });
JV_LOCAL.fiche_surnom = fiSurnomAjoute;

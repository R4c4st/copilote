/* ---------- lot 4 de l'audit (13/12/2026) · des fiches reliées ----------
   Une fiche = un identifiant stable, un nom, des surnoms. Elles naissent de ce qui existe déjà, sans rien convertir :
   - personne : ses proches (souvenir avec pe : nom, surnom, alias, lien) ; « ma mère » et « maman » mènent à la même fiche ;
   - chantier : chaque nom de chantier de ses tâches (ch) ; « Parc » et « la Clinique » mènent à « Clinique du Parc » ;
   - lieu : ses lieux habituels (souvenirs avec g).
   Les surnoms qu'il ajoute (« Parc, c'est aussi l'hôpital ») sont rangés chiffrés (MEM.mo, k « fiches »).
   Tout se reconnaît sur le téléphone, sans réseau : la recherche des souvenirs et le contexte de Nestor s'en servent,
   et les souvenirs déjà là sont reliés d'un coup (le lien se calcule, rien n'est réécrit). */
MO_K.add("fiches");
const fiKey = s => busKey(String(s || "").replace(/œ/gi, "oe").replace(/æ/gi, "ae"));   // « sœur » = « soeur » (la ligature n'a pas d'accent à retirer)
const FI_PARENTE = [   // le lien d'un proche → les mots qu'il emploie pour lui (les plus longs d'abord)
  ["grand mere", "mamie", "mamy", "mémé", "ma grand-mère"], ["grand pere", "papi", "papy", "pépé", "mon grand-père"],
  ["belle mere", "ma belle-mère"], ["beau pere", "mon beau-père"], ["demi soeur", "ma demi-sœur"], ["demi frere", "mon demi-frère"],
  ["mere", "maman", "ma mère", "moman"], ["pere", "papa", "mon père"], ["soeur", "ma sœur", "frangine"], ["frere", "mon frère", "frangin"],
  ["fils", "mon fils", "fiston"], ["fille", "ma fille"], ["enfant", "mon enfant"], ["ex", "mon ex"], ["ex femme", "mon ex-femme", "mon ex"],
  ["compagne", "ma compagne", "ma copine"], ["tante", "ma tante", "tatie", "tata"], ["oncle", "mon oncle", "tonton"],
  ["cousin", "mon cousin"], ["cousine", "ma cousine"], ["neveu", "mon neveu"], ["niece", "ma nièce"], ["parrain", "mon parrain"], ["marraine", "ma marraine"]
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
  const L = [], plus = fiSurnoms(), add = (f, alias) => {
    const tous = alias.concat(plus[f.id] || []).map(a => String(a || "").trim()).filter(a => fiKey(a).length >= 2), vu = new Set([fiKey(f.nom)]);
    f.alias = [...new Set(tous.map(fiKey))];
    f.dits = tous.filter(a => { const k = fiKey(a); if (vu.has(k)) return false; vu.add(k); return true; });   // ce qu'on affiche : ses mots, avec leurs accents
    f.plus = plus[f.id] || []; L.push(f); };
  try { jvProches().forEach(i => { const pe = i.pe, pr = fiKey(pe.nom).split(" ")[0];
    add({ id: i.id, ty: "personne", nom: pe.nom, lien: pe.lien || pe.cat || "" }, [pe.nom, pe.surnom || "", ...(pe.alias || []), pr && pr.length >= 3 ? String(pe.nom).split(/\s+/)[0] : "", ...fiParente(pe.lien || "")]); }); } catch (e) {}
  try { [...MEM.items.values()].filter(i => i && i.g && i.g.nom).forEach(i => add({ id: i.id, ty: "lieu", nom: i.g.nom }, [i.g.nom, ...i.g.nom.split(/[\s'’,.\-]+/).filter(w => fiMots(w).length)])); } catch (e) {}
  const ch = new Map(), cles = new Map();
  // ses chantiers pro (réglages « Nom: mots-clés » et tâches) ; côté perso, ce champ range des rubriques (Sorties, Santé…), pas des fiches
  try { String(((CFG.sp || {}).pro || {}).ch || (SPACE === "pro" ? CFG.ch : "") || "").split("\n").map(l => l.trim()).filter(Boolean).forEach(l => { const [nom, kw] = l.split(":"); const c = nom.trim(); if (!c) return; ch.set(fiKey(c), c); cles.set(fiKey(c), String(kw || "").split(",").map(k => k.trim()).filter(Boolean)); }); } catch (e) {}
  (spaceState("pro").items || []).forEach(it => { const c = String(it.ch || "").trim(); if (c && !ch.has(fiKey(c))) ch.set(fiKey(c), c); });
  const n = new Map(); [...ch.values()].forEach(c => fiMots(c).forEach(w => n.set(w, (n.get(w) || 0) + 1)));
  const motsDe = c => c.split(/[\s'’,.\-/]+/).filter(w => fiMots(w).length && n.get(fiKey(w)) < 3);   // un mot que 3 chantiers partagent ne désigne plus personne
  ch.forEach((c, k) => add({ id: "ch:" + k, ty: "chantier", nom: c }, [c, ...motsDe(c), ...(cles.get(k) || [])]));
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
let FI_INDEX = null;
function fiIndex(){
  if (FI_INDEX && Date.now() - FI_INDEX.at < 5000) return FI_INDEX.m;
  const m = new Map(), met = (id, it) => { if (!m.has(id)) m.set(id, []); if (!m.get(id).some(x => x.id === it.id)) m.get(id).push(it); };
  ["pro", "perso"].forEach(sp => (spaceState(sp).items || []).forEach(it0 => {
    const it = Object.assign({ sp }, it0);
    if (it.ch && sp === "pro") met("ch:" + fiKey(it.ch), it);
    fichesDans(it.title + " " + (it.ch || "") + " " + (it.note || "") + " " + (it.pour || "")).forEach(x => met(x.f.id, it));
  }));
  FI_INDEX = { at: Date.now(), m };
  return m;
}
function fiTaches(f){ return fiIndex().get(f.id) || []; }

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

/* un surnom de plus pour une fiche, à la voix (« Parc, c'est aussi l'hôpital ») */
async function fiSurnomAjoute(x){
  const cible = fichesDans((x && x.fiche) || "")[0], s = String((x && x.surnom) || "").trim().slice(0, 40);
  if (!cible) return { erreur: "je ne reconnais pas cette fiche", fiches_connues: fiches().slice(0, 40).map(f => f.ty + " : " + f.nom) };
  if (fiKey(s).length < 2) return { erreur: "surnom vide" };
  if (!MEM.key) return { erreur: "mémoire verrouillée" };
  const o = [...MEM.mo.values()].find(y => y && y.k === "fiches"), m = Object.assign({}, o && o.m);
  m[cible.f.id] = [...new Set((m[cible.f.id] || []).concat([s]))].slice(-20);
  await moEcrit(o ? o.id : uuid4(), { k: "fiches", v: 1, m }); FI_CACHE = FI_INDEX = null;
  return { ok: true, fiche: cible.f.ty + " « " + cible.f.nom + " »", surnom: s };
}
async function fiSurnomsEcrit(id, L){
  const o = [...MEM.mo.values()].find(y => y && y.k === "fiches"), m = Object.assign({}, o && o.m);
  if (L.length) m[id] = L.slice(-20); else delete m[id];
  await moEcrit(o ? o.id : uuid4(), { k: "fiches", v: 1, m }); FI_CACHE = FI_INDEX = null;
}
JV_PROCHE_TOOLS.push({ name: "fiche_surnom", description: "Ajoute un surnom à une fiche (personne, chantier, lieu) quand il dit comment il l'appelle aussi : « Parc, c'est la Clinique », « l'hôpital, c'est le chantier de Parc ». Les fiches citées dans sa phrase sont listées au début des souvenirs.",
  input_schema: { type: "object", properties: { fiche: { type: "string", description: "Le nom ou un surnom déjà connu de la fiche." }, surnom: { type: "string", description: "Le nouveau mot qu'il emploie." } }, required: ["fiche", "surnom"] } });
JV_LOCAL.fiche_surnom = fiSurnomAjoute;

/* ---------- l'écran des fiches : la liste (menu ···) et une fiche (depuis la liste, ou le chantier d'une tâche) ---------- */
const FI_TYPES = { chantier: "chantiers", personne: "personnes", lieu: "lieux" };
function fiFeuille(id){ let sh = $(id); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = id; document.body.appendChild(sh); } return sh; }
const fiQuand = it => it.due ? (it.due === today() ? "aujourd'hui" : it.due === ymd(addDays(1)) ? "demain" : new Date(it.due + "T12:00").toLocaleDateString("fr-FR", { weekday: "long", day: "numeric" })) + (it.time ? " · " + it.time.replace(":", " h ") : "") : "sans date";
function fiOuvre(id){
  FI_CACHE = FI_INDEX = null;
  const f = fiches().find(x => x.id === id); if (!f) { toast("fiche introuvable"); return; }
  const T = fiTaches(f), ouv = T.filter(i => !i.done).sort((a, b) => (a.due || "9").localeCompare(b.due || "9")), faites = T.filter(i => i.done).sort((a, b) => (b.doneAt || 0) - (a.doneAt || 0)).slice(0, 3);
  const sp = [...new Set(T.map(i => i.sp))], souv = memSearch([f.nom, ...f.dits].join(" "), 3).filter(i => !i.pe && !i.g);
  const sh = fiFeuille("fiche");
  sh.innerHTML = `<div class="lab" style="margin-top:0">${f.ty}${sp.length === 1 ? " · " + sp[0] : ""}</div>
    <p class="fiNom">${esc(f.nom)}</p>${f.lien ? `<p class="small" style="margin:-6px 0 10px">${esc(f.lien)}</p>` : ""}
    <div class="ppPq" id="fiSur">${f.dits.map(d => `<button data-s="${esc(d)}"${f.plus.includes(d) ? ' class="on"' : ""}>${esc(d)}</button>`).join("")}<button data-plus="1" class="fiPlus">+ surnom</button></div>
    <div class="lab">à faire · ${ouv.length}</div>
    ${ouv.length ? `<div class="menu">${ouv.slice(0, 12).map(i => `<button data-id="${esc(i.id)}" data-sp="${i.sp}">${esc(i.title)}<span class="fiSous">${esc(fiQuand(i))}${(+i.ppN || 0) >= 2 ? " · reportée " + i.ppN + " fois" : ""}</span></button>`).join("")}</div>` : `<p class="small" style="margin:6px 0 14px">rien en cours</p>`}
    ${faites.length ? `<div class="lab">fait récemment</div><div class="menu">${faites.map(i => `<button disabled style="color:var(--mut)">${esc(i.title)}${i.doneAt ? " · " + new Date(i.doneAt).toLocaleDateString("fr-FR", { day: "numeric", month: "short" }) : ""}</button>`).join("")}</div>` : ""}
    ${souv.length ? `<div class="lab">souvenirs liés</div><p class="fiSouv">${souv.map(i => `« ${esc(String(i.t).slice(0, 110))} »${i.q ? " · " + new Date(i.q).toLocaleDateString("fr-FR", { day: "numeric", month: "short" }) : ""}`).join("<br>")}</p>` : ""}`;
  sh.onclick = e => {
    const b = e.target.closest("button"); if (!b) return;
    if (b.dataset.id) { const tsp = b.dataset.sp, tid = b.dataset.id; hide(); setTimeout(() => { if (tsp !== SPACE) switchSpace(tsp); const it = (S.items || []).find(x => x.id === tid); if (it) openEdit(it); }, 80); return; }
    if (b.dataset.plus) { b.outerHTML = `<input id="fiSurIn" class="fiIn" placeholder="comment vous l'appelez aussi" maxlength="40">`; const inp = $("fiSurIn"); inp.focus();
      inp.onkeydown = async ev => { if (ev.key !== "Enter") return; const v = inp.value.trim(); if (!v) return; if (!MEM.key) { toast("mémoire verrouillée"); return; } await fiSurnomsEcrit(f.id, [...f.plus, v]); fiOuvre(f.id); }; return; }
    if (b.dataset.s && f.plus.includes(b.dataset.s)) { const x = b.dataset.s; toast(`retirer « ${x} » ?`, "retirer", async () => { await fiSurnomsEcrit(f.id, f.plus.filter(y => y !== x)); fiOuvre(f.id); }, 5000); }
  };
  if (!sh.classList.contains("show")) show("fiche");
}
function fiListe(){
  FI_CACHE = FI_INDEX = null;
  const sh = fiFeuille("fiches"), F = fiches(), n = f => fiTaches(f).filter(i => !i.done).length;
  const peint = q => {
    const k = fiKey(q), G = Object.keys(FI_TYPES).map(ty => [ty, F.filter(f => f.ty === ty && (!k || (" " + f.alias.join(" ") + " " + fiKey(f.nom)).includes(k))).sort((a, b) => n(b) - n(a) || a.nom.localeCompare(b.nom))]).filter(([, L]) => L.length);
    $("fiL").innerHTML = G.length ? G.map(([ty, L]) => `<div class="lab">${FI_TYPES[ty]} · ${L.length}</div><div class="menu">${L.slice(0, 40).map(f => { const c = n(f); return `<button data-f="${esc(f.id)}">${esc(f.nom)}${c ? `<span class="fiSous">${c} à faire</span>` : ""}</button>`; }).join("")}</div>`).join("") : `<p class="small" style="margin:14px 0">aucune fiche ${k ? "pour « " + esc(q) + " »" : "pour l'instant"}</p>`;
  };
  sh.innerHTML = `<div class="lab" style="margin-top:0">fiches</div><input id="fiQ" class="fiIn" placeholder="un nom, un surnom…"><div id="fiL"></div>`;
  peint("");
  $("fiQ").oninput = e => peint(e.target.value);
  $("fiL").onclick = e => { const b = e.target.closest("button[data-f]"); if (!b) return; const id = b.dataset.f; hide(); setTimeout(() => fiOuvre(id), 80); };
  show("fiches");
}
/* depuis une tâche : le chantier mène à sa fiche */
{ const f = openEdit; openEdit = function(it){ const r = f.apply(this, arguments); try { fiLienCh(); } catch (e) {} return r; }; }
function fiLienCh(){
  const l = $("lCh"); if (!l) return;
  const v = $("eCh").value;
  l.innerHTML = "Chantier" + (v ? ` <button id="eChFi" class="fiLien">fiche ›</button>` : "");
  const b = $("eChFi"); if (b) b.onclick = e => { e.preventDefault(); const id = "ch:" + fiKey($("eCh").value); hide(); setTimeout(() => fiOuvre(id), 80); };
  $("eCh").onchange = fiLienCh;
}
{ const m = $("mHist"); if (m && !$("mFiches")) { const b = document.createElement("button"); b.id = "mFiches"; b.textContent = "fiches"; m.after(b); b.onclick = () => { hide(); setTimeout(fiListe, 60); }; } }

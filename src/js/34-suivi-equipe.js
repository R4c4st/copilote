/* ======================================================================
   lot suivi équipe · les tâches confiées à un technicien : il les suit, il n'y va pas.
   « pour » = prénom du technicien ; « ? » = à attribuer ; absent = lui. Clôture : faitPar + faitAt. Fin prévue : « fin » (HH:MM).
   ====================================================================== */
function estConfie(i){ return !!(i && i.pour && i.pour !== "?" && !i.done); }
const suivTout = () => { const L = []; for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) L.push({ i, sp }); return L; };
const suivJJMM = t => { const d = new Date(t); return pad(d.getDate()) + "/" + pad(d.getMonth() + 1); };
const suivQuand = i => (i.due ? (i.due === today() ? "aujourd'hui" : i.due.slice(8, 10) + "/" + i.due.slice(5, 7)) : "sans date") + (i.time ? " " + i.time.replace(":", "h") : "");
const suivNom = n => { const s = String(n || "").trim(), t = team().find(x => norm(x) === norm(s) || norm(x).split(" ")[0] === norm(s).split(" ")[0]); return t || (s.charAt(0).toUpperCase() + s.slice(1)); };
function suivEtat(i){ return i.done ? `fait par ${i.faitPar || i.pour || "?"} le ${suivJJMM(i.faitAt || i.doneAt)}` : i.fin ? `confié · fin prévue ${i.fin.replace(":", "h")}` : "confié"; }

/* 1 · contexte IA : un bloc à part, jamais dans son planning (le brief, le veilleur et la conversation lisent le même) */
function suivBloc(){
  const L = suivTout().filter(o => estConfie(o.i)).slice(0, 25).map(({ i }) => `- → ${i.pour} · ${i.title}${i.place ? " · " + i.place : ""} · ${suivQuand(i)} · ${suivEtat(i)} (id=${i.id})`);
  if (!L.length) return "";
  return "Confié (il suit, il n'y va pas) :\n" + L.join("\n") + "\nCes tâches sont faites par ses techniciens, pas par lui : ne calcule jamais de trajet, ne signale jamais de conflit de lieu ou d'horaire pour elles, ne lui propose jamais d'y aller. Il les suit : pour confier, clôturer (« c'est bon, X l'a fait »), reprendre ou faire le point, utilise l'outil suivi_equipe.";
}
{ const f = cvContexte; cvContexte = async function(){
    const r = await f.apply(this, arguments);
    try { const b = suivBloc(); return b ? r + "\n" + b : r; } catch (e) { return r; }
  }; }

/* 2 · affichage : hors de ses créneaux, une section « Confié · N » */
{ const f = bucket; bucket = function(i){ return estConfie(i) ? "confie" : f.apply(this, arguments); }; }
{ const f = render; render = function(){
    const r = f.apply(this, arguments);
    try {
      const L = (S.items || []).filter(i => estConfie(i) && !isList(i) && !isMemo(i)).sort((a, b) => ((a.due || "9") + (a.time || "")).localeCompare((b.due || "9") + (b.time || "")));
      const old = $("g-confie"); if (old) old.remove();
      if (!L.length) return r;
      const sec = document.createElement("section"); sec.className = "grp confie"; sec.id = "g-confie";
      sec.innerHTML = `<h3 id="confieH" style="cursor:pointer">Confié · ${L.length}</h3>` + L.slice(0, 8).map(i => `<button class="cfl" data-id="${esc(i.id)}">→ ${esc(i.pour)} · ${esc(i.title)}${i.place ? " · " + esc(i.place) : ""} · ${esc(suivQuand(i))}</button>`).join("");
      $("list").appendChild(sec);
      sec.querySelectorAll(".cfl").forEach(b => b.onclick = () => { const it = S.items.find(x => x.id === b.dataset.id); if (it) openEdit(it); });
      $("confieH").onclick = () => suivOuvre();
    } catch (e) {}
    return r;
  }; }

/* 3 · clôture en un temps, avec trace */
{ const f = markDone; markDone = function(it){
    const confie = estConfie(it); if (confie) { it.faitPar = it.pour; it.faitAt = Date.now(); }
    const r = f.apply(this, arguments);
    if (confie && it.nextId) { const nx = (S.items || []).find(x => x.id === it.nextId); if (nx) { delete nx.faitPar; delete nx.faitAt; } }
    return r;
  }; }
{ const f = itHTML; itHTML = function(i){ const h = f.apply(this, arguments); if (!i || !i.done || !i.faitPar) return h; return h.replace(/<div class="tt">[\s\S]*?<\/div>/, m => m + `<div class="pourb">fait par ${esc(i.faitPar)} le ${suivJJMM(i.faitAt || i.doneAt)}</div>`); }; }

/* 4 · l'outil de l'IA */
function suivCherche(x, filtre){
  let L = suivTout().filter(o => !o.i.done && !isList(o.i) && !isMemo(o.i) && (!filtre || filtre(o.i)));
  if (x.id) return L.filter(o => o.i.id === String(x.id));
  const mots = busKey(x.tache || x.recherche || "").split(" ").filter(w => w.length > 2); if (!mots.length) return [];
  L = L.filter(({ i }) => { const k = busKey([i.title, i.note, i.ch, i.place].join(" ")); return mots.every(w => k.includes(w)); });
  if (L.length > 1 && x.qui) { const q = L.filter(o => norm(o.i.pour || "") === norm(suivNom(x.qui))); if (q.length) L = q; }
  if (L.length > 1) { const t = Date.parse(today()), dist = i => i.due ? Math.abs(Date.parse(i.due) - t) : 9e12; L.sort((a, b) => dist(a.i) - dist(b.i)); if (dist(L[0].i) < dist(L[1].i)) L = [L[0]]; }
  return L;
}
function suivDonnees(qui){
  const q = qui ? norm(suivNom(qui)) : "", ouv = [], fait = [], lim = Date.now() - 30 * 86400e3;
  for (const o of suivTout()) {
    const i = o.i;
    if (estConfie(i) && !isList(i) && !isMemo(i) && (!q || norm(i.pour) === q)) ouv.push(o);
    else if (i.done && i.faitPar && (i.faitAt || i.doneAt || 0) >= lim && (!q || norm(i.faitPar) === q)) fait.push(o);
  }
  fait.sort((a, b) => (b.i.faitAt || b.i.doneAt) - (a.i.faitAt || a.i.doneAt));
  return { ouv, fait };
}
function suivSauve(sp, it){ const st = spaceState(sp); putSpace(sp, st); try { render(); } catch (e) {} try { syncReminders(); } catch (e) {} }
async function toolSuiviEquipe(x){
  const act = x.action;
  if (act === "point") {
    const { ouv, fait } = suivDonnees(x.qui), par = {};
    ouv.forEach(({ i }) => (par[i.pour] = par[i.pour] || []).push(`${i.title}${i.place ? " · " + i.place : ""} · ${suivQuand(i)} · ${suivEtat(i)}`));
    const faits = fait.slice(0, 15).map(({ i }) => `${i.title} · ${suivEtat(i)}`);
    try { suivOuvre(x.qui); } catch (e) {}
    return { confie_en_cours: par, faits_30_jours: faits, total_en_cours: ouv.length };
  }
  if (!["confier", "fait_par", "reprendre"].includes(act)) return { erreur: "action : confier, fait_par, reprendre ou point" };
  const L = suivCherche(x, act === "confier" ? null : estConfie);
  if (!L.length) return { erreur: "introuvable", conseil: act === "confier" ? "cherche-la avec l'outil taches" : "aucune tâche confiée ne correspond ; fais un point avec suivi_equipe" };
  if (L.length > 1) return { plusieurs: L.slice(0, 8).map(({ i, sp }) => `id=${i.id} · ${suivQuand(i)} · ${sp} · ${i.title}${i.pour ? " (→ " + i.pour + ")" : ""}`), conseil: "demande lequel, puis rappelle suivi_equipe avec l'id" };
  const { i: it, sp } = L[0];
  if (act === "confier") {
    if (!x.a_qui) return { erreur: "à qui ?" };
    it.pour = suivNom(x.a_qui); it.suiviA = null; it.confieAt = Date.now();
    const fin = String(x.fin || "").match(/^(\d{1,2})[:h](\d{2})$/); if (fin) it.fin = fin[1].padStart(2, "0") + ":" + fin[2];
    suivSauve(sp, it);
    return { ok: "confié", tache: it.title, a: it.pour, fin_prevue: it.fin || null };
  }
  if (act === "reprendre") {
    const av = it.pour; delete it.pour; it.suiviA = null; suivSauve(sp, it);
    return { ok: "reprise", tache: it.title, avant: av };
  }
  markDone(it); suivSauve(sp, it);
  return { ok: "fait", tache: it.title, fait_par: it.faitPar };
}
CV_TOOLS.push({ name: "suivi_equipe", description: "Suivi des tâches confiées à ses techniciens. confier : une tâche de sa liste est confiée à quelqu'un (« confie Dieuze à Stéphane », fin prévue facultative HH:MM). fait_par : le technicien l'a terminée (« c'est bon, Stéphane l'a fait ») : ferme la tâche avec la trace. reprendre : elle redevient la sienne. point : ce qui est confié et pas fermé, par personne, avec ce que chacun a fait ces 30 jours (« où en est Stéphane ? », « qui s'occupe de quoi ? ») ; ouvre la vue Suivi équipe. Trouve la tâche par des mots de son titre ou du lieu ; si plusieurs conviennent, il répond avec la liste : demande-lui laquelle.",
  input_schema: { type: "object", properties: {
    action: { type: "string", enum: ["confier", "fait_par", "reprendre", "point"] },
    tache: { type: "string", description: "Mots du titre ou du lieu (confier, fait_par, reprendre)." },
    id: { type: "string", description: "id de la tâche, si connu." },
    a_qui: { type: "string", description: "Prénom du technicien (confier)." },
    qui: { type: "string", description: "Prénom du technicien, pour départager (fait_par) ou filtrer (point)." },
    fin: { type: "string", description: "Fin prévue HH:MM (confier, facultatif) : il sera relancé à cette heure." } },
    required: ["action"] } });
JV_LOCAL.suivi_equipe = toolSuiviEquipe;
JV_ATTENTE.suivi_equipe = "je regarde le suivi…";

/* 5 · fiche d'une tâche confiée : appeler, fait par, reprendre */
function suivTel(nom){ const k = norm(nom).split(" ")[0]; return contacts().find(c => c.phone && norm(c.name).split(" ")[0] === k) || null; }
function suivAppeler(it){
  const k = suivTel(it.pour); let tel = k && k.phone;
  if (!tel) { tel = (prompt(`Numéro de ${it.pour} ?`) || "").trim(); if (!/^[+\d][\d .\-()]{7,}$/.test(tel)) return; CFG.contacts = ((CFG.contacts || "") + "\n" + contactLine({ name: it.pour, phone: tel })).trim(); saveCfg(); }
  S.pendingAck = { id: it.id, at: Date.now(), who: it.pour }; save(); location.href = "tel:" + tel.replace(/[^\d+]/g, "");
}
function suivBoutons(it){
  let d = $("suivBtns"); if (d) d.remove();
  if (!estConfie(it)) return;
  d = document.createElement("div"); d.id = "suivBtns"; d.className = "sl"; d.style.marginTop = "14px";
  d.innerHTML = `<button data-a="tel">Appeler ${esc(it.pour)}</button><button data-a="fait">Fait par ${esc(it.pour)}</button><button data-a="reprendre">Reprendre</button>`;
  $("eFocus").closest(".foot").before(d);
  d.querySelector('[data-a="tel"]').onclick = () => suivAppeler(it);
  d.querySelector('[data-a="fait"]').onclick = () => { hide(); markDone(it); S.pendingAck = null; save(); try { render(); } catch (e) {} toast(`« ${it.title} » : fait par ${it.faitPar} ✓`); };
  d.querySelector('[data-a="reprendre"]').onclick = () => { hide(); delete it.pour; it.suiviA = null; save(); try { render(); syncReminders(); } catch (e) {} toast(`« ${it.title} » : reprise`); };
}
{ const f = openEdit; openEdit = function(it){ const r = f.apply(this, arguments); try { if ($("edit").classList.contains("show")) suivBoutons(it); } catch (e) {} return r; }; }

/* 6 · relances : à la fin prévue, et un point du soir (un seul) */
{ const f = lnTrie; lnTrie = function(){
    let out = f.apply(this, arguments) || [];
    try {
      const now = Date.now(), tous = suivTout().filter(o => estConfie(o.i) && !isList(o.i) && !isMemo(o.i));
      const avecFin = new Set(tous.filter(o => o.i.fin && /^\d\d:\d\d$/.test(o.i.fin)).map(o => o.i.id + "-suivi"));
      out = out.filter(x => !(x.act === "suivi" && avecFin.has(x.tag)));
      for (const { i, sp } of tous) {
        if (!avecFin.has(i.id + "-suivi")) continue;
        const at = new Date(`${i.due || today()}T${i.fin}:00`).getTime(); if (!(at > now)) continue;
        out.push({ at: new Date(at).toISOString(), title: `${i.pour} devait finir ${i.title}, c'est bon ?`, body: "Un appel, ou « c'est bon » pour fermer.", url: `./?task=${i.id}&sp=${sp}`, tag: i.id + "-suivi", it: i.id, sp, canal: "n_normal", act: "suivi" });
      }
      const hs = /^\d\d:\d\d$/.test(CFG.suiviSoir || "") ? CFG.suiviSoir : "18:30", ats = new Date(`${today()}T${hs}:00`).getTime();
      if (tous.length && ats > now) out.push({ at: new Date(ats).toISOString(), title: `${tous.length} tâche${tous.length > 1 ? "s" : ""} confiée${tous.length > 1 ? "s" : ""} pas fermée${tous.length > 1 ? "s" : ""}`, body: tous.slice(0, 3).map(o => `${o.i.pour} · ${o.i.title}`).join(" · "), url: "./", tag: "suivi-soir-" + today(), canal: "n_normal" });
    } catch (e) {}
    return out;
  }; }

/* 7 · la vue « Suivi équipe » */
let SUIV = { mode: "pers", qui: "" };
function suivPeint(){
  const { ouv, fait } = suivDonnees(SUIV.qui);
  $("suTabs").innerHTML = `<button data-m="pers" class="${SUIV.mode === "pers" ? "on" : ""}">par personne</button><button data-m="chan" class="${SUIV.mode === "chan" ? "on" : ""}">par chantier</button>`;
  const cle = i => SUIV.mode === "pers" ? (i.pour || i.faitPar) : (i.ch || i.place || "sans chantier");
  const ligne = ({ i }) => `<div class="it" data-id="${esc(i.id)}" ${i.done ? "" : 'style="cursor:pointer"'}><div class="tt">${esc(i.title)}</div><div class="pourb">${SUIV.mode === "pers" ? "" : esc((i.pour || i.faitPar) + " · ")}${esc(i.place || "")}${i.place ? " · " : ""}${esc(suivQuand(i))} · ${esc(suivEtat(i))}</div></div>`;
  const grp = (L, tit) => { const g = {}; L.forEach(o => (g[cle(o.i)] = g[cle(o.i)] || []).push(o)); return Object.keys(g).sort().map(k => `<section class="grp"><h3>${esc(k)} · ${g[k].length}</h3>${g[k].map(ligne).join("")}</section>`).join(""); };
  let h = ouv.length ? grp(ouv) : `<p class="empty" style="margin-top:30px">rien de confié en ce moment.</p>`;
  if (fait.length) h += `<div class="lab" style="margin-top:22px">Fait ces 30 derniers jours</div>` + grp(fait);
  $("suList").innerHTML = h;
  $("suList").querySelectorAll(".it[data-id]").forEach(e => e.onclick = () => { const o = suivTout().find(x => x.i.id === e.dataset.id); if (o && !o.i.done) { hide(); setTimeout(() => openEdit(o.i), 60); } });
  $("suTabs").querySelectorAll("button").forEach(b => b.onclick = () => { SUIV.mode = b.dataset.m; suivPeint(); });
}
function suivOuvre(qui){
  if (!$("suiv")) {
    const d = document.createElement("div"); d.className = "sheet full"; d.id = "suiv";
    d.innerHTML = `<div style="display:flex;justify-content:space-between;align-items:center"><div class="tabs" id="suTabs"></div><button id="suClose" style="font-size:14px;color:var(--mut)">fermer</button></div><div id="suList" style="margin-top:14px"></div>`;
    document.body.appendChild(d); $("suClose").onclick = hide;
  }
  SUIV.qui = qui || ""; suivPeint(); show("suiv");
}
{ const m = $("mHist"); if (m && !$("mSuivi")) { const b = document.createElement("button"); b.id = "mSuivi"; b.textContent = "suivi équipe"; m.after(b); b.onclick = () => { hide(); setTimeout(() => suivOuvre(), 60); }; } }

/* ======================================================================
   lot 61 · déléguer et surveiller : « pour qui » (son équipe, saisie dans les réglages), la surveillance, le suivi
   ====================================================================== */
let EPOUR = null;
function pourPeint(){
  const box = $("ePour"), lab = $("lPour"), hint = $("lPourH"); if (!box) return;
  const T = team(), vis = T.length > 0 || !!(cur && cur.pour);
  box.style.display = lab.style.display = vis ? "" : "none";
  const opts = ["moi"].concat(T); if (EPOUR && EPOUR !== "?" && !opts.includes(EPOUR)) opts.push(EPOUR);
  box.innerHTML = opts.map(n => `<button data-p="${esc(n)}" class="${(n === "moi" ? !EPOUR : EPOUR === n) ? "on" : ""}">${esc(n)}</button>`).join("");
  box.querySelectorAll("button").forEach(b => b.onclick = () => { EPOUR = b.dataset.p === "moi" ? null : b.dataset.p; pourPeint(); });
  hint.textContent = !vis ? "" : EPOUR === "?" ? "À attribuer : choisissez qui s'en occupe." : EPOUR ? `${EPOUR} s'en occupe : plus de rappel à l'heure, un seul ensuite pour avoir son retour.` : "";
}
{ const f = openEdit; openEdit = function(it){ const r = f.apply(this, arguments); try { if ($("edit").classList.contains("show")) { EPOUR = it && it.pour ? it.pour : null; pourPeint(); } } catch (e) {} return r; }; }
{ const f = $("eSave").onclick; $("eSave").onclick = function(){
    const it = cur, p = EPOUR, av = it ? it.pour || null : null;
    const r = f.apply(this, arguments);
    if (it && av !== (p || null)) {
      if (p) it.pour = p; else delete it.pour;
      it.suiviA = null; save(); try { render(); } catch (e) {}
      if (p && p !== "?") toast(`confié à ${p} · en surveillance`);
    }
    return r;
  }; }
{ const f = itHTML; itHTML = function(i){ const h = f.apply(this, arguments); if (!i || !i.pour || i.done) return h; const lab = i.pour === "?" ? "à attribuer" : `→ ${esc(i.pour)} · en surveillance`; return h.replace(/<div class="tt">[\s\S]*?<\/div>/, m => m + `<div class="pourb">${lab}</div>`); }; }
/* un rendez-vous confirmé par mail pour un technicien : « c'est pour qui ? » */
{ const f = captureFin; captureFin = function(text, src, kind){
    const t0 = Date.now(), r = f.apply(this, arguments);
    try {
      if (kind === "mail") (S.items || []).filter(i => i.created >= t0 && i.pour).slice(0, 2).forEach(i => {
        if (i.pour === "?") toast(`« ${i.title} » : c'est pour qui ?`, "choisir", () => openEdit(i), 10000);
        else toast(`« ${i.title} » confié à ${i.pour} · en surveillance`, "changer", () => openEdit(i), 8000);
      });
    } catch (e) {}
    return r;
  }; }

/* ======================================================================
   lot 62 · des réglages qui se replient : chaque section fermée, une flèche pour l'ouvrir ; la mémoire rangée par thèmes
   ====================================================================== */
function regReplie(){
  document.querySelectorAll("#reg .regP").forEach(pg => {
    if (pg.dataset.replie) return; pg.dataset.replie = "1";
    const kids = [...pg.children]; if (kids.filter(k => k.classList.contains("lab")).length < 2) return;
    let det = null;
    kids.forEach(k => {
      if (k.classList.contains("lab")) { det = document.createElement("details"); det.className = "regSec"; const sm = document.createElement("summary"); pg.insertBefore(det, k); sm.appendChild(k); det.appendChild(sm); return; }
      if (det) det.appendChild(k);
    });
  });
}
try { regReplie(); } catch (e) {}
{ const f = paintMem; paintMem = function(){
    const r = f.apply(this, arguments);
    try {
      const q = $("cvQ").value.trim(), box = $("cvMemList");
      if (!q && MEM.items.size > 5) {
        const all = [...MEM.items.values()].sort((a, b) => (b.p - a.p) || ((Date.parse(b.q) || 0) - (Date.parse(a.q) || 0)));
        const nodes = [...box.children];
        if (nodes.length === all.length) {
          const G = { pin: ["Épinglés", []], pro: ["Pro", []], perso: ["Perso", []], autre: ["Le reste", []] };
          all.forEach((it, k) => { const g = it.p ? "pin" : (G[it.d] && it.d !== "pin" && it.d !== "autre") ? it.d : "autre"; G[g][1].push(nodes[k]); });
          box.innerHTML = "";
          Object.values(G).forEach(([nom, L]) => { if (!L.length) return; const d = document.createElement("details"); d.className = "memGrp"; d.innerHTML = `<summary>${nom}<span>${L.length}</span></summary>`; L.forEach(n => d.appendChild(n)); box.appendChild(d); });
        }
      }
    } catch (e) {}
    return r;
  }; }

/* ---------- lot 63 · où je suis : ses déplacements dits à Nestor (client, chantier, ville, hôtel)
   Une bande en haut de la journée pro, le contexte de Claude, les briefs, la météo du lieu, les départs depuis l'hôtel ou le site,
   un rappel le matin où il quitte l'hôtel, le journal. Tout reste dans le téléphone (copilote_sejours) ; Claude ne reçoit que lieu, ville et hôtel. */
var SEJ_LS = "copilote_sejours";
var SEJ_PIN = '<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21s-6.5-6.2-6.5-11.2a6.5 6.5 0 0 1 13 0C18.5 14.8 12 21 12 21z"/><circle cx="12" cy="9.8" r="2.3"/></svg>';
var SEJ_LIT = '<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 18.5V6M3 14h18v4.5M21 14v-2.5a3 3 0 0 0-3-3h-7V14"/><circle cx="7" cy="11" r="1.8"/></svg>';
function sejTous(){ const L = LS.get(SEJ_LS, []); return Array.isArray(L) ? L.filter(x => x && x.id && x.du && x.au) : []; }
function sejSauve(L){ LS.set(SEJ_LS, L.slice(-120)); }
const sejJourOk = d => /^\d{4}-\d{2}-\d{2}$/.test(String(d || ""));
const sejNom = x => x ? x.lieu + (x.ville && busKey(x.ville) !== busKey(x.lieu) ? " · " + x.ville : "") : "";
const sejDates = x => x.du === x.au ? jvJourTxt(x.du) : `du ${jvJourTxt(x.du)} au ${jvJourTxt(x.au)}`;
/* les nuits d'hôtel : à partir du soir de h.du, n nuits (par défaut jusqu'à la veille du dernier jour) */
function sejNuits(x){
  const h = x && x.h; if (!h) return [];
  const du = sejJourOk(h.du) ? h.du : x.du, n = Math.max(1, Math.min(60, +h.n || jvEcart(x.du, x.au) || 1));
  return Array.from({ length: n }, (_, k) => jvAjoute(du, k));
}
function sejDuJour(d, L){ d = d || today(); return (L || sejTous()).filter(x => x.du <= d && d <= x.au).sort((a, b) => (b.at || 0) - (a.at || 0))[0] || null; }
function sejNuitDu(d, L){ return (L || sejTous()).filter(x => sejNuits(x).includes(d)).sort((a, b) => (b.at || 0) - (a.at || 0))[0] || null; }
/* là où il est ce jour-là (météo) */
function sejPos(d){ const x = sejDuJour(d); if (x && x.g) return x.g; const n = sejNuitDu(d); return n && n.h && n.h.g ? n.h.g : null; }
/* d'où il part pour un rendez-vous : l'hôtel le matin après une nuit, sinon le site, sinon la maison (null) */
function sejOrigine(d, hhmm){
  const t = hhmm ? tMin(hhmm) : 9 * 60, v = sejNuitDu(jvAjoute(d, -1)), x = sejDuJour(d);
  const hotel = v && v.h && v.h.g ? { lat: v.h.g.lat, lon: v.h.g.lon, nom: v.h.nom } : null;
  if (hotel && t < 12 * 60) return hotel;
  if (x && x.g && (d > x.du || t >= 12 * 60)) return { lat: x.g.lat, lon: x.g.lon, nom: x.lieu };
  return hotel;
}
function sejIci(){
  const t = today(), h = new Date().getHours(), v = sejNuitDu(jvAjoute(t, -1)), x = sejDuJour(t), n = sejNuitDu(t);
  if (v && v.h && v.h.g && h < 8) return { lat: v.h.g.lat, lon: v.h.g.lon, nom: v.h.nom };
  if (n && n.h && n.h.g && h >= 20) return { lat: n.h.g.lat, lon: n.h.g.lon, nom: n.h.nom };
  if (x && x.g && !(x.du === t && h < 8)) return { lat: x.g.lat, lon: x.g.lon, nom: x.lieu };
  return null;
}
function sejCible(x, L){
  if (x.id) return L.find(s => s.id === x.id) || null;
  const k = busKey(x.lieu || ""), t = today(), d = sejJourOk(x.du) ? x.du : t;
  const par = k ? L.filter(s => (busKey(s.lieu) === k || busKey(s.ville || "") === k) && s.au >= jvAjoute(t, -1)).sort((a, b) => (b.at || 0) - (a.at || 0))[0] : null;
  return par || sejDuJour(d, L) || L.filter(s => s.du > t).sort((a, b) => a.du.localeCompare(b.du))[0] || null;
}
function sejHotel(x, s){
  const nom = String(x.hotel || "").trim().slice(0, 80); if (!nom) return null;
  const h = { nom, ville: String(x.hotel_ville || "").trim().slice(0, 60) || (s && s.ville) || "", du: sejJourOk(x.hotel_du) ? x.hotel_du : (s ? s.du : today()) };
  if (x.hotel_adresse) h.adr = String(x.hotel_adresse).trim().slice(0, 160);
  if (+x.nuits > 0) h.n = Math.min(60, Math.round(+x.nuits));
  return h;
}
function jvSejApply(x){
  x = x || {}; const L = sejTous(), avant = JSON.stringify(L), t = today();
  const act = ["modifier", "terminer", "supprimer"].includes(x.action) ? x.action : "ajouter";
  let s = act === "ajouter" ? null : sejCible(x, L), msg = "";
  if (act === "supprimer") {
    if (!s) return null;
    L.splice(L.indexOf(s), 1); msg = `déplacement retiré : ${sejNom(s)}`;
  } else if (act === "terminer") {
    if (!s) return null;
    const au = sejJourOk(x.au) ? x.au : t; s.au = au < s.du ? s.du : au;
    if (s.h) { const du = sejJourOk(s.h.du) ? s.h.du : s.du, n = jvEcart(du, s.au); if (n <= 0) delete s.h; else s.h.n = Math.min(sejNuits(s).length, n); }
    s.at = Date.now(); msg = `${sejNom(s)} : retour ${s.au === t ? "ce soir" : jvJourTxt(s.au)}`;
  } else {
    const seulHotel = x.hotel && !x.lieu && !x.ville;
    if (!s && seulHotel) s = sejDuJour(sejJourOk(x.hotel_du) ? x.hotel_du : sejJourOk(x.du) ? x.du : t, L);
    if (!s && x.lieu) { const k = busKey(x.lieu), du = sejJourOk(x.du) ? x.du : t; s = L.find(z => busKey(z.lieu) === k && z.du <= (sejJourOk(x.au) ? x.au : du) && z.au >= du) || null; }
    const neuf = !s;
    if (neuf) {
      const lieu = String(x.lieu || x.ville || x.hotel_ville || x.hotel || "").trim().slice(0, 80); if (!lieu) return null;
      s = { id: uid(), lieu, ville: String(x.ville || x.hotel_ville || "").trim().slice(0, 60), du: t, au: t };
      L.push(s);
    } else if (x.lieu && act === "modifier") s.lieu = String(x.lieu).trim().slice(0, 80);
    if (x.ville && (neuf || act === "modifier")) s.ville = String(x.ville).trim().slice(0, 60);
    if (x.adresse) { s.adr = String(x.adresse).trim().slice(0, 160); delete s.g; delete s.gx; }
    if (sejJourOk(x.du) && (neuf || act === "modifier" || x.du < s.du)) s.du = x.du;
    if (sejJourOk(x.au)) s.au = neuf || act === "modifier" ? x.au : (x.au > s.au ? x.au : s.au);
    else if (neuf && +x.nuits > 0) s.au = jvAjoute(s.du, Math.min(60, Math.round(+x.nuits)));
    if (s.au < s.du) s.au = s.du;
    const h = sejHotel(x, s); if (h) { if (s.h && busKey(s.h.nom) === busKey(h.nom)) { Object.assign(s.h, h); } else s.h = h; delete s.h.g; delete s.h.gx; }
    else if (s.h && act === "modifier" && x.nuits > 0) s.h.n = Math.min(60, Math.round(+x.nuits));
    s.at = Date.now();
    const nn = sejNuits(s).length;
    msg = `${sejNom(s)} · ${sejDates(s)}${s.h ? ` · ${s.h.nom}, ${nn} nuit${nn > 1 ? "s" : ""}` : ""}`;
  }
  sejSauve(L); sejPeint(true);
  setTimeout(() => toast(msg, "annuler", () => { try { LS.set(SEJ_LS, JSON.parse(avant)); } catch (e) {} sejPeint(true); }, 9000), 700);
  setTimeout(() => { sejGeo().catch(() => {}); }, 50);
  return msg;
}
/* où sont le site et l'hôtel : ses lieux habituels, l'adresse s'il l'a donnée, l'hôtel par son nom (près du site), sinon la ville */
async function sejPhoton(q, pres){
  let ctl = null; try { ctl = new AbortController(); } catch (e) {}
  const to = setTimeout(() => { try { ctl && ctl.abort(); } catch (e) {} }, 4000);
  try {
    const r = await fetch(`https://photon.komoot.io/api/?limit=1&lang=fr&q=${encodeURIComponent(q)}${pres ? `&lat=${pres.lat.toFixed(3)}&lon=${pres.lon.toFixed(3)}` : ""}`, { signal: ctl ? ctl.signal : undefined });
    const j = await r.json(), f = j && j.features && j.features[0]; if (!f || !f.geometry) return null;
    const p = f.properties || {}; if (p.countrycode && p.countrycode !== "FR") return null;
    const g = { lat: f.geometry.coordinates[1], lon: f.geometry.coordinates[0], label: [p.name, p.street ? (p.housenumber ? p.housenumber + " " : "") + p.street : "", p.city].filter(Boolean).join(", "), ok: 1 };
    return pres && jvKm(pres, g) > 60 ? null : g;
  } catch (e) { return null; } finally { clearTimeout(to); }
}
function sejMaj(id, fn){ const L = sejTous(), x = L.find(z => z.id === id); if (!x) return; fn(x); sejSauve(L); }
async function sejGeo(){
  const t = today(), vieux = Date.now() - 3600e3;
  for (const x of sejTous().filter(z => z.au >= jvAjoute(t, -1))) {
    if (!x.g && !(x.gx > vieux)) {
      let g = null; const l = jvLieu(x.lieu);
      if (l && l.g) g = { lat: l.g.lat, lon: l.g.lon, label: l.g.type === "maison" ? l.g.nom : l.g.label, ok: 1 };
      if (!g && x.adr) { try { const a = await jvGeocode(x.adr); if (a) g = { lat: a.lat, lon: a.lon, label: a.label, ok: 1 }; } catch (e) {} }
      if (!g && (x.ville || x.lieu)) { try { const a = await jvGeocode(x.ville || x.lieu); if (a) g = { lat: a.lat, lon: a.lon, label: a.city || a.label }; } catch (e) {} }
      sejMaj(x.id, z => { if (g) z.g = g; else z.gx = Date.now(); });
      if (g) x.g = g;
    }
    if (x.h && !x.h.g && !(x.h.gx > vieux)) {
      let g = null;
      if (x.h.adr) { try { const a = await jvGeocode(x.h.adr); if (a) g = { lat: a.lat, lon: a.lon, label: a.label, ok: 1 }; } catch (e) {} }
      if (!g) g = await sejPhoton([x.h.nom, x.h.ville || x.ville].filter(Boolean).join(" "), x.g || null);
      if (!g && (x.h.ville || x.ville)) { try { const a = await jvGeocode(x.h.ville || x.ville); if (a) g = { lat: a.lat, lon: a.lon, label: a.city || a.label }; } catch (e) {} }
      sejMaj(x.id, z => { if (!z.h) return; if (g) z.h.g = g; else z.h.gx = Date.now(); });
    }
  }
  sejPeint(false);
}
function sejWaze(x, hotel){
  const o = hotel ? x.h : x; if (!o) return;
  const g = o.g, q = hotel ? [x.h.adr || x.h.nom, x.h.adr ? "" : x.h.ville || x.ville].filter(Boolean).join(" ") : [x.adr || x.lieu, x.adr ? "" : x.ville].filter(Boolean).join(" ");
  const url = g && g.ok ? `https://waze.com/ul?ll=${g.lat},${g.lon}&navigate=yes` : "https://waze.com/ul?navigate=yes&q=" + encodeURIComponent(q);
  if (NATIVE) tn("openUrl", { url }); else window.open(url, "_blank");
}
/* la bande : en haut de la journée pro, les jours où il est en déplacement */
function sejBande(){
  let b = $("sejB");
  if (!b) { const p = $("point"); if (!p) return; b = document.createElement("button"); b.id = "sejB"; b.className = "sejB"; b.hidden = true; p.parentNode.insertBefore(b, p); b.onclick = () => sejFeuille(b.dataset.id); }
  const t = today(), x = typeof SPACE !== "undefined" && (SPACE === "pro" || jourVue()) ? sejDuJour(t) : null, n = x ? sejNuitDu(t) : null;
  if (!x) { b.hidden = true; return; }
  const tot = jvEcart(x.du, x.au) + 1, j = jvEcart(x.du, t) + 1;
  b.dataset.id = x.id;
  b.innerHTML = `${SEJ_PIN}<span>${esc(sejNom(x))}</span>${tot > 1 ? `<span class="sejS"> · </span><span class="sejJ">jour ${j}/${tot}</span>` : ""}${n && n.h ? `<span class="sejS"> · </span>${SEJ_LIT}<span>${esc(n.h.nom)}</span>` : ""}`;
  b.hidden = false;
}
function sejFeuille(id){
  const L = sejTous(), x = (id && L.find(z => z.id === id)) || sejDuJour(today(), L); if (!x) return;
  let sh = $("sejSh"); if (!sh) { sh = document.createElement("div"); sh.className = "sheet"; sh.id = "sejSh"; document.body.appendChild(sh); }
  const nn = sejNuits(x).length, t = today();
  sh.innerHTML = `<div class="lab">En déplacement</div><p style="font-size:18px;line-height:1.35;margin:0 0 4px">${esc(sejNom(x))}</p><p class="small" style="margin:0 0 16px">${esc(sejDates(x))}${x.h ? ` · ${esc(x.h.nom)}${x.h.ville ? " (" + esc(x.h.ville) + ")" : ""}, ${nn} nuit${nn > 1 ? "s" : ""}` : ""}</p>
    <div class="lnRepB"><button data-k="site">Waze · ${esc(x.lieu)}</button>${x.h ? `<button data-k="hotel">Waze · hôtel</button>` : ""}${x.au > t && x.du <= t ? `<button data-k="fin">Je rentre ce soir</button>` : ""}<button data-k="suppr" class="cote">Retirer ce déplacement</button></div>`;
  sh.querySelectorAll("button[data-k]").forEach(b => b.onclick = () => {
    const k = b.dataset.k; hide();
    if (k === "site") sejWaze(x, false); else if (k === "hotel") sejWaze(x, true);
    else if (k === "fin") jvSejApply({ action: "terminer", id: x.id, au: t }); else if (k === "suppr") jvSejApply({ action: "supprimer", id: x.id });
  });
  document.querySelectorAll(".sheet.show").forEach(z => { if (z !== sh) z.classList.remove("show"); });
  show("sejSh");
}
/* réglages › Ma journée › Mes déplacements */
function sejReglages(){
  const pg = $("regP-journee"); if (!pg || $("sejList")) return;
  const d = document.createElement("details"); d.className = "regSec";
  d.innerHTML = `<summary><div class="lab">Mes déplacements</div></summary><div id="sejList"></div><p class="small">Dites-le simplement à Nestor : « je suis chez un client à Lyon jusqu'à jeudi », « je dors à l'hôtel de la Gare, deux nuits », « finalement je rentre ce soir ».</p>`;
  pg.appendChild(d); d.addEventListener("toggle", () => { if (d.open) sejListe(); });
}
function sejListe(){
  const box = $("sejList"); if (!box) return;
  const t = today(), L = sejTous().filter(x => x.au >= jvAjoute(t, -30)).sort((a, b) => b.du.localeCompare(a.du)).slice(0, 12);
  box.innerHTML = L.length ? L.map(x => `<div class="sejL"><div><b>${esc(sejNom(x))}</b><span class="small">${esc(sejDates(x))}${x.h ? " · " + esc(x.h.nom) : ""}</span></div><button data-sid="${esc(x.id)}">retirer</button></div>`).join("") : `<p class="small">Aucun déplacement noté.</p>`;
  box.querySelectorAll("button[data-sid]").forEach(b => b.onclick = () => {
    if (!b.dataset.sure) { b.dataset.sure = "1"; b.textContent = "sûr ?"; return; }
    sejSauve(sejTous().filter(x => x.id !== b.dataset.sid)); sejPeint(true);
  });
}
var SEJ_SYNC = 0;
function sejPeint(rappels){
  try { sejBande(); } catch (e) {}
  try { sejListe(); } catch (e) {}
  if (rappels) { clearTimeout(SEJ_SYNC); SEJ_SYNC = setTimeout(() => { try { syncReminders(); } catch (e) {} }, 1500); }
}
/* pour Claude : où il est aujourd'hui, cette nuit, demain, et le prochain déplacement */
function sejContexte(){
  const t = today(), dm = jvAjoute(t, 1), L = [], x = sejDuJour(t), n = sejNuitDu(t), xd = sejDuJour(dm);
  if (x) { const tot = jvEcart(x.du, x.au) + 1; L.push(`aujourd'hui : ${sejNom(x)}${tot > 1 ? ` (jour ${jvEcart(x.du, t) + 1} sur ${tot}, jusqu'au ${jvJourTxt(x.au)})` : ""}`); }
  if (n && n.h) L.push(`cette nuit : ${n.h.nom}${n.h.ville ? " (" + n.h.ville + ")" : ""}`);
  if (xd && xd !== x) L.push(`demain : ${sejNom(xd)}`); else if (x && x.au === t) L.push("demain : plus de déplacement noté");
  const pro = sejTous().filter(z => z.du > dm && z.du <= jvAjoute(t, 10)).sort((a, b) => a.du.localeCompare(b.du))[0];
  if (pro) L.push(`prochain déplacement : ${sejNom(pro)}, ${sejDates(pro)}`);
  return L.length ? "Où il est (dit par lui ; son travail continue normalement : mails, appels, réunions ; sers-t'en pour la météo, les trajets et les heures de départ) :\n" + L.join("\n") : "";
}
{ const f = cvContexte; cvContexte = async function(){
  let c = ""; try { c = await f.apply(this, arguments); } catch (e) { c = ""; }
  try { const s = sejContexte(); if (s) c += "\n" + s; } catch (e) {}
  return c;
}; }
function jvSysSej(){
  return "\n\nSes déplacements\n- S'il dit où il est ou sera pour une ou plusieurs journées (un client, un chantier, une ville), ou dans quel hôtel il dort, appelle noter_deplacement (pas noter) : dates en AAAA-MM-JJ ; « pour 3 jours » = d'aujourd'hui au surlendemain ; « jusqu'à jeudi » = jusqu'au jeudi qui vient. Une phrase suffit pour lui répondre.\n- S'il corrige (« finalement jusqu'à vendredi », « je rentre ce soir », « oublie l'hôtel »), noter_deplacement avec action modifier, terminer ou supprimer.\n- Le <contexte> dit où il est : son travail ne change pas (mails, appels, réunions) ; c'est pour la météo, les trajets et les heures de départ.";
}
{ const f = jvSysEcoute; jvSysEcoute = function(){ return f.apply(this, arguments) + jvSysSej(); }; }
var JV_SEJ_TOOLS = [{ name: "noter_deplacement", description: "Note où il est ou sera en déplacement (un client, un chantier, une ville) et l'hôtel où il dort, sur une ou plusieurs journées. Ni une tâche ni un mémo : c'est le contexte de ses journées (météo, trajets, briefs). Ajouté tout de suite, il peut annuler.",
  input_schema: { type: "object", properties: {
    action: { type: "string", enum: ["ajouter", "modifier", "terminer", "supprimer"], description: "ajouter par défaut ; modifier, terminer (il rentre plus tôt), supprimer : le déplacement en cours ou celui de ce lieu" },
    lieu: { type: "string", description: "le client, le chantier ou le site (« client Martin »), sinon la ville" },
    ville: { type: "string", description: "la ville (« Lyon »)" },
    adresse: { type: "string", description: "seulement s'il la donne" },
    du: { type: "string", description: "premier jour, AAAA-MM-JJ (aujourd'hui par défaut)" },
    au: { type: "string", description: "dernier jour, AAAA-MM-JJ (par défaut le même jour)" },
    hotel: { type: "string", description: "le nom de l'hôtel (« Hôtel de la Gare »)" },
    hotel_ville: { type: "string", description: "la ville de l'hôtel si ce n'est pas celle du site" },
    hotel_adresse: { type: "string", description: "seulement s'il la donne" },
    nuits: { type: "integer", description: "nombre de nuits d'hôtel" },
    hotel_du: { type: "string", description: "première nuit, AAAA-MM-JJ (par défaut le premier jour)" } } } }];
try { if (!JV_AGENTS.secretaire.outils.includes("noter_deplacement")) JV_AGENTS.secretaire.outils.push("noter_deplacement"); } catch (e) {}
/* les briefs en notification : où il est ce jour-là, la nuit, la chambre à libérer */
function sejBriefLigne(jour, quand){
  const x = sejDuJour(jour), n = sejNuitDu(jour), v = sejNuitDu(jvAjoute(jour, -1)), P = [];
  if (x) { const tot = jvEcart(x.du, x.au) + 1; P.push(`${sejNom(x)}${tot > 1 ? ` (jour ${jvEcart(x.du, jour) + 1}/${tot})` : ""}`); }
  if (n && n.h) P.push(`nuit : ${n.h.nom}`);
  if (quand === "matin" && v && v.h && !(n && n.h && busKey(n.h.nom) === busKey(v.h.nom))) P.push(`chambre à libérer (${v.h.nom})`);
  return P.length ? "📍 " + P.join(" · ") : "";
}
{ const f = jvBriefNotif; jvBriefNotif = function(d, quand){
  const r = f.apply(this, arguments);
  try { if (r) { const l = sejBriefLigne(quand === "soir" ? jvAjoute(d, 1) : d, quand); if (l) r.body = l + "\n" + r.body; } } catch (e) {}
  return r;
}; }
/* le matin où il quitte l'hôtel : un rappel, et Waze vers le site (s'il y reste) ou la maison */
function sejRappels(){
  const out = [], now = Date.now();
  for (const x of sejTous()) {
    const N = sejNuits(x); if (!N.length) continue;
    const d = jvAjoute(N[N.length - 1], 1), at = new Date(`${d}T07:30:00`).getTime(); if (!(at > now)) continue;
    const ensuite = sejDuJour(d), vers = ensuite ? ensuite.lieu : "la maison";
    out.push({ at: new Date(at).toISOString(), title: `Dernière nuit à ${x.h.nom}`, body: `Pensez à libérer la chambre · touchez pour Waze vers ${vers}`, url: `./?sejour=${x.id}`, tag: "sej-" + x.id, canal: "n_normal" });
  }
  return out;
}
{ const f = jvRappelsEnPlus; jvRappelsEnPlus = function(){ const out = f.apply(this, arguments) || []; try { out.push(...sejRappels()); } catch (e) {} return out; }; }
{ const f = handleShare; handleShare = function(){
  try {
    const p = new URLSearchParams(location.search);
    if (p.get("sejour")) { history.replaceState(null, "", location.pathname); const x = sejDuJour(today()); if (x) sejWaze(x, false); else jvWaze("maison"); return; }
  } catch (e) {}
  return f.apply(this, arguments);
}; }
/* la météo demandée sans lieu, le trajet demandé sans départ, les rappels « Départ à… » : depuis là où il est */
{ const f = toolMeteo; toolMeteo = async function(x){
  x = Object.assign({}, x || {});
  if (!String(x.lieu || "").trim()) { const d = sejJourOk(x.date) ? x.date : today(), z = sejDuJour(d) || sejNuitDu(d); if (z) x.lieu = z.ville || (z.h && z.h.ville) || z.lieu; }
  return f.call(this, x);
}; JV_LOCAL.meteo = toolMeteo; }
{ const f = toolVoiture; toolVoiture = async function(x){
  x = Object.assign({}, x || {});
  const o = !String(x.depart || "").trim() ? sejIci() : null;
  if (o) {
    const b = await jvPoint(x.arrivee || ""); if (!b) return { erreur: `je ne trouve pas « ${x.arrivee} »` };
    const r = jvRoute(o, b);
    return { depart: o.nom + " (là où il est en déplacement)", arrivee: b.label, km_route: r.km, minutes: r.min, remarque: "estimation à vol d'oiseau corrigée, sans trafic ; Waze donnera le temps réel" };
  }
  return f.call(this, x);
}; JV_LOCAL.trajet_voiture = toolVoiture; }
{ const f = jvSortieApplique; jvSortieApplique = function(it, m, x, muet){
  try { if (m && m.mode === "voiture" && !(x && x.orig) && it && it.due) { const o = sejOrigine(it.due, it.time); if (o) x = Object.assign({}, x || {}, { orig: { lat: o.lat, lon: o.lon }, origNom: o.nom }); } } catch (e) {}
  return f.call(this, it, m, x, muet);
}; }
/* le journal : « quand étais-je chez… ? » retrouve aussi ses déplacements */
function sejJournal(x){
  const k = busKey(x.lieu || ""), du = sejJourOk(x.du) ? x.du : null, au = sejJourOk(x.au) ? x.au : du;
  const ok = v => { const b = busKey(v || ""); return b.length > 2 && (b.includes(k) || k.includes(b)); };
  return sejTous().filter(z => k ? [z.lieu, z.ville, z.h && z.h.nom, z.h && z.h.ville].some(ok) : du && z.du <= au && z.au >= du)
    .slice(-20).map(z => ({ lieu: z.lieu, ville: z.ville || "", du: z.du, au: z.au, hotel: z.h ? z.h.nom + (z.h.ville ? " (" + z.h.ville + ")" : "") : "" }));
}
{ const f = JV_LOCAL.journal; JV_LOCAL.journal = async function(x){
  let r = null; try { r = await f.apply(this, arguments); } catch (e) { r = { erreur: "journal indisponible" }; }
  try { const D = sejJournal(x || {}); if (D.length) { if (!r || r.erreur) r = { deplacements: D }; else r.deplacements = D; } } catch (e) {}
  return r;
}; }
{ const f = nuitLieu; nuitLieu = function(){ try { const p = sejPos(today()); if (p) return p; } catch (e) {} return f.apply(this, arguments); }; }
{ const f = render; render = function(){ const r = f.apply(this, arguments); try { sejBande(); } catch (e) {} return r; }; }
try { sejReglages(); } catch (e) {}
setTimeout(() => { try { sejBande(); sejGeo().catch(() => {}); } catch (e) {} }, 1200);

/* ---------- lot 63 · l'entretien « faisons connaissance » : un appel au lieu de trois, et plus de questions en boucle
   Avant d'appeler Claude : les prénoms cités sont cherchés dans ses contacts (sur le téléphone), les questions déjà posées
   et le nombre de fiches par thème sont joints. Claude range la fiche et pose la question suivante dans la même réponse. */
var FC_Q_LS = "copilote_fc_q";
var FC_MOTS = new Set("oui non nestor jarvis monsieur madame elle il ils elles on je tu nous vous ma mon mes ta ton tes sa son ses notre votre nos vos leur leurs le la les un une des du de et ou mais donc or ni car alors bon ok okay voila bah ben euh ah oh qui que quoi quand comment pourquoi est ca cela ce cet cette ces dans pour avec sans sur sous chez par aussi tres plus moins tout tous toute toutes rien personne pas ne si lundi mardi mercredi jeudi vendredi samedi dimanche janvier fevrier mars avril mai juin juillet aout septembre octobre novembre decembre noel merci salut bonjour bonsoir exactement absolument voici celui celle ceux depuis apres avant puis ensuite enfin non oui sinon parce comme meme encore deja jamais toujours souvent".split(" "));
function jvFcNoms(t){
  const out = [], vus = new Set();
  for (const m of String(t || "").matchAll(/(?<![\p{L}'’])\p{Lu}[\p{Ll}’'-]+/gu)) {
    const n = m[0].replace(/[’'-]+$/, ""), k = busKey(n).split(" ")[0];
    if (!k || k.length < 3 || FC_MOTS.has(k) || vus.has(k)) continue;
    vus.add(k); out.push(n);
  }
  return out;
}
async function jvFcContacts(text){
  if (!NATIVE) return "";
  let prev = ""; for (let k = JV.msgs.length - 1; k >= 0; k--) { const m = JV.msgs[k]; if (m.role === "assistant" && typeof m.content === "string") { prev = m.content; break; } }
  const ign = new Set((CFG.jvFcIgnore || []).map(n => busKey(n).split(" ")[0])), vus = new Set();
  const noms = jvFcNoms(text).concat(jvFcNoms(prev)).filter(n => {
    const k = busKey(n).split(" ")[0]; if (vus.has(k) || ign.has(k)) return false; vus.add(k);
    const p = jvProcheTrouve(n); return !(p && p.pe && p.pe.tel);
  }).slice(0, 4);
  if (!noms.length) return "";
  const un = async n => {
    try { const r = await Promise.race([tn("searchContacts", { q: n }), new Promise(res => setTimeout(() => res(null), 900))]); if (r === null) return [n, null]; return [n, ((r && r.contacts) || []).filter(c => c.phones && c.phones.length).slice(0, 3)]; }
    catch (e) { return [n, null]; }
  };
  const R = await Promise.all(noms.map(un)), L = [], vide = [];
  for (const [n, c] of R) { if (!c) continue; if (c.length) L.push(`${n} : ${c.map(z => `${z.name} (${z.phones[0]})`).join(" ; ")}`); else vide.push(n); }
  if (vide.length) L.push(`rien dans ses contacts pour : ${vide.join(", ")}`);
  return L.length ? `<contacts_trouves>\n${L.join("\n")}\n</contacts_trouves>\n` : "";
}
function jvFcDeja(){ const L = LS.get(FC_Q_LS, []) || []; return L.length ? `<deja_demande>\n${L.slice(-25).map(q => "- " + q.q).join("\n")}\n</deja_demande>\n` : ""; }
function jvFcThemes(){
  const n = {}; JV_PROCHE_CATS.forEach(c => n[c] = 0);
  try { jvProches().forEach(i => { const c = JV_PROCHE_CATS.includes(i.pe.cat) ? i.pe.cat : "autre"; n[c]++; }); } catch (e) {}
  return `<themes>${JV_PROCHE_CATS.filter(c => c !== "autre").map(c => `${c} : ${n[c]} fiche${n[c] > 1 ? "s" : ""}`).join(" · ")}</themes>\n`;
}
async function jvFcAvant(text){ let c = ""; try { c = await jvFcContacts(text); } catch (e) {} return jvFcDeja() + jvFcThemes() + c; }
function jvFcNoteQ(txt){
  const ph = String(txt || "").replace(/\s+/g, " ").split(/(?<=[?!.…])\s+/).filter(p => /\?\s*[»"']?\s*$/.test(p)); if (!ph.length) return;
  const q = ph[ph.length - 1].trim().slice(0, 160), k = busKey(q); if (!k) return;
  const L = (LS.get(FC_Q_LS, []) || []).filter(z => busKey(z.q) !== k); L.push({ q, at: Date.now() }); LS.set(FC_Q_LS, L.slice(-40));
}
{ const f = jvApresReponse; jvApresReponse = function(txt){ try { if (jvFcOn() && txt) { jvFcNoteQ(txt); JV_FC.piste = jvFcCible(txt); } } catch (e) {} return f.apply(this, arguments); }; }

/* ---------- lot 63 · la dictée connaît ses lieux : ses déplacements, ses lieux habituels et leurs villes, ses proches */
{ const f = voxBias; voxBias = function(){
  const L = f.apply(this, arguments), plus = [], add = v => { v = String(v || "").replace(/^arrêt Stan /i, "").trim(); if (v.length > 1 && v.length < 60) plus.push(v); };
  try { const t = today(); sejTous().filter(x => x.au >= jvAjoute(t, -2) && x.du <= jvAjoute(t, 14)).forEach(x => { add(x.lieu); add(x.ville); if (x.h) { add(x.h.nom); add(x.h.ville); } }); } catch (e) {}
  try { jvLieux().forEach(l => { const g = l.g || {}; if (g.type !== "maison") add(g.nom); add(g.city); if (g.type === "arret") add(g.label); const m = String(g.label || "").match(/\b\d{5}\s+([^,]+)/); if (m) add(m[1]); }); } catch (e) {}
  try { jvProches().forEach(i => { add(i.pe.nom); add(i.pe.surnom); }); } catch (e) {}
  const vus = new Set(), out = [];
  for (const v of (CFG.jvLexique || []).map(z => String(z).trim()).concat(plus, L.slice(1))) { const k = v.toLowerCase(); if (v && !vus.has(k)) { vus.add(k); out.push(v); } }
  return [L[0]].concat(out.slice(0, 79));
}; }

/* ---------- lot 64 · les frais pendant un déplacement : rattachés par la date (aussi ceux d'avant), regroupés au bilan */
function sejDuFrais(i){ const d = sejJourOk(i.due) ? i.due : ymd(new Date(i.created || Date.now())); return sejDuJour(d); }
const sejMoisC = ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."];
function sejPeriode(x){
  const j = d => +d.slice(8, 10), m = d => sejMoisC[+d.slice(5, 7) - 1];
  return x.du === x.au ? `${j(x.du)} ${m(x.du)}` : x.du.slice(0, 7) === x.au.slice(0, 7) ? `du ${j(x.du)} au ${j(x.au)} ${m(x.au)}` : `du ${j(x.du)} ${m(x.du)} au ${j(x.au)} ${m(x.au)}`;
}
const sejChDouble = (i, x) => !!(i.ch && busKey(sejNom(x)).includes(busKey(i.ch)));
function sejFraisSub(i){ const x = sejDuFrais(i); return x ? [sejChDouble(i, x) ? "" : i.ch, "pendant " + sejNom(x)] : [i.ch]; }
function sejFraisLieu(i){ const x = sejDuFrais(i); if (!x) return i.ch ? " · " + i.ch : ""; return (i.ch && !sejChDouble(i, x) ? " · " + i.ch : "") + " · " + sejNom(x); }
function sejFraisGroupes(F){
  const G = new Map(), hors = [], tot = L => L.reduce((a, i) => a + (+i.amount || 0), 0);
  for (const i of F) { const x = sejDuFrais(i); if (x) { if (!G.has(x.id)) G.set(x.id, { x, items: [] }); G.get(x.id).items.push(i); } else hors.push(i); }
  const out = [...G.values()].sort((a, b) => a.x.du.localeCompare(b.x.du)).map(g => ({ titre: `${sejNom(g.x)}, ${sejPeriode(g.x)}`, items: g.items, tot: tot(g.items) }));
  if (hors.length) out.push({ titre: out.length ? "Hors déplacement" : "", items: hors, tot: tot(hors) });
  return out;
}
function sejPourRapport(){
  const L = sejTous().filter(x => x.au >= jvAjoute(today(), -120)).sort((a, b) => b.du.localeCompare(a.du)).slice(0, 12);
  return L.length ? `\nDéplacements notés : ${L.map(x => `${x.id} = ${sejNom(x)}, du ${x.du} au ${x.au}`).join(" ; ")}.\nS'il demande le bilan (ou les frais) d'un déplacement, ajoute "dep":"son identifiant", avec from et to à ses dates, ch et kw vides.` : "";
}
/* un frais compte à sa date (celle de la dépense), pas au jour où il a été dicté */
{ const f = inRange; inRange = function(i, R){ if (isMemo(i) && i.rb === "depense" && sejJourOk(i.due)) { const t = Date.parse(i.due + "T12:00"); return t >= R.from.getTime() && t <= R.to.getTime(); } return f.apply(this, arguments); }; }
function sejRapport(R, id){
  const L = sejTous(), k = busKey(id), x = L.find(z => z.id === id) || L.filter(z => busKey(sejNom(z)).includes(k)).sort((a, b) => b.du.localeCompare(a.du))[0];
  if (!x) return null;
  return Object.assign({}, R, { from: new Date(x.du + "T00:00:00"), to: new Date(x.au + "T23:59:59"), ch: "", kw: [], plabel: "", what: R.what || "déplacement " + sejNom(x), dep: x.id });
}

/* ---------- lot 66 · une tâche confiée dont le titre est déjà l'appel au technicien (ou son retour, un compte rendu) :
   le rappel tombe à l'heure qu'il a fixée, pas 2 h après */
function lnEstSuivi(i){
  const k = busKey(i.title || ""), nom = busKey(i.pour || "").split(" ")[0];
  return (!!nom && k.includes(nom) && /\b(appeler|rappeler|joindre|telephoner)\b/.test(k)) || /\b(compte rendu|retour de|faire le point|point avec)\b/.test(k);
}

/* ======================================================================
   v155 : ce qui reste du Hub (retiré) : l'équipe, l'espace d'une conversation, les rappels nés d'un message
   ====================================================================== */
const hubLS = k => LS.get("copilote_hub_" + k, {}) || {};
function hubEquipe(){ const t = SPACE === "pro" ? CFG.team : (CFG.sp && CFG.sp.pro && CFG.sp.pro.team); return [...new Set(String(t || "").split(/[,;\n]/).map(x => x.trim()).filter(Boolean))]; }
function hubEspace(c){
  const S = hubLS("sp"), o = S[c.id] || S["n:" + repN(c.nom)]; if (o === "pro" || o === "perso") return o;   // lot 69 : aussi par personne
  const p = repN(c.nom).split(" ")[0];
  if (p && hubEquipe().some(n => repN(n).split(" ")[0] === p)) return "pro";
  try { const k = knownContact(c.nom || "", ""); if (k && k.sp) return k.sp; } catch (e) {}
  return "perso";
}
/* ---------- les rappels et tâches nés d'un message : au lieu (en arrivant chez moi), confiés à un technicien ---------- */
{ const f = repNoter; repNoter = function(o){
    if (!o || !o.titre || !(o.lieu || o.pour || o.sp)) return f.apply(this, arguments);
    let sp = o.sp === "pro" || o.sp === "perso" ? o.sp : null;
    if (!sp) { try { const kc = knownContact(o.nom || "", ""); sp = kc && kc.sp; } catch (e) {} }
    if (o.pour) sp = "pro";
    sp = sp || "perso";
    if (o.lieu) {
      const l = jvLieu(o.lieu);
      if (l) { jvAddTask({ t: String(o.titre).slice(0, 120), sp, lieuId: l.id, lieu: l.g.nom }); try { render(); toast("rappel en arrivant : " + o.titre); } catch (e) {} return true; }
      try { toast("« maison » n'est pas encore dans vos lieux : rappel pour ce soir"); } catch (e) {}
      o = Object.assign({}, o, { lieu: null, date: today(), heure: "19:00" });
    }
    const st = spaceState(sp);
    const it = { id: uid(), created: Date.now(), done: false, doneAt: null, src: "messages", raw: String(o.source || "").slice(0, 400), title: String(o.titre).slice(0, 120), cat: "tache", ch: "", u: 2,
      due: /^\d{4}-\d{2}-\d{2}$/.test(o.date || "") ? o.date : today(), time: /^\d{1,2}:\d{2}$/.test(o.heure || "") ? String(o.heure).padStart(5, "0") : null, note: "" };
    if (o.pour) it.pour = String(o.pour).slice(0, 40);
    st.items.unshift(it); putSpace(sp, st);
    try { render(); toast(o.pour ? `confié à ${o.pour} · en surveillance` : "noté : " + o.titre); } catch (e) {}
    return true;
  }; }
window.NESTOR_REP.equipe = () => hubEquipe();
window.NESTOR_REP.espace = id => { const c = (REP.convs || []).find(x => x.id === id); return c ? hubEspace(c) : "perso"; };
/* ======================================================================
   lot 70 · le tiroir à l'ouverture de l'appli : Android agrandit la fenêtre (passage sous la barre d'état et la barre
   de navigation) et le tiroir restait une demi-seconde à son ancienne hauteur, au milieu de l'écran.
   Il reste caché jusqu'à ce que l'écran soit stable, puis apparaît en fondu ; s'il change encore de taille, il se recale aussitôt.
   ====================================================================== */
function tirRecale(){
  const t = $("tiroir"); if (!t || document.body.classList.contains("tiroir-ouvert") || TIR.y0 != null) return;
  document.body.classList.add("tirFige");
  const tr = t.style.transform; t.style.transform = "translateY(0)"; void t.offsetHeight; t.style.transform = tr; void t.offsetHeight;
  requestAnimationFrame(() => requestAnimationFrame(() => document.body.classList.remove("tirFige")));
}
{ const t0 = Date.now(); let dern = t0, fini = false;
  const montre = () => { if (fini) return; fini = true; tirRecale(); document.body.classList.remove("tirCache"); };
  const verifie = () => { if (fini) return; const n = Date.now(); if (n - t0 > 2500 || (n - t0 > 700 && n - dern > 450)) montre(); else setTimeout(verifie, 100); };
  const bouge = () => { dern = Date.now(); };
  window.addEventListener("resize", bouge);
  if (window.visualViewport) window.visualViewport.addEventListener("resize", bouge);
  setTimeout(verifie, 100);
}
window.addEventListener("resize", tirRecale);
if (window.visualViewport) window.visualViewport.addEventListener("resize", tirRecale);


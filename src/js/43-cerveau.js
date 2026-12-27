/* ---------- le cerveau du fond d'écran (27/12/2026) ----------
   Un neurone = une personne ou un chantier : ses proches, les contacts qu'il a confirmés, ses chantiers.
   Les messages, mails et appels épaississent le chemin ; sans nouvelles il pâlit, sans disparaître.
   Un inconnu n'entre qu'après des échanges sur 3 jours différents, et seulement s'il dit oui.
   Seuls le nom et l'heure de l'échange servent : aucun message n'est lu. Le fond d'écran ne reçoit que des nombres. */
const CVB_APPS = /whatsapp|messages|sms|texto|mail|gmail|outlook|snapchat|messenger|signal|telegram|teams/i;
const cvbLit = () => Object.assign({ c: {}, cand: {}, non: [], vu: 0 }, LS.get("copilote_cerveau", {}));
const cvbEcrit = x => LS.set("copilote_cerveau", x);
const cvbNum = id => { let h = 2166136261; for (let i = 0; i < id.length; i++) h = Math.imul(h ^ id.charCodeAt(i), 16777619); return h >>> 0; };
/* un nom de personne, pas un numéro, un groupe ni un service automatique */
function cvbPersonne(n){
  const s = String(n || "").trim();
  return s.length >= 3 && s.length <= 40 && !/[\d:@!?()]/.test(s) && s.split(/\s+/).length <= 4
    && !/\b(livraison|colis|chronopost|colissimo|amazon|banque|service|info|support|no.?reply|notification|groupe|equipe|team|securite|alerte|code)\b/i.test(cvNorm(s));
}
function cvbEchange(x, nom, at){
  const k = busKey(nom); if (!k || x.non.includes(k)) return;
  const p = MEM.key ? jvProcheTrouve(nom) : null, id = p ? "p:" + p.id : k;
  let c = x.c[id];
  if (!c && p) c = x.c[id] = { n: 0, t: 0 };
  if (c) { if (at - c.t > 36e5) { c.n = Math.min(8, c.n + 1); c.t = at; } return; }
  if (!MEM.key || !cvbPersonne(nom)) return;   // mémoire fermée : on ne sait pas encore si c'est un proche
  const d = x.cand[k] || (x.cand[k] = { nom: String(nom).trim(), jours: [], t: 0 }), j = ymd(new Date(at));
  if (!d.jours.includes(j)) d.jours = d.jours.concat(j).slice(-3);
  d.t = Math.max(d.t, at);
}
function cvbVoit(evs){
  const x = cvbLit();
  for (const e of evs) if (e.kind !== "call" && (CVB_APPS.test(e.app || "") || e.kind === "sms" || e.kind === "chat")) cvbEchange(x, e.who, +new Date(e.at) || Date.now());
  const vieux = Date.now() - 45 * 864e5;
  for (const k in x.cand) if (x.cand[k].t < vieux) delete x.cand[k];
  cvbEcrit(x);
}
/* les appels décrochés (le téléphone les garde deux jours) */
async function cvbAppels(){
  if (!NATIVE || !MEM.key) return;
  const r = await tn("vecu"); if (!r || !r.ok) return;
  const x = cvbLit();
  for (const v of r.l || []) if (v && v.k === "appel" && v.s > x.vu && v.t) { cvbEchange(x, v.t, v.s); x.vu = v.s; }
  cvbEcrit(x); fondSync();
}
const cvbEnAttente = () => Object.entries(cvbLit().cand).filter(([, d]) => d.jours.length >= 3).sort((a, b) => b[1].t - a[1].t).slice(0, 5);
function cvbChoix(k, sp){
  const x = cvbLit(), d = x.cand[k]; delete x.cand[k];
  if (!sp) x.non = x.non.concat(k).slice(-200);
  else x.c[k] = { nom: d ? d.nom : k, sp, n: 3, t: Date.now() };
  cvbEcrit(x); cvbPeint(); fondSync();
}
function cvbPeint(){
  const box = $("cvbBox"); if (!box) return;
  const L = cvbEnAttente();
  box.innerHTML = L.length ? `<p class="small">À faire entrer dans le cerveau ?</p>` + L.map(([k, d]) => `<div class="foot" style="margin-top:6px"><div class="l" style="flex-wrap:wrap;gap:12px"><span>${esc(d.nom)}</span><button data-cvb="${esc(k)}" data-sp="pro">pro</button><button data-cvb="${esc(k)}" data-sp="perso">perso</button><button data-cvb="${esc(k)}" data-sp="">non</button></div></div>`).join("") : "";
  box.querySelectorAll("[data-cvb]").forEach(b => b.onclick = () => cvbChoix(b.dataset.cvb, b.dataset.sp));
}
/* les neurones : [numéro, force 20-100, 0 pro / 1 perso, numéros reliés…]. null tant que la mémoire n'est pas ouverte. */
function fondCerveau(){
  try {
    if (!MEM.key || !MEM.items.size) return null;
    const x = cvbLit(), now = Date.now();
    const force = c => Math.round(20 + (c && c.t ? Math.min(80, Math.min(8, c.n) * 10 * Math.exp(-(now - c.t) / 864e5 / 90)) : 0));
    // un collègue ou un client enregistré comme proche reste côté pro
    const pro = pe => /collegue|collaborat|technicien|commercial|ingenieur|client|chef|patron|directeur|responsable|fournisseur|travail|\bpro\b|boulot/.test(fiKey((pe.lien || "") + " " + (pe.cat || "")))
      || (knownContact(pe.nom, "") || {}).sp === "pro";
    const gens = jvProches().map(i => ({ id: "p:" + i.id, nom: i.pe.nom, sp: pro(i.pe) ? 0 : 1, f: force(x.c["p:" + i.id]) }))
      .concat(Object.entries(x.c).filter(([k]) => !k.startsWith("p:")).map(([k, c]) => ({ id: k, nom: c.nom, sp: c.sp === "perso" ? 1 : 0, f: force(c) })));
    const taches = (spaceState("pro").items || []).filter(i => i.ch).map(i => ({ ch: fiKey(i.ch), t: " " + fiKey(i.title + " " + (i.note || "") + " " + (i.pour || "")) + " " }));
    const chantiers = fiches().filter(f => f.ty === "chantier").map(f => {
      const k = fiKey(f.nom), avec = gens.filter(g => { const p = fiKey(g.nom).split(" ")[0]; return p.length >= 3 && taches.some(t => t.ch === k && t.t.includes(" " + p + " ")); });
      return { id: f.id, sp: 0, avec, f: avec.length ? Math.round(avec.reduce((s, g) => s + g.f, 0) / avec.length) : 20 };
    });
    return gens.concat(chantiers).slice(0, 150).map(o => [cvbNum(o.id), o.f, o.sp, ...(o.avec || []).map(g => cvbNum(g.id))]);
  } catch (e) { return null; }
}
/* « X, c'est un contact important » */
JV_PROCHE_TOOLS.push({ name: "cerveau_contact", description: "Fait entrer une personne dans le cerveau du fond d'écran quand il dit que c'est un contact important ou une nouvelle relation (« retiens ce contact, c'est important »).",
  input_schema: { type: "object", properties: { nom: { type: "string" }, sphere: { type: "string", enum: ["pro", "perso"] } }, required: ["nom", "sphere"] } });
JV_LOCAL.cerveau_contact = async x => {
  const nom = String((x && x.nom) || "").trim().slice(0, 40), k = busKey(nom); if (!k) return { erreur: "nom vide" };
  const s = cvbLit(); s.non = s.non.filter(n => n !== k); delete s.cand[k];
  s.c[k] = { nom, sp: x.sphere === "perso" ? "perso" : "pro", n: 3, t: Date.now() }; cvbEcrit(s); fondSync();
  return { ok: true, contact: nom };
};
{ const f = paintFond; paintFond = async function(){ cvbPeint(); return f.apply(this, arguments); }; }
if (NATIVE) {
  setTimeout(cvbAppels, 9000); setInterval(cvbAppels, 10 * 60e3);
  setTimeout(() => {   // une fois par jour au plus : des contacts attendent sa réponse
    const L = cvbEnAttente(); if (!L.length || LS.get("copilote_cvb_dit", "") === today()) return;
    LS.set("copilote_cvb_dit", today());
    toast(L.length > 1 ? `${L.length} contacts pour ton cerveau ?` : `${L[0][1].nom} dans ton cerveau ?`, "voir", () => show("menu"), 7000);
  }, 20000);
}

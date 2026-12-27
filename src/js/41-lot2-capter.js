/* ===================================================================================================
   lot 2 · capter : le débrief après un appel, « note ça », « Pourquoi ? ».
   =================================================================================================== */

/* le dernier appel du journal du téléphone qui répond à garde(), jamais un nom venu d'un lien */
async function l2Appel(garde){
  if (!filNV43()) return null;
  try { const r = await tn("vecu"); return ((r && r.l) || []).filter(v => v.k === "appel" && garde(v)).pop() || null; } catch (e) { return null; }
}
function l2Qui(v){
  const raw = v && v.t && !isNumLike(v.t) ? v.t : "", kc = raw ? knownContact(raw) : null;
  return { who: (kc && kc.name) || raw, sp: (kc && kc.sp) || SPACE };
}

/* ---------- A. la notification « Débrief ? » touchée : il écoute, et range avec la personne ---------- */
async function l2Debrief(t){
  DEBRIEF_AT = Date.now();
  const v = await l2Appel(x => x.e === t && Date.now() - x.e < 35 * 60e3);
  if (!v || FOC) return;
  const { who, sp } = l2Qui(v), f = who ? norm(who).split(" ")[0] : "";
  const task = f ? spaceState(sp).items.find(i => !i.done && i.cat === "appel" && norm(i.title).includes(f)) : null;
  const cr = { id: task ? task.id : null, title: task ? task.title : "", who, sp };
  hide();
  for (let k = 0; k < 8; k++) {
    await new Promise(r => setTimeout(r, k ? 400 : 800));
    if (listening) { LISTEN_OPTS.cr = cr; break; }   // l'écoute à l'ouverture était déjà partie : elle devient le débrief
    startListen({ cr, auto: true, noSpeech: 10000 });
    if (listening) break;
  }
  toast(who ? `débrief avec ${who} · un truc à retenir ?` : "débrief · un truc à retenir ?", "", null, 5000);
}
{ const c = $("debriefChk"); if (c) { c.checked = CFG.debrief !== false; c.onchange = () => { CFG.debrief = c.checked; saveCfg(); filMomentsPlanifie(); }; } }
{ const f = lecRegPeint; lecRegPeint = async function(){ const r = await f.apply(this, arguments); try { $("debriefChk").checked = CFG.debrief !== false; } catch (e) {} return r; }; }

/* ---------- B. « note ça … » : rangé tout de suite, sans conversation ni IA ---------- */
const L2_NOTE_RX = /^\s*(?:nestor[\s,]+)?notes?(?:[ -][çc]a(?![a-zà-ÿ])|-le(?![a-zà-ÿ])| le(?=\s*(?:[,:.!]|$)))[\s,:.!-]*/i;
async function l2Note(reste, src, texte){
  if (!reste) { idle(); toast("dis « note ça », puis ce que tu veux garder", "", null, 5000); return true; }
  const lu = localParse(reste), w = parseWhen(reste);
  const it = lu.length === 1 ? lu[0] : { title: cleanTitle(reste), cat: "remarque", ch: "", u: 1, due: w.due || null, time: w.time || null, note: "" };
  const v = await l2Appel(x => Date.now() - x.e < 15 * 60e3), who = v ? l2Qui(v).who : "";
  if (who) { it.avec = who; it.note = [it.note, "après ton appel avec " + who].filter(Boolean).join(" · "); }
  return captureFin(texte, src, undefined, undefined, [it], { n: 0, done: [], undo: [] }, true, false);
}
{ const f = capture; capture = function(text, src, kind, ctx){
    const t = String(text || "").trim(), m = !kind && !(ctx && (ctx.cr || ctx.reprise || ctx.fond || ctx.muet)) && (src === "voix" || src === "texte") && !cvVisible() && L2_NOTE_RX.exec(t);
    if (!m) return f.apply(this, arguments);
    jourAligne();
    return l2Note(t.slice(m[0].length).trim(), src, t);
  }; }

/* ---------- C. « Pourquoi ? » : d'où ça vient, dit avec ce qui est déjà gardé, sans IA ---------- */
function l2Quand(t){
  if (!t) return "";
  const d = new Date(t), j = Math.round((new Date(today() + "T12:00") - new Date(ymd(d) + "T12:00")) / 864e5);
  const jour = j === 0 ? "aujourd'hui" : j === 1 ? "hier" : j > 1 && j < 7 ? d.toLocaleDateString("fr-FR", { weekday: "long" }) : "le " + d.toLocaleDateString("fr-FR", { day: "numeric", month: "long" });
  return `${jour} à ${pad(d.getHours())}h${pad(d.getMinutes())}`;
}
const l2Cite = s => { s = String(s || "").replace(/\s+/g, " ").trim(); return s ? ` : « ${s.length > 220 ? s.slice(0, 220) + "…" : s} »` : "."; };
function l2Pourquoi(it){
  const s = it.src || "", raw = String(it.raw || ""), q = l2Quand(it.created), de = it.convNom || (it.mail && it.mail.to) || "";
  if (s === "compte rendu") return `Débrief de ton appel${it.avec ? " avec " + it.avec : ""}, ${q}${l2Cite(raw)}`;
  if (/^appel manqué/.test(raw)) return `${raw.replace(/^appel manqué/, "Appel manqué de")}, noté ${q}${it.note ? " (" + it.note + ")" : ""}.`;
  if (s === "lecteur") return `Tiré d'un message${it.convApp ? " " + it.convApp : ""}${de ? " de " + de : ""}, ${q}${l2Cite(raw)}`;
  if (s === "téléphone" || s === "mail") {
    /* le tri d'une série : raw contient tous les messages lus ensemble, on ne cite que celui de la personne */
    const L = raw.split(/\n\n(?=\[)/), f = norm(de).split(" ")[0], B = L.length > 1 && f ? L.filter(b => norm(b.split("\n")[0]).includes(f)) : L;
    const quoi = s === "mail" ? "mail" : "message";
    if (B.length !== 1) return `Tiré d'une série de ${L.length} ${quoi}s lus ensemble ${q} ; je ne sais pas lequel.`;
    const m = /^\[([^\]]+)\] De : (.+?)(?: \([^)]*\))? — [^\n]*\n([\s\S]*)$/.exec(B[0]);
    if (m) return `Tiré d'un message ${m[1] === "WHATSAPP" ? "WhatsApp" : m[1] === "SMS" ? "SMS" : m[1].toLowerCase()} de ${m[2]}, ${q}${l2Cite(m[3])}`;
    return `Tiré d'un ${quoi}${de ? " de " + de : ""}, ${q}${l2Cite(B[0])}`;
  }
  if (s === "messages") return `Tiré d'un message, ${q}${l2Cite(raw)}`;
  if (s === "voix" || s === "rond" || s === "conversation (voix)") return `Dicté ${q}${it.avec ? ", après ton appel avec " + it.avec : ""}${l2Cite(raw)}`;
  if (s === "texte" || s === "rond (tapé)" || s === "conversation") return `Écrit par toi ${q}${l2Cite(raw)}`;
  if (s === "partage" || s === "presse-papier") return `${s === "partage" ? "Partagé vers Nestor" : "Collé dans Nestor"} ${q}${l2Cite(raw)}`;
  const autre = { jarvis: "Ajouté par Nestor pendant une de vos conversations", "réservation": "Tiré d'un mail de réservation", planning: "Ajouté depuis le planning chantiers", "découpe": "Une étape découpée d'une tâche plus grosse" }[s];
  return autre ? `${autre}, ${q}.` : `Je ne sais pas d'où ça vient${q ? " ; c'est noté depuis " + q : ""}.`;
}
$("ePq").onclick = () => { const p = $("ePqTxt"); if (!cur) return; p.textContent = l2Pourquoi(cur); p.hidden = !p.hidden; };
{ const f = openEdit; openEdit = function(it){ const r = f.apply(this, arguments); $("ePqTxt").hidden = true; return r; }; }
/* les propositions de la pile « à vérifier » */
{ const f = lecPilePeint; lecPilePeint = function(){
    const r = f.apply(this, arguments);
    $("lecL").querySelectorAll(".lecC").forEach(c => c.insertAdjacentHTML("beforeend", `<button class="pq" data-pq>Pourquoi ?</button><p class="small" hidden></p>`));
    return r;
  }; }
document.addEventListener("click", e => {
  const b = e.target.closest && e.target.closest("[data-pq]"); if (!b) return;
  const p = LEC.pile.find(x => x.id === b.closest("[data-id]").dataset.id), o = b.nextElementSibling; if (!p) return;
  o.textContent = `Proposé à partir d'un message${p.app ? " " + p.app : ""}${p.nom ? " de " + p.nom : ""}${l2Cite(p.x)}${p.raison ? " Ce que j'ai compris : " + p.raison : ""}`;
  o.hidden = !o.hidden;
});

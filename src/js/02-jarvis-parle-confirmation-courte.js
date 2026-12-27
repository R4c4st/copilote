/* ===== Jarvis parle : confirmation courte, puis il réécoute quelques secondes pour une correction ===== */
let HANDS_FREE = false, FOLLOW = 0;
const shouldSpeak = () => (NATIVE || "speechSynthesis" in window) && (CFG.vSay === "1" || (CFG.vSay !== "0" && HANDS_FREE));
const lc = t => (t || "").charAt(0).toLowerCase() + (t || "").slice(1);
function sayWhen(i){
  const b = bucket(i), tm = i.time ? " à " + (i.time.endsWith(":00") ? i.time.slice(0, 2).replace(/^0/, "") + " heures" : i.time.replace(":", " h ").replace(/^0/, "")) : "";
  if (b === "now") return i.u === 3 ? "tout de suite" : "maintenant";
  if (b === "matin") return "ce matin" + tm;
  if (b === "aprem") return "cet après-midi" + tm;
  if (b === "soir") return "ce soir" + tm;
  if (b === "today") return "aujourd'hui";
  if (b === "demain") return "demain" + tm;
  if (i.due) { const d = new Date(i.due + "T12:00"); return WD[d.getDay()] + " " + d.getDate() + tm; }
  return "";
}
function sayBack(added, U, viaAI){
  const tk = added.filter(a => !isMemo(a) && !isList(a)), shop = added.filter(isList), mem = added.filter(isMemo);
  const out = []; let m = false; const M = () => m ? "" : (m = true, tuV());   // son prénom une seule fois, à la première phrase
  if (U.done.length) out.push(U.done.length === 1 ? "C'est réglé" + M() + " : " + lc(U.done[0].title) + "." : U.done.length + " choses réglées" + M() + ".");
  const other = U.n - U.done.length;
  if (other && !tk.length) out.push(other === 1 ? "Corrigé" + M() + "." : other + " corrections faites" + M() + ".");
  if (tk.length === 1) { const w = sayWhen(tk[0]); out.push("Noté" + M() + " : " + lc(tk[0].title) + (w ? ", " + w : "") + "."); }
  else if (tk.length > 1) out.push(tk.length + " choses notées" + M() + " : " + tk.slice(0, 3).map(i => lc(i.title)).join(", ") + (tk.length > 3 ? ", et le reste" : "") + ".");
  if (shop.length) out.push(shop.length === 1 ? shop[0].title + " sur la liste." : shop.length + " articles sur la liste.");
  if (mem.length) out.push(mem.length === 1 ? "Mémo pris." : mem.length + " mémos pris.");
  return out.join(" ") || (viaAI ? "Rien à noter là-dedans." : "J'ai bien peur de ne pas avoir compris. Pourrais-tu répéter ?");
}
function speak(t, then){
  let fired = false; const done = () => { if (fired) return; fired = true; then && then(); };
  try {
    if (!t) return done();
    if (NATIVE) { TN.speak({ text: t, rate: +CFG.jvRate || 1.05, pitch: +CFG.jvPitch || 1, voice: CFG.jvVoix || "" }).then(done, done); setTimeout(done, 4000 + t.length * 90); return; }
    if (!("speechSynthesis" in window)) return done();
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(t); u.lang = "fr-FR"; u.rate = +CFG.jvRate || 1.07; u.pitch = +CFG.jvPitch || 1;
    const v = speechSynthesis.getVoices().filter(v => /^fr[-_]FR/i.test(v.lang)); if (v.length) u.voice = v.find(x => x.name === CFG.jvVoix) || v.find(x => /google/i.test(x.name)) || v[0];
    u.onend = done; u.onerror = done; setTimeout(done, 2500 + t.length * 85);
    speechSynthesis.speak(u);
  } catch (e) { done(); }
}
function speakThenFollow(t){
  speak(t, () => {
    if (!HANDS_FREE || FOLLOW >= 2 || !micAwake() || listening || typing || document.querySelector(".sheet.show")) return;
    FOLLOW++; startListen({ follow: true, keepHF: true, noSpeech: 5000 });
  });
}

/* ===== buckets ===== */
function bucket(i){
  const t = today(), tm = ymd(addDays(1)), wk = ymd(addDays(6));
  if (i.due && i.due < t) return "now";
  if (i.due === t) {
    if (!i.time) return i.u === 3 ? "now" : "today";
    if (i.time <= nowHM()) return "now";
    const h = +i.time.slice(0, 2); return h < 12 ? "matin" : h < 17 ? "aprem" : "soir";
  }
  if (!i.due) return i.u === 3 ? "now" : i.u === 2 ? "semaine" : "tard";
  if (i.due === tm) return "demain";
  if (i.due <= wk) return "semaine";
  return "tard";
}
function whenLabel(i){
  const b = bucket(i), parts = [];
  if (i.mail) parts.push(i.cat === "message" && !i.mail.body ? IC.rep + " " + viaName(i.mail.via) : (i.cat === "message" ? IC.mail + " " + viaName(i.mail.via) + " prêt" : IC.mail + " mail prêt") + (i.mail.to ? " pour " + i.mail.to : ""));
  if (i.ch) parts.push(i.ch);
  if (i.mail || isList(i)) {} else if (!["remarque", "chantier", "tache"].includes(i.cat) && CATS[i.cat]) parts.push(CATS[i.cat]);
  if (i.time && ["now","matin","aprem","soir","demain"].includes(b)) parts.push(i.time.replace(":", "h"));
  if (i.due && (b === "semaine" || b === "tard")) { const d = new Date(i.due + "T12:00"); parts.push(WD[d.getDay()] + " " + d.getDate()); }
  if (i.due && i.due < today()) parts.push("en retard");
  if (i.inCal || i.gId) parts.push(IC.cal + " agenda");
  if (i.rec) parts.push("↻ " + REC[i.rec]);
  if ((i.ppN || 0) >= 3) parts.push("reportée " + i.ppN + " fois");
  if (i.note) parts.push(i.note.split("\n").pop());
  return parts.join(" · ");
}

/* ===== render ===== */
let showDone = false, showFar = false, showListe = false;   // la liste reste repliée tant qu'on ne la touche pas
const FAR = ["semaine", "tard"];
const sortIn = (a, b) => (b.u - a.u) || ((a.due || "9") + (a.time || "99")).localeCompare((b.due || "9") + (b.time || "99")) || (b.created - a.created);
function actLabel(i){ return i.cat === "rdv" && gOn() ? "ouvrir" : i.cat === "rdv" && !i.inCal ? "agenda" : isList(i) ? "pris" : i.cat === "message" && i.mail && i.mail.via && i.mail.via !== "sms" ? viaName(i.mail.via) : i.cat === "message" && i.mail && !i.mail.body ? "répondre" : i.cat === "appel" ? "appeler" : i.mail ? "envoyer" : (i.cat === "mail" || i.cat === "message") ? "rédiger" : "ouvrir"; }
function itHTML(i, fresh, nosw){
  const row = `<div class="it u${i.u}${i.done ? " done" : ""}" data-id="${i.id}"${fresh ? ' style="opacity:0;transform:translateY(8px)"' : ""}>
    <button class="dot" data-a="done" aria-label="réglé"></button>
    <div class="tx" data-a="edit"><div class="tt">${esc(i.title)}</div>${whenLabel(i) ? `<div class="sub">${richText(whenLabel(i))}</div>` : ""}</div></div>`;
  if (nosw || i.done) return row;
  return `<div class="sw"><div class="swbg"><span class="r">${esc(actLabel(i))} →</span><span class="l">← supprimer</span></div>${row}</div>`;
}
/* l'accueil : les compteurs et l'aperçu ne montrent que la journée */
const APERCU = ["now", "matin", "aprem", "soir", "today"], APERCU_MAX = 3;
function render(fresh){
  fresh = fresh || [];
  nettoieHeures(S);
  const d = new Date();
  $("date").textContent = WD[d.getDay()].slice(0, 3) + ". " + d.getDate() + " " + (MO[d.getMonth()].length > 4 ? MO[d.getMonth()].slice(0, 3) + "." : MO[d.getMonth()]);   // lot 82 : trois positions à côté, la date tient sur une ligne
  const open = S.items.filter(i => !i.done && !isList(i) && !isMemo(i)), shop = S.items.filter(i => !i.done && isList(i)).sort((a, b) => a.created - b.created);
  const memoN = S.items.filter(i => isMemo(i) && !(i.rb === "depense" && i.done)).length, fraisN = S.items.filter(i => isMemo(i) && i.rb === "depense" && !i.done).length;   // lot 64 : le nombre, pas la somme
  const doneT = S.items.filter(i => i.done && i.doneAt && ymd(new Date(i.doneAt)) === today()).sort((a, b) => b.doneAt - a.doneAt);
  let h = "";
  if (!open.length && !shop.length) h = `<p class="empty">${doneT.length ? "tout est réglé." : "rien en tête. touche le rond et parle."}</p>`;
  const farN = open.filter(i => FAR.includes(bucket(i))).length;
  if (fresh.some(id => { const i = S.items.find(x => x.id === id); return i && FAR.includes(bucket(i)); })) showFar = true;
  for (const [k, lab] of SLOTS) {
    if (k === "semaine" && farN) h += `<button class="farbar" id="farBar">${showFar ? "replier" : "plus loin"} · ${farN}</button><div class="far${showFar ? " show" : ""}">`;
    const arr = open.filter(i => bucket(i) === k).sort(k === "matin" || k === "aprem" || k === "soir" ? (a, b) => (a.time || "").localeCompare(b.time || "") || b.u - a.u : (a, b) => ((a.due || "9") + (a.time || "")).localeCompare((b.due || "9") + (b.time || "")) || sortIn(a, b));
    if (arr.length) h += `<section class="grp ${k}" id="g-${k}"><h3>${lab}</h3>${arr.map(i => itHTML(i, fresh.includes(i.id))).join("")}</section>`;
    if (k === "tard" && farN) h += `</div>`;
  }
  if (doneT.length) h += `<button class="donebar" id="doneBar" style="width:100%">${doneT.length} réglé${doneT.length > 1 ? "s" : ""} aujourd'hui${streak() > 1 ? " · " + streak() + " jours d'affilée" : ""}</button><div class="donelist${showDone ? " show" : ""}">${doneT.map(i => itHTML(i)).join("")}</div>`;
  if (SPACE === "perso" || jourVue()) h = colisSection() + h;
  if (shop.some(i => fresh.includes(i.id))) showListe = true;   // ce qu'on vient d'y ajouter se voit
  if (shop.length) h = `<section class="grp liste${showListe ? " ouverte" : ""}" id="g-liste"><button class="listebar" id="listeBar" aria-expanded="${showListe}">liste<span class="ap">${esc(shop.map(i => { const t = i.title.replace(/\s*\([^)]*\)/g, "").trim(); return t.charAt(0).toLowerCase() + t.slice(1); }).join(", "))}</span><span class="chev" aria-hidden="true">›</span></button><div class="listecorps">${shop.map(i => itHTML(i, fresh.includes(i.id))).join("")}</div></section>` + h;
  $("list").innerHTML = h;
  const GL = { now: "mnt", matin: "mat", aprem: "aprm", soir: "soir", today: "auj", demain: "dem", semaine: "sem", tard: "+tard" };
  $("glance").innerHTML = SLOTS.filter(([k]) => APERCU.includes(k)).map(([k]) => { const a = open.filter(i => bucket(i) === k); return a.length ? `<button class="gl${a.some(i => i.u === 3) ? " hot" : ""}" data-g="${k}"><b>${a.length}</b>${GL[k]}</button>` : ""; }).join("") + (shop.length ? `<button class="gl" data-g="liste"><b>${shop.length}</b>liste</button>` : "") + ((SPACE === "perso" || jourVue()) && colisOpen().length ? `<button class="gl${colisOpen().some(colisHot) ? " hot" : ""}" data-g="colis"><b>${colisOpen().length}</b>colis</button>` : "") + (memoN ? `<button class="gl" data-g="memos"><b>${fraisN || memoN}</b>${fraisN ? "frais" : "mem"}</button>` : "");
  $("glance").classList.toggle("serre", $("glance").children.length > 6);   // rare : au-delà de six, tout se resserre pour rester sur une ligne
  try { tiroirMaj(open, fresh); } catch (e) {}
  try { paintPoint(); } catch (e) { try { $("point").textContent = localPoint(); } catch (e2) {} }
  try { scheduleBrief(); } catch (e) {} try { refreshStars(); } catch (e) {} window.__nestorRendu = true; try { nuitMaj(); } catch (e) {} if (NATIVE) fondSync();
  if (fresh.length) requestAnimationFrame(() => requestAnimationFrame(() => document.querySelectorAll(".it[style]").forEach((e, n) => setTimeout(() => e.removeAttribute("style"), n * 70))));
  if (!listening && !typing) idleHint();
}
/* ===== accueil fixe : les prochaines choses sous la constellation, tout le reste dans le tiroir ===== */
const TIR_COURT = { now: "mnt", matin: "mat", aprem: "aprm", soir: "soir", today: "auj", demain: "dem", semaine: "sem", tard: "+tard" };
function tiroirMaj(open, fresh){
  fresh = fresh || [];
  // les prochaines choses : jusqu'à 3, dans l'ordre de la liste (maintenant, matin, après-midi, soir, aujourd'hui)
  const vus = [], parts = [];
  for (const [k, lab] of SLOTS) {
    if (!APERCU.includes(k) || vus.length >= APERCU_MAX) continue;
    const sec = $("g-" + k); if (!sec) continue;
    const ids = [...sec.querySelectorAll(".it[data-id]")].map(e => e.dataset.id).slice(0, APERCU_MAX - vus.length);
    const L = ids.map(id => S.items.find(i => i.id === id)).filter(Boolean); if (!L.length) continue;
    L.forEach(i => vus.push(i.id));
    parts.push(`<section class="grp ${k}"><h3>${lab}</h3>${L.map(i => itHTML(i, fresh.includes(i.id))).join("")}</section>`);
  }
  if (typeof cielJourOn === "function" && cielJourOn()) { vus.length = 0; parts.length = 0; }   // lot 80 : « Ensuite » quitte l'accueil
  else if (typeof filOn === "function" && filOn()) { vus.length = 0; parts.length = 0; const L = filEnsuite(open).slice(0, APERCU_MAX); L.forEach(i => vus.push(i.id)); if (L.length) parts.push(`<section class="grp ensuite"><h3>ensuite</h3>${L.map(i => itHTML(i, fresh.includes(i.id))).join("")}</section>`); }   // lot 77
  $("apercu").innerHTML = parts.join("");
  // le tiroir : combien il reste, par moment
  const reste = open.filter(i => !vus.includes(i.id)), par = {};
  reste.forEach(i => { const b = bucket(i); par[b] = (par[b] || 0) + 1; });
  const autre = !!document.querySelector("#list #g-liste, #list .colis, #list .cl, #doneBar");
  $("tiroir").classList.toggle("vide", !reste.length && !autre);
  $("tirTxt").textContent = reste.length ? `tout voir · ${reste.length} de plus` : "tout voir";
  const nC = document.querySelectorAll("#list #g-liste .it").length;
  $("tirRes").innerHTML = SLOTS.filter(([k]) => par[k]).map(([k]) => `<button class="t-g" data-g="${k}">${TIR_COURT[k]} ${par[k]}</button>`).concat(nC ? [`<button class="t-g" data-g="liste">liste ${nC}</button>`] : []).concat((() => { try { if (!filOn()) return []; const x = []; const c = SPACE === "perso" || jourVue() ? colisOpen().length : 0; if (c) x.push(`<button class="t-g" data-g="colis">${c} colis</button>`); const m = S.items.filter(i => isMemo(i) && !(i.rb === "depense" && i.done)).length; if (m) x.push(`<button class="t-g" data-g="memos">${m} mémo${m > 1 ? "s" : ""}</button>`); return x; } catch (e) { return []; } })()).join(" · ");
  requestAnimationFrame(tiroirAjuste);
}
/* sur un petit écran, l'aperçu rétrécit pour que le tiroir reste visible sans rien couper */
function tiroirAjuste(){
  const a = $("apercu"), t = $("tiroir"); if (!a || document.body.classList.contains("tiroir-ouvert")) return;
  if (TIR.y0 != null) return;
  const st = document.querySelector(".stage"), ring = $("ring");
  if (st) { st.style.height = ""; st.style.paddingTop = ""; } if (ring) ring.style.scale = "";
  const limite = t.classList.contains("vide") ? (window.innerHeight || 800) - 8 : t.getBoundingClientRect().top - 10;   // le haut du tiroir fermé, barre de navigation comprise
  const lignes = () => a.querySelectorAll(".grp > .sw, .grp > .it");
  const bas = () => { const r = lignes(); return r.length ? r[r.length - 1].getBoundingClientRect().bottom : 0; };
  // tant que ça déborde : d'abord la constellation cède un peu de place (jusqu’à un bon tiers), sinon on retire la dernière ligne
  const h0 = st ? st.offsetHeight : 0, cede = () => {
    if (!st || bas() <= limite) return bas() <= limite;
    const h = Math.floor(h0 - (bas() - limite) - 8); if (h < h0 * .64) return false;
    const f = h / h0; st.style.height = h + "px"; st.style.paddingTop = Math.round(56 * f) + "px"; if (ring) ring.style.scale = Math.max(.74, f).toFixed(3);
    if (bas() <= limite) return true;
    st.style.height = ""; st.style.paddingTop = ""; if (ring) ring.style.scale = ""; return false;
  };
  let n = 0;
  while (n++ < 6 && lignes().length && !cede()) {
    const rows = lignes(), last = rows[rows.length - 1], sec = last.closest(".grp");
    last.remove(); if (sec && !sec.querySelector(".it")) sec.remove();
  }
  if (!cede()) a.innerHTML = "";   // vraiment pas la place : rien plutôt qu'une ligne cachée sous le tiroir
}
function tiroirOuvre(groupe){
  if ($("tiroir").classList.contains("vide")) return;
  document.body.classList.add("tiroir-ouvert"); $("tiroir").style.transform = ""; $("tiroir").style.removeProperty("--tp");
  const c = $("tirCorps");
  if (groupe) { const s = $("g-" + groupe); if (s) setTimeout(() => c.scrollTo({ top: s.offsetTop - 8, behavior: "smooth" }), 60); }
  else c.scrollTop = 0;
}
function listeMontre(on){ showListe = !!on; const g = $("g-liste"); if (g) { g.classList.toggle("ouverte", showListe); const b = $("listeBar"); if (b) b.setAttribute("aria-expanded", showListe); } }
function tiroirFerme(){ listeMontre(false); document.body.classList.remove("tiroir-ouvert"); $("tiroir").style.transform = ""; $("tiroir").style.removeProperty("--tp"); setTimeout(tiroirAjuste, 450); }
$("tirTxt").onclick = () => { if (Date.now() - (TIR.fin || 0) < 350) return; document.body.classList.contains("tiroir-ouvert") ? tiroirFerme() : tiroirOuvre(); };
$("tirFond").onclick = tiroirFerme;
/* la poignée suit le doigt : vers le haut il s'ouvre, vers le bas il se referme */
const TIR = { y0: null, fin: 0 };
$("tirPoignee").addEventListener("pointerdown", e => { TIR.y0 = e.clientY; TIR.dy = 0; TIR.ouvert = document.body.classList.contains("tiroir-ouvert"); $("tiroir").style.transition = "none"; });   // pas de capture : un simple appui reste un clic sur le bouton touché, et le glissé est suivi sur toute la fenêtre
window.addEventListener("pointermove", e => {
  if (TIR.y0 == null) return;
  TIR.dy = e.clientY - TIR.y0; const t = $("tiroir"), H = t.offsetHeight, ferme = H - 82;
  const base = TIR.ouvert ? 0 : ferme, y = Math.max(0, Math.min(ferme, base + TIR.dy));
  if (Math.abs(TIR.dy) > 6) { t.style.transform = `translateY(${y}px)`; t.classList.add("glisse"); t.style.setProperty("--tp", (1 - y / ferme).toFixed(3)); }
});
const tirLache = () => {
  if (TIR.y0 == null) return;
  const t = $("tiroir"), dy = TIR.dy || 0; TIR.y0 = null; t.style.transition = ""; t.classList.remove("glisse"); t.style.removeProperty("--tp");
  if (Math.abs(dy) < 8) { t.style.transform = ""; return; }   // un simple appui : le bouton s'en occupe
  TIR.fin = Date.now();
  if (TIR.ouvert ? dy > 70 : dy < -50) TIR.ouvert ? tiroirFerme() : tiroirOuvre(); else t.style.transform = "";
};
window.addEventListener("pointerup", tirLache); window.addEventListener("pointercancel", tirLache);
let tirRz = null; window.addEventListener("resize", () => { clearTimeout(tirRz); tirRz = setTimeout(() => { try { if (!typing && !listening && !document.body.classList.contains("tiroir-ouvert")) render(); } catch (e) {} }, 300); });
function idleHint(){
  const open = S.items.filter(i => !i.done && !isMemo(i)), now = open.filter(i => bucket(i) === "now").length;
  const n = STARS.length;
  hint($("cielJour") ? "" : now ? `${now} chose${now > 1 ? "s" : ""} maintenant` : n && isConst() ? `${n} étoile${n > 1 ? "s" : ""} allumée${n > 1 ? "s" : ""} cette semaine` : "");
}
function streak(){
  const set = new Set(S.doneDays); let n = 0, d = new Date();
  if (!set.has(ymd(d))) d = addDays(-1);
  while (set.has(ymd(d))) { n++; d = addDays(-1, d); }
  return n;
}

/* ===== le point ===== */
const halfDay = () => today() + (new Date().getHours() < 12 ? "am" : "pm");
const openSig = () => halfDay() + "|" + S.items.filter(i => !i.done && !isMemo(i)).map(i => i.id + i.u + (i.due || "") + (i.time || "")).join(",");
/* la phrase du jour : une ligne qui résume, sans recopier les tâches (elles s'affichent juste en dessous) */
const NB_F = ["aucune", "une", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix"];
/* lot 65 : les comptes viennent de Nestor, jamais du modèle. Haiku ne fait que tourner la phrase ; elle n'est gardée
   que si elle dit exactement les mêmes nombres (sinon la phrase de Nestor reste). Plus de réflexion à voix haute affichée. */
const hhFr = t => t ? String(t).replace(/^0/, "").replace(":", "h").replace(/h00$/, "h") : "";
function pointFaits(){
  const open = S.items.filter(i => !i.done && !isMemo(i) && !isList(i)), auj = today(), h = nowHM();
  const jour = open.filter(i => APERCU.includes(bucket(i))), enRetard = i => !!(i.due && i.due < auj), avenir = i => !!(i.time && i.due === auj && i.time > h);
  const heures = L => L.map(i => i.time).sort()[0] || "";
  return { total: open.length, n: jour.length, retard: jour.filter(enRetard).length, urg: jour.filter(i => +i.u >= 3 && !enRetard(i)).length,
    rdv: heures(jour.filter(i => i.cat === "rdv" && avenir(i))), premier: heures(jour.filter(avenir)),
    seulHeures: jour.length > 0 && jour.every(avenir), dem: open.filter(i => bucket(i) === "demain").length,
    demPremier: heures(open.filter(i => bucket(i) === "demain" && i.time)) };   // lot 73 : « demain dès 9h »
}
function localPoint(){
  const F = pointFaits(); if (!F.total) return "";
  const nb = k => k <= 10 ? NB_F[k] : String(k), s = k => k > 1 ? "s" : "";
  if (!F.n) return F.dem ? `Rien aujourd'hui, ${nb(F.dem)} chose${s(F.dem)} demain.` : "Journée dégagée.";
  if (F.retard === F.n) return `${nb(F.n).charAt(0).toUpperCase() + nb(F.n).slice(1)} chose${s(F.n)} en retard.`;
  let t = F.n === 1 ? "Une seule chose aujourd'hui" : `${nb(F.n).charAt(0).toUpperCase() + nb(F.n).slice(1)} choses aujourd'hui`;
  if (F.n === 1) { if (F.urg) t += ", urgente"; }
  else { const plus = []; if (F.retard) plus.push(`${nb(F.retard)} en retard`); if (F.urg) plus.push(`${nb(F.urg)} urgente${s(F.urg)}`); if (plus.length) t += ", dont " + plus.join(" et "); }
  if (F.seulHeures) t += F.n === 1 ? `, à ${hhFr(F.premier)}` : `, dès ${hhFr(F.premier)}`;
  else if (F.rdv) t += `, premier rendez-vous à ${hhFr(F.rdv)}`;
  return t + ".";
}
/* la phrase de Haiku ne passe que si : une phrase courte, aucun signe de réflexion, aucun nombre qui ne soit pas dans les faits,
   le bon nombre devant « en retard » et « urgente(s) », pas de retard, d'urgence ou de rendez-vous inventés */
const PT_NB = { zero: 0, un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, six: 6, sept: 7, huit: 8, neuf: 9, dix: 10, onze: 11, douze: 12, treize: 13, quatorze: 14, quinze: 15, seize: 16, vingt: 20 };
function pointValide(t, F){
  const no = r => { pointValide.raison = r; return false; }; pointValide.raison = "";
  t = String(t || "").trim();
  if (!t || /\n/.test(t) || t.length > 120 || t.split(/\s+/).length > 16) return no(!t ? "vide" : "trop longue");
  if (/[;,:\-–—(]$/.test(t)) return no("inachevée (finit par « " + t.slice(-1) + " »)");   // v147 : seule une phrase coupée est écartée pour sa fin
  if (/hmm|corrig|je dois|en fait|\battend(s|ez|ons)\b|recompt|erreur|[?«»"]/i.test(t)) return no("hésitation ou signe interdit");   // lot 73 : « t'attendent », « attendra » ne sont pas des hésitations
  const k = " " + busKey(t).replace(/dix[ -]sept/g, "17").replace(/dix[ -]huit/g, "18").replace(/dix[ -]neuf/g, "19") + " ";
  const ok = new Set([0, F.n, F.retard, F.urg, F.dem, F.total]);
  [F.rdv, F.premier, F.demPremier].filter(Boolean).map(String).forEach(x => { ok.add(+x.slice(0, 2)); ok.add(+x.slice(3, 5)); });
  const vus = [...k.matchAll(/\d+/g)].map(m => +m[0]);
  for (const w of k.split(/[^a-z0-9]+/)) if (w in PT_NB && w !== "un" && w !== "une") vus.push(PT_NB[w]);
  if (vus.some(v => !ok.has(v))) return no("nombre qui n'est pas dans les faits");
  if (F.n > 1 && !vus.includes(F.n)) return no("le nombre de choses manque");
  const W = k.trim().split(/\s+/);
  const nAvant = mot => { const i = W.findIndex(w => w.startsWith(mot)); if (i < 0) return null;
    for (const j of [i - 1, i - 2, i - 3]) { const w = W[j]; if (!w) continue; if (/^\d+$/.test(w)) return +w; if (w in PT_NB) return PT_NB[w]; if (/^(aucune?|rien|pas|sans)$/.test(w)) return 0; }
    // lot 73 : « aucune en retard ni urgente », « rien d'urgent ni de retard » : la négation passe par « ni »
    if (W.slice(Math.max(0, i - 3), i).includes("ni")) for (let j = i - 4; j >= Math.max(0, i - 8); j--) if (/^(aucune?|rien|pas|sans)$/.test(W[j])) return 0;
    return NaN; };
  const dit = (mot, vrai) => { const v = nAvant(mot); if (v === null) return true; return isNaN(v) ? vrai > 0 : v === vrai; };
  if (!dit("retard", F.retard) || (F.retard && !/retard/.test(k))) return no("retard faux");
  if (!dit("urgen", F.urg)) return no("urgence fausse");
  if (!F.rdv && !F.premier && /rendez|rdv/.test(k)) return no("rendez-vous inventé");
  if (!F.rdv && !F.premier && !F.demPremier && /\d+ ?h/.test(k)) return no("heure inventée");
  return true;
}
function paintPoint(){
  let ok = false; try { ok = S.brief && S.brief.v === 4 && S.brief.sig === openSig() && S.brief.text && pointValide(S.brief.text, pointFaits()); } catch (e) { ok = false; }
  $("point").textContent = ok ? S.brief.text : localPoint();
}
let briefT = null, briefBusy = false;
function scheduleBrief(){
  if (!CFG.key || briefBusy) return;
  if (S.brief && S.brief.v === 4 && S.brief.sig === openSig()) return;
  if (!S.items.some(i => !i.done && !isMemo(i))) return;
  clearTimeout(briefT); briefT = setTimeout(makeBrief, 1800);
}
async function makeBrief(){
  const sig = openSig(); if (S.brief && S.brief.v === 4 && S.brief.sig === sig) return;
  const F = pointFaits(), ref = localPoint();
  if (!F.n && !F.dem) { S.brief = { v: 4, sig, text: "" }; save(); paintPoint(); return; }
  briefBusy = true; const d = new Date();
  const faits = "Faits exacts : " + [`aujourd'hui ${F.n} chose${F.n > 1 ? "s" : ""}`, F.retard ? `en retard ${F.retard}` : "", F.urg ? `urgentes ${F.urg}` : "", F.rdv ? `premier rendez-vous ${hhFr(F.rdv)}` : "", F.dem ? `demain ${F.dem}${F.demPremier ? ", la première à " + hhFr(F.demPremier) : ""}` : ""].filter(Boolean).join(" ; ") + `.\nPhrase de Nestor : ${ref}`;
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "content-type": "application/json", "x-api-key": CFG.key, "anthropic-version": "2023-06-01", "anthropic-dangerous-direct-browser-access": "true" },
      body: JSON.stringify({ model: "claude-haiku-5-5", max_tokens: 220, thinking: { type: "disabled" }, output_config: { effort: "low" },   // lot 66 ; v147 : 120 coupait parfois la phrase en route
        system: `Tu tournes, pour ${myName()}, la phrase d'accueil de sa journée. Il est ${WD[d.getDay()]} ${nowHM()}. Les faits qu'on te donne sont exacts et complets : n'en change aucun nombre, n'en ajoute aucun, ne parle de rien d'autre. UNE seule phrase courte et complète, de 14 mots au plus, trait d'esprit compris, qui se termine par un point. Ne dis jamais ce qu'il n'y a pas (ni « aucun retard » ni « rien d'urgent »). Nombres en lettres, heures écrites « 9h ». Tutoiement, à la manière de Jarvis, le majordome de Tony Stark : sobre et calme, ${jvTonCourt()}, jamais « monsieur » ni de vouvoiement, pas d'exclamation, pas de guillemets, pas de deux-points, pas d'emoji. Réponds par la phrase seule.`,
        messages: [{ role: "user", content: faits }] })
    });
    if (r.ok) {
      const jb = await r.json(); try { if (typeof jvCountHaiku === "function") jvCountHaiku(jb.usage, "phrase du jour"); } catch (e) {}
      const t = (jb.content || []).map(c => c.text || "").join("").replace(/\s+/g, " ").trim().replace(/^[«"]\s*|\s*[»"]$/g, "").replace(/\s*:\s+/g, " ; ");   // lot 73 : le deux-points devient un point-virgule
      const coupee = jb.stop_reason === "max_tokens";   // v147 : coupée par la limite de sortie = incomplète, quoi qu'elle dise
      const bon = !coupee && pointValide(t, F);
      if (t && !bon) { try { jvBN("incompris", "phrase du jour", `écartée (${coupee ? "coupée par la limite de sortie" : pointValide.raison}) · arrêt ${jb.stop_reason || "?"} · « ${t.slice(0, 160)} »`); } catch (e) {} }
      S.brief = { v: 4, sig, text: bon ? t : "" }; save();
    }
  } catch (e) {}
  briefBusy = false; $("point").classList.remove("load"); paintPoint();
}

/* ===== Outlook perso (Microsoft Graph, lecture seule) ===== */
const MS_AUTH = "https://login.microsoftonline.com/common/oauth2/v2.0", MS_SCOPE = "offline_access User.Read Mail.Read Calendars.ReadWrite";
const msRedirect = () => NATIVE ? "copilote://msauth" : location.origin + location.pathname;
const b64u = b => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
let MS = LS.get("zap_ms", {});
const saveMs = () => LS.set("zap_ms", MS);
async function msLogin(){
  if (!CFG.msId) return toast("mets l'ID d'application d'abord");
  const v = b64u(crypto.getRandomValues(new Uint8Array(32)));
  const ch = b64u(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(v))));
  const st = b64u(crypto.getRandomValues(new Uint8Array(12)));
  LS.set("zap_pkce", { v, st });
  const url = `${MS_AUTH}/authorize?client_id=${encodeURIComponent(CFG.msId)}&response_type=code&redirect_uri=${encodeURIComponent(msRedirect())}&response_mode=query&scope=${encodeURIComponent(MS_SCOPE)}&code_challenge=${ch}&code_challenge_method=S256&state=${st}&prompt=select_account`;
  if (NATIVE) { tn("openUrl", { url }); toast("connexion Microsoft dans Chrome… puis « Ouvrir avec Nestor »", "", null, 8000); return; }
  location.href = url;
}
/* dans l'appli, l'échange de jetons passe par une requête native (Microsoft refuse ce type d'appli depuis une page web) */
async function msPost(params){
  const form = Object.assign({ client_id: CFG.msId, scope: MS_SCOPE }, params), body = new URLSearchParams(form).toString();
  const H = CAP && CAP.Plugins && CAP.Plugins.CapacitorHttp;
  if (NATIVE && H) {
    const r = await H.request({ url: `${MS_AUTH}/token`, method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" }, data: form });
    let j = r && r.data; if (typeof j === "string") { try { j = JSON.parse(j); } catch (e) { j = {}; } }
    return { ok: r && r.status >= 200 && r.status < 300, j: j || {} };
  }
  const r = await fetch(`${MS_AUTH}/token`, { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body });
  return { ok: r.ok, j: await r.json() };
}
async function msTokenReq(params){
  const { ok, j } = await msPost(params); if (!ok || !j.access_token) { const er = new Error((j && j.error_description) || "token"); er.code = j && j.error; throw er; }
  MS = { at: j.access_token, rt: j.refresh_token || MS.rt, exp: Date.now() + (j.expires_in - 120) * 1000, user: MS.user }; saveMs();
}
async function msHandleRedirect(){
  const p = new URLSearchParams(location.search);
  if ((p.get("state") || "").startsWith("gs_")) return false;
  if (!p.get("code") && !p.get("error")) return false;
  history.replaceState(null, "", location.pathname);
  return msFinish(p);
}
async function msFinish(p){
  const code = p.get("code"), pk = LS.get("zap_pkce", null);
  if (p.get("error")) { toast("connexion Outlook annulée"); return true; }
  if (!pk || pk.st !== p.get("state")) { toast("connexion Outlook invalide, recommence"); return true; }
  try {
    await msTokenReq({ grant_type: "authorization_code", code, redirect_uri: msRedirect(), code_verifier: pk.v });
    const me = await (await fetch("https://graph.microsoft.com/v1.0/me", { headers: { Authorization: "Bearer " + MS.at } })).json();
    MS.user = me.mail || me.userPrincipalName || "Outlook"; saveMs();
    toast("Outlook connecté ✓ " + MS.user); paintMailBtn(); setTimeout(() => { bookingsOutlook(true); if (SPACE === "perso") checkMail(true); }, 800);
  } catch (e) { toast("échec connexion Outlook · " + String((e && e.message) || "").slice(0, 60), "", null, 9000); }
  LS.set("zap_pkce", null); return true;
}
async function msToken(){
  if (MS.at && MS.exp > Date.now()) return MS.at;
  if (!MS.rt) return null;
  try { await msTokenReq({ grant_type: "refresh_token", refresh_token: MS.rt }); return MS.at; }
  catch (e) { if (e && e.code === "invalid_grant") { MS = { user: MS.user }; saveMs(); } return null; }   // une coupure réseau ne déconnecte plus Outlook
}
let mailBusy = false;
async function checkMail(manual){
  if (!manual && l1Susp()) return;
  if (mailBusy || !CFG.msId || !(MS.rt || MS.at)) { if (manual && !(MS.rt || MS.at)) msLogin(); return; }
  mailBusy = true;
  try {
    const t = await msToken();
    if (!t) { mailBusy = false; if (manual) msLogin(); else paintMailBtn(); return; }
    const since = S.mailSince || new Date(Date.now() - 2 * 86400000).toISOString();
    const url = `https://graph.microsoft.com/v1.0/me/mailFolders/inbox/messages?$top=25&$filter=receivedDateTime gt ${since}&$orderby=receivedDateTime desc&$select=id,subject,from,bodyPreview,receivedDateTime`;
    const j = await (await fetch(url, { headers: { Authorization: "Bearer " + t } })).json();
    const seen = new Set(S.mailSeen || []);
    const bseen = new Set(LS.get("tempo_bkseen", []));
    const fresh = (j.value || []).filter(m => !seen.has(m.id) && !bseen.has("o:" + m.id) && !isBooking(m.subject, (m.from && m.from.emailAddress && (m.from.emailAddress.name + " " + m.from.emailAddress.address)) || "", m.bodyPreview));
    S.lastMailCheck = Date.now();
    if (!fresh.length) { save(); if (manual) toast("pas de nouveau mail"); mailBusy = false; return; }
    const surs = fresh.filter(m => !l1Piege((m.subject || "") + " " + (m.bodyPreview || "")) || (l1PiegeNote("mail", m.from && m.from.emailAddress && m.from.emailAddress.name), false));   // lot 1 : un mail piégé ne devient pas une tâche
    const txt = surs.map(m => `[MAIL] De : ${(m.from && m.from.emailAddress && (m.from.emailAddress.name + " <" + m.from.emailAddress.address + ">")) || "?"} — Reçu : ${m.receivedDateTime.slice(0, 16).replace("T", " ")} — Objet : ${m.subject || "(sans objet)"}\n${(m.bodyPreview || "").slice(0, 450)}`).join("\n\n");
    const ok = !surs.length || await capture(txt, "mail", "mail");
    if (ok) {
      S.mailSeen = [...seen, ...fresh.map(m => m.id)].slice(-400);
      S.mailSince = fresh[0].receivedDateTime; save();
    }
  } catch (e) { if (manual) toast("Outlook injoignable"); }
  mailBusy = false;
}
/* ===== RÉSERVATIONS : un mail avec un .ics (golf…) → un rendez-vous perso, mis à jour ou annulé avec les mails suivants ===== */
const bookWords = () => (CFG.bookWords == null ? "golf" : CFG.bookWords).split(/[,;\n]/).map(x => norm(x.trim())).filter(x => x.length > 1);
const BOOK_RX = /r[ée]serv|reserv|booking|confirm|d[ée]part|tee|annul|modifi|cancel/i;
function isBooking(subject, from, body){
  const w = bookWords(); if (!w.length) return false;
  const t = norm([subject, from, body].join(" "));
  return w.some(x => t.includes(x)) && BOOK_RX.test(norm([subject, body].join(" ")));
}
const icsTxt = v => String(v || "").replace(/\\n/gi, "\n").replace(/\\([,;\\])/g, "$1").trim();
function icsDate(f){
  if (!f) return null;
  const m = f.v.trim().match(/^(\d{4})(\d\d)(\d\d)(?:T(\d\d)(\d\d)(\d\d)?(Z)?)?$/); if (!m) return null;
  if (!m[4]) return { date: `${m[1]}-${m[2]}-${m[3]}`, time: null };
  if (m[7]) { const d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5])); return { date: ymd(d), time: pad(d.getHours()) + ":" + pad(d.getMinutes()) }; }
  return { date: `${m[1]}-${m[2]}-${m[3]}`, time: `${m[4]}:${m[5]}` };   // heure locale (fuseau de l'événement = le tien)
}
function parseICS(txt){
  const un = String(txt || "").replace(/\r?\n[ \t]/g, ""), method = ((un.match(/^METHOD:(.+)$/m) || [])[1] || "").trim().toUpperCase(), out = [];
  let cur = null;
  for (const line of un.split(/\r?\n/)) {
    if (/^BEGIN:VEVENT/.test(line)) cur = {};
    else if (/^END:VEVENT/.test(line)) { if (cur) out.push(cur); cur = null; }
    else if (cur) { const m = line.match(/^([A-Z-]+)((?:;[^:]*)?):(.*)$/); if (m && !cur[m[1]]) cur[m[1]] = { p: m[2], v: m[3] }; }
  }
  return out.map(e => ({ uid: e.UID ? e.UID.v.trim() : "", start: icsDate(e.DTSTART), summary: icsTxt(e.SUMMARY && e.SUMMARY.v), place: icsTxt(e.LOCATION && e.LOCATION.v), desc: icsTxt(e.DESCRIPTION && e.DESCRIPTION.v),
    seq: +(e.SEQUENCE && e.SEQUENCE.v) || 0, cancel: method === "CANCEL" || /CANCELLED/i.test((e.STATUS && e.STATUS.v) || "") })).filter(e => e.start);
}
/* pas de .ics : Claude lit le mail (avec ta clé) */
async function bookingAI(subject, body){
  if (!CFG.key) return null;
  try {
    const raw = await claudeText(`Tu lis un mail de réservation (golf, sport, loisir) reçu par ${myName()}. Réponds UNIQUEMENT en JSON : {"kind":"resa|annulation|autre","date":"AAAA-MM-JJ","time":"HH:MM","title":"","place":"","details":"","ref":""}. title = court (ex. « Golf · départ 18 trous »). details = joueurs, parcours, n° de réservation… en une ligne. Aujourd'hui : ${today()}.`, (subject + "\n" + body).slice(0, 3000), 250);
    const o = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
    if (!/^(resa|annulation)$/.test(o.kind) || !/^\d{4}-\d\d-\d\d$/.test(o.date || "")) return null;
    return [{ uid: "ai:" + (o.ref || norm(o.title || subject).slice(0, 30)) + ":" + o.date, start: { date: o.date, time: /^\d\d:\d\d$/.test(o.time || "") ? o.time : null }, summary: o.title || subject, place: o.place || "", desc: o.details || "", seq: 0, cancel: o.kind === "annulation", ai: true }];
  } catch (e) { return null; }
}
const BOOK_NEWS = [];
function bookingIn(evs, subject){
  const st = spaceState("perso"), items = st.items || (st.items = []);
  const chLine = ((CFG.sp && CFG.sp.perso && CFG.sp.perso.ch) || "").split("\n").find(l => bookWords().some(w => norm(l).includes(w)));
  const ch = chLine ? chLine.split(":")[0].trim() : "";
  for (const e of evs) {
    const ex = items.find(i => i.icsUid && (i.icsUid === e.uid || (e.ai && i.icsUid.startsWith("ai:") && i.due === e.start.date)));
    const title = (e.summary || subject || "Réservation").replace(/\s+/g, " ").slice(0, 90);
    const note = [e.place, e.desc.replace(/\s+/g, " ").slice(0, 220)].filter(Boolean).join(" · ");
    if (e.cancel) { if (ex && !ex.done) { st.items.splice(st.items.indexOf(ex), 1); BOOK_NEWS.push(`${title} annulé`); } continue; }
    if (e.start.date < today()) continue;
    if (ex) {
      if ((ex.icsSeq || 0) > e.seq) continue;
      const moved = ex.due !== e.start.date || ex.time !== e.start.time;
      Object.assign(ex, { due: e.start.date, time: e.start.time, title, note: note || ex.note, icsSeq: e.seq, place: e.place || ex.place, notified: false });
      if (moved) BOOK_NEWS.push(`${title} déplacé · ${dayLab(e.start.date)}${e.start.time ? " à " + e.start.time.replace(":", "h") : ""}`);
      continue;
    }
    items.unshift({ id: uid(), created: Date.now(), done: false, doneAt: null, src: "réservation", raw: "", title, cat: "rdv", ch, u: 2, due: e.start.date, time: e.start.time, note, mail: null, orig: null, icsUid: e.uid, icsSeq: e.seq, book: true, place: e.place || "" });
    BOOK_NEWS.push(`${title} · ${dayLab(e.start.date)}${e.start.time ? " à " + e.start.time.replace(":", "h") : ""}`);
  }
  putSpace("perso", st);
}
function bookingToast(){
  if (!BOOK_NEWS.length) return;
  const n = BOOK_NEWS.splice(0); render(); schedulePushSync();
  toast(IC.cal + " " + (n.length > 1 ? n.length + " réservations à jour" : n[0]), "voir", () => { if (SPACE !== "perso") switchSpace("perso"); }, 7000);
}
const b64txt = d => { try { return new TextDecoder().decode(Uint8Array.from(atob(String(d).replace(/-/g, "+").replace(/_/g, "/").replace(/\s/g, "")), ch => ch.charCodeAt(0))); } catch (e) { return ""; } };
let bookBusy = false;
async function bookingsOutlook(force){
  if (bookBusy || !CFG.msId || !(MS.rt || MS.at) || !bookWords().length) return;
  if (!force && Date.now() - LS.get("tempo_bklast", 0) < 20 * 60000) return;
  bookBusy = true; LS.set("tempo_bklast", Date.now());
  try {
    const t = await msToken(); if (!t) return;
    const H = { Authorization: "Bearer " + t }, seen = LS.get("tempo_bkseen", []);
    const since = new Date(Date.now() - 21 * 864e5).toISOString();
    const j = await (await fetch(`https://graph.microsoft.com/v1.0/me/messages?$top=50&$filter=receivedDateTime ge ${since}&$orderby=receivedDateTime desc&$select=id,subject,from,bodyPreview,receivedDateTime,hasAttachments`, { headers: H })).json();
    const list = (j.value || []).filter(m => !seen.includes("o:" + m.id) && isBooking(m.subject, (m.from && m.from.emailAddress && (m.from.emailAddress.name + " " + m.from.emailAddress.address)) || "", m.bodyPreview)).reverse();
    for (const m of list.slice(-10)) {
      let evs = [];
      if (m.hasAttachments) {
        const a = await (await fetch(`https://graph.microsoft.com/v1.0/me/messages/${m.id}/attachments`, { headers: H })).json();
        for (const at of (a.value || [])) if (/\.ics$/i.test(at.name || "") || /calendar/i.test(at.contentType || "")) evs = evs.concat(parseICS(b64txt(at.contentBytes)));
      }
      if (!evs.length) {
        const full = await (await fetch(`https://graph.microsoft.com/v1.0/me/messages/${m.id}?$select=body`, { headers: Object.assign({ Prefer: 'outlook.body-content-type="text"' }, H) })).json();
        evs = (await bookingAI(m.subject || "", (full.body && full.body.content) || m.bodyPreview || "")) || [];
      }
      if (evs.length) bookingIn(evs, m.subject);
      seen.push("o:" + m.id);
    }
    LS.set("tempo_bkseen", seen.slice(-300));
    bookingToast();
  } catch (e) {} finally { bookBusy = false; }
}
function paintMailBtn(){ $("bMail").style.display = CFG.msId && (MS.rt || MS.at) && SPACE === "perso" ? "" : "none"; }

/* agenda Outlook : chaque tâche datée = un événement ; faite = « ✓ » en tête, sans rappel */
/* ===== Google Agenda (le secret Google reste côté Supabase) ===== */
const G_FN = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/tempo-google";
const G_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InB2YWZkanlneG52andvaGpqaGFsIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU0NzQxMjgsImV4cCI6MjExMTA1MDEyOH0.gvX96mQ500J-R2rxhciDihJzKYKjhnCqg8Nc4l75A64";
const G_CAL = "https://www.googleapis.com/auth/calendar.events", G_MAIL = "https://www.googleapis.com/auth/gmail.readonly";
const gScope = () => CFG.gmail ? G_CAL + " " + G_MAIL : G_CAL;   // lot 74 : l'envoi, seulement s'il l'a demandé dans Messages
let G = LS.get("tempo_g", {});
/* lot 74 : Messages (même stockage) rafraîchit lui-même le jeton Google pour lire et envoyer ses mails */
try { const f = LS.get("copilote_gfn", null); if (!f || f.u !== G_FN || f.k !== G_KEY) LS.set("copilote_gfn", { u: G_FN, k: G_KEY }); } catch (e) {}
const saveG = () => LS.set("tempo_g", G);
const gOn = () => !!G.rt;
const gMailOk = () => gOn() && /gmail/.test(G.scope || "");
/* dans l'appli, Google refuse la connexion « embarquée » : on passe par Chrome, qui renvoie le code à l'appli (copilote://gauth) */
const gRedirect = () => NATIVE ? PWA_URL : location.origin + location.pathname;
/* 13/12/2026 · le jeton de la mémoire ouvre aussi Google, la dictée et la dictée en direct (fonctions serveur fermées aux inconnus) */
function jetonMem(){ try { return MEM.tok || ""; } catch (e) { return ""; } }
async function gFn(body){
  const r = await fetch(G_FN, { method: "POST", headers: { "content-type": "application/json", Authorization: "Bearer " + G_KEY, apikey: G_KEY }, body: JSON.stringify(Object.assign({ jeton: jetonMem() }, body)) });
  let j = {}; try { j = await r.json(); } catch (e) {} return { ok: r.ok, j };
}
async function gLogin(){
  let c; try { c = await gFn({ action: "config" }); } catch (e) { return toast("serveur injoignable"); }
  if (!c.j.ready) return toast("Google pas encore configuré côté serveur");
  const st = (NATIVE ? "gsa_" : "gs_") + b64u(crypto.getRandomValues(new Uint8Array(12)));
  LS.set("tempo_gstate", st);
  const url = `https://accounts.google.com/o/oauth2/v2/auth?client_id=${encodeURIComponent(c.j.client_id)}&redirect_uri=${encodeURIComponent(gRedirect())}&response_type=code&scope=${encodeURIComponent(gScope())}&include_granted_scopes=true&access_type=offline&prompt=consent&state=${st}`;
  if (NATIVE) { await tn("openUrl", { url }); toast("connecte-toi dans Chrome, Nestor reprend la main ensuite", "", null, 7000); }
  else location.href = url;
}
async function gFinish(p){
  const st = p.get("state") || "";
  if (p.get("error")) { toast("connexion Google annulée"); return true; }
  if (!st || st !== LS.get("tempo_gstate", "")) { toast("connexion Google invalide, recommence"); return true; }   // lot 1 : pas de connexion sans « state »
  try {
    const r = await gFn({ action: "exchange", code: p.get("code"), redirect_uri: gRedirect() });
    if (!r.j.refresh_token) { toast("Google n'a pas donné l'accès (" + (r.j.error || "?") + "), recommence"); return true; }
    if (r.j.scope && !r.j.scope.includes("calendar")) { toast("coche bien l'accès à l'agenda, puis reconnecte", "", null, 8000); return true; }
    G = { rt: r.j.refresh_token, at: r.j.access_token, exp: Date.now() + ((r.j.expires_in || 3600) - 120) * 1000, scope: r.j.scope || "" }; saveG();
    if (CFG.gmail && !gMailOk()) toast("Google connecté, mais pas Gmail : recommence et coche bien l'accès à Gmail", "", null, 9000);
    else toast(gMailOk() ? "Google connecté ✓ agenda + colis Gmail" : "Google Agenda connecté ✓"); render();
    if (gMailOk()) setTimeout(() => gmailColis(true), 1500);
    S.items.filter(gWants).forEach(i => gSync(i));
  } catch (e) { toast("échec connexion Google"); }
  LS.set("tempo_gstate", ""); return true;
}
async function gHandleRedirect(){
  const p = new URLSearchParams(location.search), st = p.get("state") || "";
  if (st.startsWith("gsa_") || st.startsWith("nsa_")) { history.replaceState(null, "", location.pathname); location.href = "copilote://gauth?" + p.toString(); return true; }   // Chrome → retour dans l'appli (Google ou Netatmo)
  if (st.startsWith("ns_")) { history.replaceState(null, "", location.pathname); setTimeout(() => jvNetFinir(p), 800); return true; }   // Netatmo, dans le navigateur
  if (!st.startsWith("gs_")) return false;
  history.replaceState(null, "", location.pathname);
  return gFinish(p);
}
async function gToken(){
  if (G.at && G.exp > Date.now()) return G.at;
  if (!G.rt) return null;
  try {
    const r = await gFn({ action: "refresh", refresh_token: G.rt });
    if (!r.j.access_token) { G.lastErr = "jeton " + (r.j.error || r.j.error_description || "?"); saveG(); }
    if (r.j.access_token) { G.at = r.j.access_token; G.exp = Date.now() + ((r.j.expires_in || 3600) - 120) * 1000; if (r.j.scope) G.scope = r.j.scope; saveG(); return G.at; }
    if (r.j.error === "invalid_grant") { G = {}; saveG(); toast("reconnecte Google Agenda (··· > réglages)"); }
  } catch (e) {}
  return null;
}
const gWants = i => !!(i && i.due && !isMemo(i) && !isList(i) && !(i.book && !i.gForce) && (i.cat === "rdv" || i.gForce || (CFG.gAll !== false && i.time)));
/* v146 : un seul appel Google à la fois par tâche (un report ne peut plus créer un doublon) */
const G_FILE = {};
function gFile(it, f){ const k = (it && it.id) || "?", p = (G_FILE[k] || Promise.resolve()).catch(() => {}).then(f); G_FILE[k] = p; p.finally(() => { if (G_FILE[k] === p) delete G_FILE[k]; }).catch(() => {}); return p; }
function gSync(it){ return gFile(it, () => gSync1(it)); }
async function gSync1(it){
  if (!gOn() || !it) return;
  if (it.done || !gWants(it)) { if (it.gId) await gDel1(it); return; }   // v146 : une tâche faite quitte l'agenda (plus de « grisé », Waze n'y va plus)
  const t = await gToken(); if (!t) return;
  const dur = it.cat === "rdv" ? (it.fin && tMin(it.fin) > tMin(it.time) ? tMin(it.fin) - tMin(it.time) : 60) : 30;   // lot 98 : un chantier occupe ses heures
  let start, end;
  /* v147 : une date ou une heure mal formée donnait « erreur 400 » chez Google : on la remet d'aplomb, sinon on n'envoie rien */
  const dOk = /^\d{4}-\d{2}-\d{2}$/.test(String(it.due || "")) && !isNaN(new Date(it.due + "T12:00").getTime());
  if (!dOk) { G.lastErr = "date invalide, rien envoyé : « " + String(it.due).slice(0, 20) + " » (" + it.id + ")"; saveG(); return; }
  const tm = String(it.time || "").match(/^(\d{1,2}):(\d{1,2})/), hOk = tm && +tm[1] < 24 && +tm[2] < 60, hh = hOk ? pad(+tm[1]) + ":" + pad(+tm[2]) : "";
  if (hh) { const b = new Date(`${it.due}T${hh}:00`), e = new Date(b.getTime() + dur * 60000);
    const f = d => `${ymd(d)}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`;
    start = { dateTime: f(b), timeZone: "Europe/Paris" }; end = { dateTime: f(e), timeZone: "Europe/Paris" }; }
  else { start = { date: it.due }; end = { date: ymd(addDays(1, new Date(it.due + "T12:00"))) }; }
  /* v147 : en PATCH, Google fusionne start/end avec l'existant : passer de « avec heure » à « sans heure » (ou l'inverse) laissait date ET dateTime, d'où l'erreur 400. On annule explicitement l'autre forme. */
  if (it.gId) { if (start.dateTime) { start.date = null; end.date = null; } else { start.dateTime = null; start.timeZone = null; end.dateTime = null; end.timeZone = null; } }
  const ev = {
    summary: ((it.done ? "✓ " : "") + (it.ch ? "[" + it.ch + "] " : "") + (it.title || "(sans titre)")).slice(0, 900),   // v147 : bornes de Google
    description: ((it.note ? String(it.note).slice(0, 7000) + "\n\n" : "") + (it.done ? "Fait le " + new Date(it.doneAt).toLocaleString("fr-FR") + "\n" : "") + "— " + jvNom()).slice(0, 8000),
    start, end, transparency: it.done ? "transparent" : "opaque",
    reminders: { useDefault: false, overrides: [] }   // pas de notification de l'agenda : c'est Nestor qui prévient
  };
  if (it.done) ev.colorId = "8";
  if (it.cat === "rdv") try { const l = typeof jvLieuDans === "function" ? jvLieuDans(it) : null; if (l && l.g && l.g.label) ev.location = l.g.label; else if (it.place) ev.location = it.place; if (ev.location) ev.location = String(ev.location).slice(0, 900); } catch (e) {}   // l'adresse complète pour les vrais rendez-vous seulement : Waze n'en propose plus pour un simple rappel
  else if (it.gId) ev.location = "";
  const base = "https://www.googleapis.com/calendar/v3/calendars/primary/events";
  try {
    const r = await fetch(base + (it.gId ? "/" + encodeURIComponent(it.gId) : ""), { method: it.gId ? "PATCH" : "POST", headers: { Authorization: "Bearer " + t, "content-type": "application/json" }, body: JSON.stringify(ev) });
    if ((r.status === 404 || r.status === 410) && it.gId) { it.gId = null; save(); return gSync1(it); }
    if (r.ok && !it.gId) { it.gId = (await r.json()).id; save(); render(); }
    if (!r.ok) {
      let msg = "", corps = ""; try { corps = (await r.text()).slice(0, 700); const j = JSON.parse(corps); msg = ((j.error || {}).message || ""); } catch (e2) {}
      // v147 : le corps d'erreur complet et la requête sans donnée sensible (ni titre, ni note, ni lieu)
      const dbg = { m: it.gId ? "PATCH" : "POST", due: it.due || "", time: it.time || "", cat: it.cat || "", gId: it.gId ? "oui" : "non", debut: start.dateTime || start.date || "", fin: end.dateTime || end.date || "", at: new Date().toISOString().slice(0, 16), titre: (ev.summary || "").length, desc: (ev.description || "").length, lieu: (ev.location || "").length };
      G.lastErr = r.status + " " + msg + " | requête " + JSON.stringify(dbg) + " | corps " + corps.replace(/\s+/g, " "); saveG();
      if (r.status === 403 || r.status === 401) toast("agenda refusé : reconnecte Google et coche l'accès à l'agenda", "", null, 9000);
      else toast("agenda : erreur " + r.status, "", null, 6000);
    }
  } catch (e) { G.lastErr = "réseau " + e.message; saveG(); toast("agenda injoignable"); }
}
/* correctif du 26/11 : les entrées d'agenda posées par Nestor ne sonnent plus (une seule fois, sur celles à venir) */
async function gSansRappels(){
  if (!gOn() || LS.get("copilote_g_sansrappel", false)) return;
  const t = await gToken(); if (!t) return;
  const auj = ymd(new Date()), L = ["pro", "perso"].flatMap(sp => spaceState(sp).items || []).filter(i => i.gId && !i.done && i.due && i.due >= auj);
  let ok = true;
  for (const it of L) {
    try { const r = await fetch("https://www.googleapis.com/calendar/v3/calendars/primary/events/" + encodeURIComponent(it.gId), { method: "PATCH", headers: { Authorization: "Bearer " + t, "content-type": "application/json" }, body: JSON.stringify({ reminders: { useDefault: false, overrides: [] } }) });
      if (!r.ok && r.status !== 404 && r.status !== 410) ok = false; } catch (e) { ok = false; }
  }
  if (ok) LS.set("copilote_g_sansrappel", true);
}
setTimeout(() => { try { gSansRappels(); } catch (e) {} }, 4000);
function gDel(it){ return gFile(it, () => gDel1(it)); }
async function gDel1(it){
  if (!it || !it.gId || !gOn()) return;
  const t = await gToken(); if (!t) return;
  const id = it.gId;
  try { await fetch("https://www.googleapis.com/calendar/v3/calendars/primary/events/" + encodeURIComponent(id), { method: "DELETE", headers: { Authorization: "Bearer " + t } }); } catch (e) {}
  if (it.gId === id) { it.gId = null; save(); }
}
/* v146 : ménage de l'agenda, une seule fois (et à la demande) : les tâches faites quittent Google Agenda, les adresses posées sur autre chose qu'un rendez-vous partent.
   Ne vise QUE les événements dont Nestor a le gId. Renvoie le nombre d'événements retirés, ou -1 si une requête a échoué. */
async function gMenage(force){
  if (!gOn() || (!force && LS.get("copilote_g_menage_fait", false))) return 0;
  const t = await gToken(); if (!t) return -1;
  const base = "https://www.googleapis.com/calendar/v3/calendars/primary/events/", H = { Authorization: "Bearer " + t, "content-type": "application/json" };
  let ok = true, n = 0;
  for (const sp of ["pro", "perso"]) {
    const st = spaceState(sp); let ch = false;
    for (const it of (st.items || [])) {
      if (!it.gId) continue;
      try {
        if (it.done) { const r = await fetch(base + encodeURIComponent(it.gId), { method: "DELETE", headers: H }); if (r.ok || r.status === 404 || r.status === 410) { it.gId = null; ch = true; n++; } else ok = false; }
        else if (it.cat !== "rdv") { const r = await fetch(base + encodeURIComponent(it.gId), { method: "PATCH", headers: H, body: JSON.stringify({ location: "" }) }); if (!r.ok && r.status !== 404 && r.status !== 410) ok = false; }
      } catch (e) { ok = false; }
    }
    if (ch) putSpace(sp, st);
  }
  if (ok) LS.set("copilote_g_menage_fait", true);
  return ok ? n : -1;
}
setTimeout(() => { try { gMenage(false); } catch (e) {} }, 5000);
function paintG(){
  $("gState").textContent = (G.lastErr ? "dernière erreur : " + G.lastErr + " — " : "") + (gOn() ? "connecté ✓ — tes rendez-vous s'inscrivent tout seuls dans ton Google Agenda, disparaissent de l’agenda quand c’est fait (elles restent dans Nestor) et bougent quand tu reportes." : "Tes rendez-vous s'inscrivent tout seuls dans ton Google Agenda, sans aucune touche.");
  $("gGo").style.display = gOn() ? "none" : ""; $("gOff").style.display = gOn() ? "" : "none"; $("gAll").checked = CFG.gAll !== false; $("gMen").style.display = gOn() ? "" : "none";
}
$("gGo").onclick = gLogin;
$("gMen").onclick = async () => { $("gState").textContent = "nettoyage…"; const n = await gMenage(true); paintG(); if (n >= 0) $("gState").textContent = n + " tâche" + (n > 1 ? "s" : "") + " faite" + (n > 1 ? "s" : "") + " retirée" + (n > 1 ? "s" : "") + " de l'agenda. " + $("gState").textContent; else $("gState").textContent = "nettoyage incomplet (réseau ou accès), à relancer. " + $("gState").textContent; };
$("gOff").onclick = () => { G = {}; saveG(); paintG(); toast("Google Agenda déconnecté"); };

const calOn = () => CFG.calSync !== false && CFG.msId && (MS.rt || MS.at);
async function calSync(it){
  if (gOn()) return gSync(it);
  if (!it || !calOn()) return;
  if (!it.due || it.done) { if (it.evId) calDel(it); return; }   // v146 : une tâche faite quitte aussi l'agenda Microsoft
  const t = await msToken(); if (!t) return;
  let start, end, allDay = !it.time;
  if (allDay) { start = { dateTime: it.due + "T00:00:00", timeZone: "Europe/Paris" }; end = { dateTime: ymd(addDays(1, new Date(it.due + "T12:00"))) + "T00:00:00", timeZone: "Europe/Paris" }; }
  else { const e = new Date(`${it.due}T${it.time}:00`); e.setMinutes(e.getMinutes() + 30);   // 23 h 45 finit le lendemain à 0 h 15
    start = { dateTime: `${it.due}T${it.time}:00`, timeZone: "Europe/Paris" }; end = { dateTime: `${ymd(e)}T${pad(e.getHours())}:${pad(e.getMinutes())}:00`, timeZone: "Europe/Paris" }; }
  const body = {
    subject: (it.done ? "✓ " : "") + (it.ch ? "[" + it.ch + "] " : "") + it.title,
    body: { contentType: "text", content: (it.note ? it.note + "\n\n" : "") + (it.done ? "Fait le " + new Date(it.doneAt).toLocaleString("fr-FR") + "\n" : "") + "— " + jvNom() },
    start, end, isAllDay: allDay, showAs: "free",
    isReminderOn: false, categories: [jvNom()]
  };
  try {
    const url = "https://graph.microsoft.com/v1.0/me/events" + (it.evId ? "/" + it.evId : "");
    let r = await fetch(url, { method: it.evId ? "PATCH" : "POST", headers: { Authorization: "Bearer " + t, "content-type": "application/json" }, body: JSON.stringify(body) });
    if (r.status === 404 && it.evId) { it.evId = null; save(); return calSync(it); }
    if (r.ok && !it.evId) { it.evId = (await r.json()).id; save(); }
  } catch (e) {}
}
async function calDel(it){
  if (gOn()) return gDel(it);
  if (!it || !it.evId || !calOn()) return;
  const t = await msToken(); if (!t) return;
  try { await fetch("https://graph.microsoft.com/v1.0/me/events/" + it.evId, { method: "DELETE", headers: { Authorization: "Bearer " + t } }); } catch (e) {}
  it.evId = null; save();
}
$("bMail").onclick = () => checkMail(true);
$("sMsGo").onclick = () => { CFG.msId = $("sMsId").value.trim(); saveCfg(); msLogin(); };
$("sMsOff").onclick = () => { MS = {}; saveMs(); paintMailBtn(); $("sMsState").textContent = "déconnecté."; };

document.addEventListener("click", e => {
  const g = e.target.closest(".gl[data-g], .t-g[data-g]");   // pas les icônes (leurs formes portent aussi la classe gl)
  if (g && g.classList.contains("t-g") && Date.now() - (TIR.fin || 0) < 350) return;   // fin d'un glissé du tiroir, pas un appui
  if (g && g.dataset.g === "memos") { openMemos(); return; }
  if (g && g.dataset.g === "colis") { openColis(); return; }
  if (g && g.dataset.g === "liste") { listeMontre(true); tiroirOuvre("liste"); return; }
  if (e.target.closest("#listeBar")) { listeMontre(!showListe); return; }
  const cl = e.target.closest(".cl[data-cid]"); if (cl) { openColis(cl.dataset.cid); return; }
  if (g) { if (FAR.includes(g.dataset.g) && !showFar) { showFar = true; render(); } tiroirOuvre(g.dataset.g); return; }
  if (e.target.closest("#doneBar")) { showDone = !showDone; render(); return; }
  if (e.target.closest("#farBar")) { showFar = !showFar; render(); return; }
  if (Date.now() - swipedAt < 400) return;
  const el = e.target.closest("[data-a]"); if (!el) return;
  const row = el.closest(".it"); if (!row) return; const it = S.items.find(i => i.id === row.dataset.id); if (!it) return;
  if (el.dataset.a === "done") done(it, row); else openEdit(it);
});


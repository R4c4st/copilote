/* ---------- ÉCRAN MAISON SUR TABLETTE ANDROID : constellation au centre, horloge ronde, tuiles repliées, micro doré (les fenêtres sont celles des modules 29 et 38) ----------
   Remplace, sur tablette seulement, les cartes (module 29) et le dé (module 30) ; téléphone et iPad inchangés.
   Pour le retirer : ce morceau, sa ligne dans ordre.txt et les tests sur TAB_ANDROID. */
(function(){
  if (!TAB_ANDROID) return;
  const NS = "http://www.w3.org/2000/svg";
  let ouvert = "", fermeT = 0, chaufT = 0, lastM = -1;
  const q = s => document.querySelector("#mnLay " + s);
  const met = (e, h) => { if (e && e.dataset.h !== h) { e.dataset.h = h; e.innerHTML = h; } };
  const ic = (d, c) => `<svg viewBox="0 0 24 24" fill="none" stroke="${c}" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">${d}</svg>`;
  const TUILES = [
    ["todo", "À faire", "#e8b64c", '<path d="M5 12l4 4L19 6"/>'],
    ["mem", "À ne pas oublier", "#35c6d3", '<path d="M6 4h12v16l-6-4-6 4z"/>'],
    ["rdv", "Rendez-vous", "#a8f2f8", '<rect x="4" y="5" width="16" height="15" rx="3"/><path d="M4 10h16M9 3v4M15 3v4"/>'],
    ["lum", "Lumières", "#ffd98a", '<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5.9 1.2.9 2.1h5.2c0-.9.3-1.6.9-2.1A6 6 0 0 0 12 3z"/>'],
    ["mai", "Maison", "#9aeef5", '<path d="M3.5 10.5 12 3.5l8.5 7M6 9v11h12V9"/>'],
    ["med", "Musique et télé", "#c9b6ff", '<path d="M9 18V5l11-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="17" cy="16" r="3"/>']];
  const SCENES = [["jour", "Bonjour"], ["pars", "Je pars"], ["rentre", "Je rentre"], ["nuit", "Bonne nuit"]];

  const s = document.createElement("style"); s.id = "mnTabCss";
  s.textContent = `
body.maison #mnLay .mnClock,body.maison #mnLay .mnTop,body.maison #mnLay .mnCards,body.maison #mnLay .mnBtns,body.maison #mnLay .mnEnCours{display:none!important}
body.maison #mnLay .mnNuit{bottom:calc(152px + var(--sab))}
body.maison #mnLay .mnChauf{top:auto!important;right:44px;bottom:calc(148px + var(--sab));max-height:60vh;overflow:auto;background:rgba(10,18,32,.85)}
body.maison:not(.tiroir-ouvert) .tiroir{visibility:hidden}
body.maison .stage:not(:has(.ring.on,.ring.think,.live:not(:empty))) .hint{visibility:hidden}
body.maison .top{left:150px;right:auto;top:6px;bottom:auto}
body.maison #tbRetour{display:none}
body.maison #mnLay .mnTem{max-width:none;white-space:nowrap}
#mnLay .tbT b,#mnLay .tbC b{color:#eaf2f8}
#tbRetour{font:inherit;font-size:14px;color:var(--mut);background:transparent;border:1px solid rgba(150,220,230,.35);border-radius:999px;min-height:36px;padding:0 14px}
#mnLay .tbV{background:rgba(160,205,255,.03);border:1px solid rgba(190,225,255,.13);box-shadow:inset 0 1px 0 rgba(255,255,255,.06);-webkit-backdrop-filter:blur(12px);backdrop-filter:blur(12px);color:var(--fg);font:inherit;font-weight:300;box-sizing:border-box;pointer-events:auto}
#mnLay .tbN{position:absolute;left:36px;top:calc(10px + var(--sat));height:38px;padding:0 18px;border-radius:19px;font-size:15px;color:var(--mut)}
#mnLay .tbH{position:absolute;right:36px;top:calc(28px + var(--sat));width:240px;height:240px;padding:0;border:0;border-radius:120px;background:transparent;color:var(--fg);pointer-events:auto;font:inherit;font-weight:200}
#mnLay .tbH svg{position:absolute;inset:0}
#mnLay .tbH b{position:absolute;left:0;top:80px;width:240px;font-weight:200;font-size:62px;line-height:1}
#mnLay .tbH i{position:absolute;left:0;top:150px;width:240px;font-style:normal;font-size:12px;letter-spacing:4px;color:#a9bccd}
#mnLay .tbC{position:absolute;left:36px;top:calc(58px + var(--sat));width:310px;border-radius:28px;padding:22px 24px;border-color:rgba(232,182,76,.4);display:flex;flex-direction:column;gap:8px}
#mnLay .tbC:empty{display:none}
#mnLay .tbC i,#mnLay .tbP i{font-style:normal;font-size:12px;letter-spacing:3px;color:#e8b64c;text-transform:uppercase}
#mnLay .tbC b{font-weight:300;font-size:24px}
#mnLay .tbC span{font-size:15px;color:#a9bccd}
#mnLay .tbC em{font-style:normal;font-size:15px;color:#9aeef5}
#mnLay .tbG,#mnLay .tbD{position:absolute;bottom:calc(40px + var(--sab));display:flex;gap:12px}
#mnLay .tbG{left:44px}#mnLay .tbD{right:44px}
#mnLay .tbT{width:min(166px,13vw);height:92px;border-radius:26px;display:flex;align-items:center;gap:10px;padding:0 14px;text-align:left}
#mnLay .tbT svg{width:22px;height:22px;flex:none}
#mnLay .tbT b{display:block;font-weight:400;font-size:16px}
#mnLay .tbT>span{min-width:0}
#mnLay .tbT span span{display:block;font-size:13px;color:#93a6b8;margin-top:4px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .tbM{position:absolute;left:calc(50% - 56px);bottom:calc(30px + var(--sab));width:112px;height:112px;padding:0;border-radius:56px;border:1px solid rgba(255,217,138,.65);background:radial-gradient(circle at 50% 42%,rgba(232,182,76,.30),rgba(232,182,76,.04) 70%);box-shadow:0 0 48px rgba(232,182,76,.28),inset 0 0 24px rgba(255,217,138,.16);display:grid;place-items:center;pointer-events:auto}
#mnLay .tbM svg{width:38px;height:38px}
#mnLay .tbP{position:absolute;bottom:calc(148px + var(--sab));width:340px;max-height:60vh;overflow:auto;border-radius:28px;padding:22px 24px;display:flex;flex-direction:column;gap:14px;background:rgba(10,18,32,.6)}
#mnLay .tbP[hidden]{display:none}
body.tbOuvert #mnLay .mnAffiche:not(.plein){opacity:0;visibility:hidden}
#mnLay .tbP.todo{left:44px}#mnLay .tbP.mem{left:150px}#mnLay .tbP.rdv{left:300px}#mnLay .tbP.lum{right:300px}#mnLay .tbP.mai{right:150px}#mnLay .tbP.med{right:44px}
#mnLay .tbP.meteo{right:40px;top:calc(294px + var(--sat));bottom:auto;width:500px;height:132px;padding:0 30px;flex-direction:row;justify-content:space-between;align-items:center}
#mnLay .tbP.meteo div{display:flex;flex-direction:column;align-items:center;gap:8px;font-size:13px}
#mnLay .tbP.meteo div b{font-weight:200;font-size:28px}
#mnLay .tbL{display:flex;justify-content:space-between;gap:12px;font-size:17px}
#mnLay .tbL span{color:#93a6b8;font-size:14px;white-space:nowrap}
#mnLay .tbL.al span{color:#ff8c8c}
#mnLay .tbP em{font-style:normal;font-size:14px;color:#9aeef5;margin-top:-8px}
#mnLay .tbS{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
#mnLay .tbS button{min-height:54px;border-radius:16px;font-size:16px}
#mnLay .tbS button.on{border-color:rgba(214,158,58,.85);color:#f2cd82}
body.maison #mnLay .mnAffiche:not(.plein){left:360px;right:360px;top:calc(100px + var(--sat))}
@media (orientation:portrait){#mnLay .tbG,#mnLay .tbD{flex-direction:column}#mnLay .tbT{width:214px}#mnLay .tbP,body.maison #mnLay .mnChauf{bottom:calc(356px + var(--sab))}body.maison #mnLay .mnNuit{bottom:calc(356px + var(--sab))}body.maison #mnLay .mnAffiche:not(.plein){left:40px;right:40px;top:300px;bottom:calc(352px + var(--sab))!important}}
body.maison.mnVeille:not(.mnReveil) #mnLay .tbT,body.maison.mnVeille:not(.mnReveil) #mnLay .tbH,body.maison.mnVeille:not(.mnReveil) #mnLay .tbM{opacity:.4}
body.maison.tiroir-ouvert #mnLay [class^=tb],body.maison:has(#acts.show) #mnLay [class^=tb],body.maison:has(.sheet.show) #mnLay [class^=tb],body.maison.mnPanOn #mnLay [class^=tb]{visibility:hidden}`;
  document.head.appendChild(s);

  /* revenir à l'écran maison depuis l'appli normale : le même réglage que Réglages › Écran maison */
  const mode = v => { LS.set("copilote_maison", v); window.__maisonMaj(); monte(); };
  const retour = document.createElement("button"); retour.id = "tbRetour"; retour.textContent = "écran maison"; retour.onclick = () => mode("on");
  $("bSet").before(retour);

  /* ce que l'appli sait du départ d'un rendez-vous : la route écrite dans sa note, sinon le rappel du bus */
  function depart(i){
    const r = /départ à (\d{1,2}h\d{0,2})/.exec(i.note || ""); if (r) return "Partir à " + r[1];
    if (!/Bus aller/.test(i.note || "")) return "";
    for (const sp of ["pro", "perso"]) { const t = (spaceState(sp).items || []).find(x => x.jvFor === i.id && !x.done); if (t) return t.title; }
    return "";
  }
  function rdvs(){
    const d = today(), h = nowHM(), L = [];
    for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || [])
      if (!i.done && i.cat === "rdv" && i.due && (i.due > d || (i.due === d && (!i.time || i.time >= h)))) L.push(i);
    return L.sort((a, b) => (a.due + (a.time || "99")).localeCompare(b.due + (b.time || "99")));
  }
  const quand = i => (i.due === today() ? "" : dayLab(i.due) + " ") + (i.time ? filHFr(i.time) : "");
  const maison = () => (window.__mnMaison && window.__mnMaison.E()) || {};
  const allumees = () => { const E = maison(); return haLampes().filter(x => E[x.e] && E[x.e].state === "on"); };
  function listes(){
    const T = window.__mnTaches(), sans = L => L.filter(x => x.c !== "rdv");
    return { retard: sans(T.retard), jour: sans(T.jour), plus: sans(T.plus), rdv: rdvs() };
  }
  const discret = () => document.body.classList.contains("mnDiscret");
  const combien = (n, mot) => `<div>${n} ${mot}</div>`;
  /* ce qui joue : la télé si elle est en lecture, sinon une enceinte */
  function joue(){
    const M = window.__mnMaison, J = M && M.joueurs(), E = maison();
    const x = J && [J.tv].concat(J.mus).map(e => E[e]).find(x => x && x.state === "playing");
    return x ? (x.attributes || {}).media_title || (x.attributes || {}).app_name || "en lecture" : "à l'arrêt";
  }
  const bouton = (a, v, t, on) => `<button class="tbV${on ? " on" : ""}" data-${a}="${v}">${t}</button>`;
  const ligne = (t, x, al) => `<div class="tbL${al ? " al" : ""}">${esc(t)}<span>${esc(x)}</span></div>`;
  function contenu(L){
    if (ouvert === "mai") {
      const c = q(".mnClim");
      return '<i style="color:#9aeef5">Maison</i><div class="tbS">' + SCENES.map(([k, n]) => bouton("j", k, n)).join("")
        + (c && c.style.display !== "none" ? bouton("a", "chauf", "Chauffage") : "") + bouton("a", "discret", "Mode discret", discret()) + "</div>";
    }
    if (ouvert === "med") {
      const J = window.__mnMaison && window.__mnMaison.joueurs(), H = J ? (J.mus.length ? bouton("a", "mus", "Bibliothèque") + bouton("a", "np", "En écoute") : "") + (J.tv ? bouton("a", "tv", "Télécommande TV") : "") : "";
      return '<i style="color:#c9b6ff">Musique et télé</i>' + (H ? `<div class="tbS">${H}</div>` : "<div>Aucun appareil relié (Réglages › Connexions › Maison)</div>");
    }
    if (discret() && ouvert === "todo") return "<i>À faire</i>" + combien(L.retard.length, "en retard") + combien(L.jour.length, "aujourd'hui");
    if (discret() && ouvert === "mem") return '<i style="color:#35c6d3">À ne pas oublier</i>' + combien(L.plus.length, "à venir");
    if (discret() && ouvert === "rdv") return '<i style="color:#a8f2f8">Prochains rendez-vous</i>' + combien(L.rdv.length, "à venir");
    if (ouvert === "todo") { const l = L.retard.map(x => ligne(x.t, dayLab(x.d), true)).concat(L.jour.map(x => ligne(x.t, x.h ? filHFr(x.h) : ""))).slice(0, 7); return "<i>À faire</i>" + (l.join("") || "<div>Rien de prévu aujourd'hui</div>"); }
    if (ouvert === "mem") return '<i style="color:#35c6d3">À ne pas oublier</i>' + (L.plus.slice(0, 7).map(x => ligne(x.t, dayLab(x.d) + (x.h ? " · " + filHFr(x.h) : ""))).join("") || "<div>Rien à l'horizon</div>");
    if (ouvert === "rdv") return '<i style="color:#a8f2f8">Prochains rendez-vous</i>' + (L.rdv.slice(0, 5).map(i => ligne(i.title, quand(i)) + (depart(i) ? `<em>${esc(depart(i))}</em>` : "")).join("") || "<div>Aucun rendez-vous</div>");
    if (ouvert === "lum") {
      const S = haScenesDe(maison());
      return '<i style="color:#ffd98a">Lumières</i><div class="tbS">' + S.map(x => `<button class="tbV" data-s="${esc(x.e)}">${esc(S.filter(y => y.n === x.n).length > 1 && x.g ? x.n + " · " + x.g : x.n)}</button>`).join("")
        + (haLampes().length ? '<button class="tbV" data-a="eteint">Éteindre</button><button class="tbV" data-a="lampes">Les lampes</button>' : "") + "</div>"
        + (S.length || haLampes().length ? "" : "<div>Aucune lumière reliée (Réglages › Connexions › Maison)</div>");
    }
    const c = LS.get("copilote_meteo", null), h = c && c.h; if (!h || !h.time) return "<div>Météo indisponible</div>";
    const j = h.time.indexOf(today() + "T" + pad(new Date().getHours()) + ":00"); if (j < 0) return "<div>Météo indisponible</div>";
    return [1, 3, 5, 7, 9].map(k => j + k).filter(k => h.time[k]).map(k => `<div><span>${+h.time[k].slice(11, 13)} h</span><b>${Math.round(h.temperature_2m[k])}°</b><span>${h.weather_code ? METEO_CODE(h.weather_code[k]) : "pluie " + h.precipitation_probability[k] + " %"}</span></div>`).join("");
  }

  function peint(){
    if (!q(".tbH")) return;
    const n = new Date(), L = listes(), on = allumees().length;
    if (n.getMinutes() !== lastM || !q(".tbH b").textContent) {
      lastM = n.getMinutes(); q(".tbH b").textContent = pad(n.getHours()) + ":" + pad(lastM);
      q(".tbH i").textContent = (WD[n.getDay()].slice(0, 3) + ". " + n.getDate() + " " + ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."][n.getMonth()]).toUpperCase();
      q(".tbH").querySelectorAll("circle[data-m]").forEach(c => { const m = +c.dataset.m; c.setAttribute("fill", m <= lastM ? "#a8f2f8" : "#fff"); c.setAttribute("opacity", m <= lastM ? (.25 + .75 * m / Math.max(1, lastM)).toFixed(2) : ".14"); });
    }
    const sous = { todo: L.retard.length ? L.retard.length + " en retard" : L.jour.length ? L.jour.length + " aujourd'hui" : "rien aujourd'hui", mem: L.plus.length ? L.plus.length + " à venir" : "rien à venir",
      rdv: L.rdv[0] ? quand(L.rdv[0]) || dayLab(L.rdv[0].due) : "aucun", lum: on ? on + (on > 1 ? " allumées" : " allumée") : "éteintes",
      mai: (q(".mnClim b") || {}).textContent || "scènes", med: joue() };
    for (const [k] of TUILES) { const e = q(`.tbT[data-t=${k}] span span`); if (e.textContent !== sous[k]) e.textContent = sous[k]; }
    // la carte du haut : seulement quand elle sert
    const hm = n.getHours() * 60 + n.getMinutes(), r = L.rdv.find(i => i.due === today() && i.time && tMin(i.time) - hm <= 360), colis = colisOpen().length;
    let c = "";
    if (r) c += `<i>Bientôt</i><b>${esc(discret() ? "Rendez-vous" : r.title)}</b><span>${esc(filHFr(r.time) + (r.place && !discret() ? " · " + r.place : ""))}</span>${depart(r) ? `<em>${esc(depart(r))}</em>` : ""}`;
    const veille = [colis ? colis + " colis à récupérer" : "", L.retard.length ? L.retard.length + (L.retard.length > 1 ? " choses en retard" : " chose en retard") : ""].filter(Boolean);
    if (veille.length) c += `<i>À surveiller</i>${veille.map(t => `<span>${t}</span>`).join("")}`;
    met(q(".tbC"), c);
    const P = q(".tbP"); P.hidden = !ouvert; document.body.classList.toggle("tbOuvert", !!ouvert && ouvert !== "meteo"); P.className = "tbP tbV " + ouvert; if (ouvert) met(P, contenu(L));
  }
  function ouvre(k){
    ouvert = ouvert === k ? "" : k; clearTimeout(fermeT);
    if (ouvert) fermeT = setTimeout(() => ouvre(ouvert), 12000);
    peint();
  }
  const ferme = () => document.body.dispatchEvent(new Event("pointerdown", { bubbles: true }));
  const chaufArme = () => { clearTimeout(chaufT); chaufT = setTimeout(ferme, 30000); };
  async function action(b){
    const M = window.__mnMaison, d = b.dataset;
    if (d.a === "discret") { q('.mnBtns button[title="mode discret"]').click(); peint(); return; }
    if (d.a === "chauf") { ouvre(ouvert); q(".mnClim").click(); chaufArme(); return; }
    if (["lampes", "mus", "np", "tv"].includes(d.a)) { ouvre(ouvert); M.ouvre(d.a); return; }
    if (d.j) { ouvre(ouvert); try { toast("scène " + b.textContent.toLowerCase() + "…", "", null, 1500); await maisonScene(d.j); } catch (e) { toast("la scène n'a pas pu se faire"); } return; }
    let ok = true;
    if (d.s) { const x = haScenesDe(maison()).find(y => y.e === d.s); if (x) { LS.set(SCN_ACT, x.e); ok = ((await haSceneLance(x)) || {}).ok; } }
    else for (const x of allumees()) ok = ((await haServ(haDom(x.e), "turn_off", { entity_id: x.e })) || {}).ok && ok;
    if (!ok) toast("Home Assistant n'a pas pu"); else setTimeout(M.lit, 900);
  }
  /* le micro : dans l'appli, l'assistant par défaut d'Android (Claude) ; au navigateur, l'écoute de Nestor */
  async function micro(){
    if (!NATIVE) { $("ring").click(); return; }
    const r = await tn("assistant");
    if (!r) toast("installez la nouvelle version de l'appli Nestor");
    else if (r.etat === "absente") toast("l'appli Claude n'est pas installée");
  }

  function monte(){
    const lay = document.getElementById("mnLay");
    if (!lay || lay.querySelector(".tbH")) return;
    lastM = -1; ouvert = "";
    const el = (t, c, h) => { const e = document.createElement(t); e.className = c; e.innerHTML = h || ""; lay.append(e); return e; };
    const nestor = el("button", "tbN tbV", "Nestor"); nestor.onclick = e => { e.stopPropagation(); mode("off"); };
    const h = el("button", "tbH", `<svg xmlns="${NS}" width="240" height="240" viewBox="0 0 240 240"><circle cx="120" cy="120" r="96" fill="#04131c" fill-opacity=".6"/>${Array.from({ length: 60 }, (_, i) => `<circle data-m="${i}" cx="${(120 + 110 * Math.sin(i * Math.PI / 30)).toFixed(1)}" cy="${(120 - 110 * Math.cos(i * Math.PI / 30)).toFixed(1)}" r="${i % 5 ? 1.4 : 2.4}"/>`).join("")}</svg><b></b><i></i>`);
    h.setAttribute("aria-label", "heure, toucher pour la météo"); h.onclick = () => ouvre("meteo");
    el("div", "tbC tbV");
    const tuile = ([k, nom, c, d]) => `<button class="tbT tbV" data-t="${k}">${ic(d, c)}<span><b>${nom}</b><span></span></span></button>`;
    for (const [cls, L] of [["tbG", TUILES.slice(0, 3)], ["tbD", TUILES.slice(3)]]) el("div", cls, L.map(tuile).join("")).onclick = e => { const b = e.target.closest(".tbT"); if (b) ouvre(b.dataset.t); };
    const m = el("button", "tbM", ic('<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>', "#ffe3a6"));
    m.setAttribute("aria-label", NATIVE ? "parler à Claude" : "parler à Nestor"); m.onclick = e => { e.stopPropagation(); micro(); };
    if (!NATIVE && !SR && !CFG.mkey) m.remove();
    el("div", "tbP").onclick = e => { e.stopPropagation(); const b = e.target.closest("button"); if (b) action(b); };
    peint();
  }
  document.addEventListener("pointerdown", e => {
    if (e.target.closest(".mnChauf")) chaufArme();
    if (!ouvert) return;
    if (e.target.closest(".tbP")) { clearTimeout(fermeT); fermeT = setTimeout(() => ouvre(ouvert), 12000); }
    else if (!e.target.closest(".tbT,.tbH")) ouvre(ouvert);
  }, true);
  setInterval(() => { monte(); if (!document.hidden) peint(); }, 1000);
  monte();
})();

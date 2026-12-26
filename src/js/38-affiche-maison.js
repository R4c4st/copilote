/* ---------- ÉCRAN MAISON : la grande affiche de ce qui joue (télé, sinon musique), à la place du dé et de la mini-lecture ----------
   Image : celle de Home Assistant ; pour la télé sans image, l'affiche TMDB du titre (clé dans les réglages) ; sinon le nom de l'appli. */
(function(){
  let de = false, plein = false;
  const TM = new Map(), RATE = new Set();
  const norme = t => String(t || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
  /* "" = rien, null = recherche en cours ; seul un titre identique est retenu : jamais une affiche au hasard */
  function tmdb(titre){
    const k = CFG.tkey, q = norme(titre), c = k + "|" + q;
    if (!k || !q) return "";
    if (TM.has(c)) return TM.get(c);
    TM.set(c, null);
    const jeton = k.startsWith("eyJ");
    fetch("https://api.themoviedb.org/3/search/multi?language=fr-FR&query=" + encodeURIComponent(titre) + (jeton ? "" : "&api_key=" + encodeURIComponent(k)), jeton ? { headers: { Authorization: "Bearer " + k } } : {})
      .then(r => r.ok ? r.json() : Promise.reject())
      .then(j => {
        const x = (j.results || []).find(x => (x.media_type === "movie" || x.media_type === "tv") && x.poster_path && [x.title, x.name, x.original_title, x.original_name].some(n => norme(n) === q));
        TM.set(c, x ? "https://image.tmdb.org/t/p/w780" + x.poster_path : "");
      })
      .catch(() => { TM.set(c, ""); setTimeout(() => TM.delete(c), 60e3); })
      .then(peint);
    return null;
  }
  function choix(){
    const M = window.__mnMaison, E = M.E(), J = M.joueurs();
    const lis = (e, tele) => {
      const x = E[e], A = (x && x.attributes) || {};
      return x && (x.state === "playing" || x.state === "paused") && (A.media_title || A.entity_picture || (tele && A.app_name)) ? { e, tele, A, s: x.state } : null;
    };
    const tv = lis(J.tv, true), mus = [J.joueur].concat(J.mus).map(e => lis(e, false)).filter(Boolean);
    return (tv && tv.s === "playing" ? tv : null) || mus.find(x => x.s === "playing") || tv || mus[0] || null;
  }
  /* l'Apple TV envoie ses pochettes en HEIC (illisible ici) : on prend celle d'un lecteur qui joue le même titre */
  function jumelle(c){
    const M = window.__mnMaison, E = M.E();
    for (const e of Object.keys(E)) {
      const A = E[e].attributes || {};
      if (e === c.e || !e.startsWith("media_player.") || !A.entity_picture || !c.A.media_title || A.media_title !== c.A.media_title) continue;
      const u = M.image(e, false);
      if (u && !RATE.has(u)) return u;
      if (!u && M.attend(e)) return null;
    }
    return "";
  }
  function image(c){
    const M = window.__mnMaison;
    if (c.A.entity_picture) {
      const u = M.image(c.e, c.tele);
      if (u && !RATE.has(u)) return u;
      if (!u && M.attend(c.e)) return null;
    }
    const j = jumelle(c);
    if (j !== "") return j;
    const u = c.tele ? tmdb(c.A.media_series_title || c.A.media_title) : "";
    return u && RATE.has(u) ? "" : u;
  }
  function css(){
    if (document.getElementById("mnAffCss")) return;
    const s = document.createElement("style"); s.id = "mnAffCss";
    s.textContent = `
#mnLay .mnAffiche{position:absolute;left:40px;top:calc(20px + var(--sat));right:calc(var(--mnCol,240px) + 64px);display:flex;flex-direction:column;align-items:center;text-align:center;pointer-events:none;transition:opacity 1.2s}
#mnLay .mnAffiche .im{flex:1;min-height:0;width:100%;position:relative;pointer-events:auto;background:transparent;border:0;padding:0;color:var(--fg);font:inherit;transition:filter .6s}
#mnLay .mnAffiche img{position:absolute;inset:0;width:100%;height:100%;object-fit:contain;filter:drop-shadow(0 14px 30px rgba(0,0,0,.55))}
#mnLay .mnAffiche .nom{position:absolute;inset:6% 8%;display:flex;align-items:center;justify-content:center;border-radius:28px;background:rgba(8,26,34,.72);border:1px solid rgba(150,220,230,.25);font-size:64px;font-weight:200;padding:0 24px}
#mnLay .mnAffiche b{margin-top:10px;font-weight:400;font-size:18px;max-width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnAffiche span{font-size:14px;color:var(--mut);max-width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnAffiche .tout{pointer-events:auto;margin-top:6px;background:transparent;border:1px solid rgba(150,220,230,.25);border-radius:999px;color:var(--mut);font:inherit;font-size:13px;min-height:32px;padding:0 14px}
#mnLay .mnAffiche.pause .im{filter:brightness(.55)}
#mnLay .mnAffiche.plein{position:fixed;inset:0!important;z-index:70;background:#000;padding:calc(12px + var(--sat)) 12px calc(12px + var(--sab));box-sizing:border-box;pointer-events:auto}
body.maison.mnAffiche #mnLay .mnDe,body.maison.mnAffiche #mnLay .mnDeSc,body.maison.mnAffiche #mnLay .mnEnCours{display:none}
body.maison.mnAffiche:not(:has(#acts.show)) .stage{opacity:.45}
body.maison.mnVeille:not(.mnReveil) #mnLay .mnAffiche{opacity:.45}
body.maison.tiroir-ouvert #mnLay .mnAffiche{opacity:.12;pointer-events:none}
body.maison.mnPanOn #mnLay .mnAffiche,body.maison:has(#acts.show) #mnLay .mnAffiche,body.maison:has(.sheet.show) #mnLay .mnAffiche{opacity:0;visibility:hidden}`;
    document.head.appendChild(s);
  }
  function peint(){
    const lay = document.getElementById("mnLay"), btns = lay && lay.querySelector(".mnBtns");
    const c = btns && window.__mnMaison && document.body.classList.contains("maison") ? choix() : null;
    let w = lay && lay.querySelector(".mnAffiche"), b = btns && btns.querySelector(".mnAffBtn");
    if (!c) { de = plein = false; if (w) w.remove(); if (b) b.remove(); document.body.classList.remove("mnAffiche"); return; }
    css();
    if (!b) { b = document.createElement("button"); b.className = "mnAffBtn"; b.onclick = e => { e.stopPropagation(); de = !de; plein = false; peint(); }; btns.prepend(b); }
    b.textContent = de ? "affiche" : "dé";
    document.body.classList.toggle("mnAffiche", !de);
    if (de) { if (w) w.remove(); return; }
    if (!w) { w = document.createElement("div"); w.className = "mnAffiche"; w.onclick = e => { e.stopPropagation(); if (TAB_ANDROID && !plein && e.target.closest(".im")) window.__mnMaison.ouvre(w.dataset.tele ? "tv" : "np", w.dataset.e);   // tablette : la fenêtre de lecture (pause)
      else if (plein || e.target.closest(".im,.tout")) { plein = !plein; peint(); } }; lay.append(w); }
    const A = c.A, u = image(c), nom = A.app_name || (c.tele ? "Apple TV" : "Musique");
    const titre = A.media_title || nom, sous = A.media_series_title || A.media_artist || A.media_album_name || "", k = [c.e, u === null ? "?" : u, titre, sous, nom].join("|");
    if (w.dataset.k !== k) {
      w.dataset.k = k;
      w.innerHTML = `<button class="im" aria-label="${TAB_ANDROID ? "lecture, pause" : "plein écran"}">${u ? `<img alt="" src="${esc(u)}">` : u === "" ? `<div class="nom">${esc(nom)}</div>` : ""}</button><b>${esc(titre)}</b><span>${esc(sous)}</span>${TAB_ANDROID ? '<button class="tout">plein écran</button>' : ""}`;
      const im = w.querySelector("img"); if (im) im.onerror = () => { RATE.add(u); peint(); };
    }
    w.dataset.e = c.e; w.dataset.tele = c.tele ? "1" : "";
    w.classList.toggle("pause", c.s === "paused");
    w.classList.toggle("plein", plein);
    const g = lay.querySelector(".mnCards"), haut = g && g.offsetHeight ? g.getBoundingClientRect().top : window.innerHeight - 230;
    w.style.bottom = Math.round(window.innerHeight - haut + 12) + "px";
    const tc = lay.querySelector(".tbC");   // tablette à l'horizontale : à gauche, sous la carte, la constellation reste libre
    w.style.top = tc && tc.offsetHeight && window.innerWidth > window.innerHeight ? Math.round(tc.getBoundingClientRect().bottom + 16) + "px" : "";
  }
  window.__mnAffiche = peint;
  setInterval(() => { if (document.body.classList.contains("mnAffiche") && !document.body.classList.contains("maison")) peint(); }, 1000);
})();

/* ---------- v179 · ÉCRAN MAISON : la colonne de droite (horloge à étoiles + dé à six faces) ----------
   Une seule colonne calée à droite, de la largeur d'une carte du bas : en haut l'horloge (60 étoiles qui s'allument
   au fil des minutes, l'étoile dorée pour l'heure, la blanche pour les secondes, le ciel du moment au centre),
   en bas le dé (Lampes, Apple TV, Musique, Chauffage, Scènes, Paramètres) à la place des trois vignettes.
   Le dé ne refait rien : il appuie sur les vignettes, le chauffage et le bouton des réglages déjà en place (cachés).
   Pour le retirer : ce morceau (et sa ligne dans ordre.txt). */
(function(){
  const NS = "http://www.w3.org/2000/svg", DE_LS = "copilote_de_face";
  const FACES = [
    { id: "lampes", nom: "Lampes", d: "M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c.7.7 1 1.5 1 2.5h6c0-1 .3-1.8 1-2.5A6 6 0 0 0 12 3z" },
    { id: "tv", nom: "Apple TV", d: "M3 5h18v11H3zM8 20h8" },
    { id: "mus", nom: "Musique", d: "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z" },
    { id: "chauf", nom: "Chauffage", d: "M14 14.8V4a2 2 0 1 0-4 0v10.8a4 4 0 1 0 4 0z" },
    { id: "scenes", nom: "Scènes", d: "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z" },
    { id: "reglages", nom: "Paramètres", d: "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1" }
  ];
  const SCENES = [["jour", "Bonjour"], ["pars", "Je pars"], ["rentre", "Je rentre"], ["nuit", "Bonne nuit"]];
  const CL = "M7 18h10a4 4 0 0 0 .5-8A6 6 0 0 0 6 11a3.5 3.5 0 0 0 1 7z";
  const J = ["DIM.", "LUN.", "MAR.", "MER.", "JEU.", "VEN.", "SAM."], M = ["JANV.", "FÉVR.", "MARS", "AVR.", "MAI", "JUIN", "JUIL.", "AOÛT", "SEPT.", "OCT.", "NOV.", "DÉC."];
  let H = null, D = null, face = +LS.get(DE_LS, 0) || 0, touche = Date.now(), sc = null;
  const P = (r, a) => [100 + r * Math.sin(a * Math.PI / 180), 100 - r * Math.cos(a * Math.PI / 180)];

  function css(){
    if (document.getElementById("mnDeCss")) return;
    const s = document.createElement("style"); s.id = "mnDeCss";
    s.textContent = `
#mnLay .mnClock{right:40px;top:calc(18px + var(--sat));width:var(--mnCol);height:var(--mnCol);color:transparent!important;font-size:0!important;text-shadow:none!important}
#mnLay .mnTop{display:none}
#mnLay .mnTuiles{display:none!important}
#mnLay .mnCards{grid-template-columns:repeat(4,1fr)!important}
#mnLay .mnChauf{top:calc(var(--mnCol) + 36px + var(--sat))!important;right:40px;width:min(380px,calc(var(--mnCol) * 1.5))}
#mnLay .mnHorloge{position:absolute;right:40px;top:calc(18px + var(--sat));width:var(--mnCol);height:var(--mnCol);pointer-events:none;transition:opacity 1.2s}
#mnLay .mnHorloge svg{display:block;width:100%;height:100%;overflow:visible}
#mnLay .mnHorloge text{font-family:Oswald,"Avenir Next Condensed","Arial Narrow",sans-serif}
@keyframes mnDrift{0%,100%{transform:translateX(-2px)}50%{transform:translateX(2px)}}
@keyframes mnDrop{0%{transform:translateY(-3px);opacity:0}25%{opacity:1}100%{transform:translateY(9px);opacity:0}}
@keyframes mnPulse{0%,100%{opacity:.55}50%{opacity:.85}}
#mnLay .mnHorloge .dr{animation:mnDrift 7s ease-in-out infinite}
@keyframes mnRn0{0%{transform:translate(0,0);opacity:0}15%{opacity:1}85%{opacity:1}100%{transform:translate(-9px,27px);opacity:0}}
@keyframes mnRn1{0%{transform:translate(0,0);opacity:0}12%{opacity:1}85%{opacity:1}100%{transform:translate(-18px,54px);opacity:0}}
@keyframes mnRn2{0%{transform:translate(0,0);opacity:0}10%{opacity:1}85%{opacity:1}100%{transform:translate(-30px,90px);opacity:0}}
#mnLay .mnHorloge .rn0{animation:mnRn0 var(--d) linear infinite;animation-delay:var(--dl)}
#mnLay .mnHorloge .rn1{animation:mnRn1 var(--d) linear infinite;animation-delay:var(--dl)}
#mnLay .mnHorloge .rn2{animation:mnRn2 var(--d) linear infinite;animation-delay:var(--dl)}
#mnLay .mnHorloge .fl{animation:mnDrop 2.6s linear infinite}
#mnLay .mnHorloge .pu{animation:mnPulse 5s ease-in-out infinite}
#mnLay .mnDe{position:absolute;right:40px;bottom:calc(80px + var(--sab));width:var(--mnCol);height:calc(var(--mnDeH, 128px) + 16px);pointer-events:auto;overflow:hidden;perspective:700px;touch-action:pan-y;user-select:none;-webkit-user-select:none;transition:opacity 1.2s}
#mnLay .mnDeR{position:absolute;left:calc(var(--mnCol) * .03);top:0;width:calc(var(--mnCol) * .94);height:calc(100% - 16px);transform-style:preserve-3d;transition:transform .45s cubic-bezier(.3,1.3,.5,1)}
#mnLay .mnDeF{position:absolute;inset:0;box-sizing:border-box;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;border-radius:20px;background:rgba(8,26,34,.72);border:1px solid rgba(150,220,230,.3);color:var(--fg);font:inherit;-webkit-backface-visibility:hidden;backface-visibility:hidden;transition:opacity .4s,border-color .4s;padding:0 8px}
#mnLay .mnDeF.av{border-color:rgba(232,182,74,.75)}
#mnLay .mnDeF svg{width:38px;height:38px;fill:none;stroke:#cfe9ee;stroke-width:1.6;stroke-linecap:round;stroke-linejoin:round}
#mnLay .mnDeF.on svg{stroke:#f2cd82;filter:drop-shadow(0 0 8px rgba(214,158,58,.6))}
#mnLay .mnDeF b{font-weight:400;font-size:20px}
#mnLay .mnDeF em{font-style:normal;font-size:15px;color:var(--mut);max-width:100%;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#mnLay .mnDeF.on em{color:#f2cd82}
#mnLay .mnDePts{position:absolute;left:0;right:0;bottom:3px;display:flex;justify-content:center;gap:8px}
#mnLay .mnDePts i{width:6px;height:6px;border-radius:3px;background:rgba(255,255,255,.28)}
#mnLay .mnDePts i.av{background:#e8b64a}
#mnLay .mnDeSc{position:absolute;right:40px;bottom:calc(96px + var(--sab) + var(--mnDeH, 128px) + 12px);width:var(--mnCol);box-sizing:border-box;padding:14px;border-radius:20px;background:rgba(8,26,34,.92);border:1px solid rgba(150,220,230,.35);display:none;flex-direction:column;gap:8px;pointer-events:auto}
#mnLay .mnDeSc.on{display:flex}
#mnLay .mnDeSc button{min-height:44px;border-radius:22px;border:1px solid rgba(150,220,230,.4);background:rgba(95,212,224,.1);color:var(--fg);font:inherit;font-size:16px}
body.maison.tiroir-ouvert #mnLay .mnHorloge,body.maison.tiroir-ouvert #mnLay .mnDe,body.maison.tiroir-ouvert #mnLay .mnChauf,body.maison.tiroir-ouvert #mnLay .mnDeSc,body.maison.tiroir-ouvert #mnLay .mnEnCours{opacity:.12!important;pointer-events:none!important}
body.maison.tiroir-ouvert #mnLay .mnClock{pointer-events:none}
body.maison.mnVeille:not(.mnReveil) #mnLay .mnHorloge{opacity:.45}
body.maison.mnVeille:not(.mnReveil) #mnLay .mnDe,body.maison:has(#acts.show) #mnLay .mnDe,body.maison:has(.sheet.show) #mnLay .mnDe{opacity:0;pointer-events:none}`;
    document.head.appendChild(s);
  }

  /* ----- l'horloge ----- */
  const svgEl = (t, a) => { const e = document.createElementNS(NS, t); for (const k in a) e.setAttribute(k, a[k]); return e; };
  function horloge(lay){
    H = document.createElement("div"); H.className = "mnHorloge"; H.setAttribute("aria-hidden", "true");
    const s = svgEl("svg", { viewBox: "0 0 200 200", fill: "none" });
    const traits = Array.from({ length: 30 }, (_, i) => { const c = i % 3, L = [6, 9, 13][c], x = 30 + (i * 37) % 142, y = 24 + (i * 53) % 90, d = [2.4, 1.5, .95][c] + (i % 4) * .08;
      return `<path class="rn${c}" style="--d:${d.toFixed(2)}s;--dl:-${((i * .37) % d).toFixed(2)}s" d="M${x} ${y} l${(-L * .33).toFixed(1)} ${L}" stroke="url(#mnRg)" stroke-width="${[.7, 1, 1.4][c]}" stroke-linecap="round" opacity="${[.45, .7, 1][c]}"/>`; }).join("");
    const gouttes = traits;
    const fines = Array.from({ length: 34 }, (_, i) => `<circle cx="${28 + (i * 83) % 144}" cy="${28 + (i * 47) % 144}" r="${[.4, .6, .8][i % 3]}" fill="rgba(200,240,250,.22)"/>`).join("");
    const pluie = fines + gouttes;
    const neige = Array.from({ length: 28 }, (_, i) => `<circle class="fl" style="animation-delay:${((i * 41) % 260) / 100}s" cx="${32 + (i * 59) % 136}" cy="${30 + (i * 67) % 130}" r="${[1.2, 1.6, 2][i % 3]}" fill="rgba(255,255,255,.8)"/>`).join("");
    const etoiles = Array.from({ length: 60 }, (_, i) => { const [x, y] = P(92, i * 6); return `<circle data-m="${i}" cx="${x.toFixed(2)}" cy="${y.toFixed(2)}" r="${i % 5 ? 1 : 1.7}"/>`; }).join("");
    s.innerHTML = `<defs><linearGradient id="mnRg" x1="1" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#bfeaf2" stop-opacity="0"/><stop offset=".6" stop-color="#bfeaf2" stop-opacity=".5"/><stop offset="1" stop-color="#e8fbff" stop-opacity=".95"/></linearGradient><clipPath id="mnHq"><circle cx="100" cy="100" r="80"/></clipPath><radialGradient id="mnHs" cx="50%" cy="30%" r="60%"><stop offset="0" stop-color="#e8b64a" stop-opacity=".55"/><stop offset="1" stop-color="#e8b64a" stop-opacity="0"/></radialGradient></defs>
<g clip-path="url(#mnHq)"><circle cx="100" cy="100" r="80" fill="rgba(10,36,46,.55)"/>
<g data-c="soleil"><circle class="pu" cx="100" cy="100" r="80" fill="url(#mnHs)"/></g>
<g data-c="nuages" fill="rgba(207,233,238,.16)"><path class="dr" d="${CL}" transform="translate(40 40) scale(4)"/><path class="dr" style="animation-delay:-3s" d="${CL}" transform="translate(70 75) scale(3.4)"/></g>
<g data-c="pluie">${pluie}</g><g data-c="neige">${neige}</g></g>
<g class="et">${etoiles}</g>
<g data-r="h"><circle cx="100" cy="8" r="8" fill="rgba(232,182,74,.25)"/><circle cx="100" cy="8" r="4" fill="#e8b64a"/></g>
<g data-r="s"><circle cx="100" cy="8" r="2.4" fill="#ffffff"/></g>
<text data-t="hm" x="100" y="108" text-anchor="middle" fill="#ffffff" style="font-size:40px;font-weight:500"></text>
<text data-t="me" x="100" y="128" text-anchor="middle" fill="#ffffff" style="font-size:11px;font-weight:400;letter-spacing:1.5px"></text>
<text data-t="da" x="100" y="144" text-anchor="middle" fill="rgba(207,233,238,.8)" style="font-size:9px;font-weight:400;letter-spacing:2px"></text>`;
    H.append(s); lay.append(H);
  }
  /* le ciel du moment : la météo que l'écran maison va déjà chercher (open-meteo), heure par heure */
  function ciel(){
    const c = LS.get("copilote_meteo", null), h = new Date().getHours();
    let code = null, t = null;
    try { const j = c.h.time.indexOf(today() + "T" + pad(h) + ":00"); if (j >= 0) t = Math.round(c.h.temperature_2m[j]); const k = c.d.time.indexOf(today()); if (k >= 0) code = c.d.weather_code[k]; } catch (e) {}
    const k = code == null ? "" : code >= 71 && code <= 77 || code === 85 || code === 86 ? "neige" : code >= 51 && code <= 67 || code >= 80 ? "pluie" : code >= 2 ? "nuages" : (h >= 7 && h < 19 ? "soleil" : "");
    const lib = { soleil: "ENSOLEILLÉ", nuages: "NUAGEUX", pluie: "PLUIE", neige: "NEIGE", "": code != null ? "CIEL CLAIR" : "" }[k];
    return { k, txt: [t != null ? t + "°" : "", lib].filter(Boolean).join(" · ") };
  }
  function tic(){
    if (!H || !H.isConnected) return;
    const d = new Date(), h = d.getHours(), m = d.getMinutes(), s = d.getSeconds(), q = sel => H.querySelector(sel);
    const rot = (g, a) => g.setAttribute("transform", `rotate(${a.toFixed(2)} 100 100)`);
    rot(q('[data-r="h"]'), (h % 12) * 30 + m * 0.5); rot(q('[data-r="s"]'), s * 6);
    if (H.dataset.m !== String(m)) {
      H.dataset.m = m;
      H.querySelectorAll(".et circle").forEach(c => c.setAttribute("fill", +c.dataset.m <= m ? "#9ef0f8" : "rgba(207,233,238,.22)"));
      q('[data-t="hm"]').textContent = pad(h) + ":" + pad(m);
      q('[data-t="da"]').textContent = J[d.getDay()] + " " + d.getDate() + " " + M[d.getMonth()];
      const c = ciel(); q('[data-t="me"]').textContent = c.txt;
      H.querySelectorAll("[data-c]").forEach(g => g.style.display = g.dataset.c === c.k ? "" : "none");
    }
  }

  /* ----- le dé ----- */
  function de(lay){
    D = document.createElement("div"); D.className = "mnDe"; D.setAttribute("role", "group"); D.setAttribute("aria-label", "Commandes de la maison : glisser pour tourner, toucher pour ouvrir");
    D.innerHTML = `<div class="mnDeR">${FACES.map((f, i) => `<button class="mnDeF" data-f="${i}" aria-label="${f.nom}"><svg viewBox="0 0 24 24"><path d="${f.d}"/></svg><b>${f.nom}</b><em></em></button>`).join("")}</div><div class="mnDePts">${FACES.map(() => "<i></i>").join("")}</div>`;
    sc = document.createElement("div"); sc.className = "mnDeSc";
    sc.innerHTML = SCENES.map(([k, n]) => `<button data-s="${k}">${n}</button>`).join("");
    sc.onclick = async e => { const b = e.target.closest("button[data-s]"); if (!b) return; e.stopPropagation(); sc.classList.remove("on"); try { toast("scène " + b.textContent.toLowerCase() + "…", "", null, 1500); await maisonScene(b.dataset.s); } catch (er) { toast("la scène n'a pas pu se faire"); } };
    lay.append(D, sc);
    let x0 = null;
    D.addEventListener("pointerdown", e => { x0 = e.clientX; touche = Date.now(); });
    D.addEventListener("pointerup", e => {
      if (x0 == null) return; const dx = e.clientX - x0; x0 = null; touche = Date.now();
      if (Math.abs(dx) > 30) { tourne(face + (dx < 0 ? 1 : -1)); return; }
      const b = e.target.closest(".mnDeF"); if (!b) return;
      if (+b.dataset.f !== ((face % 6) + 6) % 6) { tourne(+b.dataset.f + Math.round((face - +b.dataset.f) / 6) * 6); return; }   // une face de côté : elle vient devant
      ouvre(FACES[+b.dataset.f].id);
    });
    D.addEventListener("click", e => e.stopPropagation());
    document.addEventListener("pointerdown", e => { if (sc.classList.contains("on") && !e.target.closest(".mnDeSc,.mnDe")) sc.classList.remove("on"); }, true);
    place(); tourne(face, true);
  }
  const vignette = p => document.querySelector(`#mnLay .mnTuiles button[data-p="${p}"]`);
  function ouvre(id){
    if (id === "scenes") { sc.classList.toggle("on"); return; }
    sc.classList.remove("on");
    if (id === "reglages") { const b = $("bSet"); if (b) b.click(); return; }
    if (id === "chauf") { const w = document.querySelector("#mnLay .mnClim"); if (w && w.style.display !== "none") w.click(); else toast("chauffage non relié (Réglages › Connexions)"); return; }
    const b = vignette(id === "mus" ? "mus" : id); if (b) b.click(); else toast("aucun appareil pour cela dans Home Assistant (Réglages › Connexions › Maison)");
  }
  function tourne(n, sans){
    face = n; const k = ((n % 6) + 6) % 6; LS.set(DE_LS, k);
    const R = D.querySelector(".mnDeR"), w = R.offsetWidth || 200, a = w * 0.866;
    if (sans) R.style.transition = "none";
    R.style.transform = `translateZ(${-a}px) rotateY(${-60 * n}deg)`;
    if (sans) requestAnimationFrame(() => { R.style.transition = ""; });
    R.querySelectorAll(".mnDeF").forEach((f, i) => { f.style.transform = `rotateY(${60 * i}deg) translateZ(${a}px)`; f.classList.toggle("av", i === k); f.style.opacity = i === k ? 1 : .45; f.tabIndex = i === k ? 0 : -1; });
    D.querySelectorAll(".mnDePts i").forEach((p, i) => p.classList.toggle("av", i === k));
  }
  /* l'état de chaque face : relu dans les vignettes, le chauffage et l'heure */
  function etats(){
    if (!D || !D.isConnected) return;
    const F = D.querySelectorAll(".mnDeF");
    FACES.forEach((f, i) => {
      let t = "", on = false;
      if (f.id === "chauf") { const w = document.querySelector("#mnLay .mnClim b"); t = w ? w.textContent + " au salon" : "non relié"; }
      else if (f.id === "scenes") t = "bonjour · nuit…";
      else if (f.id === "reglages") t = "écran maison";
      else { const b = vignette(f.id), e = b && b.querySelector("em"); t = e ? e.textContent : "non relié"; on = !!(b && b.classList.contains("on")); }
      const em = F[i].querySelector("em"); if (em.textContent !== t) em.textContent = t;
      F[i].classList.toggle("on", on);
    });
    // trois minutes sans toucher : la face utile du moment revient devant
    if (Date.now() - touche > 180e3 && !sc.classList.contains("on")) {
      const h = new Date().getHours(), v = h >= 5 && h < 10 ? 4 : h >= 17 && h < 19 ? 0 : h >= 19 && h < 23 ? 2 : -1, k = ((face % 6) + 6) % 6;
      if (v >= 0 && v !== k) { let dl = (((v - k) % 6) + 6) % 6; if (dl > 3) dl -= 6; tourne(face + dl); }
    }
  }
  /* la largeur d'une carte du bas : l'horloge et le dé s'y calent */
  function place(){
    const r = document.documentElement.style, W = window.innerWidth, col = Math.round((W - 80 - 3 * 18) / 4);
    r.setProperty("--mnCol", col + "px");
    r.setProperty("--mnDeH", "172px");   // v202 : une taille fixe, sans rien lire de l'écran (la hauteur de la fenêtre varie sur l'iPad)
    if (D) tourne(face, true);
  }
  function monte(){
    const lay = document.getElementById("mnLay");
    if (TAB_ANDROID || !lay || !document.body.classList.contains("maison") || lay.querySelector(".mnHorloge")) return;
    css(); horloge(lay); de(lay); tic(); etats();
  }
  setInterval(() => { monte(); if (!document.hidden) { tic(); etats(); } }, 1000);
  setInterval(() => { if (D && D.isConnected) place(); }, 5000);
  window.addEventListener("resize", () => { if (D && D.isConnected) place(); });
  window.__mnDe = { monte, tourne: n => tourne(n), face: () => ((face % 6) + 6) % 6, ouvre };
})();

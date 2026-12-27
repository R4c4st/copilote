/* ---------- lot 24 · un seul Nestor ----------
   Tout ce qu'il dit au rond va au même cerveau que la conversation (Sonnet, mêmes souvenirs, même historique) :
   il range avec l'outil noter, répond, agit ou pose une question. La bulle ne s'ouvre que s'il a quelque chose à dire ;
   une simple note reste discrète (le bilan « 1 notée · annuler », comme avant). S'il ne répond pas, le tri rapide reprend. */
function jvUniqueOn(){ return CFG.jvUnique !== false && !!CFG.key; }
async function jvCerveau(text, src){
  if (JV.busy || !CFG.key || navigator.onLine === false || cvMonth().usd >= cvCap()) return false;
  try { ringState("think"); hint("un instant…"); } catch (e) {}
  try { await memUnlock(); } catch (e) {}
  const n0 = JV.view.length; let B = null; window.JV_MAISON_SILENCE = "";
  const phrase = p => { if (!B) { try { idle(); } catch (e) {} B = jvBulle(text, n0); } B.phrase(p); };
  const fc = jvFcOn() || jvFcDemande(text);   // lot 28 : pendant l'entretien, sa réponse ne repart jamais au tri rapide
  const ok = await cvSend(text, { voix: true, phrase, secours: !fc, cercle: true, src });
  if (!ok && fc && JV.view.length > n0) { try { idle(); } catch (e) {} B = B || jvBulle(text, n0); B.fin(JV.view.slice(n0)); return true; }
  if (!ok) { if (B) { try { jvBulleFerme(true); } catch (e) {} } return false; }
  try { idle(); } catch (e) {}
  const nv = JV.view.slice(n0);
  if (!B && nv.some(v => v.r === "p" || v.r === "e")) B = jvBulle(text, n0);   // une proposition ou un souci : la bulle le montre
  if (B) { if (!nv.some(v => v.r === "e") && !window.JV_MAISON_SILENCE) flashOk(); B.fin(nv); }
  return true;
}
var JV_NOTER_CATS = () => [...new Set([...Object.keys(CATS_PRO), ...Object.keys(CATS_PERSO)])];
function jvNoterTool(){
  return { name: "noter", description: "Range dans ses listes ce qu'il vient de dicter : tâches, appels, rendez-vous, mails et textos à préparer, mémos, idées, dépenses, articles de courses ; et coche, corrige ou supprime ce qui est déjà dans sa liste (updates, avec les id donnés dans <contexte>). S'applique tout de suite, il peut annuler d'un geste. N'écris pas de texte en plus, sauf si tu as quelque chose d'utile à lui dire.",
    input_schema: { type: "object", properties: {
      items: { type: "array", items: { type: "object", properties: {
        title: { type: "string", description: "Court, commence par un verbe à l'infinitif (courses : juste l'article)." },
        sp: { type: "string", enum: ["pro", "perso"] },
        cat: { type: "string", enum: JV_NOTER_CATS() },
        ch: { type: "string", description: "Chantier (pro) ou thème (perso), si connu." },
        u: { type: "integer", enum: [1, 2, 3] },
        due: { type: "string", description: "AAAA-MM-JJ, sinon vide." },
        time: { type: "string", description: "HH:MM, sinon vide." },
        pilier: { type: "boolean", description: "vrai pour une chose importante qu'il veut s'obliger à tenir (habitude, engagement envers lui-même) : protégée, jamais perdue en silence" },
        fixe: { type: "boolean", description: "vrai si l'heure ne bouge pas (rendez-vous, horaire imposé) ; sinon la chose glisse seule quand la journée se décale" },
        moment: { type: "string", enum: ["libre"], description: "« dès que j'ai un moment », « quand j'aurai cinq minutes », « dans la journée quand je peux » : pas d'heure ; Nestor choisit le premier créneau libre de son agenda." },
        note: { type: "string" },
        mail: { type: "object", description: "Pour cat mail ou message.", properties: { to: { type: "string" }, subject: { type: "string" }, body: { type: "string" }, via: { type: "string", description: "sms, wa, snap ou le nom de l'appli" } } },
        rec: { type: "string", enum: ["jour", "ouvre", "semaine", "mois", "an"] },
        rb: { type: "string", enum: ["info", "idee", "depense"] },
        amount: { type: "number" } },
        required: ["title", "cat", "sp"] } },
      updates: { type: "array", items: { type: "object", properties: {
        id: { type: "string" }, title: { type: "string" }, note: { type: "string" }, ch: { type: "string" },
        due: { type: "string" }, time: { type: "string" }, u: { type: "integer", enum: [1, 2, 3] },
        done: { type: "boolean" }, delete: { type: "boolean" } },
        required: ["id"] } } } } };
}
/* l'outil noter → les mêmes éléments que le tri d'avant, la même fin (agenda, espaces, bilan, annuler) ; renvoie ce qui a été fait, en clair */
function jvNoterApply(x, text, src, dejaDit){
  const ups = (Array.isArray(x && x.updates) ? x.updates : []).map(u => { const o = {}; for (const k of Object.keys(u || {})) if (u[k] !== "" && u[k] !== null) o[k] = u[k]; return o; });
  const r = aiNorm({ items: Array.isArray(x && x.items) ? x.items : [], updates: ups });
  const U = applyUpdates(r.updates);
  const dits = r.items.map(i => i.title + (i.due ? " (" + i.due + (i.time ? " " + i.time : "") + ")" : "")).concat(U.done.map(i => "fait : " + i.title));
  if (U.n > U.done.length) dits.push((U.n - U.done.length) + " modifié" + (U.n - U.done.length > 1 ? "s" : ""));
  captureFin(text, src === "texte" ? "texte" : "voix", undefined, { unique: true }, r.items, U, true, false, { dejaDit });
  return dits;
}
function jvSysUnique(){
  if (!jvUniqueOn()) return "";
  const learn = (CFG.learn || []).slice(-20).map(l => `- « ${l.t} » → type ${l.cat}, chantier ${l.ch || "aucun"}, urgence ${l.u}`).join("\n");
  const ctc = contacts().map(c => `- ${c.name}${c.role ? " : " + c.role : ""}`).join("\n");
  return `

Ce qu'il dit au rond : un seul ${jvNom()}
- Tout ce qu'il dit au rond t'arrive, avec ou sans ton nom. À toi de comprendre s'il veut noter quelque chose, te poser une question, te faire agir, ou plusieurs à la fois.
- Une chose à noter (tâche, appel, rendez-vous, mail ou texto à préparer, mémo, idée, dépense, courses, « c'est fait », correction d'une chose déjà notée) : appelle noter, SANS écrire de texte. L'appli confirme d'elle-même, en silence. N'écris du texte que si tu as vraiment quelque chose à ajouter : un conflit d'horaire, un doublon, une info liée utile, ou la réponse à sa question.
- Une question ou une demande d'action : réponds comme d'habitude, avec tes autres outils. Une phrase peut mélanger les deux : range avec noter et réponds en une phrase.
- Un vrai doute qui change le rangement (pro ou perso, quel chantier, quelle date, quelle personne) : ne note rien et pose UNE question très courte (« Pro ou perso ? », « Pour quel chantier ? »). Sa réponse t'arrive au rond : range alors le tout. Un petit doute : range quand même, dans l'espace ouvert.
- Une phrase incompréhensible, coupée, ou qui ressemble à une conversation captée autour de lui (radio, télé, quelqu'un d'autre) : ne note pas une bêtise, demande-lui en une phrase ce qu'il voulait.
- Il réfléchit souvent à voix haute : ne garde que ce qui sert à faire la chose (quoi, qui, où, quand, combien). Hésitations, justifications et récits ne se notent pas.
- Ce qu'il dicte se range avec noter. Garde proposer_rappel pour les rappels que tu poses toi-même en anticipant (heure de départ, bus), proposer_courses pour une liste de courses par rayon liée à un magasin, noter_idee_cadeau pour une idée de cadeau.

Règles de rangement (outil noter)
- Une action distincte = un item. title court, verbe à l'infinitif, compréhensible seul. N'invente rien. Corrige les erreurs évidentes de dictée (chantiers, personnes, matériel) grâce à ses souvenirs et ses contacts.
- u : 3 = aujourd'hui, bloquant, client qui attend ; 2 = cette semaine ; 1 = quand il pourra.
- due (AAAA-MM-JJ) et time (HH:MM) dans un moment réaliste : matin 09:00, après-midi 14:00, fin de journée 17:30. Un appel urgent sans heure : aujourd'hui dès que possible. Sans indice de date et pas urgent : pas de due.
- note : le détail utile en une ligne (référence, quantité, lieu, contrainte), en français parlé, jamais de date au format AAAA-MM-JJ. S'il hésite entre deux moments, prends le premier et mets l'autre dans note.
- Rendez-vous, réunion, visite (VPI), intervention, mise en service, coiffeur, médecin, aller chercher ou déposer quelqu'un à une heure : cat "rdv" avec due et time ; garde le lieu tel qu'il le dit.
- Mail à un contact : cat "mail" avec mail {to, subject, body}, rédigé dans SA façon d'écrire, avec seulement ce qu'il a dit, terminé par son prénom. Texto, WhatsApp, Snapchat : cat "message" avec mail {to, subject "", body court avec ses mots, via "sms", "wa" ou "snap"} ; une heure donnée = le moment de l'envoyer.
- Mémo (info à retenir, idée, dépense payée de sa poche) : cat "memo" avec rb "info", "idee" ou "depense" ; pour une dépense, amount en euros et due = le jour de la dépense.
- Courses : un item par article, cat "courses", sp "perso", title = l'article avec la quantité, sans verbe.
- Répétitif : rec "jour", "ouvre" (lundi-vendredi), "semaine", "mois" ou "an", et la prochaine occurrence dans due.
- C'est fait, j'y suis, c'est réglé : ne crée rien, mets l'élément de sa liste (id dans <contexte>) dans updates avec done true. Une correction (« non, plutôt jeudi », « c'est pour le client Dupont », « mets-le en urgent ») juste après une note porte sur ce qu'il vient de noter : updates avec seulement les champs qui changent, ou delete true pour annuler.
${jvTriEspaces()}
${CFG.profile ? "Sa fiche :\n" + CFG.profile + "\n" : ""}Contacts clés à qui il écrit :
${ctc || "(aucun)"}
Sa façon d'écrire ses mails :
${CFG.style || "(simple et direct)"}${learn ? "\nSes corrections passées (respecte sa façon de classer) :\n" + learn : ""}`;
}

/* ---------- lot 24 · ses curseurs de caractère, réglés à la voix et gardés ---------- */
/* v148 : un seul curseur « impertinence » remplace humour + impertinence (l'humour, c'est l'impertinence quand elle tombe à propos).
   Migration : la valeur = max(humour, impertinence) des anciennes ; le mot « humour » vise toujours le curseur unique. */
var JV_CURSEURS = { impertinence: "impertinence", concision: "concision", initiative: "initiative" };
var JV_CURS_ALIAS = { humour: "impertinence", impertinent: "impertinence", impertinence: "impertinence", concision: "concision", initiative: "initiative" };
var JV_CURS_DEF = { impertinence: 0, concision: 75, initiative: 75 };
function jvCurseurs(){
  const raw = CFG.jvCurseurs || {};
  if (Object.keys(raw).includes("humour")) {   // ancien double curseur : migré une fois, puis rangé sans « humour »
    const h = +raw.humour, i = raw.impertinence == null ? JV_CURS_DEF.impertinence : +raw.impertinence;
    const m = Object.assign({}, raw); delete m.humour; m.impertinence = Math.max(isNaN(h) ? 0 : h, isNaN(i) ? 0 : i);
    CFG.jvCurseurs = m; try { saveCfg(); } catch (e) {}
  }
  const c = Object.assign({}, JV_CURS_DEF, CFG.jvCurseurs || {}); delete c.humour;
  Object.defineProperty(c, "humour", { get(){ return this.impertinence; }, enumerable: false });   // ancien nom, lu par l'ancien code : même valeur
  return c;
}
function jvCurseurRegle(x){
  const k = JV_CURS_ALIAS[cvNorm(String((x && x.curseur) || "")).trim()] || ""; if (!JV_CURSEURS[k]) return null;
  const v = Math.round(+x.valeur); if (isNaN(v)) return null;
  const c = jvCurseurs(); c[k] = Math.max(0, Math.min(100, v)); CFG.jvCurseurs = c; saveCfg();
  try { paintCurseurs(); } catch (e) {}
  try { toast(`${k} ${c[k]} %`, "", null, 3000); } catch (e) {}
  return k;
}
var JV_CURSEUR_TOOLS = [{ name: "regler_curseur", description: "Règle un de tes curseurs de caractère quand il te le demande (« augmente ton humour de 10 % », « sois moins impertinent », « fais plus court »). L'humour et l'impertinence sont UN SEUL curseur : impertinence. valeur = la nouvelle valeur, de 0 à 100 (pour « +10 % », ajoute 10 points à la valeur actuelle). Gardé pour les prochaines conversations.",
  input_schema: { type: "object", properties: { curseur: { type: "string", enum: Object.keys(JV_CURSEURS) }, valeur: { type: "number" } }, required: ["curseur", "valeur"] } }];
function jvSysCurseurs(){
  const c = jvCurseurs();
  return `

Tes curseurs de caractère (il les règle lui-même, à la voix : utilise regler_curseur)
- Impertinence ${jvCalme() ? 0 : c.impertinence} % (un seul curseur : humour et impertinence, c'est la même chose), concision ${c.concision} %, initiative ${c.initiative} %.
${jvEchelle(c)}
- « Augmente ton humour de 10 % » ou « sois plus impertinent » = le curseur impertinence, valeur actuelle plus 10 points (entre 0 et 100). Confirme d'une phrase, déjà dans le nouveau ton.
- S'il réagit à une de tes remarques (« ça, c'était bon », « bof », « scolaire », « trop », « pas drôle », « j'aime quand tu… »), retiens-le avec gout_humour : ce qu'était la remarque, en quelques mots, et son verdict. Confirme d'une demi-phrase.` + jvSysHumour();
}
function paintCurseurs(){
  const box = $("cvCurs"); if (!box) return;
  const c = jvCurseurs();
  box.innerHTML = Object.keys(JV_CURSEURS).map(k => `<label class="small" style="display:flex;gap:10px;align-items:center;margin-top:8px"><span style="width:96px">${k}</span><input type="range" min="0" max="100" step="5" data-curs="${k}" value="${c[k]}" style="flex:1"><span style="width:42px;text-align:right" data-cursv="${k}">${c[k]} %</span></label>`).join("");
  box.querySelectorAll("[data-curs]").forEach(r => {
    r.oninput = () => { const v = box.querySelector(`[data-cursv="${r.dataset.curs}"]`); if (v) v.textContent = r.value + " %"; };
    r.onchange = () => { const c2 = jvCurseurs(); c2[r.dataset.curs] = +r.value; CFG.jvCurseurs = c2; saveCfg(); };
  });
}

/* ---------- lot 24 · une liste ou un texte : par mail, en fichier, copié ou partagé ---------- */
var JV_PARTAGE_TOOLS = [{ name: "partager", description: "Quand il veut récupérer ou transmettre un texte : une liste (courses, matériel, à faire…), un compte rendu, des références. « Copie-la dans un mail », « fais-en un fichier », « envoie-la à Julie », « partage-la ». S'exécute tout de suite sur son téléphone.",
  input_schema: { type: "object", properties: {
    comment: { type: "string", enum: ["mail", "fichier", "copier", "partager"], description: "mail : son appli mail s'ouvre, prête à envoyer ; fichier : un fichier texte .txt à enregistrer ou envoyer ; copier : dans le presse-papiers ; partager : le menu de partage (WhatsApp, SMS…)." },
    titre: { type: "string", description: "Titre court : objet du mail, nom du fichier." },
    contenu: { type: "string", description: "Le texte complet et propre, une ligne par élément. Vide si source = courses." },
    source: { type: "string", enum: ["texte", "courses"], description: "courses : sa liste de courses en cours, telle qu'elle est dans l'appli." },
    destinataire: { type: "string", description: "Pour un mail : le prénom d'un de ses contacts, ou une adresse." } },
    required: ["comment"] } }];
function jvTexteCourses(){
  const st = spaceState("perso"), L = (st.items || []).filter(i => i.cat === "courses" && !i.done);
  if (!L.length) return "";
  const par = {}; L.forEach(i => { const r = i.rayon || "autre"; (par[r] = par[r] || []).push(i.title); });
  return [...new Set(JV_RAYONS.concat(Object.keys(par)))].filter(r => par[r]).map(r => r + " :\n" + par[r].map(a => "- " + a).join("\n")).join("\n\n");
}
async function jvPartager(x){
  x = x || {};
  let txt = String(x.contenu || "").trim(), titre = String(x.titre || "").trim().slice(0, 80);
  if (x.source === "courses" || !txt) { txt = jvTexteCourses(); titre = titre || "Liste de courses"; }
  if (!txt) { toast("rien à partager pour l'instant", "", null, 4000); return; }
  titre = titre || "Liste";
  const nomF = (cvNorm(titre).replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "").slice(0, 40) || "liste") + ".txt";
  if (x.comment === "mail") {
    const d = String(x.destinataire || "").trim(), c = d && !/@/.test(d) ? findContact(d) : null;
    const to = /@/.test(d) ? d : c && c.email ? c.email : "";
    location.href = `mailto:${encodeURIComponent(to).replace(/%40/g, "@")}?subject=${encodeURIComponent(titre)}&body=${encodeURIComponent(txt)}`;
    if (d && !to) setTimeout(() => toast(`pas d'adresse pour ${d} : complète-la dans le mail`, "", null, 5000), 400);
    return;
  }
  if (x.comment === "fichier") {
    if (NATIVE) { tn("shareFile", { name: nomF, text: txt, title: "Enregistrer ou envoyer" }); return; }
    const f = new File([txt], nomF, { type: "text/plain" });
    try { if (navigator.canShare && navigator.canShare({ files: [f] })) { await navigator.share({ files: [f], title: titre }); return; } } catch (e) { if (e && e.name === "AbortError") return; }
    const a = document.createElement("a"); a.href = URL.createObjectURL(f); a.download = nomF; a.click(); return;
  }
  if (x.comment === "copier") {
    try { await navigator.clipboard.writeText(txt); toast("copié · prêt à coller", "", null, 3500); }
    catch (e) { toast("le presse-papiers refuse", "partager", () => jvPartager(Object.assign({}, x, { comment: "partager" })), 8000); }
    return;
  }
  if (NATIVE) { tn("share", { text: txt, title: titre, subject: titre }); return; }
  try { if (navigator.share) await navigator.share({ title: titre, text: txt }); else { await navigator.clipboard.writeText(txt); toast("copié"); } } catch (e) {}
}

/* ---------- lot 24 · le carnet d'évolutions : ce qu'il ne sait pas encore faire, pour la prochaine session avec Claude ---------- */
var JV_EVOL_TOOLS = [{ name: "noter_evolution", description: "Quand il te demande une chose qu'aucun de tes outils ne permet : note-la dans le carnet d'évolutions, que Claude lit à chaque session de développement. Décris la fonction voulue de façon générale, sans nom de proche, adresse ni détail personnel.",
  input_schema: { type: "object", properties: {
    demande: { type: "string", description: "La fonction voulue, en une ou deux phrases (« Pouvoir couper le Wi-Fi du téléphone à la voix »)." },
    exemple: { type: "string", description: "Facultatif : sa demande telle qu'il l'a formulée, sans détail personnel." } },
    required: ["demande"] } }];
const JV_EVOL_LS = "copilote_evolutions";
const JV_EVOL_PART = new Set();   // lot 1 : une demande en cours d'envoi ne repart pas
function jvEvolEnvoie(){
  if (!MEM.tok) return;
  const L = LS.get(JV_EVOL_LS, []) || [];
  L.filter(e => !e.env && !JV_EVOL_PART.has(e.at)).slice(0, 5).forEach(e => (JV_EVOL_PART.add(e.at), wFn({ action: "evolution", demande: e.d, contexte: e.ex || "" }, 10000).then(r => {
    if (r && r.ok) { const L2 = LS.get(JV_EVOL_LS, []) || [], m = L2.find(y => y.at === e.at && y.d === e.d); if (m) { m.env = true; LS.set(JV_EVOL_LS, L2); } }
  }).catch(() => {}).finally(() => JV_EVOL_PART.delete(e.at))));
}
function jvEvolution(x){
  const d = String((x && x.demande) || "").trim().slice(0, 600); if (d.length < 5) return;
  const L = LS.get(JV_EVOL_LS, []) || [];
  L.unshift({ d, ex: String((x && x.exemple) || "").trim().slice(0, 300), at: Date.now(), env: false }); LS.set(JV_EVOL_LS, L.slice(0, 60));
  jvEvolEnvoie();
  try { toast("noté pour Claude : " + d.slice(0, 70), "", null, 4500); } catch (e) {}
  try { paintCarnet(); } catch (e) {}
}
async function paintCarnet(){
  const box = $("cvCarnet"); if (!box) return;
  jvEvolEnvoie();
  const ST = { nouveau: "à étudier", prevu: "prévu", fait: "fait ✓", abandonne: "écarté" };
  let L = (LS.get(JV_EVOL_LS, []) || []).map(e => ({ d: e.d, at: e.at, st: e.env ? "nouveau" : "pas encore envoyé" }));
  if (MEM.tok) { try { const r = await wFn({ action: "evolutions" }, 8000); if (r && r.ok && Array.isArray(r.liste)) L = r.liste.map(e => ({ d: e.demande, at: Date.parse(e.cree), st: e.statut, n: e.note_claude })); } catch (e) {} }
  box.innerHTML = L.length ? L.slice(0, 15).map(e => `<div class="sub" style="padding:6px 0;border-bottom:1px solid var(--faint)"><span style="color:var(--fg)">${esc(e.d)}</span><br>${esc(ST[e.st] || e.st)} · ${new Date(e.at).toLocaleDateString("fr-FR")}${e.n ? " · " + esc(e.n) : ""}</div>`).join("")
    : `<p class="small">Rien pour l'instant. Quand ${esc(jvNom())} ne sait pas faire quelque chose, il le note ici.</p>`;
}

/* ---------- lot 25 · il apprend de toi : règles de tri et vocabulaire ----------
   Une règle (« Vinted : seulement l'arrivée avec le code ») vaut pour Nestor, pour le tri en coulisses (Haiku) et pour le « check ».
   Un mot retenu (un nom de client) passe en tête de la dictée Voxtral et dans ses consignes. */
function jvRegles(){ return (CFG.jvRegles || []).filter(r => r && r.s); }
function jvReglesTxt(){ return jvRegles().map(r => `- ${r.s} : ${r.t}${r.e === "ignorer" ? " (à ignorer complètement)" : r.e === "important" ? " (toujours important, en premier)" : ""}`).join("\n"); }
function jvRegleIgnore(m){ const t = busKey([m && m.who, m && m.app, m && m.body].join(" ")); return jvRegles().some(r => r.e === "ignorer" && busKey(r.s) && t.includes(busKey(r.s))); }
var JV_REGLE_TOOLS = [
  { name: "regle_tri", description: "Retient (ou retire) une règle de tri qu'il te donne pour ses messages, notifications et mails : « Vinted, seulement quand le colis est arrivé, avec le code », « ignore les pubs Fnac », « les messages de mon chef sont toujours importants ». Elle vaut tout de suite, pour toi et pour le tri en coulisses.",
    input_schema: { type: "object", properties: {
      sujet: { type: "string", description: "L'expéditeur, l'appli ou le type de message : « Vinted », « Fnac », un prénom." },
      regle: { type: "string", description: "La règle, courte et claire : « seulement l'arrivée du colis avec le code de retrait, pas les autres étapes »." },
      effet: { type: "string", enum: ["ignorer", "essentiel", "important"], description: "ignorer : ne jamais le remonter ; essentiel : seulement ce que dit la règle ; important : toujours le remonter en premier." },
      action: { type: "string", enum: ["ajouter", "retirer"] } },
      required: ["sujet", "action"] } },
  { name: "gout_humour", description: "Retient sa réaction à une de tes remarques (« ça, c'était bon », « scolaire », « trop », « pas drôle », « j'aime quand tu… ») : ton humour s'ajuste à lui pour la suite.",
    input_schema: { type: "object", properties: { remarque: { type: "string", description: "Ce qu'était la remarque ou le procédé, en quelques mots : « la litote sur son retard », « la pique sur ses chaussettes de golf »." }, verdict: { type: "string", enum: ["drole", "bof", "trop", "pas_drole", "scolaire"] }, action: { type: "string", enum: ["ajouter", "retirer"] } }, required: ["remarque", "verdict"] } },
  { name: "retenir_mot", description: "Retient un mot qu'il emploie et que la dictée écorche (nom de chantier, de client, de personne, de matériel, sigle) : la dictée l'entendra mieux ensuite. À utiliser quand il te corrige un mot mal compris ou te demande de retenir un nom.",
    input_schema: { type: "object", properties: { mot: { type: "string", description: "Le mot exact, bien écrit (un nom de client, de produit, de lieu)." }, action: { type: "string", enum: ["ajouter", "retirer"] } }, required: ["mot"] } }
];
function jvRegleApply(x){
  const sujet = String((x && x.sujet) || "").trim().slice(0, 60); if (!sujet) return;
  const L = jvRegles().filter(r => busKey(r.s) !== busKey(sujet));
  const eff = ["ignorer", "essentiel", "important"].includes(x.effet) ? x.effet : "essentiel";
  if (x.action !== "retirer") L.unshift({ s: sujet, t: String(x.regle || "").trim().slice(0, 200) || (eff === "ignorer" ? "ne jamais le remonter" : eff === "important" ? "toujours le remonter en premier" : "seulement l'essentiel"), e: eff, at: Date.now() });
  CFG.jvRegles = L.slice(0, 40); saveCfg(); try { paintApprend(); } catch (e) {}
  jrnAdd("regle_tri", { src: "conversation", raison: x.action === "retirer" ? "retirée" : eff, x: sujet + (x.regle ? " : " + x.regle : "") });
  try { toast(x.action === "retirer" ? `règle retirée : ${sujet}` : `règle retenue : ${sujet}`, "", null, 3500); } catch (e) {}
}
function jvHumour(){ return (CFG.jvHumour || []).filter(h => h && h.r); }
function jvHumourApply(x){
  const r = String((x && x.remarque) || "").trim().slice(0, 140); if (r.length < 3) return;
  const v = ["drole", "trop", "pas_drole", "scolaire", "bof"].includes(x.verdict) ? x.verdict : "drole";   // v148 : « bof » du carnet de blagues
  const L = jvHumour().filter(h => cvNorm(h.r) !== cvNorm(r));
  if (x.action !== "retirer") L.unshift({ r, v, at: Date.now() });
  CFG.jvHumour = L.slice(0, 24); saveCfg(); try { paintApprend(); } catch (e) {}
  try { toast(x.action === "retirer" ? "goût oublié" : v === "drole" ? "noté : ça l'a fait rire" : "noté : à éviter", "", null, 3000); } catch (e) {}
}
function jvSysHumour(){
  const H = jvHumour(); if (!H.length) return "";
  const ok = H.filter(h => h.v === "drole").map(h => h.r), ko = H.filter(h => h.v !== "drole").map(h => h.r + (h.v === "trop" ? " (trop)" : h.v === "scolaire" ? " (scolaire : évite ce genre)" : h.v === "bof" ? " (bof)" : " (pas drôle)"));
  return "\n- Ses retours sur ton humour (à suivre) :" + (ok.length ? "\n  · ça le fait rire : " + ok.join(" ; ") : "") + (ko.length ? "\n  · à éviter : " + ko.join(" ; ") : "");
}
function jvMotApply(x){
  const mot = String((x && x.mot) || "").trim().slice(0, 50); if (mot.length < 2) return;
  const L = (CFG.jvLexique || []).filter(m => cvNorm(m) !== cvNorm(mot));
  if (x.action !== "retirer") L.unshift(mot);
  CFG.jvLexique = L.slice(0, 40); saveCfg(); try { paintApprend(); } catch (e) {}
  try { toast(x.action === "retirer" ? `mot oublié : ${mot}` : `mot retenu : ${mot}`, "", null, 3000); } catch (e) {}
}
function jvSysApprend(){
  const r = jvReglesTxt(), m = (CFG.jvLexique || []).join(", ");
  return jvSysProches() + "\n\nCe qu'il t'apprend\n- S'il te donne une règle pour ses messages, notifications ou mails (« Vinted, seulement l'arrivée avec le code », « ignore… », « toujours important… »), retiens-la avec regle_tri et confirme d'une phrase.\n- S'il te corrige un mot mal compris par la dictée, ou te demande de retenir un nom, retiens-le avec retenir_mot.\n- Pour un check, un brief ou un point : les colis comptent seulement quand ils sont à retirer (avec le code) ; ne cite jamais les étapes intermédiaires (expédié, en transit, en cours de livraison)."
    + (r ? "\n\nSes règles de tri (à respecter partout : check, brief, messages)\n" + r : "")
    + (m ? "\n\nSon vocabulaire (la dictée peut l'écorcher : reconnais-le)\n" + m : "");
}
function paintApprend(){
  const box = $("cvApprend"); if (!box) return;
  const R = jvRegles(), M = CFG.jvLexique || [];
  box.innerHTML = (R.length ? R.map((r, i) => `<div class="sub" style="padding:6px 0;border-bottom:1px solid var(--faint);display:flex;gap:10px"><span style="flex:1;min-width:0"><span style="color:var(--fg)">${esc(r.s)}</span> · ${esc(r.t)}</span><button data-rdel="${i}">retirer</button></div>`).join("") : `<p class="small" style="margin:0 0 4px">Aucune règle. Dis par exemple : « Nestor, Vinted : seulement quand le colis est arrivé, avec le code ».</p>`)
    + `<div class="sub" style="margin-top:10px">Mots qu'il doit bien entendre : ${M.length ? M.map((m, i) => `<span style="color:var(--fg)">${esc(m)}</span> <button data-mdel="${i}" aria-label="retirer">×</button>`).join(" · ") : "aucun pour l'instant (dis « retiens le mot Verso »)"}</div>`;
  box.querySelectorAll("[data-rdel]").forEach(b => b.onclick = () => { const r = jvRegles()[+b.dataset.rdel]; if (r) jvRegleApply({ sujet: r.s, action: "retirer" }); });
  box.querySelectorAll("[data-mdel]").forEach(b => b.onclick = () => { const m = (CFG.jvLexique || [])[+b.dataset.mdel]; if (m) jvMotApply({ mot: m, action: "retirer" }); });
  const H = jvHumour(), hb = document.createElement("div"); hb.className = "sub"; hb.style.marginTop = "10px";
  hb.innerHTML = "Son humour : " + (H.length ? H.map((h, i) => `<span style="color:var(--fg)">${esc(h.r)}</span> (${h.v === "drole" ? "drôle" : h.v === "trop" ? "trop" : "pas drôle"}) <button data-hdel="${i}" aria-label="retirer">×</button>`).join(" · ") : "rien encore (dis « ça, c'était drôle » ou « trop » après une remarque)");
  box.appendChild(hb); hb.querySelectorAll("[data-hdel]").forEach(b => b.onclick = () => { const h = jvHumour()[+b.dataset.hdel]; if (h) jvHumourApply({ remarque: h.r, verdict: h.v, action: "retirer" }); });
}
/* ---------- lot 26 · le journal de bord : où il était, ce qu'il a fait ----------
   Ses lieux viennent de sa Timeline Google (fichier exporté du téléphone) et de ce que Nestor voit quand il s'en sert.
   Gardé chiffré dans le téléphone (clé de sa mémoire), jamais sur un serveur : Claude n'en reçoit que la réponse à une question.
   Un mois = { v: [[début, fin, lat, lon, source t|n, type maison|travail, nom]], a: [[début, fin, mode, mètres]] } */
const JR = { mois: new Map(), geo: null, dernier: 0 };
const jrMois = t => ymd(new Date(t)).slice(0, 7);
const jrIdx = () => LS.get("copilote_jr", null) || { m: {} };   // juste quels mois existent et combien de lieux (rien de lisible)
async function jrLire(m){   // une lecture ratée lève une erreur : on n'écrase jamais un mois qu'on n'a pas pu lire
  if (JR.mois.has(m)) return JR.mois.get(m);
  if (!MEM.key) throw new Error("verrou");
  const r = await kvGet("jr|" + m), o = r ? await memOpenRow(r) : { v: [], a: [] };
  JR.mois.set(m, o); return o;
}
async function jrEcrire(m, o){
  JR.mois.set(m, o); if (!MEM.key) return;
  try { await kvSet("jr|" + m, await memSeal("jr|" + m, o)); } catch (e) {}
  const x = jrIdx(); if (o.v.length || o.a.length) x.m[m] = o.v.length; else delete x.m[m]; LS.set("copilote_jr", x);
}
/* les coordonnées, quel que soit l'export : « 48.69°, 6.18° », « geo:48.69,6.18 », E7 ou {latitude, longitude} */
function jrCoord(x){
  if (!x) return null;
  if (typeof x === "object") { if (x.latLng) return jrCoord(x.latLng); if (x.latitudeE7 != null) return [x.latitudeE7 / 1e7, x.longitudeE7 / 1e7]; if (x.latitude != null) return [+x.latitude, +x.longitude]; return null; }
  const m = String(x).replace(/^geo:/, "").match(/(-?\d+(?:\.\d+)?)[^\d-]+(-?\d+(?:\.\d+)?)/);
  return m ? [+m[1], +m[2]] : null;
}
const jrType = t => /HOME/i.test(t || "") ? "maison" : /WORK/i.test(t || "") ? "travail" : "";
const jrMode = t => { t = String(t || "").toUpperCase(); return /VEHICLE|DRIV|CAR|TAXI|MOTOR/.test(t) ? "voiture" : /WALK|RUN|FOOT/.test(t) ? "marche" : /CYCL|BIK/.test(t) ? "vélo" : /BUS|TRAM|SUBWAY|METRO/.test(t) ? "transports" : /TRAIN|RAIL/.test(t) ? "train" : /FLY|PLANE/.test(t) ? "avion" : "autre"; };
const jrT = (s, ms) => Date.parse(s || "") || +ms || 0;
function jrParse(j){
  const V = [], A = [], c5 = x => Math.round(x * 1e5) / 1e5;
  const segs = Array.isArray(j) ? j : j && j.semanticSegments;   // export du téléphone (Android : objet ; iPhone : tableau)
  if (segs) for (const s of segs) {
    const t0 = jrT(s.startTime), t1 = jrT(s.endTime); if (!t0 || !t1) continue;
    if (s.visit) { const c = s.visit.topCandidate || {}, p = jrCoord(c.placeLocation); if (p) V.push([t0, t1, c5(p[0]), c5(p[1]), "t", jrType(c.semanticType), ""]); }
    else if (s.activity) { const c = s.activity.topCandidate || {}; A.push([t0, t1, jrMode(c.type), Math.round(+s.activity.distanceMeters || 0)]); }
  }
  for (const o of (j && j.timelineObjects) || []) {   // ancien export Takeout, un fichier par mois, avec les noms des lieux
    if (o.placeVisit) { const l = o.placeVisit.location || {}, d = o.placeVisit.duration || {}, p = jrCoord(l), t0 = jrT(d.startTimestamp, d.startTimestampMs), t1 = jrT(d.endTimestamp, d.endTimestampMs); if (p && t0 && t1) V.push([t0, t1, c5(p[0]), c5(p[1]), "t", jrType(l.semanticType), String(l.name || l.address || "").slice(0, 80)]); }
    else if (o.activitySegment) { const s = o.activitySegment, d = s.duration || {}, t0 = jrT(d.startTimestamp, d.startTimestampMs), t1 = jrT(d.endTimestamp, d.endTimestampMs); if (t0 && t1) A.push([t0, t1, jrMode(s.activityType), Math.round(+s.distance || 0)]); }
  }
  return { V, A };
}
/* l'import : la Timeline remplace ce qui venait d'elle sur la même période ; ce que Nestor a vu lui-même reste */
async function jrImporter(files){
  if (!MEM.key) return { erreur: "mémoire verrouillée" };
  const par = new Map(), get = m => par.get(m) || (par.set(m, { v: [], a: [] }), par.get(m));
  let lus = 0;
  for (const f of files) { let j = null; try { j = JSON.parse(await f.text()); } catch (e) { continue; } const r = jrParse(j); lus++; r.V.forEach(v => get(jrMois(v[0])).v.push(v)); r.A.forEach(a => get(jrMois(a[0])).a.push(a)); }
  let n = 0, du = "", au = "";
  for (const [m, x] of par) {
    const ts = x.v.map(v => v[0]).concat(x.a.map(a => a[0])), te = x.v.map(v => v[1]).concat(x.a.map(a => a[1]));
    const t0 = ts.reduce((a, b) => Math.min(a, b), Infinity), t1 = te.reduce((a, b) => Math.max(a, b), 0); let o; try { o = await jrLire(m); } catch (e) { continue; }
    o.v = o.v.filter(v => v[4] !== "t" || v[1] < t0 || v[0] > t1).concat(x.v).sort((a, b) => a[0] - b[0]);
    o.a = o.a.filter(a => a[1] < t0 || a[0] > t1).concat(x.a).sort((a, b) => a[0] - b[0]);
    await jrEcrire(m, o); n += x.v.length;
    if (!du || m < du) du = m; if (!au || m > au) au = m;
  }
  return { fichiers: lus, lieux: n, du, au };
}
/* ce que Nestor voit : chaque position qu'il obtient (au plus une toutes les 10 min) prolonge le lieu en cours ou en ouvre un */
async function jrPoint(p){
  if (!p || typeof p.lat !== "number" || !MEM.key || CFG.jvJournal === false) return;
  const t = Date.now(); if (t - JR.dernier < 10 * 60e3) return; JR.dernier = t;
  const m = jrMois(t), o = await jrLire(m), last = o.v.filter(v => v[4] === "n").pop();
  if (last && t - last[1] < 2 * 3600e3 && jvKm({ lat: last[2], lon: last[3] }, p) < 0.3) last[1] = t;
  else o.v.push([t, t, Math.round(p.lat * 1e5) / 1e5, Math.round(p.lon * 1e5) / 1e5, "n", "", ""]);
  await jrEcrire(m, o);
}
{ const _p = jvPos; jvPos = async function(){ const p = await _p.apply(this, arguments); try { jrPoint(p).catch(() => {}); } catch (e) {} return p; }; }
/* le nom d'un lieu : ses lieux à lui d'abord, puis maison / travail, puis l'adresse (IGN), gardée chiffrée pour la prochaine fois */
async function jrGeoCharge(){
  if (JR.geo) return JR.geo; JR.geo = new Map();
  try { const r = await kvGet("jrgeo"); if (r && MEM.key) for (const [k, v] of Object.entries(await memOpenRow(r))) JR.geo.set(k, v); } catch (e) {}
  return JR.geo;
}
async function jrGeoGarde(){ try { if (MEM.key && JR.geo) await kvSet("jrgeo", await memSeal("jrgeo", Object.fromEntries([...JR.geo].slice(-3000)))); } catch (e) {} }
async function jrInverse(lat, lon){
  const get = async idx => { try { const r = await fetch(`https://data.geopf.fr/geocodage/reverse?lon=${lon}&lat=${lat}&index=${idx}&limit=1`); const j = await r.json(), f = j.features && j.features[0]; if (!f) return null; const pr = f.properties || {}; return { label: pr.label || [].concat(pr.toponym || pr.name || []).join(" "), city: [].concat(pr.city || [])[0] || "", d: +pr.distance }; } catch (e) { return null; } };
  const [poi, adr] = await Promise.all([get("poi"), get("address")]);
  if (poi && poi.label && poi.d < 120) return poi.label + (poi.city && !poi.label.includes(poi.city) ? ", " + poi.city : "");
  if (adr && adr.label && !(adr.d > 1500)) return adr.label;
  return "";
}
function jrConnu(v){
  let best = null; for (const l of jvLieux()) { const km = jvKm({ lat: v[2], lon: v[3] }, l.g); if (km < 0.25 && (!best || km < best.km)) best = { km, nom: l.g.nom }; }
  return best ? best.nom : v[6] || (v[5] === "maison" ? "chez toi" : v[5] === "travail" ? "au travail" : "");
}
async function jrNoms(V){
  const G = await jrGeoCharge(), k = v => v[2].toFixed(3) + "," + v[3].toFixed(3), out = new Map(), manque = [], nb = new Map();
  for (const v of V) { const c = jrConnu(v); if (c) out.set(v, c); else if (G.has(k(v))) out.set(v, G.get(k(v))); else { manque.push(v); nb.set(k(v), (nb.get(k(v)) || 0) + 1); } }
  const uniq = [...new Map(manque.map(v => [k(v), v])).values()].sort((x, y) => nb.get(k(y)) - nb.get(k(x))).slice(0, 60);   // les lieux les plus fréquents d'abord
  for (let i = 0; i < uniq.length; i += 6) await Promise.all(uniq.slice(i, i + 6).map(async v => { const n = await jrInverse(+v[2].toFixed(4), +v[3].toFixed(4)); G.set(k(v), n || `vers ${v[2].toFixed(3)}, ${v[3].toFixed(3)}`); }));
  if (uniq.length) jrGeoGarde();
  for (const v of manque) out.set(v, G.get(k(v)) || `vers ${v[2].toFixed(3)}, ${v[3].toFixed(3)}`);
  return out;
}
async function jrPeriode(du, au){
  const a = new Date(du + "T00:00").getTime(), b = new Date(au + "T23:59:59").getTime(), V = [], A = [];
  const M = new Set(Object.keys(jrIdx().m).concat([...JR.mois.keys()]));
  for (const m of [...M].filter(m => m >= du.slice(0, 7) && m <= au.slice(0, 7)).sort()) {
    let o; try { o = await jrLire(m); } catch (e) { continue; }
    o.v.forEach(v => { if (v[1] >= a && v[0] <= b) V.push(v); }); o.a.forEach(x => { if (x[1] >= a && x[0] <= b) A.push(x); });
  }
  const T = V.filter(v => v[4] === "t");   // ce que Nestor a vu pendant une visite déjà dans la Timeline ne compte pas deux fois
  return { V: V.filter(v => v[4] === "t" || !T.some(t => v[0] >= t[0] - 6e5 && v[0] <= t[1] + 6e5)).sort((x, y) => x[0] - y[0]), A };
}
const jrH = t => new Date(t).toLocaleTimeString("fr-FR", { hour: "2-digit", minute: "2-digit" });
const JV_JOURNAL_TOOLS = [{ name: "journal", description: "Son journal de bord, gardé dans son téléphone : où il était (lieux et heures, d'après sa Timeline Google et ce que tu as vu quand il se servait de toi), ses trajets, ce qu'il a coché et noté, son agenda. Pour « où j'étais le… / en mars ? », « qu'est-ce que j'ai fait la semaine dernière ? », « raconte-moi ma semaine », ou avec lieu : « quand suis-je allé à… ? ». Réponds comme un récit bref, pas une liste brute.", input_schema: { type: "object", properties: {
  du: { type: "string", description: "premier jour, AAAA-MM-JJ" }, au: { type: "string", description: "dernier jour, AAAA-MM-JJ (par défaut : du)" },
  lieu: { type: "string", description: "pour retrouver les dates d'un lieu : un de ses lieux, un client, une ville, une adresse" } } } }];
async function toolJournal(x){
  if (!MEM.key) return { erreur: "mémoire verrouillée : le journal ne s'ouvre pas" };
  const ok = d => /^\d{4}-\d{2}-\d{2}$/.test(d || ""), auj = ymd(new Date());
  let du = ok(x.du) ? x.du : x.lieu ? "2000-01-01" : auj, au = ok(x.au) ? x.au : x.lieu && !ok(x.du) ? auj : du; if (au < du) [du, au] = [au, du];
  const idx = Object.keys(jrIdx().m).sort(), couv = idx.length ? `journal du ${idx[0]} au ${idx[idx.length - 1]} (mois)` : "journal encore vide : il peut importer sa Timeline Google dans Réglages → Nestor → Journal de bord";
  if (x.lieu) return jrChercheLieu(String(x.lieu).slice(0, 80), du, au, couv);
  const { V, A } = await jrPeriode(du, au), n = jvEcart(du, au) + 1, noms = await jrNoms(V);
  const items = (CFG.jvPro ? ["pro", "perso"] : ["perso"]).flatMap(sp => (spaceState(sp).items || []).map(i => ({ i, sp })));
  const km = L => { const s = {}; L.forEach(a => { if (a[3] > 0) s[a[2]] = (s[a[2]] || 0) + a[3]; }); return Object.entries(s).sort((p, q) => q[1] - p[1]).map(([m, d]) => `${m} ${Math.round(d / 1000)} km`).join(", "); };
  if (n <= 10) {
    const jours = [];
    for (let d = du; d <= au; d = jvAjoute(d, 1)) {
      const a = new Date(d + "T00:00").getTime(), b = a + 864e5, lieux = [];
      V.filter(v => v[1] >= a && v[0] < b).forEach(v => { const nom = noms.get(v), h = `${v[0] < a ? "00:00" : jrH(v[0])}${v[1] - v[0] > 9e5 ? "–" + (v[1] >= b ? "24:00" : jrH(v[1])) : ""}`, prev = lieux[lieux.length - 1]; if (prev && prev.nom === nom) prev.fin = v[1] >= b ? "24:00" : jrH(v[1]); else lieux.push({ nom, h, fin: "" }); });
      const fait = items.filter(({ i }) => i.done && i.doneAt && ymd(new Date(i.doneAt)) === d).map(({ i, sp }) => `${i.title} (${sp})`).slice(0, 12);
      const note = items.filter(({ i }) => i.created && ymd(new Date(i.created)) === d && !(i.done && i.doneAt && ymd(new Date(i.doneAt)) === d)).map(({ i, sp }) => `${i.title} (${sp})`).slice(0, 12);
      let agenda; if (n <= 3 && gOn()) { try { agenda = ((await jvAuPlus(gEvents(d), 4000)) || []).filter(e => !e.tempo).slice(0, 8).map(e => (e.allDay || !e.s ? "journée" : hm(e.s)) + " " + e.title); } catch (e) {} }
      const j = { jour: d, lieux: lieux.map(l => `${l.h.replace(/–.*/, "")}${l.fin ? "–" + l.fin : l.h.includes("–") ? l.h.slice(l.h.indexOf("–")) : ""} ${l.nom}`) };
      const t = km(A.filter(x => x[0] >= a && x[0] < b)); if (t) j.trajets = t;
      if (fait.length) j.coche = fait; if (note.length) j.note = note; if (agenda && agenda.length) j.agenda = agenda;
      if (!lieux.length && !fait.length && !note.length && !(agenda && agenda.length)) j.rien = "aucune trace ce jour-là";
      jours.push(j);
    }
    return { periode: du === au ? du : `du ${du} au ${au}`, jours, couverture: couv };
  }
  const par = new Map(); V.forEach(v => { const nom = noms.get(v), e = par.get(nom) || { j: new Set(), h: 0 }; e.j.add(ymd(new Date(v[0]))); e.h += Math.max(0, v[1] - v[0]); par.set(nom, e); });
  const lieux = [...par].sort((p, q) => q[1].j.size - p[1].j.size || q[1].h - p[1].h).slice(0, 20).map(([nom, e]) => { const js = [...e.j].sort(); return `${nom} : ${js.length} jour${js.length > 1 ? "s" : ""}${js.length > 1 ? ` (du ${js[0]} au ${js[js.length - 1]})` : ` (${js[0]})`}`; });
  const fait = items.filter(({ i }) => i.done && i.doneAt && ymd(new Date(i.doneAt)) >= du && ymd(new Date(i.doneAt)) <= au).length;
  return { periode: `du ${du} au ${au}`, jours_avec_traces: new Set(V.map(v => ymd(new Date(v[0])))).size, lieux, trajets: km(A) || undefined, taches_cochees: fait, couverture: couv, conseil: "pour le détail d'un jour, redemande avec du (et au) sur 10 jours au plus" };
}
async function jrChercheLieu(q, du, au, couv){
  let cible = null, rayon = 0.4;
  const l = jvLieu(q); if (l && l.g) cible = { lat: l.g.lat, lon: l.g.lon, nom: l.g.nom };
  else { const g = await jvGeocode(q); if (g && g.score >= 0.4) { cible = { lat: g.lat, lon: g.lon, nom: g.label }; if (g.city && busKey(g.label) === busKey(g.city)) rayon = 3; } }
  const k = busKey(q), { V } = await jrPeriode(du, au);
  const hits = V.filter(v => (cible && jvKm(cible, { lat: v[2], lon: v[3] }) < rayon) || (v[6] && busKey(v[6]).includes(k)));
  const jours = new Map(); hits.forEach(v => { const d = ymd(new Date(v[0])), e = jours.get(d); if (!e) jours.set(d, [v[0], v[1]]); else { e[0] = Math.min(e[0], v[0]); e[1] = Math.max(e[1], v[1]); } });
  const L = [...jours].sort((p, q2) => q2[0].localeCompare(p[0])).map(([d, [a, b]]) => `${d} ${jrH(a)}${b - a > 9e5 ? "–" + jrH(b) : ""}`);
  return { lieu: cible ? cible.nom : q, rayon_km: rayon, jours: L.slice(0, 40), total_jours: L.length, premiere_fois: L.length ? L[L.length - 1].slice(0, 10) : undefined, derniere_fois: L.length ? L[0].slice(0, 10) : undefined, couverture: couv, remarque: cible ? undefined : "lieu introuvable sur la carte : seuls les noms de l'ancienne Timeline ont été comparés" };
}
JV_LOCAL.journal = toolJournal; JV_ATTENTE.journal = "j'ouvre le journal…";
/* réglages : importer, voir ce qu'il y a, tout effacer */
function paintJournal(){
  const box = $("cvJournal"); if (!box) return;
  const m = Object.entries(jrIdx().m).sort(), n = m.reduce((s, [, x]) => s + x, 0);
  box.innerHTML = `<p class="small" style="margin:4px 0 6px">${m.length ? `${n.toLocaleString("fr-FR")} lieux, de ${m[0][0]} à ${m[m.length - 1][0]}. Demande-lui « où j'étais le 12 mars ? » ou « quand suis-je allé à Metz ? ».` : "Vide pour l'instant. Importe ta Timeline Google pour remonter le temps ; ensuite, il note où tu es quand il te sert."}</p>`
    + `<label class="small" style="display:flex;gap:10px;align-items:center;margin-top:4px"><input type="checkbox" id="cvJrChk" style="width:auto"${CFG.jvJournal !== false ? " checked" : ""}> il note où je suis quand il me sert (chiffré, dans le téléphone)</label>`
    + `<div class="foot" style="margin-top:8px;gap:8px;flex-wrap:wrap"><button id="cvJrImp">importer ma Timeline</button><button id="cvJrAide">comment l'exporter ?</button>${m.length ? '<button id="cvJrDel">tout effacer</button>' : ""}</div><p class="small" id="cvJrSt" style="margin:6px 0 0"></p>`;
  $("cvJrChk").onchange = () => { CFG.jvJournal = $("cvJrChk").checked; saveCfg(); };
  $("cvJrImp").onclick = () => { if (!MEM.key) return toast("ouvre d'abord sa mémoire"); $("cvJrIn").value = ""; $("cvJrIn").click(); };
  $("cvJrAide").onclick = () => { $("cvJrSt").textContent = "Sur le téléphone : Paramètres → Localisation → Services de localisation → Timeline → Exporter les données de la Timeline. Ça crée un fichier Timeline.json : importe-le ici. Les anciens exports Takeout (un fichier par mois) marchent aussi."; };
  const del = $("cvJrDel"); if (del) del.onclick = async () => {
    if (!del.dataset.sur) { del.dataset.sur = 1; del.textContent = "sûr ? touche encore"; setTimeout(() => { if (del.isConnected) { delete del.dataset.sur; del.textContent = "tout effacer"; } }, 4000); return; }
    for (const k of Object.keys(jrIdx().m)) { try { await kvDel("jr|" + k); } catch (e) {} }
    try { await kvDel("jrgeo"); } catch (e) {} JR.mois.clear(); JR.geo = null; LS.set("copilote_jr", { m: {} }); paintJournal(); toast("journal effacé");
  };
}
$("cvJrIn").onchange = async () => {
  const f = [...($("cvJrIn").files || [])]; if (!f.length) return;
  const st = $("cvJrSt"); if (st) st.textContent = "lecture de la Timeline…";
  try { const r = await jrImporter(f); if (r.erreur) toast(r.erreur); else toast(r.lieux ? `journal : ${r.lieux.toLocaleString("fr-FR")} lieux importés (${r.du} → ${r.au})` : "aucun lieu reconnu dans ce fichier", "", null, 6000); }
  catch (e) { toast("fichier illisible"); }
  paintJournal();
};
/* ---------- lot 27 · Nestor agit sur le téléphone ----------
   Ouvrir une appli marche avec toutes les versions ; le reste (Ne pas déranger, sonnerie, volume, lampe, musique, réglages, batterie)
   demande l'appli Android 0.4.0 (APK 17). Le Wi-Fi et le Bluetooth ne se coupent plus depuis une appli (Android 10+) : il ouvre leur panneau. */
const JV_TEL_ALIAS = { maps: "maps", "google maps": "maps", garmin: "garmin connect", whatsapp: "whatsapp", photos: "photos", appareil: "appareil photo", camera: "appareil photo", agenda: "agenda", calendrier: "agenda", horloge: "horloge" };
async function jvTelApp(nom){
  const r = await tn("getApps"), L = (r && r.apps) || [], k0 = busKey(nom), k = busKey(JV_TEL_ALIAS[k0] || k0); if (!k) return null;
  const lab = a => busKey(a.label || "");
  return L.find(a => lab(a) === k) || L.find(a => lab(a).startsWith(k)) || L.find(a => lab(a).includes(k)) || L.find(a => k.includes(lab(a)) && lab(a).length > 3) || null;
}
const JV_TEL_DIT = {
  ne_pas_deranger: v => v === "off" ? "Ne pas déranger coupé." : "Ne pas déranger activé.",
  sonnerie: v => v === "silence" ? "Téléphone en silencieux." : v === "vibreur" ? "Téléphone en vibreur." : "Sonnerie remise.",
  lampe: v => v === "off" ? "Lampe éteinte." : "Lampe allumée.",
  musique: v => v === "pause" ? "Musique en pause." : v === "suivant" ? "Morceau suivant." : v === "precedent" ? "Morceau précédent." : "Musique relancée.",
  reglage: v => "Je t'ouvre le panneau " + ({ wifi: "Wi-Fi", internet: "Internet", bluetooth: "Bluetooth", son: "du son", batterie: "de la batterie", localisation: "de localisation", affichage: "d'affichage", ne_pas_deranger: "d'autorisation" }[v] || "des réglages") + "."
};
async function jvTel(action, valeur){
  if (!NATIVE) return { erreur: "seulement dans l'appli Android" };
  const v = cvNorm(String(valeur == null ? "" : valeur)).trim().replace(/^(?:active|allume|on|oui|marche)$/, "on").replace(/^(?:coupe|desactive|eteins|off|non|arret)$/, "off").replace(/^silencieux$/, "silence").replace(/^precedente?$/, "precedent").replace(/^(?:reprise|play|relance)$/, "lecture");
  if (action === "ouvrir") {
    const a = await jvTelApp(valeur || ""); if (!a) return { erreur: `appli « ${valeur} » introuvable sur le téléphone` };
    return (await tnOk("openApp", { pkg: a.pkg })) ? { ok: true, dit: `${a.label} ouverte.` } : { erreur: `impossible d'ouvrir ${a.label}` };
  }
  if ((await jvNative()) < 17) return { erreur: "il faut la nouvelle appli Android (0.4.0) pour ça : elle se propose à l'ouverture, ou Réglages → appli Android" };
  let r = null; try { r = await tn("agir", { quoi: action, valeur: v }); } catch (e) { return { erreur: "le téléphone a refusé (" + String((e && e.message) || e).slice(0, 60) + ")" }; }
  if (r && r.besoin === "ndp") { try { await tn("agir", { quoi: "reglage", valeur: "ne_pas_deranger" }); } catch (e) {} return { erreur: "Android veut d'abord que tu autorises Nestor pour Ne pas déranger : je t'ouvre l'écran, active Nestor puis redemande." }; }
  if (!r || !r.ok) return { erreur: (r && r.erreur) || "le téléphone n'a pas répondu" };
  if (action === "volume") return { ok: true, dit: `Volume à ${r.niveau} %.` };
  if (action === "batterie") return { ok: true, dit: `Batterie à ${r.niveau} %${r.charge ? ", en charge" : ""}.` };
  return { ok: true, dit: (JV_TEL_DIT[action] || (() => "C'est fait."))(v) };
}
const JV_TEL_TOOLS = [{ name: "telephone", description: "Agir sur son téléphone Android, tout de suite quand il le demande : ouvrir une appli (Waze, Spotify, Garmin…), Ne pas déranger (on/off), sonnerie (normal, vibreur, silence), volume du son (0 à 100, plus, moins), lampe torche (on/off), musique (lecture, pause, suivant, precedent), ouvrir un panneau de réglage (wifi, bluetooth, internet, son, batterie, localisation, affichage), lire la batterie. Le Wi-Fi et le Bluetooth ne se coupent pas depuis une appli : ouvre leur panneau et dis-le. Confirme en quelques mots.", input_schema: { type: "object", properties: {
  action: { type: "string", enum: ["ouvrir", "ne_pas_deranger", "sonnerie", "volume", "lampe", "musique", "reglage", "batterie"] },
  valeur: { type: "string", description: "nom de l'appli ; on/off ; normal/vibreur/silence ; 0-100, plus, moins ; lecture/pause/suivant/precedent ; wifi/bluetooth/internet/son/batterie/localisation/affichage" } }, required: ["action"] } }];
JV_LOCAL.telephone = x => jvTel(String(x.action || ""), x.valeur); JV_ATTENTE.telephone = "je m'en occupe…";
/* les ordres directs : instantanés, sans passer par Claude */
const jvTelR = (nom, rx, action, valeur) => ({ nom, rx, pret: () => NATIVE, faire: async () => { const o = await jvTel(action, valeur); return o.erreur ? { err: o.erreur } : { dit: "Très bien. " + o.dit }; } });
JV_RACCOURCIS.push(
  jvTelR("lampe", /^(?:(?:allume|mets|active) (?:la )?(?:lampe(?: torche)?|torche)|lampe torche)$/, "lampe", "on"),
  jvTelR("lampe off", /^(?:eteins|coupe|arrete|desactive) (?:la )?(?:lampe(?: torche)?|torche)$/, "lampe", "off"),
  jvTelR("ndp", /^(?:mets|active|passe en) (?:le )?(?:mode )?ne pas deranger$/, "ne_pas_deranger", "on"),
  jvTelR("ndp off", /^(?:coupe|desactive|enleve|retire|arrete|sors du) (?:le )?(?:mode )?ne pas deranger$/, "ne_pas_deranger", "off"),
  jvTelR("pause", /^(?:pause|mets (?:la musique )?en pause|(?:arrete|coupe|stoppe) la musique)$/, "musique", "pause"),
  jvTelR("suivant", /^(?:(?:musique|chanson|morceau|titre) suivante?|suivant|passe au (?:morceau|titre) suivant)$/, "musique", "suivant"),
  jvTelR("lecture", /^(?:(?:remets|reprends|relance|lance) la musique|lecture)$/, "musique", "lecture"),
  jvTelR("vibreur", /^(?:mets|passe)(?: le (?:telephone|portable))? en (?:mode )?vibreur$/, "sonnerie", "vibreur"),
  jvTelR("silence", /^(?:mets|passe)(?: le (?:telephone|portable))? en (?:mode )?(?:silencieux|silence)$/, "sonnerie", "silence"),
  jvTelR("sonnerie", /^(?:remets|reactive) (?:la )?sonnerie$/, "sonnerie", "normal")
);
/* ---------- lot 28 · ses proches : des fiches, l'entretien « faisons connaissance » (Haiku), et les questions au fil de l'eau ----------
   Une fiche = un souvenir chiffré avec pe = { nom, surnom, lien, cat, tel, anniv, notes }. Les numéros viennent de ses contacts, jamais dictés. */
const JV_FC_MODEL = "claude-haiku-5-5";
const JV_PROCHE_CATS = ["famille", "ami", "golf", "travail", "quotidien", "autre"];
function jvProches(){ return [...MEM.items.values()].filter(i => i && i.pe && i.pe.nom); }
function jvProcheTxt(pe){ return `${pe.nom}${pe.surnom ? ` (« ${pe.surnom} »)` : ""} : ${pe.lien || pe.cat || "un proche"}${pe.tel ? ` · tél. ${pe.tel}` : ""}${pe.anniv ? ` · anniversaire le ${pe.anniv}` : ""}${pe.notes ? ` · ${pe.notes}` : ""}`; }
function jvProcheTrouve(n){
  const k = busKey(n); if (!k) return null; const L = jvProches(), p1 = s => busKey(s || "").split(" ")[0];
  return L.find(i => busKey(i.pe.nom) === k || busKey(i.pe.surnom || "") === k || (i.pe.alias || []).some(a => busKey(a) === k))
    || L.find(i => k.length > 2 && (p1(i.pe.nom) === k || p1(i.pe.surnom) === k)) || null;
}
/* « Titi », « ma sœur Julie » : pour appeler ou écrire, le nom complet et le numéro de sa fiche */
function jvProcheContact(n){
  try { const i = jvProcheTrouve(String(n || "").replace(/^(?:ma|mon|a|à)\s+/i, "")); return i && i.pe.tel ? { name: i.pe.nom, email: "", phone: i.pe.tel, role: i.pe.lien || "" } : null; } catch (e) { return null; }
}
function jvAnnivLit(s){
  s = cvNorm(String(s || "")).trim(); if (!s) return null;
  let m = s.match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/); if (m) return { j: +m[3], m: +m[2] };
  m = s.match(/^(\d{1,2})[\/.-](\d{1,2})(?:[\/.-]\d{2,4})?$/); if (m) return { j: +m[1], m: +m[2] };
  m = s.match(/^(\d{1,2})(?:er)?\s+([a-z]+)/); if (m && jvMoisNum(m[2]) > 0) return { j: +m[1], m: jvMoisNum(m[2]) };
  return null;
}
async function jvProcheApply(x){
  if (!MEM.key || !x) return null;
  const nom = String(x.nom || "").trim().slice(0, 80); if (nom.length < 2) return null;
  const old = jvProcheTrouve(nom) || (x.surnom ? jvProcheTrouve(x.surnom) : null);
  const cible = (JV_FC.cible || []).length === 1 ? JV_FC.cible[0] : ""; JV_FC.cible = [];   // lot 74 : une seule fiche par piste citée
  if (x.action === "ignorer") { CFG.jvFcIgnore = [...new Set([...(CFG.jvFcIgnore || []), nom, cible, String(x.aussi || "").trim()].filter(v => v && v.length > 1))].slice(-80); saveCfg(); return "ignoré"; }
  if (x.action === "retirer") { if (old) { await memForget([old.id]); try { paintProches(); } catch (e) {} } return old ? "retiré" : null; }
  const pe = Object.assign({}, old ? old.pe : {});
  const prend = (k, v, n) => { v = String(v == null ? "" : v).trim().slice(0, n); if (v) pe[k] = v; };
  // « Juju » ou « Julie » complète la fiche de Julie Martin sans la renommer ; « Julie Martin » complète celle de « Julie »
  pe.nom = !old ? nom : nom.length > old.pe.nom.length && busKey(nom).includes(busKey(old.pe.nom).split(" ")[0]) ? nom : old.pe.nom;
  prend("surnom", x.surnom, 40); prend("lien", x.lien, 80);
  { const deja = new Set([busKey(pe.nom), busKey(pe.surnom || "")]), al = [];
    [...(pe.alias || []), String(x.aussi || "").trim().slice(0, 60), cible].forEach(a => { const k = busKey(a); if (k && !deja.has(k)) { deja.add(k); al.push(a); } });
    if (al.length) pe.alias = al.slice(-6); } prend("notes", [pe.notes, x.notes].filter(Boolean).filter((v, i, a) => a.indexOf(v) === i).join(" ; "), 300);
  if (JV_PROCHE_CATS.includes(x.categorie)) pe.cat = x.categorie;
  const tel = String(x.telephone || "").replace(/[^\d+]/g, ""); if (tel.length >= 8) pe.tel = tel;
  const a = jvAnnivLit(x.anniversaire); if (a && a.j >= 1 && a.j <= 31 && a.m >= 1 && a.m <= 12) pe.anniv = `${a.j} ${JV_MOIS[a.m - 1]}`;
  const an = a ? { nom: pe.surnom || pe.nom, j: a.j, m: a.m } : old && old.an ? old.an : null;
  const row = { t: jvProcheTxt(pe), d: x.espace === "pro" || pe.cat === "travail" ? "pro" : "perso", pin: old ? !!old.p : !!x.pin, pe };
  if (an) row.an = an;
  if (old) await memForget([old.id]);
  await memRememberMany([row], "proches");
  try { paintProches(); } catch (e) {}
  return old ? "fiche complétée" : "fiche créée";
}
/* les gens qui lui écrivent ou l'appellent le plus : de quoi commencer l'entretien */
function jvFreqNote(who){
  const w = String(who || "").trim(); if (w.length < 2 || /^\+?[\d\s.()-]+$/.test(w)) return;
  const F = LS.get("copilote_freq", {}) || {}, k = busKey(w); if (!k) return;
  const e = F[k] || { w, n: 0 }; e.n++; e.at = Date.now(); F[k] = e;
  const keys = Object.keys(F); if (keys.length > 250) keys.sort((p, q) => (F[p].at || 0) - (F[q].at || 0)).slice(0, keys.length - 250).forEach(x => delete F[x]);
  LS.set("copilote_freq", F);
}
var FC_VU_LS = "copilote_fc_vu";   // lot 74 : combien de fois chaque piste a été demandée
function jvFcVu(){ const V = LS.get(FC_VU_LS, {}) || {}, lim = Date.now() - 30 * 864e5; Object.keys(V).forEach(k => { if ((V[k].at || 0) < lim) delete V[k]; }); return V; }
function jvFcPistesL(){
  const F = LS.get("copilote_freq", {}) || {}, ign = new Set((CFG.jvFcIgnore || []).map(busKey)), V = jvFcVu(), out = [];
  const libre = w => { const k = busKey(w); return k && !ign.has(k) && !jvProcheTrouve(w) && !(V[k] && V[k].n >= 2); };
  Object.values(F).sort((p, q) => q.n - p.n).forEach(e => { if (out.length < 8 && libre(e.w)) out.push({ w: e.w, lab: `${e.w} (${e.n} message${e.n > 1 ? "s" : ""} ou appel${e.n > 1 ? "s" : ""})` }); });
  try { contacts().forEach(c => { if (out.length < 12 && c.name && libre(c.name) && !out.some(o => busKey(o.w) === busKey(c.name))) out.push({ w: c.name, lab: `${c.name} (dans ses contacts clés)` }); }); } catch (e) {}
  return out;
}
function jvFcPistes(){ return jvFcPistesL().map(o => o.lab).join("\n") || "(aucune piste : pars des thèmes)"; }
/* la question de Nestor cite une piste : on la compte, et la réponse qui suit lui est rattachée */
function jvFcCible(txt){
  const q = " " + busKey(txt) + " "; if (q.trim().length < 2) return [];
  const L = jvFcPistesL().filter(o => { const k = busKey(o.w); return k && q.includes(" " + k + " "); });
  if (L.length) { const V = jvFcVu(); L.forEach(o => { const k = busKey(o.w); V[k] = { w: o.w, n: ((V[k] && V[k].n) || 0) + 1, at: Date.now() }; }); LS.set(FC_VU_LS, V); }
  return L.map(o => o.w);
}
function jvProchesListe(max){
  return jvProches().slice(0, max || 60).map(i => `${i.pe.surnom ? i.pe.surnom + " = " : ""}${i.pe.nom} (${i.pe.lien || i.pe.cat || "proche"}${i.pe.tel ? ", tél. connu" : ""}${i.pe.anniv ? ", anniversaire " + i.pe.anniv : ""})`).join("\n");
}
/* l'entretien : une question à la fois, Haiku, une fiche par personne ; « on arrête » pour finir */
const JV_FC = { on: false, from: 0, at: 0, n: 0 };
const jvFcOn = () => JV_FC.on && Date.now() - JV_FC.at < 15 * 60e3;   // un quart d'heure sans réponse : mis de côté, il reprendra où il en était
const jvFcDemande = t => { const n = jvNorm34(t); return n.split(" ").length <= 8 && /^(?:(?:nestor|jarvis|bon|alors|allez|ok|et si|si) )*(?:(?:faisons|on fait|on pourrait faire|fais|faire|on va faire) (?:plus ample )?connaissance(?: (?:maintenant|un peu|ensemble))?|apprends? a me connaitre|parlons de mes proches)$/.test(n); };   // « rappelle-moi de faire connaissance avec le voisin » reste une tâche
function jvFcDebut(){ Object.assign(JV_FC, { on: true, from: JV.msgs.length, at: Date.now(), n: 0 }); }
function jvFcFin(){ JV_FC.on = false; try { paintProches(); } catch (e) {} }
const JV_FC_SYS = `Tu es Nestor, son majordome : tutoiement, jamais « monsieur », phrases courtes, à l'oral, flegme britannique. C'est l'entretien « Faisons connaissance » : tu apprends à le connaître, lui et ses fréquentations, pour anticiper ensuite.
Comment tu mènes l'entretien
- Une seule question courte à la fois, et ta réponse finit toujours par elle, avec un point d'interrogation : son micro se rouvre tout seul.
- Range chaque réponse : une personne avec fiche_proche (une fiche par personne) ; tout ce qui le concerne lui (goûts, habitudes, rythme) avec portrait (un fait par appel, dans ses mots). Les deux si la réponse parle des deux. Dans la même réponse que la question, jamais l'outil seul.
- Creuse avant de changer de sujet : quoi précisément, quand, avec qui, à quelle fréquence, où. Un « j'aime la musique » appelle les artistes, les moments, le rythme.
- Les thèmes : proches (famille, amis), table (ce qu'il aime manger, quand, où, avec qui), films (et séries), musique (quoi, quand, rythme d'écoute), journées (réveil, repas, soirées, week-ends), loisirs, gens (relations, collègues, voisins), travail, envies (projets, voyages, ce qu'il voudrait changer). <themes> dit ce que chacun contient : va vers le plus vide, sauf s'il en choisit un ou demande d'en changer.
- <pistes> : les gens qui lui écrivent le plus et qu'il ne t'a pas présentés. Quand la personne vient de là, mets dans aussi le nom exact de la piste. Réponse pas claire : passe, sans redemander.
- Les numéros ne te regardent pas : n'en lis, n'en écris et n'en fais dicter aucun. <contacts_trouves> donne les noms trouvés ; quand un seul correspond, le téléphone rattache le numéro seul : ne demande aucune confirmation. Plusieurs : demande lequel, par les noms.
- Ne redemande jamais ce qui est dans <proches>, <portrait>, <souvenirs> ou <deja_demande>. <reprise> : la question restée en suspens la dernière fois ; repars de là.
- Il réfléchit à voix haute : ignore les hésitations et les mots mal transcrits.
- Seul son stop referme l'entretien (« on arrête », « stop », « ça suffit », « c'est bon pour aujourd'hui ») : alors fin_entretien et une phrase de bilan, sans question. Un « non » ou « je ne sais pas » ne referme jamais l'entretien, pas plus que « c'est tout », « personne d'autre », une digression ou une remarque : tu passes à autre chose.
- Si <jarvis> est là, tu peux glisser avant la question une courte pointe d'humour de machine (naïf, froid, littéral, très poli), seulement si ce qu'il vient de dire s'y prête ; sinon rien. La cible c'est lui. Jamais sur la santé, la famille, l'argent, un deuil, une peine. N'invente aucun fait.
- Deux phrases au plus. Pas de liste, pas de mise en forme, aucune balise.`;
const JV_PROCHE_TOOLS = [
  { name: "fiche_proche", description: "Crée ou complète la fiche d'un de ses proches (famille, amis, golf, collègues, médecin, artisans…) : nom, surnom, lien, catégorie, numéro trouvé dans ses contacts, anniversaire, détails utiles. action ignorer : il ne veut pas en parler (on ne le lui redemandera plus) ; retirer : oublier la fiche.",
    input_schema: { type: "object", properties: {
      nom: { type: "string", description: "Nom complet si connu (« Julie Martin »), sinon le prénom." },
      surnom: { type: "string", description: "Comment il l'appelle (« Titi », « ma grande »)." },
      lien: { type: "string", description: "Qui c'est pour lui, en quelques mots." },
      categorie: { type: "string", enum: JV_PROCHE_CATS },
      telephone: { type: "string", description: "Seulement un numéro trouvé avec chercher_contact et confirmé." },
      anniversaire: { type: "string", description: "JJ/MM, ou « 12 mars »." },
      notes: { type: "string", description: "Détails utiles pour plus tard." },
      aussi: { type: "string", description: "Le nom tel qu'il apparaît dans <pistes> ou dans ses messages (« Ju 🌸 », « Marc Boulot »), quand il diffère du nom : c'est ainsi que Nestor le reconnaît ensuite." },
      espace: { type: "string", enum: ["perso", "pro"] },
      action: { type: "string", enum: ["ajouter", "ignorer", "retirer"] } },
      required: ["nom"] } },
  { name: "chercher_contact", description: "Cherche une personne dans les contacts de son téléphone (prénom ou nom) et rend les noms et numéros trouvés.",
    input_schema: { type: "object", properties: { nom: { type: "string" } }, required: ["nom"] } }
];
const JV_FC_TOOLS = JV_PROCHE_TOOLS.concat([{ name: "fin_entretien", description: "Termine l'entretien « Faisons connaissance » quand il veut arrêter.", input_schema: { type: "object", properties: {} } }]);
JV_LOCAL.chercher_contact = async x => {
  if (!NATIVE) return { erreur: "seulement dans l'appli Android" };
  const q = String((x && x.nom) || "").trim().split(/\s+/)[0]; if (q.length < 2) return { erreur: "nom trop court" };
  const r = await tn("searchContacts", { q }), L = ((r && r.contacts) || []).filter(c => c.phones && c.phones.length).slice(0, 5);
  return L.length ? { contacts: L.map(c => ({ nom: c.name, telephone: c.phones[0] })) } : { contacts: [], remarque: "personne de ce nom dans ses contacts" };
};
JV_ATTENTE.chercher_contact = "je regarde tes contacts…";
function jvSysProches(){
  return "\n\nSes proches\n- Le <contexte> liste ses proches avec leurs surnoms : un surnom (« Titi »), « ma sœur », « mon pote du golf » désignent quelqu'un de cette liste. Pour appeler ou écrire, sers-toi de son nom complet.\n- Quand il te dit quelque chose d'utile sur quelqu'un (qui c'est, son surnom, son anniversaire, une habitude), range-le avec fiche_proche ; pour son numéro, chercher_contact, jamais dicté.\n- Au fil de l'eau : quand un prénom absent de cette liste revient dans ses messages ou ses dictées et que ça compte, demande-lui une seule fois, en fin de réponse, « Qui est X ? », puis range sa réponse (« laisse tomber » : fiche_proche avec action ignorer). Une seule question de ce genre par conversation, jamais pendant une urgence.\n- « Faisons connaissance » lance un entretien à part, mené par une autre partie de Nestor : n'y réponds pas toi-même.";
}
/* réglages → Mémoire et journal → Mes proches */
let JV_PR_EDIT = null;
function paintProches(){
  const box = $("cvProches"); if (!box) return;
  const L = jvProches().sort((a, b) => (JV_PROCHE_CATS.indexOf(a.pe.cat) - JV_PROCHE_CATS.indexOf(b.pe.cat)) || a.pe.nom.localeCompare(b.pe.nom));
  box.innerHTML = `<div class="foot" style="margin-top:4px"><p class="small" style="margin:0;flex:1;min-width:0">${L.length ? `${L.length} fiche${L.length > 1 ? "s" : ""}.` : "Aucune fiche pour l'instant."} Le plus simple : un entretien à la voix, une question à la fois.</p><button class="ok" id="cvFcGo">faire connaissance</button></div>`
    + (L.length ? L.map(i => `<div class="it" style="padding:9px 0"><span class="dot" style="opacity:.6"></span><div class="tx" style="flex:1;min-width:0"><div class="tt" style="font-size:15.5px">${esc(i.pe.nom)}${i.pe.surnom ? ` <span style="color:var(--mut)">« ${esc(i.pe.surnom)} »</span>` : ""}</div><div class="sub">${esc([i.pe.lien || i.pe.cat, i.pe.tel, i.pe.anniv ? "anniv. " + i.pe.anniv : "", i.pe.notes].filter(Boolean).join(" · "))}</div><div class="sub" style="margin-top:4px"><button data-pre="${i.id}">modifier</button> <button data-prd="${i.id}" style="margin-left:14px">oublier</button></div></div></div>`).join("") : "")
    + `<div class="lab" style="margin-top:14px">${JV_PR_EDIT ? "Modifier la fiche" : "Ajouter un proche"}</div>
      <input id="cvPrNom" placeholder="nom (ex. Julie Martin)"><input id="cvPrSur" placeholder="surnom (comment tu l'appelles)" style="margin-top:6px"><input id="cvPrLien" placeholder="qui c'est pour toi (ex. ma sœur aînée)" style="margin-top:6px">
      <div class="two"><div><input id="cvPrTel" placeholder="téléphone" inputmode="tel" style="margin-top:6px"></div><div><input id="cvPrAn" placeholder="anniversaire (JJ/MM)" style="margin-top:6px"></div></div>
      <select id="cvPrCat" style="margin-top:6px">${JV_PROCHE_CATS.map(c => `<option value="${c}">${c}</option>`).join("")}</select>
      <div class="foot" style="margin-top:10px"><div class="l">${NATIVE ? '<button id="cvPrPick">depuis mes contacts</button>' : ""}${JV_PR_EDIT ? '<button id="cvPrNo">annuler</button>' : ""}</div><button class="ok" id="cvPrOk">${JV_PR_EDIT ? "enregistrer" : "ajouter"}</button></div>`;
  const e = JV_PR_EDIT && MEM.items.get(JV_PR_EDIT);
  if (e && e.pe) { $("cvPrNom").value = e.pe.nom || ""; $("cvPrSur").value = e.pe.surnom || ""; $("cvPrLien").value = e.pe.lien || ""; $("cvPrTel").value = e.pe.tel || ""; $("cvPrAn").value = e.an ? `${pad(e.an.j)}/${pad(e.an.m)}` : ""; $("cvPrCat").value = e.pe.cat || "autre"; }
  $("cvFcGo").onclick = () => jvFcLance();
  box.querySelectorAll("[data-pre]").forEach(b => b.onclick = () => { JV_PR_EDIT = b.dataset.pre; paintProches(); try { $("cvPrNom").focus(); } catch (er) {} });
  box.querySelectorAll("[data-prd]").forEach(b => b.onclick = () => { if (b.dataset.sure) memForget([b.dataset.prd]).then(paintProches); else { b.dataset.sure = "1"; b.textContent = "sûr ? touche encore"; } });
  const no = $("cvPrNo"); if (no) no.onclick = () => { JV_PR_EDIT = null; paintProches(); };
  const pk = $("cvPrPick"); if (pk) pk.onclick = async () => { try { const k = await tn("pickContact"); if (k && !k.cancelled && k.name) { $("cvPrNom").value = k.name; if (k.phone) $("cvPrTel").value = k.phone; } } catch (er) {} };
  $("cvPrOk").onclick = async () => {
    const x = { nom: $("cvPrNom").value, surnom: $("cvPrSur").value, lien: $("cvPrLien").value, telephone: $("cvPrTel").value, anniversaire: $("cvPrAn").value, categorie: $("cvPrCat").value };
    if (String(x.nom).trim().length < 2) return toast("il me faut au moins un nom");
    const ed = JV_PR_EDIT && MEM.items.get(JV_PR_EDIT);
    if (ed) { x.notes = ed.pe && ed.pe.notes; x.espace = ed.d; x.pin = !!ed.p; await memForget([ed.id]); }   // ses notes, son espace et son épingle le suivent
    JV_PR_EDIT = null; const r = await jvProcheApply(x); if (r) toast(r);
  };
}
/* le bouton : Nestor ouvre l'entretien à la voix, comme si tu lui avais dit « faisons connaissance » */
async function jvFcLance(){
  if (!CFG.key) return toast("il faut ta clé Claude");
  try { hide(); } catch (e) {}
  setTimeout(async () => { try { const ok = await jvCerveau("Faisons connaissance.", "voix"); if (!ok) { openConv(); setTimeout(() => cvSend("Faisons connaissance."), 300); } } catch (e) {} }, 120);
}
/* ---------- lot 29 · le fond d'écran animé (appli Android ≥ 18) ----------
   Un décor et une scène (dossier fonds/v2/), rangés dans le téléphone, dessinés en direct par le fond d'écran « Nestor » d'Android.
   La place du widget reste libre ; en pause dès que l'écran d'accueil n'est plus visible. */
const FD_V2 = PWA_URL + "fonds/v2/";
const FD_LISTE = [{ id: "voie-lactee", nom: "Voie lactée" }, { id: "reseau-neuronal", nom: "Réseau neuronal" }, { id: "nuit", nom: "Nuit de Nestor" }, { id: "art-deco", nom: "Art déco" }];
let FD_SEL = null, FD_OCC = false;
async function paintFond(){
  const box = $("fdBox"); if (!box) return;
  box.style.display = NATIVE ? "" : "none"; if (!NATIVE) return;
  const nv = await jvNative(); let st = null;
  if (nv >= 18) st = await tn("fondEtat");
  $("fdGyro").checked = CFG.fondGyro !== false;
  if (!FD_SEL) FD_SEL = (st && st.nom) || CFG.fondNom || "voie-lactee";
  $("fdList").innerHTML = FD_LISTE.map(f => `<div><button data-fd="${f.id}" class="${f.id === FD_SEL ? "on" : ""}" style="background-image:url('${FD_V2}${f.id}-apercu.jpg')" aria-label="${esc(f.nom)}"></button><span>${esc(f.nom)}</span></div>`).join("");
  $("fdList").querySelectorAll("[data-fd]").forEach(b => b.onclick = () => { FD_SEL = b.dataset.fd; paintFond(); });
  const enPlace = st && st.actif && (st.scene || st.fichier) ? FD_LISTE.find(f => f.id === st.nom) : null;
  if (!FD_OCC) $("fdSt").textContent = nv < 18 ? "Il faut la nouvelle appli Android (0.5.0) : elle se propose à l'ouverture, ou « mettre à jour » ci-dessus."
    : enPlace ? `En place : ${enPlace.nom}. Choisis-en un autre pour le remplacer.` : nv >= 19 ? "Il vit et réagit à Nestor : une étoile d'or par chose réglée aujourd'hui, une lueur avant un rappel, des influx pour les messages en attente. En pause dès que l'écran d'accueil n'est plus visible." : "Une boucle de 12 secondes, en pause dès que l'écran d'accueil n'est plus visible.";
  $("fdGo").disabled = nv < 18 || FD_OCC;
  $("fdGo").textContent = enPlace && enPlace.id === FD_SEL ? "remettre ce fond" : "mettre en fond d'écran";
}
async function fondPoser(){
  const f = FD_LISTE.find(x => x.id === FD_SEL); if (!f || FD_OCC) return;
  if ((await jvNative()) < 18) return paintFond();
  FD_OCC = true; $("fdGo").disabled = true; $("fdSt").textContent = `Je télécharge « ${f.nom} »…`;
  try {
    const v2 = (await jvNative()) >= 19;   // lot 30 : le fond qui se dessine en direct ; avant, la boucle vidéo
    if (!v2) throw new Error("mets l'appli à jour pour ce fond");   // lot 41 : la boucle vidéo des premières versions est retirée
    const r = !TN ? null : await TN.fondScene({ decor: FD_V2 + f.id + ".jpg", scene: FD_V2 + f.id + ".json", nom: f.id });   // directement : tn() avalerait l'erreur
    if (v2) fondSync(true);
    if (!r || !r.ok) throw new Error("le téléchargement n'a pas abouti");
    CFG.fondNom = f.id; saveCfg();
    const st = await tn("fondEtat");
    if (st && st.actif) $("fdSt").textContent = `C'est fait : « ${f.nom} » prend place dès ton retour sur l'écran d'accueil.`;
    else if (await tnOk("fondChoisir")) $("fdSt").textContent = `« ${f.nom} » est prêt. Dans l'écran qui s'ouvre, touche « Appliquer ».`;
    else $("fdSt").textContent = `« ${f.nom} » est prêt. Choisis « Nestor » dans les fonds d'écran animés du téléphone.`;
  } catch (e) { $("fdSt").textContent = "Raté : " + String((e && e.message) || e).slice(0, 140); }
  FD_OCC = false; $("fdGo").disabled = false;
}
$("fdGo").onclick = fondPoser;
$("fdGyro").onchange = e => { CFG.fondGyro = e.target.checked; saveCfg(); fondSync(true); };
/* lot 30 : ce que le fond montre de Nestor. Les dates des choses réglées (le fond compte celles du jour, même après minuit)
   et les rappels du moment (passés depuis moins de 6 h ou à venir dans les 48 h) ; le fond calcule seul « proche » et « en retard ». */
var FD_SIG = "";   // var : render() peut l'appeler avant que cette ligne soit lue
function fondSync(force){
  if (!NATIVE) return;
  const now = Date.now(), or = [], rap = [];
  for (const sp of ["pro", "perso"]) for (const i of spaceState(sp).items || []) {
    if (isList(i) || isMemo(i)) continue;
    if (i.done) { if (i.doneAt && now - i.doneAt < 36 * 3600e3) or.push(i.doneAt); continue; }
    if (i.due && i.time) { const t = new Date(i.due + "T" + i.time).getTime(); if (t && t > now - 6 * 3600e3 && t < now + 48 * 3600e3) rap.push(t); }
  }
  or.sort(); rap.sort();
  const cerveau = fondCerveau(), gyro = CFG.fondGyro !== false;
  const sig = or.join(",") + "|" + rap.join(",") + "|" + JSON.stringify(cerveau) + "|" + gyro;
  if (!force && sig === FD_SIG) return; FD_SIG = sig;
  const d = { or: or.slice(-60), rappels: rap.slice(0, 40), gyro };
  if (cerveau) d.cerveau = cerveau;
  tn("fondNestor", d);
}
/* le cerveau du fond : un neurone par souvenir ou fiche, avec sa force. Rien de lisible : un numéro tiré de l'identifiant
   et un nombre de 20 à 100. La force monte quand Nestor ressert la fiche, redescend avec le temps, sans jamais disparaître.
   null tant que la mémoire n'est pas ouverte (le fond garde alors ce qu'il avait). */
function fondCerveau(){
  try {
    if (!MEM.key || !MEM.items.size) return null;
    const u = LS.get("copilote_synapses", {}) || {}, F = new Map(fiches().map(f => [f.id, f])), now = Date.now();
    const num = id => { let h = 2166136261; for (let i = 0; i < id.length; i++) h = Math.imul(h ^ id.charCodeAt(i), 16777619); return h >>> 0; };
    return [...new Set([...F.keys(), ...MEM.items.keys()])].map(id => {
      const f = F.get(id), s = u[id], vif = s ? Math.min(8, s.n) * Math.exp(-(now - s.t) / 864e5 / 90) : 0;
      return [num(String(id)), Math.round(20 + Math.min(80, vif * 10 + (f ? Math.min(3, fiTaches(f).length) * 10 : 0)))];
    }).slice(0, 150);   // les fiches d'abord : ce sont elles qui ont des chemins
  } catch (e) { return null; }
}
/* une fiche resservie dans la conversation épaissit son chemin (une fois par quart d'heure au plus) */
{ const f = fiContexte; fiContexte = function(q){
  try {
    const u = LS.get("copilote_synapses", {}) || {}, now = Date.now(); let change = false;
    for (const { f: x } of fichesDans(q).slice(0, 4)) { const s = u[x.id] || { n: 0, t: 0 }; if (now - s.t > 9e5) { u[x.id] = { n: Math.min(8, s.n + 1), t: now }; change = true; } }
    if (change) LS.set("copilote_synapses", u);
  } catch (e) {}
  return f.apply(this, arguments);
}; }
/* l'appli 0.6 arrive alors qu'une boucle vidéo est en place : le fond passe tout seul en version vivante, même décor */
async function fondMonte(){
  try {
    if (!NATIVE || (await jvNative()) < 19) return;
    const st = await tn("fondEtat"); if (!st || st.scene || !st.fichier) return;
    const id = st.nom || CFG.fondNom || "voie-lactee";
    await TN.fondScene({ decor: FD_V2 + id + ".jpg", scene: FD_V2 + id + ".json", nom: id });
    fondSync(true);
  } catch (e) {}
}
setTimeout(fondMonte, 6000);

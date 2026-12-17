/* ---------- lot « rapport du 17/12 » ----------
   1 · (dans 31) le journal compare la vraie liste, jamais la vue mêlée du jour ; purge unique des fausses paires.
   2 · une phrase = un seul traitement : la même dictée (normalisée) dans les 60 s n'est traitée qu'une fois, sauf « répète » / « encore ».
   5 · au 3e report ou glissement d'une même tâche : une seule question (fixer ferme, confier, abandonner). */
const DEDUP = { m: new Map(), dans: 0 }, DEDUP_REPETE = /\b(repete|repetes|repetez|encore|de nouveau|une autre fois|a nouveau)\b/;
function dedupVu(text){
  const k = norm(text).replace(/\s+/g, " ").trim(), n = Date.now();
  if (k.length < 16 || DEDUP_REPETE.test(k)) return false;   // « oui », « non », « ok » : jamais un doublon
  for (const [x, t] of DEDUP.m) if (n - t > 60e3) DEDUP.m.delete(x);
  if (DEDUP.m.has(k)) return true;
  DEDUP.m.set(k, n); return false;
}
{ const f = capture; capture = async function(text, src, kind, ctx){
    const dicte = !kind && (src === "voix" || src === "texte") && !(ctx && ctx.cr);
    if (dicte && dedupVu(String(text || ""))) { try { idle(); } catch (e) {} return true; }
    DEDUP.dans++; try { return await f.apply(this, arguments); } finally { DEDUP.dans--; }
  }; }
{ const f = cvSend; cvSend = function(text, opt){
    if (opt && opt.voix && !DEDUP.dans && dedupVu(String(text || ""))) return Promise.resolve(true);   // le même texte dicté vient d'être traité (autre circuit)
    return f.apply(this, arguments);
  }; }

/* reports en boucle */
function ppTroisFois(id, sp){
  const it = (spaceState(sp).items || []).find(o => o.id === id); if (!it || it.done || it.fixe || estConfie(it)) return;
  if (document.querySelector(".sheet.show") || document.getElementById("ppBoucle")) { setTimeout(() => { try { ppTroisFois(id, sp); } catch (e) {} }, 8000); return; }
  const d = document.createElement("div"); d.id = "ppBoucle";
  d.style.cssText = "position:fixed;left:12px;right:12px;bottom:84px;z-index:99;background:var(--card,#222);color:var(--tx,#fff);border-radius:14px;padding:14px;box-shadow:0 6px 24px #0008";
  d.innerHTML = `<div style="margin-bottom:10px">« ${esc(String(it.title || "").slice(0, 70))} » : reportée ${+it.ppN || 3} fois. La fixer ferme (jour + heure), la confier, ou l'abandonner ?</div><div class="sl"><button data-a="fixe">Fixer ferme</button><button data-a="confier">Confier</button><button data-a="stop">Abandonner</button><button data-a="plus">Plus tard</button></div>`;
  document.body.appendChild(d);
  d.onclick = async e => {
    const b = e.target.closest("button"); if (!b) return; d.remove();
    const a = b.dataset.a, st = spaceState(sp), o = (st.items || []).find(z => z.id === id); if (!o) return;
    if (a === "fixe") {
      o.fixe = true; if (!o.due) o.due = today(); putSpace(sp, st); try { render(); } catch (e) {}
      if (!o.time) { toast("Ferme : choisissez l'heure, monsieur."); try { openEdit(o); } catch (e) {} } else toast(`« ${o.title} » : fixée ${jvJourTxt(o.due)} à ${o.time.replace(":", "h")}, elle ne glisse plus.`);
    } else if (a === "confier") toast("Dites-moi à qui la confier, monsieur : « confie-la à … ».", "", null, 5000);
    else if (a === "stop") { try { await toolModifierTache({ action: "supprimer", id }); toast("Abandonnée."); } catch (e) {} }
  };
}

# 17/12/2026 : lot « rapport du 17/12 ». 1 journal juste en vue « jour » (0 cree/supprime) + purge des fausses paires ;
# 2 une phrase dictée = un seul traitement ; 3 modifier_tache rattacher / noter, fusion sans perte ; 4 même contexte (confié, lieu)
# pour le veilleur, le brief et la conversation ; 5 au 3e report une seule question ; 6 rapport technique sans texte. Données fictives.
import json, os
from playwright.sync_api import sync_playwright
BASE = os.environ.get("NESTOR_BASE", "http://127.0.0.1:8765")
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_info20','1');")
    pg.route("**/*", lambda rt: rt.continue_() if rt.request.url.startswith(BASE) else rt.fulfill(status=200, content_type="application/json", body="{}"))
    pg.goto(BASE + "/index.html"); pg.wait_for_timeout(2500)
    v = pg.evaluate("""async () => {
      const out = {}, td = today();
      const mk = (t, o) => Object.assign({ id: uid(), created: Date.now(), done: false, doneAt: null, title: t, cat: 'tache', u: 2, due: td, time: null, src: 'test' }, o || {});
      // 1. journal en vue « jour » : items des deux espaces, plusieurs save() → ni cree ni supprime
      const autre = SPACE === 'pro' ? 'perso' : 'pro';
      const sa = spaceState(autre); sa.items = (sa.items || []).concat([mk('Tâche fictive autre espace')]); putSpace(autre, sa);
      S.items.push(mk('Tâche fictive ici')); save();
      LS.set(JRN_ATT, []);
      JOUR.on = true;
      for (let k = 0; k < 4; k++) jourMele(() => save(), null, []);
      JOUR.on = false;
      const E = LS.get(JRN_ATT, []) || [];
      out.journal_0 = E.filter(e => e.ty === 'cree' || e.ty === 'supprime').length === 0;
      // purge : fausses paires retirées, vraie création et suppression d'ailleurs gardées
      const e0 = (ty, id, so) => ({ t: Date.now(), ty, id, so: so || 'appli', sp: 'pro', x: 'x' });
      const tout = [e0('cree', 'a1'), e0('supprime', 'a1'), e0('cree', 'a2'), e0('cree', 'b1', 'voix'), e0('supprime', 'b1', 'voix'), e0('supprime', 'c1')];
      const f = jrnFausse(tout);
      out.purge = tout.filter(e => !f(e)).map(e => e.id).join(',') === 'a2,b1,b1,c1';
      // 2. une phrase = un seul traitement
      const ph = 'Ce matin, pendant la réunion fictive Alpha, il faut commander les câbles';
      out.dedup = dedupVu(ph) === false && dedupVu('  ' + ph.toUpperCase() + ' ') === true;
      out.dedup_repete = dedupVu('Répète : ' + ph) === false;
      out.dedup_court = dedupVu('oui') === false && dedupVu('oui') === false;
      const n0 = JV.view.length; const z = await cvSend(ph, { voix: true });
      out.dedup_cv = z === true && JV.view.length === n0;
      // 3. modifier_tache : rattacher, noter, fusion sans perte
      const t1 = mk('Préparer Dieuze fictif', { note: 'plan A' }), t2 = mk('Dieuze fictif : plan de prévention', { note: 'lien https://exemple.test/p', ch: 'Chantier Alpha', place: 'Dieuze', time: '10:00' });
      S.items.push(t1, t2); save();
      let o = await toolModifierTache({ action: 'rattacher', id: t1.id, chantier: 'Chantier Beta' });
      out.rattache = /rattaché/.test(o.fait || '') && S.items.find(i => i.id === t1.id).ch === 'Chantier Beta';
      o = await toolModifierTache({ action: 'noter', id: t1.id, note: 'plan de prévention joint' });
      out.note = /complété/.test(o.fait || '') && /plan A · plan de prévention joint/.test(S.items.find(i => i.id === t1.id).note);
      o = await toolModifierTache({ action: 'fusionner', ids: [t1.id, t2.id] });
      const g = S.items.filter(i => i.id === t1.id || i.id === t2.id);
      const gg = g[0] || {};
      out.fusion = g.length === 1 && /Préparer Dieuze fictif|Dieuze fictif : plan de prévention/.test(gg.title) && /plan A/.test(gg.note) && /exemple\\.test/.test(gg.note) && /plan de prévention/.test(gg.title + ' ' + gg.note) && /Préparer Dieuze fictif/.test(gg.title + ' ' + gg.note) && !!gg.time && !!gg.place && !!gg.ch;
      // 4. même contexte : confié + déplacement dans le veilleur, le brief
      const dz = mk('Câblage Dieuze fictif', { pour: 'Paul Test', due: jvAjoute(td, -1), time: '08:30', cat: 'rdv' });
      S.items.push(dz); save();
      const sig = await jvVeilleurSignaux();
      out.veilleur_sans_confie = !JSON.stringify(sig).includes('Câblage');
      out.ctx_partage = /Confié \\(il suit/.test(jvCtxPartage()) && /Câblage Dieuze fictif/.test(jvCtxPartage());
      const bn = jvBriefNotif(jvAjoute(td, -1), 'matin');
      out.brief_sans_confie = !JSON.stringify(bn || '').includes('Câblage');
      // 5. reports en boucle
      const rp = mk('Appeler client fictif', { due: td, time: '09:00', ppN: 2 }); S.items.push(rp); save();
      const rep = (n) => { const i = S.items.find(z => z.id === rp.id); i.due = jvAjoute(td, n); i.time = '09:00'; save(); };
      rep(1); await new Promise(r => setTimeout(r, 2000));
      out.question3 = !!document.getElementById('ppBoucle') && (S.items.find(z => z.id === rp.id).ppN === 3);
      if (document.getElementById('ppBoucle')) document.querySelector('#ppBoucle [data-a=fixe]').click();
      await new Promise(r => setTimeout(r, 200));
      out.fixe = S.items.find(z => z.id === rp.id).fixe === true && !document.getElementById('ppBoucle');
      const rq = mk('Rédiger fiche fictive', { due: td, time: '09:00', ppN: 2 }); S.items.push(rq); save();
      const rep2 = n => { const i = S.items.find(z => z.id === rq.id); i.due = jvAjoute(td, n); save(); };
      rep2(1); await new Promise(r => setTimeout(r, 1800)); document.querySelector('#ppBoucle [data-a=plus]').click();
      rep2(2); rep2(3); await new Promise(r => setTimeout(r, 1800));
      out.pas_avant_3 = !document.getElementById('ppBoucle') && S.items.find(z => z.id === rq.id).ppN === 5;
      rep2(4); await new Promise(r => setTimeout(r, 1800));
      out.encore_a_6 = !!document.getElementById('ppBoucle');
      return out;
    }""")
    r.update(v)
    # 6. rapport technique : aucun texte
    v = pg.evaluate("""async () => {
      const out = {}; CFG.jvRapportExtraits = true;
      LS.set('jv_dernieres', [{ at: Date.now(), v: 1, q: 'PHRASE-SECRETE-FICTIVE dite', r: 'REPONSE-SECRETE-FICTIVE', pq: '' }]);
      jvBN('raté', 'test', 'detail', { q: 'PHRASE-SECRETE-FICTIVE', r: 'REPONSE-SECRETE-FICTIVE', att: 'ATTENDU-SECRET' });
      let t = ''; try { t = await jvRapportTech(7); } catch (e) { out.err = String(e); }
      t = String(t || '');
      out.rapport_long = t.length > 200;
      out.rapport_sans_texte = !/SECRET/.test(t) && /Seulement des comptes/.test(t) && !/EXTRAITS INCLUS/.test(t) && /DERNIÈRES RÉPONSES/.test(t);
      return out;
    }""")
    r.update(v)
    r["errors"] = errs + [k for k, x in r.items() if x is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

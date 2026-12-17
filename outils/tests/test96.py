# 17/12/2026 : suivi équipe. Tâches confiées hors de son planning et du contexte IA (bloc « Confié »), section « Confié · N »,
# clôture « fait par X » avec trace, outil suivi_equipe (confier / fait_par / reprendre / point), relances (fin prévue, point du soir),
# vue Suivi équipe (par personne / par chantier). Données fictives.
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
      CFG.team = 'Paul Test, Marc Essai'; CFG.jvPro = true;
      const mk = (t, o) => Object.assign({ id: uid(), created: Date.now(), done: false, doneAt: null, title: t, cat: 'rdv', u: 2, due: td, time: '09:00', src: 'test' }, o || {});
      const a = mk('Câblage Dieuze', { place: 'Dieuze', pour: 'Paul Test', ch: 'Chantier Alpha', fin: '23:59' }), c = mk('Visite Metz', { place: 'Metz', ch: 'Chantier Beta' }),
            d = mk('Pose caméras Toul', { place: 'Toul', ch: 'Chantier Alpha' }), q = mk('À attribuer test', { pour: '?' });
      S.items.push(a, c, d, q); save(); render();
      // 1 contexte IA
      const ctx = await cvContexte();
      out.ctx_bloc = /Confié \\(il suit, il n'y va pas\\)/.test(ctx) && /→ Paul Test · Câblage Dieuze/.test(ctx) && /ne calcule jamais de trajet/.test(ctx);
      out.ctx_hors_planning = !/· Câblage Dieuze \\(Dieuze\\)/.test(ctx) && !/id=${a.id} :/.test(ctx) && /Visite Metz/.test(ctx);
      // 2 affichage
      const txt = k => (document.getElementById(k) || {}).innerText || '';
      out.pas_dans_slots = !/Câblage Dieuze/.test(['g-now','g-matin','g-aprem','g-today','g-soir'].map(txt).join(' '));
      out.section = /Confié · 1/i.test(txt('g-confie')) && /→ Paul/.test(txt('g-confie'));
      out.attribuer_visible = /À attribuer test/.test(document.getElementById('list').innerText);
      // 4 outil
      const T = JV_LOCAL.suivi_equipe;
      out.confier = (await T({ action: 'confier', tache: 'caméras Toul', a_qui: 'marc', fin: '16:30' })).a === 'Marc Essai' && d.pour === 'Marc Essai' && d.fin === '16:30';
      const amb = await T({ action: 'fait_par', tache: 'Dieuze Toul' }); out.introuvable = !!amb.erreur;
      const pt = await T({ action: 'point', qui: 'paul' }); out.point = pt.total_en_cours === 1 && !!pt.confie_en_cours['Paul Test'];
      out.vue_ouvre = document.getElementById('suiv').classList.contains('show');
      out.reprendre = (await T({ action: 'reprendre', tache: 'Toul' })).ok === 'reprise' && !d.pour;
      // 6 relances
      const rel = lnTrie([]);
      out.relance_fin = rel.some(x => x.tag === a.id + '-suivi' && /Paul Test devait finir Câblage Dieuze, c'est bon \\?/.test(x.title));
      out.relance_soir = rel.some(x => /^suivi-soir-/.test(x.tag || '')) || nowHM() > '18:30';
      // 7 vue
      suivOuvre();
      const l1 = document.getElementById('suList').innerText;
      out.vue_pers = /Paul Test · 1/i.test(l1);
      document.querySelector('#suTabs [data-m=chan]').click();
      const l2 = document.getElementById('suList').innerText;
      out.vue_chan = /Chantier Alpha · 1/i.test(l2) && /Paul/.test(l2);
      hide();
      // 3 clôture
      const f = await T({ action: 'fait_par', tache: 'Dieuze', qui: 'paul' });
      out.fait = f.ok === 'fait' && a.done && a.faitPar === 'Paul Test' && !!a.faitAt;
      out.fait_affiche = /fait par Paul Test le \\d\\d\\/\\d\\d/.test(itHTML(a).replace(/<[^>]+>/g, ' '));
      out.sienne_normale = (markDone(c), c.done && !c.faitPar);
      const pt2 = await T({ action: 'point' }); hide();
      out.historique = pt2.faits_30_jours.length === 1 && /fait par Paul/.test(pt2.faits_30_jours[0]);
      return out;
    }""")
    for k, x in v.items(): r[k] = x
    r["errors"] = errs + [k for k, x in v.items() if x is not True]
    b.close()
print(json.dumps(r, ensure_ascii=False))

# 17/12/2026 (lot doublons) : colis (4 fiches -> 1, statut seul, fusion manuelle) et tâches/rdv (fusion sûre + annuler,
# probable -> question, existant -> proposition sans fusion auto, fusion manuelle). Données fictives.
import os, json
from playwright.sync_api import sync_playwright
BASE = os.environ.get("NESTOR_BASE", "http://127.0.0.1:8765")
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900})
    pg.on("pageerror", lambda e: r["errors"].append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_info20','1');localStorage.setItem('copilote_dbl_ver','999');")
    pg.route("**/*", lambda rt: rt.continue_() if rt.request.url.startswith(BASE) else rt.fulfill(status=200, content_type="application/json", body="{}"))
    pg.goto(BASE + "/index.html"); pg.wait_for_timeout(2500)
    r.update(pg.evaluate("""async () => {
      const o = {}, now = Date.now(), H = 36e5;
      const mk = (id, x) => Object.assign({ id, st: 'dispo', shop: '', carrier: '', code: '', ref: '', place: '', until: '', art: '', urgent: false, firstAt: now - 5 * H, lastAt: now - 5 * H, n: 1, src: [] }, x);
      // colis : le cas réel (existant)
      const L = [mk('c1', { carrier: 'Mondial Relay', code: '483920', place: '24/7 ELEPHANT BLEU LAXOU LUDRES', firstAt: now - 9 * H }),
        mk('c2', { shop: 'Vinted', st: 'route', firstAt: now - 6 * H }), mk('c3', { shop: 'Vinted', st: 'route', firstAt: now - 4 * H }),
        mk('c4', { shop: 'Vinted', place: 'LOCKER 24/7 ELEPHANT BLEU LAXOU, AVENUE DU BON CURE, 54710 LUDRES', firstAt: now - 3 * H })];
      const D = colisDedupe(L);
      o.colis_dedupe = D.length === 1 && D[0].code === '483920' && D[0].shop === 'Vinted' && D[0].carrier === 'Mondial Relay';
      // colis : place « a changé » (cas du vrai téléphone)
      const L2 = [mk('r1', { shop: 'Vinted', carrier: 'Mondial Relay', code: '483920', place: '24/7 ELEPHANT BLEU LAXOU LUDRES', firstAt: now - 20 * H }),
        mk('r2', { shop: 'Vinted', place: 'a changé', firstAt: now - 18 * H }), mk('r3', { shop: 'Vinted', place: 'a changé', firstAt: now - 17 * H })];
      const D2 = colisDedupe(L2); o.colis_a_change_lieu = D2.length === 1 && D2[0].code === '483920' && D2[0].place.indexOf('ELEPHANT') >= 0;
      // colis : en direct
      const live = [], P = x => Object.assign({ st: 'dispo', shop: '', carrier: '', code: '', ref: '', place: '', until: '', art: '', urgent: false }, x);
      colisMerge(live, P({ carrier: 'Mondial Relay', code: '483920', place: '24/7 ELEPHANT BLEU LAXOU LUDRES' }), 'sms', now - 9 * H);
      colisMerge(live, P({ st: 'route', shop: 'Vinted' }), 'notif', now - 6 * H);
      colisMerge(live, P({ shop: 'Vinted', place: 'LOCKER 24/7 ELEPHANT BLEU LAXOU, AVENUE DU BON CURE, 54710' }), 'notif', now - 3 * H);
      o.colis_live = live.length === 1 && live[0].shop === 'Vinted' && live[0].code === '483920';
      const vide = []; colisMerge(vide, P({ st: 'route', shop: 'Vinted' }), 'notif', now);
      o.statut_sans_colis = vide.length === 0;
      const sav = COLIS; COLIS = []; const ok = await colisIn('Le statut de ta commande a changé', 'Vinted', 'Vinted', now, 'notif');
      o.a_change = ok === true && COLIS.length === 0; COLIS = sav;
      // fusion manuelle + outil
      COLIS = [mk('m1', { shop: 'Boutique A', code: '111111' }), mk('m2', { carrier: 'Relais B', code: '222222', firstAt: now - 2 * H })];
      const k = colisFusion('m2', 'm1'); o.colis_manuel = !!k && COLIS.length === 1 && COLIS[0].id === 'm1' && COLIS[0].carrier === 'Relais B';
      COLIS = [mk('t1', { shop: 'Boutique A', code: '111111' }), mk('t2', { shop: 'Boutique C', code: '222222' })];
      const rt = await JV_LOCAL.meme_colis({}); o.outil_colis = !!rt.fait && COLIS.length === 1;
      COLIS = [];
      // tâches : sûr -> fusion + annuler
      const D1 = '2026-12-28', it = (id, x) => Object.assign({ id, title: '', cat: 'rdv', u: 1, due: D1, time: null, done: false, created: now - 3 * H, note: '' }, x);
      let st = spaceState(SPACE); st.items = [it('a1', { title: 'Anniversaire de Zoé chez Mamie', time: '14:00' })]; putSpace(SPACE, st);
      const U = { n: 0, done: [], undo: [] };
      captureFin('x', 'texte', 'phone', null, [{ title: 'Répondre invitation anniversaire Zoé', cat: 'tache', due: D1, time: null, note: 'dit oui', u: 1, sp: SPACE }], U, true, true);
      await new Promise(r => setTimeout(r, 400));
      st = spaceState(SPACE);
      o.sur_fusion = st.items.length === 1 && /dit oui/.test(st.items[0].note) && /fusionné avec/.test($('tTxt').textContent);
      $('tBtn').click(); await new Promise(r => setTimeout(r, 200));
      o.sur_annule = spaceState(SPACE).items.length === 2;
      // probable -> question, on garde les deux
      st = spaceState(SPACE); st.items = [it('p1', { title: 'Réunion Dupont', cat: 'rdv' })]; putSpace(SPACE, st);
      captureFin('y', 'texte', 'phone', null, [{ title: 'Préparer devis Dupont', cat: 'tache', due: D1, time: null, note: '', u: 1, sp: SPACE }], U, true, true);
      await new Promise(r => setTimeout(r, 1500));
      o.probable_garde = spaceState(SPACE).items.length === 2;
      o.probable_question = /C'est le même que/.test($('tTxt').textContent) && $('tBtn').textContent === 'fusionner';
      $('tBtn').click(); await new Promise(r => setTimeout(r, 200));
      o.probable_fusion = spaceState(SPACE).items.length === 1;
      // existant : proposition, aucune fusion automatique
      st = spaceState(SPACE); st.items = [it('e1', { title: 'Dentiste Martin', time: '10:00' }), it('e2', { title: 'Rdv dentiste Martin', time: '10:30', created: now - 2 * H }), it('e3', { title: 'Acheter piles', cat: 'tache' })]; putSpace(SPACE, st);
      LS.set('copilote_dbl_ver', 0); const P2 = dblDemarre(true);
      o.scan_trouve = P2.length === 1 && spaceState(SPACE).items.length === 3;
      dblOuvre(P2); document.querySelector('#dblFeuille [data-dbl="non"]').click();
      o.scan_garde = dblScan().length === 0 && spaceState(SPACE).items.length === 3;
      LS.set(DBL_NON, []); dblOuvre(); document.querySelector('#dblFeuille [data-dbl="fus"]').click();
      o.scan_fusion = spaceState(SPACE).items.length === 2 && !spaceState(SPACE).items.some(i => i.id === 'e2');
      // fusion manuelle (fiche d'édition) + outil IA + synchro (l'absorbée n'est plus dans l'état publié)
      st = spaceState(SPACE); st.items = [it('f1', { title: 'Appel garage' }), it('f2', { title: 'Truc voiture', created: now - H })]; putSpace(SPACE, st);
      openEdit(spaceState(SPACE).items[0]); document.getElementById('eFusion').click();
      o.edit_bouton = !!document.querySelector('#dblFeuille [data-dbl="ent"]');
      document.querySelector('#dblFeuille [data-dbl="ent"]').click();
      o.edit_fusion = spaceState(SPACE).items.length === 1;
      st = spaceState(SPACE); st.items = [it('g1', { title: 'Alpha' }), it('g2', { title: 'Beta', created: now - H })]; putSpace(SPACE, st);
      const rr = await JV_LOCAL.meme_entree({ ids: ['g1', 'g2'] }); o.outil_entree = !!rr.fait && spaceState(SPACE).items.length === 1;
      try { o.sync_absent = !etatItems(SPACE).some(i => i.id === 'g2'); } catch (e) { o.sync_absent = 'n/a'; }
      return o;
    }"""))
    b.close()
print(json.dumps(r, ensure_ascii=False))

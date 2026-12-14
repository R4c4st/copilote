# 14/12/2026 (v188, lot 1 de la vérification) : sur le téléphone, « bonne nuit » ne pose plus d'écran noir ; une ligne de mail
# « Bonne nuit » ne déclenche pas la scène ; les heures et dates de l'IA remises au bon format (les rappels repartent) ;
# un titre qui n'est pas du texte ne casse rien ; « arrête la veille X » n'annule pas une autre veille ; connexion Google
# refusée sans « state ». Données fictives, aucun réseau réel.
import json
from playwright.sync_api import sync_playwright
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_info20','1');")
    pg.route("**/*", lambda rt: rt.continue_() if rt.request.url.startswith("http://127.0.0.1:8765") else rt.fulfill(status=200, content_type="application/json", body="{}"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    v = pg.evaluate("""async () => {
      const out = {}, att = ms => new Promise(res => setTimeout(res, ms));
      // 1. téléphone : bonne nuit / je pars => pas de voile noir
      dortPose(true, 'bonne nuit'); partiPose(true); await att(100);
      out.tel_pas_noir = !document.getElementById('mnNoir') && !window.__cvPause;
      dortPose(false, 'test'); partiPose(false);
      // 2. scène seulement pour ce qu'il dit ou tape
      let n = 0; const ms = maisonScene; maisonScene = async () => { n++; return {}; };
      try { await capture('Bonne nuit', 'mail', 'mail'); } catch (e) {}
      try { await capture('Bonne nuit et à demain', 'mail', undefined, { fond: true, muet: true, ligneMail: true }); } catch (e) {}
      out.mail_sans_scene = n === 0;
      maisonScene = ms;
      // 3. formats de l'IA
      const N = aiNorm({ items: [{ title: ['Appeler', 'Dupont'], cat: 'appel', due: '2026-12-5', time: '9:30', note: { x: 1 } }, { title: 42, due: 'demain', time: '14h' }] }, 'text').items;
      out.format = N[0].due === '2026-12-05' && N[0].time === '09:30' && N[0].title === 'Appeler Dupont' && N[0].note === '' && N[1].title === '42' && N[1].due === null && N[1].time === '14:00';
      out.normes = normTime('14 h 05') === '14:05' && normTime('25:00') === null && normDue('n importe') === null;
      out.esc_tolere = esc(12) === '12' && esc(null) === '';
      // 4. une veille qui ne correspond pas n'est pas annulée
      const vu = []; const ve = veilEtat; veilEtat = async (id, e) => { vu.push(id); };
      VEIL.L = [{ id: 'v1', quoi: 'colis Amazon', etat: 'attente' }];
      veilApply({ action: 'arreter', quoi: 'billets du concert' });
      const pas = vu.length === 0;
      veilApply({ action: 'arreter', quoi: 'colis' });
      out.veille = pas && vu.length === 1 && vu[0] === 'v1';
      veilEtat = ve; VEIL.L = [];
      return out;
    }""")
    r.update(v)
    # 5. retour Google sans « state » (lien copilote://gauth?code=…) : refusé, aucun échange de code
    r["google_sans_state"] = pg.evaluate("""async () => {
      let ech = 0; const g = gFn; gFn = async () => { ech++; return { j: {} }; };
      LS.set('tempo_gstate', ''); await gFinish(new URLSearchParams('code=faux'));
      LS.set('tempo_gstate', 'gsa_x'); await gFinish(new URLSearchParams('code=faux&state=gsa_y'));
      gFn = g; return ech === 0;
    }""")
    r["errors"] = errs + [k for k, x in r.items() if x is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

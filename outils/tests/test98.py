# test98 (lot localisation) : point de départ du jour pendant un déplacement (baseDu), tâche sans trajet, rendez-vous dans 2 h depuis la
# position simulée, enchaînement après un chantier « journée », contexte IA, détection « loin depuis 3 h » → une question.
# Données fictives, pont natif simulé, service de trajet intercepté.
import json, os
from playwright.sync_api import sync_playwright
BASE = os.environ.get("NESTOR_BASE", "http://127.0.0.1:8765")
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pn = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pn.on("pageerror", lambda e: errs.append(str(e)))
    pn.add_init_script("""localStorage.setItem('copilote_info20','1'); window.__pos = { lat: 48.85, lon: 2.35 };
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => { if (k === 'then') return undefined; if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  return async o => { if (k === 'info' || k === 'webReady') return { native: 42 };
    if (k === 'locState') return { fine: true };
    if (k === 'position') return window.__pos;
    return {}; }; } });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };""")
    def rt(x):
        u = x.request.url
        if u.startswith(BASE): return x.continue_()
        if "geopf.fr/navigation" in u: return x.fulfill(status=200, content_type="application/json", body='{"duration":30,"distance":40}')
        return x.fulfill(status=200, content_type="application/json", body="{}")
    pn.route("**/*", rt)
    pn.goto(BASE + "/index.html"); pn.wait_for_timeout(2500)
    v = pn.evaluate("""async () => {
      const out = {}, t = today();
      CFG.jvPro = true;
      MEM.items.set('m1', { id: 'm1', t: 'Maison', g: { type: 'maison', nom: 'Maison', lat: 48.69, lon: 6.18 } });
      // a. déplacement de 3 jours (J-1 → J+1), retour à 15:00
      const j0 = jvAjoute(t, -1), j2 = jvAjoute(t, 1);
      LS.set(SEJ_LS, [{ id: 's1', lieu: 'Site Test', ville: 'Ville Test', du: j0, au: j2, g: { lat: 48.85, lon: 2.35 }, ret: '15:00', retMoment: 'apres-midi', at: Date.now() }]);
      out.base_premier = baseDu(j0).nom === 'chez lui';
      out.base_milieu = baseDu(t, '09:00').nom === 'Site Test';
      out.base_retour_avant = baseDu(j2, '10:00').nom === 'Site Test';
      out.base_retour_apres = baseDu(j2, '16:00').nom === 'chez lui';
      out.base_lendemain = baseDu(jvAjoute(t, 2)).nom === 'chez lui';
      out.bandeau = /retour/.test((sejBande(), $('sejB') ? $('sejB').textContent : ''));
      LS.set(SEJ_LS, []);
      // b. « préparer le dossier » : aucun trajet
      const now = new Date(), hm = h => String(Math.min(23, h)).padStart(2, '0') + ':' + String(now.getMinutes()).padStart(2, '0');
      const mk = (id, title, time, extra) => Object.assign({ id, title, cat: 'rdv', due: t, time, done: false, created: Date.now(), geo: { lat: 48.9, lon: 2.4, nom: 'Chantier Alpha', label: 'x' }, place: 'Chantier Alpha' }, extra || {});
      const prep = mk('p1', 'Préparer le dossier Alpha', hm(now.getHours() + 2));
      out.sans_trajet = jvSortieMode(prep) === null;
      out.deplacement_ia = aiNorm({ items: [{ title: 'Appeler Martin', cat: 'rdv' }, { title: 'Chantier Beta', cat: 'rdv', jusqua: '12h', deplacement: true }, { title: 'Visite Gamma', cat: 'rdv', journee: true }] }).items.map(i => [i.deplacement, i.jusqua || '', !!i.journee, i.finMin || '', i.finMax || '']).join('|') === 'false,,false,,|true,12:00,false,,|true,,true,15:00,18:00';
      // c. rendez-vous dans 2 h : depuis la position simulée
      window.__pos = { lat: 48.85, lon: 2.35 }; LS.set(LOC_LS, null);
      const rdv = mk('r1', 'Chantier Alpha', hm(now.getHours() + 2));
      S.items.unshift(rdv);
      const m = jvSortieMode(rdv); out.mode = !!m;
      await jvSortieFaire(rdv, m);
      out.depuis_position = /Route : ~33 min depuis votre position/.test(rdv.note || '') || /Route : ~33 min depuis /.test(rdv.note || '');
      out.position_gardee = !!locGet() && locGet().lat === 48.85;
      S.items = S.items.filter(i => i.id !== 'r1');
      // d. enchaînement après un chantier « toute la journée »
      const A = mk('a1', 'Chantier Delta', '08:00', { journee: true, finMin: '15:00', finMax: '18:00', geo: { lat: 48.5, lon: 2.0, nom: 'Delta', label: 'x' } });
      const B = mk('b1', 'Chantier Epsilon', '16:00', { geo: { lat: 48.9, lon: 2.4, nom: 'Epsilon', label: 'x' } });
      S.items.unshift(A, B);
      const o = await locOrigine(B); out.chainage = o.src === 'prec' && o.nom === 'Delta';
      await jvSortieFaire(B, jvSortieMode(B)); out.chainage_note = /depuis Delta/.test(B.note || '');
      S.items = S.items.filter(i => !['a1', 'b1'].includes(i.id));
      // e. contexte IA
      LS.set(SEJ_LS, [{ id: 's2', lieu: 'Site Test', ville: 'Ville Test', du: t, au: jvAjoute(t, 2), g: { lat: 48.85, lon: 2.35 }, ret: '14:00', retMoment: 'apres-midi', dort: true, at: Date.now() }]);
      LS.set(LOC_LS, { lat: 48.85, lng: 2.35, t: Date.now() - 12 * 60000, lib: 'Ville Test' });
      const c = locContexte();
      out.contexte = /Où il est maintenant : Ville Test \\(position il y a 12 min\\)/.test(c) && /Déplacement : Site Test/.test(c) && /dort sur place/.test(c) && /Départ demain : Site Test/.test(c) && /vrais déplacements/.test(c);
      LS.set(SEJ_LS, []);
      // f. loin depuis plus de 3 h sans déplacement noté → une seule question
      LS.set(LOC_LOIN_LS, Date.now() - 4 * 3600e3); LS.set(LOC_Q_LS, '');
      window.__pos = { lat: 49.4, lon: 2.1 };
      LS.set(LOC_LS, { lat: 49.4, lng: 2.1, t: Date.now(), lib: 'Ville Test' });
      locNote({ lat: 49.4, lon: 2.1 }); const lt = LS.get(LOC_LS, {});
      locSuivi(Object.assign({}, lt));      // déjà posée aujourd'hui : pas de seconde question
      out.une_fois = LS.get(LOC_Q_LS, '') === t;
      await new Promise(r => setTimeout(r, 900));
      out.question = /en déplacement à Ville Test/.test($('tTxt').textContent) && $('tBtn').textContent === 'oui';
      return out;
    }""")
    r.update(v)
    r["errors"] = errs + [k for k, x in v.items() if x is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

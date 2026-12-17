# 14/12/2026 (v187, lot 98) : le planning chantiers dit à Nestor (outil noter_planning). Chaque chantier devient un rendez-vous pro ;
# journée pleine = 8 h → 17 h, ses tâches pro souples partent au prochain jour libre (pas l'urgent, pas ce chantier) ; deux chantiers =
# matin / après-midi ; au-delà de 2 h de route, un déplacement (plusieurs jours : question de l'hôtel) ; redire un jour le remplace ;
# « annuler » vide le jour ; « annuler » du toast remet tout ; hors-gel tant qu'il dort dehors. Aucun réseau réel (trajets simulés).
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
      const out = {};
      presTrajet = async (a, g) => ({ min: g.lat > 49 ? 150 : 40, km: 1 });
      jvSortieFaire = async () => {}; jvSortieAilleurs = async () => false; calSync = () => {}; calDel = () => {};
      MEM.items.set('lm', { id: 'lm', t: 'maison', g: { nom: 'Maison', type: 'maison', lat: 48.69, lon: 6.18, label: 'Maison' } });
      MEM.items.set('la', { id: 'la', t: 'Client Alpha', g: { nom: 'Client Alpha', type: 'travail', lat: 49.6, lon: 6.1, label: 'Client Alpha, Zone X' } });
      MEM.items.set('lb', { id: 'lb', t: 'Client Bravo', g: { nom: 'Client Bravo', type: 'travail', lat: 48.7, lon: 6.2, label: 'Client Bravo' } });
      // trois jours ouvrés à venir
      const ouv = d => { const w = new Date(d + 'T12:00').getDay(); return w > 0 && w < 6; };
      let k0 = 1; while (!(ouv(jvAjoute(today(), k0)) && ouv(jvAjoute(today(), k0 + 1)))) k0++;   // d1 et d2 se suivent (sinon deux déplacements le jeudi)
      const J = []; for (let k = k0; J.length < 4 && k < k0 + 12; k++) { const d = jvAjoute(today(), k); if (ouv(d)) J.push(d); }
      const [d1, d2, d3, d4] = J;
      const st = spaceState('pro'); st.items = (st.items || []).concat([
        { id: 't1', title: 'Relancer le devis Client Charlie', cat: 'appel', ch: 'Client Charlie', u: 2, due: d1, time: null, done: false, created: 1 },
        { id: 't2', title: 'Commander les badges', cat: 'materiel', ch: 'Client Alpha', u: 2, due: d1, time: null, done: false, created: 1 },
        { id: 't3', title: 'Appeler le client qui attend', cat: 'appel', ch: 'Client Delta', u: 3, due: d1, time: null, done: false, created: 1 },
        { id: 't4', title: 'Mail du soir', cat: 'mail', ch: '', u: 1, due: d1, time: '19:30', done: false, created: 1 }]);
      putSpace('pro', st);
      jvPlanApply({ jours: [ { date: d1, journee: 'chantiers', chantiers: [{ nom: 'Client Alpha' }] }, { date: d2, journee: 'chantiers', chantiers: [{ nom: 'Client Alpha' }] },
                             { date: d3, journee: 'chantiers', chantiers: [{ nom: 'Client Bravo', contact: 'M. Dupont' }, { nom: 'Client Echo', objet: 'régie vidéo' }] },
                             { date: d4, journee: 'off' } ] });
      const P = () => (spaceState('pro').items || []);
      const a1 = P().find(i => i.pl && i.due === d1);
      out.plein = !!a1 && a1.time === '08:00' && a1.fin === '17:00' && a1.pl.j === 'pleine' && a1.cat === 'rdv' && a1.ch === 'Client Alpha';
      const j3 = P().filter(i => i.pl && i.due === d3).sort((a, b) => a.time.localeCompare(b.time));
      out.deux = j3.length === 2 && j3[0].time === '08:00' && j3[0].fin === '12:00' && j3[1].time === '13:30' && j3[1].fin === '17:00' && /Dupont/.test(j3[0].note) && j3[1].title === 'Régie vidéo';
      const t1 = P().find(i => i.id === 't1'), t2 = P().find(i => i.id === 't2'), t3 = P().find(i => i.id === 't3'), t4 = P().find(i => i.id === 't4');
      out.pousse = t1.due !== d1 && t1.due === plLibre(d1) && t1.plDe === d1;
      out.reste = t2.due === d1 && t3.due === d1 && t4.due === d1;   // ce chantier, l'urgent, le soir
      out.libre_saute_pleine = plLibre(d1) !== d2;
      out.occupe = bmBusy(d1).some(x => x.e - x.s >= 8 * 3600e3);
      out.off = reposA(d4);
      await new Promise(res => setTimeout(res, 1500));
      const s = sejTous().find(z => z.pl && z.lieu === 'Client Alpha');
      out.deplacement = !!s && s.du === d1 && s.au === d2 && !sejTous().some(z => z.pl && z.lieu === 'Client Bravo');
      out.hotel_demande = JV.view.some(m => m.r === 'a' && /Client Alpha.*hôtel/.test(m.t));
      out.trajet = (P().find(i => i.pl && i.due === d1) || {}).pl.min === 150;
      out.contexte = /Client Alpha 8 h à 17 h \\(2 h 30 de route\\)/.test(plContexte());
      out.brief = /journée pleine · 2 h 30 de route jusqu'à Client Alpha/.test(plBriefLigne(d1)) && /tâche pro décalée/.test(plBriefLigne(d1));
      // redire un jour le remplace ; annuler le vide
      jvPlanApply({ jours: [{ date: d3, journee: 'chantiers', chantiers: [{ nom: 'Client Bravo' }] }] });
      out.remplace = P().filter(i => i.pl && i.due === d3).length === 1;
      jvPlanApply({ action: 'annuler', jours: [{ date: d3 }] });
      out.annule = P().filter(i => i.pl && i.due === d3).length === 0;
      // hors-gel : le premier jour d'un déplacement de deux jours, s'il était aujourd'hui
      const L = sejTous(); L.push({ id: 'zz', lieu: 'Test', du: today(), au: jvAjoute(today(), 2), at: Date.now() }); sejSauve(L);
      out.horsgel = plHorsGel() === jvAjoute(today(), 2) + 'T14:00';
      out.outil = jvOutils().some(t => t.name === 'noter_planning') && JV_AGENTS.secretaire.outils.includes('noter_planning');
      return out;
    }""")
    r.update(v)
    # le toast « annuler » remet tout (nouveau planning sur un jour, puis annuler)
    w = pg.evaluate("""async () => {
      const d = jvAjoute(today(), 20); jvPlanApply({ jours: [{ date: d, journee: 'chantiers', chantiers: [{ nom: 'Client Foxtrot' }] }] });
      await new Promise(res => setTimeout(res, 900));
      const avant = (spaceState('pro').items || []).filter(i => i.pl && i.due === d).length;
      const bt = [...document.querySelectorAll('button')].find(x => x.textContent.trim() === 'annuler' && x.offsetParent); if (bt) bt.click();
      await new Promise(res => setTimeout(res, 300));
      return avant === 1 && (spaceState('pro').items || []).filter(i => i.pl && i.due === d).length === 0;
    }""")
    r["toast_annuler"] = w
    r["errors"] = errs + [k for k, x in r.items() if x is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

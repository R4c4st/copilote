import asyncio, json, datetime
from playwright.async_api import async_playwright
# Lot 63 : où je suis (déplacements, hôtel, bande, contexte, briefs, météo, départs, rappel, journal, réglages),
# l'entretien en un appel (contacts cherchés avant, questions déjà posées, thèmes), la dictée qui connaît ses lieux
INIT = """
window.__ln = { sched: [], L: {} }; window.__tn = [];
const lnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return (ev, cb) => { (__ln.L[ev] = __ln.L[ev] || []).push(cb); return Promise.resolve({ remove(){} }); };
  if (k === 'checkPermissions' || k === 'requestPermissions') return async () => ({ display: 'granted' });
  if (k === 'getPending') return async () => ({ notifications: [] });
  if (k === 'schedule') return async o => { __ln.sched = o.notifications; };
  return async () => ({});
}});
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 36 });
  if (k === 'searchContacts') return async o => { __tn.push(['searchContacts', o.q]); return o.q === 'Julie' ? { contacts: [{ name: 'Julie Exemple', phones: ['0600000000'] }] } : { contacts: [] }; };
  return async o => { __tn.push([k, o]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'LocalNotifications' ? lnm : k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, jvMeteo: true, ciel: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
REPONSE = {"content": [{"type": "text", "text": "Bien noté. Et votre frère, comment s'appelle-t-il ?"},
                       {"type": "tool_use", "id": "t1", "name": "fiche_proche", "input": {"nom": "Julie", "lien": "sa sœur", "categorie": "famille"}}],
           "stop_reason": "tool_use", "usage": {"input_tokens": 10, "output_tokens": 10}}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; urls = []; corps = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("file://"): return await r.continue_()
            urls.append(u)
            if "api.anthropic.com" in u:
                corps.append(r.request.post_data or "")
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(REPONSE))
            if "geopf.fr/geocodage/search" in u:
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"features": [{"geometry": {"coordinates": [2.88, 48.96]}, "properties": {"label": "Ville Test", "city": "Ville Test", "score": 0.9}}]}))
            if "photon.komoot.io" in u:
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"features": [{"geometry": {"coordinates": [2.80, 48.86]}, "properties": {"name": "Hôtel du Parc", "street": "rue du Parc", "city": "Bourg", "countrycode": "FR"}}]}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        await pg.evaluate("switchSpace('pro')")
        # 1. il le dit, Nestor le note (sans tâche)
        r["outil"] = await pg.evaluate("[jvOutils().some(t => t.name === 'noter_deplacement'), JV_AGENTS.secretaire.outils.includes('noter_deplacement'), /noter_deplacement/.test(jvSysEcoute())]")
        r["ajout"] = await pg.evaluate("""(() => { const n = S.items.length; const m = jvSejApply({ lieu: 'Client Martin', ville: 'Meaux', du: today(), au: ymd(addDays(2)), hotel: 'Hôtel du Parc', nuits: 2 });
          const L = sejTous(); return [m, L.length, L[0].h && L[0].h.nom, sejNuits(L[0]).length, S.items.length === n]; })()""")
        await pg.wait_for_timeout(1500)
        r["geo"] = await pg.evaluate("(() => { const x = sejTous()[0]; return [!!x.g, x.h && x.h.g && x.h.g.ok === 1, x.h && x.h.g && x.h.g.label]; })()")
        # 2. la bande en pro, pas en perso
        await pg.evaluate("render()")
        r["bande_pro"] = await pg.evaluate("[!$('sejB').hidden, $('sejB').textContent]")
        await pg.evaluate("switchSpace('perso')"); r["bande_perso"] = await pg.evaluate("$('sejB').hidden"); await pg.evaluate("switchSpace('pro')")
        await pg.click("#sejB"); await pg.wait_for_timeout(300)
        r["feuille"] = await pg.evaluate("[$('sejSh').classList.contains('show'), [...document.querySelectorAll('#sejSh button')].map(b => b.textContent)]")
        await pg.evaluate("hide()")
        # 3. le contexte de Claude, les briefs
        r["contexte"] = await pg.evaluate("sejContexte()")
        r["brief_matin"] = await pg.evaluate("jvBriefNotif(today(), 'matin').body.split('\\n')[0]")
        r["brief_soir"] = await pg.evaluate("jvBriefNotif(today(), 'soir').body.split('\\n')[0]")
        # 4. la météo des briefs, la météo sans lieu, le trajet sans départ
        await pg.evaluate("LS.set('copilote_meteo', null)"); urls.clear()
        await pg.evaluate("jvBriefPrep()"); await pg.wait_for_timeout(300)
        r["meteo_brief"] = [u.split("?")[1][:40] for u in urls if "api.open-meteo.com/v1/forecast" in u]
        urls.clear(); await pg.evaluate("toolMeteo({}).catch(() => null)"); await pg.wait_for_timeout(300)
        r["meteo_outil"] = [u.split("name=")[1] for u in urls if "geocoding-api.open-meteo.com" in u]
        r["trajet"] = await pg.evaluate("JV_LOCAL.trajet_voiture({ arrivee: 'Paris' }).then(x => x.depart || x.erreur)")
        # 5. un départ en voiture demain matin : depuis l'hôtel
        r["depart"] = await pg.evaluate("""(() => { const it = { id: 'zr', title: 'Rendez-vous golf', cat: 'rdv', due: ymd(addDays(1)), time: '10:00', u: 2, done: false, created: Date.now() }; S.items.push(it);
          jvSortieApplique(it, { mode: 'voiture', sig: 's1', l: { g: { nom: 'Golf', lat: 48.70, lon: 6.20 } } }, null, true);
          const t = S.items.find(i => i.jvFor === 'zr'); return [/depuis Hôtel du Parc/.test(it.note || ''), t ? t.title : null]; })()""")
        r["origines"] = await pg.evaluate("[sejOrigine(today(), '09:00'), (sejOrigine(ymd(addDays(1)), '09:00') || {}).nom, (sejOrigine(ymd(addDays(1)), '15:00') || {}).nom, sejOrigine(ymd(addDays(5)), '09:00')]")
        # 6. le matin où il quitte l'hôtel : un rappel normal, et Waze
        await pg.evaluate("LS.set('tempo_push', true); syncReminders()"); await pg.wait_for_timeout(1500)
        r["rappel"] = await pg.evaluate("(() => { const n = __ln.sched.find(n => /^Dernière nuit/.test(n.title)); return n ? [n.title, n.channelId, new Date(n.schedule.at).toTimeString().slice(0, 5), n.extra.url.startsWith('./?sejour=')] : null; })()")
        await pg.evaluate("__tn.length = 0; history.replaceState(null, '', location.pathname + '?sejour=' + sejTous()[0].id); handleShare()"); await pg.wait_for_timeout(200)
        r["waze"] = await pg.evaluate("__tn.filter(x => x[0] === 'openUrl').map(x => x[1].url.slice(0, 40))")
        # 7. le journal
        r["journal"] = await pg.evaluate("JV_LOCAL.journal({ lieu: 'Martin' }).then(x => (x.deplacements || []).map(d => d.lieu + ' ' + d.hotel))")
        # 8. l'hôtel seul s'accroche au déplacement en cours ; terminer ; retirer ; annuler
        r["hotel_seul"] = await pg.evaluate("(() => { jvSejApply({ hotel: 'Hôtel B', nuits: 1 }); const L = sejTous(); return [L.length, L[0].h.nom, sejNuits(L[0]).length]; })()")
        r["terminer"] = await pg.evaluate("(() => { jvSejApply({ action: 'terminer', id: sejTous()[0].id }); const x = sejTous()[0]; return [x.au === today(), !!x.h]; })()")
        await pg.wait_for_timeout(900)
        await pg.evaluate("$('tBtn').click()"); r["annuler"] = await pg.evaluate("(() => { const x = sejTous()[0]; return [x.au === ymd(addDays(2)), !!x.h]; })()")
        # 9. les réglages
        await pg.evaluate("$('bSet').click()"); await pg.wait_for_timeout(300)
        await pg.evaluate("document.querySelector('#regHome button[data-p=journee]').click()"); await pg.wait_for_timeout(300)
        await pg.evaluate("(() => { const d = $('sejList').closest('details'); d.open = true; })()"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[document.querySelectorAll('#sejList .sejL').length, $('sejList').closest('details').querySelector('summary').textContent]")
        await pg.evaluate("hide()")
        # 10. la dictée
        r["dictee"] = await pg.evaluate("(() => { const v = voxBias(); return [v.length <= 80, ['Client Martin', 'Meaux', 'Hôtel B'].filter(x => v.includes(x)).length, /^Dictée/.test(v[0])]; })()")
        # 11. l'entretien : les prénoms, les contacts, les questions déjà posées, un seul appel
        r["noms"] = await pg.evaluate("jvFcNoms(\"Oui, Julie c'est ma sœur. Alors Paul aussi, Monsieur.\")")
        r["contacts"] = await pg.evaluate("jvFcContacts(\"C'est Julie, ma sœur, et Paul\")")
        await pg.evaluate("LS.set(FC_Q_LS, []); jvFcNoteQ('Très bien. Qui est Paul pour vous ?'); jvFcNoteQ('Bien. Qui est Paul pour vous ?')")
        r["deja"] = await pg.evaluate("LS.get(FC_Q_LS, []).length")
        corps.clear()
        await pg.evaluate("jvFcDebut(); cvSend(\"C'est Julie, ma sœur\")"); await pg.wait_for_timeout(2500)
        last = json.loads(corps[-1]) if corps else {}
        u = (last.get("messages") or [{}])[-1].get("content", "") if last else ""
        sysx = json.dumps(last.get("system", "")) if last else ""
        r["entretien"] = {"appels": len(corps), "deja": "<deja_demande>" in u, "themes": "<themes>" in u, "contacts": "Julie Exemple" in u,
                          "consigne": "contacts_trouves" in sysx and "deja_demande" in sysx, "question_notee": await pg.evaluate("LS.get(FC_Q_LS, []).some(q => /frère/.test(q.q))")}
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

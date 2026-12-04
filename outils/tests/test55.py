import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 81 (appli 44 simulée) : où est monsieur. Ce que la page prépare pour le téléphone (messages « avant de partir »,
# « de retour », « au bureau », zones maison / travail / rendez-vous), l'adresse du client trouvée et le départ calculé
# (routes IGN), puis les réactions : l'espace pro au bureau, le départ coché en montant en voiture, « sur place » chez
# le client, « vous y êtes » au magasin, l'astre « où », les moments « en partant » / « en arrivant au bureau », les réglages.
# Horloge figée (heure de Paris). À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
T = time.strftime("%Y-%m-%d")
def ms(hm): return int(datetime.datetime.fromisoformat(T + "T" + hm + ":00+01:00").timestamp() * 1000)
INIT = """
window.__tn = []; window.__pres = { etat: {}, journal: [], vus: [], bt: '', wifi: 'Box-Exemple', permBt: true, permMouv: false };
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const REP = { info: { native: 44 }, locState: { fine: true, bg: true }, position: { lat: 48.9600, lon: 2.8800 }, presConf: { ok: true }, geoSet: { ok: true, n: 9 },
  presAppareils: { appaires: [{ mac: 'AA:BB', nom: 'MB Bluetooth', cl: 1056, auto: true }, { mac: 'CC:DD', nom: 'Écouteurs', cl: 1048, auto: false }], vus: [], permBt: true },
  presTest: { res: [{ nom: 'En partant de la maison', ok: true, code: 200 }] } };
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); return m === 'presEtat' || m === 'presPose' ? JSON.parse(JSON.stringify(window.__pres)) : (REP[m] || { ok: true }); }) }) : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false, ciel: true, pasAuto: false, jvAlertes: true }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"'); localStorage.setItem('tempo_hint_ring', '1');
const T = '%(T)s', it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'tache', u: 2, due, time }, x || {});
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('r1', 'Rendez-vous chez Client Martin', T, '15:00', { cat: 'rdv', place: '12 rue de la Gare, Meaux', note: 'Code portail 1234' }),
  it('p1', 'Prendre le badge', null, null, { moment: 'partant' }), it('m1', 'Arroser les plantes', null, null, { moment: 'maison', lieuId: 'lm' }),
  it('k1', 'Lait', null, null, { cat: 'courses', lieuId: 'lc' }), it('k2', 'Pain', null, null, { cat: 'courses', lieuId: 'lc' }), it('k3', 'Café', null, null, { cat: 'courses', lieuId: 'lc' }),
  it('e1', 'Appeler le garage', T, null) ], doneDays: [] }));
localStorage.setItem('zap_state', JSON.stringify({ items: [ it('w1', 'Rapport à imprimer', null, null, { moment: 'travail', lieuId: 'lt' }) ], doneDays: [] }));
""" % {"T": T}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=datetime.datetime.fromisoformat(T + "T08:30:00+01:00"))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "geocodage/search" in u: return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"features": [{"geometry": {"coordinates": [2.8786, 48.9587]}, "properties": {"label": "12 Rue de la Gare 77100 Meaux", "city": "Meaux", "score": 0.93}}]}))
            if "navigation/itineraire" in u: return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"duration": 22.4, "distance": 18.3}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        # ses lieux : la maison, le bureau, le magasin
        await pg.evaluate("""(() => { const L = (id, nom, type, lat, lon, d) => MEM.items.set(id, { id, t: Date.now(), d: d || 'perso', g: { nom, type, lat, lon, label: nom } });
          L('lm', 'Maison', 'maison', 48.8720, 2.7830); L('lt', 'Bureau Serris', 'travail', 48.8450, 2.7860, 'pro'); L('lc', 'Hôtel du Parc', 'magasin', 48.8700, 2.7900); })()""")
        await pg.wait_for_timeout(4000)
        await pg.evaluate("render()"); await pg.wait_for_timeout(9000)
        r = {}
        # 1. ce que le téléphone dira : avant de partir, de retour, au bureau
        conf = await pg.evaluate("__tn.filter(x => x[0] === 'presConf').map(x => x[1].conf).slice(-1)[0]")
        r["conf"] = None if not conf else [conf["on"], conf["msgs"].get("depart_maison", {}).get("x"), conf["msgs"].get("arrivee_maison", {}).get("x"), conf["msgs"].get("arrivee_travail", {}).get("x")]
        # 2. l'adresse du client trouvée, le départ calculé avec les routes IGN
        r["geo"] = await pg.evaluate("(() => { const i = S.items.find(x => x.id === 'r1'); return [i.geo && i.geo.label, i.jvBus && !!i.jvBus.task, (i.note || '').split('\\n').slice(-1)[0]]; })()")
        r["depart"] = await pg.evaluate("S.items.filter(i => i.jvFor === 'r1').map(i => [i.title, i.time])")
        # 3. les zones : maison (entrée, sortie), bureau, rendez-vous ; plus de zone « à faire ici » pour la maison
        fz = await pg.evaluate("__tn.filter(x => x[0] === 'geoSet').map(x => x[1].fences).slice(-1)[0]")
        r["zones"] = None if not fz else sorted(set([f["id"].split("-lt")[0].split("-r1")[0] + ("·" + f["pres"]["k"] if f.get("pres") else "") for f in fz]))
        # 4. au bureau (Wi-Fi) : l'espace pro, tout seul
        await pg.evaluate("__pres.etat = { k: 'travail', t: Date.now(), src: 'wifi', nom: 'Bureau Serris' }; presLis()"); await pg.wait_for_timeout(600)
        r["bureau"] = await pg.evaluate("[SPACE, $('toast') ? $('toast').textContent : '']")
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(300)
        # 5. en montant en voiture, près de l'heure : le départ s'allume
        dep = await pg.evaluate("(S.items.find(i => i.jvFor === 'r1') || {}).time")
        if dep:
            await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T" + dep + ":00+01:00") - datetime.timedelta(minutes=4))
        await pg.evaluate("__pres.etat = { k: 'route', t: Date.now(), src: 'bt' }; presLis()"); await pg.wait_for_timeout(600)
        r["depart_fait"] = await pg.evaluate("S.items.filter(i => i.jvFor === 'r1').map(i => i.done)")
        # 6. chez le client : « sur place », la fiche
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T14:50:00+01:00"))
        await pg.evaluate("__pres.etat = { k: 'client', t: Date.now(), src: 'garé', nom: 'Client Martin', id: 'r1' }; presLis().then(() => { cielPeint(); paintPoint(); })"); await pg.wait_for_timeout(600)
        r["client"] = await pg.evaluate("[$('point').textContent, !!(cielIntervention() || {}).sur, [...document.querySelectorAll('#cielJour .cAstre.ou')].length]")
        # 7. au magasin, voiture arrêtée : « vous y êtes »
        await pg.evaluate("__pres.etat = { k: 'gare', t: Date.now() - 60e3, src: 'bt' }; __pres.lieu = { id: 'courses-lc', t: Date.now() }; presLis().then(() => paintPoint())"); await pg.wait_for_timeout(600)
        r["magasin"] = await pg.evaluate("$('point').textContent")
        # 8. l'astre « où » : toucher = ce qui s'est passé, et corriger
        await pg.evaluate("document.querySelector('#cielJour .cAstre.ou').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); await pg.wait_for_timeout(300)
        r["astre"] = await pg.evaluate("[!$('cielPop').hidden, $('cielPop').textContent.slice(0, 40), $('cielPop').querySelectorAll('button[data-p]').length]")
        # 9. la fiche : « en partant »
        r["fiche"] = await pg.evaluate("""(() => { const i = S.items.find(x => x.id === 'e1'); openEdit(i); const B = [...$('eMmt').querySelectorAll('button')].filter(b => !b.hidden).map(b => b.textContent);
          $('eMmt').querySelector('[data-m=partant]').click(); const v = [B, i.moment, whenLabel(i)]; hide(); return v; })()""")
        # 10. les réglages : la voiture, le Wi-Fi, un automatisme essayé
        await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(800)
        r["reglages"] = await pg.evaluate("[!!$('presReg'), [...$('presReg').querySelectorAll('button[data-car]')].map(b => b.textContent + (b.classList.contains('on') ? '*' : '')), !!$('presReg').querySelector('[data-wf=maison]')]")
        await pg.evaluate("$('presReg').querySelector('[data-wf=maison]').click()"); await pg.wait_for_timeout(800)
        await pg.evaluate("$('presAutoDep').value = 'https://ha.exemple/api/webhook/abc'; $('presAutoDep').dispatchEvent(new Event('change', { bubbles: true }))"); await pg.wait_for_timeout(300)
        await pg.evaluate("$('presReg').querySelector('[data-at=depart_maison]').click()"); await pg.wait_for_timeout(500)
        r["reglages_apres"] = await pg.evaluate("[JSON.stringify(presLoc().wifis), presLoc().autos.map(a => a.quand), $('presAutoSt').textContent]")
        conf2 = await pg.evaluate("__tn.filter(x => x[0] === 'presConf').map(x => x[1].conf).slice(-1)[0]")
        r["conf_apres"] = [list(conf2["wifis"].keys()), len(conf2["autos"])]
        r["rapport"] = await pg.evaluate("(async () => (await jvRapportTech()).includes('LOT 81 · OÙ EST MONSIEUR'))()")
        r["erreurs"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

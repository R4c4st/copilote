import asyncio, json, time
from playwright.async_api import async_playwright
# Lot 75 : le lecteur (à répondre ou pas, déjà répondu vu ou déduit, à faire, pro/perso, infos de groupe), « c'est fait »,
# « pas pertinent » et pourquoi (règles), la pile « à vérifier », la file du téléphone qui part au lecteur, le Hub sans porte.
# Téléphone (appli 41) et Claude simulés. À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
NOW = int(time.time() * 1000)
M = lambda mn: NOW - mn * 60000
CONVS = [
  {"id": "cA", "nom": "Julie Exemple", "app": "WhatsApp", "g": False, "der": {"t": M(5), "moi": False, "x": "Tu passes samedi ?"}},
  {"id": "cB", "nom": "Golf du jeudi", "app": "WhatsApp", "g": True, "der": {"t": M(6), "moi": False, "x": "Marc : départ 9h samedi"}},
  {"id": "cC", "nom": "Marc Martin", "app": "SMS", "g": False, "der": {"t": M(2), "moi": True, "x": "Ok je passe demain"}},
  {"id": "cD", "nom": "Thomas", "app": "WhatsApp", "g": False, "der": {"t": M(3), "moi": False, "x": "Merci, c'est noté"}},
  {"id": "cE", "nom": "Lea", "app": "WhatsApp", "g": False, "der": {"t": M(4), "moi": False, "x": "Bon, on verra"}},
]
FILS = {c["id"]: {"m": [{"t": c["der"]["t"] - 60000, "moi": False, "de": c["nom"], "x": "Salut"}, {"t": c["der"]["t"], "moi": c["der"]["moi"], "de": c["nom"], "x": c["der"]["x"]}]} for c in CONVS}
DEM = time.strftime("%Y-%m-%d", time.localtime(time.time() + 86400))
REP = {
  "cA": {"attend": True, "repondu": False, "confiance": 0.9, "raison": "question sur samedi", "espace": "perso", "faire": [{"titre": "Golf avec Julie Exemple", "date": DEM, "heure": "09:00", "lieu": "Golf du Parc", "sur": 0.95}, {"titre": "Apporter le gâteau", "date": None, "heure": None, "lieu": None, "sur": 0.5}], "info": ""},
  "cB": {"attend": False, "repondu": False, "confiance": 0.9, "raison": "information de groupe", "espace": "perso", "faire": [], "info": "départ 9 h samedi"},
  "cD": {"attend": False, "repondu": True, "confiance": 0.9, "raison": "il a répondu", "espace": "pro", "faire": [], "info": ""},
  "cE": {"attend": True, "repondu": False, "confiance": 0.4, "raison": "peut-être une question", "espace": "perso", "faire": [], "info": ""},
}
INIT = """
window.__tn = []; window.__convs = %s; window.__fils = %s;
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  return async o => { __tn.push([k, o || null]);
    if (k === 'info' || k === 'webReady') return { native: 41 };
    if (k === 'conversations') return { items: JSON.parse(JSON.stringify(window.__convs)) };
    if (k === 'fil') return JSON.parse(JSON.stringify(window.__fils[o.id] || { m: [] }));
    if (k === 'accesEtat') return { actif: false, n: 0, journal: [] };
    if (k === 'accesDiag') return { on: false, lignes: [] };
    if (k === 'hubReglage') return { snapOn: false, snapNoms: '' };
    if (k === 'repOuvrir') return { ok: true };
    if (k === 'getInbox') return { items: [] };
    return {}; };
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, team: 'Cédric, Tom', key: 'cle-de-test' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
if (!sessionStorage.getItem('pret')) { sessionStorage.setItem('pret', '1'); localStorage.setItem('zap_space', '"perso"'); }
""" % (json.dumps(CONVS), json.dumps(FILS))
async def main():
    appels = []
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysp = json.dumps(body.get("system", ""))
                if "lecteur de Nestor" in sysp:
                    txt = body["messages"][0]["content"]; ids = [l.split("id: ")[1].split(" ")[0] for l in txt.split("\n") if l.startswith("### id: ")]
                    appels.append(ids)
                    out = {"c": [dict(REP[i], id=i) for i in ids if i in REP]}
                    return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": json.dumps(out, ensure_ascii=False)}], "usage": {"input_tokens": 900, "output_tokens": 200}}))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "Une seule chose aujourd'hui."}], "usage": {"input_tokens": 10, "output_tokens": 5}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        # des tâches d'avant : « Répondre à Marc Martin » (ancien tri) et « Répondre à Thomas » (lecteur)
        await pg.evaluate("""(() => { const d = today();
          S.items.push({ id: 'old1', created: 1, done: false, title: 'Répondre à Marc Martin', cat: 'message', src: 'téléphone', u: 2, due: d, mail: { to: 'Marc Martin', via: 'sms' } },
                       { id: 'old2', created: 2, done: false, title: 'Répondre à Thomas', cat: 'message', src: 'lecteur', u: 2, due: d, conv: 'cD', convNom: 'Thomas' });
          save(); LEC.depart = Date.now() - 86400e3; LEC.t = 0; })()""")
        await pg.evaluate("lecTour(true)"); await pg.wait_for_timeout(800)
        r = {}
        r["appels"] = appels[:]
        r["taches"] = await pg.evaluate("['pro','perso'].flatMap(sp => spaceState(sp).items.filter(i => i.src === 'lecteur' || /^old/.test(i.id)).map(i => [sp, i.title, i.done, i.doneWhy || '', i.due || '', i.time || '']))")
        r["pile"] = await pg.evaluate("LEC.pile.map(p => [p.k, p.titre])")
        r["infos"] = await pg.evaluate("LEC.infos.map(i => [i.nom, i.x])")
        r["pastille"] = await pg.evaluate("[!$('lecPil').hidden, $('lecPil').textContent]")
        r["contexte"] = await pg.evaluate("cvContexte().then(t => /départ 9 h samedi/.test(t) && /à vérifier/.test(t))")
        # « pas pertinent · juste de l'info » sur un groupe : règle, et le groupe n'est plus envoyé au lecteur
        await pg.evaluate("""(() => { const c = { id: 'cB', nom: 'Golf du jeudi', app: 'WhatsApp', g: true, der: { x: 'Qui vient ?', t: Date.now() } }; const it = lecCree(c, 'perso', 'test'); render(); openEdit(it); })()""")
        await pg.wait_for_timeout(300)
        r["fiche"] = await pg.evaluate("[$('eFait').textContent, $('eNon').hidden, $('eRaisons').hidden]")
        await pg.click("#eNon"); await pg.click("#eRaisons [data-r=info]"); await pg.wait_for_timeout(300)
        r["regle_groupe"] = await pg.evaluate("[LEC.regles['c:cB'] && LEC.regles['c:cB'].quoi, S.items.some(i => i.conv === 'cB' && !i.done), $('toast').textContent]")
        await pg.evaluate("window.__convs.find(c => c.id === 'cB').der = { t: Date.now(), moi: false, x: 'Lea : on se retrouve au club' }; LEC.t = 0;")
        n0 = len(appels); await pg.evaluate("lecTour(true)"); await pg.wait_for_timeout(600)
        r["groupe_sans_lecteur"] = [len(appels) == n0 or all("cB" not in a for a in appels[n0:]), await pg.evaluate("LEC.infos.find(i => i.id === 'cB').x")]
        # « c'est fait » dans la fiche
        await pg.evaluate("openEdit(S.items.find(i => i.title === 'Répondre à Julie Exemple'))"); await pg.wait_for_timeout(200)
        await pg.click("#eFait"); await pg.wait_for_timeout(300)
        r["c_est_fait"] = await pg.evaluate("[S.items.find(i => i.title === 'Répondre à Julie Exemple').done, LEC.faits, LEC.retours.slice(-1)[0].k]")
        # glisser à gauche une tâche née d'un message : « pourquoi ? »
        await pg.evaluate("(() => { const it = lecCree({ id: 'cE', nom: 'Lea', app: 'WhatsApp', g: false, der: { x: 'Bon, on verra', t: Date.now() } }, 'perso', ''); render(); deleteItem(it); })()")
        await pg.wait_for_timeout(300)
        r["pourquoi"] = await pg.evaluate("!$('lecWhy').classList.contains('off')")
        await pg.click("#lecWhy [data-r=compris]"); await pg.wait_for_timeout(200)
        r["retour_glisse"] = await pg.evaluate("LEC.retours.slice(-1)[0].k")
        # la pile : « oui » crée, « non » ne revient plus
        await pg.click("#lecPil"); await pg.wait_for_timeout(300)
        r["pile_cartes"] = await pg.evaluate("[...document.querySelectorAll('#lecL .lecC b')].map(b => b.textContent)")
        await pg.evaluate("(() => { const c = [...document.querySelectorAll('#lecL .lecC')].find(x => /Apporter/.test(x.textContent)); c.querySelector('[data-a=oui]').click(); })()"); await pg.wait_for_timeout(500)
        await pg.evaluate("(() => { const c = [...document.querySelectorAll('#lecL .lecC')].find(x => /Lea/.test(x.textContent)); if (c) c.querySelector('[data-a=non]').click(); })()"); await pg.wait_for_timeout(1500)
        r["apres_pile"] = await pg.evaluate("[LEC.pile.length, S.items.some(i => i.title === 'Apporter le gâteau'), Object.keys(LEC.non).length, $('lecPil').hidden]")
        # changer d'espace une tâche du lecteur : la personne y reste
        await pg.evaluate("(() => { const it = lecCree({ id: 'cX', nom: 'Tom', app: 'SMS', g: false, der: { x: 'Le matériel est arrivé', t: Date.now() } }, 'perso', ''); render(); openEdit(it); })()")
        await pg.wait_for_timeout(200); await pg.click("#eSpace"); await pg.wait_for_timeout(300)
        r["espace_appris"] = await pg.evaluate("[LEC.regles['n:tom'] && LEC.regles['n:tom'].sp, lecEspace({ id: 'cY', nom: 'Tom', g: false })]")
        # « agir » sur « Répondre à… » ouvre la vraie conversation
        await pg.evaluate("(async () => { const it = lecCree({ id: 'cA', nom: 'Julie Exemple', app: 'WhatsApp', g: false, der: { x: 'Et dimanche ?', t: Date.now() } }, SPACE, ''); await act(it); })()")
        await pg.wait_for_timeout(300)
        r["agir"] = await pg.evaluate("__tn.filter(x => x[0] === 'repOuvrir').map(x => x[1].id)")
        # la file du téléphone : WhatsApp part au lecteur, plus chez Claude en vrac
        await pg.evaluate("""(() => { window.__cap = 0; capture = async () => { window.__cap++; return true; };
          LS.set('tempo_iq', [{ kind: 'whatsapp', who: 'Julie Exemple', num: '', body: 'Et dimanche ?', at: new Date().toISOString(), app: 'WhatsApp' }]); })()""")
        await pg.evaluate("processInbox()"); await pg.wait_for_timeout(600)
        r["file"] = await pg.evaluate("[window.__cap, (LS.get('tempo_iq', []) || []).length]")
        # le Hub n'a plus de porte ; réglages ; rapport technique
        r["hub"] = await pg.evaluate("[!document.getElementById('mHub'), getComputedStyle(document.getElementById('repChk').closest('div')).display]")
        await pg.evaluate("openReglages('moi')"); await pg.wait_for_timeout(500); await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[$('lecChk').checked, $('lecSt').textContent, $('accSt').textContent.slice(0, 40), $('lecRegles').textContent.slice(0, 80)]")
        r["rapport"] = await pg.evaluate("jvRapportTech(7).then(t => (t.match(/LOT 75[^\\n]*\\n[^\\n]*/) || [''])[0].slice(0, 160))")
        r["errors"] = errors[:4]
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

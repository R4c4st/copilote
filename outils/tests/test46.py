import asyncio, json
from playwright.async_api import async_playwright
# Correctif v113 : une heure enregistrée en nombre (ou autre que du texte) sur une chose de demain faisait planter
# la phrase d'accueil au démarrage, et tout ce qui se charge ensuite (tiroir, entrée « messages », réglages, conversation).
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 39 });
  return async () => ({});
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
if (!sessionStorage.getItem('pret')) {
  sessionStorage.setItem('pret', '1');
  localStorage.setItem('zap_space', '"pro"');
}
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        # des heures mal typées sur des choses de demain et d'aujourd'hui, et une phrase d'accueil v4 déjà enregistrée
        await pg.evaluate("""(() => { const dem = jvAjoute(today(), 1);
          S.items.push({ id: 'h1', created: 1, done: false, title: 'Client Martin', cat: 'rdv', u: 2, due: dem, time: 9 },
                       { id: 'h2', created: 2, done: false, title: 'Hôtel du Parc', cat: 'tache', u: 2, due: dem, time: 14.5 },
                       { id: 'h3', created: 3, done: false, title: 'Marc Martin', cat: 'appel', u: 2, due: today(), time: true },
                       { id: 'h4', created: 4, done: false, title: 'Serris', cat: 'tache', u: 2, due: dem, time: '10:00' });
          S.brief = { v: 4, sig: openSig(), text: "Rien aujourd'hui, monsieur ; trois choses demain, dès 9h." }; save(); })()""")
        errors.clear()
        await pg.reload(); await pg.wait_for_timeout(3500)
        r = {}
        r["erreurs"] = errors[:3] or "aucune"
        r["phrase"] = await pg.evaluate("$('point').textContent")
        r["heures"] = await pg.evaluate("S.items.filter(i => /^h\\d$/.test(i.id)).map(i => i.time)")
        r["entree_messages"] = await pg.evaluate("!!document.getElementById('mHub')")
        r["tiroir_visible"] = await pg.evaluate("!document.body.classList.contains('tirCache')")
        await pg.evaluate("show('menu')"); await pg.wait_for_timeout(300)
        await pg.click("#mSet"); await pg.wait_for_timeout(700)
        r["reglages"] = await pg.evaluate("document.getElementById('reg').classList.contains('show')")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        await pg.evaluate("show('menu')"); await pg.wait_for_timeout(300)
        await pg.click("#mConv"); await pg.wait_for_timeout(700)
        r["conversation"] = await pg.evaluate("document.getElementById('conv').classList.contains('show')")
        # et même si la phrase plantait encore, le reste doit tenir
        r["render_resiste"] = await pg.evaluate("(() => { const f = pointValide; pointValide = () => { throw new Error('x'); }; try { render(); return $('point').textContent.length > 0; } catch (e) { return 'plante : ' + e; } finally { pointValide = f; } })()")
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

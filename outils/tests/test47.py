import asyncio, json
from playwright.async_api import async_playwright
# v114 : le filet de secours. Si l'écran plante au démarrage, Nestor cherche quand même une mise à jour et garde l'erreur ;
# quand tout va bien, il n'intervient pas.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
INIT = """
window.__tn = [];
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  return async o => { __tn.push([k, o || null]); return k === 'info' || k === 'webReady' ? { native: 40 } : {}; };
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
async def essai(b, casse, build):
    pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
    pg.on("pageerror", lambda e: errors.append(str(e)))
    html = open("../../index.html", encoding="utf-8").read()
    if casse:   # le script principal plante tout de suite (le filet est dans son propre script, avant)
        i = html.index("<script>", html.index("window.NESTOR_BUILD")) + len("<script>")
        html = html[:i] + "\nthrow new Error('plantage de test');" + html[i:]
    async def route(r):
        u = r.request.url
        if u.endswith("/index.html"): return await r.fulfill(status=200, content_type="text/html; charset=utf-8", body=html)
        if "version.json" in u: return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"build": build, "apk": 40, "minNative": 1}))
        if u.startswith("http://127.0.0.1"): return await r.continue_()
        return await r.fulfill(status=200, content_type="application/json", body="{}")
    await pg.route("**/*", route); await pg.add_init_script(INIT)
    await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(7500)
    tn = await pg.evaluate("__tn")
    r = {"maj": [o for k, o in tn if k == "updateWeb"], "pret": await pg.evaluate("[!!window.__nestorPret, !!window.__nestorRendu]"),
         "erreur": await pg.evaluate("(JSON.parse(localStorage.getItem('nestor_derniere_erreur') || 'null') || {}).m || ''")}
    await pg.close(); return r
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        r = {}
        import re
        v = int(re.search(r"window\.NESTOR_BUILD = (\d+);", open("../../index.html", encoding="utf-8").read()).group(1))   # la version en cours, quelle qu'elle soit
        r["normal_a_jour"] = await essai(b, False, v)
        r["casse_maj_dispo"] = await essai(b, True, v + 1)
        r["casse_deja_a_jour"] = await essai(b, True, v)
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

import asyncio, json
from playwright.async_api import async_playwright
# Lot 44 : la nuit étoilée — réglage jamais / automatique / toujours, soleil calculé sur place, fondu, ciel, barres Android, lisibilité
def lum(h):
    h = h.strip().lstrip("#"); c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    c = [x / 12.92 if x <= .03928 else ((x + .055) / 1.055) ** 2.4 for x in c]
    return .2126 * c[0] + .7152 * c[1] + .0722 * c[2]
def contraste(a, b):
    la, lb = sorted([lum(a), lum(b)], reverse=True); return round((la + .05) / (lb + .05), 1)
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("""localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));
          window.Capacitor = { Plugins: { SystemBars: { setStyle: o => { (window.__sb = window.__sb || []).push(o.style); return Promise.resolve(); } } } };""")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        r["mode_par_defaut"] = await pg.evaluate("nuitMode()")
        # le soleil au centre d'une ville : fin novembre et à la Saint-Jean
        await pg.evaluate("CFG.ville = 'Villeneuve'; CFG.villeGeo = { v: 'Villeneuve', lat: 48.69, lon: 6.18 }; saveCfg()")
        r["soleil_novembre"] = await pg.evaluate("(() => { const S = soleil(new Date(2026, 10, 29), jvCentre().lat, jvCentre().lon); return [nuitH(S.lever), nuitH(S.coucher)]; })()")
        r["soleil_juin"] = await pg.evaluate("(() => { const S = soleil(new Date(2026, 5, 21), jvCentre().lat, jvCentre().lon); return [nuitH(S.lever), nuitH(S.coucher)]; })()")
        r["auto"] = await pg.evaluate("[nuitAuto(new Date(2026, 10, 29, 6, 30)), nuitAuto(new Date(2026, 10, 29, 12, 0)), nuitAuto(new Date(2026, 10, 29, 17, 30)), nuitAuto(new Date(2026, 5, 21, 21, 0)), nuitAuto(new Date(2026, 5, 21, 23, 0))]")
        # « toujours » : la nuit, le ciel, les barres claires (on part du jour, quelle que soit l'heure du test)
        await pg.evaluate("document.querySelector('#nuitSl button[data-v=off]').click()"); await pg.wait_for_timeout(3300)
        await pg.evaluate("window.__sb = []; document.querySelector('#nuitSl button[data-v=on]').click()")
        r["fondu_pendant"] = await pg.evaluate("document.body.classList.contains('fondu')")
        await pg.wait_for_timeout(3300)
        r["fondu_fini"] = not await pg.evaluate("document.body.classList.contains('fondu')")
        r["toujours"] = await pg.evaluate("[nuitMode(), document.body.classList.contains('nuit'), document.documentElement.classList.contains('nuit'), document.querySelectorAll('#ciel canvas').length, getComputedStyle($('ciel')).opacity]")
        r["barres"] = await pg.evaluate("window.__sb")
        for sp in ["perso", "pro"]:
            await pg.evaluate(f"switchSpace('{sp}')"); await pg.wait_for_timeout(200)
            v = await pg.evaluate("(() => { const c = getComputedStyle(document.body); const hx = x => { const m = x.match(/\\d+/g); return m ? '#' + m.slice(0, 3).map(n => (+n).toString(16).padStart(2, '0')).join('') : x.trim(); }; return [hx(c.getPropertyValue('--bg')), hx(c.getPropertyValue('--fg')), hx(c.getPropertyValue('--mut')), hx(getComputedStyle($('reg')).backgroundColor)]; })()")
            r["lisible_" + sp] = {"fond": v[0], "texte": contraste(v[1], v[0]), "gris": contraste(v[2], v[0]), "panneau_sombre": lum(v[3]) < .05}
        r["le_ciel_ne_capte_pas_les_doigts"] = await pg.evaluate("getComputedStyle($('ciel')).pointerEvents")
        # « jamais » : l'appli claire d'avant, à l'identique
        await pg.evaluate("document.querySelector('#nuitSl button[data-v=off]').click()"); await pg.wait_for_timeout(3300)
        r["jamais"] = await pg.evaluate("[nuitMode(), document.body.classList.contains('nuit'), getComputedStyle(document.body).getPropertyValue('--bg').trim(), window.__sb.slice(-1)[0]]")
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(200)
        r["jour_perso_inchange"] = await pg.evaluate("[getComputedStyle(document.body).getPropertyValue('--air1').trim(), getComputedStyle(document.body).getPropertyValue('--air3').trim()]")
        # « automatique » : le texte du réglage annonce l'heure
        await pg.evaluate("document.querySelector('#nuitSl button[data-v=auto]').click()"); await pg.wait_for_timeout(300)
        r["auto_texte"] = await pg.evaluate("[nuitMode(), /\\d+ h \\d\\d/.test($('nuitSt').textContent), document.body.classList.contains('nuit') === nuitAuto()]")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

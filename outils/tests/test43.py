import asyncio, json
from playwright.async_api import async_playwright
# Lot 70 : le tiroir à l'ouverture — caché tant que l'écran change de taille, puis en fondu ; recalé aussitôt ensuite ;
# l'ouverture et la fermeture du tiroir gardent leur glissé.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
INIT = """
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
const t = new Date(), j = `${t.getFullYear()}-${String(t.getMonth() + 1).padStart(2, '0')}-${String(t.getDate()).padStart(2, '0')}`;
localStorage.setItem('zap_space', '"pro"');
localStorage.setItem('zap_state', JSON.stringify({ items: Array.from({ length: 9 }, (_, i) => ({ id: 'x' + i, created: Date.now(), done: false, doneAt: null, title: 'Tâche ' + i, cat: 'tache', ch: '', u: 2, due: j, time: null, note: '' })), doneDays: [] }));
"""
VIS = "(() => { const r = $('tiroir').getBoundingClientRect(); return Math.round(innerHeight - r.top); })()"
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 780}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.add_init_script(INIT)
        r = {}
        await pg.goto("http://127.0.0.1:8765/index.html", wait_until="domcontentloaded")
        r["cache_au_debut"] = await pg.evaluate("[document.body.classList.contains('tirCache'), getComputedStyle($('tiroir')).opacity]")
        # Android agrandit la fenêtre pendant le démarrage : le tiroir attend que la taille ne bouge plus
        await pg.set_viewport_size({"width": 412, "height": 820}); await pg.wait_for_timeout(300)
        await pg.set_viewport_size({"width": 412, "height": 860}); await pg.wait_for_timeout(250)
        r["cache_pendant"] = await pg.evaluate("document.body.classList.contains('tirCache')")
        await pg.wait_for_timeout(900)
        r["visible_apres"] = await pg.evaluate("[document.body.classList.contains('tirCache'), " + VIS + "]")
        # un changement de taille ensuite : recalé tout de suite
        await pg.set_viewport_size({"width": 412, "height": 700}); await pg.wait_for_timeout(50)
        r["recale"] = await pg.evaluate(VIS)
        await pg.wait_for_timeout(300)
        # l'ouverture et la fermeture glissent toujours
        r["transition"] = await pg.evaluate("getComputedStyle($('tiroir')).transitionProperty")
        await pg.evaluate("tiroirOuvre()"); await pg.wait_for_timeout(120)
        r["ouvre_en_cours"] = await pg.evaluate(VIS)
        await pg.wait_for_timeout(600)
        r["ouvert"] = await pg.evaluate(VIS)
        await pg.evaluate("tiroirFerme()"); await pg.wait_for_timeout(700)
        r["ferme"] = await pg.evaluate(VIS)
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False))
        await b.close()
asyncio.run(main())

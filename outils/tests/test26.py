import asyncio, json
from playwright.async_api import async_playwright
# Lot 43 : la couleur se gagne — le fond s'intensifie à chaque chose réglée dans la journée, et repart pâle le lendemain
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        etat = "[+TEINTE_T.toFixed(2), document.body.style.getPropertyValue('--air1'), document.body.style.getPropertyValue('--glowA')]"
        await pg.evaluate("switchSpace('pro')"); await pg.wait_for_timeout(300)
        await pg.evaluate("""(() => { const n = Date.now(); S.items = S.items.filter(i => !i.done);
          for (let k = 0; k < 6; k++) S.items.unshift({ id: 'x' + k, title: 'Tâche ' + k, cat: 'tache', due: today(), u: 2, done: false, created: n + k });
          S.items.unshift({ id: 'c1', title: 'Pain', cat: 'courses', done: false, created: n, u: 1 }); render(); })()""")
        r["matin_pale"] = await pg.evaluate(etat)
        r["une_chose"] = await pg.evaluate("(() => { markDone(S.items.find(i => i.id === 'x0')); render(); return " + etat + "; })()")
        r["trois_choses"] = await pg.evaluate("(() => { markDone(S.items.find(i => i.id === 'x1')); markDone(S.items.find(i => i.id === 'x2')); render(); return " + etat + "; })()")
        r["courses_ne_comptent_pas"] = await pg.evaluate("(() => { const a = TEINTE_T; markDone(S.items.find(i => i.id === 'c1')); render(); return TEINTE_T === a; })()")
        # l'autre espace compte aussi : la journée entière, avec sa couleur à lui
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(300)
        r["perso_meme_journee"] = await pg.evaluate(etat)
        await pg.evaluate("switchSpace('pro')"); await pg.wait_for_timeout(300)
        # annuler une chose réglée fait redescendre la couleur
        r["annuler_redescend"] = await pg.evaluate("(() => { const a = TEINTE_T; const i = S.items.find(x => x.id === 'x2'); i.done = false; i.doneAt = null; render(); return TEINTE_T < a; })()")
        # le lendemain : on repart pâle
        r["lendemain_pale"] = await pg.evaluate("(() => { S.items.forEach(i => { if (i.doneAt) i.doneAt -= 864e5; }); render(); return " + etat + "; })()")
        r["fond_lisible"] = await pg.evaluate("(() => { S.items.filter(i => i.id.startsWith('x')).forEach(i => { i.done = true; i.doneAt = Date.now(); }); for (let k = 0; k < 20; k++) S.items.push({ id: 'y' + k, title: 'y', cat: 'tache', done: true, doneAt: Date.now(), u: 1, created: 1 }); render(); return " + etat + "; })()")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

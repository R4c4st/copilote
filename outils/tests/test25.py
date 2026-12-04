import asyncio, json
from playwright.async_api import async_playwright
# Lot 42 : la liste tout en haut du tiroir, repliée (lot 46 : l'aperçu des articles à la place du nombre ; lot 48 : l'accueil après un échange écran éteint) ; la pastille « liste » ; plus de pastille au changement d'espace
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({ jour: false, key:'sk-test', cvFlux:false, vSay:'0', jvParle:false, filOn:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(300)
        # une journée chargée, une chose plus loin et trois articles
        await pg.evaluate("""(() => { const t = today(), n = Date.now();
          S.items.unshift({ id: 'a1', title: 'Golf', cat: 'tache', due: t, time: '23:50', u: 2, done: false, created: n },
            { id: 'a2', title: 'Appeler Paul', cat: 'appel', due: t, time: null, u: 2, done: false, created: n + 1 },
            { id: 'a3', title: 'Banque', cat: 'tache', due: addDays(9), time: null, u: 1, done: false, created: n + 2 });
          jvAddCourses({ art: [{ a: 'Pain', r: 'boulangerie' }, { a: 'Lait', r: 'frais' }, { a: 'Eau', r: 'boissons' }] });
          showListe = false; render(); })()""")
        await pg.wait_for_timeout(400)
        r["premier_du_tiroir"] = await pg.evaluate("(() => { const f = document.querySelector('#list > section, #list > button'); return f ? f.id || f.className : null; })()")
        r["entete"] = await pg.evaluate("[$('listeBar').firstChild.textContent, document.querySelector('#listeBar .ap').textContent, /\\d/.test($('listeBar').textContent)]")   # « liste », l'aperçu des articles, aucun nombre
        r["repliee"] = await pg.evaluate("getComputedStyle(document.querySelector('#g-liste .listecorps')).display")
        r["pastille"] = await pg.evaluate("(() => { const g = document.querySelector('#glance .gl[data-g=\"liste\"]'); return g ? g.textContent : null; })()")
        r["resume_tiroir"] = await pg.evaluate("(() => { const g = document.querySelector('#tirRes .t-g[data-g=\"liste\"]'); return g ? g.textContent : null; })()")
        # la pastille ouvre le tiroir sur la liste dépliée
        await pg.evaluate("hide()"); await pg.wait_for_timeout(400)   # le rituel du matin peut s'ouvrir selon l'heure du test
        await pg.click("#glance .gl[data-g='liste']"); await pg.wait_for_timeout(600)
        r["pastille_ouvre"] = await pg.evaluate("[document.body.classList.contains('tiroir-ouvert'), getComputedStyle(document.querySelector('#g-liste .listecorps')).display, document.querySelectorAll('#g-liste .listecorps .it').length]")
        # un appui sur l'en-tête la replie, sans rien bouger d'autre
        n0 = await pg.evaluate("document.querySelectorAll('#list .it').length")
        await pg.click("#listeBar"); await pg.wait_for_timeout(300)
        r["appui_replie"] = await pg.evaluate("[getComputedStyle(document.querySelector('#g-liste .listecorps')).display, document.body.classList.contains('tiroir-ouvert')]")
        r["rien_d_autre_ne_bouge"] = n0 == await pg.evaluate("document.querySelectorAll('#list .it').length")
        await pg.click("#listeBar"); await pg.wait_for_timeout(300)
        r["appui_deplie"] = await pg.evaluate("getComputedStyle(document.querySelector('#g-liste .listecorps')).display")
        # refermer le tiroir la replie pour la prochaine fois
        await pg.evaluate("tiroirFerme()"); await pg.wait_for_timeout(500)
        r["fermer_replie"] = await pg.evaluate("[showListe, document.querySelector('#g-liste').classList.contains('ouverte')]")
        # cocher un article (« pris ») garde la liste à sa place
        await pg.evaluate("(() => { const i = S.items.find(x => x.title === 'Pain'); markDone(i); render(); })()"); await pg.wait_for_timeout(300)
        r["apres_pris"] = await pg.evaluate("[document.querySelector('#listeBar .ap').textContent, document.querySelector('#glance .gl[data-g=\"liste\"]').textContent]")
        # un article ajouté déplie la liste pour qu'on le voie
        await pg.evaluate("jvAddCourses({ art: [{ a: 'Beurre', r: 'frais' }] })"); await pg.wait_for_timeout(300)
        r["ajout_deplie"] = await pg.evaluate("document.querySelector('#g-liste').classList.contains('ouverte')")
        # l'espace pro : la pastille dit « pro », la liste se replie
        await pg.evaluate("$('toast').classList.remove('show'); switchSpace('pro')"); await pg.wait_for_timeout(300)
        r["pas_de_pastille_pro"] = await pg.evaluate("!$('toast').classList.contains('show')")
        r["pro_sans_liste"] = await pg.evaluate("[!!$('g-liste'), !!document.querySelector('#glance .gl[data-g=\"liste\"]'), showListe]")
        await pg.evaluate("$('toast').classList.remove('show'); switchSpace('perso')"); await pg.wait_for_timeout(300)
        r["pas_de_pastille_perso"] = await pg.evaluate("!$('toast').classList.contains('show')")
        r["vide"] = await pg.evaluate("(() => { S.items.filter(i => i.cat === 'courses').forEach(i => i.done = true); render(); return [!!$('g-liste'), !!document.querySelector('#glance .gl[data-g=\"liste\"]')]; })()")
        # lot 48 : après un échange écran éteint, l'appli rouvre sur l'accueil, pas sur la conversation
        r["ecran_eteint_accueil"] = await pg.evaluate("""(async () => { show('conv'); await new Promise(r => setTimeout(r, 300)); const a = JV_ASSIST = { verrou: true, t0: Date.now(), mic: false, vues: JV.view.length };
          await jvAssistFin(a); return [!!document.querySelector('.sheet.show'), document.body.classList.contains('tiroir-ouvert'), JV_ASSIST]; })()""")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

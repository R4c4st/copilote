import asyncio, json
from playwright.async_api import async_playwright
# v150 : la vitesse (silence de fin de dictée, aiguillage vers le petit modèle). Serveur : python3 -m http.server 8765 depuis la racine. Clé factice.
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(); errors = []; pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ silence: 1.5, jvCurseurs: { impertinence: 100, concision: 60, initiative: 70 }, jvCurs84: true }))")
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(3000)
        ev = pg.evaluate; r = {}
        r["build"] = await ev("[window.NESTOR_BUILD, TEMPO_BUILD]")
        r["migration"] = await ev("CFG.silence")
        await ev("CFG.silence = 1.5; saveCfg()"); await pg.reload(); await pg.wait_for_timeout(3000)
        r["choix_garde"] = await ev("CFG.silence")
        await ev("CFG.silence = 1")
        r["silence"] = await ev("[jvSilFin('allume le salon', 2000), jvSilFin('allume le salon et', 2000), jvSilFin('allume le salon', 9000), jvSilFin('allume le salon', 17000), jvSilFin(Array(25).fill('mot').join(' '), 3000)]")
        await ev("CFG.key = ''; jvMunitions = () => [{ type: 'report' }]")
        r["routes"] = await ev("""(async () => { const o = {}; for (const q of ["qu'est-ce que j'ai demain ?", "il fait quel temps demain ?", "rappelle-moi d'acheter des vis", "appelle Marc", "ouvre Waze", "tu peux lancer un minuteur de 10 minutes",
            "mets un réveil à 6h", "ton avis, je devrais changer de voiture ?", "je suis crevé, j'en ai marre", "écris un message à Marc", "pourquoi le ciel est bleu ?", "appelle-moi un chat, tu en penses quoi ?"]) { JV_ROUTE_DER = null; const R = await jvAiguillage(q, {}); o[q] = R.ag + " (" + R.pq + ")"; } return o; })()""")
        r["outils"] = await ev("['telephone','chercher_contact','regler_reveil','couper_reveil','lancer_minuteur'].every(o => jvAgent('secretaire').outils.has(o))")
        # en direct : le téléphone clôt après 1 s de silence, pas avant, et attend si la phrase reste en suspens
        r["direct"] = await ev("""(() => { const vu = []; const garde = jvRtFin; jvRtFin = V => vu.push(V.nom);
            const essai = (nom, depuis, txt, age) => { const n = Date.now(), V = { nom, proc: null, spoke: true, t0: n - age, lastLoud: n - depuis, opts: {}, rt: { ok: true, txt } }; VOICE = V; try { recTick(V); } catch (e) {} VOICE = null; };
            essai('court_1200', 1200, 'allume le salon', 3000); essai('court_600', 600, 'allume le salon', 3000); essai('suspens', 1200, 'allume le salon et', 3000); essai('recit', 1500, 'alors ce matin', 17000); essai('vide', 1500, '', 3000);
            jvRtFin = garde; return vu; })()""")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

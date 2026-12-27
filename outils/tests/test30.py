import asyncio, json
from playwright.async_api import async_playwright
# Lot 52 : la maison pour les heures de départ — reconnue sous d'autres noms, un bouton pour l'enregistrer, au plus une fois par jour
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; envois = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if "api.anthropic.com" in r.request.url:
                envois.append(json.loads(r.request.post_data))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "Bien, monsieur."}], "stop_reason": "end_turn", "usage": {"input_tokens": 10, "output_tokens": 3}}))
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        await pg.evaluate("[...MEM.items.keys()].filter(k => (MEM.items.get(k) || {}).g).forEach(k => MEM.items.delete(k)); LS.set('copilote_maison_dem', '')")
        # pas de maison : le message avec son bouton, une seule fois par jour
        await pg.evaluate("$('toast').classList.remove('show'); jvMaisonManque()"); await pg.wait_for_timeout(4800)
        r["message"] = await pg.evaluate("[$('toast').classList.contains('show'), $('tTxt').textContent, ($('toast').querySelector('button') || {}).textContent]")
        await pg.evaluate("$('toast').classList.remove('show'); jvMaisonManque()"); await pg.wait_for_timeout(4800)
        r["pas_deux_fois"] = await pg.evaluate("!$('toast').classList.contains('show')")
        # le bouton : Nestor reçoit la demande d'enregistrer la maison
        await pg.evaluate("LS.set('copilote_maison_dem', ''); $('toast').classList.remove('show'); jvMaisonManque()"); await pg.wait_for_timeout(4800)
        n0 = len(envois)
        await pg.evaluate("($('toast').querySelector('button') || {}).click()"); await pg.wait_for_timeout(1500)
        der = [e for e in envois[n0:] if e.get("max_tokens") not in (8, 16, 160)]
        r["demande_a_nestor"] = bool(der) and "lieu habituel « maison »" in json.dumps(der[-1]["messages"][-1]["content"], ensure_ascii=False)
        # une maison enregistrée sous le nom « Domicile » compte
        await pg.evaluate("MEM.items.set('lz', { id: 'lz', t: 'Lieu habituel : Domicile', g: { lat: 48.69, lon: 6.18, nom: 'Domicile', type: 'autre', label: 'Villeneuve' } })")
        r["domicile_reconnu"] = await pg.evaluate("(jvMaisonLieu() || {}).id")
        await pg.evaluate("LS.set('copilote_maison_dem', ''); $('toast').classList.remove('show'); jvMaisonManque()"); await pg.wait_for_timeout(4800)
        r["plus_de_message"] = await pg.evaluate("!$('toast').classList.contains('show')")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

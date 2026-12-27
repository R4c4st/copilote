import asyncio, json
from playwright.async_api import async_playwright
# Lot 38 : la réponse du petit modèle toujours comprise, la voix (Mistral) dès la première phrase, 1,5 s de silence
TRI = {"r": "Intendant"}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; calls = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                txt = TRI["r"] if body.get("max_tokens") in (8, 16, 160) else "Bien, monsieur."
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 50, "output_tokens": 2}}))
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false, silence:2}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(async()=>{ MEM.tok='A'.repeat(43); MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); })()""")
        r = {}
        # 1. la réponse du petit modèle
        r["lettres"] = await pg.evaluate("""[['S','S'],['**M**','M'],['Réponse : D','D'],['Intendant','I'],['secrétaire.','S'],['m','M'],["D'accord, je dirais M",'M'],['bof','']].map(([t,a]) => jvTriLettre(t) === a ? 'ok' : t + ' → ' + jvTriLettre(t))""")
        n0 = len(calls); r["tri_mot_entier"] = await pg.evaluate("jvTriModele('la chaudière du voisin')")
        r["tri_max_tokens"] = calls[n0]["max_tokens"] if len(calls) > n0 else None
        TRI["r"] = "Je ne sais pas trop"
        r["tri_illisible"] = await pg.evaluate("jvTriModele('un truc vague')")
        r["bn_tri"] = await pg.evaluate("LS.get('copilote_bn', []).filter(e => e.e === 'tri').map(e => e.k + ' / ' + e.d)")
        # 2. la voix dès la première phrase (voix Mistral)
        await pg.evaluate("CFG.jvVoix = 'm:voice_1'")
        r["mistral"] = await pg.evaluate("jvVoixMistral()")
        r["vite_defaut"] = await pg.evaluate("CFG.jvVoixVite !== false")
        flux = ["Bonsoir monsieur, la météo de demain s'annonce plutôt clémente sur Villeneuve. ", "Comptez quinze degrés l'après-midi, ", "avec un ciel voilé le matin et un vent faible venu du sud-ouest."]
        r["vite"] = await pg.evaluate("f => { const d = jvDecoupe(true), out = []; f.forEach((x, i) => { const b = d.ajoute(x); if (b.length) out.push([i, b.map(s => s.length)]); }); out.push(['fin', d.fin().map(s => s.length)]); return out; }", flux)
        r["court"] = await pg.evaluate("() => { const d = jvDecoupe(true); return [d.ajoute('Bien noté, monsieur. ').length, d.ajoute('Je vous le rappelle demain.').length, d.fin().length]; }")
        r["petit_bout"] = await pg.evaluate("() => { const d = jvDecoupe(true); const a = d.ajoute(\"Votre rendez-vous chez le dentiste est confirmé pour jeudi à neuf heures, monsieur. \"); const b = d.ajoute('Bonne soirée.'); return [a.length, b.length, d.fin().map(s => s.length)]; }")
        await pg.evaluate("CFG.jvVoixVite = false")
        r["sans_vite"] = await pg.evaluate("f => { const d = jvDecoupe(true), out = []; f.forEach((x, i) => { const b = d.ajoute(x); if (b.length) out.push([i, b.map(s => s.length)]); }); out.push(['fin', d.fin().map(s => s.length)]); return out; }", flux)
        await pg.evaluate("CFG.jvVoixVite = true")
        # 3. le silence : 2 s devient 1,5 s une fois, et le choix existe
        r["silence"] = await pg.evaluate("[CFG.silence, LS.get('copilote_sil15', '')]")
        await pg.evaluate("openReglages('voix')"); await pg.wait_for_timeout(600)
        r["reglages"] = await pg.evaluate("[$('sSil').value, [...$('sSil').options].map(o => o.value).join(','), $('cvViteChk').checked]")
        await pg.evaluate("$('cvViteChk').click()"); r["vite_coupe"] = await pg.evaluate("CFG.jvVoixVite === false")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        r["enregistre"] = await pg.evaluate("(() => { const c = JSON.parse(localStorage.getItem('zap_cfg')); return [c.silence, c.jvVoixVite]; })()")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

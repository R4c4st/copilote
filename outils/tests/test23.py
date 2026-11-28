import asyncio, json, time
from playwright.async_api import async_playwright
# Lot 39 : ce qui se rattache à une autre tâche va au majordome ; la date dite n'est jamais perdue par un spécialiste
MODE = {"items": []}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; calls = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                last = body["messages"][-1]["content"]
                if isinstance(last, str) and body.get("tools"):
                    j = {"content": [{"type": "tool_use", "id": "n1", "name": "noter", "input": {"items": MODE["items"]}}], "stop_reason": "tool_use", "usage": {"input_tokens": 10, "output_tokens": 5}}
                else: j = {"content": [{"type": "text", "text": "M"}], "stop_reason": "end_turn", "usage": {"input_tokens": 10, "output_tokens": 1}}
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(j))
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(async()=>{ MEM.tok='A'.repeat(43); MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); })()""")
        r = {}
        r["tri"] = await pg.evaluate("""[["passer chercher à manger demain alors que je serai à l'Intermarché", 'majordome'], ['acheter du pain en passant à la boulangerie', 'majordome'],
          ['ajoute chercher à manger à la tâche Intermarché', 'majordome'], ['quand je serai au bureau, rappelle-moi d\\'imprimer le devis', 'majordome'],
          ['ajoute les piles à la liste de courses', 'secretaire'], ['acheter du pain demain', 'secretaire'], ['rappelle-moi d\\'appeler le garage jeudi', 'secretaire']]
          .map(([t, a]) => { const d = jvTriDecide(jvTriLocal(t)); return d.ag === a ? 'ok' : t + ' → ' + d.ag; })""")
        demain = time.strftime("%Y-%m-%d", time.localtime(time.time() + 86400))
        async def note(texte, items):
            MODE["items"] = items; n0 = len(calls)
            await pg.evaluate("t => cvSend(t, {})", texte); await pg.wait_for_timeout(1000)
            m = [c["model"] for c in calls[n0:] if c.get("tools")]
            return m[0] if m else None
        # le secrétaire oublie la date : le téléphone la complète
        m = await note("Acheter des piles demain", [{"title": "Acheter des piles", "cat": "courses", "sp": "perso"}])
        r["filet"] = [m, await pg.evaluate("(S.items.find(i => i.title === 'Acheter des piles') || {}).due"), demain]
        # il l'avait mise : rien ne change
        m = await note("Appeler le garage jeudi", [{"title": "Appeler le garage", "cat": "appel", "sp": "perso", "due": "2026-12-03"}])
        r["date_gardee"] = await pg.evaluate("(S.items.find(i => i.title === 'Appeler le garage') || {}).due")
        # deux choses, une seule datée : on ne devine pas
        m = await note("Acheter du lait et appeler Paul demain", [{"title": "Acheter du lait", "cat": "courses", "sp": "perso"}, {"title": "Appeler Paul", "cat": "appel", "sp": "perso", "due": demain}])
        r["pas_de_devinette"] = await pg.evaluate("(S.items.find(i => i.title === 'Acheter du lait') || {}).due || null")
        # un mémo reste sans date
        m = await note("Note demain que le code du portail est 1234", [{"title": "Code du portail 1234", "cat": "memo", "sp": "perso"}])
        r["memo"] = await pg.evaluate("(S.items.find(i => /portail/.test(i.title)) || {}).due || null")
        r["bn"] = await pg.evaluate("LS.get('copilote_bn', []).filter(e => /date complétée/.test(e.d)).length")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

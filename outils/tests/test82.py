import asyncio, json
from playwright.async_api import async_playwright
# v151 : le second essai du contrôle « fait » ne rejoue rien (erreur 400) ; refusé, Nestor le dit ; une erreur n'est jamais muette.
# Serveur : python3 -m http.server 8765 depuis la racine. Clé factice, API simulée.
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(); errors = []; pg.on("pageerror", lambda e: errors.append(str(e)))
        mode = ["refus"]; corps = []
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                q = json.loads(r.request.post_data or "{}")
                if not q.get("tools"): return await r.fulfill(status=200, content_type="application/json", body="{}")
                corps.append(q)
                note = "Contrôle automatique" in json.dumps(q["messages"], ensure_ascii=False)
                if mode[0] == "panne" or (note and mode[0] == "refus"):
                    return await r.fulfill(status=400, content_type="application/json", body='{"type":"error","error":{"type":"invalid_request_error","message":"refus simule"}}')
                t = "Je n'ai pas la main dessus, monsieur." if note else "C'est fait, la lampe est éteinte."
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "thinking", "thinking": "x", "signature": "s"}, {"type": "text", "text": t}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, key: 'sk-ant-factice' }))")
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(3000)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-ant-factice'; window.__dit = []; jvVoixPhrase = t => window.__dit.push(t)")
        for m in ["refus", "accepte", "panne"]:
            mode[0] = m; corps.clear()
            await ev("window.__dit = []; JV.msgs = []; JV.view = []")
            await ev("cvSend('éteins la lampe du bureau', { voix: true })")
            await pg.wait_for_timeout(500)
            r[m] = {"appels": len(corps), "rejoue_assistant": any(x["messages"][-1]["role"] != "user" or any(y["role"] == "assistant" for y in x["messages"]) for x in corps),
                    "ecran": await ev("JV.view.map(v => v.r + ':' + String(v.t).slice(0, 90))"), "dit": await ev("window.__dit"),
                    "note_gardee": await ev("JSON.stringify(JV.msgs).includes('Contrôle automatique')")}
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

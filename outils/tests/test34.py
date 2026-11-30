import asyncio, json
from playwright.async_api import async_playwright
# Lot 57 : l'entretien « faisons connaissance » enchaîne — une fiche rangée avec « c'est noté » est suivie de la question suivante,
# sauf quand il vient de refermer l'entretien ou qu'il a déjà posé sa question ; la conversation normale ne change pas
def rep(text, tools=None):
    c = ([{"type": "text", "text": text}] if text else []) + [{"type": "tool_use", "id": f"tu_{i}_{t[0]}", "name": t[0], "input": t[1]} for i, t in enumerate(tools or [])]
    return {"content": c, "stop_reason": "tool_use" if tools else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 5}}
FICHE = ("fiche_proche", {"nom": "Julie", "lien": "sa sœur", "categorie": "famille"})
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; calls = []; file = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                out = file.pop(0) if file else rep("Bien, monsieur.")
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(out))
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        async def entretien(phrase, reponses):
            file.clear(); file.extend(reponses); n0 = len(calls)
            await pg.evaluate("(async (t) => { JV_FC.on = true; JV_FC.at = Date.now(); JV_FC.from = JV.msgs.length; try { await cvSend(t, {}); } catch (e) {} })", phrase)
            await pg.wait_for_timeout(900)
            fc = [c for c in calls[n0:] if c.get("tools") and any(t.get("name") == "fiche_proche" for t in c["tools"])]
            dern = await pg.evaluate("(JV.view.filter(v => v.r === 'a').slice(-1)[0] || {}).t || ''")
            res = [m for c in fc[1:2] for m in c.get("messages", []) if isinstance(m.get("content"), list) and any(x.get("type") == "tool_result" for x in m["content"])]
            return {"appels": len(fc), "dit": dern, "resultat_rendu": bool(res), "toujours_ouvert": await pg.evaluate("JV_FC.on")}
        # 1. « c'est noté » + fiche : la question suivante arrive dans la même réponse
        r["note_puis_question"] = await entretien("Julie, c'est ma sœur", [rep("C'est noté, monsieur.", [FICHE]), rep("Et vos parents, monsieur, ils habitent loin ?")])
        # 2. la question est déjà là avec la fiche : un seul appel
        r["question_deja_la"] = await entretien("Marc, c'est mon pote du golf", [rep("Noté. Vous jouez souvent avec lui ?", [("fiche_proche", {"nom": "Marc", "categorie": "golf"})])])
        # 3. il referme l'entretien : pas de relance
        r["fin"] = await entretien("on arrête", [rep("Très bien, monsieur. Deux fiches sont faites.", [("fin_entretien", {})])])
        # 4. fiche sans texte : comme avant, il enchaîne
        r["fiche_seule"] = await entretien("Paul, mon voisin", [rep("", [("fiche_proche", {"nom": "Paul", "categorie": "quotidien"})]), rep("Et le médecin, monsieur, vous avez un généraliste ?")])
        # 5. la conversation normale : une proposition avec du texte ne relance pas
        file.clear(); file.extend([rep("Je vous propose ce rappel, monsieur.", [("proposer_rappel", {"titre": "Pain", "date": "2026-12-01", "heure": "18:00"})])]); n0 = len(calls)
        await pg.evaluate("(async () => { JV_FC.on = false; try { await cvSend('rappelle-moi le pain demain à 18 h', {}); } catch (e) {} })()"); await pg.wait_for_timeout(900)
        r["conversation_normale_appels"] = len([c for c in calls[n0:] if c.get("tools")])
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

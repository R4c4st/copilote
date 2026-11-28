import asyncio, json, time
from playwright.async_api import async_playwright
# Lot 37 : la préchauffe de Haiku à l'ouverture du micro, la mémoire des consignes mesurée, le mode diagnostic, le rapport remis en ordre
def rep(body):
    if body.get("max_tokens") == 1:   # la préchauffe
        return {"content": [{"type": "text", "text": "."}], "stop_reason": "max_tokens", "usage": {"input_tokens": 3, "cache_creation_input_tokens": 15000, "cache_read_input_tokens": 0, "output_tokens": 1}}
    last = body["messages"][-1]["content"]; txt = last.rsplit("\n", 1)[-1] if isinstance(last, str) else ""
    u = {"input_tokens": 300, "cache_creation_input_tokens": 0, "cache_read_input_tokens": 15000, "output_tokens": 20}
    if "pain" in txt:
        return {"content": [{"type": "tool_use", "id": "n1", "name": "noter", "input": {"items": [{"title": "Acheter du pain", "cat": "courses", "sp": "perso"}]}}], "stop_reason": "tool_use", "usage": u}
    return {"content": [{"type": "text", "text": "Vous avez le dentiste demain à 9 h, monsieur."}], "stop_reason": "end_turn", "usage": u}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}, device_scale_factor=2); errors = []; calls = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(rep(body)))
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        old = [{"id": int(time.time() * 1000) - 3600e3, "at": int(time.time() * 1000) - 3600e3, "premier": 5.5, "total": 7.1, "voix": 8.2, "etapes": 3}]
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false})); localStorage.setItem('copilote_chrono', JSON.stringify(%s));" % json.dumps(old))
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(async()=>{ MEM.tok='A'.repeat(43); MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); })()""")
        r = {}
        r["outils_communs"] = await pg.evaluate("JV_AGENTS.secretaire.outils === JV_AGENTS.intendant.outils && JV_AGENTS.intendant.outils === JV_AGENTS.documentaliste.outils && JV_OUTILS_HAIKU.includes('meteo') && JV_OUTILS_HAIKU.includes('noter')")
        # 1. la préchauffe à l'ouverture du micro, une seule fois
        n0 = len(calls)
        await pg.evaluate("try { startListen(); } catch (e) {}"); await pg.wait_for_timeout(800)
        await pg.evaluate("try { stopListen && stopListen(); } catch (e) {} try { idle(); } catch (e) {}")
        await pg.evaluate("try { startListen(); } catch (e) {}"); await pg.wait_for_timeout(600)
        await pg.evaluate("try { stopListen && stopListen(); } catch (e) {} try { idle(); hide(); } catch (e) {}"); await pg.wait_for_timeout(300)
        pre = [c for c in calls[n0:] if c.get("max_tokens") == 1]
        r["prechauffe"] = {"une_seule": len(pre) == 1, "haiku": bool(pre) and "haiku" in pre[0]["model"], "ttl": bool(pre) and pre[0]["system"][0]["cache_control"].get("ttl") == "1h"}
        # le spécialiste envoie exactement le même préfixe (outils puis consignes) : la mémoire réveillée sert
        n0 = len(calls); await pg.evaluate("cvSend('Acheter du pain demain', {})"); await pg.wait_for_timeout(1200)
        sec = [c for c in calls[n0:] if c.get("tools") and c.get("max_tokens") == 2000][0]
        r["meme_prefixe"] = bool(pre) and [t["name"] for t in sec["tools"]] == [t["name"] for t in pre[0]["tools"]] and json.dumps(sec["system"]) == json.dumps(pre[0]["system"])
        n0 = len(calls); await pg.evaluate("cvSend('va-t-il pleuvoir demain ?', {})"); await pg.wait_for_timeout(1200)
        intd = [c for c in calls[n0:] if c.get("tools") and c.get("max_tokens") == 2000][0]
        r["intendant_meme_prefixe"] = [t["name"] for t in intd["tools"]] == [t["name"] for t in sec["tools"]]
        # 2. la mémoire des consignes dans le chrono
        r["chrono_cache"] = await pg.evaluate("(() => { const e = LS.get('copilote_chrono', []).slice(-1)[0]; return { ag: e.ag, c1: e.c1, cr: e.cr, cn: e.cn }; })()")
        # 3. le mode diagnostic : coupé par défaut, puis en petit sous la réponse
        await pg.evaluate("openConv()"); await pg.wait_for_timeout(500)
        r["diag_coupe"] = await pg.evaluate("!$('cvList').textContent.includes('cache chaud')")
        await pg.evaluate("hide(); openReglages('coulisses')"); await pg.wait_for_timeout(600)
        r["diag_case"] = await pg.evaluate("$('couDiagChk').checked === false")
        await pg.evaluate("$('couDiagChk').click()"); r["diag_on"] = await pg.evaluate("CFG.jvDiag === true")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        await pg.evaluate("openConv()"); await pg.wait_for_timeout(500)
        r["diag_conv"] = await pg.evaluate("[...document.querySelectorAll('#cvList .cv-m.a')].map(x => x.textContent).filter(t => t.includes('perçu')).map(t => t.slice(-60))")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        await pg.evaluate("capture('Acheter du pain', 'voix')"); await pg.wait_for_timeout(1500)
        r["diag_note_muette"] = await pg.evaluate("$('jvDiagFlot') ? $('jvDiagFlot').textContent : null")
        await pg.evaluate("try{jvBulleFerme(true)}catch(e){} capture('qu\\'est-ce que j\\'ai demain ?', 'voix')"); await pg.wait_for_timeout(2500)
        r["diag_bulle"] = await pg.evaluate("$('jvBulleDiag') ? $('jvBulleDiag').textContent : null")
        await pg.screenshot(path="/tmp/nt/diag_bulle.png")
        # 4. le rapport
        rap = await pg.evaluate("jvRapportTech(7)")
        i5, i6 = rap.find("\n\n5. LE VEILLEUR"), rap.find("\n\n6. POUR LA SÉANCE")
        r["rapport"] = {"ordre": 0 < i5 < i6, "cache": "mémoire des consignes" in rap and "secrétaire : chaud au 1er appel" in rap, "prechauffe": "préchauffes Haiku : 1" in rap,
                        "avant34": "avant le lot 34" in rap, "plus_de_point_d_interrogation": "· ? (" not in rap}
        open("/tmp/nt/rapport37.txt", "w").write(rap)
        r["conso"] = await pg.evaluate("Object.keys(cvMonth().par || {})")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

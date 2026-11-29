import asyncio, json
from playwright.async_api import async_playwright
# Lot 47 : Nestor chef d'orchestre — il sait qui a répondu, garde l'essentiel des recherches, retrouve le fil après une pause ;
# le tri dit pourquoi il n'a rien répondu ; le rapport donne les temps par version et les dépenses par usage ;
# lot 53 : le tri et les spécialistes en effort « low », la raison des pannes d'outils
U = {"input_tokens": 1000, "output_tokens": 30}
def rep(body):
    msgs = body["messages"]; last = msgs[-1]["content"]
    if body.get("max_tokens") in (8, 16, 160):   # le petit modèle de l'aiguilleur
        if "vide" in last: return {"content": [], "stop_reason": "end_turn", "usage": {"input_tokens": 100, "output_tokens": 0}}
        return {"content": [{"type": "text", "text": "D" if ("fiche" in last or "cherche" in last) else "M"}], "stop_reason": "end_turn", "usage": {"input_tokens": 100, "output_tokens": 1}}
    if "haiku" in body.get("model", "") and body.get("tools") and isinstance(last, str):
        return {"content": [{"type": "tool_use", "id": "tu1", "name": "recherche_web", "input": {"requete": "Optima Eden fiche technique"}}], "stop_reason": "tool_use", "usage": U}
    if "haiku" in body.get("model", "") and body.get("tools"):
        return {"content": [{"type": "text", "text": "L'Optima Eden est une centrale de contrôle d'accès, monsieur."}], "stop_reason": "end_turn", "usage": U}
    return {"content": [{"type": "text", "text": "Je reprends, monsieur."}], "stop_reason": "end_turn", "usage": U}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; calls = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(rep(body)))
            if "copilote-web" in u:
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"ok": True, "reponse": "Optima Eden : centrale de contrôle d'accès IP, 4 portes, alimentation 12 V, mise à jour du serveur Optima par le portail Eden [1].", "sources": [{"site": "eden-innovations.com", "titre": "Optima", "url": "https://eden-innovations.com/optima", "date": "2026"}]}))
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("""localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));""")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(async()=>{ MEM.tok='A'.repeat(43); MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); })()""")
        await pg.evaluate("LS.set('copilote_web_etat', { pret: true, at: Date.now() }); cvNew(true); JV.prev = null")
        r = {}
        async def envoi(t):
            n0 = len(calls); await pg.evaluate("t => cvSend(t, {})", t); await pg.wait_for_timeout(1200)
            return [c for c in calls[n0:] if c.get("max_tokens") not in (8, 16, 160)]
        # 1. une recherche confiée au documentaliste
        L = await envoi("cherche sur internet la fiche technique de l'Optima Eden")
        r["documentaliste"] = [c["model"] for c in L]
        r["fil_garde"] = await pg.evaluate("(() => { const a = JV.msgs.filter(m => m.role === 'assistant').slice(-1)[0]; return [a.ag, !!a.rech && a.rech.includes('eden-innovations.com'), JV.msgs.length]; })()")
        # 2. la suite chez le majordome : il sait qui a répondu et ce que la recherche avait trouvé
        L = await envoi("et donc, je fais quoi pour la migration du serveur ?")
        c = L[0] if L else {}
        der = c.get("messages", [{}])[-1].get("content", "")
        r["majordome"] = c.get("model")
        r["fil_envoye"] = ["<fil>" in der, "préparée par ton documentaliste (recherche sur le web)" in der, "ce que tu avais trouvé" in der, "eden-innovations.com" in der]
        r["consignes_equipe"] = "chef d'orchestre" in json.dumps(c.get("system", ""), ensure_ascii=False) and "ne dis jamais que ce n'est pas toi" in json.dumps(c.get("system", ""), ensure_ascii=False)
        r["messages_propres"] = all(set(m.keys()) <= {"role", "content"} for m in c.get("messages", []))
        r["un_seul_fil"] = sum(1 for m in c.get("messages", []) if isinstance(m.get("content"), str) and "<fil>" in m["content"]) == 1
        # 3. une réponse du majordome n'est pas annoncée comme celle d'un spécialiste
        L = await envoi("merci, et pour le câblage ?")
        der = L[0]["messages"][-1]["content"] if L else ""
        r["majordome_pas_liste"] = der.count("préparée par") == 1
        # 4. après une pause, la nouvelle conversation reçoit le fil d'avant
        await pg.evaluate("cvNew(true)")
        L = await envoi("tu peux me rappeler où on en était ?")
        der = L[0]["messages"][-1]["content"] if L else ""
        r["apres_pause"] = ["Plus tôt (conversation précédente" in der, "Optima Eden" in der, "migration du serveur" in der]
        # 5. le tri qui ne dit rien : la boîte noire dit pourquoi
        n0 = len(calls)
        r["tri_vide"] = await pg.evaluate("jvTriModele('vide')")
        r["tri"] = await pg.evaluate("(() => { const B = LS.get('copilote_bn', []).filter(e => e.k === 'incompris' && e.e === 'tri'); return B.length ? B[B.length - 1].d : null; })()")
        r["tri_place"] = [c["max_tokens"] for c in calls[n0:]][:1]
        # 6. le rapport : les temps par version, les dépenses par usage
        await pg.evaluate("(() => { const L = LS.get('copilote_chrono', []); L.unshift({ id: Date.now() - 864e5, at: Date.now() - 864e5, premier: 3, total: 4, voix: 7, pe: 11, ec: 3, av: 0, ag: 'majordome', ok: true }); LS.set('copilote_chrono', L); })()")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport"] = ["- par version (médianes) :" in rap, "avant v90" in rap, "v%s ·" % await pg.evaluate("TEMPO_BUILD") in rap, "- dépenses du mois par usage :" in rap]
        r["depenses"] = await pg.evaluate("jvRapportDepenses({ par: { majordome: 0.5, brief: 1.2, presque_rien: 0.001 } })")
        # lot 53 : le tri sans réflexion, les spécialistes en effort « low », la raison des pannes d'outils dans le rapport
        tri = [c for c in calls if c.get("max_tokens") in (8, 16, 160) and not c.get("tools")]
        r["tri_effort"] = [tri[-1].get("max_tokens"), (tri[-1].get("output_config") or {}).get("effort")] if tri else None
        spe = [c for c in calls if "haiku" in c.get("model", "") and c.get("tools")]
        r["effort_specialiste"] = (spe[0].get("output_config") or {}).get("effort") if spe else None
        await pg.evaluate("jvBN('erreur', 'outil', 'horaires_bus', { x: 'arrêt introuvable : Gare' })")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["panne_outil_expliquee"] = "« arrêt introuvable : Gare »" in rap
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

import asyncio, json
from playwright.async_api import async_playwright
# Lot 54 : l'entretien en effort « low », le veilleur avec de la place (et la raison s'il ne dit rien), les petits appels,
# la boîte noire (modification / correction / filet de la date), les bus du week-end par un arrêt voisin
STAN = open("/home/claude/copilote/donnees/stan.json", encoding="utf-8").read()
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; calls = []; vide = {"on": False}
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data); calls.append(body)
                if vide["on"]: return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "thinking", "thinking": "…"}], "stop_reason": "max_tokens", "usage": {"input_tokens": 10, "output_tokens": 1600}}))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "Bien, monsieur. Qui est Julie pour vous ?"}], "stop_reason": "end_turn", "usage": {"input_tokens": 10, "output_tokens": 5}}))
            if "stan.json" in u: return await r.fulfill(status=200, content_type="application/json", body=STAN)
            if u.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        # 1. l'entretien
        n0 = len(calls)
        await pg.evaluate("(async () => { JV_FC.on = true; JV_FC.at = Date.now(); JV_FC.from = JV.msgs.length; try { await cvSend('Julie, c\\'est ma sœur', {}); } catch (e) {} JV_FC.on = false; })()"); await pg.wait_for_timeout(1200)
        fc = [c for c in calls[n0:] if c.get("tools") and any(t.get("name") == "fiche_proche" for t in c["tools"])]
        r["entretien_effort"] = (fc[0].get("output_config") or {}).get("effort") if fc else "pas d'appel"
        # 2. le veilleur
        n0 = len(calls); vide["on"] = True
        await pg.evaluate("(async () => { jvVeilleurSignaux = async () => [{ k: 'anniv', p: 3, sc: 3, t: 'anniversaire de Julie samedi, aucune idée de cadeau' }]; try { await jvVeilleurNuit(true); } catch (e) {} })()"); await pg.wait_for_timeout(800); vide["on"] = False
        v = [c for c in calls[n0:]]
        r["veilleur_place"] = [v[0].get("max_tokens"), (v[0].get("output_config") or {}).get("effort")] if v else "pas d'appel"
        r["veilleur_vide_explique"] = await pg.evaluate("(() => { const B = LS.get('copilote_bn', []).filter(e => e.e === 'veilleur' && e.k === 'incompris'); return B.length ? B[B.length - 1].d : null; })()")
        # 3. les petits appels
        n0 = len(calls)
        await pg.evaluate("(async () => { try { await claudeText('Réponds.', 'Bonjour'); } catch (e) {} try { await jvRedige('Rédige.', 'Un mot pour Julie', 'message'); } catch (e) {} })()"); await pg.wait_for_timeout(600)
        r["petits_appels"] = [[c.get("model", "")[:12], c.get("max_tokens"), (c.get("output_config") or {}).get("effort")] for c in calls[n0:]]
        # 4. la boîte noire
        r["modif_ou_correction"] = await pg.evaluate("""(() => { const n = Date.now(); S.items.unshift({ id: 'm1', title: 'Garage jeudi', cat: 'tache', due: today(), done: false, created: n - 2 * 60e3 }, { id: 'm2', title: 'Dentiste', cat: 'tache', due: today(), done: false, created: n - 3 * 864e5 });
          return [jvModifSorte({ id: 'm1' }), jvModifSorte({ id: 'm2' }), jvModifSorte({ recherche: 'dentiste' }), jvModifSorte({})]; })()""")
        await pg.evaluate("jvFriction('modification', '{}'); jvBN('filet', 'date', 'date complétée sur le téléphone')")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport_boite_noire"] = [l for l in rap.split("\n") if l.startswith("- ") and ("modification" in l or "filet" in l)][:1]
        # 5. les bus du dimanche : arrêt voisin
        bus = await pg.evaluate("JV_LOCAL.horaires_bus({ depart: 'Ludres Cinéma', arrivee: 'Place Stanislas', date: '2026-12-06', partir_apres: '12:20' })")
        r["bus_week_end"] = [bool(bus.get("trajets")), bus.get("arrets_voisins", "")[:160]]
        semaine = await pg.evaluate("JV_LOCAL.horaires_bus({ depart: 'Ludres Cinéma', arrivee: 'Place Stanislas', date: '2026-12-07', partir_apres: '12:20' })")
        r["bus_semaine_inchange"] = [bool(semaine.get("trajets")), "arrets_voisins" in semaine]
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

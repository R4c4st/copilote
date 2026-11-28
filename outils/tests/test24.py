import asyncio, json
from playwright.async_api import async_playwright
# Lot 40 : la grande inspection — vérifie quelques corrections clés (proches, épingle, entretien, idées cadeaux, dates, récurrences, notes, bulle)
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(async()=>{ MEM.tok='A'.repeat(43); MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); })()""")
        r = {}
        r["proches_txt"] = await pg.evaluate("[typeof jvProchesTxt('perso'), Array.isArray(jvProches())]")
        r["entretien"] = await pg.evaluate("""[jvFcDemande('Faisons connaissance.'), jvFcDemande('Nestor, faisons connaissance'), jvFcDemande('Rappelle-moi de faire connaissance avec le nouveau voisin samedi'), jvFcDemande('apprends à me connaître')]""")
        r["cadeaux"] = await pg.evaluate("""[(JV_CAD_RX.exec('idée cadeau pour Marie-Claire : un livre') || [])[1] || null, JV_CAD_RX.exec('Cadeau pour Martin, commander avant vendredi'), (JV_CAD_RX.exec('idée cadeau pour Martin, un livre de golf') || [])[2] || null]""")
        r["dans_2_heures"] = await pg.evaluate("parseWhen('rappelle-moi dans 2 heures de sortir le linge').time")
        r["a_15h"] = await pg.evaluate("parseWhen('demain à 15h dentiste').time")
        r["pret"] = await pg.evaluate("[JV_SANS_VOITURE.test('rdv garage : pas de voiture de prêt'), JV_SANS_VOITURE.test('pas de voiture demain, je prends le bus')]")
        # une tâche mensuelle du 31 reste au 31 ; l'occurrence suivante n'hérite pas de l'événement
        r["mensuelle"] = await pg.evaluate("""(() => { const it = { id: 'm1', title: 'Loyer', cat: 'tache', due: '2026-01-31', rec: 'mois', done: false, gId: 'ev1', u: 2, created: Date.now() };
          S.items.unshift(it); markDone(it); const n1 = S.items.find(i => i.id === it.nextId); markDone(n1); const n2 = S.items.find(i => i.id === n1.nextId);
          return [n1.due, n2.due, n1.gId || null]; })()""")
        # un message complète la note au lieu de l'écraser
        r["note"] = await pg.evaluate("""(() => { S.items.unshift({ id: 'n1', title: 'Appeler Paul', cat: 'appel', note: 'code 1234', done: false, u: 2, created: Date.now() });
          applyUpdates([{ id: 'n1', noteAjout: 'sera là à 15h' }]); return S.items.find(i => i.id === 'n1').note; })()""")
        # épingler garde la fiche du proche
        r["epingle"] = await pg.evaluate("""(async () => { MEM.items.set('p1', { id: 'p1', t: 'Julie, ma sœur', d: 'perso', p: false, pe: { nom: 'Julie', lien: 'sœur' }, an: { nom: 'Julie', j: 3, m: 4 } });
          try { await memPin('p1'); } catch (e) { return 'erreur ' + e; } const x = MEM.items.get('p1'); return [x.p, !!x.pe, !!x.an]; })()""")
        # la bulle garde les cartes posées avant elle
        r["bulle_n0"] = await pg.evaluate("(() => { const n = JV.view.length; JV.view.push({ r: 'p', k: 'rappel', t: 'x' }); const B = jvBulle('test', n); const ok = B.n0 === n; try { jvBulleFerme(true); } catch (e) {} return ok; })()")
        r["nom_sans_boucle"] = await pg.evaluate("(() => { const s = CFG.jvNom; CFG.jvNom = 'Nestor 2'; let ok = true; try { if (typeof jvNomApplique === 'function') jvNomApplique(); } catch (e) { ok = false; } CFG.jvNom = s; return ok; })()")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

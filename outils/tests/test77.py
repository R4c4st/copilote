import asyncio, json, re
from playwright.async_api import async_playwright
# Lot agenda (v146) : une tâche faite quitte Google Agenda (DELETE, plus de PATCH grisé), un report déplace le même événement (un seul PATCH), ménage unique de l'existant (gId connus de Nestor seulement), adresse seulement pour cat « rdv ».
# Faux Google Calendar simulé ici (aucune requête réelle) ; données d'exemple seulement, jeton factice.
GC = "https://www.googleapis.com/calendar/v3"
REQ = []; DOWN = [False]; SEQ = [0]
INIT = """
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, ciel: false, jour: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('tempo_g', JSON.stringify({ rt: 'rt-factice', at: 'at-factice', exp: Date.now() + 1e9, scope: 'calendar' }));
const d = new Date(), j = x => { const e = new Date(d.getTime() + x * 864e5); return e.getFullYear() + '-' + String(e.getMonth() + 1).padStart(2, '0') + '-' + String(e.getDate()).padStart(2, '0'); };
const it = (id, o) => Object.assign({ id, created: 1, done: false, title: id, cat: 'tache', due: j(0), time: '10:00', u: 2, ch: '', note: '' }, o);
localStorage.setItem('zap_state', JSON.stringify({ items: [
  it('pf', { done: true, doneAt: 5, gId: 'G-pro-fait' }), it('pn', { gId: 'G-pro-nonfait', cat: 'message', place: 'Quelque part' })], doneDays: [] }));
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('a1', { gId: 'G-a1' }), it('c1', { gId: 'G-c1' }), it('u1', { gId: 'G-u1' }), it('m1', { gId: 'G-m1' }),
  it('f1', { done: true, doneAt: 5, gId: 'G-f1' }), it('f2', { done: true, doneAt: 5, gId: 'G-f2' }),
  it('n1', { gId: 'G-n1', cat: 'message', place: 'Chez Marc' }), it('r1', { gId: 'G-r1', cat: 'rdv', place: 'Cabinet' }),
  it('late', { gId: 'G-late', due: j(-5) }), it('sg', { done: true, doneAt: 5 }),
  it('rdvLoc', { cat: 'rdv', place: '12 rue des Lilas, Villeneuve' }), it('tacheLoc', { cat: 'tache', place: '12 rue des Lilas, Villeneuve' })], doneDays: [] }));
}
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            q = r.request; u = q.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if u.startswith(GC):
                body = json.loads(q.post_data) if q.post_data else None
                path = u[len(GC):]
                if q.method in ("POST", "PATCH", "DELETE"):
                    REQ.append({"m": q.method, "p": path, "b": body})
                    if DOWN[0]: return await r.abort("connectionrefused")
                    if q.method == "POST": SEQ[0] += 1; return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"id": "G-new%d" % SEQ[0]}))
                    if q.method == "DELETE": return await r.fulfill(status=204, body="")
                    return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"id": path.split("/")[-1]}))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"items": []}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await ctx.route("**/*", route); await pg.add_init_script(INIT)
        ev = pg.evaluate; r = {}
        def calls(m=None, since=0): return [(x["m"], x["p"].split("/")[-1]) for x in REQ[since:] if m is None or x["m"] == m]
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        r["build"] = [await ev("window.NESTOR_BUILD"), await ev("TEMPO_BUILD")]
        # (d) ménage unique, à l'ouverture (5 s après le chargement)
        await pg.wait_for_timeout(7000)
        r["menage_requetes"] = sorted(calls())
        r["menage_drapeau"] = await ev("LS.get('copilote_g_menage_fait', false)")
        r["menage_etat"] = await ev("[...spaceState('perso').items, ...spaceState('pro').items].map(i => i.id + ':' + (i.gId || '-')).join(' ')")
        dels = sorted(x["p"].split("/")[-1] for x in REQ if x["m"] == "DELETE"); locs = sorted(x["p"].split("/")[-1] for x in REQ if x["m"] == "PATCH" and x["b"] == {"location": ""})
        r["menage_delete_faits_seulement"] = dels == ["G-f1", "G-f2", "G-pro-fait"]
        r["menage_location_hors_rdv"] = locs == ["G-a1", "G-c1", "G-late", "G-m1", "G-n1", "G-pro-nonfait", "G-u1"]   # le rdv G-r1 garde son adresse
        r["menage_rien_d_autre"] = all(x["p"].split("/")[-1] in dels + locs + ["G-r1"] for x in REQ)   # (G-r1 : seulement le correctif « sans rappel » du 26/11)
        n0 = len(REQ)
        await pg.reload(); await pg.wait_for_timeout(8000)
        r["menage_deuxieme_ouverture"] = len(REQ) - n0
        # échec réseau : pas de drapeau, puis on réessaie
        await ev("LS.set('copilote_g_menage_fait', false)")
        await ev("(() => { const it = S.items.find(i => i.id === 'sg'); it.gId = 'G-sg'; save(); })()")
        DOWN[0] = True; n0 = len(REQ); r["echec_retour"] = await ev("gMenage(false)"); DOWN[0] = False
        r["echec_drapeau"] = [await ev("LS.get('copilote_g_menage_fait', false)"), len(REQ) - n0, await ev("S.items.find(i => i.id === 'sg').gId")]
        n0 = len(REQ); r["reessai"] = [await ev("gMenage(false)"), await ev("LS.get('copilote_g_menage_fait', false)"), calls(None, n0)]
        # bouton Réglages › Connexions
        await ev("(() => { const it = S.items.find(i => i.id === 'a1'); it.done = true; it.doneAt = 9; it.gId = 'G-a1'; save(); })()")
        await ev("openReglages('connexions')"); await pg.wait_for_timeout(600)
        n0 = len(REQ); await ev("$('gMen').click()"); await pg.wait_for_timeout(1500)
        r["bouton"] = [calls(None, n0), await ev("$('gState').textContent.slice(0, 40)")]
        # (a) valider : DELETE, jamais de PATCH grisé, gId nul
        n0 = len(REQ); await ev("markDone(S.items.find(i => i.id === 'c1'))"); await pg.wait_for_timeout(800)
        r["valider"] = [calls(None, n0), await ev("S.items.find(i => i.id === 'c1').gId"), await ev("S.items.find(i => i.id === 'c1').done")]
        r["valider_pas_gris"] = not any(x["b"] and x["b"].get("colorId") for x in REQ)
        # (b) annuler : POST (recréé)
        n0 = len(REQ); await ev("unDone(S.items.find(i => i.id === 'c1'))"); await pg.wait_for_timeout(800)
        r["annuler"] = [calls(None, n0), await ev("S.items.find(i => i.id === 'c1').gId"), [x["b"].get("summary") for x in REQ[n0:]]]
        # (c) report : un seul PATCH sur le même gId, aucun POST ; deux reports d'affilée aussi
        n0 = len(REQ); await ev("(() => { const it = S.items.find(i => i.id === 'm1'); it.due = jvAjoute(today(), 2); calSync(it); it.time = '15:00'; calSync(it); })()"); await pg.wait_for_timeout(1000)
        r["report_deux_PATCH_zero_POST"] = [calls(None, n0), await ev("S.items.find(i => i.id === 'm1').gId")]
        n0 = len(REQ); r["modifier_tache"] = await ev("toolModifierTache({ action: 'deplacer', id: 'u1', nouvelle_date: jvAjoute(today(), 3) }).then(x => !!x.fait)"); await pg.wait_for_timeout(800)
        r["modifier_tache_req"] = [calls(None, n0), await ev("S.items.find(i => i.id === 'u1').gId")]
        # 404 sur PATCH : recréé une fois
        n0 = len(REQ); await ev("(() => { const it = S.items.find(i => i.id === 'u1'); it.gId = 'G-inexistant'; it.due = jvAjoute(today(), 4); calSync(it); })()"); await pg.wait_for_timeout(800)
        r["patch_gId_inconnu"] = calls(None, n0)[:1]
        # (e) adresse seulement pour un rdv
        n0 = len(REQ); await ev("S.items.filter(i => i.id === 'rdvLoc' || i.id === 'tacheLoc').forEach(i => calSync(i))"); await pg.wait_for_timeout(1000)
        loc = {}
        for x in REQ[n0:]:
            if x["m"] == "POST": loc[x["b"]["summary"].replace("✓ ", "")] = x["b"].get("location")
        r["location"] = loc
        # (f) validation par Claude (applyUpdates), par lot, et par tâche d'un autre espace
        await ev("(() => { S.items.unshift({ id: 'cl1', created: 1, done: false, title: 'cl1', cat: 'rdv', due: today(), time: '12:00', u: 2, gId: 'G-cl1' }, { id: 'cl2', created: 1, done: false, title: 'cl2', cat: 'tache', due: today(), time: '13:00', u: 2, gId: 'G-cl2' }); save(); })()")
        n0 = len(REQ); await ev("applyUpdates([{ id: 'cl1', done: true }, { id: 'cl2', done: true }])"); await pg.wait_for_timeout(1000)
        r["claude_valide"] = [sorted(calls(None, n0)), await ev("S.items.filter(i => i.id.startsWith('cl')).map(i => !!i.gId)")]
        n0 = len(REQ); await ev("(() => { const t = S.items.find(i => i.id === 'n1'); t.done = true; t.doneAt = 1; calSync(t); })()"); await pg.wait_for_timeout(600)
        r["calSync_fait"] = calls(None, n0)
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 96 : carnet du jour, fils d'événement, notes envoyées, grand modèle sur les fils. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
T = "2026-12-04"   # un vendredi
SA = "2026-12-05"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
window.__tn = []; window.__pres = { etat: {}, journal: [], vus: [], bt: '', wifi: '', permBt: true, permMouv: false };
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const REP = window.__rep = { searchContacts: { contacts: [{ name: 'Julie Exemple', phones: ['06 00 00 00 01'] }] }, info: { native: 44 }, presConf: { ok: true }, locState: { fine: true, bg: true }, geoSet: { ok: true, n: 0 } };
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); return m === 'presEtat' || m === 'presPose' ? JSON.parse(JSON.stringify(window.__pres)) : (REP[m] || { ok: true }); }) }) : gen() }) };
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, ciel: true, pasAuto: true }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"pro"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('tempo_autosp', JSON.stringify({ day: '%(T)s' }));
const T = '%(T)s', it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'remarque', u: 2, due, time }, x || {});
localStorage.setItem('zap_state', JSON.stringify({ items: [
  it('w1', 'Rendez-vous Client Martin', T, '16:00', { cat: 'rdv' }), it('w2', 'Devis Hôtel du Parc', T, null), it('w3', 'Rappeler Thomas', T, null, { cat: 'appel' }),
  it('w4', 'Commander le câble', T, null), it('w5', 'Urgence Serris', T, null, { u: 3 }), it('w6', 'Point chantier', T, '20:00', { fixe: true }) ], doneDays: [] }));
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('p1', 'Dîner chez Julie Exemple', T, '18:00', { cat: 'rdv' }), it('p2', 'Appeler Marc Martin', T, null, { cat: 'appel' }),
  it('p3', 'Arroser les plantes', T, null, { cat: 'tache' }), it('k1', 'Lait', null, null, { cat: 'courses' }) ], doneDays: [] }));
}
""" % {"T": T}

VU = []; REPONSE = []
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=at(T, "09:00"))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in r.request.url:
                d = json.loads(r.request.post_data or "{}")
                if d.get("max_tokens") == 160: return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "S"}], "stop_reason": "end_turn", "usage": {"input_tokens": 5, "output_tokens": 1}}))
                VU.append(d)
                c = REPONSE.pop(0) if REPONSE and any(t.get("name") == "noter" for t in d.get("tools", [])) else [{"type": "text", "text": "C'est noté."}]
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": c, "stop_reason": "tool_use" if c and all(x["type"] == "tool_use" for x in c) else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-test'; CFG.cvFlux = false; MEM.key = null")
        await ev("(async () => { MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']); MEM.tok = ''; })()")
        r["version"] = await ev("$('jvVer').textContent")
        async def dis(t, c):
            REPONSE.extend(c); n = await ev("JV.view.length"); await ev("t => cvSend(t, {})", t); await pg.wait_for_timeout(600)
            return await ev("n => JV.view.slice(n).map(v => v.r + ':' + (v.t||''))", n)
        txt = lambda x: [[{"type": "text", "text": x}]]
        await dis("Thomas vient à la fête samedi, c'est lui qui prend le VTC", txt("Bien, monsieur."))
        for k in range(7): await dis("question numéro %d sur la météo" % k, txt("Il fera beau."))
        d = VU[-1]
        r["carnet_cache"] = [isinstance(d["system"], list) and len(d["system"]), "VTC" in json.dumps(d["system"], ensure_ascii=False), d["system"][-1].get("cache_control") if isinstance(d["system"], list) else None]
        r["vtc_hors_fenetre"] = "prend le VTC" in json.dumps(d["messages"][:-1], ensure_ascii=False)
        await ev("cvNew(true)")
        noter = [[{"type": "tool_use", "id": "n1", "name": "noter", "input": {"items": [
            {"title": "Faire les courses pour la fête", "cat": "tache", "sp": "perso", "due": "2026-12-05", "time": "10:00", "fil": "Anniversaire de Thomas"},
            {"title": "Préparer la salle", "cat": "tache", "sp": "perso", "due": "2026-12-05", "time": "14:00", "fil": "Anniversaire de Thomas"}]}},
            {"type": "tool_use", "id": "f1", "name": "fil", "input": {"action": "completer", "fil": "Anniversaire de Thomas", "date": "2026-12-05", "qui": ["Thomas", "Julie Exemple"], "faits": ["Le VTC de 5 h 30 est pour Thomas"]}},
            {"type": "text", "text": "Noté, monsieur."}]]
        r["fil_cree"] = await dis("demain les courses à 10h et la salle à 14h pour l'anniversaire de Thomas", noter)
        r["fils"] = await ev("jvFils().map(f => [f.titre, f.qui, f.faits, jvFilItems(f).map(i => i.title)])")
        await ev("(() => { S.items.unshift(Object.assign({ id: 'vtc1', created: 1, done: false, title: 'VTC 5h30', cat: 'tache', u: 2, due: '2026-12-06', time: '05:30', note: 'depuis la salle' })); save(); })()")
        lier = [[{"type": "tool_use", "id": "f2", "name": "fil", "input": {"fil": "Anniversaire de Thomas", "ids": ["vtc1"]}}, {"type": "text", "text": "Rattaché."}]]
        await dis("le VTC de dimanche fait partie de la fête", lier)
        r["vtc_lie"] = await ev("S.items.find(i => i.id === 'vtc1').fil ? jvFilNom(S.items.find(i => i.id === 'vtc1').fil) : null")
        await dis("décale la salle à 15h", txt("Déplacé."))
        r["route_decale"] = await ev("[JV_ROUTE_DER && JV_ROUTE_DER.ag, JV_ROUTE && JV_ROUTE.pq, jvFilConcerne('décale la salle à 15h') && 1, jvFilConcerne('quel temps fait-il à Serris')]")
        u = VU[-1]["messages"][-1]["content"]
        r["contexte_fils"] = [("Fil « Anniversaire de Thomas »" in u), ("Le VTC de 5 h 30 est pour Thomas" in u), ("depuis la salle" in u), ("VTC 5h30" in u)]
        r["aiguillage"] = await ev("(async () => { CFG.jvAiguille = true; const a = await jvAiguillage('la salle, je la prépare plus tard', {}); const b = await jvAiguillage('quel temps fait-il à Serris', {}); return [a && a.ag, a && a.pq, b && b.ag] })()")
        r["sys_regles"] = [await ev("jvSys().includes(\"Les fils d'événement\")"), VU[-1]["model"], "Les fils d'événement" in json.dumps(VU[-1]["system"], ensure_ascii=False)]
        r["fiche"] = await ev("(() => { openEdit(S.items.find(i => i.id === 'vtc1')); const t = $('eFil').textContent; hide(); return t })()")
        r["rapport"] = await ev("(async () => (await jvRapportTech()).split('LOT 96')[1])()")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 90 : la pique le vise lui ; un rendez-vous n'existe qu'une fois. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
T = "2026-12-04"   # un vendredi
SA = "2026-12-05"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
window.__tn = []; window.__pres = { etat: {}, journal: [], vus: [], bt: '', wifi: '', permBt: true, permMouv: false };
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const REP = window.__rep = { info: { native: 44 }, presConf: { ok: true }, locState: { fine: true, bg: true }, geoSet: { ok: true, n: 0 } };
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

MODE = {'panne': False}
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
                if "UNE seule réplique qui vient après" in json.dumps(d.get("system"), ensure_ascii=False):
                    if MODE["panne"]: return await r.fulfill(status=500, body="{}")
                    txt = "Réplique d'essai, monsieur."
                    return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "usage": {"input_tokens": 500, "output_tokens": 40}}))
                last = json.dumps(d.get("messages", [])[-1:], ensure_ascii=False)
                c = [{"type": "tool_use", "id": "t1", "name": "noter", "input": {"items": [{"title": "Ranger la cave", "cat": "tache", "sp": "pro"}]}}] if "ranger la cave" in last else [{"type": "text", "text": "C'est fait, monsieur."}]
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": c, "stop_reason": "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.jvCurseurs = { humour: 100, impertinence: 100, concision: 75, initiative: 75 }; CFG.key = 'sk-test'; CFG.cvFlux = false")
        r["version"] = await ev("$('jvVer').textContent")
        S = "2026-12-05"
        await ev("S.items.unshift({ id: 'd1', created: 1, done: false, title: 'Aller dîner à La Winery', cat: 'rdv', u: 2, due: '2026-12-05' }); save()")
        r["doublon"] = await ev("(() => { jvNoterApply({ items: [{ title: 'Resto réservé avec Thomas', cat: 'rdv', sp: 'pro', due: '2026-12-05', time: '21:45' }] }, 'resto réservé', 'voix', false); const L = S.items.filter(i => /resto|dîner/i.test(i.title)); return [L.length, L[0].time, L[0].note] })()")
        r["pasfait"] = await ev("(() => { jvNoterApply({ updates: [{ id: 'd1', done: true }] }, 'la réservation du resto est faite', 'voix', false); return S.items.find(i => i.id === 'd1').done })()")
        r["lecteur"] = await ev("(() => { const n = spaceState(SPACE).items.length; lecCreeFaire({ der: {}, id: 'x', nom: 'Thomas' }, { titre: 'Dîner avec Thomas', date: '2026-12-05', heure: '21:45', lieu: '' }, SPACE); return spaceState(SPACE).items.length - n })()")
        r["distincts"] = await ev("[jvMemeRdv({ title: 'Dîner à la maison', due: 'a' }, { title: 'Resto avec Thomas', due: 'a' }), jvMemeRdv({ title: 'Donner à Thomas l’heure', due: 'a', time: '21:45' }, { title: 'Dîner avec Thomas', due: 'a', time: '21:45' }), jvMemeRdv({ title: 'Déjeuner Julie', due: 'a' }, { title: 'Dîner Julie', due: 'a' })]")
        await ev("S.items.find(i => i.id === 'd1').done = true; save()")
        r["introuvable"] = await ev("JV_LOCAL.modifier_tache({ action: 'supprimer', recherche: 'dîner Winery', date_actuelle: '2026-12-05' })")
        r["route"] = await ev("(async () => { const o = []; for (const q of ['non, le dîner n’est pas à la maison', 'ce sont deux entrées pour la même chose']) { JV_ROUTE_DER = null; const R = await jvAiguillage(q); o.push(R.ag) } return o })()")
        r["banque"] = await ev("[Object.values(JV_BANQUE).flat().length, !!jvPique('reponse', null, true)]")
        n = await ev("JV.view.length"); await ev("cvSend('merci', {})"); await pg.wait_for_timeout(500)
        r["vanne"] = await ev("n => JV.view.slice(n).map(v => v.t)", n)
        r["sys"] = await ev('jvSysUnique().includes("existe qu")')
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

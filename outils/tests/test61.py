import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 89 : une pique à chaque échange à 100 %, mode test, fusion qui garde la date. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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
        await ev("CFG.jvCurseurs = { humour: 100, impertinence: 100, concision: 75, initiative: 75 }; CFG.key = 'sk-test'; CFG.cvFlux = false; CFG.jvAiguille = false; CFG.jvRapportExtraits = true")
        r["version"] = await ev("$('jvVer').textContent")
        async def dis(t):
            n = await ev("JV.view.length")
            await ev("t => cvSend(t, {})", t); await pg.wait_for_timeout(600)
            return await ev("n => JV.view.slice(n).map(v => [v.r, (v.t || '').slice(0, 60), v.vanne || 0])", n)
        r["reponse"] = await dis("oui vas-y fusionne")
        r["note"] = await dis("ranger la cave")
        r["famille_test"] = await dis("appeler mon père")
        r["grave"] = await dis("c'est pour l'enterrement")
        await ev("CFG.jvTestFin = ''")
        r["famille_garde"] = await dis("appeler mon père")
        MODE["panne"] = True
        r["reserve"] = await dis("merci")
        MODE["panne"] = False
        await ev("CFG.jvCurseurs.humour = 75; CFG.jvCurseurs.impertinence = 75")
        r["a75"] = await dis("merci bien")
        r["fusion"] = await ev("(async () => { S.items.unshift({ id: 'f1', created: 1, done: false, title: 'Courses Intermarché', cat: 'tache', u: 2, place: 'x', note: 'y' }, { id: 'f2', created: 2, done: false, title: 'Courses Intermarché', cat: 'tache', u: 2, due: today(), time: '17:30' }, { id: 'f3', created: 3, done: false, title: 'Départ à 17h25 pour Intermarché', cat: 'tache', u: 2, due: today(), time: '17:20' }); save(); const L0 = S.items.filter(i => /^f\\d/.test(i.id)).map(i => i.id); await jvFusionne(SPACE, ['f1', 'f2', 'f3']); return [spaceState(SPACE).items.filter(i => /^f\\d/.test(i.id)).map(i => [i.id, i.due, i.time, i.done]), L0] })()")
        r["rond"] = await ev("(async () => { CFG.jvCurseurs.humour = 100; await jvCerveau('ranger la cave', 'voix'); return [($('jvBulleTxt') || {}).textContent || '(pas de bulle : v148, pas de pique sans munition)', document.body.classList.contains('jv-bulle')] })()")
        r["rapport"] = await ev("(async () => { const t = await jvRapportTech(7); return t.slice(t.indexOf('LOT 89')) })()")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

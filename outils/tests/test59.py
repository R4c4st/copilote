import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 85 : une pique à chaque interaction. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
T = "2026-12-04"   # un vendredi
SA = "2026-12-05"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
window.__tn = []; window.__pres = { etat: {}, journal: [], vus: [], bt: '', wifi: '', permBt: true, permMouv: false };
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const REP = { info: { native: 44 }, presConf: { ok: true }, geoSet: { ok: true, n: 0 } };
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

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=at(T, "09:00"))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.jvCurseurs = { humour: 100, impertinence: 100, concision: 75, initiative: 75 }; CFG.key = ''; document.querySelector('#jvVer') && 0")
        r["version"] = await ev("$('jvVer').textContent")
        notes = []
        for t in ["acheter des vis", "rappeler Thomas demain", "ranger le garage", "rendez-vous Client Martin jeudi 10h", "rendez-vous chez le médecin lundi 9h", "ranger le garage, je suis crevé"]:
            await ev("t => capture(t, 'voix')", t); await pg.wait_for_timeout(500)
            notes.append(await ev("$('toast').textContent"))
        r["notes"] = notes
        r["dit"] = await ev("(() => { let d; const s = speak, f = speakThenFollow; CFG.vSay = '1'; speakThenFollow = t => d = t; captureFin('ranger la cave', 'voix', null, null, localParse('ranger la cave'), { n: 0, done: [], undo: [] }, false); speakThenFollow = f; CFG.vSay = '0'; return d; })()")
        r["notifs"] = await ev("jvPiqueNotifs([{ tag: 'zz1', at: '2026-12-05T10:00:00Z', title: 'Ranger le garage', body: 'c’est l’heure' }, { tag: 'zz2', at: '2026-12-05T10:00:00Z', title: 'Dentiste', body: 'x' }, { tag: 'w5', at: '2026-12-05T10:00:00Z', title: 'Urgence Serris', body: 'x' }, { tag: 'colis-1-a', at: '2026-12-05', title: 'Colis', body: 'code 12' }]).map(n => n.body)")
        r["variete"] = await ev("new Set(Array.from({ length: 20 }, () => jvPique('note', { title: 'x' }))).size")
        r["sys"] = await ev("(() => { const t = jvSys(); return [/Apatow|Floodcast|Registre de la pique/.test(t), t.includes('sans dieu'), t.includes('Ne parle jamais de ton humour'), t.includes('${')] })()")
        r["routes"] = await ev("(async () => { CFG.key = ''; const o = []; for (const q of ['qu’est-ce que j’ai demain ?', 'il fait quel temps demain ?', 'rappelle-moi d’acheter des vis']) { JV_ROUTE_DER = null; const R = await jvAiguillage(q); o.push([R.ag, R.pq]); } return o; })()")
        await ev("jvPique.der = { r: JV_BANQUE.note[0], at: Date.now() }; capture('scolaire', 'voix')"); await pg.wait_for_timeout(400)
        r["banni"] = await ev("[(CFG.jvBannies || []).length, Array.from({ length: 60 }, () => jvPique('note', { title: 'x' })).some(l => l.startsWith(JV_BANQUE.note[0].slice(0, -1))), Object.values(JV_BANQUE).flat().length]")
        await ev("capture('Nestor, stop', 'voix')"); await pg.wait_for_timeout(400)
        r["stop"] = await ev("[jvSuite('note'), jvPiqueNotifs([{ tag: 'zz1', at: 'a', title: 'Ranger', body: 'b' }])[0].body]")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

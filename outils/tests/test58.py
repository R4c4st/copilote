import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 84 : l'humour à son goût. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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
        r["depart"] = await ev("[jvCurseurs(), CFG.jvCurs84]")
        for h in (0, 20, 50, 75, 100):
            r["sys%d" % h] = await ev("h => { CFG.jvCurseurs = { humour: h, impertinence: h, concision: h, initiative: h }; const t = jvSys(); return [t.includes('étalon'), t.includes('monte d'.concat(String.fromCharCode(39), 'un')), t.includes('hauteur à atteindre'), /La plupart de tes réponses|jamais plus/.test(t), t.includes('${'), JV_VEIL_SYS().includes('${')] }", h)
        await ev("CFG.jvCurseurs = { humour: 100, impertinence: 100, concision: 60, initiative: 60 }")
        r["piques"] = await ev("[jvSuite('fait', {title:'Devis'}), jvSuite('report', {title:'Devis', ppN:4}), jvSuite('reveil', {title:'x'}), jvSuite('fait', {title:'Rendez-vous médecin'}), jvSuite('report', {title:'Appeler ma fille'})]")
        await ev("markDone; document.querySelector('#list .it') && 0")
        await ev("capture('ça c’était bon', 'voix')"); await pg.wait_for_timeout(400)
        r["bon"] = await ev("jvHumour().map(h => h.v)")
        await ev("jvSuite('fait', {title:'Devis'}); capture('scolaire', 'voix')"); await pg.wait_for_timeout(400)
        r["scolaire"] = await ev("jvHumour().map(h => h.v)")
        await ev("capture('Nestor, stop', 'voix')"); await pg.wait_for_timeout(500)
        r["stop"] = await ev("[jvCalme(), jvSuite('fait', {title:'Devis'}), jvSys().includes('Il a demandé stop'), jvCurseurs().humour, $('toast').textContent]")
        await ev("cvSend('tu peux reblaguer')"); r["reprise"] = await ev("[jvCalme(), JV.view.at(-1).t]")
        r["autres"] = await ev("['stop', 'arrête le minuteur', 'c’est bon', 'appeler Marc Martin'].map(t => jvHumourCommande(t))")
        r["essai"] = await ev("paintCurseurs(), $('cvEssai').click(), [$('cvEssaiTxt').textContent, [...document.querySelectorAll('[data-cursd]')].map(e => e.textContent.slice(0, 30))]")
        await ev("show('settings')") if False else None
        r["rapport"] = (await ev("jvRapportTech()")).split("LOT 84")[1][:200]
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

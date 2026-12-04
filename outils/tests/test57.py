import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 83 : le jour off. Base du lot 82 : l'onglet « jour » (horloge figée, heure de Paris, 384 × 800) : ouvert par défaut, ciel / phrase / pas à pas
# mélangés, bascule annoncée, points de couleur, ajout rangé selon le moment, pro endormi après 19 h et le week-end
# (sauf urgent et heure fixe), présence qui réordonne sans changer d'onglet, étoile de l'autre espace cochée chez elle,
# case de retour. À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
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
        async def a(d, hm):
            await pg.clock.set_fixed_time(at(d, hm)); await ev("render()"); await pg.wait_for_timeout(500)
        await a(T, "10:00"); await pg.wait_for_timeout(1500)
        r["avant"] = await ev("[document.body.dataset.space, reposA(T0, '10:00')]".replace("T0", "today()"))
        r["lecture"] = await ev("""['je suis off aujourd\u2019hui', 'Nestor, je suis en repos', 'je prends ma journée', 'je suis en congé du 22 au 31', 'cet après-midi je suis off', 'vendredi je suis en repos', 'je suis en congé jusqu’au 9', 'Thomas est en repos', 'est-ce que je suis off ?', 'si je suis off je tonds', 'je prends la journée pour finir le devis', 'je ne suis pas off', 'aujourd’hui je suis off et je dois laver la voiture'].map(t => { const x = reposLit(t); return x ? (x.annule ? 'annule' : [x.du.slice(5), x.au.slice(5), x.de, x.a, x.seule].join('|')) : null; })""")
        n = await ev("S.items.length + spaceState(jourAutre()).items.length")
        await ev("capture('je suis off aujourd’hui', 'voix')"); await pg.wait_for_timeout(800)
        r["pose"] = [await ev("[document.body.dataset.space, jourNuitPro(), [...document.querySelectorAll('#list .it.jdort')].map(e => e.dataset.id).sort(), document.querySelectorAll('#cielJour .cAstre.repos').length, $('toast').textContent.slice(0, 40)]"), await ev("S.items.length + spaceState(jourAutre()).items.length") - n]
        await pg.screenshot(path="/tmp/nt/57_off.png")
        await a(T, "16:30"); r["rdv_pro"] = await ev("document.body.dataset.space")
        r["brief"] = await ev("jvBriefNotif(today(), 'matin').body")
        r["calme"] = await ev("spaceState('pro').items.map(i => [i.id, reposCalme(i, today(), i.time)])")
        await a(T, "10:00"); await ev("capture('finalement je bosse', 'voix')"); await pg.wait_for_timeout(800)
        r["reprend"] = await ev("[document.body.dataset.space, reposA(today(), '10:00'), document.querySelectorAll('#cielJour .cAstre.repos').length]")
        await ev("capture('cet après-midi je suis off', 'voix')"); await pg.wait_for_timeout(600)
        r["moitie"] = await ev("[reposA(today(), '10:00'), reposA(today(), '15:00'), document.body.dataset.space]")
        await ev("CFG.repos = [{ du: '2026-12-10', au: '2026-12-10', de: '', a: '' }]; saveCfg(); spaceState('pro')")
        await a("2026-12-10", "19:00"); r["reprise"] = await ev("$('point').textContent")
        r["rapport"] = await ev("jvRapportTech().then(t => t.slice(t.indexOf('LOT 83')))")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

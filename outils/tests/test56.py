import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 82 : l'onglet « jour » (horloge figée, heure de Paris, 384 × 800) : ouvert par défaut, ciel / phrase / pas à pas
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
        await a(T, "09:00"); await pg.wait_for_timeout(1500)
        r["defaut"] = await ev("[jourVue(), document.body.dataset.space, [...$('spc').children].map(b => b.textContent + (b.classList.contains('on') ? '*' : ''))]")
        r["melange"] = await ev("[pasListe().map(i => i.id), [...document.querySelectorAll('#cielJour .fP[data-id]')].map(g => g.dataset.id + ':' + g.getAttribute('class').match(/jsp-\\w+/)), $('point').textContent]")
        r["points"] = await ev("[document.querySelectorAll('#list .it .jpt.jsp-pro').length, document.querySelectorAll('#list .it .jpt.jsp-perso').length, /undefined/.test($('list').textContent)]")
        r["stockage"] = await ev("[JSON.parse(localStorage.getItem('zap_state')).items.length, JSON.parse(localStorage.getItem('zap_state_perso')).items.length, S.items.length]")
        await pg.screenshot(path="/tmp/nt/56_matin.png")
        await a(T, "16:30"); r["en_cours"] = await ev("$('point').textContent")
        await ev("S.items.find(i => i.id === 'w6').done = true; save(); render()"); await pg.wait_for_timeout(400); r["bascule"] = await ev("$('point').textContent")
        await ev("jourBascule('pro'); S.items.find(i => i.id === 'w6').done = false; save(); render()")
        await a(T, "19:30")
        r["soir"] = await ev("[document.body.dataset.space, pasListe().map(i => i.id), [...document.querySelectorAll('#list .it.jdort')].map(e => e.dataset.id).sort(), $('point').textContent]")
        await pg.screenshot(path="/tmp/nt/56_soir.png")
        await a(SA, "10:00"); r["weekend"] = await ev("[jourNuitPro(), jourMoment(), [...document.querySelectorAll('#list .it.jdort')].map(e => e.dataset.id).sort()]")
        # présence : l'ordre change, pas l'onglet
        await a(T, "17:30")
        av = await ev("pasListe().map(i => i.id)")
        await ev("__pres.etat = { k: 'maison', t: Date.now(), src: 'wifi' }; presLis()"); await pg.wait_for_timeout(600)
        r["presence"] = [av, await ev("pasListe().map(i => i.id)"), await ev("[jourVue(), document.body.dataset.space]")]
        await ev("__pres.etat = {}; presLis()")
        # étoile / ligne de l'autre espace cochée chez elle
        await a(T, "09:10"); await ev("jourBascule('pro'); render(); tiroirOuvre()"); await pg.wait_for_timeout(600)
        await ev("(() => { const d = document.querySelector('#list .it[data-id=p3] [data-a=done]'); d.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true })); d.click(); })()"); await pg.wait_for_timeout(1200)
        r["coche"] = await ev("(() => { const g = k => JSON.parse(localStorage.getItem(k)).items; return [jourVue(), SPACE, g('zap_state_perso').find(i => i.id === 'p3').done, g('zap_state').length, g('zap_state_perso').length]; })()")
        await ev("tiroirFerme(); jourBascule('pro'); render()")
        await ev("(() => { filPop(pasListe().find(i => i.id === 'p2')); })()"); await pg.wait_for_timeout(300)
        r["fiche_flash"] = await ev("[SPACE, $('cielPop').textContent.slice(0, 40)]")
        await ev("document.querySelector('#cielPop [data-f=fait]').click()"); await pg.wait_for_timeout(900)
        r["fait"] = await ev("[JSON.parse(localStorage.getItem('zap_state_perso')).items.find(i => i.id === 'p2').done, JSON.parse(localStorage.getItem('zap_state')).items.some(i => i.id === 'p2')]")
        # ajout : le rangement part du moment
        await ev("hide()"); await a(T, "09:20"); r["avant"] = await ev("[SPACE, jourMoment(), listening, typing, [...document.querySelectorAll('.sheet.show')].map(e => e.id)]"); await ev("capture('noter vérifier la baie')"); await pg.wait_for_timeout(900)
        m = await ev("JSON.parse(localStorage.getItem('zap_state')).items.length")
        await a(T, "20:30"); await ev("capture('noter ranger le garage')"); await pg.wait_for_timeout(900)
        r["ajout"] = [m, await ev("[JSON.parse(localStorage.getItem('zap_state_perso')).items.length, jourVue()]")]
        # les onglets pro / perso inchangés, puis la case de retour
        await ev("$('spc').querySelector('[data-sp=perso]').click()"); await pg.wait_for_timeout(500)
        r["perso"] = await ev("[jourVue(), SPACE, document.querySelectorAll('.jpt').length, [...document.querySelectorAll('#list .it[data-id]')].some(e => e.dataset.id[0] === 'w')]")
        await ev("$('spc').querySelector('[data-sp=jour]').click()"); await pg.wait_for_timeout(500)
        await ev("$('jourChk').checked = false; $('jourChk').onchange()"); await pg.reload(); await pg.wait_for_timeout(2000)
        r["case"] = await ev("[jourVue(), document.body.dataset.space === SPACE]")
        r["rapport"] = await ev("jvRapportTech().then(t => t.slice(t.indexOf('LOT 82')).split('\\n').slice(0, 3))")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

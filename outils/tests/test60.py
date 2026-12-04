import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 88 : filtre sensible, c'est fait, lieux, dernières réponses. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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
        await ev("CFG.jvCurseurs = { humour: 100, impertinence: 100, concision: 75, initiative: 75 }; CFG.key = ''; CFG.jvRapportExtraits = true")
        r["version"] = await ev("$('jvVer').textContent")
        r["sensible"] = await ev("['récupérer les colis','confirmer la nacelle','amortir le choc','opération baie','chez le médecin','appeler mon père','payer la facture','scanner le devis'].map(t => jvSensible(t))")
        r["jab"] = await ev("['récupérer le matériel','confirmer la nacelle'].map(t => !!jvPiqueNote([{ title: t, cat: 'remarque', u: 2 }], { done: [] }, t))")
        r["mixte"] = await ev("[!!jvPiqueNote([{ title: 'payer la facture', u: 2 }, { title: 'ranger la cave', u: 2 }], { done: [] }, 'payer la facture et ranger la cave'), !!jvPiqueNote([{ title: 'ranger la cave', u: 2 }], { done: [] }, 'ranger la cave, je suis crevé')]")
        await ev("S.items.unshift({ id: 'c1', created: 1, done: false, title: 'Retirer les colis', cat: 'tache', u: 2 }); COLIS.push({ id: 'k9', st: 'dispo', shop: 'Vinted', carrier: '', place: 'locker', code: '123', firstAt: 1 }); save()")
        await ev("capture('je viens d’aller retirer les colis', 'voix')"); await pg.wait_for_timeout(500)
        r["colis"] = await ev("[S.items.find(i => i.id === 'c1').done, COLIS.find(c => c.id === 'k9').st, S.items.filter(i => /colis/i.test(i.title)).length]")
        # filet : Claude renvoie une nouvelle tâche au lieu de cocher
        r["filet"] = await ev("(() => { const n = S.items.length; jvNoterApply({ items: [{ title: 'Rappeler Thomas', cat: 'appel', sp: 'pro' }] }, 'je viens de rappeler Thomas', 'voix', false); const a = [S.items.length - n, S.items.find(i => i.id === 'w3').done]; jvNoterApply({ items: [{ title: 'Laver la voiture', cat: 'tache', sp: 'pro' }] }, 'je viens de laver la voiture', 'voix', false); a.push(S.items.length - n); jvNoterApply({ items: [{ title: 'Rappeler Julie', cat: 'appel', sp: 'pro' }] }, 'je viens d’avoir Julie, il faut la rappeler', 'voix', false); a.push(S.items.length - n); return a; })()")
        r["place"] = await ev("(() => { jvNoterApply({ items: [{ title: 'Chercher le matériel', cat: 'tache', sp: 'pro', lieu: 'Machin Events', ville: 'Meaux' }] }, 'chercher le matériel chez Machin Events à Meaux', 'voix', false); const i = S.items.find(i => i.title === 'Chercher le matériel'); const a = [i.place]; jvNoterApply({ updates: [{ id: i.id, lieu: 'Machin Events', ville: 'Serris' }] }, 'non c’est à Serris', 'voix', false); a.push(S.items.find(x => x.id === i.id).place); return a; })()")
        await pg.wait_for_timeout(800)
        await ev("(async () => { MEM.tok = 'A'.repeat(43); MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); jvGeocode = async q => ({ lat: 48.9, lon: 2.8, label: q, city: /serris/i.test(q) ? 'Serris' : 'Meaux', score: .8 }); })()")
        await ev("jvNoterApply({ lieux: [{ lieu: 'Atelier Exemple', ville: 'Serris' }] }, 'l’Atelier Exemple c’est à Serris', 'voix', false)"); await pg.wait_for_timeout(1200)
        r["retenu"] = await ev("[jvLieux().map(l => l.g.label), (jvLieuDans({ title: 'passer à l’Atelier Exemple' }) || {g:{}}).g.nom]")
        await ev("jvNoterApply({ lieux: [{ lieu: 'Atelier Exemple', ville: 'Meaux' }] }, 'non à Meaux', 'voix', false)"); await pg.wait_for_timeout(1200)
        r["corrige"] = await ev("jvLieux().map(l => l.g.label)")
        r["ctx"] = await ev("(async () => (await cvContexte()).includes('Atelier Exemple : Atelier Exemple, Meaux'))()")
        await ev("CFG.key = 'sk-test'")
        r["outil"] = await ev("(() => { const P = jvNoterTool().input_schema.properties; return [!!P.lieux, !!P.colis_retires, !!P.items.items.properties.ville, jvSysUnique().includes('c\\'est FAIT')] })()")
        r["rapport"] = await ev("(async () => { const t = await jvRapportTech(7); return t.slice(t.indexOf('LOT 88')).slice(0, 600) })()")
        await ev("LS.set('copilote_bus_watch', [{ id: 'bus-1', lat: 1, lon: 1, dep: Date.now() + 36e5, heure: '10:00', arret: 'A' }, { id: 'bus-2', lat: 1, lon: 1, dep: Date.now() + 6 * 864e5, heure: '10:00', arret: 'A' }]); CFG.jvAlertes = true")
        o = []
        for v in (44, 45):
            await ev("v => { __rep.info = { native: v }; __tn.length = 0; }", v); await ev("jvGeoSync()")
            o.append(await ev("(() => { const f = JSON.stringify(__tn.filter(x => x[0] === 'geoSet')); return [/bus-1/.test(f), /bus-2/.test(f)] })()"))
        r["bus"] = o
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

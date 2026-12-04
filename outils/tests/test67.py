import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 95 : portrait, recoupement, messages regroupés. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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
                d = json.loads(r.request.post_data or "{}"); VU.append(d)
                c = REPONSE.pop(0) if REPONSE and any(t.get("name") == "noter" for t in d.get("tools", [])) else [{"type": "text", "text": "C'est noté."}]
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": c, "stop_reason": "tool_use" if c and all(x["type"] == "tool_use" for x in c) else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-test'; CFG.cvFlux = false; MEM.key = null")
        await ev("(async () => { MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']); MEM.tok = ''; })()")
        r["version"] = await ev("$('jvVer').textContent")
        r["recoupe"] = await ev("""(() => { const a = { title: 'Dîner avec Julie', due: '2026-12-06', time: '20:00', cat: 'rdv' }, t = (title, x) => jvRecoupe(a, Object.assign({ title, due: '2026-12-06', time: '20:00' }, x));
          return [t('Restaurant avec Julie'), t('Dîner avec Marc'), t('Dîner'), t('Dîner avec Julie et Marc'), t('Déjeuner avec Julie'), t('Dîner avec Julie', { time: '22:00' }), t('Appeler Julie')] })()""")
        async def dis(t, c):
            REPONSE.extend(c); n = await ev("JV.view.length"); await ev("t => cvSend(t, {})", t); await pg.wait_for_timeout(700)
            return await ev("n => JV.view.slice(n).map(v => v.r + ':' + (v.t||''))", n)
        note = lambda titre: [[{"type": "tool_use", "id": "n", "name": "noter", "input": {"items": [{"title": titre, "cat": "rdv", "sp": "pro", "due": "2026-12-08", "time": "20:00"}]}}]]
        titres = "S.items.filter(i => i.due === '2026-12-08').map(i => i.title)"
        await dis("dîner mardi 20h avec Julie", note("Dîner avec Julie"))
        r["doute"] = await dis("dîner mardi 20h avec Marc", note("Dîner avec Marc"))
        r["avant"] = await ev(titres)
        r["oui"] = [await dis("oui", []), await ev(titres)]
        r["messages"] = await ev("""(() => { const f = t => ({ titre: t, date: '2026-12-09', heure: '12:00', lieu: 'Hôtel du Parc' });
          lecCreeFaire({ id: 'a', nom: 'Julie Exemple', der: { x: 'midi mercredi ?' } }, f('Déjeuner avec Julie'), SPACE);
          lecCreeFaire({ id: 'b', nom: 'Julie Exemple', app: 'WhatsApp', der: { x: 'on confirme' } }, f('Restaurant avec Julie'), SPACE);
          const L = () => S.items.filter(i => i.due === '2026-12-09'); const a = L().map(i => [i.title, (i.regroupe || []).length]), o = L()[0];
          openEdit(o); const bouton = !!document.querySelector('#eGroupe [data-sep]'); jvSepare(SPACE, o.id, o.regroupe[0].id); hide();
          lecCreeFaire({ id: 'c', nom: 'Marc Martin', der: { x: 'je viens' } }, { titre: 'Dîner au restaurant', date: '2026-12-10', heure: '20:00' }, SPACE);
          lecCreeFaire({ id: 'd', nom: 'Thomas', der: { x: 'moi aussi' } }, { titre: 'Dîner au restaurant', date: '2026-12-10', heure: '20:00' }, SPACE);
          const T = JV_TABLE; const d = S.items.filter(i => i.due === '2026-12-10').map(i => i.title); jvReunir(T.sp, T.a, T.b);
          return [a, bouton, L().map(i => i.title), d, S.items.filter(i => i.due === '2026-12-10').map(i => i.title)] })()""")
        await ev("(async () => { await jvPortraitApply({ theme: 'table', fait: 'aime les lasagnes', quand: 'le dimanche' }); await memRememberMany(memParse('- (perso) Mes films préférés : les comédies').map(x => ({ t: x.t, d: x.d })), 'import'); })()")
        r["portrait"] = await ev("(async () => { JV_PO_Q = 'quel film ce soir'; const c = await cvContexte(); return c.slice(c.indexOf('Son portrait')).split('\\n').slice(1, 3) })()")
        r["ui"] = await ev("(() => { paintProches(); return $('cvPortrait').textContent.slice(0, 120) })()")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

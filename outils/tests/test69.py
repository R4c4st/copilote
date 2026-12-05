import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 97 : réflexion anticipée, dictée en direct (WebSocket simulé), réflexes, voix basse. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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

def repond(d):
    m = d["messages"][-1]["content"]; t = m if isinstance(m, str) else ""
    der = t.strip().split("\n")[-1].lower()
    for mot, titre in [("oeufs et du lait", "Acheter des oeufs et du lait"), ("oeufs", "Acheter des oeufs"), ("sucre", "Acheter du sucre"), ("pain", "Acheter du pain")]:
        if mot in der and not isinstance(m, list):
            return [{"type": "tool_use", "id": "n" + str(len(VU)), "name": "noter", "input": {"items": [{"title": titre, "cat": "achat", "sp": "perso"}]}}, {"type": "text", "text": "Ajouté, monsieur."}]
    return [{"type": "text", "text": "C'est noté."}]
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
                c = REPONSE.pop(0) if REPONSE else repond(d)
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": c, "stop_reason": "tool_use" if c and all(x["type"] == "tool_use" for x in c) else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-test'; CFG.cvFlux = false; MEM.key = null")
        await ev("(async () => { MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']); MEM.tok = ''; })()")
        r["version"] = await ev("$('jvVer').textContent")
        await ev("""(() => { window.__dit = []; const v = jvVoixPhrase; jvVoixPhrase = t => { __dit.push(t); }; CFG.jvParle = true; CFG.vSay = '1'; })()""")
        titres = "['pro', 'perso'].flatMap(sp => spaceState(sp).items || []).filter(i => /^Acheter/.test(i.title)).map(i => i.title)"
        # 1. anticipée puis gardée
        await ev("jvSpecDebut('Ajoute du pain à la liste des courses', null)"); await pg.wait_for_timeout(800)
        r["pendant"] = [len(VU), await ev(titres), await ev("__dit.length"), await ev("JV_SPEC && JV_SPEC.etat")]
        await ev("jvSpecFin('Ajoute du pain à la liste des courses.', {})"); await pg.wait_for_timeout(500)
        r["gardee"] = [len(VU), await ev(titres), await ev("__dit.slice()"), await ev("JV_SPEC")]
        # 2. anticipée puis annulée (il a repris)
        await ev("__dit.length = 0; window.__bn0 = (LS.get(JV_BN_LS, []) || []).length")
        await ev("jvSpecDebut('Ajoute des oeufs à la liste des courses', null)"); await pg.wait_for_timeout(800)
        await ev("jvSpecAnnule('reprise')")
        await ev("jvSpecFin('Ajoute des oeufs et du lait à la liste des courses', {})"); await pg.wait_for_timeout(600)
        r["annulee"] = [len(VU), await ev(titres), await ev("__dit.slice()"), await ev("(LS.get(JV_BN_LS, []) || []).length - __bn0"), await ev("JV.view.filter(v => v.r === 'u').map(v => v.t)")]
        # 3. le direct, WebSocket simulé
        await ev("""(() => {
          window.__ws = null;
          window.WebSocket = class { constructor(u){ this.u = u; this.sent = []; this.readyState = 0; __ws = this; setTimeout(() => { this.readyState = 1; this.onopen && this.onopen(); }, 10); }
            send(x){ this.sent.push(typeof x === 'string' ? JSON.parse(x) : 'pcm:' + x.length); if (typeof x === 'string' && JSON.parse(x).type === 'fin') setTimeout(() => this.recoit({ t: 'fin', ok: true, x: 'Ajoute du sucre à la liste des courses.', month_usd: 0.5, month_sec: 60, cap_usd: 2 }), 30); }
            recoit(m){ this.onmessage && this.onmessage({ data: JSON.stringify(m) }); } close(){ this.readyState = 3; } };
          CFG.vMode = 'voxtral'; CFG.mkey = 'cle_test_mistral_123456'; CFG.vDirect = true;
          const V = { pcm: [], opts: {}, proc: { disconnect(){} }, t0: Date.now() - 3000, lastLoud: Date.now() - 200, spoke: false, loud: 9, stream: { getTracks: () => [] }, chunks: [], dur: 3 };
          VOICE = V; window.__V = V; jvRtOuvre(V);
        })()""")
        await pg.wait_for_timeout(100)
        await ev("__V.pcm.push(new Int16Array(1600)); __ws.recoit({ t: 'pret' }); __ws.recoit({ t: 'tour', e: 'start' }); __ws.recoit({ t: 'd', x: 'Ajoute du sucre' }); __ws.recoit({ t: 'd', x: ' à la liste des courses.' }); __ws.recoit({ t: 'tour', e: 'eager_end' })")
        await pg.wait_for_timeout(700)
        r["direct_pendant"] = [await ev("__ws.u"), await ev("__ws.sent.map(x => typeof x === 'string' ? x : x.type + (x.key ? ':cle' : '') + (x.bias ? ':bias' + (x.bias.length > 3 ? '+' : '') : ''))"), await ev("JV_SPEC && JV_SPEC.etat"), await ev(titres)]
        await ev("__ws.recoit({ t: 'tour', e: 'end' })"); await pg.wait_for_timeout(900)
        r["direct_fin"] = [await ev(titres), await ev("__ws.sent.slice(-1)"), await ev("JV_SPEC"), await ev("(LS.get('jv_direct', []) || []).map(m => [m.spec, m.final])"), await ev("LS.get('tempo_vox', {}).usd")]
        # 4. le direct coupé : la dictée repart comme avant
        await ev("""(() => { const V = { pcm: [], opts: {}, proc: { disconnect(){} }, t0: Date.now(), lastLoud: Date.now(), spoke: false, loud: 0, stream: { getTracks: () => [] }, chunks: [] }; VOICE = V; window.__V2 = V; jvRtOuvre(V); })()""")
        await pg.wait_for_timeout(50)
        await ev("__ws.recoit({ t: 'err', e: 'key' })")
        r["direct_ko"] = [await ev("__V2.rt.ko"), await ev("(LS.get(JV_BN_LS, []) || []).slice(-1).map(x => x.d)")]
        await ev("VOICE = null")
        # 5. réflexes
        await ev("""(() => { const it = (id, title, x) => Object.assign({ id, created: 1, done: false, title, cat: 'tache', u: 2, due: null, time: null }, x || {});
          S.items.unshift(it('g1', 'Appeler le garage'), it('d1', 'Envoyer le devis Serris', { due: '2026-12-04' }), it('j1', 'Appeler Julie'), it('j2', 'Appeler Julie Exemple')); save(); })()""")
        n0 = len(VU)
        await ev("capture(\"c'est fait appeler le garage\", 'voix')"); await pg.wait_for_timeout(300)
        await ev("capture('reporte le devis Serris à demain 10h', 'voix')"); await pg.wait_for_timeout(300)
        await ev("capture(\"rappelle-moi d'appeler Marc Martin demain à 9h\", 'voix')"); await pg.wait_for_timeout(300)
        r["reflexes"] = [len(VU) - n0, await ev("[S.items.find(i => i.id === 'g1').done, (({ due, time }) => [due, time])(S.items.find(i => i.id === 'd1')), S.items.filter(i => /Marc Martin/.test(i.title) && i.src === 'voix').map(i => [i.title, i.due, i.time])]"), await ev("$('toast').textContent"), await ev("JV.msgs.slice(-2).map(m => String(m.content).slice(0, 60))")]
        await ev("capture(\"c'est fait appeler julie\", 'voix')"); await pg.wait_for_timeout(600)
        r["ambigu_va_a_claude"] = len(VU) - n0
        # 6. voix basse
        await ev("""(() => { window.__val = 0; validate = () => { __val++; }; CFG.silence = 1.5; const V = { proc: true, spoke: false, loud: 6, t0: Date.now() - 6000, lastLoud: Date.now() - 3200, opts: {} }; VOICE = V; recTick(V); VOICE = null; })()""")
        r["voix_basse"] = await ev("__val")
        r["reglage"] = await ev("(() => { paintVox(); return [!!$('vDirect'), $('vDirect') && $('vDirect').checked] })()")
        r["rapport"] = await ev("(async () => (await jvRapportTech()).split('LOT 97')[1])()")
        await ev("__dit.length = 0; jvFcDebut(); JV_FC.at = Date.now()")
        nv = await ev("JV.view.length")
        await ev("jvSpecDebut('surtout le jazz le soir en rentrant du travail', null)"); await pg.wait_for_timeout(700)
        await ev("jvSpecAnnule('reprise')"); await pg.wait_for_timeout(400)
        r["entretien_annule"] = [await ev("n => JV.view.slice(n).map(v => v.r + ':' + v.t)", nv), await ev("__dit.length"), await ev("jvFcOn()"), await ev("JV.busy")]
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

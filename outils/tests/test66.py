import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 94 : J.A.R.V.I.S. dès 50, réponses courtes, entretien qui ne cale pas. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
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
                c = REPONSE.pop(0) if REPONSE else [{"type": "text", "text": "C'est noté."}]
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": c, "stop_reason": "tool_use" if c and all(x["type"] == "tool_use" for x in c) else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-test'; CFG.cvFlux = false; MEM.key = null")
        await ev("(async () => { MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']); MEM.tok = ''; })()")
        r["version"] = await ev("$('jvVer').textContent")
        r["niveaux"] = await ev("[[40,40],[50,0],[75,90],[100,100]].map(([h,i]) => { CFG.jvCurseurs = { humour: h, impertinence: i, concision: 75, initiative: 75 }; LS.set('jv_tour', 0); let k = 0; for (let n = 0; n < 20; n++) if (jvTourPique()) k++; return [jvConstante(), k, jvSys().includes('La réplique unique')] })")
        r["court"] = await ev("jvSys().includes('Deux phrases au plus, comme')")
        await ev("CFG.jvCurseurs = { humour: 75, impertinence: 75, concision: 75, initiative: 75 }")
        r["arret"] = await ev("['on arrête','stop','ça suffit','c\\'est bon pour aujourd\\'hui','non','c\\'est tout','je ne sais pas','il m\\'arrive de courir'].map(jvFcArretVoulu)")
        async def dis(t, c):
            REPONSE.extend(c); n = await ev("JV.view.length"); await ev("t => cvSend(t, {})", t); await pg.wait_for_timeout(600)
            return [await ev("n => JV.view.slice(n).map(v => v.r + ':' + (v.t||''))", n), await ev("jvFcOn()")]
        r["debut"] = await dis("Faisons connaissance", [[{"type": "text", "text": "Qui voyez-vous le plus, monsieur ?"}]])
        r["sans_question"] = await dis("surtout Julie", [[{"type": "tool_use", "id": "a", "name": "fiche_proche", "input": {"nom": "Julie", "lien": "amie", "telephone": ""}}], [{"type": "text", "text": "Noté, 06 00 00 00 01."}]])
        r["fiche"] = await ev("jvProches().map(i => [i.pe.nom, i.pe.tel])")
        r["fin_refusee"] = await dis("je ne sais pas", [[{"type": "tool_use", "id": "b", "name": "fin_entretien", "input": {}}, {"type": "text", "text": "Je referme l'entretien, monsieur."}]])
        r["portrait"] = await dis("j'écoute du jazz le soir", [[{"type": "tool_use", "id": "c", "name": "portrait", "input": {"theme": "musique", "fait": "écoute du jazz", "quand": "le soir"}}, {"type": "text", "text": "Bien. Et les films ?"}]])
        r["portrait_garde"] = await ev("jvPortrait().map(i => i.t)")
        r["envoi_sans_numero"] = ["00 00 00" in json.dumps(d["messages"], ensure_ascii=False) for d in VU[-1:]]
        r["ordre"] = await dis("rappelle-moi d'acheter du pain", [[{"type": "tool_use", "id": "d", "name": "noter", "input": {"items": [{"title": "Acheter du pain", "cat": "tache", "sp": "perso"}]}}]])
        r["stop"] = await dis("on arrête", [[{"type": "text", "text": "Entendu, monsieur."}]])
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

import asyncio, json, os, time
from playwright.async_api import async_playwright
# Lot 68 : le Hub avec l'appli 0.9.15 (natif 37) — textos du téléphone, lus ailleurs, expéditeurs automatiques,
# sources (textos, WhatsApp, Snapchat, mails, notification), réponses préparées envoyées d'un geste, copilote://hub?rep=1
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
NOW = int(time.time() * 1000)
CONVS = [
  {"id": "s12", "nom": "Julie Exemple", "app": "SMS", "pkg": "sms", "num": "+33600000001", "g": False, "maj": NOW - 60000, "env": 0, "moi": 0, "vu": 0, "auto": False, "peut": True, "der": {"t": NOW - 60000, "moi": False, "x": "Tu passes me prendre à 19 h demain ?"}},
  {"id": "cB", "nom": "Marc Martin", "app": "WhatsApp", "pkg": "com.whatsapp", "g": False, "maj": NOW - 3600000, "env": 0, "moi": 0, "vu": 0, "peut": True, "der": {"t": NOW - 3600000, "moi": False, "x": "Tu peux passer sur le chantier demain ?"}},
  {"id": "s13", "nom": "AMELI", "app": "SMS", "pkg": "sms", "num": "AMELI", "g": False, "maj": NOW - 120000, "env": 0, "moi": 0, "vu": 0, "auto": True, "peut": False, "der": {"t": NOW - 120000, "moi": False, "x": "Votre code : 123456"}},
  {"id": "s14", "nom": "Paul Durand", "app": "SMS", "pkg": "sms", "num": "+33600000002", "g": False, "maj": NOW - 7200000, "env": 0, "moi": 0, "vu": NOW - 7000000, "auto": False, "peut": True, "der": {"t": NOW - 7200000, "moi": False, "x": "Bien reçu"}},
  {"id": "cE", "nom": "Lea", "app": "Snapchat", "pkg": "com.snapchat.android", "g": False, "maj": NOW - 180000, "env": 0, "moi": 0, "vu": 0, "peut": False, "der": {"t": NOW - 180000, "moi": False, "x": "Tu viens me chercher ?"}}
]
FILS = {c["id"]: {"id": c["id"], "nom": c["nom"], "app": c["app"], "g": False, "peut": c["peut"], "m": [{"t": c["der"]["t"] - 600000, "moi": True, "x": "Coucou"}, {"t": c["der"]["t"], "moi": c["der"]["moi"], "de": c["nom"], "x": c["der"]["x"]}]} for c in CONVS}
INIT = """
window.__tn = [];
const CONVS = %s, FILS = %s;
const ST = { snapOn: false, snapNoms: '', hubAlerte: false, notifAccess: true, notifs: true, sms: { lecture: false, envoi: false, etat: 'prompt', telephonie: true } };
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 37 });
  if (k === 'conversations') return async () => ({ items: JSON.parse(JSON.stringify(CONVS)) });
  if (k === 'fil') return async o => JSON.parse(JSON.stringify(FILS[o.id] || { id: o.id, m: [] }));
  if (k === 'repondre') return async o => { __tn.push(['repondre', o.id, o.texte]); const c = CONVS.find(x => x.id === o.id); if (c) { c.env = Date.now(); c.moi = c.env; } return { ok: true, t: Date.now() }; };
  if (k === 'hubReglage') return async o => { __tn.push(['hubReglage', o || null]); Object.assign(ST, o || {}); return JSON.parse(JSON.stringify(ST)); };
  if (k === 'smsDemander') return async () => { __tn.push(['smsDemander']); ST.sms = { lecture: true, envoi: true, etat: 'granted', telephonie: true }; return ST.sms; };
  return async o => { __tn.push([k, o]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric', contacts: '' }));
localStorage.setItem('zap_space', '"pro"');
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
""" % (json.dumps(CONVS), json.dumps(FILS))
ANA = {"ton": "pratique", "intention": "attend une réponse", "fort": False, "attend": True, "suggestions": ["Oui, c'est noté", "Plutôt après-demain ?"]}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; appels = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("file://") or u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysx = json.dumps(body.get("system", ""), ensure_ascii=False); appels.append(sysx[:80])
                txt = json.dumps(ANA, ensure_ascii=False) if "Tu aides" in sysx else "ok"
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2200)
        r = {}
        await pg.evaluate("REP.at = 0; repConvs().then(() => render())"); await pg.wait_for_timeout(400)
        r["accueil_msg"] = await pg.evaluate("(() => { const g = document.querySelector('#glance [data-g=hub]'); return g ? g.textContent : null; })()")
        r["non_lus"] = await pg.evaluate("REP.convs.filter(hubNonLu).map(c => c.id)")
        await pg.evaluate("hubOuvre()"); await pg.wait_for_timeout(2500)
        r["vu_transmis"] = await pg.evaluate("__tn.filter(x => x[0] === 'hubVu').length > 0")
        r["phrase"] = await pg.evaluate("$('hubPoint').textContent")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/hub68_hub.png")
        r["bouton_sources"] = await pg.evaluate("!!$('hubReg')")
        r["pretes"] = await pg.evaluate("hubPretes().map(c => c.id)")
        r["pilule"] = await pg.evaluate("$('hubPil') ? $('hubPil').textContent : null")
        # la revue des réponses préparées
        await pg.evaluate("$('hubPil').click()"); await pg.wait_for_timeout(300)
        r["revue"] = await pg.evaluate("$('hubRepV') ? [[...$('hubRepV').querySelectorAll('[data-id]')].map(x => x.dataset.id + ':' + (x.querySelector('.hubSw').classList.contains('on') ? 'on' : 'off') + (x.querySelector('.hubSw').disabled ? '(x)' : '')), $('hubRepV').querySelector('[data-a=env]').textContent] : null")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/hub68_revue.png")
        await pg.evaluate("$('hubRepV').querySelector('[data-id=cB] [data-a=coche]').click()"); await pg.wait_for_timeout(150)
        r["decoche"] = await pg.evaluate("$('hubRepV').querySelector('[data-a=env]').textContent")
        await pg.evaluate("$('hubRepV').querySelector('[data-a=env]').click()"); await pg.wait_for_timeout(800)
        r["envoi"] = await pg.evaluate("__tn.filter(x => x[0] === 'repondre')")
        r["apres_envoi"] = await pg.evaluate("[!$('hubRepV'), hubPretes().map(c => c.id), hubNonLu(REP.convs.find(c => c.id === 's12'))]")
        # les sources
        await pg.evaluate("$('hubReg').click()"); await pg.wait_for_timeout(400)
        r["sources"] = await pg.evaluate("$('hubSrcV') ? [...$('hubSrcV').querySelectorAll('.hubSrcR b')].map(x => x.textContent) : null")
        r["textos_avant"] = await pg.evaluate("$('hubSrcV').querySelector('.hubSrcR').textContent.trim().slice(0, 80)")
        await pg.evaluate("$('hubSrcV').querySelector('[data-a=sms]').click()"); await pg.wait_for_timeout(500)
        r["textos_apres"] = await pg.evaluate("$('hubSrcV').querySelector('.hubSrcR').textContent.trim().slice(0, 80)")
        r["mails"] = await pg.evaluate("$('hubSrcV').querySelector('[data-a=mail]').disabled")
        await pg.evaluate("$('hubSrcV').querySelector('[data-a=snap]').click()"); await pg.wait_for_timeout(400)
        r["snap_champ"] = await pg.evaluate("!!$('hubSnapN')")
        await pg.fill("#hubSnapN", "Lea ; Tom"); await pg.evaluate("$('hubSnapN').dispatchEvent(new Event('change'))"); await pg.wait_for_timeout(300)
        await pg.evaluate("$('hubSrcV').querySelector('[data-a=alerte]').click()"); await pg.wait_for_timeout(300)
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/hub68_sources.png")
        r["reglages"] = await pg.evaluate("__tn.filter(x => x[0] === 'hubReglage' && x[1]).map(x => x[1])")
        r["etat_panneau"] = await pg.evaluate("[$('hubSnapN').value, $('hubSrcV').querySelector('[data-a=snap]').classList.contains('on'), $('hubSrcV').querySelector('[data-a=alerte]').classList.contains('on')]")
        # retour : le panneau d'abord, puis le Hub
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        r["retour1"] = await pg.evaluate("[!$('hubSrcV'), $('hub').classList.contains('on')]")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        r["retour2"] = await pg.evaluate("$('hub').classList.contains('on')")
        # la notification groupée : « envoyer les réponses »
        await pg.evaluate("appUrl('copilote://hub?rep=1')"); await pg.wait_for_timeout(2500)
        r["rep1"] = await pg.evaluate("[$('hub').classList.contains('on'), $('hubRepV') ? [...$('hubRepV').querySelectorAll('[data-id]')].map(x => x.dataset.id) : null]")
        await pg.evaluate("appUrl('copilote://hub?rep=1')"); await pg.wait_for_timeout(300)
        r["rep1_double"] = await pg.evaluate("document.querySelectorAll('#hubRepV').length")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

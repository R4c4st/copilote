import asyncio, json, time
from playwright.async_api import async_playwright
# Lot 67 : le Hub de messages (ciel, constellation, liste en verre, filtres, non-lus), les réponses préparées, l'appui long
NOW = int(time.time() * 1000)
CONVS = [
  {"id": "cA", "nom": "Julie Exemple", "app": "SMS", "pkg": "com.google.android.apps.messaging", "g": False, "maj": NOW - 60000, "env": 0, "moi": 0, "peut": True, "der": {"t": NOW - 60000, "moi": False, "x": "Tu passes me prendre à 19 h demain ?"}},
  {"id": "cB", "nom": "Marc Martin", "app": "WhatsApp", "pkg": "com.whatsapp", "g": False, "maj": NOW - 3600000, "env": 0, "moi": 0, "peut": True, "der": {"t": NOW - 3600000, "moi": False, "x": "Chantier terminé, je t'envoie les photos"}},
  {"id": "cC", "nom": "Paul Durand", "app": "SMS", "pkg": "com.google.android.apps.messaging", "g": False, "maj": NOW - 7200000, "env": 0, "moi": NOW - 7000000, "peut": False, "der": {"t": NOW - 7000000, "moi": True, "x": "Merci, à demain"}},
  {"id": "cD", "nom": "Garage", "app": "SMS", "pkg": "com.google.android.apps.messaging", "g": False, "maj": NOW - 90000000, "env": 0, "moi": 0, "peut": False, "der": {"t": NOW - 90000000, "moi": False, "x": "Votre véhicule est prêt"}},
  {"id": "cE", "nom": "Lea", "app": "Snapchat", "pkg": "com.snapchat.android", "g": False, "maj": NOW - 120000, "env": 0, "moi": 0, "peut": False, "der": {"t": NOW - 120000, "moi": False, "x": "Bonne nuit"}}
]
FILS = {c["id"]: {"id": c["id"], "nom": c["nom"], "app": c["app"], "g": False, "peut": c["peut"], "m": [{"t": c["der"]["t"] - 600000, "moi": True, "x": "Coucou"}, {"t": c["der"]["t"], "moi": c["der"]["moi"], "de": c["nom"], "x": c["der"]["x"]}]} for c in CONVS}
INIT = """
window.__tn = [];
const CONVS = %s, FILS = %s;
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 36 });
  if (k === 'conversations') return async () => ({ items: JSON.parse(JSON.stringify(CONVS)) });
  if (k === 'fil') return async o => JSON.parse(JSON.stringify(FILS[o.id] || { id: o.id, m: [] }));
  if (k === 'repondre') return async o => { __tn.push(['repondre', o.id, o.texte]); return { ok: true, t: Date.now() }; };
  return async o => { __tn.push([k, o]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric', contacts: '' }));
localStorage.setItem('zap_space', '"pro"');
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
""" % (json.dumps(CONVS), json.dumps(FILS))
ANA = {"ton": "pratique", "intention": "attend une heure", "fort": False, "attend": True, "suggestions": ["Oui, 19 h c'est bon", "Plutôt 19 h 30 ?"]}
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
        r["menu_entree"] = await pg.evaluate("!!$('mHub') && $('mHub').textContent")
        await pg.evaluate("document.querySelector('#glance [data-g=hub]').click()"); await pg.wait_for_timeout(1500)
        r["ouvert"] = await pg.evaluate("[$('hub').classList.contains('on'), $('hubDum').classList.contains('show')]")
        r["phrase"] = await pg.evaluate("$('hubPoint').textContent")
        r["compteurs"] = await pg.evaluate("$('hubCpt').textContent")
        r["etoiles"] = await pg.evaluate("[...document.querySelectorAll('#hubCst .hubE')].map(e => e.textContent + (e.classList.contains('lu') ? '(lu)' : ''))")
        r["anneau"] = await pg.evaluate("!!$('hubAn')")
        r["liste"] = await pg.evaluate("[...document.querySelectorAll('#hubL .hubR')].map(e => e.querySelector('.hubN').textContent + (e.classList.contains('nl') ? '*' : ''))")
        r["plus"] = await pg.evaluate("$('hubPlus').textContent")
        r["preparees"] = await pg.evaluate("[document.querySelectorAll('#hubL .hubPr').length, $('hubPil') ? $('hubPil').textContent : null]")
        r["appels_haiku"] = len(appels)
        await pg.evaluate("$('hubPlus').click()"); await pg.wait_for_timeout(300)
        r["tout_voir"] = await pg.evaluate("[$('hub').classList.contains('grand'), document.querySelectorAll('#hubL .hubR').length]")
        await pg.evaluate("document.querySelector('#hubSp [data-sp=pro]').click()"); await pg.wait_for_timeout(200)
        r["filtre_pro"] = await pg.evaluate("[...document.querySelectorAll('#hubL .hubR .hubN')].map(e => e.textContent)")
        await pg.evaluate("document.querySelector('#hubSp [data-sp=tout]').click()"); await pg.wait_for_timeout(200)
        # appui long sur une ligne : le menu ; archiver
        box = await pg.evaluate("(() => { const e = [...document.querySelectorAll('#hubL .hubR')].find(x => /Garage/.test(x.textContent)); const b = e.getBoundingClientRect(); return [b.x + 60, b.y + 20]; })()")
        await pg.mouse.move(box[0], box[1]); await pg.mouse.down(); await pg.wait_for_timeout(650); await pg.mouse.up(); await pg.wait_for_timeout(200)
        r["menu_ligne"] = await pg.evaluate("$('hubMV') ? [...$('hubMV').querySelectorAll('[data-a]')].map(x => x.dataset.a) : null")
        await pg.evaluate("$('hubMV').querySelector('[data-a=arch]').click()"); await pg.wait_for_timeout(300)
        r["archive"] = await pg.evaluate("![...document.querySelectorAll('#hubL .hubR')].some(x => /Garage/.test(x.textContent))")
        # ouvrir une conversation : la feuille en verre, la réponse préparée
        await pg.evaluate("[...document.querySelectorAll('#hubL .hubR')].find(x => /Julie/.test(x.textContent)).click()"); await pg.wait_for_timeout(1800)
        r["feuille"] = await pg.evaluate("[$('repSh').classList.contains('show'), $('repSh').classList.contains('verre'), /verre=1/.test($('repIf').src), $('hub').classList.contains('on')]")
        fr = pg.frame_locator("#repIf")
        r["prep"] = await fr.locator("body").evaluate("b => [b.classList.contains('verre'), !!document.querySelector('.m.prep') && document.querySelector('.m.prep').textContent, !!document.querySelector('#prepE'), [...document.querySelectorAll('#sg button')].map(x => x.textContent)]")
        r["lu"] = await pg.evaluate("!hubNonLu(REP.convs.find(c => c.id === 'cA'))")
        # appui long sur un message : le menu, « demain 8 h », « confier à »
        bb = await fr.locator(".m[data-i='1']").bounding_box()
        await pg.mouse.move(bb["x"] + 20, bb["y"] + 10); await pg.mouse.down(); await pg.wait_for_timeout(650); await pg.mouse.up(); await pg.wait_for_timeout(200)
        r["menu_message"] = await fr.locator("body").evaluate("() => $('lmV') ? [...$('lmV').querySelectorAll('[data-a]')].map(x => x.dataset.a + (x.dataset.n ? ':' + x.dataset.n : '')) : null")
        await fr.locator("[data-a='r2']").click(); await pg.wait_for_timeout(300)
        r["rappel"] = await pg.evaluate("(() => { for (const sp of ['pro','perso']) { const it = spaceState(sp).items.find(i => /^Répondre à Julie/.test(i.title)); if (it) return [sp, it.due === ymd(addDays(1)), it.time, !!repLienItem(it)]; } return null; })()")
        # envoyer la réponse préparée
        await fr.locator("#prepE").click(); await pg.wait_for_timeout(600)
        r["envoi"] = await pg.evaluate("__tn.filter(x => x[0] === 'repondre')")
        # une conversation pro : « confier à »
        await pg.evaluate("hide()"); await pg.wait_for_timeout(700)
        await pg.evaluate("hubOuvreConv('cB')"); await pg.wait_for_timeout(1500)
        fr = pg.frame_locator("#repIf")
        bb = await fr.locator(".m[data-i='1']").bounding_box()
        await pg.mouse.move(bb["x"] + 20, bb["y"] + 10); await pg.mouse.down(); await pg.wait_for_timeout(650); await pg.mouse.up(); await pg.wait_for_timeout(200)
        r["menu_pro"] = await fr.locator("body").evaluate("() => $('lmV') ? [...$('lmV').querySelectorAll('[data-a]')].map(x => x.dataset.a + (x.dataset.n ? ':' + x.dataset.n : '')) : null")
        await fr.locator("[data-a='pour'][data-n='Cédric']").click(); await pg.wait_for_timeout(300)
        r["confie"] = await pg.evaluate("(() => { const it = spaceState('pro').items.find(i => i.pour === 'Cédric'); return it ? [it.title, it.pour] : null; })()")
        # retour : la conversation se ferme, le Hub reste ; un second retour ferme le Hub
        await pg.evaluate("hide()"); await pg.wait_for_timeout(700)
        r["retour1"] = await pg.evaluate("[$('repSh').classList.contains('show'), $('hub').classList.contains('on'), $('hubDum').classList.contains('show')]")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        r["retour2"] = await pg.evaluate("[$('hub').classList.contains('on'), $('hubDum').classList.contains('show')]")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

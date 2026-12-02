import asyncio, json, os, time
from playwright.async_api import async_playwright
# Lot 69 : « Messages », l'appli à part (messages.html, natif 38) — liste simple de tous les messages, ciel en option
# (désactivé par défaut), filtres pro/perso (équipe + choix par personne), conversation en verre (bulle.html dans la page),
# appui long (rappel, ranger en pro), réponses préparées, réglages (textos, Snapchat, le ciel), retour, ?rep=1,
# et Nestor (index.html) qui ouvre Messages au lieu de son Hub quand l'appli est en 0.9.16.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
NOW = int(time.time() * 1000)
CONVS = [
  {"id": "s12", "nom": "Julie Exemple", "app": "SMS", "pkg": "sms", "num": "+33600000001", "g": False, "maj": NOW - 60000, "env": 0, "moi": 0, "vu": 0, "auto": False, "peut": True, "der": {"t": NOW - 60000, "moi": False, "x": "Tu passes me prendre à 19 h demain ?"}},
  {"id": "cB", "nom": "Marc Martin", "app": "WhatsApp", "pkg": "com.whatsapp", "g": False, "maj": NOW - 3600000, "env": 0, "moi": 0, "vu": 0, "peut": True, "der": {"t": NOW - 3600000, "moi": False, "x": "Tu peux passer sur le chantier demain ?"}},
  {"id": "s13", "nom": "AMELI", "app": "SMS", "pkg": "sms", "num": "AMELI", "g": False, "maj": NOW - 120000, "env": 0, "moi": 0, "vu": 0, "auto": True, "peut": False, "der": {"t": NOW - 120000, "moi": False, "x": "Votre code : 123456"}},
  {"id": "s14", "nom": "+33377000000", "app": "SMS", "pkg": "sms", "num": "+33377000000", "g": False, "maj": NOW - 7200000, "env": 0, "moi": 0, "vu": NOW - 7000000, "auto": False, "peut": True, "der": {"t": NOW - 7200000, "moi": False, "x": "Bien reçu"}},
  {"id": "cE", "nom": "Lea", "app": "Snapchat", "pkg": "com.snapchat.android", "g": False, "maj": NOW - 180000, "env": 0, "moi": 0, "vu": 0, "peut": False, "der": {"t": NOW - 180000, "moi": False, "x": "Tu viens me chercher ?"}}
]
FILS = {c["id"]: {"id": c["id"], "nom": c["nom"], "app": c["app"], "g": False, "peut": c["peut"], "m": [{"t": c["der"]["t"] - 600000, "moi": True, "x": "Coucou"}, {"t": c["der"]["t"], "moi": c["der"]["moi"], "de": c["nom"], "x": c["der"]["x"]}]} for c in CONVS}
INIT = """
window.__nm = [];
const CONVS = %s, FILS = %s;
const ST = { snapOn: false, snapNoms: '', hubAlerte: false, notifAccess: true, notifs: true, sms: { lecture: false, envoi: false, telephonie: true } };
const cb = (k, r) => setTimeout(() => window.msgCb(k, r), 60);
window.NestorMessages = window.NestorBulle = {
  natif: () => 38,
  liste: () => JSON.stringify(CONVS),
  fil: id => JSON.stringify(FILS[id] || { id, m: [] }),
  envoyerAsync: (id, t, k) => { __nm.push(['envoyer', id, t]); const c = CONVS.find(x => x.id === id); if (c) { c.env = Date.now(); c.moi = c.env; } cb(k, { ok: true, t: Date.now() }); },
  envoyer: (id, t) => JSON.stringify({ ok: true }),
  ouvrir: (id, t) => __nm.push(['ouvrir', id, t]),
  vu: () => __nm.push(['vu']),
  reglage: j => { const o = JSON.parse(j || '{}'); if (Object.keys(o).length) __nm.push(['reglage', o]); Object.assign(ST, o); return JSON.stringify(ST); },
  smsDemander: k => { __nm.push(['smsDemander']); ST.sms = { lecture: true, envoi: true, telephonie: true }; cb(k, ST.sms); },
  signal: () => __nm.push(['signal']),
  dicter(){}, dicterFin(){}, dicterAnnuler(){}, fermer(){}, aide(){}, reglagesAppli(){}, accesNotifs(){}
};
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', team: 'Marc, Cédric', contacts: '' }));
localStorage.setItem('zap_space', '"pro"');
""" % (json.dumps(CONVS), json.dumps(FILS))
ANA = {"ton": "pratique", "intention": "attend une réponse", "fort": False, "attend": True, "suggestions": ["Oui, c'est noté", "Plutôt après-demain ?"]}
INIT_NESTOR = """
window.__tn = [];
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 38 });
  if (k === 'conversations') return async () => ({ items: [] });
  return async o => { __tn.push([k, o || null]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric', contacts: '' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 412, "height": 900}, has_touch=False)
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysx = json.dumps(body.get("system", ""), ensure_ascii=False)
                txt = json.dumps(ANA, ensure_ascii=False) if "Tu aides" in sysx else "{}"
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await ctx.route("**/*", route); await ctx.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/messages.html"); await pg.wait_for_timeout(1500)
        r = {}
        r["ordre"] = await pg.evaluate("[...document.querySelectorAll('#liste .r')].map(x => x.dataset.id)")
        r["noms"] = await pg.evaluate("[...document.querySelectorAll('#liste .r .n')].map(x => x.textContent)")
        r["non_lus"] = await pg.evaluate("[...document.querySelectorAll('#liste .r.nl')].map(x => x.dataset.id)")
        r["etat"] = await pg.evaluate("$('etat').textContent")
        r["ciel_defaut"] = await pg.evaluate("$('ciel').hidden")
        r["vu"] = await pg.evaluate("__nm.filter(x => x[0] === 'vu').length > 0")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/msg69_liste.png")
        await pg.click("#sp [data-sp=pro]"); await pg.wait_for_timeout(150)
        r["pro"] = await pg.evaluate("[...document.querySelectorAll('#liste .r')].map(x => x.dataset.id)")
        await pg.click("#sp [data-sp=tout]"); await pg.wait_for_timeout(150)
        # ouvrir une conversation
        await pg.click("#liste .r[data-id=s12]"); await pg.wait_for_timeout(1500)
        r["conv"] = await pg.evaluate("[$('conv').classList.contains('show'), $('convIf').src.includes('c=s12'), !!JSON.parse(localStorage.getItem('copilote_hub_lu') || '{}').s12]")
        r["conv_fil"] = await pg.evaluate("(() => { try { return $('convIf').contentWindow.document.body.innerText.includes('Tu passes me prendre'); } catch (e) { return String(e); } })()")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/msg69_conv.png")
        r["retour1"] = await pg.evaluate("msgRetour()"); await pg.wait_for_timeout(500)
        r["retour2"] = await pg.evaluate("[msgRetour(), $('conv').classList.contains('show')]")
        # appui long : le menu, ranger Julie en pro, un rappel
        box = await pg.locator("#liste .r[data-id=s12]").bounding_box()
        await pg.mouse.move(box["x"] + 40, box["y"] + 20); await pg.mouse.down(); await pg.wait_for_timeout(650); await pg.mouse.up(); await pg.wait_for_timeout(200)
        r["menu"] = await pg.evaluate("$('mv') ? [...$('mv').querySelectorAll('[data-a]')].map(x => x.dataset.a) : null")
        r["conv_apres_appui"] = await pg.evaluate("$('conv').classList.contains('show')")
        await pg.evaluate("$('mv').querySelector('[data-a=sp]').click()"); await pg.wait_for_timeout(200)
        await pg.click("#sp [data-sp=pro]"); await pg.wait_for_timeout(150)
        r["pro_apres"] = await pg.evaluate("[...document.querySelectorAll('#liste .r')].map(x => x.dataset.id)")
        r["sp_memoire"] = await pg.evaluate("JSON.parse(localStorage.getItem('copilote_hub_sp') || '{}')")
        await pg.click("#sp [data-sp=tout]"); await pg.wait_for_timeout(150)
        await pg.evaluate("menu(M.convs.find(c => c.id === 'cB'))"); await pg.wait_for_timeout(100)
        await pg.evaluate("$('mv').querySelector('[data-a=r2]').click()"); await pg.wait_for_timeout(200)
        r["rappel"] = await pg.evaluate("[(JSON.parse(localStorage.getItem('copilote_rep_notes') || '[]')[0] || {}).titre, __nm.some(x => x[0] === 'signal')]")
        # les réponses préparées
        await pg.wait_for_timeout(800)
        r["pretes"] = await pg.evaluate("pretes().map(c => c.id)")
        r["pilule"] = await pg.evaluate("$('pil') ? $('pil').textContent : null")
        await pg.click("#pil"); await pg.wait_for_timeout(300)
        r["revue"] = await pg.evaluate("$('repV') ? [[...$('repV').querySelectorAll('[data-id]')].map(x => x.dataset.id + (x.querySelector('.sw').disabled ? '(x)' : '')), $('repV').querySelector('[data-a=env]').textContent] : null")
        await pg.evaluate("$('repV').querySelector('[data-a=env]').click()"); await pg.wait_for_timeout(900)
        r["envoi"] = await pg.evaluate("__nm.filter(x => x[0] === 'envoyer')")
        # les réglages : textos, le ciel
        await pg.click("#reg"); await pg.wait_for_timeout(200)
        r["reglages"] = await pg.evaluate("[...$('srcV').querySelectorAll('.sr b')].map(x => x.textContent)")
        await pg.evaluate("$('srcV').querySelector('[data-a=sms]').click()"); await pg.wait_for_timeout(400)
        r["textos"] = await pg.evaluate("$('srcV').querySelector('.sr').textContent.trim().slice(0, 60)")
        await pg.evaluate("$('srcV').querySelector('[data-a=ciel]').click()"); await pg.wait_for_timeout(300)
        r["ciel_on"] = await pg.evaluate("[!$('ciel').hidden, [...document.querySelectorAll('#ciel .e')].map(x => x.dataset.id), localStorage.getItem('copilote_msg_ciel')]")
        r["retour_panneau"] = await pg.evaluate("[msgRetour(), !$('srcV')]")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/msg69_ciel.png")
        await pg.evaluate("sources()"); await pg.wait_for_timeout(100)
        await pg.evaluate("$('srcV').querySelector('[data-a=ciel]').click()"); await pg.wait_for_timeout(200)
        r["ciel_off"] = await pg.evaluate("$('ciel').hidden")
        r["errors"] = errors
        # ?rep=1 : la revue s'ouvre d'elle-même (rien n'est envoyé)
        pg2 = await ctx.new_page(); err2 = []; pg2.on("pageerror", lambda e: err2.append(str(e)))
        await pg2.add_init_script("localStorage.removeItem('copilote_hub_lu')")
        await pg2.goto("http://127.0.0.1:8765/messages.html?rep=1"); await pg2.wait_for_timeout(2000)
        r["rep1"] = await pg2.evaluate("[$('repV') ? [...$('repV').querySelectorAll('[data-id]')].map(x => x.dataset.id) : null, __nm.filter(x => x[0] === 'envoyer').length]")
        r["errors2"] = err2
        await pg2.close()
        # Nestor (index.html) avec l'appli 0.9.16 : le menu « messages » ouvre l'appli Messages
        ctx2 = await b.new_context(viewport={"width": 412, "height": 900})
        await ctx2.route("**/*", route); await ctx2.add_init_script(INIT_NESTOR)
        pg3 = await ctx2.new_page(); err3 = []; pg3.on("pageerror", lambda e: err3.append(str(e)))
        await pg3.goto("http://127.0.0.1:8765/index.html"); await pg3.wait_for_timeout(2200)
        await pg3.evaluate("hubOuvre()"); await pg3.wait_for_timeout(400)
        r["nestor_ouvre"] = await pg3.evaluate("[__tn.filter(x => x[0] === 'ouvrirMessages').length, HUB.ouvert, document.body.classList.contains('hubOn')]")
        await pg3.evaluate("appUrl('copilote://hub?rep=1')"); await pg3.wait_for_timeout(300)
        r["nestor_rep"] = await pg3.evaluate("__tn.filter(x => x[0] === 'ouvrirMessages').map(x => x[1])")
        r["errors3"] = err3
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

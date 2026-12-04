import asyncio, json, subprocess, time, datetime
from playwright.async_api import async_playwright
# Lot 56 : répondre par Nestor — la flèche sur « Répondre à … », la feuille (même fenêtre que la bulle), le décryptage,
# deux suggestions, l'envoi par le bouton « Répondre », la promesse notée, la tâche cochée, la dictée, l'outil vocal, la bulle seule
PORT = 8766
INIT = """
window.__calls = []; window.__native = 36; window.__L = {};
const now = Date.now(), mn = 60e3;
window.__fil = { id: 'cJ', nom: 'Julie Martin', app: 'WhatsApp', pkg: 'com.whatsapp', g: false, peut: true, m: [
  { t: now - 3*864e5, moi: false, de: 'Julie Martin', x: 'Tu viens manger à la maison un de ces jours ?' },
  { t: now - 3*864e5 + 5*mn, moi: true, x: 'avec plaisir, je regarde mon planning et je te dis' },
  { t: now - 864e5, moi: true, x: 'je passerai samedi après-midi si ça te va' },
  { t: now - 2*mn, moi: false, de: 'Julie Martin', x: "Tu passes toujours samedi ? J'ai fait ton gâteau préféré 😊" } ] };
window.__convs = [
  { id: 'cJ', nom: 'Julie Martin', app: 'WhatsApp', g: false, maj: now - 2*mn, env: 0, moi: now - 864e5, peut: true, der: { t: now - 2*mn, moi: false, x: 'Tu passes…' } },
  { id: 'cM', nom: 'Marc', app: 'SMS', g: false, maj: now - 3*864e5, env: 0, moi: now - 30*mn, peut: false } ];
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return (ev, cb) => { (__L[ev] = __L[ev] || []).push(cb); return Promise.resolve({ remove(){ __L[ev] = (__L[ev] || []).filter(f => f !== cb); } }); };
  if (k === 'info') return async () => ({ native: window.__native, sdk: 36 });
  if (k === 'conversations') return async () => { __calls.push(['conversations']); return { items: JSON.parse(JSON.stringify(window.__convs)), notifAccess: true }; };
  if (k === 'fil') return async a => { __calls.push(['fil', a.id]); return JSON.parse(JSON.stringify(window.__fil)); };
  if (k === 'repondre') return async a => { __calls.push(['repondre', a.id, a.texte]); window.__fil.m.push({ t: Date.now(), moi: true, x: a.texte, nestor: true }); return { ok: true, t: Date.now() }; };
  if (k === 'repOuvrir') return async a => { __calls.push(['repOuvrir', a.id, a.texte]); return { ok: true }; };
  if (k === 'bulles') return async () => ({ rep: true, on: true, groupes: false, permis: window.__permis !== false, pref: 2, notifs: true, notifAccess: true, sdk: 36 });
  if (k === 'bullesRegle') return async a => { __calls.push(['bullesRegle', a]); return { ok: true }; };
  if (k === 'bullesReglage') return async () => { __calls.push(['bullesReglage']); };
  if (k === 'srStart') return async a => { __calls.push(['srStart', a]); };
  if (k === 'srStop') return async () => { __calls.push(['srStop']); };
  if (k === 'srCancel') return async () => { __calls.push(['srCancel']); };
  return async () => ({});
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
window.__emit = (ev, d) => (__L[ev] || []).forEach(f => f(d));
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, ciel: false, profile: 'Thomas Exemple, technicien' }));
"""
SAMEDI = (datetime.date.today() + datetime.timedelta(days=(5 - datetime.date.today().weekday()) % 7 or 7)).isoformat()
API = {"n": 0, "sys": []}

async def anthropic(route):
    try: body = json.loads(route.request.post_data or "{}")
    except Exception: body = {}
    sysp = body.get("system") if isinstance(body.get("system"), str) else json.dumps(body.get("system", ""))
    API["n"] += 1; API["sys"].append(sysp[:60])
    if "engagement daté" in sysp:
        txt = json.dumps({"note": True, "titre": "Passer chez Julie", "date": SAMEDI, "heure": "15:00"})
    elif "lire et à répondre" in sysp:
        txt = json.dumps({"ton": "chaleureux", "intention": "envie de vous voir", "fort": True, "suggestions": ["oui bien sûr, vers 15 h ?", "trop gentille ! je ramène le café"]})
    else:
        txt = "{}"
    await route.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "usage": {"input_tokens": 100, "output_tokens": 20}, "stop_reason": "end_turn"}))

async def main():
    srv = subprocess.Popen(["python3", "-m", "http.server", str(PORT), "--bind", "127.0.0.1", "--directory", "/home/claude/copilote"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.8)
    r = {}
    try:
        async with async_playwright() as p:
            b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
            pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
            pg.on("pageerror", lambda e: errors.append(str(e)))
            async def route(rt):
                u = rt.request.url
                if u.startswith(f"http://127.0.0.1:{PORT}/"): return await rt.continue_()
                if "api.anthropic.com" in u: return await anthropic(rt)
                return await rt.fulfill(status=200, content_type="application/json", body="{}")
            await pg.route("**/*", route)
            await pg.add_init_script(INIT)
            await pg.goto(f"http://127.0.0.1:{PORT}/index.html"); await pg.wait_for_timeout(1500)
            await pg.evaluate("""(() => { switchSpace('perso'); const t = today(), n = Date.now(); S.items = S.items.filter(i => !i.id.startsWith('z'));
              S.items.unshift({ id: 'z1', title: 'Rendre le livre', cat: 'tache', due: t, time: null, u: 1, done: false, created: n - 60e3 });
              S.items.unshift({ id: 'z2', title: 'Répondre à Marc', cat: 'message', due: t, time: null, u: 2, done: false, created: n - 3600e3 });
              S.items.unshift({ id: 'z0', title: 'Répondre à Julie', cat: 'message', due: t, time: null, u: 2, note: 'WhatsApp', done: false, created: n - 60e3 });
              save(); render(); hide(); })()""")
            await pg.wait_for_timeout(2600)   # la relecture des conversations au démarrage
            r["outil_dans_la_liste"] = await pg.evaluate("jvOutils().some(t => t.name === 'repondre_message') && JV_AGENTS.secretaire.outils.includes('repondre_message')")
            r["fleches"] = await pg.evaluate("[...document.querySelectorAll('.it .repf')].map(e => e.closest('.it').dataset.id)")
            # Marc : sa réponse (moi) est plus récente que la tâche → cochée toute seule
            r["marc_coche"] = await pg.evaluate("(spaceState('perso').items.find(i => i.id === 'z2') || {}).done === true")
            # un appui sur « Répondre à Julie » : la feuille, la même fenêtre que la bulle
            await pg.click(".it[data-id='z0'] .tt"); await pg.wait_for_timeout(1500)
            r["feuille"] = await pg.evaluate("[$('repSh').classList.contains('show'), $('edit').classList.contains('show'), /bulle\\.html\\?h=feuille&c=cJ&tache=1/.test($('repIf').src)]")
            fr = pg.frame_locator("#repIf")
            f = [x for x in pg.frames if "bulle.html" in x.url][0]
            await pg.wait_for_timeout(800)
            r["fil"] = await f.evaluate("[document.getElementById('nom').textContent, document.querySelectorAll('.m.r').length, document.querySelectorAll('.m.s').length, document.getElementById('app').textContent, getComputedStyle(document.querySelector('.grab')).display !== 'none']")
            r["decryptage"] = await f.evaluate("[(document.querySelector('.dec') || {}).textContent, !!document.querySelector('.dec .star.fort')]")
            r["suggestions"] = await f.evaluate("[...document.querySelectorAll('#sg button')].map(b => b.textContent)")
            r["tache_visible"] = await f.evaluate("!document.getElementById('tache').hidden")
            r["aide_present"] = await f.evaluate("!!document.getElementById('aide')")
            # une suggestion touchée : dans le champ, pas envoyée
            await fr.locator("#sg button[data-k]").first.click(); await pg.wait_for_timeout(200)
            r["suggestion_dans_le_champ"] = [await f.evaluate("document.getElementById('tx').value"), await pg.evaluate("__calls.filter(c => c[0] === 'repondre').length"), await f.evaluate("document.getElementById('mic').classList.contains('env')")]
            # la dictée : micro (champ vidé d'abord), mots en direct, fin
            await f.evaluate("document.getElementById('tx').value = ''; document.getElementById('tx').dispatchEvent(new Event('input'))")
            await fr.locator("#mic").click(); await pg.wait_for_timeout(300)
            r["dictee_demarre"] = [await pg.evaluate("JSON.stringify(__calls.filter(c => c[0] === 'srStart').map(c => c[1]))"), await f.evaluate("!document.getElementById('dic').hidden")]
            await pg.evaluate("__emit('sr', { type: 'partial', text: 'bien sûr je passe' })"); await pg.wait_for_timeout(100)
            r["dictee_direct"] = await f.evaluate("document.getElementById('tx').value")
            await pg.evaluate("__emit('sr', { type: 'final', text: 'bien sûr je passe vers 15 h je ramène le café' }); __emit('sr', { type: 'end' })"); await pg.wait_for_timeout(200)
            r["dictee_fin"] = [await f.evaluate("document.getElementById('tx').value"), await f.evaluate("document.getElementById('dic').hidden"), await pg.evaluate("(__L.sr || []).length")]
            # envoyer
            await fr.locator("#mic").click(); await pg.wait_for_timeout(1500)
            r["envoye"] = [await pg.evaluate("JSON.stringify(__calls.filter(c => c[0] === 'repondre'))"), await f.evaluate("(document.querySelector('.ok') || {}).textContent"), await f.evaluate("document.getElementById('tx').value")]
            r["tache_cochee"] = await pg.evaluate("(spaceState('perso').items.find(i => i.id === 'z0') || {}).done === true")
            r["promesse"] = await f.evaluate("document.getElementById('prop').hidden ? null : document.getElementById('propT').textContent")
            await fr.locator("#propOui").click(); await pg.wait_for_timeout(300)
            r["promesse_notee"] = await pg.evaluate(f"JSON.stringify((spaceState('perso').items.find(i => i.title === 'Passer chez Julie') || {{}}).due) + ' ' + JSON.stringify((spaceState('perso').items.find(i => i.title === 'Passer chez Julie') || {{}}).time)")
            # « ouvrir » : texte copié, fenêtre fermée
            await f.evaluate("document.getElementById('tx').value = 'à samedi'")
            await fr.locator("#ouvrir").click(); await pg.wait_for_timeout(600)
            r["ouvrir"] = [await pg.evaluate("JSON.stringify(__calls.filter(c => c[0] === 'repOuvrir'))"), await pg.evaluate("$('repSh').classList.contains('show')")]
            await pg.wait_for_timeout(500)
            r["iframe_videe"] = await pg.evaluate("$('repIf').src")
            # ailleurs : un « Rendre le livre » s'ouvre toujours en édition
            await pg.click(".it[data-id='z1'] .tt"); await pg.wait_for_timeout(500)
            r["edition_normale"] = await pg.evaluate("[$('edit').classList.contains('show'), $('repSh').classList.contains('show')]")
            await pg.evaluate("hide()"); await pg.wait_for_timeout(400)
            # un message préparé par Nestor (« WhatsApp → ») : par la fenêtre, texte prérempli
            await pg.evaluate("""(() => { const it = { id: 'z3', title: 'Message à Julie', cat: 'message', mail: { to: 'Julie', via: 'wa', body: 'Coucou, à samedi' }, due: today(), u: 2, done: false, created: Date.now() }; S.items.unshift(it); save(); sendSms(it); })()""")
            await pg.wait_for_timeout(900)
            r["message_prepare"] = await pg.evaluate("[$('repSh').classList.contains('show'), decodeURIComponent(($('repIf').src.match(/&t=([^&]*)/) || [])[1] || '')]")
            await pg.evaluate("hide()"); await pg.wait_for_timeout(500)
            # le raccourci de la bulle
            await pg.evaluate("appUrl('copilote://reponse?c=cJ')"); await pg.wait_for_timeout(700)
            r["raccourci"] = await pg.evaluate("[$('repSh').classList.contains('show'), /c=cJ/.test($('repIf').src), /tache=1/.test($('repIf').src)]")
            await pg.evaluate("hide()"); await pg.wait_for_timeout(500)
            # lot 59 : « aide-moi » → la conversation de Nestor, le majordome, le fil en contexte, un message court à l'écran
            await pg.evaluate("repOuvre(REP.convs.find(c => c.id === 'cJ'), null)"); await pg.wait_for_timeout(1200)
            f2 = [x for x in pg.frames if "bulle.html" in x.url][0]
            await f2.evaluate("document.getElementById('tx').value = 'je demande combien ?'; document.getElementById('aide').click()"); await pg.wait_for_timeout(1500)
            r["aide"] = await pg.evaluate("(() => { const u = JV.view.filter(v => v.r === 'u').slice(-1)[0] || {}; const m = JV.msgs.filter(x => x.role === 'user').slice(-1)[0] || {}; const c = typeof m.content === 'string' ? m.content : JSON.stringify(m.content); return [u.t, /Le fil, du plus ancien/.test(c), /gâteau préféré/.test(c), CFG.jvAiguille !== false, $('conv').classList.contains('show')]; })()")
            await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
            # à la voix : brouillon d'abord, envoi seulement avec le même texte relu
            n0 = await pg.evaluate("__calls.filter(c => c[0] === 'repondre').length")
            v1 = await pg.evaluate("JV_LOCAL.repondre_message({ a: 'Julie', texte: 'J\\'arrive à 19 h' })")
            v2 = await pg.evaluate("JV_LOCAL.repondre_message({ a: 'Julie', texte: 'J\\'arrive à 20 h', envoyer: true })")
            v3 = await pg.evaluate("JV_LOCAL.repondre_message({ a: 'Julie', texte: 'J\\'arrive à 20 h', envoyer: true })")
            v4 = await pg.evaluate("JV_LOCAL.repondre_message({ a: 'Marc', texte: 'ok', envoyer: false })")
            v5 = await pg.evaluate("JV_LOCAL.repondre_message({ a: 'Paul', texte: 'ok' })")
            r["voix"] = {"brouillon": v1.get("brouillon"), "change_puis_envoi": [bool(v2.get("brouillon")), v3.get("envoye")], "marc": "info" in v4, "inconnu": "info" in v5,
                         "envois": await pg.evaluate(f"__calls.filter(c => c[0] === 'repondre').slice({n0}).map(c => c[2])")}
            r["consigne_systeme"] = await pg.evaluate("/repondre_message/.test(jvSysEcoute())")
            # le réglage : bulles à autoriser
            await pg.evaluate("window.__permis = false; regPage('moi'); show('reg')"); await pg.wait_for_timeout(200)
            await pg.evaluate("repPeint()"); await pg.wait_for_timeout(300)
            r["reglage"] = await pg.evaluate("[$('repChk').checked, $('repAut').style.display !== 'none', $('repSt').textContent.slice(0, 40)]")
            await pg.evaluate("$('repAut').click()"); await pg.wait_for_timeout(100)
            await pg.evaluate("$('repChk').checked = false; $('repChk').onchange()"); await pg.wait_for_timeout(300)
            r["reglage_coupe"] = await pg.evaluate("JSON.stringify(__calls.filter(c => c[0] === 'bullesRegle' || c[0] === 'bullesReglage').slice(-2))")
            await pg.evaluate("hide()")
            # l'ancienne appli (native 33) : rien ne change
            await pg.evaluate("REP.nv = 33; render()"); await pg.wait_for_timeout(200)
            r["ancienne_appli"] = await pg.evaluate("document.querySelectorAll('.repf').length")
            r["theme_publie"] = await pg.evaluate("Object.keys(LS.get('copilote_theme', {}) || {}).join(',')")
            r["errors_index"] = errors[:6]

            # la bulle seule : NestorBulle (téléphone), mémoire partagée
            pb = await b.new_page(viewport={"width": 392, "height": 640}); err2 = []
            pb.on("pageerror", lambda e: err2.append(str(e)))
            await pb.route("**/*", route)
            await pb.add_init_script("""
              window.__nb = []; localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  key: 'sk-test', profile: 'Thomas Exemple', ciel: false }));
              localStorage.setItem('copilote_theme', JSON.stringify({ sheet: '#070d1f', fg: '#e4e8f2', mut: '#8a95ad', faint: '#141b30', nuit: true, t: Date.now() }));
              const now = Date.now();
              const F = { id: 'cJ', nom: 'Julie Martin', app: 'WhatsApp', g: false, peut: true, m: [ { t: now - 60e3, moi: false, de: 'Julie Martin', x: 'On dîne ensemble jeudi ?' } ] };
              window.NestorBulle = { fil: id => { __nb.push(['fil', id]); return JSON.stringify(F); }, envoyer: (id, t) => { __nb.push(['envoyer', id, t]); F.m.push({ t: Date.now(), moi: true, x: t, nestor: true }); return JSON.stringify({ ok: true, t: Date.now() }); },
                ouvrir: (id, t) => __nb.push(['ouvrir', id, t]), dicter: () => __nb.push(['dicter']), dicterFin: () => __nb.push(['dicterFin']), dicterAnnuler: () => __nb.push(['dicterAnnuler']), fermer: () => {}, natif: () => 36 };
            """)
            await pb.goto(f"http://127.0.0.1:{PORT}/bulle.html?h=bulle&c=cJ"); await pb.wait_for_timeout(1500)
            r["bulle"] = await pb.evaluate("[document.body.classList.contains('nuit'), getComputedStyle(document.querySelector('.grab')).display, document.querySelectorAll('.m.r').length, (document.querySelector('.dec') || {}).textContent, document.querySelectorAll('#sg button').length, document.getElementById('tache').hidden, document.getElementById('av').textContent]")
            await pb.click("#mic"); await pb.wait_for_timeout(200)
            await pb.evaluate("bulleDictee({ type: 'niveau', rms: 6 }); bulleDictee({ type: 'final', text: 'oui avec plaisir' }); bulleDictee({ type: 'end' })"); await pb.wait_for_timeout(200)
            r["bulle_dictee"] = [await pb.evaluate("__nb.filter(c => c[0] === 'dicter').length"), await pb.evaluate("document.getElementById('tx').value")]
            await pb.click("#mic"); await pb.wait_for_timeout(1500)
            r["bulle_envoi"] = [await pb.evaluate("JSON.stringify(__nb.filter(c => c[0] === 'envoyer'))"), await pb.evaluate("(document.querySelector('.ok') || {}).textContent")]
            await pb.wait_for_timeout(500)
            if not await pb.evaluate("document.getElementById('prop').hidden"):
                await pb.click("#propOui"); await pb.wait_for_timeout(200)
            r["bulle_note_en_attente"] = await pb.evaluate("(JSON.parse(localStorage.getItem('copilote_rep_notes') || '[]')[0] || {}).titre || null")
            r["api_appels"] = API["n"]
            r["errors_bulle"] = err2[:6]
            await b.close()
    finally:
        srv.terminate()
    print(json.dumps(r, ensure_ascii=False, indent=1))
asyncio.run(main())

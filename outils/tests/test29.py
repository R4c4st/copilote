import asyncio, json
from playwright.async_api import async_playwright
# Lot 50 : les écouteurs ne restent pas en mode appel — rendus dès que sa phrase est captée, rouverts pour répondre à une question de Nestor, toujours rendus à la fin
INIT = """
window.__calls=[]; window.__native=33; window.__acces=true;
const now = Date.now(), h = 3600e3;
window.__items = [
  { at: now - 30*h, pkg: 'com.apple.android.music', app: 'Apple Music', t: 'Bohemian Rhapsody', a: 'Queen', al: 'A Night at the Opera', d: 354000 },
  { at: now - 20*h, pkg: 'com.apple.android.music', app: 'Apple Music', t: 'Don\\'t Stop Me Now', a: 'Queen', al: 'Jazz', d: 209000 },
  { at: now - 10*h, pkg: 'com.apple.android.music', app: 'Apple Music', t: 'Hotel California', a: 'Eagles', al: 'Hotel California', d: 391000 },
  { at: now - 5*h, pkg: 'au.com.shiftyjelly.pocketcasts', app: 'Pocket Casts', t: 'Le swing parfait', a: 'Golf Pod', al: '', d: 2400000 },
  { at: now - 2*h, pkg: 'com.spotify.music', app: 'Spotify', t: 'Épisode 12 : la sécurité des accès', a: 'Tech & Sûreté', al: '', d: 3100000 },
  { at: now - 1*h, pkg: 'com.google.android.youtube', app: 'YouTube', t: 'Driver : 3 exercices d\\'alignement', a: 'Golf Coach', al: '', d: 600000 }
];
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: window.__native, sdk: 34 });
  if (k === 'micCasque') return async a => { __calls.push(['micCasque', !!(a && a.on)]); return { ok: true }; };
  if (k === 'ecoute') return async a => { __calls.push(['ecoute', a]); return { ok: true, notifAccess: window.__acces }; };
  if (k === 'ecoutes') return async a => { __calls.push(['ecoutes', a]); const L = window.__items; if (a && a.vider !== false) window.__items = []; return { items: L }; };
  return async () => ({});
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false}));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route)
        await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        mic = "__calls.filter(c => c[0] === 'micCasque').map(c => c[1] ? 'on' : 'off')"
        r = {}
        # sa phrase est captée (plus d'écoute) pendant que Nestor réfléchit : les écouteurs sont rendus tout de suite, l'échange continue
        await pg.evaluate("""(() => { __calls.length = 0; listening = false; JV.busy = true; window.__a = JV_ASSIST = { verrou: false, t0: Date.now(), mic: true, micOuvert: true, vues: JV.view.length }; jvAssistSuivi(__a); })()""")
        await pg.wait_for_timeout(1600)
        r["rendu_apres_sa_phrase"] = [await pg.evaluate(mic), await pg.evaluate("[__a.micOuvert, JV_ASSIST === __a]")]
        # Nestor pose une question : le micro des écouteurs se rouvre avant l'écoute
        await pg.evaluate("__calls.length = 0; jvSuiteEcoute(null)")
        r["rouvert_pour_la_question"] = [await pg.evaluate(mic), await pg.evaluate("!!__a.ouvrant")]
        await pg.wait_for_timeout(900)
        r["ouverture_finie"] = await pg.evaluate("[__a.ouvrant, __a.micOuvert]")
        # fin de l'échange : rendus
        await pg.evaluate("__calls.length = 0; JV.busy = false; listening = false; try { stopListen(); } catch (e) {}")
        await pg.wait_for_timeout(4500)
        r["fin"] = [await pg.evaluate(mic), await pg.evaluate("JV_ASSIST")]
        r["errors"] = errors[:5]   # avant l'incident simulé (qui en produit exprès)
        # un incident pendant l'échange : la fin passe quand même
        await pg.evaluate("""(() => { __calls.length = 0; window.__ring = $('ring'); window.__rp = __ring.parentNode; window.__rn = __ring.nextSibling; __ring.remove(); listening = false; JV.busy = false; window.__b = JV_ASSIST = { verrou: false, t0: Date.now(), mic: true, micOuvert: true, vues: JV.view.length }; jvAssistSuivi(__b); })()""")
        await pg.wait_for_timeout(1500)
        r["incident"] = [await pg.evaluate(mic), await pg.evaluate("JV_ASSIST")]
        await pg.evaluate("__rp.insertBefore(__ring, __rn)")
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

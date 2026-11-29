import asyncio, json, time
from playwright.async_api import async_playwright
# Lot 49 : ce qu'il écoute — relevé natif (notifications de lecture), rangé dans l'appli, outil mes_ecoutes pour Nestor, réglage page Moi
INIT = """
window.__calls=[]; window.__native=32; window.__acces=true;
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
        r = {}
        await pg.evaluate("jvEcouteSync()"); await pg.wait_for_timeout(300)
        r["releve_active"] = await pg.evaluate("__calls.filter(c => c[0] === 'ecoute').slice(-1)[0][1]")
        r["range"] = await pg.evaluate("[jvEcoutes().length, jvEcoutes().map(e => e.k).join(' '), window.__items.length]")
        b30 = await pg.evaluate("jvEcouteBilan(30, 'tout')")
        r["bilan"] = {"artistes": b30.get("artistes"), "emissions": b30.get("emissions"), "videos": b30.get("videos_vues"), "applis": b30.get("applis")}
        r["podcast_seul"] = await pg.evaluate("Object.keys(jvEcouteBilan(30, 'podcast'))")
        r["rien"] = await pg.evaluate("jvEcouteBilan(30, 'vidéo') && jvEcouteBilan(1, 'musique')")
        # l'outil et la consigne, dans l'appli Android
        r["outil"] = await pg.evaluate("[jvOutils().some(t => t.name === 'mes_ecoutes'), typeof JV_LOCAL.mes_ecoutes, jvSys().includes('Ses écoutes')]")
        r["outil_resultat"] = await pg.evaluate("Object.keys(JV_LOCAL.mes_ecoutes({ jours: 7, type: 'musique' }))")
        # le réglage, page Moi
        await pg.evaluate("document.querySelector('#mSet').click()"); await pg.wait_for_timeout(500)
        await pg.evaluate("document.querySelector('#regHome button[data-p=moi]').click()"); await pg.wait_for_timeout(700)
        r["reglage"] = await pg.evaluate("[$('ecouteChk').checked, $('ecouteSt').textContent]")
        # coupé : plus d'outil, le natif est prévenu
        await pg.evaluate("$('ecouteChk').checked = false; $('ecouteChk').onchange()"); await pg.wait_for_timeout(500)
        r["coupe"] = await pg.evaluate("[__calls.filter(c => c[0] === 'ecoute').slice(-1)[0][1].on, jvOutils().some(t => t.name === 'mes_ecoutes'), jvSys().includes('Ses écoutes'), $('ecouteSt').textContent]")
        await pg.evaluate("$('ecouteChk').checked = true; $('ecouteChk').onchange()"); await pg.wait_for_timeout(500)
        # effacer
        await pg.evaluate("$('ecouteVide').click()"); await pg.wait_for_timeout(400)
        r["efface"] = await pg.evaluate("[jvEcoutes().length, $('ecouteSt').textContent]")
        # une appli Android trop ancienne : on le dit
        await pg.evaluate("window.__native = 31; jvEcoutePeint()"); await pg.wait_for_timeout(400)
        r["vieille_appli"] = await pg.evaluate("$('ecouteSt').textContent")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

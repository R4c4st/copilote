import asyncio, json
from playwright.async_api import async_playwright
# Lot 51 : la réduction de bruit — fin de phrase relative à l'ambiance et à sa voix (comparée à l'ancien seuil plafonné),
# micro des écouteurs dans l'appli, consigne bruit, bruit au chrono, au fil et au rapport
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
SIM = """(scen => {
  // horloge simulée, trames de ~85 ms comme le micro
  let t = 1e12; const D = Date.now; Date.now = () => t;
  let g = 7; const A = () => { g = (g * 16807) % 2147483647; return g / 2147483647; };
  const trames = [];
  const bruit = () => scen.amb * (0.7 + A() * 0.6) + (A() < scen.pic ? scen.picNiv * (0.8 + A() * 0.4) : 0);
  for (let i = 0; i < 8; i++) trames.push(bruit());                                  // avant qu'il parle
  for (let i = 0; i < 36; i++) { if (scen.pause && i === 18) for (let k = 0; k < scen.pause; k++) trames.push(bruit()); trames.push(scen.voix * (A() < .15 ? .35 : (0.8 + A() * 0.4)) + bruit() * .5); }   // ~3 s de phrase (avec une hésitation au milieu si demandé)
  for (let i = 0; i < 400; i++) trames.push(bruit());                                // il s'est tu
  const finPhrase = (8 + 36 + (scen.pause || 0)) * 85;
  // le nouveau calcul (lot 51)
  const V = { t0: t, max: 0, loud: 0, spoke: false, lastLoud: t };
  let fin = null;
  trames.forEach((v, i) => { t = 1e12 + i * 85; levelTick(V, v, v); if (fin == null && V.spoke && (t - V.lastLoud > 1500 || t - (V.lastFort || V.t0) > 3000)) fin = i * 85; });
  // l'ancien calcul (seuil plafonné)
  let floor = .006, loud = 0, spoke = false, last = 1e12, fin0 = null;
  trames.forEach((v, i) => { const n = 1e12 + i * 85; if (v < floor) floor = floor * .6 + v * .4; else floor = Math.min(.03, floor * .995 + v * .005); const thr = Math.max(.014, floor * 3); if (v > thr) { loud++; last = n; if (loud >= 2) spoke = true; } if (fin0 == null && spoke && n - last > 1500) fin0 = i * 85; });
  Date.now = D;
  const s = x => x == null ? "jamais (plafond de 2 min)" : ((x - finPhrase) / 1000).toFixed(1) + " s après sa phrase";
  return { nouveau: s(fin), ancien: s(fin0), bruit_db: jvBruitDb(V) };
})"""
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
        # la fin de phrase : chez lui, dans un magasin, dans la rue
        r["calme"] = await pg.evaluate(SIM + "({ amb: .003, pic: 0, picNiv: 0, voix: .10 })")
        r["magasin_musique"] = await pg.evaluate(SIM + "({ amb: .045, pic: .25, picNiv: .06, voix: .14 })")
        r["rue_tres_bruyante"] = await pg.evaluate(SIM + "({ amb: .07, pic: .3, picNiv: .08, voix: .2 })")
        r["magasin_voix_faible"] = await pg.evaluate(SIM + "({ amb: .045, pic: .25, picNiv: .06, voix: .09 })")
        r["hesitation_magasin"] = await pg.evaluate(SIM + "({ amb: .045, pic: .25, picNiv: .06, voix: .14, pause: 11 })")
        r["hesitation_calme"] = await pg.evaluate(SIM + "({ amb: .003, pic: 0, picNiv: 0, voix: .10, pause: 11 })")
        r["voix_douce_chez_lui"] = await pg.evaluate(SIM + "({ amb: .004, pic: .05, picNiv: .01, voix: .03 })")
        # le micro des écouteurs dans l'appli
        r["casque_ouvert"] = await pg.evaluate("(async () => { __calls.length = 0; const c = await jvCasqueOuvre(); jvCasqueRend(c); return [c, __calls.filter(x => x[0] === 'micCasque').map(x => x[1] ? 'on' : 'off')]; })()")
        r["casque_pas_pendant_ecran_eteint"] = await pg.evaluate("(async () => { __calls.length = 0; JV_ASSIST = { t0: Date.now() }; const c = await jvCasqueOuvre(); JV_ASSIST = null; return [c, __calls.length]; })()")
        r["casque_coupe_au_reglage"] = await pg.evaluate("(async () => { __calls.length = 0; CFG.casqueMic = false; const c = await jvCasqueOuvre(); CFG.casqueMic = true; return [c, __calls.length]; })()")
        r["reglage"] = await pg.evaluate("[!!$('casqueChk'), $('casqueChk').checked]")
        # la consigne, le fil quand la dictée était bruyante
        r["consigne"] = await pg.evaluate("jvSys().includes('pose une seule question courte')")
        r["fil_bruyant"] = await pg.evaluate("(() => { JV_BRUIT = { db: -26, at: Date.now() }; const a = jvFil([{ role: 'user', content: 'note du pain' }], 0); JV_BRUIT = { db: -55, at: Date.now() }; const b = jvFil([{ role: 'user', content: 'note du pain' }], 0); JV_BRUIT = null; return [a.includes('endroit bruyant'), b.includes('endroit bruyant')]; })()")
        # le rapport : les dictées par niveau de bruit
        await pg.evaluate("(() => { const L = LS.get('copilote_chrono', []); const n = Date.now(); [[-55, 3.1, 6.5], [-50, 3.0, 6.0], [-38, 3.4, 7.0], [-27, 4.0, 8.0], [-24, 4.4, 9.1]].forEach(([br, ec, pe], i) => L.push({ id: n - i * 1000, at: n - i * 60000, premier: 2, total: 3, ec, pe, br, ag: 'majordome', ok: true, v: TEMPO_BUILD })); LS.set('copilote_chrono', L); })()")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport"] = [l for l in rap.split("\n") if "bruit pendant" in l or l.startswith("  calme") or l.startswith("  moyen") or l.startswith("  bruyant")]
        await b.close()
        # la vraie captation, avec un micro simulé : filtre de voix sur l'enregistrement, mesure dans la bande de la voix
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox", "--use-fake-ui-for-media-stream", "--use-fake-device-for-media-stream", "--autoplay-policy=no-user-gesture-required"])
        ctx = await b.new_context(permissions=["microphone"]); pg = await ctx.new_page()
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.route("**/*", route)
        await pg.add_init_script("localStorage.setItem('zap_cfg', JSON.stringify({key:'sk-test', cvFlux:false, vSay:'0', jvParle:false, vMode:'voxtral', mkey:'m'.repeat(32), silence: 0}));")
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("startListen({})"); await pg.wait_for_timeout(2500)
        r["vraie_captation"] = await pg.evaluate("VOICE ? { filtre: !!VOICE.filtre, mesure_voix: !!VOICE.an, ambiance: VOICE.amb != null, morceaux: VOICE.chunks.length > 0, wav: VOICE.pcmLen > 0 } : null")
        r["enregistrement"] = await pg.evaluate("(async () => { const x = await stopRec(); return x ? x.blob && x.blob.size > 1000 && x.pcmLen > 0 : null; })()")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

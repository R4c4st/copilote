# 13/12/2026 (v186) : le réveil prend l'heure dite, quelle que soit l'écriture de la dictée (« 6:06 », « six heures six »),
# jamais le « demain matin = 9 h » des tâches ; « à 6h06 et à 6h12 » pose deux réveils. Téléphone simulé, aucun réseau réel.
import json
from playwright.sync_api import sync_playwright
INIT = """window.__appels = [];
const fake = nom => new Proxy({}, { get: (o, m) => (m === 'then' ? undefined : async a => { window.__appels.push([m, a || {}]); return m === 'info' ? { native: 50 } : {}; }) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: { TempoNative: fake('TN'), LocalNotifications: fake('LN'), App: fake('App') } };"""
CAS = {"deux_points": ("Nestor, mets un réveil demain matin à 6:06.", [[6, 6]]),
       "en_lettres": ("Nestor, réveille-moi demain matin à six heures six.", [[6, 6]]),
       "deux_reveils": ("Mets-moi un réveil demain matin à 6h06 et à 6h12.", [[6, 6], [6, 12]]),
       "et_quart": ("Mets un réveil à sept heures et quart.", [[7, 15]]),
       "du_soir": ("Mets un réveil à 6 heures du soir.", [[18, 0]]),
       "sans_heure": ("Nestor, mets un réveil demain matin.", []),
       "achat": ("Acheter un réveil pour Martin.", [])}
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script(INIT + "localStorage.setItem('copilote_info20','1');")
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate("() => { jvAuCercle = async () => {}; }")
    for k, (t, att) in CAS.items():
        pg.evaluate("() => { window.__appels = [] }")
        pg.evaluate("t => capture(t, 'voix')", t); pg.wait_for_timeout(1200)
        vu = pg.evaluate("() => window.__appels.filter(a => a[0] === 'setAlarm').map(a => [a[1].hour, a[1].minute])")
        r[k] = vu == att
        if vu != att: r[k + "_vu"] = vu
    r["errors"] = errs + [k for k, v in r.items() if v is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

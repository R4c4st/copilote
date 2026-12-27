# la ville, réglage privé : sans ville (rien d'inventé) puis avec ville — tout est simulé, données fictives
import json
from playwright.sync_api import sync_playwright
INIT = """if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: '', vSay: '0', jvParle: false }));"""
appels = []
def route(r):
    u = r.request.url
    if u.startswith("http://127.0.0.1"): return r.continue_()
    appels.append(u)
    if "geocoding-api" in u: body = {"results": [{"latitude": 45.0, "longitude": 3.0, "name": "Villeneuve", "country_code": "FR"}]}
    elif "api.open-meteo.com" in u: body = {"hourly": {"time": ["2026-01-05T12:00"], "temperature_2m": [5], "precipitation_probability": [0], "precipitation": [0], "weather_code": [0], "wind_speed_10m": [3]}}
    else: body = {}
    return r.fulfill(status=200, content_type="application/json", body=json.dumps(body))
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 412, "height": 900}); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    geo = lambda: [u for u in appels if "open-meteo" in u]
    # sans ville
    ok("pas de centre", ev("jvVille() === '' && jvCentre() === null"))
    v = ev("[nuitAuto(new Date(2026, 5, 21, 12)), nuitAuto(new Date(2026, 5, 21, 23)), nuitAuto(new Date(2026, 0, 5, 6))]"); ok("nuit à heures fixes", v == [False, True, True], v)
    ev("() => { openReglages('appli'); }"); pg.wait_for_timeout(500); ev("nuitPeint()")
    v = ev("$('nuitSt').textContent"); ok("texte de la nuit", "21 h" in v or "soleil" not in v, v)
    ev("hide()"); appels.clear()
    v = ev("JV_LOCAL.meteo({})"); ok("météo : il demande la ville", "ville inconnue" in v.get("erreur", "") and not geo(), v)
    ev("() => { CFG.jvMeteo = true; return jvBriefPrep(); }"); ok("brief sans lieu : aucune requête", not geo(), geo())
    ok("consigne sans ville", ev("jvSys().includes('Tu ne la connais pas')"))
    ev("() => { window.busData = async () => ({ jours: { '2030-01-07': 1 }, arrets: [['Arrêt Test', 45, 3]] }); window.jvMonArret = () => 'Arrêt Test'; }")
    v = ev("jvSortiePlan({ due: '2030-01-07', time: '10:00' })"); ok("bus « en ville » sans ville", v.get("err") == "ville", v)
    # avec ville, saisie dans les réglages
    ev("() => openReglages('moi')"); pg.wait_for_timeout(500)
    ev("() => { $('sVille').value = 'Villeneuve'; hide(); }"); pg.wait_for_timeout(800)
    v = ev("jvCentre()"); ok("ville située", v and v["lat"] == 45.0, v)
    ok("gardée sur le téléphone", ev("JSON.parse(localStorage.getItem('zap_cfg')).ville") == "Villeneuve")
    ok("consigne avec ville", ev("jvSys().includes('Villeneuve : ')"))
    v = ev("JV_LOCAL.meteo({ date: '2026-01-05' })"); ok("météo de sa ville", v.get("lieu") == "Villeneuve", v)
    v = ev("nuitLieu().lat"); ok("nuit sur la ville", v == 45.0, v)
    ev("nuitPeint()"); v = ev("$('nuitSt').textContent"); ok("texte : à Villeneuve", "Villeneuve" in v or "Le ciel" in v or "claire" in v, v)
    # la maison reste prioritaire
    ev("() => { MEM.items.set('m', { id: 'm', t: 'Maison', g: { type: 'maison', nom: 'Maison', lat: 44, lon: 2 } }); }")
    v = ev("nuitLieu().lat"); ok("maison d'abord", v == 44, v)
    ev("() => openReglages('moi')"); pg.wait_for_timeout(500); ev("() => { $('sVille').value = ''; hide(); MEM.items.delete('m'); }")
    ok("ville effacée", ev("jvCentre() === null && nuitLieu() === null"))
    print(json.dumps({"rates": rate, "errors": errs}, ensure_ascii=False, indent=1)); b.close()

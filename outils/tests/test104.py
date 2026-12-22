# lot 104 Lumières : curseurs de luminosité, couleurs, ambiances, « bonne nuit » progressif, lampe éteinte allumée selon l'heure — Home Assistant simulé, données fictives
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8766
# ambiances enregistrées (format : nom → { entité : {on, bri, rgb|k} }), semées au démarrage
AMBS = {"cinema": {"light.lampe_salon": {"on": True, "bri": 20, "k": 2200}, "light.lampe_tv_gauche": {"on": True, "bri": 50, "rgb": [70, 60, 200]}},
        "travail": {"light.lampe_salon": {"on": True, "bri": 255, "k": 5000}, "light.lampe_tv_gauche": {"on": False}}}
AMB_SEED = "localStorage.setItem('copilote_ambiances', '" + json.dumps(AMBS) + "');"
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_tv_gauche": "on", "light.lampe_salon": "on", "light.lampe_couloir": "off", "switch.prise_fictive": "on",
     "media_player.apple_tv": "playing", "remote.apple_tv": "on", "media_player.homepod_salon": "playing"}
ATTR = {"light.lampe_tv_gauche": {"friendly_name": "Lampe TV gauche", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.lampe_salon": {"friendly_name": "Lampe salon", "brightness": 255, "supported_color_modes": ["hs"], "rgb_color": [255, 200, 100]},
        "light.lampe_couloir": {"friendly_name": "Lampe couloir", "supported_color_modes": ["color_temp"]},
        "switch.prise_fictive": {"friendly_name": "Prise fictive"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Canal+", "source_list": ["Netflix"]},
        "remote.apple_tv": {"friendly_name": "Apple TV"},
        "media_player.homepod_salon": {"friendly_name": "HomePod salon"}}
appels = []
def ha_de(est):
    def ha(route):
        u = route.request.url; m = route.request.method; d = route.request.post_data or ""
        if u.endswith("/api/states"):
            body = [{"entity_id": k, "state": v, "attributes": ATTR.get(k, {"friendly_name": k}), "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in est.items()]
        elif "/api/states/" in u and m == "GET":
            eid = u.split("/api/states/")[1]
            if eid not in est: return route.fulfill(status=404, body="", headers={"access-control-allow-origin": "*"})
            body = {"entity_id": eid, "state": est[eid], "attributes": ATTR.get(eid, {})}
        elif u.endswith("/api/template"):
            body = {"p": [], "c": "entree-fictive"}
        elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + d); body = []
        else: body = {}
        route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*"})
    return ha
LISTE = [{"e": "light.lampe_tv_gauche", "n": "Lampe TV gauche", "p": "salon", "a": ["onoff"], "c": 0},
         {"e": "light.lampe_salon", "n": "Lampe salon", "p": "salon", "a": ["onoff"], "c": 0},
         {"e": "light.lampe_couloir", "n": "Lampe couloir", "p": "", "a": ["onoff"], "c": 0},
         {"e": "switch.prise_fictive", "n": "Prise fictive", "p": "", "a": ["onoff"], "c": 0},
         {"e": "media_player.apple_tv", "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0},
         {"e": "media_player.homepod_salon", "n": "HomePod salon", "p": "", "a": ["lecture", "volume"], "c": 0}]
MISE_EN_PLACE = """async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
  const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
  MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }"""
def nouvelle_page(b, est, errs):
    pg = b.new_page(viewport={"width": 1112, "height": 834})
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha_de(est)); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"'); " + AMB_SEED))
    pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(800)
    return pg
def ouvre_lampes(pg):
    pg.evaluate("document.querySelector('.mnTuile[data-p=lampes]').click()"); pg.wait_for_timeout(800)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    pg = nouvelle_page(b, E, errs)
    def s1():   # curseurs pour les lampes allumées, sélecteur de couleur pour celles qui en ont
        ouvre_lampes(pg)
        r = pg.locator(".mnPan input[type=range][data-a=lum]").count(); c = pg.locator(".mnPan input[type=color][data-a=couleur][data-v='light.lampe_salon']").count()
        g = pg.locator(".mnPan input[type=color][data-v='*']").count(); assert r == 2 and c == 1 and g == 1, (r, c, g)
        assert pg.locator(".mnPan input[type=color][data-v='light.lampe_tv_gauche']").count() == 0
    def s2():   # cinéma : luminosité + couleur (salon) ou rgb (TV), jamais la prise
        del appels[:]; pg.click(".mnPan [data-a=ambiance][data-v=cinema]"); pg.wait_for_timeout(600)
        t = [a for a in appels if a.startswith("light/turn_on")]
        assert any('"entity_id":"light.lampe_salon"' in a and '"brightness":20' in a and '"color_temp_kelvin":2200' in a for a in t), appels
        assert any('"entity_id":"light.lampe_tv_gauche"' in a and '"brightness":50' in a and '"rgb_color":[70,60,200]' in a for a in t), appels
        assert not any("switch/" in a for a in appels), appels
    def s3():   # travail : la lampe TV s'éteint
        del appels[:]; pg.click(".mnPan [data-a=ambiance][data-v=travail]"); pg.wait_for_timeout(600)
        assert any(a.startswith("light/turn_off") and '"light.lampe_tv_gauche"' in a for a in appels), appels
        assert any(a.startswith("light/turn_on") and '"color_temp_kelvin":5000' in a for a in appels), appels
    def s4():   # curseur : envoie brightness_pct au changement
        del appels[:]; pg.evaluate("""(() => { const el = document.querySelector(".mnPan input[type=range][data-v='light.lampe_salon']"); el.value = 40; el.dispatchEvent(new Event('change', {bubbles: true})); })()""")
        pg.wait_for_timeout(600)
        assert any(a.startswith("light/turn_on") and '"entity_id":"light.lampe_salon"' in a and '"brightness_pct":40' in a for a in appels), appels
    def s5():   # couleur : rgb_color en RVB
        del appels[:]; pg.evaluate("""(() => { const el = document.querySelector(".mnPan input[type=color][data-v='light.lampe_salon']"); el.value = '#ff0000'; el.dispatchEvent(new Event('change', {bubbles: true})); })()""")
        pg.wait_for_timeout(600)
        assert any(a.startswith("light/turn_on") and '"rgb_color":[255,0,0]' in a and '"transition":1' in a for a in appels), appels
    def s6():   # bonne nuit : extinction progressive des lampes
        del appels[:]; pg.click(".mnPan [data-a=bonneNuit]"); pg.wait_for_timeout(800)
        assert any(a.startswith("light/turn_off") and '"entity_id":"all"' in a and '"transition":30' in a for a in appels), appels
        assert not any(a.startswith("switch/turn_off") and "transition" in a for a in appels), appels
    def s7():   # lampe éteinte : allumée avec une température selon l'heure
        del appels[:]; pg.evaluate("document.querySelector(\".mnPan button[data-a=lampe][data-v='light.lampe_couloir']\").click()"); pg.wait_for_timeout(600)
        assert any(a.startswith("light/turn_on") and '"entity_id":"light.lampe_couloir"' in a and "color_temp_kelvin" in a for a in appels), appels
    for nom, fn in [("1 curseurs et couleurs", s1), ("2 cinéma", s2), ("3 travail", s3), ("4 curseur luminosité", s4), ("5 couleur", s5), ("6 bonne nuit", s6), ("7 lampe éteinte", s7)]:
        essai(nom, fn)
    pg.close()
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

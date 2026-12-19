# lot 106 Lumières : régler des lampes, enregistrer comme Cinéma, changer les lampes, appliquer Cinéma ; ambiance non enregistrée grisée ; effacer — Home Assistant simulé, données fictives
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8768
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_tv_gauche": "on", "light.lampe_salon": "on", "light.lampe_couloir": "off", "switch.prise_fictive": "on",
     "media_player.apple_tv": "off", "remote.apple_tv": "on", "media_player.homepod_salon": "playing"}
ATTR = {"light.lampe_tv_gauche": {"friendly_name": "Lampe TV gauche", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.lampe_salon": {"friendly_name": "Lampe salon", "brightness": 255, "supported_color_modes": ["hs"], "color_mode": "hs", "rgb_color": [255, 200, 100]},
        "light.lampe_couloir": {"friendly_name": "Lampe couloir", "brightness": 200, "supported_color_modes": ["color_temp"], "color_mode": "color_temp", "color_temp_kelvin": 3000},
        "switch.prise_fictive": {"friendly_name": "Prise fictive"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Netflix", "source_list": ["Netflix"]},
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
def nouvelle_page(b, errs):
    pg = b.new_page(viewport={"width": 1112, "height": 834})
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha_de(E)); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"');"))
    pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(800)
    return pg
def ouvre_lampes(pg):   # ouvre la fenêtre Lumières si elle n'est pas déjà ouverte (le tuile la fermerait sinon)
    pg.evaluate("if (!document.querySelector('.mnPan.on')) document.querySelector('.mnTuile[data-p=lampes]').click()"); pg.wait_for_timeout(800)
def lit(pg):
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(700)
def clic(pg, sel):
    pg.evaluate("(s) => document.querySelector(s).click()", sel); pg.wait_for_timeout(600)
def sauvegarde(pg):
    return json.loads(pg.evaluate("localStorage.getItem('copilote_ambiances') || '{}'"))
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    pg = nouvelle_page(b, errs)
    def s1():   # ambiance jamais enregistrée : grisée ; la toucher ne change rien et affiche un message
        ouvre_lampes(pg)
        assert pg.locator(".mnPan button[data-a=ambiance][data-v=cinema].vide").count() == 1
        del appels[:]
        clic(pg, ".mnPan button[data-a=ambiance][data-v=cinema]")
        assert "pas encore réglée" in pg.content(), "message absent"
        assert not any(a.startswith("light/") for a in appels), appels
    def s2():   # réglages sur les lampes, puis « Enregistrer comme ambiance » → Cinéma
        E["light.lampe_salon"] = "on"
        ATTR["light.lampe_salon"].update({"brightness": 128, "rgb_color": [255, 0, 0]})
        ATTR["light.lampe_tv_gauche"]["brightness"] = 60
        ATTR["light.lampe_couloir"].update({"brightness": 200, "color_temp_kelvin": 3000})
        E["light.lampe_couloir"] = "on"
        lit(pg); ouvre_lampes(pg)
        clic(pg, ".mnPan button[data-a=ambSave]")
        assert pg.locator(".mnPan button[data-a=ambEnr][data-v=cinema]").count() == 1
        clic(pg, ".mnPan button[data-a=ambEnr][data-v=cinema]")
        s = sauvegarde(pg).get("cinema", {})
        assert s.get("light.lampe_salon") == {"on": True, "bri": 128, "rgb": [255, 0, 0]}, s
        assert s.get("light.lampe_tv_gauche") == {"on": True, "bri": 60}, s
        assert s.get("light.lampe_couloir") == {"on": True, "bri": 200, "k": 3000}, s
        assert "light.lampe_couloir" in s and "switch.prise_fictive" not in s, s
    def s3():   # on change les lampes, puis on applique Cinéma : les valeurs enregistrées reviennent
        ATTR["light.lampe_salon"].update({"brightness": 30, "rgb_color": [0, 0, 255]})
        ATTR["light.lampe_tv_gauche"]["brightness"] = 10
        E["light.lampe_couloir"] = "off"
        lit(pg); ouvre_lampes(pg)
        assert pg.locator(".mnPan button[data-a=ambiance][data-v=cinema]:not(.vide)").count() == 1
        del appels[:]
        clic(pg, ".mnPan button[data-a=ambiance][data-v=cinema]")
        t = [a for a in appels if a.startswith("light/turn_on")]
        assert any('"entity_id":"light.lampe_salon"' in a and '"brightness":128' in a and '"rgb_color":[255,0,0]' in a for a in t), appels
        assert any('"entity_id":"light.lampe_tv_gauche"' in a and '"brightness":60' in a for a in t), appels
        assert any('"entity_id":"light.lampe_couloir"' in a and '"brightness":200' in a and '"color_temp_kelvin":3000' in a for a in t), appels
        assert not any("switch/" in a for a in appels), appels
    def s4():   # une ambiance non enregistrée (Travail) reste grisée après cela
        ouvre_lampes(pg)
        assert pg.locator(".mnPan button[data-a=ambiance][data-v=travail].vide").count() == 1
        assert pg.locator(".mnPan button[data-a=ambiance][data-v=cinema].vide").count() == 0
    def s5():   # effacer : Cinéma redevient grisée et disparaît de la sauvegarde
        clic(pg, ".mnPan button[data-a=ambDel][data-v=cinema]")
        assert "cinema" not in sauvegarde(pg), sauvegarde(pg)
        assert pg.locator(".mnPan button[data-a=ambiance][data-v=cinema].vide").count() == 1
    for nom, fn in [("1 non enregistrée grisée", s1), ("2 enregistrer comme Cinéma", s2), ("3 appliquer Cinéma", s3), ("4 Travail grisée", s4), ("5 effacer", s5)]:
        essai(nom, fn)
    pg.close()
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

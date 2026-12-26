# lot 107 Scènes dans Lumières : toutes les scene.* de Home Assistant, animée et vitesse (Hue) — Home Assistant simulé, données fictives
import json, os, sys
from datetime import datetime
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8769
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_tv_gauche": "on", "light.lampe_salon": "on", "light.lampe_couloir": "off", "switch.prise_fictive": "on",
     "media_player.apple_tv": "off", "remote.apple_tv": "on", "media_player.homepod_salon": "playing",
     "scene.sejour_cosy": "scening", "scene.sejour_detente": "scening", "scene.chambre_relax": "scening", "scene.sans_piece": "scening"}
ATTR = {"light.lampe_tv_gauche": {"friendly_name": "Lampe TV gauche", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.lampe_salon": {"friendly_name": "Lampe salon", "brightness": 255, "supported_color_modes": ["hs"], "color_mode": "hs", "rgb_color": [255, 200, 100]},
        "light.lampe_couloir": {"friendly_name": "Lampe couloir", "brightness": 200, "supported_color_modes": ["color_temp"], "color_mode": "color_temp", "color_temp_kelvin": 3000},
        "switch.prise_fictive": {"friendly_name": "Prise fictive"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Netflix", "source_list": ["Netflix"]},
        "remote.apple_tv": {"friendly_name": "Apple TV"},
        "media_player.homepod_salon": {"friendly_name": "HomePod salon"},
        "scene.sejour_cosy": {"friendly_name": "Séjour Cosy", "name": "Cosy", "group_name": "Séjour", "is_dynamic": False, "speed": 60},
        "scene.sejour_detente": {"friendly_name": "Séjour Détente", "name": "Détente", "group_name": "Séjour", "is_dynamic": True, "speed": 60},
        "scene.chambre_relax": {"friendly_name": "Chambre Relax", "name": "Relax", "group_name": "Chambre", "is_dynamic": False},
        "scene.sans_piece": {"friendly_name": "Sans pièce", "name": "Sans pièce"}}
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
    pg.clock.set_fixed_time(datetime(2026, 12, 19, 23, 0))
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
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    pg = nouvelle_page(b, errs)
    def scene_appels(): return [a for a in appels if a.startswith("hue/activate_scene")]
    def lsv(pg, cle):   # valeur du localStorage décodée (l'appli l'écrit en JSON)
        r = pg.evaluate("(c) => localStorage.getItem(c)", cle)
        return None if r is None else json.loads(r)
    def s1():   # toutes les scene.* visibles d'emblée, triées par nom, pièce ou non ; les indisponibles absentes
        ouvre_lampes(pg)
        noms = pg.locator(".mnPan button[data-a=scene]").all_inner_texts()
        assert noms == ["Cosy", "Détente", "Relax", "Sans pièce"], noms
        assert pg.locator(".mnPan input[data-a=sceneDyn]").is_checked(), "interrupteur animée absent ou décoché"
    def s2():   # toucher Détente : POST hue/activate_scene avec dynamic true et speed 60 ; chip surlignée ; ★ cinéma seulement sur elle ; le bouton replié affiche son nom
        del appels[:]
        clic(pg, ".mnPan button[data-a=scene][data-v='scene.sejour_detente']")
        t = scene_appels()
        assert t and '"entity_id":"scene.sejour_detente"' in t[0] and '"dynamic":true' in t[0] and '"speed":60' in t[0], appels
        assert lsv(pg, "copilote_scene_active") == "scene.sejour_detente", lsv(pg, "copilote_scene_active")
        assert pg.locator(".mnPan button[data-a=scene].on").count() == 1, "chip non surlignée"
    def s3():   # interrupteur animée OFF et vitesse 30 : dynamic false, speed 30
        pg.evaluate("(() => { const el = document.querySelector('.mnPan input[data-a=sceneDyn]'); el.checked = false; el.dispatchEvent(new Event('change', {bubbles: true})); })()")
        pg.evaluate("(() => { const el = document.querySelector('.mnPan input[data-a=sceneVit]'); el.value = 30; el.dispatchEvent(new Event('change', {bubbles: true})); })()")
        assert lsv(pg, "copilote_scene_dyn") is False and lsv(pg, "copilote_scene_vit") == 30, (lsv(pg, "copilote_scene_dyn"), lsv(pg, "copilote_scene_vit"))
        del appels[:]
        clic(pg, ".mnPan button[data-a=scene][data-v='scene.sejour_cosy']")
        t = scene_appels()
        assert t and '"entity_id":"scene.sejour_cosy"' in t[0] and '"dynamic":false' in t[0] and '"speed":30' in t[0], appels
    def s4():   # scène sans group_name : scene.turn_on ; nouvelle scène visible à la relecture, indisponible retirée
        del appels[:]
        clic(pg, ".mnPan button[data-a=scene][data-v='scene.sans_piece']")
        assert appels == ['scene/turn_on {"entity_id":"scene.sans_piece"}'], appels
        E["scene.nouvelle"] = "scening"; ATTR["scene.nouvelle"] = {"friendly_name": "Nouvelle"}; E["scene.chambre_relax"] = "unavailable"
        lit(pg); ouvre_lampes(pg)
        noms = pg.locator(".mnPan button[data-a=scene]").all_inner_texts()
        assert noms == ["Cosy", "Détente", "Nouvelle", "Sans pièce"], noms
    for nom, fn in [("1 liste des scènes", s1), ("2 toucher une scène", s2), ("3 animée off et vitesse", s3), ("4 scène HA, ajout et indisponible", s4)]:
        essai(nom, fn)
    pg.close()
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

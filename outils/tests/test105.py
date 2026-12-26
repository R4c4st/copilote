# lot 105 Lumières : pas de cinéma automatique (depuis la v213), bouton Absent, interrupteur pochette — Home Assistant simulé, données fictives
import json, os, sys
from datetime import datetime, timezone
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8767
NUIT = datetime(2026, 12, 19, 23, 0, tzinfo=timezone.utc)   # nuit (en France comme ailleurs)
def etat_de_depart():
    return {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
            "light.lampe_tv_gauche": "on", "light.lampe_salon": "on", "light.lampe_couloir": "off", "switch.prise_fictive": "on",
            "media_player.apple_tv": "playing", "remote.apple_tv": "on", "media_player.homepod_salon": "playing"}
ATTR = {"light.lampe_tv_gauche": {"friendly_name": "Lampe TV gauche", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.lampe_salon": {"friendly_name": "Lampe salon", "brightness": 255, "supported_color_modes": ["hs"], "rgb_color": [255, 200, 100]},
        "light.lampe_couloir": {"friendly_name": "Lampe couloir", "supported_color_modes": ["color_temp"]},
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
def nouvelle_page(b, est, errs):
    pg = b.new_page(viewport={"width": 1112, "height": 834})
    pg.clock.install(time=NUIT)
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha_de(est)); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"');"))
    pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(800)
    return pg
def ouvre_lampes(pg):
    pg.evaluate("document.querySelector('.mnTuile[data-p=lampes]').click()"); pg.wait_for_timeout(800)
def lit(pg):
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(700)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    def s1():   # plus de cinéma automatique : Netflix en lecture, pause, arrêt → aucune lampe touchée
        del appels[:]
        E1 = etat_de_depart(); pg = nouvelle_page(b, E1, errs)
        for etat in ("paused", "playing", "off"):
            E1["media_player.apple_tv"] = etat; lit(pg)
        assert not any(a.startswith(("light/", "hue/", "scene/")) for a in appels), appels
        pg.close()
    def s5():   # bouton Absent : tout s'éteint
        del appels[:]
        pg = nouvelle_page(b, etat_de_depart(), errs); ouvre_lampes(pg)
        del appels[:]
        pg.evaluate("document.querySelector(\".mnPan button[data-a=absent]\").click()"); pg.wait_for_timeout(800)
        assert any(a.startswith("light/turn_off") and '"entity_id":"all"' in a and '"transition":0' in a for a in appels), appels
        pg.close()
    def s6():   # interrupteur pochette : les lampes allumées (pas les prises ni les éteintes) prennent la couleur
        del appels[:]
        E6 = etat_de_depart(); E6["media_player.apple_tv"] = "paused"
        pg = nouvelle_page(b, E6, errs); ouvre_lampes(pg)
        pg.evaluate("window.__mnCouleur = () => [200, 30, 30]")
        pg.evaluate("document.querySelector(\".mnPan input[type=checkbox][data-a=pochette]\").click()"); pg.wait_for_timeout(300)
        del appels[:]
        lit(pg); pg.wait_for_timeout(3600)
        assert any(a.startswith("light/turn_on") and '"entity_id":"light.lampe_salon"' in a and '"rgb_color":[200,30,30]' in a and '"transition":2' in a for a in appels), appels
        assert not any('"entity_id":"light.lampe_couloir"' in a for a in appels), appels
        assert not any(a.startswith("switch/") for a in appels), appels
        pg.close()
    for nom, fn in [("1 pas de cinéma automatique", s1), ("2 bouton absent", s5), ("3 interrupteur pochette", s6)]:
        essai(nom, fn)
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

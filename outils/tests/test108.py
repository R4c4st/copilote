# lot 108 Lumières détectées toutes seules, extinction vérifiée, état cinéma unique (pause/reprise/arrêt), pochettes de musique par le proxy de Home Assistant — Home Assistant simulé, données fictives
import json, os, sys
from datetime import datetime, timezone
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8770
# ambiance Cinéma enregistrée (sans elle, le cinéma auto ne fait rien)
AMB_SEED = "localStorage.setItem('copilote_ambiances', '" + json.dumps({"cinema": {"light.lampe_salon": {"on": True, "bri": 20, "k": 2200}, "light.lampe_tv_gauche": {"on": True, "bri": 50, "rgb": [70, 60, 200]}}}) + "');"
NUIT = datetime(2026, 12, 19, 23, 0, tzinfo=timezone.utc)   # nuit (en France comme ailleurs)
def etat_de_depart():
    return {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
            "light.lampe_tv_gauche": "on", "light.lampe_salon": "on", "light.lampe_couloir": "off", "switch.prise_fictive": "on",
            "media_player.apple_tv": "playing", "remote.apple_tv": "on", "media_player.homepod_salon": "playing",
            "light.lampe_hue_extra": "on", "light.groupe_salon": "on"}
ATTR = {"light.lampe_tv_gauche": {"friendly_name": "Lampe TV gauche", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.lampe_salon": {"friendly_name": "Lampe salon", "brightness": 255, "supported_color_modes": ["hs"], "rgb_color": [255, 200, 100]},
        "light.lampe_couloir": {"friendly_name": "Lampe couloir", "supported_color_modes": ["color_temp"]},
        "switch.prise_fictive": {"friendly_name": "Prise fictive"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Netflix", "source_list": ["Netflix"]},
        "remote.apple_tv": {"friendly_name": "Apple TV"},
        "media_player.homepod_salon": {"friendly_name": "HomePod salon", "entity_picture": "/api/media_player_proxy/media_player.homepod_salon?token=abc", "media_title": "Titre fictif"},
        "light.lampe_hue_extra": {"friendly_name": "Lampe Hue extra", "brightness": 100, "supported_color_modes": ["brightness"]},
        "light.groupe_salon": {"friendly_name": "Groupe salon", "is_hue_group": True}}
IMG = {"code": 200}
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
        elif "/api/media_player_proxy/" in u:
            if IMG["code"] != 200: return route.fulfill(status=IMG["code"], body="", headers={"access-control-allow-origin": "*"})
            PNG = bytes.fromhex("89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da6360f8cfc0f01f0005000201a5f645400000000049454e44ae426082")
            return route.fulfill(status=200, content_type="image/png", body=PNG, headers={"access-control-allow-origin": "*"})
        elif u.endswith("/api/template"):
            body = {"p": [], "c": "entree-fictive"}
        elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + d); body = []
        else: body = {}
        route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*", "access-control-allow-headers": "*"})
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
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"'); " + AMB_SEED))
    pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(800)
    return pg
def ouvre_lampes(pg):
    pg.evaluate("document.querySelector('.mnTuile[data-p=lampes]').click()"); pg.wait_for_timeout(800)
def lit(pg):
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(700)
def appels_cinema(liste):
    return [a for a in liste if a.startswith("light/turn_on") and '"entity_id":"light.lampe_salon"' in a and '"brightness":20' in a]
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    def lsv(pg, cle):
        r = pg.evaluate("(c) => localStorage.getItem(c)", cle)
        return None if r is None else json.loads(r)
    def tuiles(pg): return pg.locator(".mnPan .lc .lp b").all_inner_texts()
    def a2():   # masquer : disparaît ; une lampe cochée masquée reste
        pg = S["pg"]
        pg.evaluate("localStorage.setItem('copilote_lum_masque', JSON.stringify(['light.lampe_hue_extra','light.lampe_salon']))")
        lit(pg); ouvre_lampes(pg)
        t = tuiles(pg)
        assert "Lampe Hue extra" not in t and "Lampe salon" in t, t
        pg.evaluate("localStorage.removeItem('copilote_lum_masque')")
    def a3():   # réglages : bloc Lumières détectées + case masquer qui écrit la clé
        pg = S["pg"]
        pg.evaluate("document.body.insertAdjacentHTML('beforeend', '<div id=haBox></div>')")
        pg.evaluate("async () => { await haLireEntites(); await haPaint(); }"); pg.wait_for_timeout(500)
        assert pg.locator("#haBox .haMq").count() == 1, pg.locator("#haBox .haMq").count()
        pg.evaluate("document.querySelector('#haBox .haMq').click()"); pg.wait_for_timeout(200)
        assert lsv(pg, "copilote_lum_masque") == ["light.lampe_hue_extra"], lsv(pg, "copilote_lum_masque")
        pg.evaluate("localStorage.removeItem('copilote_lum_masque')")
    def a4():   # « bonne nuit » : un seul light/turn_off all avec transition 30 ; vérification : réessai individuel sans transition, puis journal
        pg = S["pg"]; del appels[:]
        pg.evaluate("window.__scn = maisonScene('nuit')"); pg.wait_for_timeout(800)
        off = [a for a in appels if a.startswith("light/turn_off")]
        assert off == ['light/turn_off {"entity_id":"all","transition":30}'], appels
        pg.clock.fast_forward(39000); pg.wait_for_timeout(1500)
        ind = [a for a in appels if a.startswith("light/turn_off") and '"entity_id":"light.' in a]
        assert ind and all("transition" not in a for a in ind) and not any("groupe_salon" in a for a in ind), appels
        assert any("switch/turn_off" in a and "prise_fictive" in a for a in appels), appels
        S["E"]["light.lampe_salon"] = "off"
        pg.clock.fast_forward(9000); pg.wait_for_timeout(1500)
        J = lsv(pg, "copilote_scene_journal")
        assert J and J["scene"] == "nuit" and "Lampe salon" in J["reessaye"] and "Lampe salon" not in J["rate"] and "Lampe TV gauche" in J["rate"], J
        ouvre_lampes(pg)
        txt = pg.locator(".mnPan").inner_text()
        assert "Dernière scène : bonne nuit à" in txt and "encore allumée" in txt and "(réessayé)" in txt, txt[-300:]
    def b1():   # cinéma auto, pause → état d'avant, reprise → cinéma sans nouveau snapshot, état gardé après rechargement, arrêt → état d'avant
        E = etat_de_depart(); del appels[:]
        pg = nouvelle_page(b, E, errs)
        C = lsv(pg, "copilote_cine")
        assert C and C["auto"] is True and appels_cinema(appels), (C, appels)
        snap = pg.evaluate("localStorage.getItem('copilote_lum_snap')")
        E["media_player.apple_tv"] = "paused"; del appels[:]; lit(pg)
        assert lsv(pg, "copilote_cine")["etat"] == "pause" and any('"brightness_pct":100' in a for a in appels), appels
        ouvre_lampes(pg); assert "Cinéma : en pause" in pg.locator(".mnPan").inner_text()
        E["media_player.apple_tv"] = "playing"; del appels[:]; lit(pg)
        assert appels_cinema(appels) and lsv(pg, "copilote_cine")["etat"] == "lecture", appels
        assert pg.evaluate("localStorage.getItem('copilote_lum_snap')") == snap, "nouveau snapshot à la reprise"
        pg.evaluate("window.__mnMaison.lit()")
        E["media_player.apple_tv"] = "off"; del appels[:]; lit(pg)
        assert any('"brightness_pct":100' in a for a in appels) and lsv(pg, "copilote_cine") is None and lsv(pg, "copilote_lum_snap") is None, (appels, lsv(pg, "copilote_cine"))
        pg.close()
    def b2():   # cinéma lancé à la main (bouton) : ne s'annule pas lui-même ; pause / arrêt s'appliquent aussi
        E = etat_de_depart(); E["media_player.apple_tv"] = "off"
        pg = nouvelle_page(b, E, errs); ouvre_lampes(pg); del appels[:]
        pg.evaluate("document.querySelector(\".mnPan button[data-a=ambiance][data-v=cinema]\").click()"); pg.wait_for_timeout(800)
        C = lsv(pg, "copilote_cine")
        assert C and C["auto"] is False and appels_cinema(appels), (C, appels)
        lit(pg); assert lsv(pg, "copilote_cine"), "annulé par lui-même ou par une télé éteinte"
        E["media_player.apple_tv"] = "playing"; lit(pg)
        E["media_player.apple_tv"] = "paused"; del appels[:]; lit(pg)
        assert any('"brightness_pct":100' in a for a in appels) and lsv(pg, "copilote_cine")["etat"] == "pause", appels
        E["media_player.apple_tv"] = "off"; lit(pg)
        assert lsv(pg, "copilote_cine") is None
        pg.close()
    def b3():   # lecture ou pause de la télé : relecture toutes les 5 s
        E = etat_de_depart(); pg = nouvelle_page(b, E, errs)
        n = []
        pg.on("request", lambda r: n.append(1) if r.url.endswith("/api/states") else None)
        pg.clock.run_for(16000); pg.wait_for_timeout(800)
        assert len(n) >= 3, len(n)
        pg.close()
    def c1():   # pochette : image chargée par le proxy avec le jeton, en blob
        IMG["code"] = 200
        pg = nouvelle_page(b, etat_de_depart(), errs); pg.wait_for_timeout(1500)
        pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(1500)
        img = pg.evaluate("window.__mnMus && window.__mnMus.img")
        assert str(img).startswith("blob:"), (img, pg.evaluate("window.__mnImgDiag"))
        assert pg.evaluate("window.__mnImgDiag") == "ok"
        assert "jeton" not in pg.evaluate("window.__mnImgDiag")
        pg.close()
    def c2():   # 401 : pas d'image, diagnostic « 401 » affiché au bas de la fenêtre Musique
        IMG["code"] = 401; ATTR["media_player.homepod_salon"]["entity_picture"] = "http://192.168.1.50:8123/api/media_player_proxy/x?token=abc"   # http : bloquée, pas de repli
        try:
            pg = nouvelle_page(b, etat_de_depart(), errs); pg.wait_for_timeout(1500)
            pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(1500)
            assert pg.evaluate("window.__mnImgDiag") == "401", pg.evaluate("window.__mnImgDiag")
            pg.evaluate("document.querySelector('.mnTuile[data-p=mus]').click()"); pg.wait_for_timeout(800)
            txt = pg.locator(".mnPan").inner_text(); assert "image : 401" in txt, txt[-200:]
            pg.close()
        finally: IMG["code"] = 200; ATTR["media_player.homepod_salon"]["entity_picture"] = "/api/media_player_proxy/media_player.homepod_salon?token=abc"
    E0 = etat_de_depart(); E0["media_player.apple_tv"] = "off"; S = {"E": E0}
    def a1():   # télé éteinte pour ne pas déclencher le cinéma
        pg = nouvelle_page(b, E0, errs); ouvre_lampes(pg); t = tuiles(pg)
        assert "Lampe Hue extra" in t and "Groupe salon" not in t and t.count("Lampe salon") == 1, t
        S["pg"] = pg
    for nom, fn in [("A1 lumières détectées", a1), ("A2 masquer", a2), ("A3 réglages", a3), ("A4 extinction vérifiée + journal", a4),
                    ("B1 cinéma auto pause/reprise/arrêt", b1), ("B2 cinéma à la main", b2), ("B3 relecture 5 s", b3),
                    ("C1 pochette en blob", c1), ("C2 pochette 401", c2)]:
        essai(nom, fn)
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

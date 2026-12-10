# lot v169 : l'écran maison et Home Assistant (adresse du dehors, écran noir, carte Maison, musique, scènes) — Home Assistant simulé, données fictives
import json, os, sys, time
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_salon": "on", "switch.lampe_bureau": "off", "media_player.apple_tv": "off", "media_player.homepod_salon": "playing"}
ATTR = {"media_player.homepod_salon": {"friendly_name": "HomePod salon", "media_title": "Titre fictif", "media_artist": "Artiste fictif", "volume_level": .3}}
appels = []
def ha(route):
    u = route.request.url; m = route.request.method
    if u.endswith("/api/states"):
        body = [{"entity_id": k, "state": v, "attributes": ATTR.get(k, {"friendly_name": k}), "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in E.items()]
    elif u.endswith("/api/services") and m == "GET": body = [{"domain": "light"}, {"domain": "music_assistant"}]
    elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + (route.request.post_data or "")); body = []
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*"})
LISTE = [{"e": "light.lampe_salon", "n": "Lampe salon", "p": "salon", "a": ["onoff"], "c": 0}, {"e": "switch.lampe_bureau", "n": "Lampe bureau", "p": "", "a": ["onoff"], "c": 0},
         {"e": "media_player.apple_tv", "n": "Télé", "p": "", "a": ["onoff"], "c": 0}, {"e": "media_player.homepod_salon", "n": "HomePod salon", "p": "", "a": ["lecture", "volume"], "c": 0}]
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 1112, "height": 834}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1');"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate("""async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
      const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
      MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }""", LISTE)
    pg.wait_for_timeout(500)
    t = pg.inner_text("#mnLay"); print(t.replace("\n", " | ")[:400])
    assert "Lampe salon" in t and "Titre fictif" in t and "je pars" in t
    pg.click(".maisonC button[data-e='switch.lampe_bureau']"); pg.wait_for_timeout(600)
    assert any(a.startswith("switch/toggle") for a in appels), appels
    pg.click(".mnMus"); pg.wait_for_timeout(300); pg.screenshot(path="/tmp/p_ha.png")
    pg.click(".mnLect button[data-m=radio] >> nth=0"); pg.wait_for_timeout(500)
    assert any(a.startswith("music_assistant/play_media") and "FIP" in a for a in appels), appels
    # parti : l'écran devient noir, la constellation s'arrête
    E["person.moi"] = "not_home"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(2000)
    print("noir :", pg.evaluate("[getComputedStyle($('mnNoir')).opacity, window.__cvPause, window.__mnPourquoi]"))
    assert pg.evaluate("window.__cvPause") is True
    E["person.moi"] = "home"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(800)
    assert pg.evaluate("window.__cvPause") is False
    # « bonne nuit » : tout s'éteint, l'écran devient noir
    pg.evaluate("capture('bonne nuit', 'voix')"); pg.wait_for_timeout(1500)
    assert pg.evaluate("LS.get('copilote_dort',{}).v") is True and pg.evaluate("window.__cvPause") is True
    assert any(a.startswith("light/turn_off") for a in appels) and any(a.startswith("media_player/turn_off") for a in appels), appels
    # « bonjour » : rallumé
    pg.evaluate("capture('bonjour', 'voix')"); pg.wait_for_timeout(800)
    assert pg.evaluate("window.__cvPause") is False
    print("voie :", pg.evaluate("HA_VOIE"), "| appels :", len(appels), "| erreurs :", errs)
    assert pg.evaluate("HA_VOIE") == "dehors" and not errs
    print("OK")

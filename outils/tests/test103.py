# lot 3 Musique : lecture aléatoire (bouton alea dans la lecture, joueAlea sur albums et playlists) — Home Assistant simulé, données fictives
import json, os, sys
from datetime import datetime, timezone
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_salon": "on", "switch.lampe_bureau": "off", "media_player.apple_tv": "playing", "remote.apple_tv": "on", "media_player.homepod_salon": "playing",
     "media_player.ma_salon": "playing", "media_player.ma_chambre": "idle", "media_player.ma_tv": "playing", "media_player.era_300": "idle"}
ATTR = {"media_player.homepod_salon": {"friendly_name": "HomePod salon"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Netflix", "media_title": "Film fictif", "source_list": ["Netflix", "YouTube", "Canal+"]},
        "remote.apple_tv": {"friendly_name": "Apple TV"},
        "media_player.ma_salon": {"friendly_name": "HomePod salon", "media_title": "Titre fictif", "media_artist": "Artiste fictif", "volume_level": .3, "group_members": ["media_player.ma_salon"],
                                  "media_duration": 200, "media_position": 50, "shuffle": False},
        "media_player.ma_chambre": {"friendly_name": "HomePod chambre", "group_members": []}, "media_player.ma_tv": {"friendly_name": "Apple TV", "media_title": "Film fictif"},
        "media_player.era_300": {"friendly_name": "Era 300", "group_members": ["media_player.era_300"]}}
PL = ["media_player.ma_salon", "media_player.ma_chambre", "media_player.ma_tv", "media_player.era_300"]
appels = []
def attrs_de(eid):
    a = dict(ATTR.get(eid, {"friendly_name": eid}))
    if eid == "media_player.ma_salon": a["media_position_updated_at"] = datetime.now(timezone.utc).isoformat()
    return a
def ha_de(est):
    def ha(route):
        u = route.request.url; m = route.request.method; d = route.request.post_data or ""
        if u.endswith("/api/states"):
            body = [{"entity_id": k, "state": v, "attributes": attrs_de(k), "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in est.items()]
        elif "/api/states/" in u and m == "GET":
            eid = u.split("/api/states/")[1]
            if eid not in est: return route.fulfill(status=404, body="", headers={"access-control-allow-origin": "*"})
            body = {"entity_id": eid, "state": est[eid], "attributes": attrs_de(eid)}
        elif u.endswith("/api/template"):
            body = {"p": PL, "c": "entree-fictive"}
        elif "get_library?return_response" in u:
            appels.append("music_assistant/get_library " + d)
            body = {"changed_states": [], "service_response": {"items": [{"uri": "apple_music://playlist/pl.fictive", "name": "Playlist fictive", "image": None}] if '"playlist"' in d else [{"uri": "apple_music://album/1", "name": "Album fictif", "image": None}]}}
        elif "music_assistant/search?return_response" in u:
            appels.append("music_assistant/search " + d); body = {"service_response": {"tracks": [], "albums": [], "artists": [], "playlists": []}}
        elif "music_assistant/get_queue?return_response" in u:
            body = {"service_response": {}}
        elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + d); body = []
        else: body = {}
        route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*"})
    return ha
LISTE = [{"e": "light.lampe_salon", "n": "Lampe salon", "p": "salon", "a": ["onoff"], "c": 0}, {"e": "switch.lampe_bureau", "n": "Lampe bureau", "p": "", "a": ["onoff"], "c": 0},
         {"e": "media_player.apple_tv", "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0}, {"e": "media_player.homepod_salon", "n": "HomePod salon", "p": "", "a": ["lecture", "volume"], "c": 0}]
MISE_EN_PLACE = """async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
  const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
  MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }"""
def nouvelle_page(b, est, errs):
    pg = b.new_page(viewport={"width": 1112, "height": 834})
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha_de(est)); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"');"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(800)
    return pg
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    resultats = []
    def essai(nom, fn):
        try: fn(); resultats.append((nom, "ok", ""))
        except AssertionError as e: resultats.append((nom, "échec", str(e)[:300]))
        except Exception as e: resultats.append((nom, "erreur", str(e).splitlines()[0][:300]))
    pg = nouvelle_page(b, E, errs)
    def s1():   # le bouton alea existe dans la lecture en cours (mini-lecteur) et dans la fenêtre Musique
        assert pg.locator(".mnEnCours [data-a=alea]").count() == 1, "pas de bouton alea"
        pg.evaluate("document.querySelector('.mnTuile[data-p=mus]').click()"); pg.wait_for_timeout(1000)
        assert pg.locator(".mnPan [data-a=alea]").count() == 1, "pas de bouton alea dans la fenêtre Musique"
    def s2():   # un clic envoie shuffle_set avec shuffle true (shuffle absent = faux)
        del appels[:]; pg.click(".mnPan [data-a=alea]"); pg.wait_for_timeout(700)
        assert any(a.startswith("media_player/shuffle_set") and '"shuffle":true' in a for a in appels), appels
    def s3():   # albums et playlists : joueAlea présent dans la bibliothèque
        pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(500)
        assert pg.locator(".bc:has-text('Album fictif') [data-a=joueAlea]").count() == 1, pg.inner_text(".mnPan")[:200]
        assert pg.locator(".bc:has-text('Playlist fictive') [data-a=joueAlea]").count() == 1, pg.inner_text(".mnPan")[:200]
    def s4():   # joueAlea sur un album : play_media (remplacer) puis shuffle_set true
        del appels[:]; pg.locator(".bc:has-text('Album fictif') [data-a=joueAlea]").click(); pg.wait_for_timeout(1500)
        pl = [i for i, a in enumerate(appels) if a.startswith("music_assistant/play_media") and '"media_type":"album"' in a and '"enqueue":"replace"' in a]
        sh = [i for i, a in enumerate(appels) if a.startswith("media_player/shuffle_set") and '"shuffle":true' in a]
        assert pl and sh and pl[0] < sh[0], appels
    essai("1 bouton alea présent", s1)
    essai("2 clic alea", s2)
    essai("3 joueAlea présent", s3)
    essai("4 joueAlea album", s4)
    pg.close()
    b.close()
    for nom, statut, detail in resultats: print(nom, statut, detail)
    print("errors", json.dumps(errs))
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

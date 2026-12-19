# lot 2 Musique : recherche, suite de la file, plein écran (position), enceinte par défaut Era 300 — Home Assistant simulé, données fictives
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
        # pas de entity_picture : la pochette est l'icône par défaut
        "media_player.ma_salon": {"friendly_name": "HomePod salon", "media_title": "Titre fictif", "media_artist": "Artiste fictif", "volume_level": .3, "group_members": ["media_player.ma_salon"],
                                  "media_duration": 200, "media_position": 50},
        "media_player.ma_chambre": {"friendly_name": "HomePod chambre", "group_members": []}, "media_player.ma_tv": {"friendly_name": "Apple TV", "media_title": "Film fictif"},
        "media_player.era_300": {"friendly_name": "Era 300", "group_members": ["media_player.era_300"]}}
PL = ["media_player.ma_salon", "media_player.ma_chambre", "media_player.ma_tv", "media_player.era_300"]
RECHERCHE = {"service_response": {"tracks": [{"uri": "apple_music://track/t1", "name": "Titre trouvé", "artists": [{"name": "Artiste X"}], "image": None}],
                                  "albums": [{"uri": "apple_music://album/a1", "name": "Album trouvé", "artists": [{"name": "Artiste X"}]}], "artists": [], "playlists": []}}
FILE = {"service_response": {"media_player.ma_salon": {"next_item": {"name": "Titre suivant", "media_item": {"artists": [{"name": "Artiste Y"}]}}, "items": 5, "current_index": 1}}}
appels = []
def attrs_de(eid):
    a = dict(ATTR.get(eid, {"friendly_name": eid}))
    if eid == "media_player.ma_salon": a["media_position_updated_at"] = datetime.now(timezone.utc).isoformat()   # maintenant, à chaque lecture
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
            body = {"changed_states": [], "service_response": {"items": [{"uri": "apple_music://playlist/pl.fictive", "name": "Playlist fictive", "image": None}] if '"playlist"' in d else [{"uri": "apple_music://album/1", "name": "Album fictif", "image": "https://images.example/a.jpg"}]}}
        elif "music_assistant/search?return_response" in u:
            appels.append("music_assistant/search " + d); body = RECHERCHE
        elif "music_assistant/get_queue?return_response" in u:
            appels.append("music_assistant/get_queue " + d); body = FILE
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
    # mode nuit forcé « off » : en automatique, l'écran passe la nuit (selon l'heure réelle) et cache les tuiles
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
    def s1():   # la fenêtre Musique affiche ce qui suit
        pg.evaluate("document.querySelector('.mnTuile[data-p=mus]').click()"); pg.wait_for_timeout(1000)
        t = pg.inner_text(".mnPan"); assert "À suivre : Titre suivant" in t, t.replace("\n", " | ")[:300]
    def s2():   # recherche : Entrée dans #mnQ
        pg.fill("#mnQ", "test"); pg.press("#mnQ", "Enter"); pg.wait_for_timeout(800)
        t = pg.inner_text(".mnPan .md"); assert "Titre trouvé" in t and "Album trouvé" in t, t[:200]
        assert any("music_assistant/search" in a for a in appels), appels
    def s3():   # « + suite » sur le titre trouvé
        del appels[:]; pg.locator(".rr", has_text="Titre trouvé").locator(".pl").click(); pg.wait_for_timeout(600)
        assert any(a.startswith("music_assistant/play_media") and '"enqueue":"next"' in a for a in appels), appels
    def s4():   # toucher le titre trouvé → lecture
        del appels[:]; pg.locator(".rr button[data-a=joue]", has_text="Titre trouvé").click(); pg.wait_for_timeout(600)
        assert any(a.startswith("music_assistant/play_media") and '"media_type":"track"' in a and "apple_music://track/t1" in a for a in appels), appels
    def s5():   # effacer la recherche : la bibliothèque revient
        pg.click("[data-a=rq0]"); pg.wait_for_timeout(500)
        t = pg.inner_text(".mnPan"); assert "Titre trouvé" not in t and "Playlist fictive" in t, t[:200]
    def s6():   # plein écran : pochette, titre, barre de position
        pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(300)
        pg.click("[data-a=vers][data-v=np]"); pg.wait_for_timeout(800)
        assert pg.locator(".mnPan.np .npc").count() == 1 and pg.locator(".mnPan.np .npf").count() == 1, pg.inner_text(".mnPan")[:200]
        assert "Titre fictif" in pg.inner_text(".mnPan.np")
        ratio = pg.evaluate("(() => { const f = document.querySelector('.mnPan.np .npf'), b = f.parentElement; return f.getBoundingClientRect().width / b.getBoundingClientRect().width; })()")
        assert 0.20 <= ratio <= 0.30, ratio
    for nom, fn in [("1 À suivre", s1), ("2 recherche", s2), ("3 + suite", s3), ("4 lecture titre", s4), ("5 rq0", s5), ("6 plein écran", s6)]:
        essai(nom, fn)
    pg.close()
    def s8():   # rien ne joue → l'Era 300 est l'enceinte sélectionnée
        E2 = dict(E, **{"media_player.ma_salon": "idle", "media_player.ma_tv": "idle"})
        pg2 = nouvelle_page(b, E2, errs)
        pg2.evaluate("document.querySelector('.mnTuile[data-p=mus]').click()"); pg2.wait_for_timeout(1000)
        on = pg2.eval_on_selector_all(".mnPan .mnChips button.on", "B => B.map(b => b.textContent)")
        pg2.close(); assert on == ["Era 300"], on
    essai("2e cas Era 300", s8)
    for nom, r, msg in resultats: print(f"{nom} : {r}" + (f" — {msg}" if msg else ""))
    print("erreurs de page :", errs)
    b.close()
    if any(r != "ok" for _, r, _ in resultats) or errs: sys.exit(1)
    print("OK")

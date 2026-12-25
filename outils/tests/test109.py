# lot 109 Grande affiche sur l'écran maison : Apple TV, repli TMDB, nom de l'appli, musique, pause, arrêt — Home Assistant et TMDB simulés, données fictives
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
PORT = 8765
CORS = {"access-control-allow-origin": "*", "access-control-allow-headers": "*"}
TV, MUS = "media_player.apple_tv", "media_player.era_300"
E = {TV: ["playing", {"friendly_name": "Apple TV", "app_name": "Netflix", "media_title": "Film fictif", "entity_picture": "/api/media_player_proxy/media_player.apple_tv?token=a"}],
     "remote.apple_tv": ["on", {"friendly_name": "Apple TV"}],
     MUS: ["idle", {"friendly_name": "Era 300"}]}
LISTE = [{"e": TV, "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0}, {"e": MUS, "n": "Era 300", "p": "", "a": ["lecture", "volume"], "c": 0}]
MISE_EN_PLACE = """async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
  const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
  MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }"""
demandes = []
def image(w, h):   # une affiche dessinée, pour la capture
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}"><rect width="100%" height="100%" fill="#7a2233"/><circle cx="{w//2}" cy="{h//3}" r="{w//5}" fill="#e8b64a"/><text x="50%" y="78%" text-anchor="middle" font-size="{w//9}" fill="#fff" font-family="sans-serif">FILM FICTIF</text></svg>'
def ha(route):
    u = route.request.url
    if u.endswith("/api/states"): body = [{"entity_id": k, "state": v[0], "attributes": v[1], "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in E.items()]
    elif "/api/media_player_proxy/" in u: return route.fulfill(status=200, content_type="image/svg+xml", body=image(600, 900), headers=CORS)
    elif u.endswith("/api/template"): body = {"p": [], "c": "entree-fictive"}
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers=CORS)
def tmdb(route):
    demandes.append((route.request.url, route.request.headers.get("authorization", "")))
    res = [{"media_type": "movie", "title": "Tout autre chose", "poster_path": "/faux.jpg"}, {"media_type": "tv", "name": "Série Fictive", "poster_path": "/bonne.jpg"}]
    route.fulfill(status=200, content_type="application/json", body=json.dumps({"results": res}), headers=CORS)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    pg = b.new_page(viewport={"width": 1112, "height": 834})
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.route("https://api.themoviedb.org/**", tmdb)
    pg.route("https://image.tmdb.org/**", lambda r: r.fulfill(status=200, content_type="image/svg+xml", body=image(780, 1170), headers=CORS))
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"'); "))
    pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(1500)
    def lit(): pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(900)
    def vu(s): return pg.locator(s).first.is_visible()
    def src(): return pg.evaluate("(document.querySelector('.mnAffiche img') || {}).src || ''")
    lit()
    pg.evaluate("document.body.classList.remove('mnVeille')")
    assert src().startswith("blob:") and not vu(".mnDe") and vu(".mnHorloge"), (src(), "apple tv")
    assert pg.locator("#mnLay .mnAffiche b").inner_text() == "Film fictif"
    r = pg.locator("#mnLay .mnAffiche img").bounding_box(); assert r["height"] > 400, r
    os.makedirs("/home/claude/captures", exist_ok=True); pg.wait_for_timeout(1500); pg.screenshot(path="/home/claude/captures/jaquette.png")
    pg.click("#mnLay .mnAffiche .im"); r = pg.locator("#mnLay .mnAffiche.plein").bounding_box(); assert r["width"] == 1112 and r["height"] == 834, r
    pg.click("#mnLay .mnAffiche .im"); assert not pg.locator("#mnLay .mnAffiche.plein").count()
    pg.click(".mnAffBtn"); assert vu(".mnDe") and not pg.locator("#mnLay .mnAffiche").count(), "dé"
    pg.click(".mnAffBtn"); assert vu("#mnLay .mnAffiche") and not vu(".mnDe")
    # pause
    E[TV][0] = "paused"; lit(); assert pg.locator("#mnLay .mnAffiche.pause img").count() == 1
    # repli TMDB : sans clé, le nom de l'appli ; avec clé, l'affiche au titre identique
    E[TV] = ["playing", {"friendly_name": "Apple TV", "app_name": "Canal", "media_title": "Épisode 3", "media_series_title": "Série fictive"}]; lit()
    assert pg.locator("#mnLay .mnAffiche .nom").inner_text() == "Canal" and not demandes, demandes
    pg.evaluate("CFG.tkey = 'cle-fictive'"); lit()
    assert src() == "https://image.tmdb.org/t/p/w780/bonne.jpg" and "language=fr-FR" in demandes[0][0] and "api_key=cle-fictive" in demandes[0][0], (src(), demandes)
    pg.evaluate("CFG.tkey = 'eyJfictif'"); lit()
    assert demandes[-1][1] == "Bearer eyJfictif" and "api_key" not in demandes[-1][0], demandes[-1]
    # titre inconnu : jamais une affiche au hasard ; titre vide : aucune demande
    E[TV][1] = {"friendly_name": "Apple TV", "app_name": "Canal", "media_title": "Inconnu au bataillon"}; lit()
    assert pg.locator("#mnLay .mnAffiche .nom").inner_text() == "Canal" and not src()
    n = len(demandes); E[TV][1] = {"friendly_name": "Apple TV", "app_name": "YouTube"}; lit()
    assert pg.locator("#mnLay .mnAffiche .nom").inner_text() == "YouTube" and len(demandes) == n
    # musique quand la télé ne lit pas, télé prioritaire quand elle lit
    E[MUS] = ["playing", {"friendly_name": "Era 300", "media_title": "Chanson fictive", "media_artist": "Artiste fictif", "entity_picture": "/api/media_player_proxy/media_player.era_300?token=b"}]
    lit(); assert pg.locator("#mnLay .mnAffiche b").inner_text() == "YouTube"
    E[TV][0] = "paused"; lit(); assert pg.locator("#mnLay .mnAffiche b").inner_text() == "Chanson fictive" and src().startswith("blob:") and not vu(".mnEnCours")
    # arrêt : retour à l'état normal
    E[TV][0] = "standby"; E[MUS][0] = "idle"; lit()
    assert not pg.locator("#mnLay .mnAffiche").count() and not pg.locator(".mnAffBtn").count() and vu(".mnDe")
    # la clé suit les réglages
    assert pg.evaluate("() => { openSettings(); return document.getElementById('sTmdb').value; }") == "eyJfictif"
    print(json.dumps({"ok": True, "errors": errs}))
    b.close()
    if errs: sys.exit(1)

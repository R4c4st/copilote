# lots v169-v170 : l'écran maison et Home Assistant (adresse du dehors, écran noir, vignettes Lampes / Apple TV / Musique, scènes) — Home Assistant simulé, données fictives
import json, os, sys, time
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
E = {"person.moi": "home", "sensor.tel_next_alarm": "2099-01-01T06:30:00+00:00", "sensor.tel_do_not_disturb_sensor": "off", "binary_sensor.tel_interactive": "on",
     "light.lampe_salon": "on", "switch.lampe_bureau": "off", "media_player.apple_tv": "playing", "remote.apple_tv": "on", "media_player.homepod_salon": "playing",
     "media_player.ma_salon": "playing", "media_player.ma_chambre": "idle", "media_player.ma_tv": "playing"}
ATTR = {"media_player.homepod_salon": {"friendly_name": "HomePod salon"},
        "media_player.apple_tv": {"friendly_name": "Apple TV", "app_name": "Netflix", "media_title": "Film fictif", "source_list": ["Netflix", "YouTube", "Canal+"]},
        "remote.apple_tv": {"friendly_name": "Apple TV"},
        "media_player.ma_salon": {"friendly_name": "HomePod salon", "media_title": "Titre fictif", "media_artist": "Artiste fictif", "volume_level": .3, "group_members": ["media_player.ma_salon"]},
        "media_player.ma_chambre": {"friendly_name": "HomePod chambre", "group_members": []}, "media_player.ma_tv": {"friendly_name": "Apple TV", "media_title": "Film fictif"}}
T401 = []   # v171 : modèle refusé (jeton non administrateur) → second chemin par le WebSocket
appels = []
def ha(route):
    u = route.request.url; m = route.request.method; d = route.request.post_data or ""
    if u.endswith("/api/states"):
        body = [{"entity_id": k, "state": v, "attributes": ATTR.get(k, {"friendly_name": k}), "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in E.items()]
    elif "/api/states/" in u and m == "GET":
        eid = u.split("/api/states/")[1]
        if eid not in E: return route.fulfill(status=404, body="", headers={"access-control-allow-origin": "*"})
        body = {"entity_id": eid, "state": E[eid], "attributes": ATTR.get(eid, {"friendly_name": eid})}
    elif u.endswith("/api/template"):
        if T401: return route.fulfill(status=401, body="", headers={"access-control-allow-origin": "*"})
        body = {"p": ["media_player.ma_salon", "media_player.ma_chambre", "media_player.ma_tv"], "c": "entree-fictive"}
    elif "get_library?return_response" in u:
        appels.append("music_assistant/get_library " + d)
        body = {"changed_states": [], "service_response": {"items": [{"uri": "apple_music://playlist/pl.fictive", "name": "Playlist fictive", "image": None}] if '"playlist"' in d else [{"uri": "apple_music://album/1", "name": "Album fictif", "image": "https://images.example/a.jpg"}]}}
    elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + d); body = []
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*"})
LISTE = [{"e": "light.lampe_salon", "n": "Lampe salon", "p": "salon", "a": ["onoff"], "c": 0}, {"e": "switch.lampe_bureau", "n": "Lampe bureau", "p": "", "a": ["onoff"], "c": 0},
         {"e": "media_player.apple_tv", "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0}, {"e": "media_player.homepod_salon", "n": "HomePod salon", "p": "", "a": ["lecture", "volume"], "c": 0}]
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
    pg.evaluate("document.body.classList.add('mnReveil')")   # la nuit (veille 23 h – 6 h 30), comme un toucher : les cartes restent touchables
    t = pg.inner_text(".mnTuiles"); print(t.replace("\n", " | ")[:300])
    assert "Lampes" in t and "1 allumée" in t and "Netflix" in t and "Titre fictif" in t and "je pars" not in pg.inner_text("#mnLay"), t
    pg.wait_for_timeout(1500); pg.screenshot(path="/tmp/p_ecran.png")
    # la grille des cartes est redessinée (ici par « discret ») : la colonne Maison reste
    pg.click(".mnBtns button >> text=discret"); pg.wait_for_timeout(700); assert pg.locator(".mnTuiles").count() == 1
    # v172 : en discret, les cartes deviennent de fines barres, les vignettes gardent leur taille, la pochette grandit
    h = pg.evaluate("[document.querySelector('.mnTuile').getBoundingClientRect().height, document.querySelector('.mnCards > .mnCard').getBoundingClientRect().height, document.querySelector('.mnEnCours .pc').getBoundingClientRect().width]")
    print("discret (vignette, barre, pochette) :", h); pg.screenshot(path="/tmp/p_discret.png")
    assert h[0] >= 46 and h[1] < 50 and h[2] >= 330, h
    pg.click(".mnBtns button >> text=discret"); pg.wait_for_timeout(200); assert pg.locator(".mnTuiles").count() == 1
    # Lampes
    pg.click(".mnTuile[data-p=lampes]"); pg.wait_for_timeout(300); pg.screenshot(path="/tmp/p_lampes.png")
    pg.click(".mnPan .lp[data-v='switch.lampe_bureau']"); pg.wait_for_timeout(600)
    assert any(a.startswith("switch/toggle") for a in appels), appels
    pg.click(".mnPan .x"); pg.wait_for_timeout(200); assert pg.locator(".mnPan.on").count() == 0
    # Apple TV
    pg.click(".mnTuile[data-p=tv]"); pg.wait_for_timeout(300); pg.screenshot(path="/tmp/p_tv.png")
    pg.click(".mnPan .pad .u"); pg.click(".mnPan .apps button >> text=YouTube"); pg.click(".mnPan button[data-a=tvVol][data-v=plus]"); pg.wait_for_timeout(600)
    assert any(a.startswith("remote/send_command") and '"up"' in a for a in appels) and any(a.startswith("media_player/select_source") and "YouTube" in a for a in appels) and any(a.startswith("media_player/volume_up") for a in appels), appels
    # v171 : choisir et ranger les applis
    pg.click(".mnPan .apps .ch"); pg.click(".mnPan .apps button >> text=YouTube"); pg.click(".mnPan .apps button >> text=Netflix"); pg.click(".mnPan .apps .ok"); pg.wait_for_timeout(200)
    ap = pg.eval_on_selector_all(".mnPan .apps button", "B => B.map(b => b.textContent)"); print("applis :", ap)
    assert ap == ["YouTube", "Netflix", "modifier"], ap
    pg.mouse.click(15, 400); pg.wait_for_timeout(200); assert pg.locator(".mnPan.on").count() == 0
    # Musique : la bibliothèque, une playlist, une deuxième enceinte
    pg.click(".mnTuile[data-p=mus]"); pg.wait_for_timeout(800); pg.screenshot(path="/tmp/p_musique.png")
    pg.click(".mnPan .bgr button >> text=Playlist fictive"); pg.wait_for_timeout(500)
    assert any(a.startswith("music_assistant/play_media") and "pl.fictive" in a and "ma_salon" in a for a in appels), appels
    pg.click(".mnPan .mnChips button >> text=HomePod chambre"); pg.wait_for_timeout(500)
    assert any(a.startswith("media_player/join") and "ma_chambre" in a for a in appels), appels
    enc = pg.eval_on_selector_all(".mnPan .mnChips button", "B => B.map(b => b.textContent)"); print("enceintes :", enc)
    assert "Apple TV" not in enc and "HomePod chambre" in enc, enc
    pg.click(".mnPan .x")
    # v172 : la musique en cours sous l'heure
    assert "Titre fictif" in pg.inner_text(".mnEnCours")
    pg.click(".mnEnCours button[data-a=suiv]"); pg.wait_for_timeout(500)
    assert any(a.startswith("media_player/media_next_track") and "ma_salon" in a for a in appels), appels
    # v175 : la page ne glisse plus (barre d'état iOS), « écrire / coller » masqués sur l'écran maison
    assert pg.evaluate("[getComputedStyle(document.body).overflow, getComputedStyle($('alt')).display, !!document.querySelector('meta[name=apple-mobile-web-app-status-bar-style][content=black-translucent]')]") == ["hidden", "none", True]
    # v175 : la liste tirée passe devant (cartes, vignettes et musique s'effacent, même la nuit après un toucher)
    pg.evaluate("tiroirOuvre()"); pg.wait_for_timeout(1500)
    op = pg.evaluate("[getComputedStyle(document.querySelector('#mnLay .mnCards')).opacity, getComputedStyle(document.querySelector('#mnLay .mnEnCours')).opacity]"); print("tiroir ouvert :", op)
    assert op == ["0", "0"], op
    pg.evaluate("tiroirFerme()"); pg.wait_for_timeout(1500)
    # v172 : volume enceinte par enceinte et « ensemble » (les écarts sont gardés)
    ATTR["media_player.ma_salon"]["group_members"] = ["media_player.ma_salon", "media_player.ma_chambre"]; ATTR["media_player.ma_chambre"]["volume_level"] = .2
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(500)
    pg.click(".mnEnCours .pc"); pg.wait_for_timeout(400); pg.screenshot(path="/tmp/p_musique.png")
    assert pg.locator(".mnPan .vols input[type=range]").count() == 3
    del appels[:]
    pg.evaluate("""(() => { const el = document.querySelector('.mnPan .vols input[data-e="*"]'); el.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true })); el.value = String(+el.defaultValue + 10); el.dispatchEvent(new Event('input', { bubbles: true })); })()""")
    pg.wait_for_timeout(800); print("ensemble :", [a[:90] for a in appels if "volume_set" in a])
    assert any("ma_salon" in a and '"volume_level":0.4' in a for a in appels) and any("ma_chambre" in a and '"volume_level":0.3' in a for a in appels), appels
    pg.click(".mnPan .x")
    # v172 : l'Apple TV dort → la télécommande est là, la première touche la réveille
    E["media_player.apple_tv"] = "standby"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(400)
    pg.click(".mnTuile[data-p=tv]"); pg.wait_for_timeout(300); del appels[:]
    pg.click(".mnPan .pad .u"); pg.wait_for_timeout(2200)
    assert [a.split(" ")[0] for a in appels][:2] == ["media_player/turn_on", "remote/send_command"], appels
    pg.click(".mnPan .x"); E["media_player.apple_tv"] = "playing"
    # v174 : l'« Apple TV » cochée est celle de Music Assistant (sans télécommande) → Nestor prend la vraie
    pg.evaluate("""() => { const o = [...MEM.mo.values()].find(x => x.k === 'maison'); o.L = [{ e: 'media_player.salon_apple_tv', n: 'Apple Tv', p: '', a: ['onoff'], c: 0 }].concat(o.L.filter(x => x.e !== 'media_player.apple_tv')); o.m = Date.now(); }""")
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(400)
    pg.click(".mnTuile[data-p=tv]"); pg.wait_for_timeout(300); del appels[:]
    assert pg.locator(".mnPan .pad").count() == 1, pg.inner_text(".mnPan")
    pg.click(".mnPan .pad .ok"); pg.wait_for_timeout(600)
    assert any(a.startswith("remote/send_command") and "remote.apple_tv" in a for a in appels), appels
    pg.click(".mnPan .x")
    # v177 : un appareil autorisé qui n'existe plus dans Home Assistant est dit comme tel, et signalé dans les réglages
    pg.evaluate("""() => { const o = [...MEM.mo.values()].find(x => x.k === 'maison'); o.L = o.L.concat([{ e: 'switch.prise_disparue', n: 'Prise disparue', p: '', a: ['onoff'], c: 0 }]); o.m = Date.now(); }""")
    r = pg.evaluate("haExec({ act: 'eteindre', L: [{ e: 'switch.prise_disparue' }] }).then(r => r.err || r.dit || '')"); print("disparue :", r[:90])
    assert "n'existe plus" in r, r
    if pg.evaluate("!!document.getElementById('haBox')"):
        pg.evaluate("haPaint()"); pg.wait_for_timeout(1200)
        tx = pg.inner_text("#haBox"); assert "n'existe plus" in tx and pg.locator("#haPartis").count() == 1, tx[:300]
        pg.evaluate("window.haListeEcrit = async L => { window.__ecrit = L; return L; }")   # l'écriture chiffrée est testée ailleurs : ici, ce qui part
        pg.evaluate("$('haPartis').click()"); pg.wait_for_timeout(200); pg.evaluate("$('haPartis').click()"); pg.wait_for_timeout(500)
        ec = pg.evaluate("(window.__ecrit || []).map(x => x.e)"); assert ec and "switch.prise_disparue" not in ec and "light.lampe_salon" in ec, ec
    # message court et adresse du dehors collée avec un chemin
    assert pg.evaluate("haErrCourt({ err: 'mixte' })") == "adresse du dehors manquante"
    assert pg.evaluate("haCxEcrit('http://192.168.1.50:8123', '', 'maison-fictive.example/lovelace/0').then(r => r.st + ' ' + HA_CX.ext)") == "ok " + EXT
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
    # v177 : phrases de scène souples, et reconnues aussi pendant une conversation
    cas = {"Bonne nuit Nestor.": "nuit", "bonne nuit je vais me coucher": "nuit", "Je vais dormir, éteins tout s'il te plaît": "nuit", "Je suis réveillé": "jour",
           "Dis bonne nuit à Martin": None, "bonjour nestor quel temps fait-il": None, "je pars bonne nuit": None, "éteins tout": None}
    got = {k: pg.evaluate("t => sceneDe(t)", k) for k in cas}; print("scènes :", got)
    assert got == cas, got
    del appels[:]
    assert pg.evaluate("cvSend('Bonne nuit Nestor, je vais me coucher', {})") is True
    pg.wait_for_timeout(800)
    assert pg.evaluate("LS.get('copilote_dort',{}).v") is True and any(a.startswith("light/turn_off") for a in appels), appels
    assert "Bonne nuit" in pg.evaluate("JV.view.slice(-1)[0].t")
    pg.evaluate("capture('bonjour', 'voix')"); pg.wait_for_timeout(800)
    print("voie :", pg.evaluate("HA_VOIE"), "| appels :", len(appels), "| erreurs :", errs)
    assert pg.evaluate("HA_VOIE") == "dehors" and not errs
    # v171 : jeton non administrateur → le modèle est refusé, le registre passe par le WebSocket
    T401.append(1); pg2 = b.new_page(viewport={"width": 1112, "height": 834}); ws_vu = []
    def ws(r):
        def msg(m):
            d = json.loads(m); ws_vu.append(d.get("type"))
            if d.get("type") == "auth": r.send(json.dumps({"type": "auth_ok"}))
            elif d.get("type") == "config/entity_registry/list_for_display": r.send(json.dumps({"id": d["id"], "type": "result", "success": True, "result": {"entities": [{"ei": "media_player.ma_salon", "pl": "music_assistant"}, {"ei": "media_player.ma_chambre", "pl": "music_assistant"}, {"ei": "light.lampe_salon", "pl": "hue"}]}}))
            elif d.get("type") == "config/entity_registry/get": r.send(json.dumps({"id": d["id"], "type": "result", "success": True, "result": {"entity_id": d["entity_id"], "config_entry_id": "entree-fictive"}}))
        r.on_message(msg); r.send(json.dumps({"type": "auth_required"}))
    pg2.route_web_socket("wss://maison-fictive.example/api/websocket", ws)
    pg2.on("pageerror", lambda e: errs.append(str(e)))
    pg2.route(EXT + "/**", ha); pg2.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg2.add_init_script(init(extra="localStorage.setItem('copilote_info20','1');"))
    pg2.goto("http://127.0.0.1:8765/index.html"); pg2.wait_for_timeout(2000)
    pg2.evaluate("""async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
      await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example');
      MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }""", LISTE)
    pg2.evaluate("document.body.classList.add('mnReveil')")
    pg2.click(".mnTuile[data-p=mus]"); pg2.wait_for_timeout(1200)
    print("websocket :", ws_vu, "|", pg2.inner_text(".mnPan .md")[:80].replace("\n", " "))
    assert "Playlist fictive" in pg2.inner_text(".mnPan .md"), pg2.inner_text(".mnPan")
    assert pg2.evaluate("LS.get('copilote_ha_modele', '')") == "refuse" and not errs, errs
    print("OK")

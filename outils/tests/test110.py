# lot 110 Écran maison sur tablette Android (Galaxy Tab) : constellation, horloge ronde, tuiles repliées, lumières, micro ; 1280x800 et 800x1280 ; appli native = récepteur ; rien de publié — Home Assistant simulé, données fictives
import json, os, sys, datetime
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
PORT = 8765
UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
CORS = {"access-control-allow-origin": "*", "access-control-allow-headers": "*"}
E = {"media_player.apple_tv": ["idle", {"friendly_name": "Apple TV"}], "media_player.era_300": ["idle", {"friendly_name": "Era 300"}],
     "light.lampe_salon": ["on", {"friendly_name": "Lampe salon"}]}
for n in ("Détente", "Lecture", "Concentration", "Tv", "Veilleuse"): E["scene." + n.lower().replace("é", "e")] = ["2026-01-01", {"friendly_name": "Séjour " + n, "name": n, "group_name": "Séjour"}]
LISTE = [{"e": "media_player.apple_tv", "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0}, {"e": "media_player.era_300", "n": "Era 300", "p": "", "a": ["lecture", "volume"], "c": 0}]
appels = []
# un Capacitor de façade : l'appli native, qui note ce qu'on lui demande
NATIF = """window.__nat = []; const P = new Proxy({}, { get: (_, m) => m === 'addListener' ? async () => ({ remove(){} }) : async a => { window.__nat.push(m); return m === 'info' ? { native: 52 } : m === 'assistant' ? { etat: 'absente' } : {}; } });
  window.Capacitor = { isNativePlatform: () => true, Plugins: { TempoNative: P, LocalNotifications: P, App: P } };"""
MISE_EN_PLACE = """async (L) => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
  const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
  MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await window.__mnMaison.lit(); }"""
ESPION = """window.__verrous = 0; window.__rot = [];
  Object.defineProperty(navigator, 'wakeLock', { value: { request: async () => { window.__verrous++; return { addEventListener(){}, release(){} }; } } });
  screen.orientation.lock = async o => { window.__rot.push(o); }; screen.orientation.unlock = () => { window.__rot.push('libre'); };"""
def ha(route):
    u = route.request.url
    if u.endswith("/api/states"): body = [{"entity_id": k, "state": v[0], "attributes": v[1], "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in E.items()]
    elif u.endswith("/api/template"): body = {"p": [], "c": "entree-fictive"}
    elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + (route.request.post_data or "")); body = []
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers=CORS)
# chaque bloc de l'écran : dans la fenêtre, et aucun ne mord sur un autre
BLOCS = """() => ['.tbN', '.tbH', '.tbC', '.tbT', '.tbM', '.mnAffiche img', '.mnAffiche .nom', '.mnAffiche .tout'].flatMap(s => [...document.querySelectorAll('#mnLay ' + s)].map((e, i) => { const r = e.getBoundingClientRect(); return [s + i, r.left, r.top, r.right, r.bottom]; })).filter(b => b[3] > b[1])"""
def mise_en_page(pg, w, h):
    B = pg.evaluate(BLOCS)
    assert {".tbN0", ".tbH0", ".tbC0", ".tbT0", ".tbT5", ".tbM0"} <= {b[0] for b in B}, B
    for n, x, y, x2, y2 in B: assert x >= 0 and y >= 0 and x2 <= w + 1 and y2 <= h + 1, (n, x, y, x2, y2, w, h)
    for i, a in enumerate(B):
        for b in B[i + 1:]: assert not (a[1] < b[3] - 1 and b[1] < a[3] - 1 and a[2] < b[4] - 1 and b[2] < a[4] - 1), ("chevauchement", w, h, a, b)
    assert pg.evaluate("['.mnCards', '.mnBtns', '.mnClock', '.mnEnCours'].filter(s => document.querySelector('#mnLay ' + s)).every(s => getComputedStyle(document.querySelector('#mnLay ' + s)).display === 'none') && !document.querySelector('#mnLay .mnDe') && !document.getElementById('mnDecor')")
with sync_playwright() as p:
    br = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    matin = datetime.datetime.combine(datetime.date.today(), datetime.time(9, 53))
    def ouvre(w, h, ua=UA, maison=True, natif=False):
        c = br.new_context(viewport={"width": w, "height": h}, screen={"width": w, "height": h}, user_agent=ua, has_touch=True, is_mobile=True, device_scale_factor=2, service_workers="block")
        c.route(lambda u: not u.startswith("http://127.0.0.1"), lambda r: r.abort()); c.route("https://maison-fictive.example/**", ha); c.route("http://192.168.1.50:8123/**", lambda r: r.abort())
        pg = c.new_page(); pg.on("pageerror", lambda e: (errs.append(str(e)), print("ERR", e)))
        pg.clock.set_fixed_time(matin)
        pg.add_init_script(ESPION + (NATIF if natif else "") + init(maison, "localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"'); const z = JSON.parse(localStorage.getItem('zap_state')); z.items[0].note = 'Route : ~20 min depuis chez vous (estimation sans trafic), départ à 13h35'; localStorage.setItem('zap_state', JSON.stringify(z)); "))
        pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2500)
        return pg
    os.makedirs("/home/claude/captures", exist_ok=True)
    teinte = lambda pg: pg.evaluate("document.querySelector('meta[name=theme-color]').content")
    ouverts = lambda pg: pg.locator("#mnLay .tbP:not([hidden])").count()
    for w, h, nom in ((1280, 800, "ecran-repos"), (800, 1280, "tab-portrait")):
        pg = ouvre(w, h)
        pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(2500)
        pg.screenshot(path=f"/home/claude/captures/{nom}.png")
        mise_en_page(pg, w, h)
        assert pg.evaluate("[recepteur(), etatPubliant(), window.__verrous > 0]") == [True, False, True]
        assert pg.evaluate("window.__rot") == ["any"] and teinte(pg) == "#010309", (pg.evaluate("window.__rot"), teinte(pg))
        carte = pg.inner_text("#mnLay .tbC"); assert "Réunion d'agence" in carte and "Partir à 13h35" in carte, carte
    pg = ouvre(1280, 800); pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(2500)
    # une seule tuile ouverte, second toucher ou toucher ailleurs : refermée
    # un panneau ouvert : la pochette s'efface au lieu de passer par-dessus
    pg.evaluate("document.querySelector('#mnLay').insertAdjacentHTML('beforeend', '<div class=\"mnAffiche t\"><b>Titre</b></div>')")
    vis = "getComputedStyle(document.querySelector('.mnAffiche.t')).visibility"
    pg.click(".tbT[data-t=lum]"); pg.wait_for_timeout(1500); assert pg.evaluate(vis) == "hidden"
    pg.click(".tbT[data-t=lum]"); pg.wait_for_timeout(1500); assert pg.evaluate(vis) == "visible"
    pg.evaluate("document.querySelector('.mnAffiche.t').remove()")
    pg.click(".tbT[data-t=todo]"); assert "devis" in pg.inner_text(".tbP") and "Réunion" not in pg.inner_text(".tbP")
    pg.click(".tbT[data-t=mem]"); assert ouverts(pg) == 1 and "PV" in pg.inner_text(".tbP")
    pg.click(".tbT[data-t=mem]"); assert ouverts(pg) == 0
    pg.click(".tbT[data-t=rdv]"); assert "Partir à 13h35" in pg.inner_text(".tbP"); pg.mouse.click(640, 120); assert ouverts(pg) == 0
    pg.click(".tbH"); t = pg.inner_text(".tbP"); assert "10 h" in t and "3°" in t, t; pg.click(".tbH"); assert ouverts(pg) == 0
    # lumières : les scènes de Home Assistant, éteindre, les lampes ; refermée seule après 12 s
    pg.click(".tbT[data-t=lum]"); t = pg.inner_text(".tbP"); assert "Détente" in t and "Veilleuse" in t, t
    pg.wait_for_timeout(600); pg.screenshot(path="/home/claude/captures/ecran-lumieres.png")
    pg.click(".tbP button >> text=Lecture"); pg.wait_for_timeout(500); pg.click(".tbP button >> text=Éteindre"); pg.wait_for_timeout(500)
    assert any("scene" in a and "lecture" in a for a in appels) and any(a.startswith("light/turn_off") and "lampe_salon" in a for a in appels), appels
    pg.click(".tbP button >> text=Les lampes"); assert pg.locator("#mnLay .mnPan.on").count() == 1; pg.click("#mnLay .mnPan .x")
    pg.click(".tbT[data-t=lum]"); pg.wait_for_timeout(12800); assert ouverts(pg) == 0
    # tuile Maison : les scènes de départ et d'arrivée, le chauffage, le mode discret
    n = len(appels)
    pg.click(".tbT[data-t=mai]"); t = pg.inner_text(".tbP"); assert all(x in t for x in ("Bonjour", "Je pars", "Je rentre", "Bonne nuit", "Mode discret")) and "Chauffage" not in t, t
    pg.click(".tbP button >> text=Je pars"); pg.wait_for_timeout(1000); assert any(a.startswith("light/turn_off") and '"all"' in a for a in appels[n:]) and ouverts(pg) == 0, appels[n:]
    pg.mouse.click(640, 120)   # parti : écran noir, un toucher le rallume
    pg.click(".tbT[data-t=mai]"); pg.click(".tbP button >> text=Bonjour"); pg.wait_for_timeout(500)
    pg.click(".tbT[data-t=mai]"); pg.click(".tbP button >> text=Mode discret"); assert pg.evaluate("document.body.classList.contains('mnDiscret')") and "Réunion" not in pg.inner_text("#mnLay .tbC")
    pg.click(".tbT[data-t=mai]"); pg.click(".tbT[data-t=rdv]"); assert "Réunion" not in pg.inner_text(".tbP")
    pg.click(".tbT[data-t=mai]"); pg.click(".tbP button >> text=Mode discret"); assert "Réunion" in pg.inner_text("#mnLay .tbC")
    pg.evaluate("JV_NET.cle = 'cle-fictive'; jvNetMaison = async () => ({ mode: 'schedule', pieces: [{ id: '1', nom: 'Salon', mesure: 19, consigne: 20, reglage: 'home' }] }); document.dispatchEvent(new Event('visibilitychange'))")
    pg.wait_for_timeout(1500); assert pg.locator(".tbP button >> text=Chauffage").count() == 1
    pg.wait_for_timeout(600); pg.screenshot(path="/home/claude/captures/ecran-maison.png")
    pg.click(".tbP button >> text=Chauffage"); pg.wait_for_timeout(500); assert pg.locator("#mnLay .mnChauf.on").is_visible() and "Salon" in pg.inner_text("#mnLay .mnChauf")
    pg.screenshot(path="/home/claude/captures/ecran-chauffage.png")
    pg.mouse.click(640, 120); assert not pg.locator("#mnLay .mnChauf").is_visible()
    # tuile Musique et télé : bibliothèque, lecture en cours, télécommande
    for bouton, contient in (("Bibliothèque", ""), ("En écoute", ""), ("Télécommande TV", "")):
        pg.click(".tbT[data-t=med]"); assert ouverts(pg) == 1
        if bouton == "Bibliothèque": pg.wait_for_timeout(600); pg.screenshot(path="/home/claude/captures/ecran-musique.png")
        pg.click(f".tbP button >> text={bouton}"); pg.wait_for_timeout(400); assert pg.locator("#mnLay .mnPan.on").count() == 1
        pg.click("#mnLay .mnPan .x")
    # la jaquette ne mord ni sur l'horloge, ni sur les tuiles, ni sur la carte
    E["media_player.era_300"] = ["playing", {"friendly_name": "Era 300", "media_title": "Titre fictif", "app_name": "Musique"}]
    pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(1000); assert pg.locator("#mnLay .mnAffiche").count() == 1; mise_en_page(pg, 1280, 800)
    pg.screenshot(path="/home/claude/captures/ecran-jaquette.png")
    # toucher la pochette : la fenêtre de lecture, avec pause ; « plein écran » reste
    pg.click(".mnAffiche .im"); pg.wait_for_timeout(500); n = len(appels)
    pg.click("#mnLay .mnPan button[data-a=pause]"); pg.wait_for_timeout(500); assert any(a.startswith("media_player/media_p") and "era_300" in a for a in appels[n:]), appels[n:]
    pg.click("#mnLay .mnPan .x"); pg.click(".mnAffiche .tout"); assert pg.locator(".mnAffiche.plein").count() == 1; pg.click(".mnAffiche .im"); assert pg.locator(".mnAffiche.plein").count() == 0
    E["media_player.era_300"] = ["idle", {"friendly_name": "Era 300"}]
    assert pg.locator(".tbM").count() == 1
    # « Nestor » : l'appli normale ; « écran maison » : retour
    pg.click(".tbN"); pg.wait_for_timeout(500); assert not pg.locator("#mnLay").count() and pg.locator("#tbRetour").is_visible()
    assert pg.evaluate("window.__rot") == ["any", "libre"] and teinte(pg) != "#010309"
    pg.click("#tbRetour"); pg.wait_for_timeout(500); assert pg.locator(".tbH").count() == 1 and not pg.locator("#tbRetour").is_visible()
    # hauteur réduite par les barres Android (paysage), puis rotation sans recharger
    pg = ouvre(1280, 720); mise_en_page(pg, 1280, 720)
    pg.set_viewport_size({"width": 800, "height": 1200}); pg.wait_for_timeout(1500); mise_en_page(pg, 800, 1200)
    # l'appli native sur la tablette : écran maison d'office, récepteur, aucune notification ni publication, micro = widget Claude
    pg = ouvre(1280, 800, maison=False, natif=True); pg.wait_for_timeout(8000)
    assert pg.evaluate("[!!document.querySelector('.tbH'), recepteur(), etatPubliant(), LN === null]") == [True, True, False, True]
    nat = pg.evaluate("window.__nat"); assert "keepScreen" in nat and not {"schedule", "createChannel", "requestPermissions", "geoSet", "filEcran", "fichesFlash"} & set(nat), nat
    assert pg.evaluate("window.__rot") == []
    pg.click(".tbM"); pg.wait_for_timeout(500); assert "assistant" in pg.evaluate("window.__nat") and "n'est pas installée" in pg.inner_text("body")
    # tablette verrouillée : « la déverrouiller » ouvre bien la saisie de la phrase secrète
    pg = ouvre(1280, 800)
    pg.evaluate("async () => { MEM.key = null; MEM.tok = null; await kvDel('cle'); $('regMemOpen').click(); }"); pg.wait_for_timeout(1500)
    assert pg.evaluate("[recepteur(), $('conv').classList.contains('show'), $('cvLock').style.display]") == [True, True, ""]
    # l'appli native sur un téléphone : rien ne change
    pg = ouvre(384, 832, maison=False, natif=True)
    assert pg.evaluate("[TAB_NATIVE, recepteur(), etatPubliant(), LN !== null, !!document.getElementById('tbRetour')]") == [False, False, True, True, False]
    # tablette Samsung qui demande le « site pour ordinateur » : mêmes réglages
    pg = ouvre(1280, 800, ua="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36")
    assert pg.evaluate("window.__rot") == ["any"] and teinte(pg) == "#010309"
    # iPad : ni rotation forcée ni couleur changée ; téléphone Android : pas de mode maison
    pg = ouvre(1112, 834, ua="Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/17.0 Safari/605.1.15")
    assert pg.evaluate("[!!document.getElementById('mnLay'), window.__rot.length, !!document.querySelector('.tbH')]") == [True, 0, False] and teinte(pg) != "#010309"
    pg = ouvre(384, 832)
    assert pg.evaluate("[!!document.getElementById('mnLay'), window.__rot.length, !!document.getElementById('mnBox')]") == [False, 0, False]
    print(json.dumps({"ok": True, "errors": errs}))
    br.close()
    if errs: sys.exit(1)

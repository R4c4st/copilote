# lot 110 Écran maison sur tablette Android (Galaxy Tab) : 1280x800 et 800x1280, rotation libérée, barre sombre, écran gardé allumé, rien de publié — Home Assistant simulé, données fictives
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
PORT = 8765
UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
CORS = {"access-control-allow-origin": "*", "access-control-allow-headers": "*"}
E = {"media_player.apple_tv": ["idle", {"friendly_name": "Apple TV"}], "media_player.era_300": ["idle", {"friendly_name": "Era 300"}]}
LISTE = [{"e": "media_player.apple_tv", "n": "Apple TV", "p": "", "a": ["onoff"], "c": 0}, {"e": "media_player.era_300", "n": "Era 300", "p": "", "a": ["lecture", "volume"], "c": 0}]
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
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers=CORS)
# chaque bloc de l'écran : dans la fenêtre, et aucun ne mord sur un autre
BLOCS = """() => ['.mnHorloge', '.mnDe', '.mnCard', '.mnBtns', '.mnClim'].flatMap(s => [...document.querySelectorAll('#mnLay ' + s)].map((e, i) => { const r = e.getBoundingClientRect(); return [s + i, r.left, r.top, r.right, r.bottom]; })).filter(b => b[3] > b[1])"""
def mise_en_page(pg, w, h):
    B = pg.evaluate(BLOCS)
    assert {".mnHorloge0", ".mnDe0", ".mnCard0", ".mnCard1", ".mnCard2", ".mnBtns0"} <= {b[0] for b in B}, B
    for n, x, y, x2, y2 in B: assert x >= 0 and y >= 0 and x2 <= w + 1 and y2 <= h + 1, (n, x, y, x2, y2, w, h)
    for i, a in enumerate(B):
        for b in B[i + 1:]: assert not (a[1] < b[3] - 1 and b[1] < a[3] - 1 and a[2] < b[4] - 1 and b[2] < a[4] - 1), ("chevauchement", w, h, a, b)
with sync_playwright() as p:
    br = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    errs = []
    def ouvre(w, h, ua=UA, maison=True):
        c = br.new_context(viewport={"width": w, "height": h}, screen={"width": w, "height": h}, user_agent=ua, has_touch=True, is_mobile=True, device_scale_factor=2)
        c.route(lambda u: not u.startswith("http://127.0.0.1"), lambda r: r.abort()); c.route("https://maison-fictive.example/**", ha); c.route("http://192.168.1.50:8123/**", lambda r: r.abort())
        pg = c.new_page(); pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.add_init_script(ESPION + init(maison, "localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_nuit','\"off\"'); "))
        pg.goto(f"http://127.0.0.1:{PORT}/index.html"); pg.wait_for_timeout(2000)
        return pg
    os.makedirs("/home/claude/captures", exist_ok=True)
    teinte = lambda pg: pg.evaluate("document.querySelector('meta[name=theme-color]').content")
    for w, h, nom in ((1280, 800, "tab-paysage"), (800, 1280, "tab-portrait")):
        pg = ouvre(w, h)
        pg.evaluate(MISE_EN_PLACE, LISTE); pg.wait_for_timeout(1500)
        pg.evaluate("document.body.classList.remove('mnVeille')"); pg.wait_for_timeout(1500)
        pg.screenshot(path=f"/home/claude/captures/{nom}.png")
        mise_en_page(pg, w, h)
        assert pg.evaluate("[recepteur(), etatPubliant(), window.__verrous > 0]") == [True, False, True]
        assert pg.evaluate("window.__rot") == ["any"] and teinte(pg) == "#010309", (pg.evaluate("window.__rot"), teinte(pg))
    # hauteur réduite par les barres Android (paysage), puis rotation sans recharger
    pg = ouvre(1280, 720); mise_en_page(pg, 1280, 720)
    pg.set_viewport_size({"width": 800, "height": 1200}); pg.wait_for_timeout(1500); mise_en_page(pg, 800, 1200)
    # en quittant : rotation et couleur de barre rendues
    pg.click("#mnLay .mnBtns button[title^=quitter]"); pg.click("#mnLay .mnBtns button[title^=quitter]"); pg.wait_for_timeout(500)
    assert pg.evaluate("window.__rot") == ["any", "libre"] and teinte(pg) != "#010309"
    # tablette Samsung qui demande le « site pour ordinateur » : mêmes réglages
    pg = ouvre(1280, 800, ua="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36")
    assert pg.evaluate("window.__rot") == ["any"] and teinte(pg) == "#010309"
    # iPad : ni rotation forcée ni couleur changée ; téléphone Android : pas de mode maison
    pg = ouvre(1112, 834, ua="Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/17.0 Safari/605.1.15")
    assert pg.evaluate("[!!document.getElementById('mnLay'), window.__rot.length]") == [True, 0] and teinte(pg) != "#010309"
    pg = ouvre(384, 832)
    assert pg.evaluate("[!!document.getElementById('mnLay'), window.__rot.length, !!document.getElementById('mnBox')]") == [False, 0, False]
    print(json.dumps({"ok": True, "errors": errs}))
    br.close()
    if errs: sys.exit(1)

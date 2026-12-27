# fond animé : le cerveau (un neurone par souvenir, rien de lisible), sa force, la case d'inclinaison
from playwright.sync_api import sync_playwright
def route(r):
    return r.continue_() if r.request.url.startswith("http://127.0.0.1") else r.fulfill(status=200, content_type="application/json", body="{}")
INIT = "if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: 'cle-fictive', vAuto: false }));"
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 412, "height": 900}); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    ok("mémoire fermée : rien n'est envoyé", ev("fondCerveau() === null"))
    ev("() => { MEM.key = {}; MEM.items.set('lieu-1', { id: 'lieu-1', t: 'Lieu habituel fictif', g: { nom: 'Golf Fictif' } }); MEM.items.set('s-2', { id: 's-2', t: 'Secret fictif' }); FI_CACHE = null; }")
    a = ev("fondCerveau()")
    ok("un neurone par souvenir", a and len(a) == 2, a)
    ok("que des nombres", a and all(isinstance(x, int) for n in a for x in n), a)
    ok("force de départ", a and a[0][1] == 20, a)
    ev("fiContexte('je vais au golf fictif')")
    c = ev("fondCerveau()")
    ok("la fiche resservie s'épaissit", c[0][1] == 30 and c[0][0] == a[0][0], c)
    ev("() => { const u = LS.get('copilote_synapses', {}); u['lieu-1'].t -= 900 * 864e5; LS.set('copilote_synapses', u); }")
    ok("elle s'estompe sans disparaître", ev("fondCerveau()[0][1]") == 20)
    ok("inclinaison suivie d'office", ev("CFG.fondGyro !== false"))
    ev("() => { $('fdGyro').checked = false; $('fdGyro').onchange({ target: $('fdGyro') }); }")
    ok("case retenue", ev("CFG.fondGyro === false"))
    print({"rate": rate, "errors": errs}); b.close()

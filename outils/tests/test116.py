# constellation en sphère : les points ont une profondeur, restent dans le cadre et suivent l'inclinaison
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
    ev("() => { stopListen(); idle(); S.items.unshift({ id: 'e1', title: 'Fictif', cat: 'tache', done: true, doneAt: Date.now(), created: Date.now() }); refreshStars(); }")
    pg.wait_for_timeout(2000)
    ok("profondeur", ev("Math.max(...PTS.map(p => p.z)) > .2 && Math.min(...PTS.map(p => p.z)) < -.2"))
    ok("dans le cadre", ev("PTS.concat(STARS).every(p => p.x > 0 && p.x < 320 && p.y > 0 && p.y < 320)"))
    ok("étoile placée", ev("STARS.length > 0 && isFinite(STARS[0].x)"))
    pg.screenshot(path="/tmp/s0.png")
    tilt = "g => { for (let i = 0; i < 3; i++) window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { beta: 40, gamma: g })); }"
    ev(tilt, 0); ev(tilt, 25); pg.wait_for_timeout(900)
    v = ev("cvPx"); ok("suit l'inclinaison", v > .6, v)
    for s in ["on", "think"]:
        ev(f"() => ringState('{s}')"); pg.wait_for_timeout(1500); pg.screenshot(path=f"/tmp/s_{s}.png")
    print({"rate": rate, "errors": errs}); b.close()

# la vue jour : sphère d'origine, arc du jour en bande de points (du lever au coucher, dorée là où c'est fait), plus de bleu/lilas, case inclinaison
from playwright.sync_api import sync_playwright
def route(r):
    return r.continue_() if r.request.url.startswith("http://127.0.0.1") else r.fulfill(status=200, content_type="application/json", body="{}")
INIT = "if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: 'cle-fictive', vAuto: false }));"
SEED = """() => { stopListen(); idle(); const t = today(), h = d => filHM(Date.now() + d * 60e3), n = Date.now();
  const it = (id, title, o) => Object.assign({ id, title, cat: 'tache', created: n, u: 2, due: t, done: false, notified: true, fixe: true }, o);
  S.items = [it('tot', 'Appeler le client', { time: h(20) }), it('tard', 'Ranger le stock', { time: h(180) })];
  save(); JOUR.on = true; refreshStars(); render(); }"""
# pixels de la bande : [allumés, dorés]
PIX = """() => { const c = $('bandeSoleil'), d = c.getContext('2d').getImageData(0, 0, c.width, c.height).data; let n = 0, or = 0;
  for (let i = 0; i < d.length; i += 4) if (d[i + 3] > 40) { n++; if (d[i] > d[i + 2] + 40) or++; } return [n, or]; }"""
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 390, "height": 844}, timezone_id="Europe/Paris"); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.clock.install(time="2026-06-16T10:00:00+02:00")
    pg.goto("http://127.0.0.1:8765/index.html"); pg.clock.run_for(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    ev(SEED); pg.clock.run_for(2000)
    ok("l'arc sans trait : la bande", ev("!!$('bandeSoleil') && !!$('cielJour') && !document.querySelector('#cielJour .cArc, #cielJour .cArcPasse') && !$('cerveauJour')"))
    ok("il porte le soleil, les tâches et les heures", ev("!!document.querySelector('#cielJour .cSolHit') && document.querySelectorAll('#cielJour .fP').length === 2 && document.querySelectorAll('#cielJour .fH').length === 2 && !!document.querySelector('#cielJour .cLab')"))
    avant = ev(PIX)
    ok("bande sans or", avant[0] > 150 and avant[1] == 0, avant)
    ev("() => { window.__sig = $('bandeSoleil').dataset.sig; window.__n = 0; const c = $('bandeSoleil').getContext('2d'), f = c.arc; c.arc = function () { window.__n++; return f.apply(this, arguments); }; cielPeint(); cielPeint(); }")
    ok("pas redessinée pour rien", ev("window.__n") == 0, ev("window.__n"))
    ev("() => { S.items.push({ id: 'ok', title: 'Mail envoyé', cat: 'tache', created: Date.now(), u: 2, due: today(), done: true, doneAt: Date.now() - 3600e3 }); save(); refreshStars(); render(); }"); pg.clock.run_for(1000)
    apres = ev(PIX)
    ok("faite : la bande se dore, sans grosse étoile", apres[1] > 5 and ev("!document.querySelector('#cielJour .fP.fait')"), apres)
    ev("() => { CFG.ville = 'Ville'; CFG.villeGeo = { v: 'Ville', lat: 48.69, lon: 6.18 }; cielPeint(); }")
    H = ev("[...document.querySelectorAll('#cielJour .fH')].map(e => e.textContent)")
    ok("aux bouts : lever et coucher du soleil", H[0].startswith("5 h") and H[1].startswith("21 h"), H)
    ok("plus de bleu ni de lilas", ev("typeof RGB_PRO === 'undefined' && PTS.every(p => !p.c)"))
    tilt = "g => { for (let i = 0; i < 3; i++) window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { beta: 40, gamma: g })); }"
    ev(tilt, 0); ev(tilt, 25); pg.clock.run_for(900)
    ok("suit l'inclinaison", ev("cvPx") > .6, ev("cvPx"))
    ev("() => { $('fdGyro').checked = false; $('fdGyro').onchange({ target: $('fdGyro') }); }")
    ev(tilt, -25); pg.clock.run_for(1500)
    ok("case décochée : ne bouge plus", abs(ev("cvPx")) < .02 and ev("cvTx") == 0, ev("[cvPx, cvTx]"))
    ev("() => { $('cielChk').checked = false; $('cielChk').onchange(); }"); pg.clock.run_for(500)
    ok("arc décoché : bande retirée", ev("!$('bandeSoleil') && !$('cielJour')"))
    print({"rate": rate, "errors": errs}); b.close()

# la sphère du jour : un amas par tâche (états, couleurs pro/perso), plus d'arc, des influx au lieu de traits, case inclinaison
from playwright.sync_api import sync_playwright
def route(r):
    return r.continue_() if r.request.url.startswith("http://127.0.0.1") else r.fulfill(status=200, content_type="application/json", body="{}")
INIT = "if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: 'cle-fictive', vAuto: false }));"
SEED = """() => { stopListen(); idle(); const t = today(), h = d => filHM(Date.now() + d * 60e3), n = Date.now();
  const it = (id, title, o) => Object.assign({ id, title, cat: 'tache', created: n, u: 2, due: t, done: false, notified: true, fixe: true }, o);
  putSpace('perso', { items: [it('pe', 'Cadeau fictif', { time: h(240) })], doneDays: [] });
  S.items = [it('ret', 'Devis en retard', { time: h(-90) }), it('tot', 'Appeler le client', { time: h(20) }), it('tard', 'Ranger le stock', { time: h(180) }), it('ok', 'Mail envoyé', { done: true, doneAt: n })];
  BM.ev[t] = [{ s: n + 120 * 60e3, e: n + 150 * 60e3, t: 'Réunion fictive' }];
  save(); JOUR.on = true; refreshStars(); render(); }"""
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 390, "height": 844}); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.clock.install(time="2026-12-28T10:00:00")
    pg.goto("http://127.0.0.1:8765/index.html"); pg.clock.run_for(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    ev(SEED); pg.clock.run_for(2000)
    A = ev("Object.fromEntries(AMAS.map(a => [a.id.startsWith('ag') ? 'ag' : a.id, [a.et, a.sp, a.pts.length]]))")
    ok("états", [A.get(k, [""])[0] for k in ["ret", "tot", "tard", "ok", "pe", "ag"]] == ["retard", "bientot", "attente", "faite", "attente", "attente"], A)
    ok("pro et perso mêlés", A.get("tot", [0, ""])[1] == "pro" and A.get("pe", [0, ""])[1] == "perso", A)
    ok("8 à 11 neurones", all(8 <= a[2] <= 11 for a in A.values()), A)
    ok("couleurs des neurones", ev("[RGB_PRO, RGB_PERSO, STAR_RGB, RGB_RETARD]") == ["110,160,255", "175,140,255", "232,180,88", "240,166,76"])
    ok("sphère mêlée", ev("[RGB_PRO, RGB_PERSO].every(c => [1, -1].every(s => PTS.some(p => p.c === c && p.su * s > 0)))"))
    ok("plus d'arc", ev("!document.querySelector('#cielJour .cArc, #cielJour .cArcPasse, #cielJour polyline:not(#cFant polyline), #cielJour line')"))
    ok("un seul nom, le plus actif", ev("[...document.querySelectorAll('#cielJour .cLab')].map(e => e.closest('.fP').dataset.id)") == ["tot"])
    ok("amas dans l'écran", ev("[...document.querySelectorAll('#cielJour .fP .hit')].every(e => { const r = e.getBoundingClientRect(); return r.left >= 0 && r.right <= 390; })"))
    ev("() => document.querySelector('#cielJour .fP[data-id=tard] .hit').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); pg.clock.run_for(300)
    ok("toucher : son nom et ses actions", ev("[[...document.querySelectorAll('#cielJour .cLab')].map(e => e.closest('.fP').dataset.id), !$('cielPop').hidden && !!$('cielPop').querySelector('[data-f=fait]')]") == [["tard"], True])
    ev("() => document.querySelector('#cielPop [data-f=fait]').click()"); pg.clock.run_for(100)
    ok("faite : décharge puis trace", ev("(a => a.et === 'faite' && a.ne > 0)(AMAS.find(a => a.id === 'tard'))"))
    pg.clock.run_for(3000)
    ev("() => document.querySelector('#pasBar [data-p=tout]').click()"); pg.clock.run_for(600)
    ok("tout voir : la liste avec les heures", ev("$('cielSh').classList.contains('show') && $('cielSh').querySelectorAll('[data-id]').length === AMAS.length && /\\d h/.test($('cielSh').textContent)"))
    ev("() => [...$('cielSh').querySelectorAll('[data-id]')].find(e => e.dataset.id.startsWith('ag')).click()"); pg.clock.run_for(600)
    ok("un rendez-vous d'agenda se touche", ev("!$('cielPop').hidden && $('cielPop').textContent.includes('Réunion fictive')"))
    tilt = "g => { for (let i = 0; i < 3; i++) window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { beta: 40, gamma: g })); }"
    ev(tilt, 0); ev(tilt, 25); pg.clock.run_for(900)
    ok("suit l'inclinaison", ev("cvPx") > .6, ev("cvPx"))
    ev("() => { $('fdGyro').checked = false; $('fdGyro').onchange({ target: $('fdGyro') }); }")
    ev(tilt, -25); pg.clock.run_for(1500)
    ok("case décochée : ne bouge plus", abs(ev("cvPx")) < .02 and ev("cvTx") == 0, ev("[cvPx, cvTx]"))
    print({"rate": rate, "errors": errs}); b.close()

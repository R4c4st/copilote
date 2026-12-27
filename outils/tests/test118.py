# le cerveau du jour : un point par tâche placé à son heure (états, couleurs), le retard retenu à gauche, le nom sous la sphère, case inclinaison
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
    A = ev("Object.fromEntries(AMAS.map(a => [a.id.startsWith('ag') ? 'ag' : a.id, [a.et, a.sp]]))")
    ok("états", [A.get(k, [""])[0] for k in ["ret", "tot", "tard", "ok", "pe", "ag"]] == ["retard", "bientot", "attente", "faite", "attente", "attente"], A)
    ok("pro et perso mêlés", A.get("tot", [0, ""])[1] == "pro" and A.get("pe", [0, ""])[1] == "perso", A)
    ok("dans l'ordre des heures", ev("AMAS.every((a, i) => !i || AMAS[i - 1].ms <= a.ms)"))
    ok("cerveau : neurones et faisceaux, pas de fibre", ev("CERV.N.length === 250 && CERV.F.length === 126 && $('cerveauJour').width === 390"))
    ok("couleurs", ev("[C_PRO, C_PERSO, C_FAITE, C_RETARD]") == ["95,212,255", "196,152,255", "255,199,92", "255,150,66"])
    ok("plus d'arc", ev("!document.querySelector('#cielJour .cArc, #cielJour .cArcPasse, #cielJour polyline:not(#cFant polyline), #cielJour line')"))
    X = "(id => { const r = document.querySelector('#cielJour .fP[data-id=' + id + '] .hit').getBoundingClientRect(); return r.left + r.width / 2; })"
    ok("l'heure qu'il est face à nous, l'avenir à droite", ev(f"Math.abs({X}('tot') - 195) < 45 && {X}('tard') > 250"))
    ok("en retard : retenue sur le bord gauche", ev(f"{X}('ret') < 195 - CIEL.b.R * .7"), ev(f"{X}('ret')"))
    ok("aucun texte sur la sphère", ev("!document.querySelector('#cielJour .fP text')"))
    ok("sous la sphère : la tâche du moment", ev("(l => l.dataset.id === 'tot' && /10 h 20/.test(l.textContent) && /appeler le client/.test(l.textContent) && [...l.querySelectorAll('text')].every(e => e.getBoundingClientRect().top >= $('cerveauJour').getBoundingClientRect().top + CIEL.b.cy + CIEL.b.R))(document.querySelector('#cielJour .fLab'))"), ev("document.querySelector('#cielJour .fLab').textContent"))
    ok("points dans l'écran", ev("[...document.querySelectorAll('#cielJour .fP .hit')].every(e => { const r = e.getBoundingClientRect(); return r.left + r.width / 2 >= 0 && r.left + r.width / 2 <= 390; })"))
    ev("() => document.querySelector('#cielJour .fP[data-id=tard] .hit').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); pg.clock.run_for(300)
    ok("toucher : ses actions", ev("!$('cielPop').hidden && !!$('cielPop').querySelector('[data-f=fait]')"))
    ev("() => document.querySelector('#cielPop [data-f=fait]').click()"); pg.clock.run_for(100)
    ok("faite : décharge puis trace", ev("(a => a.et === 'faite' && a.ne > 0)(AMAS.find(a => a.id === 'tard'))"))
    pg.clock.run_for(3000)
    ev("() => document.querySelector('#pasBar [data-p=tout]').click()"); pg.clock.run_for(600)
    ok("tout voir : la liste avec les heures", ev("$('cielSh').classList.contains('show') && $('cielSh').querySelectorAll('[data-id]').length === AMAS.length && /\\d h/.test($('cielSh').textContent)"))
    ev("() => [...$('cielSh').querySelectorAll('[data-id]')].find(e => e.dataset.id.startsWith('ag')).click()"); pg.clock.run_for(600)
    ok("un rendez-vous d'agenda se touche", ev("!$('cielPop').hidden && $('cielPop').textContent.includes('Réunion fictive')"))
    ev("() => { const so = document.querySelector('#cielJour .cSolHit'), o = { bubbles: true, pointerId: 1, clientY: 300 }; for (const [t, x] of [['pointerdown', 50], ['pointermove', 90], ['pointerup', 90]]) so.dispatchEvent(new PointerEvent(t, Object.assign({ clientX: x }, o))); }"); pg.clock.run_for(500)
    ok("imprévu : on tire le repère de maintenant", ev("FIL.imp.length === 1 && Math.abs(FIL.imp[0].e - FIL.imp[0].s - 120 * 60e3) < 5e3"), ev("FIL.imp"))
    ev("() => document.querySelector('#cielJour .fP[data-id=ok] .hit').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); pg.clock.run_for(300)
    ok("une faite se touche aussi", ev("!$('cielPop').hidden && $('cielPop').textContent.includes('Mail envoyé')"), ev("$('cielPop').textContent"))
    tilt = "g => { for (let i = 0; i < 3; i++) window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { beta: 40, gamma: g })); }"
    ev(tilt, 0); ev(tilt, 25); pg.clock.run_for(900)
    ok("suit l'inclinaison", ev("cvPx") > .6, ev("cvPx"))
    ev("() => { $('fdGyro').checked = false; $('fdGyro').onchange({ target: $('fdGyro') }); }")
    ev(tilt, -25); pg.clock.run_for(1500)
    ok("case décochée : ne bouge plus", abs(ev("cvPx")) < .02 and ev("cvTx") == 0, ev("[cvPx, cvTx]"))
    print({"rate": rate, "errors": errs}); b.close()

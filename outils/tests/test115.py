# atelier voix : comparaison, pauses, parcours complet, application — micro et serveurs simulés, données fictives
import json
from playwright.sync_api import sync_playwright
def route(r):
    u = r.request.url
    if u.startswith("http://127.0.0.1"): return r.continue_()
    if "tempo-voice" in u: return r.fulfill(status=200, content_type="application/json", body=json.dumps({"ok": True, "text": "le pont radio gambie on fonctionne", "month_usd": 0.01, "month_sec": 10, "cap_usd": 2}))
    if "api.anthropic.com" in u: return r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "Dit « en fait » pour se corriger."}], "usage": {"input_tokens": 1, "output_tokens": 1}}))
    return r.fulfill(status=200, content_type="application/json", body="{}")
INIT = "if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: 'cle-fictive', mkey: 'cle-fictive', vMode: 'voxtral', silence: 1, vAuto: false, profile: 'Camille Fictif, testeur' }));"
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox", "--use-fake-ui-for-media-stream", "--use-fake-device-for-media-stream"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 412, "height": 900}); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    ev("() => { stopListen(); idle(); }")
    v = ev("avCompare(\"Le pont radio Cambium fonctionne à 9 h\", \"le pont radio Gambie on fonctionne à neuf heures\")")
    ok("erreur repérée, chiffres ignorés", v["erreurs"] == [["Gambie on", "Cambium"]], v)
    v = ev("avPauses([...Array(10).fill(.2), ...Array(20).fill(.001), ...Array(10).fill(.2), ...Array(3).fill(.001), ...Array(10).fill(.2), ...Array(30).fill(.001)], .1)")
    ok("pause interne seule", v == [2], v)
    v = ev("avDelai([.5, .6, .8, 1.7])"); ok("délai conseillé", v == {"p90": 1.7, "sil": 2}, v)
    ok("bouton dans les réglages", ev("!!$('avOuvrir')"))
    ev("avOuvre()"); pg.wait_for_timeout(300)
    ok("écran ouvert", ev("!!$('atelier') && $('atelier').textContent.includes('1 sur')"))
    pg.click("#avGo"); pg.wait_for_timeout(2000)
    pg.screenshot(path="/tmp/atelier1.png")
    pg.click("#avGo"); pg.wait_for_timeout(2500)
    ok("écran suivant", ev("$('atelier').textContent.includes('2 sur')"), ev("$('atelier').textContent.slice(0, 200)"))
    ev("() => { avFerme(); avOuvre(); }"); ok("reprise où il en était", ev("$('atelier').textContent.includes('2 sur')"))
    ev("""() => { LS.set(AV_LS, { i: 999, R: [{ k: 'lire', attendu: 'le pont radio Cambium fonctionne', texte: 'le pont radio Gambie fonctionne', pauses: [] }, { k: 'libre', attendu: '', texte: 'en fait non', pauses: [.6, 1.7] }] }); avPeint(); }""")
    pg.screenshot(path="/tmp/atelier2.png")
    ok("métier coché, mot courant non", ev("avSur('Cambium') && !avSur('lundi') && !avSur('mails')"))
    pg.click("#avOk"); pg.wait_for_timeout(1500)
    v = ev("[CFG.silence, CFG.jvLexique, CFG.av.corr, CFG.av.style]")
    ok("appliqué", v[0] == 2 and v[1][0] == "Cambium" and v[2] == [["Gambie", "Cambium"]] and "en fait" in v[3], v)
    ok("transmis à Claude", ev("jvSysApprend().includes('« Gambie » → Cambium') && jvSysApprend().includes('façon de parler')"))
    ok("rapport sans texte", ev("jvRapportTech(7).then(t => t.includes('ATELIER VOIX') && !t.includes('Gambie'))"))
    print({"rate": rate, "errors": errs}); b.close()

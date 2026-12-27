# cerveau du fond : un neurone par personne ou chantier, renforcé par les échanges, inconnus proposés, rien de lisible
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
    ev("() => { MEM.key = {}; MEM.items.set('pe-1', { id: 'pe-1', t: 'Proche fictive', pe: { nom: 'Zoé Fictive', lien: 'soeur' } }); MEM.items.set('s-2', { id: 's-2', t: 'Souvenir ordinaire' }); putSpace('pro', { items: [{ id: 't1', title: 'Appeler Marc pour le devis', ch: 'Mairie Fictive', created: Date.now() }], doneDays: [] }); FI_CACHE = null; }")
    a = ev("fondCerveau()")
    ok("un proche et un chantier, pas les souvenirs ordinaires", a and len(a) == 2, a)
    ok("que des nombres", a and all(isinstance(x, int) for n in a for x in n), a)
    ev("() => { for (const j of [3, 2, 1]) cvbVoit([{ kind: 'chat', app: 'WhatsApp', who: 'Marc Inventé', body: 'x', at: new Date(Date.now() - j * 864e5).toISOString() }, { kind: 'chat', app: 'WhatsApp', who: 'Chronopost', body: 'x', at: new Date().toISOString() }]); cvbVoit([{ kind: 'chat', app: 'WhatsApp', who: 'Zoé', body: 'x', at: new Date().toISOString() }]); }")
    L = ev("cvbEnAttente().map(c => c[1].nom)")
    ok("proposé après 3 jours, pas le livreur", L == ["Marc Inventé"], L)
    a = ev("fondCerveau()")
    ok("le chemin d'un proche s'épaissit", a[0][1] == 30 and a[0][2] == 1, a)
    ok("pas encore entré sans son oui", len(a) == 2, a)
    ev("() => cvbChoix(cvbEnAttente()[0][0], 'pro')")
    a = ev("fondCerveau()")
    ok("entré côté pro", len(a) == 3 and a[1][2] == 0 and a[1][1] == 50, a)
    ok("relié à son chantier", len(a) == 3 and len(a[2]) == 4 and a[2][3] == a[1][0], [a, ev("cvbEnAttente()"), ev("cvbLit()"), ev("spaceState('pro').items.map(i => [i.title, i.ch])"), ev("fiches().map(f => [f.ty, f.nom])")])
    ev("() => { const x = cvbLit(); for (const k in x.c) x.c[k].t -= 900 * 864e5; cvbEcrit(x); }")
    ok("pâlit sans disparaître", [n[1] for n in ev("fondCerveau()")] == [20, 20, 20])
    ev("() => MEM.items.set('pe-9', { id: 'pe-9', t: 'Collègue fictif', pe: { nom: 'Paul Fictif', lien: 'collègue' } })")
    ok("un collègue est côté pro", [n[2] for n in ev("fondCerveau()")].count(1) == 1)
    ok("inclinaison suivie d'office", ev("CFG.fondGyro !== false"))
    ev("() => { $('fdGyro').checked = false; $('fdGyro').onchange({ target: $('fdGyro') }); }")
    ok("case retenue", ev("CFG.fondGyro === false"))
    print({"rate": rate, "errors": errs}); b.close()

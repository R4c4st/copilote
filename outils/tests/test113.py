# lot 2 · capter : débrief après appel (côté page), « note ça », « Pourquoi ? » — tout est simulé, données fictives
import json, sys
from playwright.sync_api import sync_playwright
INIT = """
window.__tn = []; window.__vecu = [];
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  return async o => { __tn.push([k, o || null]); return k === 'info' || k === 'webReady' ? { native: 58 } : k === 'vecu' ? { ok: true, l: __vecu, enCours: {} } : { ok: true }; };
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
if (!localStorage.getItem('zap_cfg')) localStorage.setItem('zap_cfg', JSON.stringify({ key: 'cle-fictive', cvFlux: false, vSay: '0', jvParle: false, profile: 'Camille Fictif, testeur', jvCurs84: true, jvCurseurs: { impertinence: 75, concision: 60, initiative: 75 } }));
"""
def route(r):
    u = r.request.url
    if u.startswith("http://127.0.0.1"): return r.continue_()
    if "api.anthropic.com" in u:
        appels.append(1); return r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "{}"}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
    return r.fulfill(status=200, content_type="application/json", body="{}")
appels = []
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"]); errs = []; rate = []
    pg = b.new_page(viewport={"width": 412, "height": 900}); pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route); pg.add_init_script(INIT)
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2500); ev = pg.evaluate
    def ok(nom, v, vu=""):
        if not v: rate.append([nom, vu])
    ev("() => { CFG.vAuto = false; CFG.l1Calme = { on: false }; saveCfg(); stopListen(); idle(); }")
    # A. débrief
    ev("() => { __tn.length = 0; FILM.sig = ''; return filMomentsSync(); }")
    v = ev("JSON.parse((__tn.find(x => x[0] === 'filMoments') || [0, { debrief: '{}' }])[1].debrief)"); ok("état transmis", v == {"on": True, "susp": False, "calme": ""}, v)
    ev("() => { $('debriefChk').checked = false; $('debriefChk').onchange(); __tn.length = 0; return filMomentsSync(); }")
    v = ev("JSON.parse((__tn.find(x => x[0] === 'filMoments') || [0, { debrief: '{}' }])[1].debrief)"); ok("case décochée transmise", v.get("on") is False, v)
    ev("appUrl('copilote://debrief?t=123&text=PIEGE&who=Intrus')"); pg.wait_for_timeout(1500)
    ok("lien forgé : rien", not ev("listening || S.items.some(i => /PIEGE|Intrus/.test(JSON.stringify(i)))"))
    t = ev("() => { const e = Date.now() - 60000; __vecu = [{ k: 'appel', s: e - 180000, e, t: 'Zoé Fictive' }]; return e; }")
    ev(f"appUrl('copilote://debrief?t={t}')"); pg.wait_for_timeout(1800)
    v = ev("listening && LISTEN_OPTS.cr && LISTEN_OPTS.cr.who"); ok("il écoute pour la bonne personne", v == "Zoé Fictive", v)
    ev("() => { finalTxt = 'elle veut un devis pour deux lecteurs'; validate(); }"); pg.wait_for_timeout(1500)
    v = ev("S.items.find(i => i.src === 'compte rendu')"); ok("débrief rattaché", v and v.get("avec") == "Zoé Fictive" and "Zoé Fictive" in v["title"], v)
    # B. note ça
    n = len(appels); n0 = ev("S.items.length")
    ev("capture('Note ça, rappeler le fournisseur demain', 'voix')"); pg.wait_for_timeout(800)
    v = ev("S.items[0]"); ok("note rangée avec la personne", ev("S.items.length") == n0 + 1 and v.get("avec") == "Zoé Fictive" and "après ton appel avec Zoé" in v["note"] and v["due"] and "note" not in v["title"].lower(), v)
    ok("sans IA", len(appels) == n, len(appels) - n)
    ev("() => { __vecu = [{ k: 'appel', s: 0, e: Date.now() - 16 * 60000, t: 'Zoé Fictive' }]; return capture('note-le : le code a changé', 'voix'); }"); pg.wait_for_timeout(500)
    v = ev("S.items[0]"); ok("appel trop ancien : personne", not v.get("avec") and "code" in v["title"].lower(), v)
    ok("« note le rendez-vous » n'est pas pris", ev("!L2_NOTE_RX.test('note le rendez-vous de mardi') && L2_NOTE_RX.test('Nestor, note ca il faut des piles')"))
    # C. pourquoi
    P = "o => l2Pourquoi(Object.assign({ created: Date.now() }, o))"
    for o, attendu in [({"src": "voix", "raw": "acheter du pain"}, "Dicté aujourd'hui à"), ({"src": "téléphone", "raw": "appel manqué Zoé", "note": "appel manqué à 10h00"}, "Appel manqué de Zoé"),
                       ({"src": "lecteur", "convApp": "WhatsApp", "convNom": "Zoé", "raw": "tu passes ?"}, "Tiré d'un message WhatsApp de Zoé"), ({"src": "compte rendu", "avec": "Zoé", "raw": "devis"}, "Débrief de ton appel avec Zoé"),
                       ({"src": "téléphone", "mail": {"to": "Zoé"}, "raw": "[SMS] De : Paul — reçu lundi 09:00\nsecret de Paul\n\n[WHATSAPP] De : Zoé — reçu lundi 10:00\ntu passes ?"}, "Tiré d'un message WhatsApp de Zoé"), ({"src": "inconnu"}, "Je ne sais pas")]:
        v = ev(P, o); ok("origine : " + attendu, attendu in v and "secret de Paul" not in v, v)
    ev("() => { S.items.unshift({ id: 'xss', title: 'Fictif', cat: 'tache', u: 1, created: Date.now(), src: 'messages', raw: '<img src=x onerror=window.__xss=1>' }); openEdit(S.items[0]); $('ePq').onclick(); }"); pg.wait_for_timeout(300)
    ok("texte échappé", ev("!window.__xss && !$('ePqTxt').hidden && $('ePqTxt').textContent.includes('<img')"))
    ev("() => { hide(); LEC.pile = [{ id: 'p1', k: 'faire', titre: 'Devis', nom: 'Zoé', app: 'WhatsApp', x: '<b>devis ?</b>' }]; lecPileOuvre(); }"); pg.wait_for_timeout(500)
    ev("document.querySelector('#lecL [data-pq]').click()")
    ok("proposition : pourquoi, sans la trier", ev("LEC.pile.length === 1 && document.querySelector('#lecL [data-pq] + p').textContent.includes('WhatsApp de Zoé') && !document.querySelector('#lecL [data-pq] + p b')"))
    print(json.dumps({"rates": rate, "errors": errs}, ensure_ascii=False, indent=1)); b.close()

#!/usr/bin/env python3
"""Le filet de Nestor (lot 2 de l'audit, 13/12/2026) : 16 scénarios vérifiés à chaque version, avant toute publication.

Tout est simulé : Claude, la mémoire chiffrée (copilote-memoire), Home Assistant. Données fictives, aucun réseau réel.
Lancer depuis n'importe où :  python3 outils/filet/filet.py            → vert (code 0) ou rouge (code 1)
                              python3 outils/filet/filet.py --panne    → casse exprès le rangement des dictées : le filet DOIT virer au rouge
Résultat détaillé : outils/filet/resultat.json (temps de chaque scénario en millisecondes)."""
import functools, http.server, json, os, re, socketserver, subprocess, sys, threading, time
from playwright.sync_api import sync_playwright

RACINE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(RACINE, "outils", "tests"))
from fx_maison import init, jour  # noqa: E402

PANNE = "--panne" in sys.argv
EXT = "https://maison-fictive.example"
DEMAIN = jour(1)

# ---------- un petit serveur pour la page (comme GitHub Pages) ----------
class Calme(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass
srv = socketserver.ThreadingTCPServer(("127.0.0.1", 0), functools.partial(Calme, directory=RACINE))
srv.daemon_threads = True
PORT = srv.server_address[1]
threading.Thread(target=srv.serve_forever, daemon=True).start()

# ---------- les faux services ----------
appels_claude, ha_services, coffre = [], [], {"rows": [], "refus": False}
HA_ETATS = {"person.moi": "home", "light.lampe_salon": "on", "switch.lampe_bureau": "on"}

def claude_reponse(texte=None, outils=None):
    c = []
    if texte: c.append({"type": "text", "text": texte})
    for o in outils or []: c.append({"type": "tool_use", "id": "toolu_%d" % len(appels_claude), "name": o[0], "input": o[1]})
    return {"id": "msg_faux", "type": "message", "role": "assistant", "model": "faux", "content": c,
            "stop_reason": "tool_use" if outils else "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}

def ids_de(systeme):
    return {m.group(2).strip(): m.group(1) for m in re.finditer(r"- id=([^ ]+) : ([^\[\(\n]+)", systeme)}

def faux_claude(q):
    sys_txt = q.get("system") if isinstance(q.get("system"), str) else json.dumps(q.get("system"), ensure_ascii=False)
    msgs = q.get("messages") or []
    dernier = json.dumps(msgs[-1]["content"], ensure_ascii=False) if msgs else ""
    appels_claude.append({"sys": sys_txt[:60], "outils": bool(q.get("tools")), "dit": dernier[:80]})
    if os.environ.get("FILET_DEBUG") and q.get("tools"): open("/tmp/filet_req_%d.json" % len(appels_claude), "w").write(json.dumps(q, ensure_ascii=False)[:200000])
    if "Réponds UNIQUEMENT en JSON" in sys_txt and '{"items"' in sys_txt:   # le tri d'une dictée
        ids = ids_de(sys_txt)
        trouve = lambda debut: next((v for k, v in ids.items() if k.startswith(debut)), None)
        if "pain" in dernier:
            return claude_reponse(json.dumps({"items": [{"title": "Acheter du pain", "sp": "perso", "cat": "courses", "ch": "", "u": 1, "due": None, "time": None, "note": ""}], "updates": []}))
        if "réunion" in dernier.lower():
            return claude_reponse(json.dumps({"items": [], "updates": [{"id": trouve("Réunion d'agence"), "due": DEMAIN, "time": "14:00"}]}))
        if "devis" in dernier:
            return claude_reponse(json.dumps({"items": [], "updates": [{"id": trouve("Envoyer le devis"), "done": True}]}))
        return claude_reponse('{"items":[],"updates":[]}')
    if q.get("tools"):   # la conversation avec Nestor (un seul Nestor : la dictée passe aussi par là, outil noter)
        der = msgs[-1]["content"] if msgs else ""
        if isinstance(der, list) and any(isinstance(x, dict) and x.get("type") == "tool_result" for x in der):
            return claude_reponse("C'est fait.")
        txt = der if isinstance(der, str) else "\n".join(x.get("text", "") for x in der if isinstance(x, dict))
        phrase = txt.split("</contexte>")[-1].strip().lower()
        ids = {m.group(2).strip(): m.group(1) for m in re.finditer(r"- id=(\S+) : ([^\n(]+)", txt)}
        trouve = lambda debut: next((v for k, v in ids.items() if k.startswith(debut)), None)
        if "pain" in phrase:
            return claude_reponse(None, [("noter", {"items": [{"title": "Acheter du pain", "sp": "perso", "cat": "courses", "u": 1}], "updates": []})])
        if "garagiste" in phrase:
            return claude_reponse(None, [("noter", {"items": [], "updates": [{"id": trouve("Prendre rendez-vous chez le garagiste"), "due": DEMAIN}]})])
        if "planning" in phrase:   # lot 98 : le planning dit, un chantier par jour
            return claude_reponse(None, [("noter_planning", {"jours": [{"date": DEMAIN, "journee": "chantiers", "chantiers": [{"nom": "Chantier Filet"}]}]})])
        if "sœur" in phrase:
            return claude_reponse(None, [("noter", {"items": [], "updates": [{"id": trouve("Rappeler ma sœur"), "done": True}]})])
        return claude_reponse("Demain : relancer le client pour le PV à 9 h 30.")
    return claude_reponse("{}")

def route(rt):
    u, m = rt.request.url, rt.request.method
    if u.startswith("http://127.0.0.1:%d" % PORT): return rt.continue_()
    if "api.anthropic.com" in u:
        return rt.fulfill(status=200, content_type="application/json", body=json.dumps(faux_claude(json.loads(rt.request.post_data or "{}"))))
    if "/functions/v1/copilote-memoire" in u:
        b = json.loads(rt.request.post_data or "{}")
        if b.get("action") in ("ecrire", "oublier") and coffre["refus"]:
            return rt.fulfill(status=429, content_type="application/json", body='{"error":"rate"}')
        if b.get("action") == "ecrire":
            coffre["rows"] += b.get("items", [])
            return rt.fulfill(status=200, content_type="application/json", body=json.dumps({"ok": True, "maj": [{"id": r["id"], "maj": "2026-12-13T10:00:00Z"} for r in b.get("items", [])]}))
        if b.get("action") == "liste": return rt.fulfill(status=200, content_type="application/json", body='{"ok":true,"rows":[],"plus":false}')
        return rt.fulfill(status=200, content_type="application/json", body='{"ok":true,"init":true,"sel":null,"maj":[]}')
    if u.startswith("http://192.168.1.50:8123"): return rt.abort()   # pas sur le Wi-Fi de la maison : l'adresse du dehors prend le relais
    if u.startswith(EXT):
        if u.endswith("/api/states"):
            return rt.fulfill(status=200, content_type="application/json", headers={"access-control-allow-origin": "*"},
                              body=json.dumps([{"entity_id": k, "state": v, "attributes": {"friendly_name": k}} for k, v in HA_ETATS.items()]))
        if "/api/services/" in u: ha_services.append(u.split("/api/services/")[1] + " " + (rt.request.post_data or ""))
        return rt.fulfill(status=200, content_type="application/json", headers={"access-control-allow-origin": "*"}, body="[]")
    return rt.fulfill(status=200, content_type="application/json", body="{}")

# ---------- les scénarios ----------
LISTE = [{"e": "light.lampe_salon", "n": "Lampe salon", "p": "salon", "a": ["onoff"], "c": 0},
         {"e": "switch.lampe_bureau", "n": "Lampe bureau", "p": "", "a": ["onoff"], "c": 0}]
res, erreurs_page = [], []

def scenario(nom):
    def deco(f):
        def lance(pg):
            t = time.time(); ok, detail = False, ""
            try: ok, detail = f(pg)
            except Exception as e: detail = "exception : " + str(e)[:200]
            res.append({"scenario": nom, "ok": bool(ok), "ms": int((time.time() - t) * 1000), "detail": detail})
        return lance
    return deco

def attend(pg, js, ms=8000):
    fin = time.time() + ms / 1000
    while time.time() < fin:
        if pg.evaluate(js): return True
        pg.wait_for_timeout(100)
    return False

def tous_items(pg):
    return pg.evaluate("['pro', 'perso'].flatMap(sp => spaceState(sp).items || [])")

@scenario("1. démarrage sans erreur")
def s1(pg):
    pg.goto("http://127.0.0.1:%d/index.html" % PORT)
    pret = attend(pg, "window.__nestorPret === true", 15000)
    t = pg.evaluate("Math.round(performance.now())")
    return pret and not erreurs_page, "page prête en %d ms" % t

@scenario("2. dictée → tâche rangée")
def s2(pg):
    pg.evaluate("capture('acheter du pain demain', 'voix')")
    ok = attend(pg, "['pro','perso'].some(sp => (spaceState(sp).items || []).some(i => /pain/i.test(i.title) && !i.done))")
    return ok, "« Acheter du pain » " + ("rangé" if ok else "absent")

@scenario("3. report d'une tâche")
def s3(pg):
    pg.evaluate("capture('décale le garagiste à demain', 'voix')")
    ok = attend(pg, "(spaceState('perso').items || []).some(i => /garagiste/.test(i.title) && i.due === '%s')" % DEMAIN)
    return ok, "garagiste " + ("au " + DEMAIN if ok else "pas déplacé")

@scenario("4. « c'est fait »")
def s4(pg):
    pg.evaluate("capture('c’est fait, j’ai rappelé ma sœur', 'voix')")
    ok = attend(pg, "(spaceState('perso').items || []).some(i => i.title === 'Rappeler ma sœur' && i.done)")
    return ok, "« Rappeler ma sœur » " + ("cochée" if ok else "pas cochée")

@scenario("5. question à Nestor")
def s5(pg):
    pg.evaluate("JV.view = []; cvSend('qu’est-ce que j’ai demain ?', {})")
    ok = attend(pg, "JV.view.some(v => v.r === 'a' && /relancer le client/.test(v.t))", 10000)
    return ok, "réponse " + ("affichée" if ok else "absente") + " · %d appel(s) à Claude simulé" % len([a for a in appels_claude if a["outils"]])

@scenario("6. maison : « Nestor, éteins la lampe salon »")
def s6(pg):
    pg.evaluate("""async (L) => { const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', '%s'); if (r.st !== 'ok') throw new Error(r.st);
      MEM.mo.set('m1', { k: 'maison', m: Date.now(), L }); await haCxLit(); }""" % EXT, LISTE)
    avant = len(ha_services)
    pg.evaluate("capture('Nestor, éteins la lampe salon', 'voix')")
    ok = attend(pg, "true") and (pg.wait_for_timeout(1500) or True) and any("turn_off" in x and "lampe_salon" in x for x in ha_services[avant:])
    return ok, "Home Assistant : " + ("; ".join(x[:60] for x in ha_services[avant:]) or "aucun appel")

@scenario("7. « je pars » en conversation : tout s'éteint")
def s11(pg):
    avant = len(ha_services)
    pg.evaluate("localStorage.removeItem('copilote_parti'); JV.busy = false; cvSend('je pars', {})")
    ok = attend(pg, "((LS.get('copilote_parti', null) || {}).v) === true") and (pg.wait_for_timeout(1200) or True)
    vus = ha_services[avant:]
    lum = any(x.startswith("light/turn_off") and ('"all"' in x or "lampe_salon" in x) for x in vus); musique = any("media_pause" in x and '"all"' in x for x in vus)
    return ok and lum and musique, "écran maison prévenu : %s · lumières : %s · musique : %s" % ("oui" if ok else "non", "oui" if lum else "non", "oui" if musique else "non")

EVTS = "() => [...(LS.get('copilote_jrn_att', []) || []), ...[...MEM.jrn.values()].flatMap(o => o.e || [])]"

@scenario("11. report par tous les chemins → ligne datée")
def s12(pg):
    # a) un chemin qui ne comptait pas (notification, glissement du Fil, outil de Nestor) : une écriture directe de l'espace
    n = pg.evaluate("""() => { const st = spaceState('perso'), it = st.items.find(i => /garagiste/.test(i.title)); const n0 = +it.ppN || 0;
      it.due = '%s'; putSpace('perso', st); return [n0, +spaceState('perso').items.find(i => /garagiste/.test(i.title)).ppN || 0]; }""" % jour(3))
    pg.wait_for_timeout(300)
    ev = [e for e in pg.evaluate(EVTS) if e.get("ty") == "reporte" and "garagiste" in e.get("x", "")]
    ok_a = n[1] == n[0] + 1 and any(e.get("ap") == jour(3) and e.get("n") == n[1] for e in ev)
    # b) au toucher, avec une raison : compté une seule fois, raison gardée
    pg.evaluate("""() => { const st = spaceState('perso'), it = st.items.find(i => /garagiste/.test(i.title)); it.due = today(); it.time = '08:00'; putSpace('perso', st);
      openPostpone(spaceState('perso').items.find(i => /garagiste/.test(i.title))); }""")
    pg.wait_for_timeout(300)
    n2 = pg.evaluate("+spaceState('perso').items.find(i => /garagiste/.test(i.title)).ppN || 0")
    pg.evaluate("""() => { [...document.querySelectorAll('#ppPq button')].find(b => b.textContent === 'pas le temps').click();
      [...document.querySelectorAll('#ppList button')].find(b => /demain matin/.test(b.textContent)).click(); }"""); pg.wait_for_timeout(400)
    n3 = pg.evaluate("+spaceState('perso').items.find(i => /garagiste/.test(i.title)).ppN || 0")
    ev = [e for e in pg.evaluate(EVTS) if e.get("ty") == "reporte" and e.get("so") == "toucher"]
    ok_b = n3 == n2 + 1 and any(e.get("r") == "pas le temps" for e in ev)
    rap = pg.evaluate("(() => { const L = []; jvRapportJournal(0, L); return L.join('\\n'); })()")
    ok_b = ok_b and "reports par chemin" in rap and "pas le temps" in rap
    return ok_a and ok_b, "chemin direct : compteur %d → %d, ligne %s · toucher : compteur %d → %d, raison %s" % (
        n[0], n[1], "datée" if ok_a else "ABSENTE", n2, n3, "gardée" if ok_b else "PERDUE")

@scenario("13. fiches : « ma mère » = « maman », « Parc » = « la Clinique » (sans réseau)")
def s13(pg):
    r = pg.evaluate("""() => {
      MEM.items.set('fiche-mere', { id: 'fiche-mere', t: 'Hélène Martin, sa mère', d: 'perso', q: '2026-12-01', pe: { nom: 'Hélène Martin', lien: 'mère' } });
      MEM.items.set('fiche-soeur', { id: 'fiche-soeur', t: 'Claire, sa sœur', d: 'perso', q: '2026-12-01', pe: { nom: 'Claire Martin', lien: 'sœur' } });
      MEM.items.set('souv-clinique', { id: 'souv-clinique', t: "Baie de brassage de l'Clinique du Parc : 3 switchs à reprendre au 1er étage", d: 'pro', q: '2026-12-02' });
      const st = spaceState('pro'); st.items.unshift({ id: 'tache-parc', title: 'Reprendre la baie de brassage', ch: 'Clinique du Parc', sp: 'pro', done: false, u: 2, created: Date.now() }); putSpace('pro', st);
      FI_CACHE = null;
      const id = t => (fichesDans(t)[0] || { f: {} }).f.id || null;
      return { mere: id('il faut que je rappelle ma mère'), maman: id('rappeler maman ce soir'), soeur: id('ma sœur vient dimanche'),
        parc: id('où en est Parc ?'), clinique: id("le rapport pour la Clinique"), grandmere: id('ma grand-mère'),
        souv: memSearch('où en est Parc ?', 5).map(i => i.id), ctx: cvSouvenirs('où en est Parc ?', 7000).slice(0, 600) }; }""")
    sur = pg.evaluate("""async () => { const r = await fiSurnomAjoute({ fiche: 'Parc', surnom: "l'hôpital" }); return [r.ok === true, (fichesDans("je passe à l'hôpital demain")[0] || { f: {} }).f.id || null]; }""")
    r["surnom"] = sur
    ui = pg.evaluate("""() => { fiOuvre('ch:clinique du parc'); const t = document.getElementById('fiche').textContent; hide();
      return [/Reprendre la baie de brassage/.test(t), /hôpital/.test(t), !!document.getElementById('mFiches')]; }""")
    r["ui"] = ui
    ok = all(ui) and sur[0] and sur[1] == "ch:clinique du parc" and r["mere"] == "fiche-mere" == r["maman"] and r["soeur"] == "fiche-soeur" and r["parc"] == r["clinique"] == "ch:clinique du parc" \
        and r["grandmere"] is None and "souv-clinique" in r["souv"] and "Reprendre la baie de brassage" in r["ctx"]
    return ok, "ma mère→%s · maman→%s · Parc→%s · la Clinique→%s · grand-mère→%s · souvenir trouvé : %s · contexte : %s" % (
        r["mere"], r["maman"], r["parc"], r["clinique"], r["grandmere"], "oui" if "souv-clinique" in r["souv"] else "non", "oui" if "baie de brassage" in r["ctx"] else "non") + " · surnom ajouté « l'hôpital » → %s · écran fiche : %s" % (r["surnom"][1], "ok" if all(r["ui"]) else r["ui"])

@scenario("16. santé hors délai : la vraie raison, rien d'accusé")
def s16(pg):
    r = pg.evaluate("""() => { const d = { nuits: [], pas: [], poids: [], repos: [], seances: [], perms: [], manque: { sommeil: 'delai' } };
      jvSanteNote(d); const b = jvSanteResume(d, 7); return { m: (b.manque || []).join(' '), c: jvSanteCourt(d), f: jvSanteFraicheur(d) }; }""")
    ok = all("ne répond pas" in x and "Garmin" not in x for x in (r["m"], r["c"])) and r["f"] is None
    return ok, "bilan et réglages : " + ("la vraie raison" if ok else r["m"][:120])

@scenario("8. texto de colis rangé une seule fois")
def s7(pg):
    t = "Votre colis est disponible au relais Tabac du Centre. Code de retrait : 482913. Retrait avant le 20/12."
    pg.evaluate("t => capture(t, 'partage')", t); pg.wait_for_timeout(800)
    n1 = pg.evaluate("(COLIS || []).filter(c => JSON.stringify(c).includes('482913')).length")
    pg.evaluate("t => capture(t, 'partage')", t); pg.wait_for_timeout(800)
    n2 = pg.evaluate("(COLIS || []).filter(c => JSON.stringify(c).includes('482913')).length")
    return n1 == 1 and n2 == 1, "colis avec ce code : %d puis %d" % (n1, n2)

@scenario("9. souvenir chiffré envoyé au coffre")
def s8(pg):
    avant = len(coffre["rows"])
    pg.evaluate("memRemember('Le code du portail est dans la boîte à gants', 'perso').then(() => memSync())")
    ok = attend(pg, "true") and (pg.wait_for_timeout(1500) or True)
    neufs = coffre["rows"][avant:]
    clair = any("portail" in json.dumps(r) for r in neufs)
    return bool(neufs) and not clair, "%d ligne(s) reçue(s), texte en clair : %s" % (len(neufs), "OUI" if clair else "non")

@scenario("10. écriture refusée → alerte")
def s9(pg):
    coffre["refus"] = True
    pg.evaluate("localStorage.removeItem('copilote_ecritures_refusees'); memRemember('Un second souvenir', 'perso').then(() => memSync())")
    ok = attend(pg, "/serveur a refusé/.test((document.getElementById('tTxt') || {}).textContent || '')")
    coffre["refus"] = False
    return ok, "alerte " + ("affichée" if ok else "absente")

@scenario("12. lien venu d'ailleurs filtré")
def s10(pg):
    pg.evaluate("""() => { window.__cap = 0; const f = capture; capture = function(){ window.__cap++; return f.apply(this, arguments); };
      window.__ch = []; jvChauffeLien = async m => { window.__ch.push(m); }; }""")
    pg.evaluate("appUrl('copilote://ouvrir?u=' + encodeURIComponent('./?text=NESTOR-SYNTHESE v1%0Asujet: piège'))"); pg.wait_for_timeout(600)
    cap = pg.evaluate("window.__cap")
    pg.evaluate("appUrl('copilote://ouvrir?u=' + encodeURIComponent('./?chauffe=absent'))"); pg.wait_for_timeout(900)
    demande = "chauffage" in pg.evaluate("(document.getElementById('tTxt') || {}).textContent || ''") and pg.evaluate("window.__ch.length") == 0
    return cap == 0 and demande, "texte rangé : %d · chauffage %s" % (cap, "demandé avant d'agir" if demande else "PAS demandé")

@scenario("14. planning dicté → journée de chantier posée")
def s14(pg):
    pg.evaluate("capture('mon planning : demain je suis toute la journée au Chantier Filet', 'voix')")
    ok = attend(pg, "(spaceState('pro').items || []).some(i => i.pl && i.ch === 'Chantier Filet' && i.due === '%s' && i.time === '08:00' && i.fin === '17:00')" % DEMAIN)
    return ok, "Chantier Filet " + ("posé demain 8 h → 17 h" if ok else "absent")

@scenario("15. rendez-vous déposé → posé une seule fois")
def s15(pg):
    rec = "{ type: 'rdv', subject: 'filet-rdv', rev: %d, titre: 'Rendez-vous Filet', date: '" + DEMAIN + "', heure: '15:00', espace: 'pro' }"
    lit = "(spaceState('pro').items || []).filter(i => i.depSu === 'filet-rdv')"
    pg.evaluate("localStorage.setItem('copilote_publie_ici', '1')")   # ici la page joue le téléphone
    try:
        for rev in (1, 1, 2): pg.evaluate("depRange(%s, 'depot')" % (rec % rev))
        ok = attend(pg, "%s.length === 1 && %s[0].cat === 'rdv' && %s[0].time === '15:00'" % (lit, lit, lit))
    finally: pg.evaluate("localStorage.removeItem('copilote_publie_ici')")
    return ok, "Rendez-vous Filet " + ("posé une fois" if ok else "absent ou doublé")

# ---------- le passage ----------
CHROME = next((c for c in ("/usr/bin/google-chrome", "/usr/bin/google-chrome-stable") if os.path.exists(c)), None)
with sync_playwright() as p:
    b = p.chromium.launch(executable_path=CHROME, args=["--no-sandbox"]) if CHROME else p.chromium.launch(args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900})
    pg.on("pageerror", lambda e: erreurs_page.append(str(e)[:200]))
    pg.route("**/*", route)
    cfg = {"key": "sk-ant-factice", "cvFlux": False, "jvBrief": False}
    extra = "localStorage.setItem('copilote_info20','1'); localStorage.setItem('zap_cfg', %s);" % json.dumps(json.dumps(cfg))
    pg.add_init_script(init(maison=False, extra=extra))
    s1(pg)
    if PANNE: pg.evaluate("captureFin = () => true")   # ce qui est compris n'est plus rangé : le scénario 2 doit échouer
    pg.evaluate("""async () => { MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); MEM.tok = 'x'.repeat(43); CFG.key = 'sk-ant-factice'; }""")
    for s in (s2, s3, s4, s5, s6, s11, s7, s8, s9, s12, s10, s13, s14, s15, s16): s(pg)
    b.close()
srv.shutdown()

vert = all(r["ok"] for r in res) and not erreurs_page
mi = subprocess.run([sys.executable, os.path.join(RACINE, "outils", "mots_interdits.py")], capture_output=True, text=True)
print(mi.stdout.strip()[-1500:])
if mi.returncode != 0: vert = False
sortie = {"vert": vert, "panne_volontaire": PANNE, "scenarios": res, "erreurs_page": erreurs_page, "appels_claude": appels_claude[:30]}
with open(os.path.join(os.path.dirname(__file__), "resultat-panne.json" if PANNE else "resultat.json"), "w") as f: json.dump(sortie, f, ensure_ascii=False, indent=1)
for r in res: print(("✔" if r["ok"] else "✘"), r["scenario"].ljust(46), str(r["ms"]).rjust(6), "ms ·", r["detail"])
if erreurs_page: print("erreurs de la page :", *erreurs_page[:5], sep="\n  ")
print("FILET", "VERT" if vert else "ROUGE", "(panne volontaire)" if PANNE else "")
sys.exit(0 if vert else 1)

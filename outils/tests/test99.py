# 17/12/2026 (lot chauffage) : retour à la maison. Le planning est remis et dit seulement après la confirmation de Netatmo ;
# un échec est dit avec sa raison ; « je suis rentré » avec le chauffage en absent appelle bien Netatmo, et déjà au planning le dit.
# Netatmo simulé par interception de route (aucun réseau réel, données fictives).
import json, os
from playwright.sync_api import sync_playwright
BASE = os.environ.get("NESTOR_BASE", "http://127.0.0.1:8765")
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_info20','1');")
    S = {"mode": "away", "echec": False, "appels": []}
    def route(rt):
        u = rt.request.url
        if u.startswith(BASE): return rt.continue_()
        if "copilote-netatmo" in u:
            if rt.request.method == "OPTIONS": return rt.fulfill(status=200, headers={"access-control-allow-origin": "*", "access-control-allow-headers": "*"}, body="")
            b_ = json.loads(rt.request.post_data or "{}"); S["appels"].append(b_.get("action") + ":" + str(b_.get("mode", "")))
            h = {"access-control-allow-origin": "*", "content-type": "application/json"}
            if b_.get("action") == "maison": return rt.fulfill(status=200, headers=h, body=json.dumps({"ok": True, "maison": {"id": "h", "nom": "Maison", "mode": S["mode"], "pieces": [], "plannings": []}}))
            if b_.get("action") == "mode":
                if S["echec"]: return rt.fulfill(status=502, headers=h, body=json.dumps({"error": "netatmo", "detail": "Netatmo est resté en absent"}))
                S["mode"] = {"schedule": "schedule", "away": "away", "hg": "hg"}[b_["mode"]]; return rt.fulfill(status=200, headers=h, body=json.dumps({"ok": True, "mode": S["mode"], "confirme": True}))
        return rt.fulfill(status=200, content_type="application/json", body="{}")
    pg.route("**/*", route)
    pg.goto(BASE + "/index.html"); pg.wait_for_timeout(2500)
    pg.evaluate("() => { JV_NET = { cle: 'cle-fictive' }; }")
    ev = lambda: pg.evaluate("async () => (await maisonScene('rentre')).dit")
    # a. en absent : appel « planning » puis phrase de confirmation
    S["mode"] = "away"; S["appels"].clear(); d = ev()
    r["a_appel_planning"] = "mode:schedule" in S["appels"] and S["mode"] == "schedule"
    r["a_dit_remis"] = "remis sur le planning" in d and "pas pu" not in d
    # b. déjà au planning : pas d'appel mode, le dit
    S["appels"].clear(); d = ev()
    r["b_deja"] = "déjà en route" in d and "mode:schedule" not in S["appels"]
    # c. échec de Netatmo : message d'échec avec la raison, jamais « remis »
    S["mode"] = "away"; S["echec"] = True; S["appels"].clear(); d = ev()
    r["c_echec"] = "pas pu repasser en marche" in d and "resté en absent" in d and "remis sur le planning" not in d
    # d. l'outil chauffage_mode renvoie la raison
    t = pg.evaluate("async () => await toolChauffageMode({ mode: 'planning' })")
    r["d_outil_echec"] = "resté en absent" in str(t.get("erreur", ""))
    # e. notification du lien « touche pour annuler » : échec dit avec la raison, succès seulement après confirmation
    S["echec"] = False; S["mode"] = "away"
    pg.evaluate("async () => { await jvChauffeLien('planning'); }"); pg.wait_for_timeout(300)
    r["e_lien_ok"] = pg.evaluate("() => /remis sur votre planning/.test(document.body.innerText)")
    S["echec"] = True; S["mode"] = "away"
    pg.evaluate("async () => { await jvChauffeLien('planning'); }"); pg.wait_for_timeout(300)
    r["e_lien_echec"] = pg.evaluate("() => /n'a pas pu repasser en marche/.test(document.body.innerText)")
    # f. la consigne de l'IA dit de regarder l'état puis de remettre le planning / de dire « déjà en route »
    src = pg.evaluate("async () => (await (await fetch(location.href)).text())")
    r["f_consigne"] = "déjà en route" in src and "regarde d'abord l'état" in src
    r["errors"] = errs
    b.close()
print(json.dumps(r, ensure_ascii=False))

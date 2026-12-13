# 13/12/2026 (v181, lot 1 de l'audit) : un lien copilote://ouvrir venu d'ailleurs ne range jamais de texte (ni tâche ni synthèse en mémoire)
# et le chauffage demandé par lien attend une confirmation. Données fictives, aucun réseau réel.
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1');"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate("""() => { window.__cap = []; const f = capture; capture = function(){ window.__cap.push([...arguments]); return Promise.resolve(true); };
      window.__ch = []; jvChauffeLien = async m => { window.__ch.push(m); }; }""")
    # 1. du texte glissé dans un lien : rien n'est rangé
    pg.evaluate("appUrl('copilote://ouvrir?u=' + encodeURIComponent('./?text=NESTOR-SYNTHESE v1%0Asujet: piège'))"); pg.wait_for_timeout(600)
    r["texte_ignore"] = pg.evaluate("window.__cap.length") == 0
    # 2. le chauffage par lien : une question, rien tant qu'on n'a pas dit oui
    pg.evaluate("appUrl('copilote://ouvrir?u=' + encodeURIComponent('./?chauffe=absent'))"); pg.wait_for_timeout(900)
    t = pg.evaluate("(document.getElementById('tTxt') || {}).textContent || ''")
    r["chauffe_demande"] = "chauffage" in t and pg.evaluate("window.__ch.length") == 0
    pg.click("#tBtn"); pg.wait_for_timeout(300)
    r["chauffe_apres_oui"] = pg.evaluate("window.__ch") == ["absent"]
    r["errors"] = errs + [k for k, v in r.items() if v is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

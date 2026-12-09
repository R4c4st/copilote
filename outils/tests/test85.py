# lot v156 : écran maison, iPad 1112x834 (données fictives)
import json, time
from playwright.sync_api import sync_playwright
T = time.strftime("%Y-%m-%d")
items = [
 {"id":"a1","title":"Appeler le plombier","cat":"perso","u":3,"due":T,"time":"10:30","done":False},
 {"id":"a2","title":"Rendre le devis Dupont","cat":"pro","u":2,"due":T,"time":"15:00","done":False},
 {"id":"a3","title":"Dentiste","cat":"perso","u":2,"due":"2999-01-01","done":False},
 {"id":"d1","title":"Fait 1","cat":"pro","u":2,"due":T,"done":True,"doneAt":int(time.time()*1000)},
 {"id":"d2","title":"Fait 2","cat":"pro","u":3,"due":T,"done":True,"doneAt":int(time.time()*1000)},
]
def run(p, name, extra, shot):
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    c = b.new_context(viewport={"width":1112,"height":834}, device_scale_factor=1)
    pg = c.new_page(); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    st = {"items": items + extra, "doneDays": []}
    pg.add_init_script("localStorage.setItem('zap_state', %s); localStorage.setItem('copilote_maison','\"on\"');" % json.dumps(json.dumps(st)))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2500)
    assert pg.locator("#maison").count() == 1, "overlay absent"
    txt = pg.inner_text("#maison")
    pg.screenshot(path=shot)
    b.close(); return txt, errs
with sync_playwright() as p:
    t, e = run(p, "jour", [], "/tmp/mn_jour.png"); print(t.replace("\n"," | ")); assert "Appeler le plombier" in t and "étoiles allumées" in t; assert not e, e
    t, e = run(p, "alerte", [{"id":"r1","title":"Facture en retard","cat":"pro","u":3,"due":"2020-01-01","done":False}], "/tmp/mn_alerte.png"); assert "en retard" in t.lower() and "Facture en retard" in t; assert not e, e
    print("OK")

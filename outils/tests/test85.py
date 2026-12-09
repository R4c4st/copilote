# lot v163 : écran maison = le vrai accueil en grand, iPad 1112x834 (données fictives)
import json, time, datetime
from playwright.sync_api import sync_playwright
T = time.strftime("%Y-%m-%d"); now = int(time.time()*1000)
items = [{"id":"a1","title":"Appeler le plombier","cat":"perso","u":3,"due":T,"time":"11:30","done":False},
         {"id":"a3","title":"Dentiste","cat":"perso","u":2,"due":"2999-01-01","done":False}] + \
        [{"id":"d%d"%i,"title":"Fait","cat":"pro","u":2,"done":True,"doneAt":now-i*1000} for i in range(3)]
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width":1112,"height":834}); errs = []
    pg.clock.install(time=datetime.datetime.now().replace(hour=10, minute=30))   # en journée : hors veille, les cartes se touchent
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('zap_state', %s); localStorage.setItem('copilote_maison','\"on\"'); localStorage.setItem('copilote_info20','1');" % json.dumps(json.dumps({"items":items,"doneDays":[]})))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.clock.run_for(3000); pg.wait_for_timeout(500)
    assert pg.evaluate("document.body.classList.contains('maison')"), "body.maison absent"
    k = pg.evaluate("[CVK, cvR, parseInt(getComputedStyle($('constel')).width)]"); print(k)
    assert k[0] > 1.2 and k[1] < 1 and k[2] > 380
    t = pg.inner_text("#mnLay"); print(t.replace("\n", " | "))
    assert "Appeler le plombier" in t and "À NE PAS OUBLIER" in t.upper()
    assert pg.evaluate("STARS.length") == 3
    assert pg.evaluate("LS.get('copilote_recepteur','off')") == "on" and pg.evaluate("etatPubliant()") is False
    pg.click(".mnCard >> nth=0"); pg.clock.run_for(800); pg.wait_for_timeout(300)
    assert pg.evaluate("document.body.classList.contains('tiroir-ouvert')")
    assert not errs, errs
    print("OK")

# lot v168 : le chauffage en verre sur l'écran maison (Netatmo simulé, données fictives)
import sys, json, datetime; sys.path.insert(0, __import__('os').path.dirname(__file__))
from fx_maison import init   # données fictives
from playwright.sync_api import sync_playwright
MAISON = {"ok": True, "maison": {"nom": "Maison", "mode": "schedule", "pieces": [
  {"id": "1", "nom": "Salon", "mesure": 19.5, "consigne": 20, "reglage": "schedule"},
  {"id": "2", "nom": "Chambre", "mesure": 17.8, "consigne": 17, "reglage": "schedule"},
  {"id": "3", "nom": "Bureau", "mesure": 18.6, "consigne": 19, "reglage": "manual", "jusqua": 1796900000000}], "plannings": [{"nom": "Hiver", "actif": True}]}}
appels = []
def netatmo(route):
    b = json.loads(route.request.post_data or "{}"); appels.append(b.get("action"))
    route.fulfill(status=200, content_type="application/json", body=json.dumps(MAISON if b.get("action") == "maison" else {"ok": True}), headers={"access-control-allow-origin": "*"})
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 1112, "height": 834}, device_scale_factor=2); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/functions/v1/copilote-netatmo", netatmo)
    pg.route("**/r4c4st.github.io/copilote/fonds/**", lambda r: r.fulfill(path="/home/claude/copilote/fonds/" + r.request.url.split("/fonds/")[1], headers={"access-control-allow-origin": "*"}))
    pg.clock.install(time=datetime.datetime.now().replace(hour=19, minute=40))
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1'); localStorage.setItem('copilote_net', JSON.stringify({cle:'cle-fictive'}));"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.clock.run_for(4000); pg.wait_for_timeout(1500)
    pg.screenshot(path="/tmp/p_salon.png")
    pg.click("#mnLay .mnClim"); pg.clock.run_for(1500); pg.wait_for_timeout(800)
    pg.click("#mnLay .mnChauf button[data-a=plus][data-p='1']"); pg.wait_for_timeout(300)
    pg.screenshot(path="/tmp/p_salon2.png")
    pg.clock.run_for(2500); pg.wait_for_timeout(1500)
    print("appels :", appels, "erreurs :", errs)

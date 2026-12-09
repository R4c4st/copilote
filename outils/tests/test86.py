# lot v163 : un téléphone n'est jamais écran maison ni récepteur ; un navigateur ordinaire ne publie pas
from playwright.sync_api import sync_playwright
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width":390,"height":844}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_maison','\"on\"');")
    pg.goto("http://127.0.0.1:8765/index.html#maison"); pg.wait_for_timeout(2000)
    assert pg.evaluate("document.body.classList.contains('maison')") is False
    assert pg.evaluate("localStorage.getItem('copilote_maison')") == '"off"'
    assert pg.evaluate("document.getElementById('mnBox')") is None
    assert pg.evaluate("[recepteur(), etatPubliant(), CVK]") == [False, False, 1]
    pg.evaluate("openReglages('appli')"); pg.wait_for_timeout(400)
    labs = pg.evaluate("[...document.querySelectorAll('#regP-appli .lab')].filter(e=>e.offsetParent).map(e=>e.textContent)"); print(labs)
    assert "Appli Android" in labs
    assert not errs, errs
    print("OK")

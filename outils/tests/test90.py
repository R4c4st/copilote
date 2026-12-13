# 13/12/2026 (v180, lot 0 de l'audit) : l'écran maison prévient le téléphone quand il se coupe au départ (une fois),
# n'a plus les clés Claude ni Mistral, et sans clé il ne parle plus (« Nestor, … » renvoie au téléphone) mais range au tri simple.
# Home Assistant simulé, données fictives.
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from fx_maison import init
from playwright.sync_api import sync_playwright
EXT = "https://maison-fictive.example"
E = {"person.moi": "home"}
ATTR = {"person.moi": {"friendly_name": "Moi", "device_trackers": ["device_tracker.tel_fictif"]}}
appels, claude = [], []
def ha(route):
    u = route.request.url; d = route.request.post_data or ""
    if u.endswith("/api/states"):
        body = [{"entity_id": k, "state": v, "attributes": ATTR.get(k, {"friendly_name": k}), "last_changed": "2026-01-01T00:00:00+00:00"} for k, v in E.items()]
    elif "/api/services/" in u: appels.append(u.split("/api/services/")[1] + " " + d); body = []
    else: body = {}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(body), headers={"access-control-allow-origin": "*"})
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 1112, "height": 834}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route(EXT + "/**", ha); pg.route("http://192.168.1.50:8123/**", lambda r: r.abort())
    pg.route("https://api.anthropic.com/**", lambda rt: (claude.append(rt.request.url), rt.abort()))
    pg.add_init_script(init(extra="localStorage.setItem('copilote_info20','1');"))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    pg.evaluate("""async () => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
      const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
      await window.__mnMaison.lit(); }""")
    pg.wait_for_timeout(300)
    # 1. il part : une notification, une seule (même s'il revient et repart dans la demi-heure)
    E["person.moi"] = "not_home"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(500)
    n1 = [a for a in appels if a.startswith("notify/mobile_app_tel_fictif")]
    r["depart_notifie"] = len(n1) == 1 and "Coupé" in n1[0] if n1 else False
    r["ecran_noir"] = pg.evaluate("window.__mnPourquoi") == "parti"
    E["person.moi"] = "home"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(300)
    E["person.moi"] = "not_home"; pg.evaluate("window.__mnMaison.lit()"); pg.wait_for_timeout(500)
    r["une_seule_fois"] = len([a for a in appels if a.startswith("notify/")]) == 1
    # 2. démarrage alors qu'il est déjà parti : pas de notification (rien vu partir)
    pg.evaluate("localStorage.removeItem('copilote_noir_prevenu')"); pg.reload(); pg.wait_for_timeout(2000)
    avant = len(appels)
    pg.evaluate("""async () => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); MEM.tok = 'x'.repeat(43);
      const r = await haCxEcrit('http://192.168.1.50:8123', 'jeton-fictif-0123456789abcdef', 'https://maison-fictive.example'); if (r.st !== 'ok') throw new Error(r.st);
      await window.__mnMaison.lit(); }""")
    pg.wait_for_timeout(500)
    r["pas_au_demarrage"] = pg.evaluate("window.__mnPourquoi") == "parti" and not any(a.startswith("notify/") for a in appels[avant:])
    # 2 bis. « je pars » dit au téléphone (drapeau reçu avec les clés) : l'écran se coupe même si Home Assistant le voit encore à la maison
    E["person.moi"] = "home"; pg.evaluate("LS.set('copilote_parti', { v: true, at: Date.now() }); window.__mnMaison.lit()"); pg.wait_for_timeout(500)
    r["je_pars_coupe"] = pg.evaluate("window.__mnPourquoi") == "parti"
    pg.evaluate("LS.set('copilote_parti', { v: false, at: Date.now() }); window.__mnMaison.decide()"); pg.wait_for_timeout(200)
    r["je_rentre_rallume"] = pg.evaluate("window.__mnPourquoi") == ""
    # 3. les clés Claude et Mistral ne partent plus vers l'écran maison
    r["cles_vides"] = 'cles: { key: "", mkey: "",' in pg.evaluate("clesPublie.toString()")
    # 4. écran maison sans clé : « Nestor, … » renvoie au téléphone, une note simple reste au tri local
    o = pg.evaluate("""() => { LS.set('copilote_recepteur', 'on'); CFG.key = ''; const a = jvPourNestor('Nestor, quel temps fera-t-il demain'); const b2 = jvPourNestor('acheter du pain'); return [a, b2, (document.getElementById('tTxt') || {}).textContent || ''] }""")
    r["nestor_renvoie_au_tel"] = o[0] is True and "téléphone" in o[2]
    r["note_simple_au_tri_local"] = o[1] is False
    pg.wait_for_timeout(500)
    r["aucun_appel_claude"] = not claude
    r["errors"] = errs + [k for k, v in r.items() if v is False]
    b.close()
print(json.dumps(r, ensure_ascii=False))

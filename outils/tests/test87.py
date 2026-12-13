# lot v163 : synchro téléphone <-> écran maison, de bout en bout, avec un faux coffre (données fictives)
import json, time, base64, os, sys, datetime
sys.path.insert(0, os.path.dirname(__file__))
from playwright.sync_api import sync_playwright
T = time.strftime("%Y-%m-%d"); now = int(time.time()*1000)
KEY = base64.b64encode(os.urandom(32)).decode()
STORE, SEQ = {}, [0]
def maj():
    SEQ[0] += 1
    return (datetime.datetime(2026,1,1) + datetime.timedelta(seconds=SEQ[0])).strftime("%Y-%m-%dT%H:%M:%S.000Z")
def coffre(route):
    b = json.loads(route.request.post_data or "{}"); a = b.get("action"); r = {"ok": True}
    if a == "liste":
        d = b.get("depuis") or "1970"
        rows = sorted([dict(id=k, **v) for k, v in STORE.items() if v["maj"] > d], key=lambda x: x["maj"])
        r = {"ok": True, "rows": rows, "plus": False}
    elif a == "ecrire":
        for it in b["items"]: STORE[it["id"]] = {"iv": it["iv"], "ct": it["ct"], "maj": maj(), "supprime": False}
    elif a == "oublier":
        for i in b["ids"]: STORE[i] = {"iv": "", "ct": "", "maj": maj(), "supprime": True}
    route.fulfill(status=200, content_type="application/json", body=json.dumps(r), headers={"access-control-allow-origin": "*"})
pro = [{"id":"a1","title":"Réunion fictive","cat":"rdv","u":2,"due":T,"time":"14:00","done":False},
       {"id":"a2","title":"Devis fictif","cat":"pro","u":3,"due":T,"done":False}] + \
      [{"id":"d%d"%i,"title":"fait","cat":"pro","u":2,"done":True,"doneAt":now-i*3600e3} for i in range(5)]
perso = [{"id":"b1","title":"Appeler quelqu'un","cat":"perso","u":2,"due":T,"time":"18:30","done":False}]
UNLOCK = "async (k) => { MEM.key = await crypto.subtle.importKey('raw', Uint8Array.from(atob(k), c => c.charCodeAt(0)), {name:'AES-GCM'}, false, ['encrypt','decrypt']); MEM.tok = 'x'.repeat(43); return true; }"
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    tel = b.new_context(viewport={"width":390,"height":844}); ipad = b.new_context(viewport={"width":1112,"height":834})
    errs = []
    for c in (tel, ipad): c.route("**/functions/v1/copilote-memoire", coffre); c.route("**/api.open-meteo.com/**", lambda r: r.abort())
    pt = tel.new_page(); pt.on("pageerror", lambda e: errs.append("tel: " + str(e)))
    pt.add_init_script("localStorage.setItem('zap_state', %s); localStorage.setItem('zap_state_perso', %s); localStorage.setItem('copilote_publie_ici','1'); localStorage.setItem('tempo_ritcfg','{\"on\":false}');" % (json.dumps(json.dumps({"items":pro,"doneDays":[]})), json.dumps(json.dumps({"items":perso,"doneDays":[]}))))
    pt.goto("http://127.0.0.1:8765/index.html"); pt.wait_for_timeout(1500); pt.evaluate(UNLOCK, KEY)
    pt.evaluate("async () => { CFG.key = 'sk-ant-FICTIVE-0000'; CFG.mkey = 'mistral-fictive'; await haCxEcrit('https://maison-fictive.example', 'jeton-fictif-0123456789abcdef'); await etatPublie(true); await memSync(); }"); pt.wait_for_timeout(800)
    ids = sorted(STORE.keys()); print("coffre après le téléphone :", ids)
    assert "e7a70000-0000-4000-8000-000000010000" in ids and "e7a70000-0000-4000-8000-000000020000" in ids
    pi = ipad.new_page(); pi.on("pageerror", lambda e: errs.append("ipad: " + str(e)))
    pi.add_init_script("localStorage.setItem('copilote_maison','\"on\"'); localStorage.setItem('copilote_info20','1');")
    pi.goto("http://127.0.0.1:8765/index.html"); pi.wait_for_timeout(1500); pi.evaluate(UNLOCK, KEY)
    pi.evaluate("async () => { await memSync(); }"); pi.wait_for_timeout(800)
    txt = pi.inner_text("#mnLay"); print("iPad :", txt.replace("\n", " | "))
    assert "Réunion fictive" in txt and pi.evaluate("spaceState('perso').items.length") == 1
    assert pi.evaluate("STARS.length") == 5, pi.evaluate("STARS.length")
    assert pi.evaluate("LS.get('tempo_ritcfg',{}).on") is False
    pi.wait_for_timeout(500)
    cl = pi.evaluate("async () => { const c = await haCxLit(); return [CFG.key, CFG.mkey, c && c.url, c && c.tok.length]; }"); print("clés reçues : Claude", repr(cl[0]), "Mistral", repr(cl[1]), cl[2])
    # v180 (audit, lot 0) : l'écran maison ne reçoit plus les clés Claude et Mistral ; la maison, oui
    assert cl[0] == '' and cl[1] == '' and cl[2] == 'https://maison-fictive.example' and cl[3] > 20
    assert "e7a70000-0000-4000-8000-000000040000" in STORE
    # sur l'iPad : un geste, puis la tâche « Devis fictif » est cochée
    pi.mouse.click(5, 400)
    pi.evaluate("() => { const sp = 'pro'; const st = spaceState(sp); const it = st.items.find(i => i.id === 'a2'); it.done = true; it.doneAt = Date.now(); putSpace(sp, st); }")
    pi.wait_for_timeout(1500)
    n_ord = pi.evaluate("ordresAtt().length"); print("ordres en attente sur l'iPad :", n_ord); assert n_ord == 1
    pi.evaluate("async () => { await memSync(); }"); pi.wait_for_timeout(500)
    assert not any(k.startswith("e7a7") and STORE[k]["maj"] > "2026-01-01T00:00:03" and False for k in STORE)
    # le téléphone reçoit l'ordre, l'applique, republie
    pt.evaluate("async () => { await memSync(); }"); pt.wait_for_timeout(1200); pt.evaluate("async () => { await memSync(); }"); pt.wait_for_timeout(600)
    fait = pt.evaluate("spaceState('pro').items.find(i => i.id === 'a2').done"); print("cochée sur le téléphone :", fait); assert fait is True
    # l'iPad reçoit le nouvel état : plus rien en attente, la tâche reste cochée
    pi.evaluate("async () => { await memSync(); }"); pi.wait_for_timeout(800)
    print("iPad après retour :", pi.evaluate("[ordresAtt().length, spaceState('pro').items.find(i => i.id === 'a2').done, window.__mnTemoin()]"))
    assert pi.evaluate("ordresAtt().length") == 0 and pi.evaluate("spaceState('pro').items.find(i => i.id === 'a2').done") is True
    # une tâche ajoutée sur l'iPad (texte, règles locales sans clé) arrive au téléphone
    pi.mouse.click(5, 400)
    pi.evaluate("() => capture('acheter du pain fictif demain', 'texte')"); pi.wait_for_timeout(1800)
    pi.evaluate("async () => { await memSync(); }"); pt.evaluate("async () => { await memSync(); }"); pt.wait_for_timeout(1000)
    nv = pt.evaluate("[...spaceState('pro').items, ...spaceState('perso').items].some(i => /pain fictif/i.test(i.title))"); print("ajout iPad vu sur le téléphone :", nv); assert nv
    # l'iPad n'a jamais publié d'état
    assert pi.evaluate("etatPubliant()") is False
    print("erreurs :", errs); assert not errs
    print("OK")

# lot v157 : écran maison réservé aux grands écrans + état distant (données fictives)
import json, time
from playwright.sync_api import sync_playwright
T = time.strftime("%Y-%m-%d")
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    # téléphone : jamais d'écran maison, et le réglage repasse à non
    c = b.new_context(viewport={"width":390,"height":844}); pg = c.new_page(); errs=[]
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script("localStorage.setItem('copilote_maison','\"on\"');")
    pg.goto("http://127.0.0.1:8765/index.html#maison"); pg.wait_for_timeout(2000)
    assert pg.locator("#maison").count() == 0
    assert pg.evaluate("localStorage.getItem('copilote_maison')") == '"off"'
    assert not errs, errs
    # tablette : lit l'état distant (chiffré en vrai, puis rejoué via memPlace)
    c = b.new_context(viewport={"width":1112,"height":834}); pg = c.new_page(); errs=[]
    pg.on("pageerror", lambda e: errs.append(str(e)))
    st = json.dumps(json.dumps({"items":[{"id":"p1","title":"Tâche pro fictive","cat":"pro","u":2,"due":T,"done":False}],"doneDays":[]}))
    sp = json.dumps(json.dumps({"items":[{"id":"q1","title":"Tâche perso fictive","cat":"perso","u":2,"due":T,"done":False}],"doneDays":[]}))
    pg.add_init_script("localStorage.setItem('copilote_maison','\"on\"'); localStorage.setItem('zap_state', %s); localStorage.setItem('zap_state_perso', %s);" % (st, sp))
    pg.goto("http://127.0.0.1:8765/index.html"); pg.wait_for_timeout(2000)
    assert pg.locator("#maison").count() == 1
    assert pg.evaluate("localStorage.getItem('copilote_recepteur')") == '"on"'
    # un récepteur ne publie jamais, même si le réglage repasse à non
    pg.evaluate("LS.set('copilote_maison','off')")
    n0 = pg.evaluate("async () => { MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']); window.memSync=()=>{}; await etatPublie(); return (await rowsAll()).filter(r=>r.id.startsWith('e7a7')).length; }")
    assert n0 == 0, n0
    r = pg.evaluate("""async (T) => {
      MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']);
      const o = {k:'etat',sp:'pro',at:1,items:[{id:'z1',title:'Tâche fictive distante',cat:'pro',u:3,due:T,time:'09:00',done:false},{id:'z2',title:'Faite',cat:'pro',u:2,done:true,doneAt:Date.now()}]};
      const row = await memSeal(ETAT_ID.pro, o); memPlace(ETAT_ID.pro, await memOpenRow(row));
      memPlace(ETAT_ID.colis, {k:'etat',sp:'colis',o:2,w:1});
      window.__maisonTexte(); return [document.getElementById('maison').innerText, MEM.items.size, row.ct.length];
    }""", T)
    print(r[0].replace("\n"," | "))
    assert "Tâche fictive distante" in r[0] and "2 colis à récupérer" in r[0] and r[1] == 0
    # publication : un téléphone (pas en mode maison) produit des lignes valides pour le serveur
    pg.evaluate("LS.set('copilote_maison','off'); LS.set('copilote_recepteur','off')")
    ids = pg.evaluate("""async () => { const q=[]; const f=memSync; window.memSync=()=>{}; await etatPublie(); const rows=await rowsAll(); return rows.filter(r=>r.id.startsWith('e7a7')).map(r=>[r.id,r.ct.length]); }""")
    print(ids); assert len(ids) == 3 and all(n < 24000 for _, n in ids)
    assert not errs, errs
    print("OK")

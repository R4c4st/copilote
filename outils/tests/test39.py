import asyncio, json
from playwright.async_api import async_playwright
# Lot 66 : le tri et la phrase d'accueil partent sans réflexion ; le rappel d'une tâche confiée qui est déjà l'appel au technicien tombe à l'heure dite
INIT = """
window.__ln = { sched: [] };
const lnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'checkPermissions' || k === 'requestPermissions') return async () => ({ display: 'granted' });
  if (k === 'getPending') return async () => ({ notifications: [] });
  if (k === 'schedule') return async o => { __ln.sched = o.notifications; };
  return async () => ({});
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'LocalNotifications' ? lnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Cédric, Matéo' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; corps = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("file://"): return await r.continue_()
            if "api.anthropic.com" in u:
                corps.append(json.loads(r.request.post_data or "{}"))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "S"}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        corps.clear(); await pg.evaluate("jvTriModele('rappelle-moi demain')"); await pg.wait_for_timeout(300)
        tri = [c for c in corps if "max_tokens" in c and c.get("max_tokens") == 160]
        r["tri_sans_reflexion"] = bool(tri) and tri[-1].get("thinking") == {"type": "disabled"} and tri[-1].get("output_config", {}).get("effort") == "low"
        await pg.evaluate("""(() => { switchSpace('pro'); const n = Date.now(), d = ymd(addDays(1));
          S.items.push({ id: 'a1', title: 'Appeler Cédric Mariotte pour le compte rendu', cat: 'appel', due: d, time: '17:30', u: 2, pour: 'Cédric', done: false, created: n },
                       { id: 'a2', title: 'Intervention SAV client', cat: 'rdv', due: d, time: '10:00', u: 2, pour: 'Matéo', done: false, created: n },
                       { id: 'a3', title: 'Compte rendu du chantier', cat: 'tache', due: d, time: '15:00', u: 2, pour: 'Matéo', done: false, created: n },
                       { id: 'a4', title: 'Appeler le fournisseur', cat: 'appel', due: d, time: '09:00', u: 2, pour: 'Cédric', done: false, created: n }); save(); })()""")
        corps.clear(); await pg.evaluate("S.brief = null; makeBrief()"); await pg.wait_for_timeout(600)
        ph = [c for c in corps if c.get("max_tokens") == 120]
        r["phrase_sans_reflexion"] = bool(ph) and ph[-1].get("thinking") == {"type": "disabled"}
        await pg.evaluate("LS.set('tempo_push', true); syncReminders()"); await pg.wait_for_timeout(1500)
        r["suivis"] = await pg.evaluate("__ln.sched.filter(n => /^Retour de/.test(n.title)).map(n => n.title.slice(0, 40) + ' @ ' + new Date(n.schedule.at).toTimeString().slice(0, 5)).sort()")
        r["est_suivi"] = await pg.evaluate("['a1','a2','a3','a4'].map(id => lnEstSuivi(S.items.find(i => i.id === id)))")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

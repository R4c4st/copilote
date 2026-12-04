import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lots 78 et 79 (appli 43 simulée) : le fil vécu (un appel décroché, la route en cours) dessiné et compté comme occupé,
# la phrase au volant, « en me garant » dans la fiche, les moments route et garé envoyés au téléphone, le fil sur l'écran
# verrouillé (segments, points), puis le soir le double fil et le récit, et les marges apprises sur trois semaines.
# Horloge figée (heure de Paris). À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
T = time.strftime("%Y-%m-%d")
def ms(hm): return int(datetime.datetime.fromisoformat(T + "T" + hm + ":00+01:00").timestamp() * 1000)
VECU = {"ok": True, "l": [{"k": "appel", "s": ms("10:00"), "e": ms("10:40"), "t": "Marc Martin"}], "enCours": {"route": ms("11:25")}}
INIT = """
window.__tn = []; window.__vecu = %s;
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); return m === 'info' ? { native: 43 } : m === 'vecu' ? JSON.parse(JSON.stringify(window.__vecu)) : { ok: true }; }) }) : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"');
localStorage.setItem('tempo_hint_ring', '1');
const T = '%s', it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'tache', u: 2, due, time }, x || {});
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('a', 'Commander les câbles', T, '10:15'), it('b', 'Passer à la banque', T, '15:00'), it('c', 'Dîner chez Julie Exemple', T, '19:30', { cat: 'rdv' }),
  it('p1', 'Appeler le garage', T, null, { cat: 'appel' }), it('p2', 'Rappeler Thomas', T, null, { cat: 'appel', u: 3 }),
  it('g1', 'Prendre le badge', T, null, { moment: 'gare' }),
  it('f', 'Préparer le sac de golf', T, '08:00', { done: true, doneAt: new Date(T + 'T08:40:00').getTime() }) ], doneDays: [] }));
""" % (json.dumps(VECU), T)

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 412, "height": 892}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=datetime.datetime.fromisoformat(T + "T11:40:00+01:00"))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2500)
        await pg.evaluate("filVecuMaj(true)"); await pg.wait_for_timeout(5000)
        r = {}
        # 1. le fil vécu : l'appel (10 h → 10 h 40) et la route en cours, dessinés ; ce qui tombait dedans a glissé après
        r["vecu"] = await pg.evaluate("[filVecuJour().map(v => [v.k, new Date(v.s).toTimeString().slice(0, 5), !!v.vif, v.t]), [...$('fil').querySelectorAll('.fVecu')].map(e => e.getAttribute('class')), [...$('fil').querySelectorAll('.fVecuT')].map(e => e.textContent)]")
        r["glisse"] = await pg.evaluate("(() => { const i = S.items.find(x => x.id === 'a'); return [i.time, i.glisse && i.glisse.de]; })()")
        r["phrase_route"] = await pg.evaluate("$('point').textContent")
        # 2. la route et « garé » : préparés pour le téléphone
        fm = await pg.evaluate("__tn.filter(x => x[0] === 'filMoments').map(x => [JSON.parse(x[1].route), JSON.parse(x[1].gare)]).slice(-1)[0]")
        r["moments"] = fm
        # 3. le fil sur l'écran verrouillé
        fe = await pg.evaluate("__tn.filter(x => x[0] === 'filEcran').map(x => JSON.parse(x[1].json)).slice(-1)[0]")
        r["ecran"] = None if not fe else [fe["on"], fe["titre"], fe["texte"][:80], len(fe["seg"]), sum(s["d"] for s in fe["seg"]) == round((fe["t1"] - fe["t0"]) / 60000), sorted(set(s["c"] for s in fe["seg"])), len(fe["pts"])]
        # 4. « en me garant » dans la fiche
        r["fiche_gare"] = await pg.evaluate("""(() => { const it = S.items.find(i => i.id === 'b'); openEdit(it); const v = [[...$('eMmt').querySelectorAll('button')].filter(b => !b.hidden).map(b => b.textContent)];
          $('eMmt').querySelector('[data-m=gare]').click(); v.push(it.moment, it.time, whenLabel(it)); hide(); return v; })()""")
        await pg.wait_for_timeout(3500)
        r["gare_apres"] = await pg.evaluate("__tn.filter(x => x[0] === 'filMoments').map(x => JSON.parse(x[1].gare).x).slice(-1)[0]")
        # 5. réglages et rapport
        await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[$('filEcChk').checked, $('filRoChk').checked, $('filNatSt').textContent]")
        await pg.evaluate("$('filEcChk').checked = false; $('filEcChk').onchange()"); await pg.wait_for_timeout(4800)
        r["ecran_coupe"] = await pg.evaluate("__tn.filter(x => x[0] === 'filEcran').map(x => JSON.parse(x[1].json).on).slice(-1)[0]")
        await pg.evaluate("$('filEcChk').checked = true; $('filEcChk').onchange()")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport"] = rap[rap.find("LOT 78"):] if "LOT 78" in rap else "absent"
        # 6. le soir (19 h 45, plus de route) : le double fil et le récit
        await pg.evaluate("window.__vecu.enCours = {}; window.__vecu.l.push({ k: 'appel', s: new Date(today() + 'T16:00:00').getTime(), e: new Date(today() + 'T16:25:00').getTime(), t: 'Cédric' })")
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T19:45:00+01:00"))
        await pg.evaluate("(() => { const a = S.items.find(i => i.id === 'a'); markDone(a); a.doneAt = new Date(today() + 'T12:20:00').getTime(); const b2 = S.items.find(i => i.id === 'b'); b2.moment = null; delete b2.moment; b2.time = '15:00'; markDone(b2); b2.doneAt = new Date(today() + 'T16:50:00').getTime(); save(); })()")
        await pg.evaluate("filVecuMaj(true).then(() => render())"); await pg.wait_for_timeout(1200)
        r["soir"] = await pg.evaluate("[!!$('fil').querySelector('.fDouble'), $('fil').querySelectorAll('.fDoubleP').length, $('fil').querySelectorAll('.fDoubleP.or').length, $('point').textContent, filBilan(today())]")
        # 7. les marges apprises : trois mêmes jours de la semaine bousculés à 9 h
        r["marges"] = await pg.evaluate("""(() => { const t = today(), wd = new Date(t + 'T12:00').getDay();
          [7, 14, 21].forEach(k => { const d = jvAjoute(t, -k); FILH.j[d] = { d, prevus: 4, faits: 3, derive: 50, imp: 1, glisses: 1, piliers: 0, pilMiss: 0, h: [9], wd, ess: true }; });
          filApprend(); const a = G.rt; G.rt = 'test'; let x; BM.ev[jvAjoute(t, 7)] = [];
          try { x = bmHH(bmLibre(new Date(jvAjoute(t, 7) + 'T08:40:00').getTime(), 25)); } finally { G.rt = a; }
          return [FILH.m[String(wd)], filRisque(new Date(jvAjoute(t, 7) + 'T09:10:00').getTime()), x, filMarges()]; })()""")
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T07:30:00+01:00"))
        await pg.evaluate("render()"); await pg.wait_for_timeout(400)
        r["phrase_matin"] = await pg.evaluate("$('point').textContent")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport79"] = rap[rap.find("LOT 79"):] if "LOT 79" in rap else "absent"
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

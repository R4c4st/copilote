import asyncio, json
from playwright.async_api import async_playwright
# Lot 65 : la phrase d'accueil. Les comptes viennent de Nestor ; la phrase de Haiku n'est gardée que si elle dit exactement les mêmes choses.
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: () => gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
REFLEXION = "Dix-sept tâches au total, dont une urgence 2 en retard. Hmm, non : je dois être exact. Corrigé, en une phrase de douze mots maximum : Seize tâches au total, aucune en retard."
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; reponse = {"t": ""}; corps = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("file://"): return await r.continue_()
            if "api.anthropic.com" in u:
                corps.append(r.request.post_data or "")
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": reponse["t"]}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1500)
        r = {}
        # des tâches d'exemple : 4 aujourd'hui (1 en retard, 1 urgente, 1 rendez-vous plus tard dans la journée), 2 demain
        await pg.evaluate("""(() => { S.items = S.items.filter(i => isMemo(i) || isList(i)); const n = Date.now(), t = today(), d = ymd(addDays(1)), hier = ymd(addDays(-1));
          const it = (id, title, due, u, extra) => Object.assign({ id, title, cat: 'tache', due, u, done: false, created: n }, extra || {});
          S.items.push(it('a', 'Appeler A', hier, 2), it('b', 'Urgent B', t, 3), it('c', 'Tâche C', t, 2), it('r', 'Rendez-vous R', t, 2, { cat: 'rdv', time: '23:58' }), it('d1', 'D1', d, 2), it('d2', 'D2', d, 2));
          save(); render(); })()""")
        r["faits"] = await pg.evaluate("pointFaits()")
        r["locale"] = await pg.evaluate("localPoint()")
        r["valide"] = await pg.evaluate("""(() => { const F = pointFaits(), v = t => pointValide(t, F); return {
          capture: v(%s),
          bonne: v("Quatre choses aujourd'hui, monsieur, dont une en retard et une urgente."),
          ironie: v("Quatre affaires aujourd'hui, une en retard, une qui presse, rendez-vous 23h58."),
          mauvais_total: v("Cinq choses aujourd'hui, dont une en retard."),
          mauvais_retard: v("Quatre choses aujourd'hui, dont deux en retard."),
          urgence_inventee_0: pointValide("Quatre choses aujourd'hui, dont deux urgentes.", F),
          heure_inventee: v("Quatre choses aujourd'hui, rendez-vous à 10h."),
          retard_oublie: v("Quatre choses aujourd'hui, monsieur, dont une urgente."),
          trop_longue: v("Quatre choses aujourd'hui monsieur dont une en retard et une urgente puis un rendez-vous ce soir tard vraiment"),
          guillemets: v("Quatre choses aujourd'hui, dont « Appeler A »."),
        }; })()""" % json.dumps(REFLEXION))
        # rien en retard ni urgent : « aucun retard » passe, « une en retard » non
        r["sans_retard"] = await pg.evaluate("""(() => { const F = Object.assign({}, pointFaits(), { retard: 0, urg: 0 }); return [pointValide("Quatre choses aujourd'hui, aucun retard.", F), pointValide("Quatre choses aujourd'hui, dont une en retard.", F), pointValide("Quatre choses aujourd'hui, rien d'urgent.", F)]; })()""")
        # Haiku réfléchit à voix haute : la phrase de Nestor reste, et la boîte noire le note
        reponse["t"] = REFLEXION
        await pg.evaluate("S.brief = null; makeBrief()"); await pg.wait_for_timeout(800)
        r["reflexion_ecartee"] = await pg.evaluate("[$('point').textContent === localPoint(), (LS.get(JV_BN_LS, []) || []).some(x => /phrase du jour/.test(x.e || ''))]")
        envoi = json.loads(corps[-1]) if corps else {}
        r["envoye"] = {"faits": "Faits exacts : aujourd'hui 4 choses ; en retard 1 ; urgentes 1" in json.dumps(envoi, ensure_ascii=False), "sans_titres": "Appeler A" not in json.dumps(envoi, ensure_ascii=False), "max_tokens": envoi.get("max_tokens")}
        # une bonne phrase : affichée
        reponse["t"] = "Quatre affaires aujourd'hui, monsieur, dont une en retard et une urgente."
        await pg.evaluate("S.brief = null; makeBrief()"); await pg.wait_for_timeout(800)
        r["bonne_affichee"] = await pg.evaluate("$('point').textContent")
        # une tâche cochée : la phrase gardée ne colle plus, celle de Nestor revient tout de suite
        await pg.evaluate("S.items.find(i => i.id === 'c').done = true; paintPoint()")
        r["apres_coche"] = await pg.evaluate("$('point').textContent")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

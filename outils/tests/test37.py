import asyncio, json
from playwright.async_api import async_playwright
# Lot 64 : les frais discrets (le nombre à l'accueil, jamais la somme), rattachés aux déplacements par la date :
# page Frais (« pendant … »), note de frais, bilan groupé par déplacement, « le bilan de mon déplacement chez … »
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: () => gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []; prompts = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        dep = {"id": ""}
        async def route(r):
            u = r.request.url
            if u.startswith("file://"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysx = json.dumps(body.get("system", ""), ensure_ascii=False); prompts.append(sysx)
                if "filtre JSON" in sysx:
                    txt = json.dumps({"ch": "Client Martin", "kw": ["martin"], "cats": [], "from": "2026-01-01", "to": "2026-01-02", "what": "déplacement client Martin", "dep": dep["id"]})
                else: txt = "Synthèse."
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        await pg.evaluate("""(() => { switchSpace('pro'); const t = today(), n = Date.now(), y = ymd(addDays(-1)), avant = ymd(addDays(-10));
          LS.set(SEJ_LS, [{ id: 'sj1', lieu: 'Client Martin', ville: 'Meaux', du: y, au: ymd(addDays(1)), at: n }]);
          const m = (id, title, due, amount, ch) => ({ id, title, cat: 'memo', rb: 'depense', amount, due, ch, done: false, created: n });
          S.items.push(m('f1', 'Péage', y, 12.4, ''), m('f2', 'Repas', t, 18, 'Client Martin'), m('f3', 'Essence', avant, 60, 'Autre chantier')); save(); render(); })()""")
        r = {}
        r["accueil"] = await pg.evaluate("(() => { const g = document.querySelector('#glance [data-g=memos]'); return g ? g.textContent : null; })()")
        r["accueil_sans_somme"] = await pg.evaluate("!/€/.test($('glance').textContent)")
        await pg.evaluate("document.querySelector('#glance [data-g=memos]').click()"); await pg.wait_for_timeout(500)
        r["page_frais"] = await pg.evaluate("[...document.querySelectorAll('#mList .it .sub')].map(e => e.textContent)")
        r["page_total"] = await pg.evaluate("/90,40/.test($('mHead').textContent)")
        await pg.evaluate("hide()")
        r["note_de_frais"] = await pg.evaluate("noteDeFrais().body.split('\\n').filter(l => /€/.test(l)).slice(0, 4)")
        # le bilan de la période : groupé
        await pg.evaluate("(async () => { CFG.key = ''; await openReport('bilan des frais du mois'); })()"); await pg.wait_for_timeout(800)
        r["bilan_groupes"] = await pg.evaluate("[...document.querySelectorAll('#repBody .rpG')].map(e => e.textContent)")
        r["bilan_texte"] = await pg.evaluate("reportText().split('\\n').filter(l => /^— /.test(l))")
        await pg.evaluate("hide(); CFG.key = 'sk-test'")
        # « le bilan de mon déplacement chez Martin »
        dep["id"] = "sj1"
        await pg.evaluate("openReport('le bilan de mon déplacement chez Martin')"); await pg.wait_for_timeout(1500)
        r["prompt_deplacements"] = any("sj1 = Client Martin · Meaux" in x for x in prompts)
        r["bilan_deplacement"] = await pg.evaluate("[REPORT.R.dep, REPORT.R.ch, REPORT.frais.map(i => i.title).sort().join(','), REPORT.per]")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

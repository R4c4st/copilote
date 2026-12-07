import asyncio, json, datetime
from playwright.async_api import async_playwright
# Lot D (v139) : tableau de bord vitesse et coût (durées et coûts par usage, médiane / p90 sur 30 jours, coût par jour,
# projection de fin de mois contre le plafond, ce qui ralentit ou coûte le plus, écran replié dans Réglages > Connexions).
# Serveur : python3 -m http.server 8765 --bind 127.0.0.1 depuis la racine. Claude, Perplexity et copilote-memoire simulés.
T = "2026-12-07"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => (m === 'info' ? { native: 44 } : { ok: true })) }) : gen() }) };
window.__bat = { charging: false, addEventListener(){} };
Object.defineProperty(navigator, 'getBattery', { value: async () => window.__bat, configurable: true });
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, ciel: false, jour: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('tempo_autosp', JSON.stringify({ day: '%(T)s' }));
localStorage.setItem('zap_state', JSON.stringify({ items: [], doneDays: [] })); localStorage.setItem('zap_state_perso', JSON.stringify({ items: [], doneDays: [] }));
}
""" % {"T": T}
ROWS = {}; VU = []; DELAI = {"claude": 0.35, "web": 0.25}
SSE = "".join("event: %s\ndata: %s\n\n" % (e["type"], json.dumps(e)) for e in [
    {"type": "message_start", "message": {"usage": {"input_tokens": 1000, "output_tokens": 1}}},
    {"type": "content_block_start", "index": 0, "content_block": {"type": "text", "text": ""}},
    {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta", "text": "Bien, monsieur."}},
    {"type": "content_block_stop", "index": 0},
    {"type": "message_delta", "delta": {"stop_reason": "end_turn"}, "usage": {"output_tokens": 40}},
    {"type": "message_stop"}])
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=at(T, "09:00"))
        n = [0]
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "copilote-memoire" in u:
                d = json.loads(r.request.post_data or "{}"); a = d.get("action"); out = {"ok": True}
                if a == "ecrire":
                    m = []
                    for x in d.get("items", []): n[0] += 1; ROWS[x["id"]] = dict(x, supprime=False, maj="2026-12-07T09:%02d:%02d.000Z" % (n[0] // 60 % 60, n[0] % 60)); m.append({"id": x["id"], "maj": ROWS[x["id"]]["maj"]})
                    out["maj"] = m
                elif a == "liste": out.update(rows=sorted([x for x in ROWS.values() if x["maj"] > d.get("depuis", "")], key=lambda x: x["maj"]), plus=False)
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(out))
            if "copilote-web" in u:
                await asyncio.sleep(DELAI["web"])
                d = json.loads(r.request.post_data or "{}")
                if d.get("action") == "chercher":
                    return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"ok": True, "n": 1, "resultats": [{"q": "x", "r": [{"site": "exemple.org", "titre": "Titre", "url": "https://exemple.org/a", "date": "2026-12-01", "extrait": "extrait"}]}]}))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"ok": True, "pret": True}))
            if "api.anthropic.com" in u:
                await asyncio.sleep(DELAI["claude"])
                body = json.loads(r.request.post_data or "{}"); VU.append(body)
                if body.get("stream"):
                    return await r.fulfill(status=200, content_type="text/event-stream", body=SSE)
                sysm = body.get("system") if isinstance(body.get("system"), str) else json.dumps(body.get("system"), ensure_ascii=False)
                txt = "M" if "Tu tries une demande" in (sysm or "") else '{"p":[]}' if "mémorialiste de Nestor" in (sysm or "") else "Bien, monsieur."
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 2000, "output_tokens": 100}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1000)
        ev = pg.evaluate; r = {}
        await ev("""(async () => { const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']);
          await kvSet('cle', { key, tok: 'a'.repeat(43) }); })()""")
        await pg.reload(); await pg.wait_for_timeout(4000)
        await ev("CFG.key = 'sk-test'; LS.set('copilote_web_etat', { at: Date.now(), pret: true, mois: 0, plafond: 5 })")
        r["build"] = [await ev("window.NESTOR_BUILD"), await ev("TEMPO_BUILD")]
        r["vide"] = await ev("[pfStats(30).L.length, pfProjection().fin]")
        # 1. de vrais appels (simulés, 350 ms côté Claude, 250 ms côté Perplexity) : durée et coût rangés par usage
        await ev("jvTriModele('il fait beau ?')")
        await ev("claudeText('sys', 'user', 50)")
        await ev("moPasse(true)")
        await ev("jvChercher(['horaires déchetterie'], { cat: 'recherche web' })")
        await ev("cvSend('Bonjour, Quetzalcoatl, tu vas bien ?', {})"); await pg.wait_for_timeout(800)
        await ev("CFG.cvFlux = true"); await ev("cvSend('Et Zorglub, que devient-il ?', {})"); await pg.wait_for_timeout(800); await ev("CFG.cvFlux = false")
        st = await ev("(() => { const J = pfLit().j[ymd(new Date())] || {}; return Object.fromEntries(Object.entries(J).map(([k, c]) => [k, [c.n, Math.round(c.u * 1e4) / 1e4, c.l.length, Math.min(...c.l), c.h || 0]])) })()")
        r["jour"] = st
        r["latences_ok"] = {k: v[2] > 0 and v[3] >= 200 for k, v in st.items()}
        r["flux_mesure"] = await ev("(() => { const c = (pfLit().j[ymd(new Date())] || {}).conversation; return c ? c.l.length : 0 })()")
        r["hors_plafond"] = [st.get("petits appels", [0, 0, 0, 0, 0])[4], st.get("aiguilleur", [0, 0, 0, 0, 1])[4]]
        r["meme_compte"] = await ev("(() => { const m = cvMonth(), J = pfLit().j[ymd(new Date())]; return Object.entries(m.par || {}).every(([k, v]) => !J[k] || Math.abs(J[k].u - v) < 1e-6) })()")
        # 2. jamais de contenu : seulement des étiquettes et des nombres
        brut = await ev("localStorage.getItem('copilote_perf')")
        r["sans_contenu"] = [x in brut for x in ["sk-test", "Quetzalcoatl", "Zorglub", "déchetterie", "Bonjour", "__ms"]]
        r["usage_cache"] = await ev("(() => { const u = { input_tokens: 1 }; Object.defineProperty(u, '__ms', { value: 5, enumerable: false }); return JSON.stringify(u) })()")
        await ev("pfNote('Appeler Marc au 06 12 34 56 78 sk-ant-xyz <b>', 0.01, 100)")
        r["etiquette_nettoyee"] = await ev("Object.keys(pfLit().j[ymd(new Date())]).filter(k => /Marc/.test(k))")
        # 3. médiane, p90, coût par jour, 30 jours, purge à 35 jours
        await ev("""(() => { const P = { v: 1, j: {} }, d = i => ymd(new Date(Date.now() - i * 864e5));
          for (let i = 1; i <= 29; i++) P.j[d(i)] = { conversation: { n: 10, u: 0.20, l: i <= 7 ? [3000, 3200, 3400, 3600, 9000] : [1000, 1200, 1400, 1600, 5000] },
                                                   'recherche web': { n: 2, u: 0.02, l: [2500, 2600] }, tri: { n: 5, u: 0.01, h: 1, l: [700, 800, 900] } };
          P.j[d(40)] = { conversation: { n: 1, u: 9, l: [1] } };
          LS.set('copilote_perf', P); const m = cvMonth(); m.usd = 1.5; LS.set('copilote_conso', m); pfNote('conversation', 0, 2000); })()""")
        r["purge"] = await ev("Object.keys(pfLit().j).length")
        S = await ev("(() => { const S = pfStats(30); return { L: S.L.map(x => [x.k, x.n, Math.round(x.u * 100) / 100, x.med, x.p90, x.m7, x.mAv, x.h]), jours: S.D.length, j1: [S.D[28].u, S.D[28].h].map(v => Math.round(v * 100) / 100) } })()")
        r["stats"] = S
        r["projection"] = await ev("(() => { const p = pfProjection(); return [Math.round(p.fin * 100) / 100, p.pct, Math.round(p.rythme * 100) / 100, p.base, p.jourPlein, p.deja] })()")
        await ev("(() => { const m = cvMonth(); m.usd = 6; LS.set('copilote_conso', m); CFG.cvCap = 8 })()")
        r["projection_depasse"] = await ev("(() => { const p = pfProjection(); return [Math.round(p.fin * 100) / 100, p.jourPlein] })()")
        r["alertes"] = await ev("pfAlertes().map(a => a.k + ' | ' + a.t + ' | ' + a.d)")
        await ev("(() => { const m = cvMonth(); m.usd = 1.5; LS.set('copilote_conso', m); CFG.cvCap = 20 })()")
        # 4. l'écran : replié dans Réglages > Connexions, lisible sur 384 px, barres CSS, jour touché, effacer
        await ev("openReglages('connexions')"); await pg.wait_for_timeout(800)
        r["replie"] = await ev("[!!$('pfSec'), $('pfSec').open, $('pfSec').previousElementSibling.contains($('cvCapIn')), $('pfBox').innerHTML.length]")
        await pg.click("#pfSec summary"); await pg.wait_for_timeout(300)
        r["ecran"] = await ev("""[$('pfBox').querySelectorAll('.pfR').length, $('pfBox').querySelectorAll('.pfJ button').length, !!$('pfBox').querySelector('svg, canvas'),
          $('pfBox').scrollWidth <= $('pfBox').clientWidth + 1, document.documentElement.scrollWidth <= 384, $('pfBox').textContent.includes('fin de mois prévue'),
          [...$('pfBox').querySelectorAll('[data-pfa]')].map(e => e.dataset.pfa)]""")
        r["ligne_conv"] = await ev("$('pfBox').querySelector('[data-pfc=\"conversation\"] .pfH').textContent.replace(/\\s+/g, ' ').trim()")
        await pg.screenshot(path="/tmp/test74.png", full_page=False)
        j0 = await ev("$('pfJour').textContent")
        await pg.click(".pfJ button >> nth=0"); await pg.wait_for_timeout(200)
        r["jour_touche"] = [j0 != await ev("$('pfJour').textContent"), await ev("$('pfJour').textContent")]
        await ev("pfNote('aiguilleur', 0.001, 400)"); await pg.wait_for_timeout(100)
        r["repeint_ouvert"] = await ev("$('pfBox').querySelector('[data-pfc=\"aiguilleur\"]') != null")
        await pg.click("#pfRaz"); r["raz_1"] = await ev("Object.keys(pfLit().j).length > 0")
        await pg.click("#pfRaz"); await pg.wait_for_timeout(200)
        r["raz_2"] = [await ev("Object.keys(pfLit().j).length"), await ev("$('pfBox').textContent.includes('Pas encore de mesure')")]
        # 5. le rapport technique
        await ev("pfNote('conversation', 0.05, 1500)")
        r["rapport"] = await ev("jvRapportTech().then(t => (t.match(/LOT D[^\\n]*\\n[^\\n]*\\n[^\\n]*/) || [''])[0])")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

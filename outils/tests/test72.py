import asyncio, json, datetime
from playwright.async_api import async_playwright
# Lot A, étape 3 : une synthèse partagée depuis Android (« NESTOR-SYNTHESE v1 ») va en mémoire. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
# copilote-memoire simulé ; Claude simulé (ne doit pas être appelé pour une synthèse). Données d'exemple seulement.
T = "2026-12-04"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => (m === 'info' ? { native: 44 } : { ok: true })) }) : gen() }) };
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, ciel: false, jour: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('tempo_autosp', JSON.stringify({ day: '%(T)s' }));
localStorage.setItem('zap_state', JSON.stringify({ items: [], doneDays: [] })); localStorage.setItem('zap_state_perso', JSON.stringify({ items: [], doneDays: [] }));
}
""" % {"T": T}
S1 = """NESTOR-SYNTHESE v1
sujet: Appli golf Fly18
statut: en cours
date: 2026-12-07
espace: perso
résumé: Carte des trous refaite.
Deuxième ligne du résumé, avec une adresse https://exemple.org/a
résultat: PWA en ligne
suite: Tester au practice
liens: https://exemple.org/fly18, https://exemple.org/doc"""
ROWS = {}; VU = []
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
                    for x in d.get("items", []): n[0] += 1; ROWS[x["id"]] = dict(x, supprime=False, maj="2026-12-04T09:%02d:%02d.000Z" % (n[0] // 60, n[0] % 60)); m.append({"id": x["id"], "maj": ROWS[x["id"]]["maj"]})
                    out["maj"] = m
                elif a == "oublier":
                    for i in d.get("ids", []): n[0] += 1; ROWS[i] = {"id": i, "iv": "", "ct": "", "supprime": True, "maj": "2026-12-04T09:%02d:%02d.000Z" % (n[0] // 60, n[0] % 60)}
                elif a == "liste": out.update(rows=sorted([x for x in ROWS.values() if x["maj"] > d.get("depuis", "")], key=lambda x: x["maj"]), plus=False)
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(out))
            if "api.anthropic.com" in u:
                VU.append(r.request.post_data or "")
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "{\"items\":[],\"updates\":[]}"}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1000)
        ev = pg.evaluate; r = {}
        await ev("""(async () => { const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']);
          await kvSet('cle', { key, tok: 'a'.repeat(43) }); })()""")
        await pg.reload(); await pg.wait_for_timeout(4000)
        await ev("CFG.key = 'sk-test'")
        taches = "[S.items.length, spaceState('pro').items.length]"
        r["avant"] = await ev(taches)
        # partage natif d'une synthèse : rangée en souvenir, pas de tâche, pas d'appel à Claude
        VU.clear(); await ev("t => capture(t, 'partage')", S1); await pg.wait_for_timeout(600)
        r["rangee"] = await ev("(() => { const x = depDe('appli-golf-fly18'); return x && [x.s, x.via, x.d, x.cl.statut, x.cl.date, x.cl.liens, x.t] })()")
        r["toast"] = await ev("[$('tTxt').textContent, $('tBtn').textContent]")
        r["pas_de_tache"] = [await ev(taches), len(VU)]
        r["cherche"] = await ev("memSearch('practice', 3).map(i => i.su)")
        id0 = await ev("depDe('appli-golf-fly18').id")
        # une nouvelle version (même minute, sans rev) : mise à jour sur place, puis « annuler » rend l'ancienne
        await ev("t => capture(t, 'partage')", S1.replace("statut: en cours", "statut: terminé").replace("Tester au practice", "Rien"))
        await pg.wait_for_timeout(400)
        r["maj"] = await ev("(id => { const L = [...MEM.items.values()].filter(i => i.s === 'claude'); return [L.length, L[0].id === id, L[0].cl.statut, $('tTxt').textContent] })(%s)" % json.dumps(id0))
        await pg.click("#tBtn"); await pg.wait_for_timeout(500)
        r["annule_maj"] = await ev("(() => { const x = depDe('appli-golf-fly18'); return [x.cl.statut, x.t.includes('practice')] })()")
        # rev explicite plus ancienne : ignorée
        await ev("t => capture(t, 'partage')", S1.replace("sujet:", "rev: 3\nsujet:"))
        await pg.wait_for_timeout(300)
        r["ancienne"] = await ev("[$('tTxt').textContent, depDe('appli-golf-fly18').cl.statut]")
        # même chemin que les dépôts : « subject » explicite, puis annuler une synthèse neuve = l'oublier
        await ev("t => capture(t, 'partage')", "NESTOR-SYNTHESE v1\nsubject: golf-fly18\nrev: 4\nsujet: Golf\nespace: pro\nresume: Neuf")
        await pg.wait_for_timeout(300)
        r["subject"] = await ev("(() => { const x = depDe('golf-fly18'); return x && [x.rev, x.d] })()")
        await pg.click("#tBtn"); await pg.wait_for_timeout(500)
        r["annule_neuve"] = await ev("!depDe('golf-fly18')")
        # partage web (titre — texte) : reconnue aussi
        await ev("t => capture(t, 'partage')", "Mon titre — " + S1.replace("Appli golf Fly18", "Autre sujet"))
        await pg.wait_for_timeout(300)
        r["web"] = await ev("!!depDe('autre-sujet')")
        # entête sans sujet : rien de créé, un mot
        await ev("t => capture(t, 'partage')", "NESTOR-SYNTHESE v1\nstatut: en cours")
        await pg.wait_for_timeout(300)
        r["illisible"] = [await ev("$('tTxt').textContent"), await ev(taches)]
        # tout le reste : comportement d'avant (un partage ordinaire devient une tâche)
        await ev("CFG.key = ''")
        await ev("t => capture(t, 'partage')", "Acheter du pain demain")
        await pg.wait_for_timeout(600)
        r["ordinaire"] = await ev("[S.items.map(i => i.title), [...MEM.items.values()].filter(i => i.s === 'claude').length]")
        await ev("t => capture(t, 'partage')", "Lire ceci : NESTOR-SYNTHESE v1 n'est pas en tête " + "x" * 300)
        await pg.wait_for_timeout(400)
        r["entete_loin"] = await ev("S.items.length")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

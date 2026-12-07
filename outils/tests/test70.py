import asyncio, json, datetime
from playwright.async_api import async_playwright
# Lot A, étape 1 : journal chiffré des retours. Serveur : python3 -m http.server 8765 --bind 127.0.0.1
# Le serveur de mémoire (copilote-memoire) est simulé : il garde les lignes chiffrées, sans rien en lire.
T = "2026-12-04"
def at(d, hm): return datetime.datetime.fromisoformat(d + "T" + hm + ":00+01:00")
INIT = """
window.__tn = [];
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); return m === 'info' ? { native: 44 } : { ok: true }; }) }) : gen() }) };
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, ciel: false, jour: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"pro"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('tempo_autosp', JSON.stringify({ day: '%(T)s' }));
const T = '%(T)s', it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'remarque', u: 2, due, time }, x || {});
localStorage.setItem('zap_state', JSON.stringify({ items: [
  it('w1', 'Relancer le devis Zorglub', T, null, { src: 'lecteur', conv: 'c1', convNom: 'Paul Exemple', convApp: 'WhatsApp' }),
  it('w2', 'Commander le câble Bidule', T, null), it('w3', 'Arroser les plantes Machin', T, null) ], doneDays: [] }));
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [], doneDays: [] }));
}
""" % {"T": T}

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
                    for x in d.get("items", []):
                        assert len(x["ct"]) <= 24000
                        n[0] += 1; ROWS[x["id"]] = dict(x, supprime=False, maj="2026-12-04T09:%02d:%02d.000Z" % (n[0] // 60, n[0] % 60)); m.append({"id": x["id"], "maj": ROWS[x["id"]]["maj"]})
                    out["maj"] = m
                elif a == "oublier":
                    for i in d.get("ids", []): n[0] += 1; ROWS[i] = {"id": i, "iv": "", "ct": "", "supprime": True, "maj": "2026-12-04T09:%02d:%02d.000Z" % (n[0] // 60, n[0] % 60)}
                elif a == "liste":
                    out["rows"] = sorted([x for x in ROWS.values() if x["maj"] > d.get("depuis", "")], key=lambda x: x["maj"]); out["plus"] = False
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(out))
            if "api.anthropic.com" in u:
                VU.append(r.request.post_data or "")
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "Bien, monsieur."}], "stop_reason": "end_turn", "usage": {"input_tokens": 10, "output_tokens": 10}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        ev = pg.evaluate; r = {}
        await ev("CFG.key = 'sk-test'; CFG.cvFlux = false")
        # une mémoire ouverte, gardée comme le fait l'appli (clé non exportable + jeton)
        await ev("""(async () => { const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt','decrypt']);
          await kvSet('cle', { key, tok: 'a'.repeat(43) }); MEM.key = null; await memUnlock(); await memRemember('Le portail de Paul Exemple a le code 1234', 'pro'); })()""")
        await pg.wait_for_timeout(500)
        # les vrais gestes : pas pertinent, c'est fait, changer d'espace, règle de tri, puis une entrée « témoin »
        await ev("(() => { lecPasPertinent(S.items.find(i => i.id === 'w1'), 'info'); })()")
        await ev("(() => { openEdit(S.items.find(i => i.id === 'w2')); $('eFait').click(); })()")
        await ev("(() => { openEdit(S.items.find(i => i.id === 'w3')); jvChangeEspace(cur); })()")
        await ev("jvRegleApply({ sujet: 'Fnac', effet: 'ignorer', action: 'ajouter' })")
        await ev("(() => { const d = lecPoseRegle({ id: 'g1', nom: 'Groupe Foot', g: true, app: 'WhatsApp' }, 'info'); d(); })()")
        await ev("jrnAdd('test', { src: 'sms', sp: 'perso', raison: 'témoin', x: 'Quetzalcoatl témoin 42 ' + 'y'.repeat(400) })")
        await pg.wait_for_timeout(1500)
        r["jrn_local"] = await ev("[...MEM.jrn.values()].map(o => [o.k, o.j, o.n, o.e.map(e => e.ty + '/' + (e.so || '') + '/' + (e.sp || '') + '/' + (e.r || ''))])")
        r["snippet_max"] = await ev("Math.max(...[...MEM.jrn.values()].flatMap(o => o.e.map(e => (e.x || '').length)))")
        r["items_size"] = await ev("MEM.items.size")
        r["attente_vide"] = await ev("(LS.get(JRN_ATT, []) || []).length === 0")
        # côté serveur : seulement du chiffré ; le journal y est bien, et se relit avec la clé
        r["serveur_lignes"] = len(ROWS)
        r["serveur_clair"] = any("Quetzalcoatl" in json.dumps(x) for x in ROWS.values())
        r["serveur_jrn"] = await ev("""(async rows => { let n = 0; for (const x of rows) { try { const o = await memOpenRow(x); if (o.k === 'jrn') n += o.e.length; } catch (e) {} } return n; })(%s)""" % json.dumps([x for x in ROWS.values() if not x["supprime"]]))
        # jamais visible : recherche, liste, compteurs, contexte de Claude
        r["recherche"] = await ev("memSearch('Quetzalcoatl témoin', 20).length + memSearch('Zorglub devis', 20).length")
        r["souvenirs_claude"] = await ev("cvSouvenirs('Quetzalcoatl témoin Zorglub').includes('Quetzalcoatl')")
        r["liste"] = await ev("(() => { paintMem(); return $('cvMemList').textContent.includes('Quetzalcoatl') })()")
        r["compte"] = await ev("(() => { regSubs(); return ($('regSub-memoire') || {}).textContent || '' })()")
        VU.clear()
        await ev("cvSend('Que sais-tu de Quetzalcoatl et de Zorglub ?', {})"); await pg.wait_for_timeout(1500)
        r["claude_appels"] = len(VU)
        r["claude_souvenir"] = any("code 1234" in v for v in VU)   # la mémoire part bien chez Claude (le test n'est pas vide)
        r["claude_journal"] = any("témoin 42" in v or "yyyyyyyy" in v for v in VU)
        # beaucoup de retours le même jour : une nouvelle part avant 12 ko, jamais au-delà de la limite du serveur
        await ev("(() => { for (let i = 0; i < 160; i++) jrnAdd('fait', { src: 'tache', sp: 'pro', x: 'Tâche numéro ' + i + ' ' + 'z'.repeat(140) }); })()")
        await pg.wait_for_timeout(3000)
        r["parts"] = await ev("[...MEM.jrn.values()].filter(o => o.j === '%s').map(o => [o.n, o.e.length]).sort()" % T)
        r["ct_max"] = max(len(x["ct"]) for x in ROWS.values())
        # un autre appareil (même mémoire, rechargée) : le journal revient, toujours à part
        await pg.reload(); await pg.wait_for_timeout(4000)
        r["recharge"] = await ev("[MEM.items.size, MEM.jrn.size, [...MEM.jrn.values()].reduce((a, o) => a + o.e.length, 0)]")
        await ev("(async () => { await rowsDo(s => s.clear()); await kvSet('last', '1970-01-01T00:00:00Z'); MEM.last = '1970-01-01T00:00:00Z'; MEM.items.clear(); MEM.jrn.clear(); await memSync(); })()")
        await pg.wait_for_timeout(1500)
        r["autre_appareil"] = await ev("[MEM.items.size, MEM.jrn.size, memSearch('Quetzalcoatl', 5).length]")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

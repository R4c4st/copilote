import asyncio, json, os, time
from playwright.async_api import async_playwright
# Lot 71 : colis seulement côté perso ; la bande « où je dors » côté perso ; les veilles (outil de Nestor, bande, liste,
# arrivée avec résumé et suite, « pas ça », relance préparée, contexte de Claude) ; Messages ouvert sur une conversation avec un texte prêt.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
NOW = int(time.time() * 1000)
INIT = """
window.__tn = [];
const J = n => { const d = new Date(); d.setDate(d.getDate() + n); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
window.__V = [];
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return (ev, cb) => { if (ev === 'veille') window.__veilCb = cb; return Promise.resolve({ remove(){} }); };
  if (k === 'info') return async () => ({ native: 39 });
  if (k === 'conversations') return async () => ({ items: [{ id: 'cB', nom: 'Marc Martin', app: 'WhatsApp', g: false, maj: Date.now() - 6e5, peut: true, der: { t: Date.now() - 6e5, moi: false, x: 'Je regarde ça' } }] });
  if (k === 'fil') return async o => ({ id: o.id, m: [{ t: Date.now() - 9e5, moi: true, x: 'Tu me dis pour le devis ?' }, { t: Date.now() - 6e5, moi: false, x: 'Je regarde ça' }] });
  if (k === 'veilles') return async () => ({ liste: JSON.parse(JSON.stringify(window.__V)), pleinEcran: true, notifAccess: true });
  if (k === 'veilleAjoute') return async o => { __tn.push(['veilleAjoute', o.v]); const v = Object.assign({}, o.v, { etat: 'attente', cree: Date.now() }); window.__V.push(v); return v; };
  if (k === 'veilleEtat') return async o => { __tn.push(['veilleEtat', o]); const v = window.__V.find(x => x.id === o.id); if (v) { v.etat = o.etat; if (o.etat === 'attente') delete v.arrive; } return { ok: true }; };
  return async o => { __tn.push([k, o || null]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric', contacts: '' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"pro"');
localStorage.setItem('tempo_colis', JSON.stringify([{ id: 'k1', st: 'dispo', carrier: 'Mondial Relay', shop: 'Vinted', place: 'Tabac du Centre', code: '123456', firstAt: Date.now() - 864e5, lastAt: Date.now() - 864e5, until: J(4) }]));
localStorage.setItem('copilote_sejours', JSON.stringify([{ id: 's1', lieu: 'Client Martin', ville: 'Meaux', du: J(-1), au: J(2), at: Date.now(), h: { nom: 'BnB du Parc', ville: 'Serris', du: J(-1), n: 3 } }]));
"""
RES = {"resume": "Thomas valide le devis, monsieur.", "suite": "Vous pouvez le remercier.", "tache": {"titre": "Commander le matériel Siebert", "date": "", "heure": ""}}
PARSE = {"quoi": "le colis Amazon", "type": "colis", "qui": [], "mots": ["Amazon"], "jusqu_au": ""}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 412, "height": 900})
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysx = json.dumps(body.get("system", ""), ensure_ascii=False)
                txt = json.dumps(RES, ensure_ascii=False) if "Il attendait" in sysx else json.dumps(PARSE, ensure_ascii=False) if "Il dit ce qu'il attend" in sysx else "Bonjour Thomas, avez-vous pu regarder le devis ? Merci !" if "relance" in sysx else "{}"
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": txt}], "stop_reason": "end_turn", "usage": {"input_tokens": 1, "output_tokens": 1}}))
            if "photon.komoot.io" in u: return await r.fulfill(status=200, content_type="application/json", body='{"features":[]}')
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await ctx.route("**/*", route); await ctx.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2500)
        r = {}
        # 1. colis : pas côté pro, oui côté perso
        r["colis_pro"] = await pg.evaluate("!!document.querySelector('#glance [data-g=colis]')")
        r["bande_pro"] = await pg.evaluate("$('sejB') && !$('sejB').hidden ? $('sejB').textContent : null")
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(800)
        r["colis_perso"] = await pg.evaluate("!!document.querySelector('#glance [data-g=colis]')")
        # 2. la bande côté perso : la nuit (BnB), sa ville, le retour
        r["bande_perso"] = await pg.evaluate("$('sejB') && !$('sejB').hidden ? $('sejB').textContent : null")
        await pg.evaluate("LS.set('copilote_sejours', [{ id: 's2', lieu: 'Client Martin', ville: 'Meaux', du: today(), au: jvAjoute(today(), 1), at: Date.now() }]); render()"); await pg.wait_for_timeout(300)
        r["bande_perso_sans_nuit"] = await pg.evaluate("$('sejB') && !$('sejB').hidden ? $('sejB').textContent : null")
        await pg.evaluate("LS.set('copilote_sejours', []); render()"); await pg.wait_for_timeout(300)
        r["bande_perso_rien"] = await pg.evaluate("$('sejB') ? $('sejB').hidden : 'absente'")
        # 3. les veilles
        r["outil"] = await pg.evaluate("jvOutils().some(t => t.name === 'veiller')")
        await pg.evaluate("veilApply({ quoi: 'le mail de Thomas pour le devis', type: 'mail', qui: ['Thomas Evrot'], mots: ['devis'], jusqu_au: jvAjoute(today(), 1) })"); await pg.wait_for_timeout(800)
        r["ajoute"] = await pg.evaluate("__tn.filter(x => x[0] === 'veilleAjoute').map(x => [x[1].quoi, x[1].type, x[1].qui, x[1].mots, x[1].jusqu > Date.now(), x[1].sp])")
        r["bande_veille"] = await pg.evaluate("$('veilB') && !$('veilB').hidden ? $('veilB').textContent : null")
        r["contexte"] = await pg.evaluate("cvContexte().then(c => (c.match(/Ses veilles[\\s\\S]*/) || [''])[0].slice(0, 160))")
        # elle arrive (le téléphone l'a vue) : bande dorée, toast, feuille avec résumé et suite
        await pg.evaluate("""(() => { const v = window.__V[0]; v.etat = 'arrive'; v.arrive = { t: Date.now(), app: 'Gmail', pkg: 'com.google.android.gm', titre: 'Thomas Evrot', texte: 'Re: Devis Siebert — c\\'est validé, on lance.', cle: 'k', h: 'abc' }; window.__veilCb && window.__veilCb({}); })()""")
        await pg.wait_for_timeout(800)
        r["bande_arrive"] = await pg.evaluate("[$('veilB').classList.contains('ar'), $('veilB').textContent]")
        await pg.evaluate("$('veilB').click()"); await pg.wait_for_timeout(1200)
        r["arrivee"] = await pg.evaluate("$('veilASh') && $('veilASh').classList.contains('show') ? [$('veilASh').querySelector('.lab').textContent, $('veilRes').textContent, [...$('veilAct').querySelectorAll('button')].map(b => b.textContent)] : null")
        r["vu"] = await pg.evaluate("__tn.some(x => x[0] === 'veilleVu')")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/veil71_arrivee.png")
        await pg.evaluate("$('veilAct').querySelector('[data-k=tache]').click()"); await pg.wait_for_timeout(300)
        r["tache"] = await pg.evaluate("S.items.some(i => i.title === 'Commander le matériel Siebert')")
        await pg.evaluate("$('veilAct').querySelector('[data-k=pasca]').click()"); await pg.wait_for_timeout(500)
        r["pas_ca"] = await pg.evaluate("[__tn.filter(x => x[0] === 'veilleEtat').map(x => x[1].etat), $('veilB').classList.contains('ar')]")
        # toujours rien : la relance préparée
        await pg.evaluate("appUrl('copilote://veille?id=' + window.__V[0].id + '&relance=1')"); await pg.wait_for_timeout(1500)
        r["relance"] = await pg.evaluate("$('veilASh').classList.contains('show') ? [$('veilASh').querySelector('.lab').textContent, $('veilRel').value, [...$('veilAct').querySelectorAll('button')].map(b => b.textContent)] : null")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/veil71_relance.png")
        await pg.evaluate("hide()"); await pg.wait_for_timeout(300)
        # la liste et « guetter » d'une phrase
        await pg.evaluate("veilFeuille()"); await pg.wait_for_timeout(600)
        await pg.fill("#veilIn", "préviens-moi quand le colis Amazon arrive"); await pg.evaluate("$('veilGo').click()"); await pg.wait_for_timeout(1200)
        r["guetter"] = await pg.evaluate("__tn.filter(x => x[0] === 'veilleAjoute').map(x => [x[1].quoi, x[1].type, x[1].mots])")
        r["liste"] = await pg.evaluate("[...$('veilSh').querySelectorAll('.veilL b')].map(x => x.textContent)")
        if os.environ.get("SHOTS"): await pg.screenshot(path="/tmp/veil71_liste.png")
        r["errors"] = errors
        # Messages : la relance ouverte dans la conversation, texte prêt
        pg2 = await ctx.new_page(); err2 = []; pg2.on("pageerror", lambda e: err2.append(str(e)))
        await pg2.add_init_script("""window.NestorMessages = window.NestorBulle = { natif: () => 39, liste: () => JSON.stringify([{ id: 'cB', nom: 'Marc Martin', app: 'WhatsApp', g: false, maj: Date.now(), peut: true, der: { t: Date.now(), moi: false, x: 'Je regarde ça' } }]), fil: id => JSON.stringify({ id, nom: 'Marc Martin', app: 'WhatsApp', peut: true, m: [{ t: Date.now(), moi: false, x: 'Je regarde ça' }] }), vu(){}, reglage: () => '{}', envoyerAsync(){}, signal(){}, dicter(){}, dicterFin(){}, dicterAnnuler(){} };""")
        await pg2.goto("http://127.0.0.1:8765/messages.html?c=cB&t=" + "Tu%20as%20pu%20regarder%20%3F"); await pg2.wait_for_timeout(1500)
        r["messages_relance"] = await pg2.evaluate("[$('conv').classList.contains('show'), (() => { try { return $('convIf').contentWindow.document.getElementById('tx').value; } catch (e) { return String(e); } })()]")
        r["errors2"] = err2
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

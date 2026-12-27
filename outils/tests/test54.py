import asyncio, json, time, datetime
from playwright.async_api import async_playwright
# Lot 80 : le ciel du jour. La journée traverse la constellation (dôme de 7 h à 22 h), le soleil = maintenant,
# une seule phrase (le prochain pas), le pas à pas automatique les jours chargés avec ‹ › et retour au « tout le ciel »,
# les noms collés à leur étoile sans se chevaucher, les bandes devenues astres, le mode intervention, le soir « demain »,
# le soleil qu'on tire pour un imprévu, et la case qui ramène l'ancien accueil (le fil).
# Horloge figée (heure de Paris). À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
T = time.strftime("%Y-%m-%d")
HIER = (datetime.date.fromisoformat(T) - datetime.timedelta(days=1)).isoformat()
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async () => (m === 'info' ? { native: 43 } : { ok: true })) }) : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false, ciel: true, pasAuto: true }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"'); localStorage.setItem('tempo_hint_ring', '1');
localStorage.setItem('copilote_paroles', JSON.stringify({ L: [{ id: 'pr1', sens: 'eux', qui: 'Thomas', quoi: "le plan de l'Hôtel du Parc", date: '%(H)s', heure: '10:00', etat: 'ouverte', sp: 'perso', cree: Date.now() - 2 * 864e5 }] }));
const T = '%(T)s', it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'tache', u: 2, due, time }, x || {});
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('a', 'Récupérer les clés de la salle des fêtes à Meaux', T, '15:00', { cat: 'rdv', u: 3 }),
  it('b', 'Nettoyer la maison', T, null, { moment: 'libre' }), it('c', 'Préparer la décoration', T, '17:00'), it('d', 'Dîner chez Julie Exemple', T, '19:30', { cat: 'rdv' }),
  it('e', 'Payer la cantine', T, null), it('g', 'Commander le gâteau', T, null), it('h', 'Appeler le traiteur', T, '11:00', { cat: 'appel' }),
  it('f', 'Sortir les poubelles', T, null, { done: true, doneAt: new Date(T + 'T07:40:00').getTime() }) ], doneDays: [] }));
""" % {"T": T, "H": HIER}
CHEV = """(() => { const L = [...document.querySelectorAll('#cielJour .cLab')].map(e => e.getBoundingClientRect()); let n = 0;
  for (let a = 0; a < L.length; a++) for (let b = a + 1; b < L.length; b++) { const p = L[a], q = L[b]; if (p.x < q.x + q.width && q.x < p.x + p.width && p.y < q.y + q.height && q.y < p.y + p.height) n++; } return [L.length, n]; })()"""

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=datetime.datetime.fromisoformat(T + "T09:02:00+01:00"))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2500)
        await pg.evaluate("render()"); await pg.wait_for_timeout(600)
        r = {}
        # 1. le ciel est là, le fil (ancien accueil) caché, une seule phrase, le pas à pas parti tout seul (journée chargée)
        r["ciel"] = await pg.evaluate("[document.body.classList.contains('cielOn'), !!$('cielJour'), getComputedStyle($('fil') || document.body).display === 'none' || !$('fil'), $('point').textContent, $('pasBar').textContent]")
        # 2. ‹ › : on avance et on revient exactement au même pas
        p0 = await pg.evaluate("$('point').textContent")
        await pg.click("#pasBar button[data-p='1']"); await pg.wait_for_timeout(200)
        r["pas_suivant"] = await pg.evaluate("[$('point').textContent, $('pasBar').textContent]")
        await pg.click("#pasBar button[data-p='-1']"); await pg.wait_for_timeout(200)
        r["pas_retour"] = await pg.evaluate("$('point').textContent") == p0
        # 3. « tout le ciel » : on sort du pas à pas, et on y revient
        await pg.click("#pasBar button[data-p='mode']"); await pg.wait_for_timeout(200)
        r["tout_le_ciel"] = await pg.evaluate("[$('pasBar').textContent, document.querySelectorAll('#cielJour .fP.terne').length]")
        await pg.click("#pasBar button[data-p='mode']"); await pg.wait_for_timeout(200)
        r["pas_revenu"] = await pg.evaluate("[$('pasBar').textContent, document.querySelectorAll('#cielJour .fP.terne').length > 0]")
        # 4. les noms : collés à leur étoile, jamais l'un sur l'autre ; les bandes devenues astres (la parole en retard)
        r["noms"] = await pg.evaluate(CHEV)
        r["astres"] = await pg.evaluate("[...document.querySelectorAll('#cielJour .cAstre')].map(a => a.getAttribute('class'))")
        # 5. toucher une étoile : la fiche flash sous la phrase, et ce pas devient le pas en cours
        await pg.evaluate("document.querySelector('#cielJour .fP[data-id=c]').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); await pg.wait_for_timeout(300)
        r["etoile"] = await pg.evaluate("[!$('cielPop').hidden, $('cielPop').textContent.includes('décoration'), PAS.id]")
        # 6. 15 h 20 : un rendez-vous en cours, le mode intervention (pas d'étoile qui attend près du soleil)
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T15:20:00+01:00")); await pg.evaluate("render()"); await pg.wait_for_timeout(400)
        r["intervention"] = await pg.evaluate("[$('point').textContent, document.querySelectorAll('#cielJour .cAttente').length]")
        r["noms_15h"] = await pg.evaluate(CHEV)
        # 7. le soleil qu'on tire : un imprévu jusqu'à 16 h 45 (au quart d'heure)
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T16:10:00+01:00")); await pg.evaluate("render()"); await pg.wait_for_timeout(400)
        r["imprevu"] = await pg.evaluate("""(() => { const so = document.querySelector('#cielJour .cSolHit'), G = cielGeo(), D = filDonnees(today());
          const x = t => { const p = cielPt(G, cielT(D, new Date(today() + 'T' + t + ':00').getTime())); const m = $('cielJour').getScreenCTM(); return [m.a * p.x + m.e, m.d * p.y + m.f]; };
          const [x0, y0] = x('16:10'), [x1, y1] = [x0 + 12, y0];
          so.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, clientX: x0, clientY: y0, pointerId: 1 }));
          so.dispatchEvent(new PointerEvent('pointermove', { bubbles: true, clientX: x1, clientY: y1, pointerId: 1 }));
          const fant = $('cFant').querySelector('text').textContent;
          so.dispatchEvent(new PointerEvent('pointerup', { bubbles: true, clientX: x1, clientY: y1, pointerId: 1 }));
          return [fant, (FIL.imp || []).length]; })()""")
        await pg.wait_for_timeout(300)
        r["imprevu_trace"] = await pg.evaluate("document.querySelectorAll('#cielJour .cBloc.imp').length")
        # 8. 21 h 10 : le ciel montre demain
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T21:10:00+01:00")); await pg.evaluate("render()"); await pg.wait_for_timeout(400)
        r["soir"] = await pg.evaluate("[$('point').textContent, [...document.querySelectorAll('#cielJour .fH')].map(e => e.textContent)]")
        # 9. les noms courts : coupés au mot, jamais sur un petit mot
        r["courts"] = await pg.evaluate("[filCourt('Récupérer les clés de la salle des fêtes à Meaux'), nomCourt({ title: 'Envoyer le devis pour la barrière automatique du client' }), nomCourtMin({ title: 'Appeler le traiteur' })]")
        # 10. la case décochée : retour exact à l'ancien accueil (le fil)
        await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[$('cielChk').checked, $('pasChk').checked]")
        await pg.evaluate("$('cielChk').checked = false; $('cielChk').onchange()"); await pg.wait_for_timeout(400)
        r["sans_ciel"] = await pg.evaluate("[document.body.classList.contains('cielOn'), !!$('cielJour'), !!$('fil') && getComputedStyle($('fil')).display !== 'none', $('pasBar').hidden]")
        await pg.evaluate("$('cielChk').checked = true; $('cielChk').onchange()"); await pg.wait_for_timeout(300)
        r["rapport"] = await pg.evaluate("(async () => (await jvRapportTech()).includes('LE CIEL DU JOUR'))()")
        r["erreurs"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

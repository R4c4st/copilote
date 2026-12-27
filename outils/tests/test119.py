import asyncio, json, time
from playwright.async_api import async_playwright
# v238 (appli 65 simulée) : santé qui ne répond pas, suites simples chez le secrétaire et accusé à voix haute, surnoms,
# rapport technique sans texte, veilleur qui propose de trancher. Données inventées, Claude et l'appli simulés.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
INIT = """
window.__tn = []; window.__sante = null;
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const REP = { info: { native: 65 }, sonState: { ringer: 2, dnd: false }, speak: {} };
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); if (m === 'santeLire') return JSON.parse(JSON.stringify(window.__sante)); return REP[m] || { ok: true }; }) }) : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, jvSante: true, jvParle: true, vAuto: false }));
"""
REPONSE = {"t": "C'est noté.", "attente": 0}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 390, "height": 844}, timezone_id="Europe/Paris"); errs, rate = [], []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                await asyncio.sleep(REPONSE["attente"])
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": REPONSE["t"]}], "stop_reason": "end_turn", "usage": {"input_tokens": 9, "output_tokens": 9}}))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2500); ev = pg.evaluate
        def ok(nom, v, vu=""):
            if not v: rate.append([nom, vu])
        await ev("async () => { MEM.tok = 'A'.repeat(43); MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); }")

        # A. santé
        await ev("window.__sante = { nuits: [], pas: [], poids: [], repos: [], seances: [], perms: [], manque: { sommeil: 'delai', pas: 'delai' } }")
        r = await ev("toolSanteBilan({ jours: 7 })"); m = " ".join(r.get("manque", []))
        ok("délai : la vraie raison, sans accuser la montre", "ne répond pas" in m and "redémarrer le téléphone" in m and "Garmin" not in m, m)
        ok("la balance n'a pas échoué : sa ligne reste", "Withings" in m, m)
        ok("lecture hors délai pas gardée", await ev("JV_SANTE_MEM === null"))
        t = await ev("jvSanteCourt(window.__sante)"); ok("réglages : même raison", "ne répond pas" in t and "Garmin" not in t, t)
        ok("pas d'alerte de fraîcheur sur une lecture ratée", await ev("jvSanteFraicheur(window.__sante) === null"))
        await ev("""() => { LS.set(JV_SANTE_ETAT, null); const J = 864e5, a = Date.now() - 6 * J;
          window.__sante = { nuits: [{ debut: a - 7 * 3600e3, fin: a, leger: 400, fcMoy: 55 }], pas: [{ d: ymd(new Date()), n: 900 }], poids: [{ t: Date.now() - 4 * J, kg: 70 }], repos: [], seances: [], perms: [], manque: {} }; }""")
        r = await ev("toolSanteBilan({ jours: 7 })")
        ok("date de dernière donnée par type", set(r.get("derniere_donnee", {})) >= {"sommeil", "poids", "pas"}, r.get("derniere_donnee"))
        a = await ev("jvSanteFraicheur(window.__sante)"); ok("sommeil vieux : alerte datée", a and a["t"].startswith("Plus de données de sommeil depuis le "), a)
        x = await ev("async () => { LS.set('copilote_sante_vu', {}); const u = await jvSantePrep(true); LS.set('copilote_sante_vu', { frais: jvAjoute(ymd(new Date()), -1) }); const v = await jvSantePrep(true); return [u, v]; }")
        ok("au plus une fois tous les 3 jours", "Plus de données" in x[0] and "Plus de données" not in x[1], x)
        ok("poids de 4 jours : pas d'alerte", "poids" not in x[0].lower(), x[0])
        ok("pouls des nuits gardé pour la référence", await ev("async () => { delete window.__sante.nuits[0].fcMoy; const d = await jvSanteLire(36, true); return d.nuits[0].fcMoy === 55; }"))

        # B. aiguillage des suites
        async def route_apres(question, dit):
            return await ev("""async ([q, d]) => { JV_ROUTE_DER = { ag: 'majordome', at: Date.now() }; JV.view = [{ r: 'u', t: 'x' }, { r: 'a', t: q }, { r: 'u', t: d }]; const R = await jvAiguillage(d, {}); return [R.ag, R.pq]; }""", [question, dit])
        for q, d, att in [("Je te mets un rappel pour demain ?", "oui", "secretaire"), ("Voilà qui est fait.", "merci beaucoup", "secretaire"), ("Autre chose ?", "qu'est-ce que j'ai demain", "secretaire"),
                          ("Veux-tu que j'envoie le mail ?", "oui", "majordome"), ("Tu veux en parler ?", "oui", "majordome"), ("Autre chose ?", "je suis épuisé", "majordome"),
                          ("Autre chose ?", "tu en penses quoi", "majordome"), ("Autre chose ?", "et pour le reste fais comme tu veux", "majordome")]:
            r = await route_apres(q, d); ok("suite « %s » → %s" % (d, att), r[0] == att, [q, r])
        r = await ev("""async () => { JV_ROUTE_DER = { ag: 'majordome', at: Date.now() }; JV.view = [{ r: 'a', t: 'Je le note ?' }, { r: 'u', t: 'oui' }]; await jvAiguillage('oui', {});
          JV.view = [{ r: 'a', t: 'Et pour quelle raison ?' }, { r: 'u', t: 'x' }]; return (await jvAiguillage('parce que ça traîne depuis des mois', {})).ag; }""")
        ok("il reprend la main dès que ça se complique", r == "majordome", r)

        # l'accusé à voix haute
        async def parle(attente):
            REPONSE.update(t="Voilà.", attente=attente)
            await ev("() => { __tn.length = 0; JV.view = []; JV.busy = false; }")
            await ev("cvSend('raconte-moi une histoire', { voix: true })"); await pg.wait_for_timeout(1500)
            return await ev("__tn.filter(x => x[0] === 'speak').map(x => x[1].text)")
        L = await parle(4.2); ok("rien après 3 s : « Je regarde. », une fois, avant la réponse", L.count("Je regarde.") == 1 and L[0] == "Je regarde.", L)
        L = await parle(0); await pg.wait_for_timeout(3500); ok("réponse rapide : aucun accusé", "Je regarde." not in await ev("__tn.filter(x => x[0] === 'speak').map(x => x[1].text)"), L)
        await ev("CFG.jvDiscret = true"); L = await parle(4.2); ok("voix non permise : silence", not L, L); await ev("CFG.jvDiscret = false")
        REPONSE.update(t="C'est noté.", attente=0)

        # C. surnoms
        await ev("window.l1Muet = () => false")
        await ev("""async () => { const d = new Date(Date.now() + 3 * 864e5), j = d.getDate(), m = d.getMonth() + 1;
          await memRememberMany([{ t: 'anniversaire', an: { nom: 'Capucine', j, m } }, { t: 'anniversaire', an: { nom: 'Capuche', j, m } }], 'test');
          await toolCadeauNoter({ personne: 'Capuche', idee: 'un carnet' }); window.__j = [j, m]; }""")
        ok("deux prénoms proches : question posée une fois", await ev("jvSurnomQuestion() === true && jvSurnomQuestion() === false && jvAnnivs().length === 2"))
        for d, att in [("Capuche c'est le surnom de Capucine", ["pose", "Capucine", "Capuche"]), ("le surnom de ma fille Capucine c’est Capuche", ["pose", "Capucine", "Capuche"])]:
            r = await ev("t => jvSurnomDemande(t)", d); ok("compris : " + d, r and [r["t"], r["vrai"], r["sur"]] == att, r)
        ok("une question n'est pas une déclaration", await ev("jvSurnomDemande(\"c'est quoi le surnom de Capucine ?\") === null && jvSurnomDemande('le client et le fournisseur sont la même personne') === null"))
        await ev("cvSend(\"Capuche et Capucine c'est la même personne\", {})"); await pg.wait_for_timeout(500)
        r = await ev("jvSurnomPose('Capucine', 'Capuche')")
        r = await ev("({ a: jvAnnivs().map(a => a.nom), i: jvIdeesPour('Capucine').length, f: jvProches().map(i => [i.pe.nom, jvSurnoms(i.pe)]), c: jvProchesListe() })")
        ok("une seule entrée, au vrai prénom", r["a"] == ["Capucine"], r)
        ok("idées cadeaux suivies, contexte pour Claude", r["i"] == 1 and "Capuche = Capucine" in r["c"], r)
        ok("une seule fiche", r["f"] == [["Capucine", ["Capuche"]]], r["f"])
        await ev("CFG.contacts = ''; void 0")
        await ev("cvSend(\"Capuche n'est plus le surnom de Capucine\", {})"); await pg.wait_for_timeout(500)
        ok("retiré d'une phrase", await ev("jvSurnoms(jvProches()[0].pe).length === 0 && jvAnnivs().length === 2"))

        # D. rapport sans texte
        await ev("""() => { LS.set('copilote_beta', 0); CFG.jvRapportExtraits = true;
          CFG.contacts = 'Barnabé Quillet; ; 0612345678'; S.items.push({ id: 'z1', title: 'Commander la vanne rouge du local', cat: 'tache', created: Date.now(), done: false }); save();
          LEC.regles.x = { nom: 'Équipe des lutins', g: true, quoi: 'ignorer' };
          jvBN('raté', 'réponse', 'Barnabé 06 12 34 56 78 : Commander la vanne rouge du local'); jvBN('incompris', 'tri', 'petit modèle : « bonjour Barnabé »');
          LS.set('copilote_veilleur', { w: {}, hist: [{ j: ymd(new Date()), k: 'retard', t: 'Barnabé attend la vanne', avis: null }] }); }""")
        t = await ev("jvRapportTech(7)")
        for mot in ["Barnabé", "Quillet", "vanne rouge", "lutins", "06 12", "attend la vanne", "bonjour Barnab", "Capuc"]:
            ok("rapport sans « %s »" % mot, mot not in t, [l for l in t.split("\n") if mot in l][:2])
        ok("alias stables et comptes gardés", "contact 1" in t and "tâche 1" in t and "groupe 1" in t and "3. BOÎTE NOIRE" in t)
        ok("état santé sans valeurs", "SANTÉ (état, sans valeurs)" in t and "dernière donnée : sommeil " in t)

        # E. veilleur
        r = await ev("""async () => { const j = ymd(new Date()), J = k => jvAjoute(j, -k);
          for (const sp of ['pro', 'perso']) { const s = spaceState(sp); s.items = []; if (sp === SPACE) S.items = []; LS.set(SKEY(sp), s); }
          S.items.push({ id: 'v1', title: 'Ranger le garage', cat: 'tache', created: 1, done: false, ppN: 4 }); save();
          LS.set('copilote_veilleur', { w: {}, hist: [3, 2, 1].map(k => ({ j: J(k), k: 'report', t: 'Le garage attend toujours qu’on le range', suj: 'v1' })) });
          const h = await jvVeilleurNuit(true); const tu = jvVeilTu(S.items[0]), S2 = (await jvVeilleurSignaux()).filter(x => /garage/.test(x.t)).length;
          S.items[0].due = jvAjoute(j, 2); save(); const proche = jvVeilTu(S.items[0]); S.items[0].due = null; save();
          return { h, tu, S2, proche, encore: jvVeilChoix(jvAjoute(j, 1)) }; }""")
        ok("un choix, puis silence", r["h"]["k"] == "choix" and r["tu"] and r["S2"] == 0 and r["encore"] is None, r)
        ok("une échéance à 2 jours lève le silence", r["proche"] is False, r)
        await ev("() => openConv()"); await pg.wait_for_timeout(1200)
        await ev("() => { JV.view = []; const v = jvVeil(); v.hist.slice(-1)[0].livre = 0; LS.set('copilote_veilleur', v); jvVeilleurLivre(true); cvPaint(); }"); await pg.wait_for_timeout(400)
        ok("trois boutons", await ev("document.querySelectorAll('#cvList [data-vch]').length === 3"), await ev("[JV.view.map(v => v.k || v.r), cvVisible(), jvVeil().hist.slice(-1)[0], $('cvList').innerHTML.slice(-300)]"))
        ok("rien n'est supprimé sans son geste", await ev("S.items.length === 1"))
        await ev("() => { const b = document.querySelector('#cvList [data-vch=abandon]'); if (b) b.click(); }"); await pg.wait_for_timeout(400)
        ok("abandonner : retirée, avec « annuler »", await ev("S.items.length === 0 && /annuler/i.test(document.body.textContent)"))
        print({"rate": rate, "errors": errs}); await b.close()
asyncio.run(main())

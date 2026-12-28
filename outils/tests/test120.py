import asyncio, json, re
from playwright.async_api import async_playwright
# v239 : tout sur Claude Haiku, sans préchauffe, plafond à 2 $. Aucune requête vers Sonnet dans les parcours, outils (noter, c'est fait, reporter,
# agenda, santé, confirmation), tarif et palier, migration du plafond avec dépense déjà faite, avertissement à 80 %, arrêt au plafond.
# Données inventées, Claude simulé. À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
BASE = "http://127.0.0.1:8765"
INIT = """
if (!localStorage.getItem('zap_cfg')) {
  localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, jvParle: false, vSay: '0', jvVeilleur: true }));
  const m = new Date().toLocaleString('sv-SE', { timeZone: 'Europe/Paris' }).slice(0, 7);
  localStorage.setItem('copilote_conso', JSON.stringify({ month: m, usd: 17.5, haiku: 0.5, n: 300, par: { brief: 2.21 } }));
}
"""
CALLS, FILE = [], []   # requêtes parties vers Claude ; réponses à outils à servir dans l'ordre
U = {"input_tokens": 1000, "output_tokens": 100}
def outil(nom, x): return {"content": [{"type": "tool_use", "id": "t%d" % len(CALLS), "name": nom, "input": x}], "stop_reason": "tool_use", "usage": U}
def texte(t): return {"content": [{"type": "text", "text": t}], "stop_reason": "end_turn", "usage": U}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 390, "height": 844}, timezone_id="Europe/Paris"); errs, rate = [], []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith(BASE): return await r.continue_()
            if "api.anthropic.com" in u:
                q = json.loads(r.request.post_data); CALLS.append(q)
                if q.get("max_tokens") == 160: rep = texte("M")
                elif q.get("tools") and FILE: rep = FILE.pop(0)
                elif q.get("tools"): rep = texte("C'est noté.")
                else: rep = texte('{"items": [], "updates": []}')
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(rep))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto(BASE + "/index.html"); await pg.wait_for_timeout(2500); ev = pg.evaluate
        def ok(nom, v, vu=""):
            if not v: rate.append([nom, vu])

        # A. migration : plafond à 2 $, sans couper le mois en cours ; une seule fois
        r = await ev("[CFG.cvCap, cvMonth().base, cvCompte(), cvPlein(), cvEtatTxt()]")
        ok("plafond ramené à 2 $", r[0] == 2, r); ok("dépense déjà faite mémorisée", r[1] == 18 and r[2] == 0 and not r[3], r)
        ok("affichage : dépense réelle et reste", "18,00 $ dépensés" in r[4] and "reste 2,00 $ sur 2,00 $" in r[4], r[4])
        await ev("(() => { const m = cvMonth(); m.usd += 0.4; LS.set('copilote_conso', m); })()")
        await pg.reload(); await pg.wait_for_timeout(2500)
        ok("migration unique", await ev("cvMonth().base === 18 && Math.abs(cvCompte() - 0.4) < 1e-9"), await ev("cvMonth()"))
        ok("mois suivant : plus de base", await ev("cvCompte({ month: 'x', usd: 1.5 }) === 1.5"))
        await ev("async () => { MEM.tok = 'A'.repeat(43); MEM.key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); }")

        # B. tarif et palier
        r = await ev("""[cvUsd({ input_tokens: 1e4, output_tokens: 1e3, cache_read_input_tokens: 1e4, cache_creation_input_tokens: 1e4 }),
          cvUsd({ cache_creation_input_tokens: 1000, cache_creation: { ephemeral_1h_input_tokens: 1000 } }),
          cvUsd({ input_tokens: 100000 }), cvUsd({ input_tokens: 50000, cache_read_input_tokens: 40000, cache_creation_input_tokens: 20000, output_tokens: 1000 })]""")
        att = [(1e4*.10 + 1e3*.50 + 1e4*.01 + 1e4*.125) / 1e6, 1000*.20/1e6, 100000*.10/1e6, (50000*.5 + 40000*.05 + 20000*.625 + 1000*2.5) / 1e6]
        ok("tarif Haiku et palier au-delà de 100 000", all(abs(a - c) < 1e-12 for a, c in zip(r, att)), [r, att])

        # C. les parcours et les outils
        async def dit(t, *reponses, opt="{}"):
            await ev("() => { JV.busy = false; JV.view = []; }"); FILE[:] = list(reponses); n0 = len(CALLS)
            await ev("async t => { await cvSend(t, %s); }" % opt, t); await pg.wait_for_timeout(500)
            return [c for c in CALLS[n0:] if c.get("tools")]
        L = await dit("Note que je dois appeler Capucine", outil("noter", {"items": [{"title": "Appeler Capucine", "sp": "perso", "cat": "appel"}]}), opt="{ cercle: true, src: 'rond' }")
        ok("noter", await ev("S.items.concat(spaceState('perso').items).some(i => i.title === 'Appeler Capucine')"), L and L[0]["model"])
        iid = await ev("spaceState('perso').items.find(i => i.title === 'Appeler Capucine').id")
        await dit("reporte l'appel de Capucine à une date plus tard, merci", outil("modifier_tache", {"action": "deplacer", "id": iid, "nouvelle_date": "2027-01-15"}), texte("Reporté."))
        ok("reporter", await ev("i => spaceState('perso').items.find(x => x.id === i).due", iid) == "2027-01-15")
        await dit("au fait l'appel à Capucine est réglé depuis un moment déjà tu sais", outil("noter", {"items": [], "updates": [{"id": iid, "done": True}]}))
        ok("c'est fait", await ev("i => !!spaceState('perso').items.find(x => x.id === i).done", iid))
        L = await dit("qu'est-ce que j'ai demain à mon agenda ?", outil("agenda", {}), texte("Rien demain."))
        ok("agenda : l'outil répond puis Nestor conclut", len(L) == 2 and any(x.get("type") == "tool_result" for x in L[1]["messages"][-1]["content"]), len(L))
        L = await dit("comment j'ai dormi ces jours-ci ?", outil("sante_bilan", {"jours": 7}), texte("Voilà."))
        ok("santé : l'outil répond", len(L) == 2 and any(x.get("type") == "tool_result" for x in L[1]["messages"][-1]["content"]), len(L))
        await dit("je préfère le café sans sucre, garde ça en tête", outil("proposer_souvenir", {"texte": "Il prend son café sans sucre.", "domaine": "perso"}))
        ok("confirmation avant une action", await ev("JV.view.some(v => v.r === 'p' && v.k === 'retenir' && !v.st) && ![...MEM.items.values()].some(i => /sucre/.test(i.t))"))
        L = await dit("Réfléchis bien : je garde la voiture ou je la change ?")
        ok("à fond : effort élevé, sur Haiku", L and L[0]["output_config"]["effort"] == "high" and "haiku" in L[0]["model"], L and L[0].get("output_config"))
        ok("limite dite, pas inventée", L and "poser à Claude" in L[0]["system"][0]["text"])
        ok("cache 5 min", L and L[0]["system"][0]["cache_control"] == {"type": "ephemeral"})
        n0 = len(CALLS); await ev("async () => { JV.view = []; await jvBrief(); }"); await pg.wait_for_timeout(800)
        ok("brief rédigé", len(CALLS) > n0)
        await ev("async () => { await jvVeilleurNuit(true); await jvRedige('s', 'u', 'x', 200); await jvWeb('s', 'u', 2, 'x'); }")
        await ev("async () => { LS.set(JV_FRIC_LS, [1, 2, 3, 4].map(i => ({ at: Date.now(), k: 'annulation', t: 'x' + i }))); await jvPropositions(true); }")
        await ev("async () => { await jhAppel(CV_MODEL, 's', 'u', 120); await claudeText('s', 'u'); await aiParse('acheter du pain', 'voix'); }")
        await ev("try { startListen({}) } catch (e) {}"); await pg.wait_for_timeout(600); await ev("try { stopListen() } catch (e) {} try { hide() } catch (e) {}")
        modeles = sorted({c["model"] for c in CALLS})
        ok("aucune requête vers Sonnet", modeles == ["claude-haiku-5-5"], modeles)
        ok("aucune préchauffe", not [c for c in CALLS if c.get("max_tokens", 99) <= 1] and await ev("typeof jvChauffeDictee + typeof jvChauffeHaiku") == "undefinedundefined")
        ok("plus de cache 1 h", '"ttl"' not in json.dumps(CALLS))
        src = await ev("fetch('index.html').then(r => r.text())")
        ok("aucun modèle Sonnet dans la page", not re.search(r"claude-sonnet|Claude Sonnet", src))
        ok("modèle écrit une seule fois", len(re.findall(r'"claude-haiku-[\d-]+"', src)) == 1)

        # D. 80 % : une fois
        vus = "JV.view.filter(v => /%s/.test(v.t || '')).length"
        await ev("async () => { JV.busy = false; JV.view = []; const m = cvMonth(); delete m.dit80; delete m.dit100; m.usd = 19.65; m.haiku = 0; LS.set('copilote_conso', m); cvCount({ input_tokens: 10 }, 'x'); cvCount({ input_tokens: 10 }, 'x'); }")
        await pg.wait_for_timeout(400)
        ok("avertissement à 80 %, une fois", await ev(vus % "80 %") == 1 and not await ev("cvPlein()"), await ev("[cvCompte(), JV.view]"))

        # E. au plafond : dit une fois, seul le tri des dictées continue
        await ev("async () => { const m = cvMonth(); m.usd = 19.99; LS.set('copilote_conso', m); jvCountHaiku({ input_tokens: 1e5 + 1 }, 'tri'); }")
        await pg.wait_for_timeout(400)
        ok("hors plafond compté dans le total", await ev("cvDepense() > 20 && cvPlein()"), await ev("cvMonth()"))
        ok("plafond annoncé une fois", await ev(vus % "plafond du mois est atteint") == 1, await ev("JV.view"))
        n0 = len(CALLS)
        await dit("raconte-moi quelque chose")
        ok("conversation arrêtée, et dite", len(CALLS) == n0 and await ev(vus % "plafond du mois") == 1, await ev("JV.view"))
        await dit("Mon brief du jour.")
        ok("brief : version locale", len(CALLS) == n0 and await ev(vus % "brief sans rédaction") == 1, await ev("JV.view"))
        r = await ev("""async () => { const echec = f => f().then(() => 'passé', () => 'arrêté'); LS.set('copilote_veilleur', null);
          return [await jvVeilleurNuit(true), await jvRedige('s', 'u', 'x', 200), await jvWeb('s', 'u', 2, 'x'), (await jhAppel(CV_MODEL, 's', 'u', 20)).err, (await moPasse(true)).st, (await jvChercher(['meteo paris'], {})).erreur,
            await echec(() => claudeText('s', 'u')), await echec(() => aiParse('x', 'mail')), await echec(() => aiMail({ title: 'x' })), await cvSend('raconte-moi une histoire', { secours: true }), await lecTour(true)]; }""")
        ok("tout le reste s'arrête", r[:3] == [None, None, None] and r[3] == "plafond" and r[4] in ("plafond", "verrouillée") and r[6:10] == ["arrêté"] * 3 + [False] and len(CALLS) == n0, [r, len(CALLS) - n0])
        await ev("async () => { await aiParse('acheter du lait', 'voix'); }")
        ok("le tri des dictées continue", len(CALLS) == n0 + 1 and "haiku" in CALLS[-1]["model"], len(CALLS) - n0)
        await ev("(() => { $('cvCapIn').value = 30; $('cvCapIn').onchange(); })()")
        ok("plafond remonté : ça repart", not await ev("cvPlein()"))
        ok("aucune erreur", not errs, errs)
        print(json.dumps({"appels": len(CALLS), "rate": rate, "errors": errs}, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

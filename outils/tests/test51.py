import asyncio, json, re, time
from playwright.async_api import async_playwright
# Lot 76 : la parole (promesses relevées par le lecteur, tâche liée, tenue seule ou à la main, relance au bon moment),
# le bon moment (« dès que j'ai un moment », « en rentrant », rappels qui attendent la fin d'une réunion, nuit courte),
# la fiche flash (lignes envoyées à l'appli 42, ligne dans la fiche d'une tâche), la constellation des proches.
# Téléphone (appli 42) et Claude simulés. À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
NOW = int(time.time() * 1000)
M = lambda mn: NOW - mn * 60000
J = lambda n: time.strftime("%Y-%m-%d", time.localtime(time.time() + n * 86400))
DEM, HIER = J(1), J(-1)
ANNIV = time.strftime("%d/%m", time.localtime(time.time() + 3 * 86400))
CONVS = [
  {"id": "cM", "nom": "Marc Martin", "app": "WhatsApp", "g": False, "der": {"t": M(3), "moi": True, "x": "Je t'envoie le devis lundi sans faute"}},
  {"id": "cT", "nom": "Thomas", "app": "SMS", "g": False, "der": {"t": M(4), "moi": False, "x": "Je vous envoie le plan ce soir"}},
  {"id": "cJ", "nom": "Ju 🌸", "app": "WhatsApp", "g": False, "der": {"t": M(60 * 24 * 12), "moi": False, "x": "Bisous"}},
  {"id": "cL", "nom": "Lea", "app": "Snapchat", "g": False, "der": {"t": M(30), "moi": True, "x": "🎤 vocal envoyé (0:12)"}},
]
def fil(nom, jours, moi_un_sur=2):
  return {"m": [{"t": NOW - d * 86400000 - 3600000, "moi": (k % moi_un_sur == 0), "de": nom, "x": "message"} for k, d in enumerate(jours)]}
FILS = {
  "cJ": fil("Ju 🌸", list(range(40, 11, -2))),      # tous les 2 jours, jusqu'à il y a 12 jours
  "cL": fil("Lea", list(range(20, -1, -1))),         # chaque jour, jusqu'à aujourd'hui
  "cM": fil("Marc Martin", [2, 0]),
  "cT": fil("Thomas", [1, 0]),
}
INIT = """
window.__tn = []; window.__convs = %s; window.__fils = %s;
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  return async o => { __tn.push([k, o || null]);
    if (k === 'info' || k === 'webReady') return { native: 42 };
    if (k === 'conversations') return { items: JSON.parse(JSON.stringify(window.__convs)) };
    if (k === 'fil') return JSON.parse(JSON.stringify(window.__fils[o.id] || { m: [] }));
    if (k === 'accesEtat') return { actif: true, n: 3, journal: [] };
    if (k === 'accesDiag') return { on: false, lignes: [] };
    if (k === 'hubReglage') return { snapOn: true, snapNoms: 'Lea' };
    if (k === 'repOuvrir') return { ok: true };
    if (k === 'fichesFlash') return { ok: true, n: JSON.parse(o.json).l.length };
    if (k === 'getInbox') return { items: [] };
    return {}; };
}});
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false, team: 'Cédric, Tom', key: 'cle-de-test' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
if (!sessionStorage.getItem('pret')) { sessionStorage.setItem('pret', '1'); localStorage.setItem('zap_space', '"perso"'); }
""" % (json.dumps(CONVS), json.dumps(FILS))

async def main():
    appels, relu = [], {}
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "api.anthropic.com" in u:
                body = json.loads(r.request.post_data or "{}"); sysp = json.dumps(body.get("system", ""), ensure_ascii=False)
                rep = lambda t: r.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": t}], "usage": {"input_tokens": 50, "output_tokens": 20}}))
                if "lecteur de Nestor" in sysp:
                    txt = body["messages"][0]["content"]; blocs = re.split(r"\n(?=### id: )", txt)
                    ids = [l.split("id: ")[1].split(" ")[0] for l in txt.split("\n") if l.startswith("### id: ")]
                    appels.append(ids); relu["sys_promesses"] = "promesses" in sysp and "tenues" in sysp
                    out = []
                    for bl in blocs:
                        m = re.match(r"### id: (\S+)", bl)
                        if not m: continue
                        i = m.group(1); enc = re.findall(r"\[(p[A-Za-z0-9]+)\] (lui|eux)", bl)
                        o = {"id": i, "attend": False, "repondu": True, "confiance": 0.9, "raison": "rien à répondre", "espace": "perso", "faire": [], "info": "", "promesses": [], "tenues": []}
                        if i == "cM": relu["cM_lui"] = "[lui]" in bl; o["espace"] = "pro"; o["promesses"] = [{"sens": "lui", "qui": "Marc Martin", "quoi": "envoyer le devis à Marc Martin", "date": DEM, "heure": None, "sur": 0.95}]
                        if i == "cT" and not enc: o["promesses"] = [{"sens": "eux", "qui": "Thomas", "quoi": "le plan de l'Hôtel du Parc", "date": J(0), "heure": "18:00", "sur": 0.9}]
                        if i == "cT" and enc: relu["cT_en_cours"] = enc; o["tenues"] = [x[0] for x in enc if x[1] == "eux"]
                        out.append(o)
                    return await rep(json.dumps({"c": out}, ensure_ascii=False))
                if "relance très courte" in sysp: return await rep("Salut Thomas, tu as pu retrouver la perceuse ?")
                return await rep("Une seule chose aujourd'hui.")
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        # un proche connu (fiche), anniversaire dans 3 jours, surnommé « Ju 🌸 » dans WhatsApp
        await pg.evaluate("""(() => { MEM.items.set('pe1', { id: 'pe1', t: Date.now(), d: 'perso', pe: { nom: 'Julie Exemple', surnom: '', lien: 'une amie', cat: 'ami', alias: ['Ju 🌸'], anniv: '%s' } });
          LEC.depart = Date.now() - 86400e3; LEC.t = 0; })()""" % ANNIV)
        # 1. la parole : le lecteur lit aussi ce qu'il envoie quand ça promet quelque chose
        await pg.evaluate("lecTour(true)"); await pg.wait_for_timeout(900)
        r["lus"] = appels[:]
        r["consigne"] = [relu.get("sys_promesses"), relu.get("cM_lui")]
        r["paroles"] = await pg.evaluate("PROM.L.map(p => [p.sens, p.qui, p.quoi, p.date, p.heure, p.etat, p.sp, !!p.it])")
        r["tache_parole"] = await pg.evaluate("""(() => { const p = PROM.L.find(x => x.sens === 'lui'), t = promDe(p); return t ? [t.sp, t.it.title, t.it.due, t.it.note, t.it.prom === p.id, whenLabel(t.it)] : null; })()""")
        await pg.wait_for_timeout(300)
        r["toast_parole"] = await pg.evaluate("$('toast').textContent")
        # 3. la fiche flash : envoyée à l'appli 42 ; dans la fiche de la tâche
        await pg.evaluate("render()"); await pg.wait_for_timeout(3600)
        ff = await pg.evaluate("__tn.filter(x => x[0] === 'fichesFlash').map(x => JSON.parse(x[1].json).l)")
        r["fiche_flash"] = [[e["t"], sorted(e["n"]), e["x"]] for e in (ff[-1] if ff else [])]
        r["fiche_tache"] = await pg.evaluate("""(() => { const p = PROM.L.find(x => x.sens === 'eux'); const it = { id: 'x1', created: 1, done: false, title: 'Appeler Thomas pour le chantier', cat: 'appel', u: 2, due: today(), convNom: 'Thomas', conv: 'cT' };
          S.items.push(it); save(); render(); openEdit(it); const v = [$('eFF').hidden, $('eFF').textContent]; hide(); S.items.splice(S.items.indexOf(it), 1); save(); return v; })()""")
        # 2. sa parole tenue : la tâche cochée ferme la promesse, éclat doré, x sur y
        await pg.evaluate("""(() => { const p = PROM.L.find(x => x.sens === 'lui'), t = promDe(p); if (t.sp === SPACE) { markDone(t.it); } else { switchSpace(t.sp); markDone(promDe(p).it); } render(); })()""")
        await pg.wait_for_timeout(700)
        r["tenue"] = await pg.evaluate("""[PROM.L.find(x => x.sens === 'lui').etat, $('promFlash') && $('promFlash').classList.contains('on'), $('promFlash') && $('promFlash').textContent, promScore()]""")
        await pg.evaluate("switchSpace('perso')"); await pg.wait_for_timeout(300)
        # la promesse de Thomas : tenue toute seule quand le fil montre que c'est arrivé
        await pg.evaluate("""(() => { const c = __convs.find(x => x.id === 'cT'); c.der = { t: Date.now(), moi: false, x: "Voilà le plan, bonne soirée" }; LEC.t = 0; })()""")
        await pg.evaluate("lecTour(true)"); await pg.wait_for_timeout(900)
        r["tenue_seule"] = [relu.get("cT_en_cours"), await pg.evaluate("PROM.L.filter(x => x.sens === 'eux').map(x => [x.quoi, x.etat, x.par])")]
        # une promesse qu'on lui doit, en retard : la bande, la feuille, la relance préparée dans la conversation
        await pg.evaluate("""(() => { promAjoute({ id: 'cT', nom: 'Thomas', app: 'SMS', g: false, der: { x: 'Je te rends ta perceuse hier soir', t: Date.now() } }, { sens: 'eux', quoi: 'la perceuse', date: '%s', heure: null, sur: 1 }, 'perso'); render(); })()""" % J(-2))
        await pg.wait_for_timeout(300)
        r["bande"] = await pg.evaluate("[!$('promB').hidden, $('promB').textContent, $('promB').classList.contains('ar')]")
        await pg.evaluate("$('promB').click()"); await pg.wait_for_timeout(500)
        r["feuille"] = await pg.evaluate("""[$('promSh').classList.contains('show'), $('promSh').querySelector('.promSc b').textContent, $('promSh').querySelector('.promMot').textContent, [...$('promSh').querySelectorAll('.promL')].map(e => e.querySelector('b').textContent + (e.classList.contains('retard') ? ' (retard)' : ''))]""")
        await pg.evaluate("""(() => { const row = [...$('promSh').querySelectorAll('.promL[data-id]')].find(e => /perceuse/.test(e.textContent)); row.querySelector('[data-a=relancer]').click(); })()""")
        await pg.wait_for_timeout(900)
        r["relance"] = await pg.evaluate("__tn.filter(x => x[0] === 'repOuvrir').map(x => [x[1].id, x[1].texte]).slice(-1)")
        r["relance_au_bon_moment"] = await pg.evaluate("bmRappels().filter(x => /parole=/.test(x.url)).map(x => [x.title, x.body, x.canal, new Date(x.at) > new Date()])")
        # noter une promesse d'une phrase (Haiku simulé : renvoie le texte par défaut → rien de compris)
        await pg.evaluate("promFeuille(); $('promIn').value = 'Marc doit me rendre le mètre laser'; $('promGo').click()")
        await pg.wait_for_timeout(600)
        r["phrase_pas_comprise"] = await pg.evaluate("$('toast').textContent")
        await pg.evaluate("hide()")
        # 2. le bon moment : le premier créneau libre (agenda de demain), les rappels qui attendent la fin d'une réunion
        r["creneau"] = await pg.evaluate("""(() => { const d = jvAjoute(today(), 1), h = x => new Date(d + 'T' + x + ':00').getTime();
          BM.ev[d] = [{ s: h('08:00'), e: h('09:30'), t: 'Réunion Hôtel du Parc' }, { s: h('09:40'), e: h('10:30'), t: 'Point Client Martin' }, { s: h('14:00'), e: h('18:30'), t: 'Golf du Parc' }];
          const a = G.rt; G.rt = 'test'; let x; try { x = [bmHH(bmLibre(h('08:00'), 25)), bmHH(bmLibre(h('11:00'), 25)), bmHH(bmLibre(h('13:50'), 25))]; } finally { G.rt = a; } return x; })()""")
        r["sans_agenda"] = await pg.evaluate("""(() => { const d = jvAjoute(today(), 1); return bmHH(bmLibre(new Date(d + 'T09:00:00').getTime(), 25)); })()""")
        r["silence"] = await pg.evaluate("""(() => { const d = jvAjoute(today(), 1), h = x => new Date(d + 'T' + x + ':00').toISOString();
          const a = { id: 'bm1', created: 1, done: false, title: 'Appeler Thomas', cat: 'appel', u: 2, due: d, time: '09:00' }, b2 = { id: 'bm2', created: 1, done: false, title: 'Commander les câbles', cat: 'tache', u: 2, due: d, time: '09:15' }, g = { id: 'bm3', created: 1, done: false, title: 'Écrire à Julie Exemple', cat: 'tache', u: 2, due: d, time: '15:00' };
          S.items.push(a, b2, g); save();
          const out = bmTrie(lnTrie([{ at: h('09:00'), title: 'Appeler Thomas', url: './?task=bm1&sp=' + SPACE, tag: 'bm1' }, { at: h('09:15'), title: 'Commander les câbles', url: './?task=bm2&sp=' + SPACE, tag: 'bm2' }, { at: h('15:00'), title: 'Écrire à Julie Exemple', url: './?task=bm3&sp=' + SPACE, tag: 'bm3' }, { at: h('08:30'), title: 'Dans 30 min · Visite', canal: 'n_urgent', tag: 'v-30' }]).slice(0));
          [a, b2, g].forEach(x => S.items.splice(S.items.indexOf(x), 1)); save();
          return out.filter(x => !/^rit-|attente-/.test(x.tag || '')).map(x => [new Date(x.at).toTimeString().slice(0, 5), x.title, x.body || '', x.canal]).sort(); })()""")
        r["long_bloc"] = await pg.evaluate("""(() => { const d = jvAjoute(today(), 2), h = x => new Date(d + 'T' + x + ':00').getTime();
          BM.ev[d] = [{ s: h('07:00'), e: h('16:00'), t: 'Chantier Client Martin' }];
          const it = { id: 'lb1', created: 1, done: false, title: 'Appeler le fournisseur', cat: 'appel', u: 2, due: d, time: '11:00' }; S.items.push(it); save();
          const out = bmTrie(lnTrie([{ at: new Date(h('11:00')).toISOString(), title: 'Appeler le fournisseur', url: './?task=lb1&sp=' + SPACE, tag: 'lb1' }]));
          S.items.splice(S.items.indexOf(it), 1); save();
          const a = G.rt; G.rt = 'test'; let libre; try { libre = bmHH(bmLibre(h('08:00'), 25)); } finally { G.rt = a; }
          return [out.map(x => new Date(x.at).toTimeString().slice(0, 5) + ' ' + x.title), libre]; })()""")
        r["nuit_courte"] = await pg.evaluate("""(() => { const d = today(); if (new Date(d + 'T20:30:00') <= new Date()) return 'après 20 h 30 : sans objet';
          BM.forme = { d, dort: 300 }; const it = { id: 'nc1', created: 1, done: false, title: 'Ranger le garage', cat: 'tache', u: 2, due: d, time: '21:00' }; S.items.push(it); save();
          const out = bmTrie(lnTrie([{ at: new Date(d + 'T21:00:00').toISOString(), title: 'Ranger le garage', url: './?task=nc1&sp=' + SPACE, tag: 'nc1' }]));
          S.items.splice(S.items.indexOf(it), 1); save(); BM.forme = null; return out.map(x => [new Date(x.at).toTimeString().slice(0, 5), x.title, x.canal]); })()""")
        # « dès que j'ai un moment » dans la fiche, « en rentrant » sans maison connue, et dans « Reporter »
        r["fiche_moment"] = await pg.evaluate("""(() => { const it = { id: 'mo1', created: 1, done: false, title: 'Regarder la facture du garage', cat: 'tache', u: 2, due: today(), time: '16:00' }; S.items.unshift(it); save(); render(); openEdit(it);
          const v = [!!$('eMmt'), $('eMmt').hidden];
          $('eMmt').querySelector('[data-m=libre]').click();
          v.push(it.moment, it.time, $('eTime').value, $('eMmt').querySelector('.on') && $('eMmt').querySelector('.on').dataset.m, whenLabel(it).split(' · ')[0]);
          $('eMmt').querySelector('[data-m=libre]').click(); v.push(it.moment || null);
          $('eMmt').querySelector('[data-m=maison]').click(); v.push(it.moment || null, $('toast').textContent);
          hide(); return v; })()""")
        r["reporter"] = await pg.evaluate("""(() => { const it = S.items.find(i => i.id === 'mo1'); lnReporter({ it, sp: SPACE, st: S }); const ks = [...$('lnRep').querySelectorAll('button[data-k]')].map(b => b.dataset.k);
          $('lnRep').querySelector('[data-k=libre]').click(); return [ks, it.moment, it.time, bmRappels().some(x => x.tag === 'mo1-libre')]; })()""")
        r["voix"] = await pg.evaluate("aiNorm({ items: [{ title: 'Appeler le garage', cat: 'appel', sp: 'perso', moment: 'libre' }, { title: 'Payer la cantine', cat: 'tache', sp: 'perso', time: '10:00', moment: 'libre' }] }).items.map(i => [i.title, i.moment || null, i.due === today()])")
        # 4. la constellation : Julie (fiche) s'endort, Lea brille ; la bande discrète ; la carte ; « rallumée »
        await pg.evaluate("render()"); await pg.wait_for_timeout(400)
        await pg.evaluate("cielOuvre()"); await pg.wait_for_timeout(900)
        r["ciel"] = await pg.evaluate("""[$('cielSh').classList.contains('show'), $('cielSh').querySelector('.cielMot').textContent, [...$('cielSh').querySelectorAll('.cE')].map(g => g.dataset.k + ':' + g.getAttribute('class').replace('cE ', '')).sort(), cielEtoiles().map(s => [s.nom, s.etat, s.since, s.rythme, s.fiche]).sort()]""")
        await pg.evaluate("$('cielSh').querySelector('.cE[data-k=\"julie exemple\"]').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); await pg.wait_for_timeout(300)
        r["carte"] = await pg.evaluate("[$('cielCarte').hidden, $('cielCarte').textContent.replace(/\\s+/g, ' ').trim()]")
        await pg.evaluate("$('cielCarte').querySelector('[data-c=ecrire]').click()"); await pg.wait_for_timeout(200)
        r["ecrire"] = await pg.evaluate("__tn.filter(x => x[0] === 'repOuvrir').map(x => x[1].id).slice(-1)")
        await pg.evaluate("hide(); LIENS.vu['lea'] = 0.2; cielOuvre()"); await pg.wait_for_timeout(900)
        r["rallumee"] = await pg.evaluate("[$('cielSh').querySelector('.cielMot').textContent, $('cielSh').querySelector('.cE[data-k=\"lea\"]').classList.contains('rallume')]")
        await pg.evaluate("hide(); render()"); await pg.wait_for_timeout(300)
        r["bande_ciel"] = await pg.evaluate("[!$('cielB').hidden, $('cielB').textContent]")
        await pg.evaluate("$('cielB').click()"); await pg.wait_for_timeout(900)
        r["bande_ciel_ouvre"] = await pg.evaluate("[$('cielSh').classList.contains('show'), !$('cielCarte').hidden && $('cielCarte').querySelector('b').textContent, (render(), $('cielB').hidden)]")
        await pg.evaluate("hide(); openInternal('./?ciel=Julie Exemple')"); await pg.wait_for_timeout(1100)
        r["lien_notification"] = await pg.evaluate("[$('cielSh').classList.contains('show'), $('cielCarte').querySelector('b') && $('cielCarte').querySelector('b').textContent]")
        await pg.evaluate("hide()")
        # le lecteur ne ferme plus une tâche née du fil (« Passer chez Thomas ») parce qu'il n'y a « plus rien à répondre »
        r["faire_reste"] = await pg.evaluate("""(() => { const c = { id: 'cT', nom: 'Thomas', app: 'SMS', g: false, der: { x: 'ok', t: Date.now() } }; const it = lecCreeFaire(c, { titre: 'Passer chez Thomas', date: today(), heure: '23:59' }, 'perso');
          lecApplique(c, { attend: false, repondu: true, confiance: 0.9, espace: 'perso', faire: [] }); const v = spaceState('perso').items.find(i => i.id === it.id); return [!!v, v && v.done]; })()""")
        # le menu, les réglages, le rapport technique
        r["menu"] = await pg.evaluate("[...document.querySelectorAll('#menu .menu button')].map(b => b.id)")
        await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[$('promChk').checked, $('bmChk').checked, $('ffChk').checked, $('ffSt').textContent]")
        rap = await pg.evaluate("jvRapportTech(7)")
        r["rapport"] = rap[rap.find("LOT 76"):] if "LOT 76" in rap else "absent"
        r["contexte"] = await pg.evaluate("cvContexte().then(t => [/Sa parole/.test(t), /la perceuse/.test(t), /Julie Exemple \\(12 jours\\)/.test(t)])")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

import asyncio, json
from playwright.async_api import async_playwright
# Lot 73 : la phrase d'accueil (phrases du rapport du 03/12 écartées à tort, et les vraies erreurs toujours écartées),
# la fusion des doublons (outil et avertissement en notant), « j'attends qu'il me relance » (tâche mise de côté puis revenue),
# la voix du téléphone dès la première virgule.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
INIT = """
window.__tn = []; window.__V = [];
const tnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'info') return async () => ({ native: 39 });
  if (k === 'veilles') return async () => ({ liste: JSON.parse(JSON.stringify(window.__V)), pleinEcran: true, notifAccess: true });
  if (k === 'veilleAjoute') return async o => { const v = Object.assign({}, o.v, { etat: 'attente', cree: Date.now() }); window.__V.push(v); return v; };
  return async o => { __tn.push([k, o || null]); return {}; };
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"pro"');
"""
CAS = [
  # (phrase, faits, attendu)
  ("Rien d'urgent ce soir, monsieur, et huit choses vous attendent demain.", {"n": 0, "retard": 0, "urg": 0, "dem": 8, "total": 12}, True),
  ("Rien aujourd'hui, monsieur ; sept choses vous attendent demain.", {"n": 0, "retard": 0, "urg": 0, "dem": 7, "total": 12}, True),
  ("Rien à signaler ce soir, monsieur ; huit choses vous attendent demain.", {"n": 0, "retard": 0, "urg": 0, "dem": 8, "total": 12}, True),
  ("Une seule chose aujourd'hui, et aucune urgence ; le reste attendra demain.", {"n": 1, "retard": 0, "urg": 0, "dem": 3, "total": 9}, True),
  ("Trois affaires aujourd'hui, aucune en retard ni urgente, la première à 9h.", {"n": 3, "retard": 0, "urg": 0, "dem": 2, "total": 9, "premier": "09:00"}, True),
  ("Une seule affaire aujourd'hui, monsieur, et rien d'urgent ni de retard.", {"n": 1, "retard": 0, "urg": 0, "dem": 2, "total": 9}, True),
  ("Rien aujourd'hui, monsieur, et dix choses demain, dès 9h.", {"n": 0, "retard": 0, "urg": 0, "dem": 10, "total": 14, "demPremier": "09:00"}, True),
  # les vraies erreurs restent écartées
  ("Rien aujourd'hui, monsieur ; deux affaires vous attendent demain.", {"n": 0, "retard": 0, "urg": 0, "dem": 8, "total": 12}, False),
  ("Trois affaires aujourd'hui, dont une urgente.", {"n": 3, "retard": 0, "urg": 0, "dem": 2, "total": 9}, False),
  ("Deux choses aujourd'hui, aucune en retard ni urgente.", {"n": 2, "retard": 0, "urg": 1, "dem": 2, "total": 9}, False),
  ("Rien aujourd'hui, demain dès 9h.", {"n": 0, "retard": 0, "urg": 0, "dem": 3, "total": 9}, False),
  ("Hmm, attendez, deux choses aujourd'hui.", {"n": 2, "retard": 0, "urg": 0, "dem": 0, "total": 2}, False),
]
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2200)
        r = {}
        res = []
        for t, F, att in CAS:
            F2 = {"rdv": "", "premier": "", "demPremier": "", "seulHeures": False}; F2.update(F)
            v = await pg.evaluate("([t, F]) => pointValide(t.replace(/\\s*:\\s+/g, ' ; '), F)", [t, F2])
            res.append([v == att, t[:50], v])
        r["phrases"] = [x for x in res if not x[0]] or "toutes justes (%d)" % len(res)
        r["deux_points"] = await pg.evaluate("pointValide('Rien à signaler ce soir, monsieur : huit choses vous attendent demain.'.replace(/\\s*:\\s+/g, ' ; '), { n: 0, retard: 0, urg: 0, dem: 8, total: 12, rdv: '', premier: '', demPremier: '' })")
        # la fusion des doublons
        await pg.evaluate("""(() => { const d = jvAjoute(today(), 5); S.items.push({ id: 'p1', created: 1, done: false, title: 'Réunion Paris Hôtel du Parc', cat: 'rdv', u: 2, due: d, time: '10:00', place: 'Paris' }, { id: 'p2', created: 2, done: false, title: 'Paris réunion Hôtel du Parc', cat: 'tache', u: 3, due: d, time: null, note: 'prendre le badge' }, { id: 'p3', created: 3, done: false, title: 'Déplacement Paris réunion', cat: 'tache', u: 2, due: d, time: null }); save(); render(); })()""")
        r["fusion"] = await pg.evaluate("toolModifierTache({ action: 'fusionner', ids: ['p1', 'p2', 'p3'] })")
        r["apres_fusion"] = await pg.evaluate("S.items.filter(i => /paris/i.test(i.title)).map(i => [i.id, i.title, i.time, i.u, i.note])")
        await pg.evaluate("jvModifAnnule(JV.view[JV.view.length - 1])"); await pg.wait_for_timeout(200)
        r["annule"] = await pg.evaluate("S.items.filter(i => /paris/i.test(i.title)).map(i => i.id).sort()")
        # en notant un doublon : l'avertissement
        await pg.evaluate("""jvNoterApply({ items: [{ title: 'Réunion à Paris Hôtel du Parc', cat: 'rdv', sp: 'pro', due: jvAjoute(today(), 5), time: '10:00' }] }, 'réunion à Paris', 'texte', false)""")
        await pg.wait_for_timeout(1200)
        r["avertissement"] = await pg.evaluate("$('toast') ? $('toast').textContent : document.body.innerText.match(/existe déjà[^\\n]*/)?.[0]")
        # j'attends qu'il me relance
        await pg.evaluate("""S.items.push({ id: 'j1', created: 4, done: false, title: 'Répondre à Julien pour le Superba', cat: 'mail', u: 2, due: today(), time: '09:00' }); save(); render();""")
        await pg.evaluate("veilApply({ quoi: 'la relance de Julien', type: 'message', qui: ['Julien'], tache: 'j1' })"); await pg.wait_for_timeout(1200)
        r["mise_de_cote"] = await pg.evaluate("(() => { const o = S.items.find(i => i.id === 'j1'); return [o.due, o.time, Object.keys(JSON.parse(localStorage.getItem('copilote_veil_taches') || '{}')).length]; })()")
        await pg.evaluate("""(() => { const v = window.__V[0]; v.etat = 'arrive'; v.arrive = { t: Date.now(), app: 'WhatsApp', titre: 'Julien', texte: 'Tu as pu regarder ?', h: 'x' }; })()""")
        await pg.evaluate("veilSync(true)"); await pg.wait_for_timeout(800)
        r["revenue"] = await pg.evaluate("(() => { const o = S.items.find(i => i.id === 'j1'); return [o.due === today(), Object.keys(JSON.parse(localStorage.getItem('copilote_veil_taches') || '{}')).length]; })()")
        r["consignes"] = await pg.evaluate("[jvSysEcoute().includes('suivant ses dispos'), jvSysEcoute().includes('tache = l\\'id')]")
        # la voix du téléphone dès la première virgule (David : inchangé)
        r["virgule"] = await pg.evaluate("(() => { const d = jvDecoupe(true); return d.ajoute('Très bien, monsieur, je note le rendez-vous chez le dentiste, jeudi à 10h, et je vous'); })()")
        r["virgule_courte"] = await pg.evaluate("(() => { const d = jvDecoupe(true); return d.ajoute('Bien, monsieur, c'); })()")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

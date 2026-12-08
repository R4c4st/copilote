import asyncio, json
from playwright.async_api import async_playwright
# Lot 74 : « Faisons connaissance » ne tourne plus en boucle. La fiche retient le nom affiché dans ses messages (« Ju 🌸 »),
# une piste demandée deux fois sans suite sort de la liste, l'ignorée aussi, et les blocs périmés quittent l'historique.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('copilote_freq', JSON.stringify({ 'ju': { w: 'Ju 🌸', n: 12 }, 'seb boulot': { w: 'Seb Boulot', n: 8 }, 'tom': { w: 'Tom', n: 3 }, 'lea': { w: 'Lea', n: 2 } }));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2000)
        r = await pg.evaluate("""async () => {
          MEM.key = await crypto.subtle.generateKey({name:'AES-GCM',length:256}, false, ['encrypt','decrypt']); MEM.tok = 't';
          const o = {};
          jvFcDebut();
          const pistes = () => jvFcPistesL().map(x => x.w);
          o.depart = pistes();
          // Nestor demande « Ju 🌸 » ; il répond « c'est Julie, ma sœur » : la fiche s'appelle Julie Exemple, et retient « Ju 🌸 »
          jvApresReponse("Ju 🌸 vous écrit souvent, monsieur. Qui est-ce pour vous ?");
          o.piste = JV_FC.piste.slice();
          JV_FC.cible = JV_FC.piste; JV_FC.piste = [];   // ce que fait le début de son tour
          o.fiche = await jvProcheApply({ nom: 'Julie Exemple', lien: 'ma sœur', categorie: 'famille' });
          o.seconde = await jvProcheApply({ nom: 'Marc Martin', lien: 'son mari', categorie: 'famille' });   // même tour : pas d'alias pour lui
          const ju = jvProcheTrouve('Ju 🌸'), mm = jvProcheTrouve('Marc Martin');
          o.alias = [ju && ju.pe.nom, ju && ju.pe.alias, mm && (mm.pe.alias || null)];
          // Nestor donne lui-même le nom affiché (champ aussi)
          await jvProcheApply({ nom: 'Sébastien', lien: 'collègue', categorie: 'travail', aussi: 'Seb Boulot' });
          o.apres_fiches = pistes();
          // une piste demandée deux fois sans réponse claire sort de la liste
          jvApresReponse("Tom vous écrit souvent. Qui est-ce ?"); JV_FC.cible = JV_FC.piste; JV_FC.piste = [];
          o.tom_une_fois = pistes().includes('Tom');
          jvApresReponse("Et Tom, qui est-ce pour vous ?"); JV_FC.cible = JV_FC.piste; JV_FC.piste = [];
          o.tom_deux_fois = pistes().includes('Tom');
          // ignorée : la piste citée est ignorée, même si Nestor l'écrit autrement
          jvApresReponse("Lea vous écrit parfois. Qui est-ce ?"); JV_FC.cible = JV_FC.piste; JV_FC.piste = [];
          o.ignore = await jvProcheApply({ nom: 'Léa', action: 'ignorer' });
          o.ign_liste = (CFG.jvFcIgnore || []).slice(-2);
          o.fin = pistes();
          // l'historique : les blocs périmés partent
          o.blocs = cvSansBlocs("<themes>famille : 1 fiche</themes>\\n<deja_demande>\\n- Qui ?\\n</deja_demande>\\n<contacts_trouves>\\nJulie : 06\\n</contacts_trouves>\\nC'est ma sœur");
          o.consigne = [JV_FC_SYS.includes("mets dans aussi le nom exact de la piste"), JV_FC_SYS.includes("Un « non » ou « je ne sais pas » ne referme jamais"), !!JV_PROCHE_TOOLS[0].input_schema.properties.aussi];
          return o;
        }""")
        r["errors"] = errors[:3]
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

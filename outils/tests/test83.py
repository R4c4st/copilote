import asyncio, json
from playwright.async_api import async_playwright
# v152 : colis fusionnés (un colis = une fiche) et chauffage toujours par Netatmo. Données fictives. Serveur : python3 -m http.server 8765 depuis la racine.
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(); errors = []; pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(3000)
        ev = pg.evaluate; r = {}
        await ev("""window.T = { v: (lieu) => "Bonjour, Ton achat t'attend au point relais " + lieu + ", 1 RUE DES TESTS, 99999 EXEMPLEVILLE",
          sms: (ref, code) => "Votre colis " + ref + " est disponible au LOCKER 24/7 BRICO 99999 EXEMPLEVILLE. Retirez-le vite avec le code " + code + ". Détails sur l'app mrcolis.fr",
          mail: (ref, code) => "Bonne nouvelle, Votre colis n°" + ref + " est disponible ! CODE DE RETRAIT " + code + " LOCKER LOCKER 24/7 BRICO 99999 EXEMPLEVILLE 1 Rue des Tests",
          run: (L, t, who, at) => { const q = parseColis(t, who, "", at); return q && q.st ? colisMerge(L, q, "x", at) : null; } }""")
        r["lieu"] = await ev("[colisPlaceSame('LOCKER 24/7 BRICO 99999 EXEMPLEVILLE, 1 RUE DES TESTS', '24/7 BRICO 99999 EXEMPLEVILLE'), colisPlaceSame('Tabac 99999 EXEMPLEVILLE', 'LOCKER 24/7 BRICO 99999 EXEMPLEVILLE'), colisPlaceSame('', 'X Y')]")
        r["vinted_puis_mr"] = await ev("""(() => { const L = [], t0 = 1e12;
          T.run(L, T.v('LOCKER 24/7 BRICO 99999 EXEMPLEVILLE'), 'Vinted', t0); T.run(L, T.sms('11110001', '111222'), 'MRELAY', t0 + 120000); T.run(L, T.mail('11110001', '111222'), 'Mondial Relay', t0 + 125000);
          return [L.length, L[0].shop, L[0].code, L[0].ref]; })()""")
        r["mr_puis_vinted"] = await ev("""(() => { const L = [], t0 = 1e12;
          T.run(L, T.sms('11110002', '333444'), 'MRELAY', t0); T.run(L, T.v('LOCKER 24/7 BRICO 99999 EXEMPLEVILLE'), 'Vinted', t0 + 180000);
          return [L.length, L[0].shop, L[0].code]; })()""")
        r["six_colis"] = await ev("""(() => { const L = [], t0 = 1e12, C = [];
          for (let i = 0; i < 6; i++) { T.run(L, T.v('LOCKER 24/7 BRICO 99999 EXEMPLEVILLE'), 'Vinted', t0 + i * 3600e3); }
          for (let i = 0; i < 6; i++) { const ref = '2222000' + i, code = '55500' + i; T.run(L, T.sms(ref, code), 'MRELAY', t0 + 7 * 3600e3 + i * 60e3); T.run(L, T.mail(ref, code), 'Mondial Relay', t0 + 7 * 3600e3 + i * 60e3 + 5e3); }
          return [L.length, L.filter(c => c.code).length, L.map(c => c.shop || '-').join(',')]; })()""")
        r["autre_lieu"] = await ev("""(() => { const L = [], t0 = 1e12;
          T.run(L, T.v('TABAC DU CENTRE'), 'Vinted', t0); T.run(L, T.sms('11110003', '777888'), 'MRELAY', t0 + 60000);
          return [L.length]; })()""")
        r["nettoyage"] = await ev("""(() => { const t0 = Date.now() - 600000, L = [
          { id: 'a', st: 'dispo', shop: 'Vinted', carrier: '', code: '', ref: '', place: 'LOCKER 24/7 BRICO 99999 EXEMPLEVILLE, 1 RUE DES TESTS', firstAt: t0, lastAt: t0, n: 1 },
          { id: 'b', st: 'dispo', shop: '', carrier: 'Mondial Relay', code: '999000', ref: '33330001', place: '24/7 BRICO 99999 EXEMPLEVILLE', firstAt: t0 + 120000, lastAt: t0 + 120000, n: 1 },
          { id: 'c', st: 'dispo', shop: '', carrier: 'Mondial Relay', code: '999000', ref: '33330001', place: 'BRICO 99999 EXEMPLEVILLE', firstAt: t0 + 130000, lastAt: t0 + 130000, n: 1 },
          { id: 'd', st: 'dispo', shop: 'Vinted', carrier: '', code: '', ref: '', place: 'TABAC 99999 AUTREVILLE', firstAt: Date.now() - 80 * 3600e3, lastAt: Date.now() - 80 * 3600e3, n: 1 }];
          const o = colisTidy(L); return [o.filter(c => c.st === 'dispo').length, o.find(c => c.code === '999000').shop, o.find(c => c.id === 'd').st]; })()""")
        await ev("JV_NET.cle = 'cle-fictive'")
        r["chauffage"] = await ev("""[["mets le chauffage à 20", "règle la température de la maison à 20 degrés", "mets 20 degrés dans la maison", "monte le chauffage", "baisse le chauffage", "allume la lampe du salon", "mets la télé"].map(t => { JV_TXT = { t, at: Date.now() }; return v16Chaud(t); }),
          (() => { JV_TXT = { t: "mets le chauffage à 20", at: Date.now() }; return jvOutilsRoute().some(x => x.name === "maison_agir"); })(),
          (() => { JV_TXT = { t: "allume la lampe du salon", at: Date.now() }; return jvOutilsRoute().some(x => x.name === "maison_agir"); })()]""")
        r["maison_agir_chauffage"] = await ev("(async () => { JV_TXT = { t: 'mets le chauffage à 20', at: Date.now() }; return JSON.stringify(await JV_LOCAL.maison_agir({})); })()")
        r["duree_defaut"] = await ev("""(async () => { const v = []; const o = [window.nFn, window.jvNetMaison, window.jvNetPiece];
          window.nFn = async a => { v.push(a); return { ok: true }; };
          window.jvNetMaison = async () => ({ pieces: [{ id: 'p1', nom: 'salon' }], plannings: [] });
          window.jvNetPiece = (m, p) => m.pieces;
          const x = await toolChauffageRegler({ piece: 'maison', temperature: 20 }); return [v[0] && v[0].minutes, x]; })()""")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

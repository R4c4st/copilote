import asyncio, json, time, datetime, sys
from playwright.async_api import async_playwright
# Lot 77 : le Fil. Horloge figée à 11 h 40 (heure de Paris) : glissement du souple dépassé, geste « imprévu » (curseur tiré),
# outil « imprevu » de Nestor, perles à caser, carte d'un point, piliers (losange, « pilier tenu », parole envers soi-même),
# « heure fixe », phrase lue sur le fil, « ensuite », colis et mémos au tiroir, le fil de demain le soir, retour à l'ancien accueil.
# Téléphone simulé. À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1
T = time.strftime("%Y-%m-%d")
INIT = """
window.__tn = [];
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'TempoNative' ? new Proxy({}, { get: (a, m) => m === 'then' ? undefined : (m === 'addListener' ? () => Promise.resolve({ remove(){} }) : async o => { __tn.push([m, o || null]); return m === 'info' ? { native: 42 } : {}; }) }) : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false, ciel: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
localStorage.setItem('zap_space', '"perso"');
localStorage.setItem('tempo_hint_ring', '1');
const T = '%(T)s', H = new Date(new Date(T + 'T12:00').getTime() - 864e5), Y = H.getFullYear() + '-' + String(H.getMonth() + 1).padStart(2, '0') + '-' + String(H.getDate()).padStart(2, '0');
const it = (id, title, due, time, x) => Object.assign({ id, created: 1, done: false, title, cat: 'tache', u: 2, due, time }, x || {});
localStorage.setItem('zap_state_perso', JSON.stringify({ items: [
  it('a', 'Appeler le garage', T, '09:00'), it('b', 'Passer à la banque', T, '15:00'), it('c', 'Dîner chez Julie Exemple', T, '19:30', { cat: 'rdv' }), it('s', 'Séance de sport', T, '18:00', { pilier: true, rec: 'semaine' }),
  it('u', 'Rendre le dossier Client Martin', T, '10:30', { u: 3 }), it('x', 'Visite Hôtel du Parc', T, '09:30', { fixe: true }),
  it('f', 'Préparer le sac de golf', T, null, { done: true, doneAt: new Date(T + 'T08:10:00').getTime() }), it('e', 'Payer la cantine', T, null), it('g', 'Regarder la facture', T, null),
  it('r', 'Rappeler Thomas', Y, null), it('m', 'Note : code portail 1234', null, null, { cat: 'memo', memo: true }) ], doneDays: [] }));
""" % {"T": T}

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 412, "height": 892}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.clock.install(time=datetime.datetime.fromisoformat(T + "T11:40:00+01:00"))
        async def route(r):
            if r.request.url.startswith("http://127.0.0.1"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(2500)
        r = {}
        await pg.evaluate("""(() => { const d = today(), h = x => new Date(d + 'T' + x + ':00').getTime(); BM.ev[d] = [{ s: h('12:00'), e: h('13:30'), t: 'Déjeuner Client Martin' }]; render(); })()""")
        await pg.wait_for_timeout(900)
        # 1. le glissement : le souple dépassé glisse, l'heure fixe et l'urgent restent
        r["glisse"] = await pg.evaluate("S.items.filter(i => ['a','x','u'].includes(i.id)).map(i => [i.id, i.time, i.glisse ? i.glisse.de : null]).sort()")
        r["fil"] = await pg.evaluate("""[!$('fil').hidden, document.body.classList.contains('filOn'), getComputedStyle($('glance')).display,
          [...$('fil').querySelectorAll('.fP')].map(g => g.dataset.id + ':' + g.getAttribute('class').replace('fP', '').trim()).sort(),
          $('fil').querySelector('.fProch') && $('fil').querySelector('.fProch').textContent, $('fil').querySelector('.fNow .now').textContent, $('fil').querySelectorAll('.fPerle').length, $('fil').querySelector('.fPerleT').textContent, $('fil').querySelectorAll('.fBusy').length, $('fil').querySelectorAll('.fTrace').length]""")
        r["phrase"] = await pg.evaluate("$('point').textContent")
        r["ensuite"] = await pg.evaluate("[...$('apercu').querySelectorAll('.grp')].map(s => s.querySelector('h3').textContent + ' : ' + [...s.querySelectorAll('.it .t, .it .tt, .it b')].map(e => e.textContent).join(' / ')).join(' | ') || $('apercu').innerText.replace(/\\n+/g, ' | ').slice(0, 200)")
        r["tiroir"] = await pg.evaluate("$('tirRes').textContent")
        # 2. une carte sur un point, « remettre à 9 h » (et l'heure devient fixe)
        await pg.evaluate("$('fil').querySelector('.fP[data-id=a] .hit').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); await pg.wait_for_timeout(200)
        r["carte"] = await pg.evaluate("[$('filPop').hidden, $('filPop').innerText.replace(/\\n+/g, ' | ')]")
        await pg.evaluate("$('filPop').querySelector('[data-f=remettre]').click()"); await pg.wait_for_timeout(300)
        r["remis"] = await pg.evaluate("(() => { const i = S.items.find(x => x.id === 'a'); return [i.time, !!i.glisse, !!i.fixe]; })()")
        # 3. le geste « imprévu » : le curseur tiré jusqu'à 14 h
        r["imprevu"] = await pg.evaluate("""(async () => {
          const svg = $('fil').querySelector('svg'), hit = $('fil').querySelector('.fNowHit'), D = filDonnees(today());
          const vers = t => { const x = filX(D, t), m = svg.getScreenCTM(), p = svg.createSVGPoint(); p.x = x; p.y = 42; const q = p.matrixTransform(m); return [q.x, q.y]; };
          const [x0, y0] = vers(Date.now()), [x1] = vers(new Date(today() + 'T14:00:00').getTime());
          const ev = (k, x) => hit.dispatchEvent(new PointerEvent(k, { bubbles: true, pointerId: 1, clientX: x, clientY: y0 }));
          ev('pointerdown', x0); ev('pointermove', (x0 + x1) / 2); ev('pointermove', x1);
          const fant = $('filFant').getAttribute('hidden') === null && $('filFant').querySelector('text').textContent;
          ev('pointerup', x1); await new Promise(z => setTimeout(z, 400));
          return [fant, FIL.imp.map(b => [new Date(b.s).toTimeString().slice(0, 5), new Date(b.e).toTimeString().slice(0, 5), b.t]), S.items.filter(i => ['b','u','x'].includes(i.id)).map(i => [i.id, i.time]).sort(), $('toast').textContent, $('fil').querySelectorAll('.fImp').length];
        })()""")
        await pg.evaluate("filAnnule()"); await pg.wait_for_timeout(200)
        r["annule"] = await pg.evaluate("[FIL.imp.length, S.items.find(i => i.id === 'b').time]")
        # l'outil de Nestor
        r["outil"] = await pg.evaluate("JV_LOCAL.imprevu({ jusqu_a: '16:00', quoi: 'SAV Client Martin' })")
        r["outil_liste"] = await pg.evaluate("jvOutils().some(t => t.name === 'imprevu')")
        await pg.evaluate("filAnnule()"); await pg.wait_for_timeout(200)
        # 4. les perles à caser
        await pg.evaluate("$('fil').querySelector('[data-perles]').dispatchEvent(new MouseEvent('click', { bubbles: true }))"); await pg.wait_for_timeout(500)
        r["perles"] = await pg.evaluate("[$('filSh').classList.contains('show'), [...$('filSh').querySelectorAll('.promL b')].map(e => e.textContent)]")
        await pg.evaluate("$('filTout').click()"); await pg.wait_for_timeout(900)
        r["posees"] = await pg.evaluate("S.items.filter(i => ['e','g','r'].includes(i.id)).map(i => [i.id, i.moment || null, i.due === today(), BM.prevu[i.id] ? new Date(BM.prevu[i.id]).toTimeString().slice(0, 5) : null]).sort()")
        r["fil_apres"] = await pg.evaluate("[$('fil').querySelectorAll('.fP.lib').length, $('fil').querySelectorAll('.fPerle').length]")
        # 5. la fiche : heure fixe et pilier
        r["fiche"] = await pg.evaluate("""(() => { const it = S.items.find(i => i.id === 'b'); openEdit(it); const m = $('eMmt'); const v = [[...m.querySelectorAll('button')].map(b => b.textContent)];
          m.querySelector('[data-n=pilier]').click(); v.push(!!it.pilier, m.querySelector('[data-n=pilier]').classList.contains('on'));
          m.querySelector('[data-n=fixe]').click(); v.push(!!it.fixe, whenLabel(it)); hide(); return v; })()""")
        r["fiche_rdv"] = await pg.evaluate("(() => { const it = S.items.find(i => i.id === 'c'); openEdit(it); const v = [...$('eMmt').querySelectorAll('button')].filter(b => !b.hidden).map(b => b.textContent); hide(); return v; })()")
        # 6. pilier tenu : l'éclat, la semaine, l'occurrence suivante revient à son heure
        await pg.evaluate("(() => { const it = S.items.find(i => i.id === 's'); it.glisse = { de: '18:00', n: 1, t: Date.now(), avant: '18:00' }; it.time = '18:40'; markDone(it); render(); })()"); await pg.wait_for_timeout(700)
        r["pilier"] = await pg.evaluate("""[$('promFlash') && $('promFlash').classList.contains('on'), $('promFlash') && $('promFlash').textContent, filPiliers(),
          (() => { const i = S.items.find(x => x.id === 's'), nx = S.items.find(x => x.id === i.nextId); return nx ? [nx.time, !!nx.glisse, !!nx.pilier, nx.due] : null; })()]""")
        await pg.evaluate("promFeuille()"); await pg.wait_for_timeout(400)
        r["parole_soi"] = await pg.evaluate("$('promSh').querySelector('.filPilS') && $('promSh').querySelector('.filPilS').textContent"); await pg.evaluate("hide()")
        # 7. la voix : pilier et heure fixe passent
        r["voix"] = await pg.evaluate("aiNorm({ items: [{ title: 'Méditer', cat: 'tache', sp: 'perso', pilier: true }, { title: 'Kiné', cat: 'rdv', sp: 'perso', time: '17:00', fixe: true }] }).items.map(i => [i.title, !!i.pilier, !!i.fixe])")
        # 8. le rapport, puis le retour à l'ancien accueil
        rap = await pg.evaluate("jvRapportTech(7)"); r["rapport"] = rap[rap.find("LOT 77"):] if "LOT 77" in rap else "absent"
        await pg.evaluate("lecRegPeint()"); await pg.wait_for_timeout(300)
        r["reglage"] = await pg.evaluate("[$('filChk').checked, $('filElChk').checked]")
        await pg.evaluate("$('filChk').checked = false; $('filChk').onchange()"); await pg.wait_for_timeout(500)
        r["ancien"] = await pg.evaluate("[$('fil').hidden, document.body.classList.contains('filOn'), getComputedStyle($('glance')).display, $('glance').children.length > 0, [...$('apercu').querySelectorAll('h3')].map(h => h.textContent)]")
        await pg.evaluate("$('filChk').checked = true; $('filChk').onchange()"); await pg.wait_for_timeout(300)
        # 9. le soir : le fil de demain
        await pg.clock.set_fixed_time(datetime.datetime.fromisoformat(T + "T21:30:00+01:00")); await pg.wait_for_timeout(100)
        await pg.evaluate("(() => { S.items.filter(i => i.due === today() && i.time && i.time > '21:00').forEach(i => i.time = '20:00'); const d = jvAjoute(today(), 1); S.items.push({ id: 'dm', created: 2, done: false, title: 'Visite Client Martin', cat: 'rdv', u: 2, due: d, time: '09:00' }); save(); render(); })()")
        await pg.wait_for_timeout(500)
        r["demain"] = await pg.evaluate("[filJour() === jvAjoute(today(), 1), $('point').textContent, !!$('fil').querySelector('.fNow'), $('fil').querySelector('.fH.now') && $('fil').querySelector('.fH.now').textContent]")
        r["errors"] = errors
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

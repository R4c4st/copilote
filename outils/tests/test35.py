import asyncio, json, datetime
from playwright.async_api import async_playwright
# Lots 60 à 62 : notifications calmes (niveaux, jour chargé, en attente, Fait / Reporter / De côté),
# déléguer et surveiller (pour qui, suivi, mails), réglages repliables et mémoire par thèmes
INIT = """
window.__ln = { sched: [], chans: [], types: null, L: {} };
const lnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return (ev, cb) => { (__ln.L[ev] = __ln.L[ev] || []).push(cb); return Promise.resolve({ remove(){} }); };
  if (k === 'checkPermissions' || k === 'requestPermissions') return async () => ({ display: 'granted' });
  if (k === 'createChannel') return async c => { __ln.chans.push(c); };
  if (k === 'registerActionTypes') return async t => { __ln.types = t; };
  if (k === 'getPending') return async () => ({ notifications: [] });
  if (k === 'schedule') return async o => { __ln.sched = o.notifications; };
  return async () => ({});
}});
const tnm = new Proxy({}, { get: (t, k) => k === 'then' ? undefined : k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : k === 'info' ? (async () => ({ native: 36 })) : (async () => ({})) });
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'LocalNotifications' ? lnm : k === 'TempoNative' ? tnm : gen() }) };
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, team: 'Cédric, Matéo' }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: false }));
"""
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            if r.request.url.startswith("file://"): return await r.continue_()
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("file:///home/claude/copilote/index.html"); await pg.wait_for_timeout(1800)
        r = {}
        await pg.evaluate("""(() => { switchSpace('pro'); const d1 = ymd(addDays(1)), d2 = ymd(addDays(2)), n = Date.now(); LS.set('tempo_push', true);
          const it = (id, title, o) => Object.assign({ id, title, cat: 'tache', due: d1, time: '10:00', u: 2, done: false, created: n }, o);
          S.items = [ it('za', 'Tâche normale'), it('zb', 'Tâche urgente', { u: 3, time: '11:00' }), it('zc', 'Tâche plus tard', { u: 1, time: '12:00' }),
            it('zd', 'Rendez-vous client', { cat: 'rdv', time: '14:00' }), it('ze', 'SAV Fromagerie', { cat: 'rdv', time: '09:00', pour: 'Cédric' }),
            it('zf', 'À attribuer', { pour: '?', time: '15:00' }) ];
          for (let k = 0; k < 8; k++) S.items.push(it('zg' + k, 'Chargée ' + k, { due: d2, time: String(8 + k).padStart(2, '0') + ':30' }));
          save(); })()""")
        await pg.evaluate("syncReminders()"); await pg.wait_for_timeout(1500)
        r["canaux"] = await pg.evaluate("__ln.chans.map(c => c.id + ':' + c.importance).join(' ')")
        r["types"] = await pg.evaluate("JSON.stringify((__ln.types || {types: []}).types.map(t => [t.id, t.actions.map(a => a.id + (a.foreground ? '*' : ''))]))")
        r["programmes"] = await pg.evaluate("""(() => { const S2 = __ln.sched, f = id => S2.filter(n => n.extra && n.extra.it === id).map(n => n.channelId + (n.actionTypeId ? '/' + n.actionTypeId : '') + ' ' + n.title).join(' | ');
          return { normale: f('za'), urgente: f('zb'), plusTard: f('zc'), rdv: f('zd'), confie: f('ze'), aAttribuer: f('zf'), chargee: f('zg3') }; })()""")
        r["suivi_heure"] = await pg.evaluate("(() => { const n = __ln.sched.find(n => n.actionTypeId === 'suivi'); return n ? new Date(n.schedule.at).toTimeString().slice(0, 5) : null; })()")
        now_h = datetime.datetime.now().hour
        # en attente : deux tâches d'aujourd'hui passées avant 12 h 00 → récapitulatif 12 h 30 (si on est avant)
        await pg.evaluate("""(() => { const t = today(), n = Date.now(); S.items.push({ id: 'zh1', title: 'Rappeler Paul', cat: 'appel', due: t, time: '08:00', u: 2, done: false, created: n }, { id: 'zh2', title: 'Envoyer le devis', cat: 'mail', due: t, time: '09:00', u: 2, done: false, created: n }); save(); syncReminders(); })()""")
        await pg.wait_for_timeout(1500)
        r["en_attente"] = await pg.evaluate("(() => { const n = __ln.sched.find(n => /choses en attente/.test(n.title)); return n ? [n.title, n.channelId, (n.inboxList || []).length] : null; })()") if now_h < 17 else "après 17 h : non vérifiable"
        # les boutons
        emit = "(a) => (__ln.L.localNotificationActionPerformed || []).forEach(f => f(a))"
        await pg.evaluate(f"({emit})({{ actionId: 'fait', notification: {{ extra: {{ it: 'za', sp: 'pro', url: './?task=za&sp=pro' }} }} }})"); await pg.wait_for_timeout(300)
        await pg.evaluate(f"({emit})({{ actionId: 'cote', notification: {{ extra: {{ it: 'zc', sp: 'pro' }} }} }})"); await pg.wait_for_timeout(300)
        r["fait_cote"] = await pg.evaluate("(() => { const g = id => S.items.find(i => i.id === id); return [g('za').done, g('zc').due, g('zc').time, g('zc').u, location.search]; })()")
        await pg.evaluate(f"({emit})({{ actionId: 'reporter', notification: {{ extra: {{ it: 'zb', sp: 'pro' }} }} }})"); await pg.wait_for_timeout(500)
        r["reporter_feuille"] = await pg.evaluate("[$('lnRep') && $('lnRep').classList.contains('show'), [...document.querySelectorAll('#lnRep button')].map(b => b.textContent)]")
        await pg.evaluate("[...document.querySelectorAll('#lnRep button')].find(b => b.dataset.k === 'j2').click()"); await pg.wait_for_timeout(300)
        r["reporte"] = await pg.evaluate("(() => { const i = S.items.find(i => i.id === 'zb'); return [i.due === ymd(addDays(2)), i.time]; })()")
        await pg.evaluate(f"({emit})({{ actionId: 'reporter', notification: {{ extra: {{ it: 'ze', sp: 'pro' }} }} }})"); await pg.wait_for_timeout(400)
        await pg.evaluate("[...document.querySelectorAll('#lnRep button')].find(b => b.dataset.k === 'demain').click()"); await pg.wait_for_timeout(300)
        r["suivi_reporte"] = await pg.evaluate("(() => { const i = S.items.find(i => i.id === 'ze'); return [i.due, !!i.suiviA, i.time]; })()")
        r["tap_normal_ouvre"] = await pg.evaluate(f"(() => {{ ({emit})({{ actionId: 'tap', notification: {{ extra: {{ url: './?task=zd&sp=pro' }} }} }}); return true; }})()")
        # déléguer : la feuille d'édition
        await pg.evaluate("hide(); openEdit(S.items.find(i => i.id === 'zd'))"); await pg.wait_for_timeout(400)
        r["pour_chips"] = await pg.evaluate("[$('ePour').style.display !== 'none', [...$('ePour').children].map(b => b.textContent + (b.classList.contains('on') ? '*' : ''))]")
        await pg.evaluate("[...$('ePour').children].find(b => b.textContent === 'Matéo').click()"); await pg.wait_for_timeout(100)
        r["pour_aide"] = await pg.evaluate("$('lPourH').textContent")
        await pg.evaluate("$('eSave').click()"); await pg.wait_for_timeout(500)
        r["pour_enregistre"] = await pg.evaluate("[S.items.find(i => i.id === 'zd').pour, (document.querySelector(\".it[data-id='zd'] .pourb\") || {}).textContent || itHTML(S.items.find(i => i.id === 'zd')).match(/pourb\">([^<]*)/)[1]]")
        await pg.evaluate("openEdit(S.items.find(i => i.id === 'zd'))"); await pg.wait_for_timeout(300)
        await pg.evaluate("[...$('ePour').children].find(b => b.textContent === 'moi').click(); $('eSave').click()"); await pg.wait_for_timeout(400)
        r["pour_retire"] = await pg.evaluate("S.items.find(i => i.id === 'zd').pour === undefined")
        # les mails : « pour » gardé, la question posée
        r["mail_norm"] = await pg.evaluate("aiNorm({ items: [{ title: 'SAV Fromagerie Hutin', cat: 'rdv', pour: '?', due: today(), time: '14:00' }] }, 'mail').items[0].pour")
        r["mail_consigne"] = await pg.evaluate("/ajoute \"pour\"/.test(String(aiParse))")
        await pg.evaluate("captureFin('mail', 'mail', 'mail', null, [{ title: 'SAV Fromagerie Hutin', cat: 'rdv', ch: '', u: 2, due: today(), time: '14:00', note: '', pour: '?' }], { done: [], undo: [], n: 0 }, true, true)"); await pg.wait_for_timeout(400)
        r["mail_question"] = await pg.evaluate("($('toast') || {}).textContent || ''")
        # réglages repliables
        await pg.evaluate("hide(); show('reg'); regPage('moi')"); await pg.wait_for_timeout(300)
        r["reglages"] = await pg.evaluate("[document.querySelectorAll('#reg details.regSec').length, document.querySelectorAll('#regP-moi details.regSec[open]').length, !!$('ecouteChk').closest('details.regSec'), $('ecouteChk').offsetParent === null]")
        await pg.evaluate("$('ecouteChk').closest('details').open = true"); await pg.wait_for_timeout(100)
        r["reglage_ouvert_visible"] = await pg.evaluate("$('ecouteChk').offsetParent !== null")
        await pg.evaluate("""(() => { const q = new Date().toISOString(); for (let k = 0; k < 8; k++) MEM.items.set('m' + k, { id: 'm' + k, t: 'souvenir ' + k, q, d: k < 3 ? 'pro' : 'perso', p: k === 0 ? 1 : 0, s: 'chat' }); regPage('memoire'); paintMem(); })()""")
        await pg.wait_for_timeout(300)
        r["memoire"] = await pg.evaluate("[...document.querySelectorAll('#cvMemList details.memGrp > summary')].map(s => s.textContent)")
        r["errors"] = errors[:5]
        print(json.dumps(r, ensure_ascii=False, indent=1)); await b.close()
asyncio.run(main())

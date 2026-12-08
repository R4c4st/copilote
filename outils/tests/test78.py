import asyncio, json
from playwright.async_api import async_playwright
# Lot brief-diag (v147) : brief du matin lancé aussi depuis la vue « jour » (une fois par jour, dans la fenêtre 5-11 h seulement),
# diagnostic « Pourquoi pas de brief ? », nativeSchedule qui journalise ses erreurs, briefs sur un canal normal, erreur 400 Google détaillée,
# phrase du jour écartée seulement si elle est incomplète. Tout est simulé (Capacitor, Google, Claude), jeton et clé factices.
GC = "https://www.googleapis.com/calendar/v3"
INIT = """
window.__ln = { sched: [], pend: [], fail: false, perm: 'granted' };
const lnm = new Proxy({}, { get: (t, k) => {
  if (k === 'then') return undefined;
  if (k === 'addListener') return () => Promise.resolve({ remove(){} });
  if (k === 'checkPermissions') return async () => ({ display: __ln.perm });
  if (k === 'requestPermissions') return async () => ({ display: __ln.perm });
  if (k === 'getPending') return async () => ({ notifications: __ln.pend });
  if (k === 'checkExactNotificationSetting') return async () => ({ exact_alarm: 'granted' });
  if (k === 'schedule') return async o => { if (__ln.fail) throw new Error('boum programmation'); __ln.sched = o.notifications; __ln.pend = o.notifications.map(n => ({ id: n.id })); };
  return async () => ({});
}});
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
window.Capacitor = { isNativePlatform: () => true, getPlatform: () => 'android', Plugins: new Proxy({}, { get: (t, k) => k === 'LocalNotifications' ? lnm : gen() }) };
if (!localStorage.getItem('zap_cfg')) {
localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-test', cvFlux: false, vSay: '0', jvParle: false, ciel: false }));
localStorage.setItem('tempo_ritcfg', JSON.stringify({ on: true, matin: '08:00', soir: '18:30' }));
localStorage.setItem('tempo_g', JSON.stringify({ rt: 'rt-factice', at: 'at-factice', exp: Date.now() + 1e9, scope: 'calendar' }));
}
"""
G400 = [False]; GREQ = []; HAIKU = [None]
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        ctx = await b.new_context(viewport={"width": 384, "height": 800}, timezone_id="Europe/Paris")
        pg = await ctx.new_page(); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            q = r.request; u = q.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if u.startswith(GC):
                if q.method in ("POST", "PATCH"):
                    GREQ.append({"m": q.method, "b": json.loads(q.post_data)})
                    if G400[0]: return await r.fulfill(status=400, content_type="application/json", body=json.dumps({"error": {"code": 400, "message": "Invalid value for: start", "errors": [{"reason": "invalid"}]}}))
                    return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"id": "G-new"}))
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"items": []}))
            if "api.anthropic.com" in u and HAIKU[0] is not None:
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(HAIKU[0]))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await ctx.route("**/*", route); await pg.add_init_script(INIT)
        ev = pg.evaluate; r = {}
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(1500)
        r["build"] = [await ev("window.NESTOR_BUILD"), await ev("TEMPO_BUILD")]
        # (1) brief automatique depuis la vue « jour »
        await ev("""(() => { window.__nb = 0; jvBrief = async function(){ __nb++; LS.set('copilote_brief', ymd(new Date())); };
          MEM.key = MEM.key || 'cle-factice'; LS.set('copilote_brief', ''); jvBriefHeure = () => 7; })()""")
        r["vue_jour"] = await ev("[jourVue(), CFG.jour !== false]")
        await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(900)
        r["declenche_une_fois"] = [await ev("__nb"), await ev("cvVisible()"), await ev("LS.get('copilote_brief')") == await ev("ymd(new Date())")]
        await ev("jvBriefAuto('test')"); await ev("jvBriefAuto('retour')"); await pg.wait_for_timeout(900)
        r["pas_deux_fois"] = await ev("__nb")
        # hors fenêtre
        for h in (3, 4, 11, 14, 23):
            await ev("(h => { jvBriefHeure = () => h; LS.set('copilote_brief', ''); __nb = 0; hide(); })(%d)" % h)
            await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700)
            r["hors_fenetre_%d" % h] = [await ev("__nb"), await ev("LS.get('copilote_brief')")]
        r["essai_note"] = await ev("LS.get('copilote_brief_try').r")
        # bornes 5 h et 10 h dedans
        for h in (5, 10):
            await ev("(h => { jvBriefHeure = () => h; LS.set('copilote_brief', ''); __nb = 0; hide(); })(%d)" % h)
            await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(900)
            r["dans_fenetre_%d" % h] = await ev("__nb")
        # réglage coupé, pas de clé, conversation en cours, mémoire verrouillée
        await ev("(() => { jvBriefHeure = () => 8; LS.set('copilote_brief', ''); __nb = 0; hide(); CFG.jvBrief = false; })()")
        await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700); r["reglage_coupe"] = await ev("__nb")
        await ev("(() => { CFG.jvBrief = true; const k = CFG.key; CFG.key = ''; window.__k = k; })()")
        await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700); r["sans_cle"] = await ev("__nb")
        await ev("(() => { CFG.key = __k; JV.busy = true; })()")
        await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700); r["conversation_en_cours"] = await ev("__nb")
        await ev("(() => { JV.busy = false; window.__mk = MEM.key; MEM.key = null; })()")
        await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700); r["memoire_verrouillee"] = [await ev("__nb"), await ev("LS.get('copilote_brief_try').r")]
        await ev("MEM.key = __mk")
        # le chemin openConv seul ne double pas
        await ev("(() => { LS.set('copilote_brief', ''); __nb = 0; hide(); })()")
        await ev("openConv()"); await pg.wait_for_timeout(900); await ev("jvBriefAuto('test')"); await pg.wait_for_timeout(700)
        r["openConv_et_auto"] = await ev("__nb")
        # (2)+(3) nativeSchedule : journal de réussite, de l'erreur, du refus
        await ev("hide()"); await pg.wait_for_timeout(300)
        await ev("syncReminders()"); await pg.wait_for_timeout(1500)
        r["journal_ok"] = await ev("(() => { const o = LS.get('copilote_ln_ok', null); return o && [o.prog > 0, o.visees === o.prog, o.briefs > 0]; })()")
        r["canal_briefs"] = await ev("(() => [...new Set(__ln.sched.filter(n => /^(Votre journée|Demain ·)/.test(n.title)).map(n => n.channelId))])()")
        r["briefs_programmes"] = await ev("__ln.sched.filter(n => /^(Votre journée|Demain ·|Votre point|On ferme)/.test(n.title)).length")
        await ev("__ln.fail = true"); await ev("syncReminders()"); await pg.wait_for_timeout(1500)
        r["journal_erreur"] = await ev("(() => { const e = LS.get('copilote_ln_err', null); return e && [e.msg, e.etape, e.visees > 0, e.prog, e.briefs > 0, e.t > 0]; })()")
        await ev("(() => { __ln.fail = false; __ln.perm = 'denied'; lnReady = false; })()"); await ev("syncReminders()"); await pg.wait_for_timeout(1000)
        r["journal_refus"] = await ev("LS.get('copilote_ln_setup')")
        await ev("(() => { __ln.perm = 'granted'; lnReady = false; })()"); await ev("syncReminders()"); await pg.wait_for_timeout(1500)
        # diagnostic
        await ev("openReglages('journee')"); await pg.wait_for_timeout(500)
        await ev("$('bDiag').click()"); await pg.wait_for_timeout(1500)
        t = await ev("$('bDiagTxt').value")
        r["diag"] = {k: (k in t) for k in ["DIAGNOSTIC DES BRIEFS", "v147", "PREMIÈRE OUVERTURE", "clé Claude présente : oui", "dernière tentative de déclenchement", "dernière programmation réussie", "dernière erreur : ", "notifications en attente dans Android", "alarmes exactes : granted", "optimisation de la batterie : inconnu", "8 PROCHAINS BRIEFS", "canal n_normal", "en attente ✓", "préparation des notifications"]}
        r["diag_8_lignes"] = len([l for l in t.split("\n") if l.startswith("- ")])
        r["diag_copier_visible"] = await ev("$('bDiagCopy').style.display !== 'none'")
        # (5) Google 400
        await ev("(() => { S.items.push({ id: 'g1', title: 'Rdv test secret', cat: 'rdv', due: ymd(new Date()), time: '9:5', u: 2, created: 1, done: false, note: 'note privée', place: 'Rue du Lieu' }); G.lastErr = ''; saveG(); })()")
        G400[0] = True; GREQ.clear()
        await ev("gSync1(S.items.find(i => i.id === 'g1'))"); await pg.wait_for_timeout(800)
        le = await ev("G.lastErr")
        r["g400"] = [le.startswith("400 Invalid value for: start"), "requête" in le, '"m":"POST"' in le, '"cat":"rdv"' in le, '"gId":"non"' in le, '"time":"9:5"' in le, "corps" in le and "invalid" in le, "Rdv test secret" not in le, "note privée" not in le, "Rue du Lieu" not in le, await ev("$('gState') && (paintG(), $('gState').textContent.includes('400'))"), len(GREQ) == 1]
        r["g_heure_normalisee"] = GREQ[0]["b"]["start"]["dateTime"][-8:] if GREQ else None
        # PATCH avec/sans heure : l'autre forme est annulée
        G400[0] = False; GREQ.clear()
        await ev("(() => { const i = S.items.find(i => i.id === 'g1'); i.gId = 'G-x'; i.time = ''; })()")
        await ev("gSync1(S.items.find(i => i.id === 'g1'))"); await pg.wait_for_timeout(600)
        bb = GREQ[0]["b"] if GREQ else {}
        r["patch_sans_heure"] = [GREQ[0]["m"] if GREQ else None, bb.get("start", {}).get("dateTime", "absent") is None, "date" in bb.get("start", {}), bb.get("end", {}).get("date", "") > bb.get("start", {}).get("date", "")]
        GREQ.clear(); await ev("(() => { const i = S.items.find(i => i.id === 'g1'); i.time = '14:30'; })()")
        await ev("gSync1(S.items.find(i => i.id === 'g1'))"); await pg.wait_for_timeout(600)
        bb = GREQ[0]["b"] if GREQ else {}
        r["patch_avec_heure"] = [bb.get("start", {}).get("date", "absent") is None, bb.get("start", {}).get("dateTime", "")[-8:], bb.get("end", {}).get("dateTime", "")[-8:]]
        # date invalide : rien envoyé, raison notée
        GREQ.clear(); await ev("(() => { const i = S.items.find(i => i.id === 'g1'); i.gId = null; i.due = '2026-1-5'; G.lastErr = ''; })()")
        await ev("gSync1(S.items.find(i => i.id === 'g1'))"); await pg.wait_for_timeout(400)
        r["date_invalide"] = [len(GREQ), (await ev("G.lastErr")).startswith("date invalide")]
        # longues descriptions bornées
        GREQ.clear(); await ev("(() => { const i = S.items.find(i => i.id === 'g1'); i.due = ymd(new Date()); i.time = '10:00'; i.note = 'x'.repeat(20000); i.place = 'y'.repeat(3000); })()")
        await ev("gSync1(S.items.find(i => i.id === 'g1'))"); await pg.wait_for_timeout(600)
        bb = GREQ[0]["b"] if GREQ else {}
        r["bornes"] = [len(bb.get("description", "")) <= 8000, len(bb.get("location", "")) <= 900, len(bb.get("summary", "")) <= 900]
        # (6) phrase du jour
        await ev("""(() => { switchSpace('perso'); S.items = [{ id: 'p1', title: 'Chose un', cat: 'tache', due: ymd(new Date()), u: 2, created: 1, done: false }, { id: 'p2', title: 'Chose deux', cat: 'tache', due: ymd(new Date()), u: 2, created: 1, done: false }]; save(); })()""")
        async def phrase(rep):
            HAIKU[0] = rep
            await ev("(() => { S.brief = null; briefBusy = false; LS.set(JV_BN_LS, []); })()")
            await ev("makeBrief()"); await pg.wait_for_timeout(1000)
            return [await ev("(S.brief && S.brief.text) || ''"), await ev("(LS.get(JV_BN_LS, []) || []).filter(x => /phrase du jour/.test(x.e || '')).map(x => x.d)")]
        U = {"input_tokens": 1, "output_tokens": 1}
        ph = await phrase({"content": [{"type": "text", "text": "Deux choses aujourd'hui, monsieur, sans histoire."}], "stop_reason": "end_turn", "usage": U})
        r["phrase_complete_gardee"] = ph
        ph = await phrase({"content": [{"type": "text", "text": "Deux choses aujourd'hui, monsieur, et rien d'urgent ni de tardif :"}], "stop_reason": "end_turn", "usage": U})
        r["phrase_finit_par_pv"] = [ph[0], len(ph[1]), "inachevée" in ph[1][0] if ph[1] else None]
        ph = await phrase({"content": [{"type": "text", "text": "Deux choses aujourd'hui, monsieur, et la journée se dérou"}], "stop_reason": "max_tokens", "usage": U})
        r["phrase_coupee_limite"] = [ph[0], len(ph[1]), "limite de sortie" in ph[1][0] if ph[1] else None]
        ph = await phrase({"content": [{"type": "text", "text": "Deux choses aujourd'hui, monsieur, et une très longue suite sans fin."}], "stop_reason": "end_turn", "usage": U})
        r["phrase_longue_complete"] = ph[0] != ""
        print(json.dumps(r, ensure_ascii=False, indent=1)); print("errors", errors)
        await b.close()
asyncio.run(main())

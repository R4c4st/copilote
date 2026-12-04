import asyncio, json, base64, time
from urllib.parse import urlparse, parse_qs
from playwright.async_api import async_playwright
# Lot 74 : les mails adressés à monsieur (Gmail) dans Messages. Tri (pas de pub, de copie, d'automatique), fil lisible sans
# l'historique cité, réponse dans le même fil (seulement avec l'autorisation d'envoi), jeton rafraîchi, réglage, passage par Nestor.
# À lancer avec un serveur local : python3 -m http.server 8765 --bind 127.0.0.1 (à la racine du dépôt)
MOI = "monsieur.exemple@gmail.com"
NOW = int(time.time() * 1000)
b64u = lambda s: base64.urlsafe_b64encode(s.encode("utf-8")).decode().rstrip("=")
def H(**k): return [{"name": n.replace("_", "-"), "value": v} for n, v in k.items()]
def msg(i, t, frm, to, sujet, snippet, extra=None, labels=None, corps=None):
    h = H(From=frm, To=to, Subject=sujet, Message_ID=f"<m{i}@exemple.fr>") + (extra or [])
    pl = {"mimeType": "text/plain", "headers": h, "body": {"data": b64u(corps or snippet)}}
    return {"id": f"m{i}", "internalDate": str(NOW - t * 60000), "labelIds": labels or ["INBOX", "UNREAD"], "snippet": snippet, "payload": pl}
CORPS = "Bonjour,\nPouvez-vous passer jeudi pour le devis de l'Hôtel du Parc ?\nMerci\nMarc\n\nLe lun. 30 nov. 2026 à 10:00, Monsieur <monsieur.exemple@gmail.com> a\nécrit :\n> Je vous envoie les plans.\n> Bonne journée"
TH = {
  "t1": [msg(1, 30, "Marc Martin <marc.martin@exemple.fr>", MOI, "Devis Hôtel du Parc", "Pouvez-vous passer jeudi pour le devis ?", corps=CORPS)],
  "t2": [msg(2, 40, "Boutique <promo@boutique.fr>", MOI, "Soldes -50 %", "Profitez de nos offres", extra=H(List_Unsubscribe="<mailto:x@boutique.fr>"))],
  "t3": [msg(3, 50, "Julie Exemple <julie@exemple.fr>", "lea@exemple.fr", "Repas", "On se voit samedi", extra=H(Cc=MOI))],
  "t4": [msg(4, 60, "Banque <no-reply@banque.fr>", MOI, "Votre relevé", "Votre relevé est disponible")],
  "t5": [msg(5, 300, "Thomas <thomas@exemple.fr>", "Monsieur.Exemple+golf@googlemail.com", "Golf samedi", "Partant pour 9 trous ?", labels=["INBOX"]),
         msg(6, 200, "Monsieur <monsieur.exemple@gmail.com>", "thomas@exemple.fr", "Re: Golf samedi", "Oui, 10 h au départ", labels=["SENT"])],
}
INIT = """
const gen = () => new Proxy({}, { get: (t, k) => k === 'addListener' ? (() => Promise.resolve({ remove(){} })) : (k === 'then' ? undefined : (async () => ({}))) });
localStorage.setItem('zap_cfg', JSON.stringify({ jour: false,  cvFlux: false, vSay: '0', jvParle: false, team: 'Marc, Cédric' }));
if (!sessionStorage.getItem('pret')) { sessionStorage.setItem('pret', '1');
  localStorage.setItem('tempo_g', JSON.stringify({ rt: 'r1', at: 'tok1', exp: Date.now() + 3600e3, scope: 'https://www.googleapis.com/auth/calendar.events https://www.googleapis.com/auth/gmail.readonly' }));
  localStorage.setItem('copilote_gfn', JSON.stringify({ u: 'https://exemple.supabase.co/functions/v1/tempo-google', k: 'cle-publique' })); }
"""
async def main():
    envois, appels = [], []
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(viewport={"width": 412, "height": 900}); errors = []
        pg.on("pageerror", lambda e: errors.append(str(e)))
        async def route(r):
            u = r.request.url
            if u.startswith("http://127.0.0.1"): return await r.continue_()
            if "tempo-google" in u:
                appels.append("refresh"); return await r.fulfill(status=200, content_type="application/json", body=json.dumps({"access_token": "tok2", "expires_in": 3600, "scope": "https://www.googleapis.com/auth/calendar.events https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/gmail.send"}))
            if "gmail.googleapis.com" in u:
                pr = urlparse(u); path = pr.path.split("/users/me/")[1]; appels.append((path, r.request.headers.get("authorization", "")))
                if path == "profile": body = {"emailAddress": MOI}
                elif path == "threads": body = {"threads": [{"id": k, "historyId": "h" + k} for k in TH]}
                elif path.startswith("threads/"): tid = path.split("/")[1]; body = {"id": tid, "historyId": "h" + tid, "messages": TH[tid]}
                elif path == "messages/send": envois.append(json.loads(r.request.post_data)); body = {"id": "s1", "threadId": "t1"}
                else: body = {}
                return await r.fulfill(status=200, content_type="application/json", body=json.dumps(body))
            return await r.fulfill(status=200, content_type="application/json", body="{}")
        await pg.route("**/*", route); await pg.add_init_script(INIT)
        await pg.goto("http://127.0.0.1:8765/messages.html"); await pg.wait_for_timeout(1500)
        r = {}
        r["liste"] = await pg.evaluate("M.convs.map(c => [c.id, c.nom, c.app, nonLu(c), c.peut, c.der.moi])")
        r["affiche"] = await pg.evaluate("[...document.querySelectorAll('#liste .r')].map(x => x.textContent.replace(/\\s+/g, ' ').trim().slice(0, 70))")
        f = await pg.evaluate("NESTOR_REP.tn('fil', { id: 'gm_t1' })")
        r["fil"] = [f["nom"], f["sujet"], f["mail"], f["m"][0]["x"]]
        r["sans_droit"] = await pg.evaluate("NESTOR_REP.tn('repondre', { id: 'gm_t1', texte: 'Bonjour Marc, jeudi 10 h ça me va. Thomas' })")
        r["reglage_sans_droit"] = await pg.evaluate("(sources(), [...document.querySelectorAll('#srcV .sr')].filter(x => /Mails/.test(x.textContent)).map(x => x.textContent.replace(/\\s+/g, ' ').trim()))")
        await pg.click("#srcV [data-a=gmail]"); await pg.wait_for_timeout(200)
        r["autoriser"] = await pg.evaluate("[localStorage.getItem('copilote_msg_mails_envoi'), localStorage.getItem('copilote_msg_mails')]")
        await pg.evaluate("fermePanneaux()")
        # Nestor a reconnecté Google avec l'envoi ; le jeton est périmé : Messages le rafraîchit lui-même
        await pg.evaluate("(() => { const G = JSON.parse(localStorage.getItem('tempo_g')); G.exp = 0; G.scope += ' https://www.googleapis.com/auth/gmail.send'; localStorage.setItem('tempo_g', JSON.stringify(G)); delete MAILS.fils['gm_t1']; })()")
        r["envoi"] = await pg.evaluate("NESTOR_REP.tn('repondre', { id: 'gm_t1', texte: 'Bonjour Marc, jeudi 10 h ça me va. Thomas' })")
        r["jeton"] = await pg.evaluate("[JSON.parse(localStorage.getItem('tempo_g')).at, appels => 0][0]")
        r["refresh_appele"] = "refresh" in appels
        e = envois[0] if envois else {}
        raw = base64.urlsafe_b64decode(e.get("raw", "") + "==").decode() if e else ""
        hdr, _, corps = raw.partition("\r\n\r\n")
        r["mail_parti"] = {"thread": e.get("threadId"), "entetes": [l for l in hdr.split("\r\n") if l.split(":")[0] in ("To", "Subject", "In-Reply-To", "References", "Content-Type")], "corps": base64.b64decode(corps.replace("\r\n", "")).decode("utf-8") if corps else ""}
        await pg.evaluate("rafraichir()")
        r["apres_envoi"] = await pg.evaluate("(c => [c.der.moi, c.der.x, nonLu(c)])(M.convs.find(c => c.id === 'gm_t1'))")
        # la conversation ouverte : Gmail et l'objet en tête, le fil sans l'historique cité
        await pg.evaluate("ouvreConv('gm_t1')"); await pg.wait_for_timeout(1500)
        fr = pg.frame_locator("#convIf")
        r["fenetre"] = [await fr.locator("#app").text_content(), await fr.locator(".m.r").first.text_content()]
        await pg.evaluate("fermeConv()"); await pg.wait_for_timeout(500)
        # mails coupés : ils quittent la liste
        await pg.evaluate("(sources(), document.querySelector('#srcV [data-a=mail]').click())"); await pg.wait_for_timeout(300)
        r["coupe"] = await pg.evaluate("[localStorage.getItem('copilote_msg_mails'), M.convs.filter(c => c.app === 'Gmail').length]")
        r["errors"] = errors[:3]
        # côté Nestor : l'adresse du serveur Google pour Messages, l'envoi demandé, copilote://google
        pn = await b.new_page(); err2 = []
        pn.on("pageerror", lambda e: err2.append(str(e)))
        await pn.route("**/*", route); await pn.add_init_script(INIT.replace("localStorage.setItem('zap_cfg'", "localStorage.setItem('copilote_msg_mails_envoi', 'true'); localStorage.setItem('zap_cfg'"))
        await pn.goto("http://127.0.0.1:8765/index.html"); await pn.wait_for_timeout(1800)
        r["nestor"] = await pn.evaluate("""(() => { const f = JSON.parse(localStorage.getItem('copilote_gfn') || 'null'); appUrl('copilote://google');
          return { gfn: !!(f && f.u === G_FN && f.k === G_KEY), scope_envoi: (CFG.gmail = true, gScope().includes('gmail.send')), gmail: CFG.gmail, retour: LS.get('copilote_msg_mails_retour', 0) > 0 }; })()""")
        r["errors_nestor"] = err2[:3]
        print(json.dumps(r, ensure_ascii=False, indent=1))
        await b.close()
asyncio.run(main())

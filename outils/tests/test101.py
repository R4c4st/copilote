# 17/12/2026 (lot vitesse), revu en v239 : plus aucune préchauffe (ni début de dictée ni ouverture du micro) ; le premier appel est le vrai ;
# la mesure « voix » reste enregistrée et le rapport la compte. API Claude simulée, clé factice, aucune donnée réelle.
import json, os
from playwright.sync_api import sync_playwright
BASE = os.environ.get("NESTOR_BASE", "http://127.0.0.1:8765")
calls = []
def sse(t):
    ev = [("message_start", {"type": "message_start", "message": {"usage": {"input_tokens": 5, "cache_read_input_tokens": 100}}}),
          ("content_block_start", {"type": "content_block_start", "index": 0, "content_block": {"type": "text", "text": ""}}),
          ("content_block_delta", {"type": "content_block_delta", "index": 0, "delta": {"type": "text_delta", "text": t}}),
          ("content_block_stop", {"type": "content_block_stop", "index": 0}),
          ("message_delta", {"type": "message_delta", "delta": {"stop_reason": "end_turn"}, "usage": {"output_tokens": 9}}),
          ("message_stop", {"type": "message_stop"})]
    return "".join("event: %s\ndata: %s\n\n" % (a, json.dumps(b)) for a, b in ev)
def route(rt):
    u = rt.request.url
    if u.startswith(BASE): return rt.continue_()
    if "api.anthropic.com" in u:
        q = json.loads(rt.request.post_data or "{}"); calls.append(q)
        if not q.get("tools"): return rt.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "M"}], "usage": {}}))
        if q.get("max_tokens") == 1: return rt.fulfill(status=200, content_type="application/json", body=json.dumps({"content": [{"type": "text", "text": "."}], "usage": {"input_tokens": 3, "cache_creation_input_tokens": 9000, "output_tokens": 1}}))
        return rt.fulfill(status=200, content_type="text/event-stream", body=sse("C'est fait, monsieur. Autre chose ?"))
    return rt.fulfill(status=200, content_type="application/json", body="{}")
r = {"errors": []}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    pg = b.new_page(viewport={"width": 412, "height": 900}); errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("**/*", route)
    pg.add_init_script("localStorage.setItem('copilote_info20','1'); localStorage.setItem('zap_cfg', JSON.stringify({ key: 'sk-ant-factice' }))")
    pg.goto(BASE + "/index.html"); pg.wait_for_timeout(2500)
    ev = pg.evaluate
    ev("CFG.key = 'sk-ant-factice'; LS.set('copilote_chauffe_ag', {}); LS.set('copilote_chauffe', []); LS.set(JV_CHR_LS, [])")
    pre = lambda: [c for c in calls if c.get("max_tokens") == 1 and c.get("tools")]
    reel = lambda: [c for c in calls if c.get("tools") and c.get("max_tokens", 0) > 1]
    r["prechauffe_retiree"] = ev("typeof jvChauffeDictee === 'undefined' && typeof jvChauffeHaiku === 'undefined' && typeof jvPdCorps === 'undefined'")
    ev("try { startListen({}) } catch (e) {}"); pg.wait_for_timeout(700); ev("try { stopListen() } catch (e) {} try { hide() } catch (e) {}"); pg.wait_for_timeout(300)
    r["micro_sans_appel"] = not calls
    ev("cvSend('quelle heure est-il', { voix: true, src: 'rond', cercle: true, phrase: t => {} })"); pg.wait_for_timeout(2500)
    r["vrai_appel"] = len(reel()) >= 1 and not pre()
    # 5. mesure voix enregistrée, chrono marqué « après préchauffe », taux chaud au 1er appel
    e = ev("(LS.get(JV_CHR_LS, null) || []).slice(-1)[0]")
    r["voix_mesuree"] = e is not None and e.get("voix") is not None and ev("jvVoixPure((LS.get(JV_CHR_LS, null) || []).slice(-1)[0])") is not None
    r["chrono_cache"] = e is not None and e.get("c1") == 1
    txt = ev("jvRapportTech(7)")
    r["rapport"] = "préchauffe" not in txt and "- voix : 1 réponse mesurée" in txt
    r["errors"] = errs
    b.close()
for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))

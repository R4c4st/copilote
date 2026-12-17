# 17/12/2026 (lot vitesse) : préchauffe du cache du majordome (Sonnet) dès le début d'une dictée. Une seule, avec exactement le préfixe du vrai appel
# (même modèle, mêmes outils, mêmes consignes), pas de deuxième tant que le cache est chaud (1 h) ; les spécialistes Haiku se préchauffent avec leurs
# vrais outils ; la mesure « voix » est enregistrée ; le rapport compte les préchauffes de dictée. API Claude simulée, clé factice, aucune donnée réelle.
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
    r["demarrage_branche"] = ev("fetch('/src/js/06-ecoute-voxtral-enregistrement-transcription.js').then(x => x.text()).then(t => /function startListen\\(opts\\)\\{\\s*try \\{[^\\n]*jvChauffeHaiku[^\\n]*\\n\\s*try \\{ if \\(typeof jvChauffeDictee/.test(t))")
    # 1. début de dictée → une préchauffe du majordome
    ev("jvChauffeDictee()"); pg.wait_for_timeout(600)
    r["une_prechauffe"] = len(pre()) == 1 and pre()[0]["model"] == ev("CV_MODEL")
    # 2. une deuxième dictée dans la foulée : rien de plus (même en doublon simultané)
    ev("Promise.all([jvChauffeDictee(), jvChauffeDictee()])"); pg.wait_for_timeout(600)
    r["pas_de_deuxieme"] = len(pre()) == 1
    # 3. le vrai appel : même préfixe (modèle, outils, consignes) octet pour octet
    ev("cvSend('quelle heure est-il', { voix: true, src: 'rond', cercle: true, phrase: t => {} })"); pg.wait_for_timeout(2500)
    P, R = pre()[0], reel()
    r["vrai_appel"] = len(R) >= 1
    if R:
        R = R[0]
        r["meme_modele"] = P["model"] == R["model"]
        r["memes_outils"] = json.dumps(P["tools"], sort_keys=False) == json.dumps(R["tools"], sort_keys=False)
        r["memes_consignes"] = json.dumps(P["system"], ensure_ascii=False) == json.dumps(R["system"], ensure_ascii=False)
        r["meme_effort"] = P.get("output_config") == R.get("output_config")
    # 4. après le vrai appel, toujours chaud : pas de préchauffe ; après 60 min sans contact : une nouvelle
    ev("jvChauffeDictee()"); pg.wait_for_timeout(500); r["chaud_donc_rien"] = len(pre()) == 1
    ev("LS.set('copilote_chauffe_ag', { majordome: Date.now() - 60 * 60000 })"); ev("jvChauffeDictee()"); pg.wait_for_timeout(600)
    r["froid_donc_une"] = len(pre()) == 2
    # 5. mesure voix enregistrée, chrono marqué « après préchauffe », taux chaud au 1er appel
    e = ev("(LS.get(JV_CHR_LS, null) || []).slice(-1)[0]")
    r["voix_mesuree"] = e is not None and e.get("voix") is not None and ev("jvVoixPure((LS.get(JV_CHR_LS, null) || []).slice(-1)[0])") is not None
    r["chrono_prechauffe"] = e is not None and e.get("pw") == 1 and e.get("c1") == 1
    # 6. les spécialistes : la préchauffe Haiku porte les outils de leur vraie route
    n0 = len(calls)
    ev("JV_CHAUD_H = 0; jvChauffeHaiku()"); pg.wait_for_timeout(800)
    H = [c for c in calls[n0:] if c.get("max_tokens") == 1 and c.get("tools") and "haiku" in c["model"]]
    noms = ev("(JV_ROUTE = jvAgent('secretaire', 'x'), JV_ROUTE_tmp = jvOutilsRoute().map(t => t.name), JV_ROUTE = null, JV_ROUTE_tmp)")
    r["haiku_outils_route"] = len(H) >= 1 and [t["name"] for t in H[0]["tools"]] == noms
    # 7. le rapport
    txt = ev("jvRapportTech(7)")
    r["rapport_dictee"] = "préchauffes pendant la dictée : 2" in txt and "majordome chaud au 1er appel" in txt and "- voix : 1 réponse mesurée" in txt
    r["errors"] = errs
    b.close()
for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))

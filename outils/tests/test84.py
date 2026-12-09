import asyncio, json
from playwright.async_api import async_playwright
# v153 : les notifications affichées disparaissent quand la tâche est faite, reportée, supprimée ; ménage des vieux rappels. Données fictives.
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        pg = await b.new_page(); errors = []; pg.on("pageerror", lambda e: errors.append(str(e)))
        await pg.goto("http://127.0.0.1:8765/index.html"); await pg.wait_for_timeout(3000)
        ev = pg.evaluate; r = {}
        await ev("""(() => { window.RETIRE = []; window.AFF = [];
          window.lnPlug = () => ({ getDeliveredNotifications: async () => ({ notifications: AFF.map(id => ({ id })) }),
            removeDeliveredNotifications: async o => { o.notifications.forEach(n => { RETIRE.push(n.id); AFF = AFF.filter(x => x !== n.id); }); } });
          const j = d => ymd(addDays(d)), now = Date.now(), h = x => new Date(now - x * 3600e3).toISOString();
          S.items = S.items.filter(i => !/^zz/.test(i.id));
          const mk = (id, due, time, done) => S.items.push({ id, title: "Tâche fictive " + id, due, time, done: !!done, cat: "autre" });
          mk("zz1", j(0), "10:00", true);   // faite
          mk("zz2", j(1), "09:00");         // reportée : la carte garde l'ancienne date
          mk("zz4", j(0), "11:00");         // toujours à faire
          window.CARTE = {
            101: { at: h(1), it: "zz1", tg: "zz1", k: j(0) + "|10:00" },
            102: { at: h(1), it: "zz2", tg: "zz2", k: j(0) + "|09:00" },
            103: { at: h(1), it: "zz3", tg: "zz3", k: j(0) + "|08:00" },   // supprimée : n'existe plus
            104: { at: h(1), it: "zz4", tg: "zz4", k: j(0) + "|11:00" },   // garde
            105: { at: h(13), it: "zz4", tg: "zz4", k: j(0) + "|11:00" },  // plus de 12 h
            106: { at: h(1), it: "", tg: "rit-matin", k: "" },
            107: { at: h(1), it: "", tg: "rit-soir", k: "" } };
          LS.set(LN_MAP_K, CARTE); LS.set("tempo_rit", { matin: ymd(new Date(CARTE[106].at)) });
          AFF = [101, 102, 103, 104, 105, 106, 107, 999]; })()""")
        r["retires"] = await ev("(async () => { const n = await lnNettoie(); return [n, RETIRE.sort(), AFF.sort()]; })()")
        r["rejeu"] = await ev("(async () => [await lnNettoie(), AFF.sort()])()")
        # fait puis reporté en direct : le passage par schedulePushSync nettoie en moins d'une seconde
        await ev("(() => { S.items.find(i => i.id === 'zz4').done = true; AFF = [104]; RETIRE = []; schedulePushSync(); })()")
        await pg.wait_for_timeout(1200)
        r["direct"] = await ev("[RETIRE, AFF]")
        r["carte"] = await ev("""(() => { const idx = lnIndex(); lnMapSave([{ id: 555, at: new Date().toISOString(), it: 'zz2', tg: 'zz2' }]); const c = LS.get(LN_MAP_K, {})[555]; return [c.k === lnCle(idx.get('zz2').it), c.k]; })()""")
        r["errors"] = errors
        for k, v in r.items(): print(k, json.dumps(v, ensure_ascii=False))
        await b.close()
asyncio.run(main())

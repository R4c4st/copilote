import "jsr:@supabase/functions-js/edge-runtime.d.ts";

// Nestor (lot 97) — la dictée en direct : relais WebSocket vers la transcription temps réel de Mistral (Voxtral Realtime).
// Une page web ne peut pas mettre la clé Mistral dans l'en-tête d'un WebSocket : ce relais le fait pour elle.
// La clé reste dans le téléphone : elle transite ici pour l'appel, n'est jamais stockée (seule son empreinte compte la dépense,
// dans les mêmes tables que tempo-voice, avec le même plafond mensuel).
// À déployer sans vérification JWT (un navigateur ne peut pas l'envoyer sur un WebSocket) :
//   supabase functions deploy copilote-direct --no-verify-jwt
const ORIGINS = ["https://r4c4st.github.io", "https://localhost", "http://localhost", "capacitor://localhost"];
const RT_URL = Deno.env.get("MISTRAL_RT_URL") ?? "wss://api.mistral.ai/v1/audio/transcriptions/realtime";
const RT_MODEL = Deno.env.get("MISTRAL_RT_MODEL") ?? "voxtral-mini-transcribe-realtime-3";
const USD_PER_MIN = 0.008;            // tarif Mistral annoncé pour le temps réel
const DEFAULT_CAP = 2;
const MAX_SEC = 150;                  // une dictée de Nestor dure deux minutes au plus
const MAX_BYTES = MAX_SEC * 32000;    // PCM 16 bits, 16 kHz, mono

// ---- base (facultative en test local : sans SUPABASE_URL, pas de compteur) ----
let dbP: Promise<any> | null = null;
const db = () => dbP ??= (async () => {
  const u = Deno.env.get("SUPABASE_URL"); if (!u) return null;
  const { createClient } = await import("npm:@supabase/supabase-js@2");
  return createClient(u, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
})();
const month = () => new Date().toLocaleString("sv-SE", { timeZone: "Europe/Paris" }).slice(0, 7);
async function sha(s: string) {
  const h = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("tempo-voice:" + s));
  return Array.from(new Uint8Array(h)).map(b => b.toString(16).padStart(2, "0")).join("");
}
async function capOf(kh: string) {
  const d = await db(); if (!d) return DEFAULT_CAP;
  const { data } = await d.from("tempo_voice_keys").select("cap_usd").eq("key_hash", kh).maybeSingle();
  return data ? +data.cap_usd : DEFAULT_CAP;
}
async function spent(kh: string) {
  const d = await db(); let usd = 0, sec = 0; if (!d) return { usd, sec };
  const { data } = await d.from("tempo_voice_usage").select("seconds,cost_usd").eq("key_hash", kh).eq("month", month());
  for (const r of data ?? []) { usd += +r.cost_usd; sec += +r.seconds; }
  return { usd, sec };
}
async function allow(k: string, max: number, win: number) {
  try { const d = await db(); if (!d) return true; const { data, error } = await d.rpc("tempo_hit", { p_k: k, p_max: max, p_win: win }); return error ? true : data !== false; } catch (_e) { return true; }
}
const DBC = db;
/* 13/12/2026 · fermée aux inconnus : il faut le jeton de la mémoire (comme copilote-voix). Jusqu'au 20/12/2026, un appel
   sans jeton passe encore, le temps que la page du téléphone se mette à jour. Mêmes compteurs d'échecs que la mémoire. */
const GRACE = Date.parse("2026-12-20T00:00:00Z");
const okTokJ = (t: unknown) => typeof t === "string" && /^[A-Za-z0-9_-]{40,64}$/.test(t);
async function shaJ(s: string) {
  const h = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("copilote-memoire:" + s));
  return Array.from(new Uint8Array(h)).map(b => b.toString(16).padStart(2, "0")).join("");
}
function sameJ(a: string, b: string) { if (a.length !== b.length) return false; let x = 0; for (let i = 0; i < a.length; i++) x |= a.charCodeAt(i) ^ b.charCodeAt(i); return x === 0; }
async function tropJ(d: any, k: string, max: number) {
  const { data: f } = await d.from("tempo_rate").select("n,win_start").eq("k", k).maybeSingle();
  return !!(f && f.n >= max && Date.parse(f.win_start) > Date.now() - 3600e3);
}
async function jetonOk(j: unknown, ip: string): Promise<string> {   // "" = d'accord, sinon "jeton" ou "rate"
  if (j === undefined || j === null || j === "") return Date.now() < GRACE ? "" : "jeton";
  if (!okTokJ(j)) return "jeton";
  const d = await DBC(); if (!d) return "jeton";
  const connue = async () => { const { data: f } = await d.from("tempo_rate").select("win_start").eq("k", "ok:" + ip).maybeSingle(); return !!f && Date.parse(f.win_start) > Date.now() - 2 * 86400e3; };
  if ((await tropJ(d, "mem:fail:" + ip, 10)) || ((await tropJ(d, "mem:fail:tous", 60)) && !(await connue()))) return "rate";
  const { data: c } = await d.from("copilote_coffre").select("jeton_hash").eq("id", 1).maybeSingle();
  if (!c || !sameJ(await shaJ(j as string), c.jeton_hash)) { await allow("mem:fail:" + ip, 10, 3600); await allow("mem:fail:tous", 60, 3600); return "jeton"; }
  const p = allow("ok:" + ip, 1e9, 86400); try { (globalThis as any).EdgeRuntime?.waitUntil(p); } catch (_e) { /* */ }
  return "";
}
const okKey = (k: unknown) => typeof k === "string" && /^[A-Za-z0-9_-]{16,128}$/.test(k);
const b64 = (u: Uint8Array) => { let s = ""; for (let i = 0; i < u.length; i += 0x8000) s += String.fromCharCode(...u.subarray(i, i + 0x8000)); return btoa(s); };

// ---- un petit client WebSocket qui sait envoyer un en-tête (le WebSocket standard ne le permet pas) ----
type Amont = { send: (t: string) => void; close: () => void; onmessage: (t: string) => void; onclose: (why: string) => void };
async function wsAvecEntete(url: string, headers: Record<string, string>): Promise<Amont> {
  const u = new URL(url), tls = u.protocol === "wss:", port = +(u.port || (tls ? 443 : 80));
  const conn: Deno.Conn = tls ? await Deno.connectTls({ hostname: u.hostname, port }) : await Deno.connect({ hostname: u.hostname, port });
  const enc = new TextEncoder(), dec = new TextDecoder();
  const cle = b64(crypto.getRandomValues(new Uint8Array(16)));
  const req = [`GET ${u.pathname}${u.search} HTTP/1.1`, `Host: ${u.host}`, "Upgrade: websocket", "Connection: Upgrade", `Sec-WebSocket-Key: ${cle}`, "Sec-WebSocket-Version: 13",
    ...Object.entries(headers).map(([k, v]) => `${k}: ${v}`), "", ""].join("\r\n");
  let ecrit = Promise.resolve();
  const ecrire = (b: Uint8Array) => { ecrit = ecrit.then(async () => { let o = 0; while (o < b.length) o += await conn.write(b.subarray(o)); }).catch(() => {}); return ecrit; };
  await ecrire(enc.encode(req));
  // la réponse d'ouverture
  let buf = new Uint8Array(0);
  const lire = async () => { const c = new Uint8Array(16384); const n = await conn.read(c); if (n === null) throw new Error("fermé"); const z = new Uint8Array(buf.length + n); z.set(buf); z.set(c.subarray(0, n), buf.length); buf = z; };
  let fin = -1;
  while (fin < 0) { await lire(); for (let i = 3; i < buf.length; i++) if (buf[i - 3] === 13 && buf[i - 2] === 10 && buf[i - 1] === 13 && buf[i] === 10) { fin = i + 1; break; } if (buf.length > 65536) throw new Error("réponse trop longue"); }
  const tete = dec.decode(buf.subarray(0, fin)); buf = buf.slice(fin);
  if (!/^HTTP\/1\.1 101/.test(tete)) { try { conn.close(); } catch (_e) { /* */ } throw new Error("refus : " + tete.split("\r\n")[0]); }
  const trame = (op: number, data: Uint8Array) => {
    const m = crypto.getRandomValues(new Uint8Array(4)), n = data.length;
    const h = n < 126 ? 2 : n < 65536 ? 4 : 10, out = new Uint8Array(h + 4 + n);
    out[0] = 0x80 | op;
    if (n < 126) out[1] = 0x80 | n; else if (n < 65536) { out[1] = 0x80 | 126; out[2] = n >> 8; out[3] = n & 255; } else { out[1] = 0x80 | 127; new DataView(out.buffer).setBigUint64(2, BigInt(n)); }
    out.set(m, h); for (let i = 0; i < n; i++) out[h + 4 + i] = data[i] ^ m[i & 3];
    return ecrire(out);
  };
  let ferme = false;
  const A: Amont = { send: t => { if (!ferme) trame(1, enc.encode(t)); }, close: () => { if (ferme) return; ferme = true; trame(8, new Uint8Array(0)).finally(() => { try { conn.close(); } catch (_e) { /* */ } }); }, onmessage: () => {}, onclose: () => {} };
  (async () => {
    let morceaux: Uint8Array[] = [], opMsg = 0;
    try {
      for (;;) {
        while (buf.length < 2) await lire();
        const op = buf[0] & 15, finale = !!(buf[0] & 128), masque = !!(buf[1] & 128); let n = buf[1] & 127, h = 2;
        if (n === 126) { while (buf.length < 4) await lire(); n = (buf[2] << 8) | buf[3]; h = 4; }
        else if (n === 127) { while (buf.length < 10) await lire(); n = Number(new DataView(buf.buffer, buf.byteOffset).getBigUint64(2)); h = 10; }
        const mh = masque ? 4 : 0; while (buf.length < h + mh + n) await lire();
        let data = buf.slice(h + mh, h + mh + n); if (masque) { const m = buf.subarray(h, h + 4); for (let i = 0; i < data.length; i++) data[i] ^= m[i & 3]; }
        buf = buf.slice(h + mh + n);
        if (op === 8) { ferme = true; break; }
        if (op === 9) { trame(10, data); continue; }
        if (op === 10) continue;
        if (op !== 0) { opMsg = op; morceaux = []; }
        morceaux.push(data);
        if (finale) { const t = morceaux.length === 1 ? morceaux[0] : (() => { const z = new Uint8Array(morceaux.reduce((a, b) => a + b.length, 0)); let o = 0; for (const x of morceaux) { z.set(x, o); o += x.length; } return z; })(); morceaux = []; if (opMsg === 1) A.onmessage(dec.decode(t)); }
      }
      A.onclose("fin");
    } catch (e) { A.onclose(String((e as Error).message ?? e)); }
    finally { ferme = true; try { conn.close(); } catch (_e) { /* */ } }
  })();
  return A;
}

Deno.serve((req: Request) => {
  const origin = req.headers.get("origin") ?? "";
  if ((req.headers.get("upgrade") ?? "").toLowerCase() !== "websocket") return new Response("websocket attendu", { status: 426 });
  if (origin && !ORIGINS.includes(origin)) return new Response("origine refusée", { status: 403 });
  const ip = (req.headers.get("cf-connecting-ip") ?? (req.headers.get("x-forwarded-for") ?? "").split(",")[0]).trim() || "?";
  const { socket, response } = Deno.upgradeWebSocket(req);
  socket.binaryType = "arraybuffer";
  let up: Amont | null = null, pret = false, fini = false, compte = false, octets = 0, kh = "", cap = DEFAULT_CAP, deja = { usd: 0, sec: 0 };
  const file: string[] = [];
  const dire = (o: unknown) => { try { if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(o)); } catch (_e) { /* */ } };
  const compter = async () => {
    if (compte || !kh || !octets) return null; compte = true;
    const sec = Math.round(octets / 32000 * 10) / 10, cost = sec / 60 * USD_PER_MIN;
    try { const d = await db(); if (d) await d.from("tempo_voice_usage").insert({ key_hash: kh, device: "direct", month: month(), seconds: sec, cost_usd: cost }); } catch (_e) { /* */ }
    return { sec, cost };
  };
  const finir = (why?: string) => { if (fini) return; fini = true; clearTimeout(garde); if (why) dire({ t: "err", e: why }); try { up?.close(); } catch (_e) { /* */ } compter(); setTimeout(() => { try { socket.close(); } catch (_e) { /* */ } }, 200); };
  const garde = setTimeout(() => finir("trop long"), (MAX_SEC + 15) * 1000);
  socket.onmessage = async (e: MessageEvent) => {
    if (fini) return;
    if (typeof e.data !== "string") {
      const u8 = new Uint8Array(e.data as ArrayBuffer); octets += u8.length;
      if (octets > MAX_BYTES) { up?.send(JSON.stringify({ type: "input_audio.end" })); return; }
      const m = JSON.stringify({ type: "input_audio.append", audio: b64(u8) });
      if (pret && up) up.send(m); else if (file.length < 400) file.push(m);
      return;
    }
    let m: any = null; try { m = JSON.parse(e.data); } catch (_e) { return; }
    if (m.type === "start" && !up) {
      if (!okKey(m.key)) return finir("key");
      { const er = await jetonOk(m.jeton, ip); if (er) return finir(er); }
      if (!(await allow("vx:rt:" + ip, 200, 3600))) return finir("rate");
      kh = await sha(m.key); cap = await capOf(kh); deja = await spent(kh);
      if (deja.usd + (MAX_SEC / 60) * USD_PER_MIN > cap) { dire({ t: "capped", month_usd: deja.usd, month_sec: deja.sec, cap_usd: cap }); return finir(); }
      try { up = await wsAvecEntete(`${RT_URL}?model=${encodeURIComponent(RT_MODEL)}`, { Authorization: "Bearer " + m.key }); }
      catch (er) { const t = String((er as Error).message ?? er); return finir(/ 40[13]/.test(t) ? "key" : / 429/.test(t) ? "mistral_limit" : "mistral : " + t.slice(0, 120)); }
      const bias = (Array.isArray(m.bias) ? m.bias : []).map(String).map((s: string) => s.trim()).filter((s: string) => s && s.length < 120).slice(0, 80);
      const delai = [240, 320, 400, 480, 560, 640, 800].includes(+m.delay) ? +m.delay : 480;
      up.onmessage = (t: string) => {
        let ev: any = null; try { ev = JSON.parse(t); } catch (_e) { return; }
        const ty = String(ev.type || "");
        if (ty === "transcription.text.delta") dire({ t: "d", x: String(ev.text ?? "") });
        else if (ty.startsWith("turn.")) dire({ t: "tour", e: ty.slice(5), s: ev.time_s ?? null, why: ev.end_reason ?? null });
        else if (ty === "transcription.done") {
          compter().then(c => { dire({ t: "fin", ok: true, x: String(ev.text ?? "").trim(), sec: c ? c.sec : 0, cost_usd: c ? c.cost : 0, month_usd: deja.usd + (c ? c.cost : 0), month_sec: deja.sec + (c ? c.sec : 0), cap_usd: cap }); finir(); });
        }
        else if (ty === "error") finir("mistral : " + String(ev.error?.message ?? ev.error?.code ?? "erreur").slice(0, 160));
      };
      up.onclose = (why: string) => { if (!fini) finir("amont fermé : " + why); };
      up.send(JSON.stringify({ type: "session.update", session: { audio_format: { encoding: "pcm_s16le", sample_rate: 16000 }, language: "fr", target_streaming_delay_ms: delai, context_bias: bias, turn_detection: {} } }));
      pret = true; for (const x of file.splice(0)) up.send(x);
      dire({ t: "pret" });
    }
    else if (m.type === "fin") { if (up && pret) up.send(JSON.stringify({ type: "input_audio.end" })); else finir("pas de session"); }
  };
  socket.onclose = () => { if (!fini) { fini = true; clearTimeout(garde); try { up?.close(); } catch (_e) { /* */ } compter(); } };
  socket.onerror = () => { /* onclose suit */ };
  return response;
});

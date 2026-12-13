import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

// Jarvis (copie de Tempo) — échange et rafraîchissement des jetons Google (le secret Google reste ici, jamais dans l'appli).
const CID = Deno.env.get("GOOGLE_CLIENT_ID") ?? "";
const SEC = Deno.env.get("GOOGLE_CLIENT_SECRET") ?? "";
const ORIGINS = ["https://r4c4st.github.io", "https://localhost", "http://localhost", "capacitor://localhost"];
const REDIRECT_PREFIX = "https://r4c4st.github.io/copilote/";
const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
const ipOf = (req: Request) => (req.headers.get("cf-connecting-ip") ?? (req.headers.get("x-forwarded-for") ?? "").split(",")[0]).trim() || "?";   // l'adresse vue par Cloudflare d'abord : X-Forwarded-For se falsifie
// limite de débit (anti-abus) : en cas de souci de base, on laisse passer plutôt que de bloquer l'appli
async function allow(k: string, max: number, win: number) {
  try { const { data, error } = await db.rpc("tempo_hit", { p_k: k, p_max: max, p_win: win }); return error ? true : data !== false; } catch (_e) { return true; }
}
const DBC = async () => db;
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
const tooBig = (req: Request, max: number) => +(req.headers.get("content-length") ?? 0) > max;


Deno.serve(async (req: Request) => {
  const origin = req.headers.get("origin") ?? "";
  const cors = {
    "Access-Control-Allow-Origin": ORIGINS.includes(origin) ? origin : ORIGINS[0],
    "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
  };
  const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { ...cors, "content-type": "application/json" } });
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "method" }, 405);
  if (tooBig(req, 64 * 1024)) return json({ error: "too_big" }, 413);
  if (!(await allow("gg:" + ipOf(req), 120, 3600))) return json({ error: "rate" }, 429);
  try {
    const b = await req.json();
    if (b.action === "config") return json({ client_id: CID, ready: !!(CID && SEC) });
    { const e = await jetonOk(b.jeton, ipOf(req)); if (e) return json({ error: e }, e === "rate" ? 429 : 403); }
    if (!CID || !SEC) return json({ error: "not_configured" }, 500);
    const p = new URLSearchParams({ client_id: CID, client_secret: SEC });
    if (b.action === "exchange") {
      if (typeof b.code !== "string" || typeof b.redirect_uri !== "string" || !b.redirect_uri.startsWith(REDIRECT_PREFIX)) return json({ error: "bad_request" }, 400);
      p.set("grant_type", "authorization_code"); p.set("code", b.code); p.set("redirect_uri", b.redirect_uri);
    } else if (b.action === "refresh") {
      if (typeof b.refresh_token !== "string") return json({ error: "bad_request" }, 400);
      p.set("grant_type", "refresh_token"); p.set("refresh_token", b.refresh_token);
    } else return json({ error: "bad_action" }, 400);
    const r = await fetch("https://oauth2.googleapis.com/token", { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: p });
    const j = await r.json();
    return json(j, r.status);
  } catch (_e) {
    return json({ error: "server" }, 500);
  }
});

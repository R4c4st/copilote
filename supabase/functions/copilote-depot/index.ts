import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

// Nestor — boîte de dépôt chiffrée (Claude → Nestor).
// Un assistant extérieur chiffre une synthèse avec la clé publique du téléphone (RSA-OAEP-256 + AES-256-GCM) et
// insère l'enveloppe dans copilote_depot. Ici, on ne déchiffre jamais rien : la clé privée ne quitte pas le téléphone.
// « cle » : le téléphone publie sa clé publique ; « liste » : il relève ses dépôts ; « supprimer » : il efface ceux qu'il a rangés.
// Seul son téléphone peut s'en servir : même jeton que la mémoire chiffrée (on n'en garde ici que l'empreinte).
const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
const ORIGINS = ["https://r4c4st.github.io", "https://localhost", "http://localhost", "capacitor://localhost"];
const MAX_LIST = 20;              // dépôts par relevé
const MAX_OCTETS = 4_000_000;     // et pas plus de ~4 Mo d'enveloppes par réponse
const MAX_IDS = 100;              // par suppression

const ipOf = (req: Request) => (req.headers.get("cf-connecting-ip") ?? (req.headers.get("x-forwarded-for") ?? "").split(",")[0]).trim() || "?";   // l'adresse vue par Cloudflare d'abord : X-Forwarded-For se falsifie
async function allow(k: string, max: number, win: number) {
  try { const { data, error } = await db.rpc("tempo_hit", { p_k: k, p_max: max, p_win: win }); return error ? true : data !== false; } catch (_e) { return true; }
}
async function bloque(k: string, max: number) {   // trop d'échecs dans l'heure : on ne vérifie même plus
  const { data: f } = await db.from("tempo_rate").select("n,win_start").eq("k", k).maybeSingle();
  return !!(f && f.n >= max && Date.parse(f.win_start) > Date.now() - 3600e3);
}
/* 13/12/2026 · le verrou commun (60 échecs en une heure, venus de n'importe où) ne bloque plus que les adresses inconnues :
   une adresse qui a donné le bon jeton ces deux derniers jours passe toujours. Le plafond par adresse (10 échecs) reste. */
async function connue(ip: string) {
  const { data: f } = await db.from("tempo_rate").select("win_start").eq("k", "ok:" + ip).maybeSingle();
  return !!f && Date.parse(f.win_start) > Date.now() - 2 * 86400e3;
}
function retenir(ip: string) { const p = allow("ok:" + ip, 1e9, 86400); try { (globalThis as any).EdgeRuntime?.waitUntil(p); } catch (_e) { /* */ } }
async function sha(s: string) {
  const h = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("copilote-memoire:" + s));
  return Array.from(new Uint8Array(h)).map(b => b.toString(16).padStart(2, "0")).join("");
}
function same(a: string, b: string) {
  if (a.length !== b.length) return false;
  let d = 0; for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}
const okTok = (t: unknown) => typeof t === "string" && /^[A-Za-z0-9_-]{40,64}$/.test(t);
const okKid = (s: unknown) => typeof s === "string" && /^[A-Za-z0-9_-]{16,64}$/.test(s);
const okId = (s: unknown) => typeof s === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(s);
// une clé publique RSA de 3072 bits au moins, et rien d'autre (surtout pas de partie privée)
function pubJwk(j: unknown) {
  const k = j as Record<string, unknown> | null;
  if (!k || typeof k !== "object" || k.kty !== "RSA" || k.e !== "AQAB" || typeof k.n !== "string" || !/^[A-Za-z0-9_-]{512,1400}$/.test(k.n)) return null;
  if ("d" in k || "p" in k || "q" in k || "dp" in k || "dq" in k || "qi" in k) return null;
  return { kty: "RSA", n: k.n, e: "AQAB", alg: "RSA-OAEP-256", ext: true, key_ops: ["encrypt"] };
}

async function coffre() {
  const { data } = await db.from("copilote_coffre").select("sel,jeton_hash").eq("id", 1).maybeSingle();
  return data as { sel: string; jeton_hash: string } | null;
}

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("origin") ?? "";
  const cors = { "Access-Control-Allow-Origin": ORIGINS.includes(origin) ? origin : ORIGINS[0], "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };
  const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { ...cors, "content-type": "application/json" } });
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "method" }, 405);
  if (+(req.headers.get("content-length") ?? 0) > 64 * 1024) return json({ error: "too_big" }, 413);
  const ip = ipOf(req);
  try {
    if (!(await allow("depot:ip:" + ip, 300, 3600))) return json({ error: "rate" }, 429);
    const b = await req.json();
    const c = await coffre();
    if (!c) return json({ error: "pas_init" }, 404);
    if (!okTok(b.jeton)) return json({ error: "bad_request" }, 400);
    // mêmes compteurs d'échecs que la mémoire : deviner la phrase ici ou là-bas, c'est le même plafond
    if ((await bloque("mem:fail:" + ip, 10)) || ((await bloque("mem:fail:tous", 60)) && !(await connue(ip)))) return json({ error: "rate" }, 429);
    if (!same(await sha(b.jeton), c.jeton_hash)) {
      await allow("mem:fail:" + ip, 10, 3600); await allow("mem:fail:tous", 60, 3600);
      return json({ error: "phrase" }, 403);
    }
    retenir(ip);

    if (b.action === "cle") {
      const jwk = pubJwk(b.jwk);
      if (!okKid(b.kid) || !jwk) return json({ error: "bad_request" }, 400);
      const { error } = await db.from("copilote_depot_cle").upsert({ kid: b.kid, jwk }, { onConflict: "kid" });
      if (error) return json({ error: "db" }, 500);
      return json({ ok: true });
    }

    if (b.action === "liste") {
      const kids = (Array.isArray(b.kids) ? b.kids : []).filter(okKid).slice(0, 5);
      if (!kids.length) return json({ ok: true, rows: [], plus: false });
      const { data, error } = await db.from("copilote_depot").select("id,kid,subject,rev,env").in("kid", kids).order("cree", { ascending: true }).limit(MAX_LIST);
      if (error) return json({ error: "db" }, 500);
      const rows = []; let n = 0;
      for (const r of data ?? []) { n += (r.env ?? "").length; if (rows.length && n > MAX_OCTETS) break; rows.push(r); }
      return json({ ok: true, rows, plus: rows.length < (data ?? []).length || (data ?? []).length === MAX_LIST });
    }

    if (b.action === "supprimer") {
      const ids = (Array.isArray(b.ids) ? b.ids : []).filter(okId).slice(0, MAX_IDS);
      if (!ids.length) return json({ ok: true, n: 0 });
      const { error } = await db.from("copilote_depot").delete().in("id", ids);
      if (error) return json({ error: "db" }, 500);
      return json({ ok: true, n: ids.length });
    }

    return json({ error: "action" }, 400);
  } catch (_e) {
    return json({ error: "server" }, 500);
  }
});

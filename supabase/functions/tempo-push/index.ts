import "jsr:@supabase/functions-js/edge-runtime.d.ts";

// tempo-push : les notifications de la version web (PWA) sont retirées (lot 41, 29/11/2026).
// Dans l'appli Android, les rappels sont des notifications programmées dans le téléphone.
// La fonction ne fait plus rien et ne contacte plus personne : elle répond « parti » à tout.
const ORIGINS = ["https://r4c4st.github.io", "https://localhost", "http://localhost", "capacitor://localhost"];

Deno.serve((req: Request) => {
  const origin = req.headers.get("origin") ?? "";
  const cors = { "Access-Control-Allow-Origin": ORIGINS.includes(origin) ? origin : ORIGINS[0], "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  return new Response(JSON.stringify({ error: "retire" }), { status: 410, headers: { ...cors, "content-type": "application/json" } });
});

Test local du relais copilote-direct (lot 97), sans Mistral ni Supabase :
  sed '1d' supabase/functions/copilote-direct/index.ts | sed 's/^Deno.serve((req: Request) => {/Deno.serve({ port: 9912 }, (req: Request) => {/' > /tmp/relais.ts
  deno run -A outils/tests/relais/faux_mistral.ts &
  MISTRAL_RT_URL=ws://127.0.0.1:9911/v1/audio/transcriptions/realtime deno run -A /tmp/relais.ts &
  deno run -A outils/tests/relais/client.ts
Attendu : ["pret","tour:start","d:Ajoute du pain","d: à la liste.","tour:eager_end","tour:end","fin:Ajoute du pain à la liste.:0.5"]

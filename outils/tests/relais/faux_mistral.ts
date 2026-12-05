// faux Mistral temps réel : exige l'en-tête Authorization, renvoie des deltas et des tours
Deno.serve({ port: 9911, onListen: () => console.log("faux pret") }, (req) => {
  const auth = req.headers.get("authorization") || "";
  if (auth !== "Bearer cle_de_test_1234567890") return new Response("no", { status: 401 });
  const u = new URL(req.url); if (u.searchParams.get("model") !== "voxtral-mini-transcribe-realtime-3") return new Response("model", { status: 400 });
  const { socket, response } = Deno.upgradeWebSocket(req);
  let session: any = null, octets = 0, n = 0;
  socket.onmessage = (e) => {
    const m = JSON.parse(e.data as string);
    if (m.type === "session.update") { session = m.session; socket.send(JSON.stringify({ type: "session.updated", session })); }
    if (m.type === "input_audio.append") {
      if (!session) { socket.send(JSON.stringify({ type: "error", error: { message: "append avant update" } })); return; }
      octets += atob(m.audio).length; n++;
      if (n === 1) socket.send(JSON.stringify({ type: "turn.start", time_s: 0 }));
      if (n === 2) socket.send(JSON.stringify({ type: "transcription.text.delta", text: "Ajoute du pain" }));
      if (n === 3) { socket.send(JSON.stringify({ type: "transcription.text.delta", text: " à la liste." })); socket.send(JSON.stringify({ type: "turn.eager_end", time_s: 1.2 })); }
      if (n === 4) socket.send(JSON.stringify({ type: "turn.end", time_s: 1.7, end_reason: "threshold" }));
    }
    if (m.type === "input_audio.end") socket.send(JSON.stringify({ type: "transcription.done", text: "Ajoute du pain à la liste.", usage: { prompt_audio_seconds: octets / 32000 }, extra: "x".repeat(70000), bias: session.context_bias, lang: session.language, td: session.turn_detection, sr: session.audio_format.sample_rate }));
  };
  return response;
});

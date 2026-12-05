const ws = new WebSocket("ws://127.0.0.1:9912/", { headers: { origin: "https://r4c4st.github.io" } } as any);
ws.binaryType = "arraybuffer";
const ev: any[] = [];
ws.onopen = () => {
  ws.send(JSON.stringify({ type: "start", key: "cle_de_test_1234567890", bias: ["Nestor", "Serris"], delay: 480 }));
  for (let i = 0; i < 5; i++) ws.send(new Int16Array(1600).buffer);   // 5 × 100 ms
  setTimeout(() => ws.send(JSON.stringify({ type: "fin" })), 300);
};
ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.t === "fin") m.x = m.x.slice(0, 40); ev.push(m); };
ws.onclose = () => { console.log(JSON.stringify(ev.map(m => m.t === "d" ? "d:" + m.x : m.t === "tour" ? "tour:" + m.e : m.t === "fin" ? `fin:${m.x}:${m.sec}` : m.t + (m.e ? ":" + m.e : "")))); Deno.exit(0); };
setTimeout(() => { console.log("délai", JSON.stringify(ev)); Deno.exit(1); }, 8000);

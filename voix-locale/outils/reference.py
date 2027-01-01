"""Voix de référence : le paquet pocket-tts de Kyutai (PyTorch). Écrit les WAV et les temps."""
import sys, time, resource, os
import numpy, scipy.io.wavfile, torch
from pocket_tts import TTSModel
torch.backends.mkldnn.enabled = False  # oneDNN plante sur arm64

phrases = open(sys.argv[1], encoding="utf-8").read().split("\n")
phrases = [p for p in phrases if p]
sortie = sys.argv[2]
os.makedirs(sortie, exist_ok=True)
torch.manual_seed(42)
t = time.monotonic()
temperature = float(sys.argv[3]) if len(sys.argv) > 3 else None
nom = "reference" if temperature is None else "reference-t0"
modele = TTSModel.load_model(language="french", temp=temperature)
etat = modele.get_state_for_audio_prompt("estelle")
print(f"MESURE {nom} charge={time.monotonic() - t:.2f}s")
for n, phrase in enumerate(phrases, 1):
    t = time.monotonic()
    premier, morceaux = None, []
    for m in modele.generate_audio_stream(etat, phrase):
        premier = premier or time.monotonic() - t
        morceaux.append(m)
    calcul = time.monotonic() - t
    son = torch.cat(morceaux).numpy()
    duree = len(son) / modele.sample_rate
    print(f"MESURE {nom} phrase={n} premier={premier * 1000:.0f}ms duree={duree:.2f}s calcul={calcul:.2f}s vitesse={duree / calcul:.2f}x")
    scipy.io.wavfile.write(f"{sortie}/{nom}-{n}.wav", modele.sample_rate, (numpy.clip(son, -1, 1) * 32767).astype(numpy.int16))
print(f"MESURE {nom} memoire={resource.getrusage(resource.RUSAGE_SELF).ru_maxrss // 1024}Mo")

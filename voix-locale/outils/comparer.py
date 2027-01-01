"""Compare les WAV du moteur à ceux de la référence : durées, transcription, écart à température 0.
Écrit le rapport (Markdown) et les MP3 : comparer.py <dossier_wav> <phrases> <dossier_sortie>"""
import re, subprocess, sys, unicodedata
from pathlib import Path
import numpy, scipy.io.wavfile, scipy.signal
from faster_whisper import WhisperModel

son, phrases, sortie = Path(sys.argv[1]), [p for p in open(sys.argv[2], encoding="utf-8").read().splitlines() if p], Path(sys.argv[3])
sortie.mkdir(parents=True, exist_ok=True)
oreille = WhisperModel("medium", device="cpu", compute_type="int8")


def mots(texte):
    texte = unicodedata.normalize("NFC", texte.lower()).replace("’", "'")
    return re.findall(r"[^\W_]+", texte)


def erreurs(a, b):
    ligne = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        avant, ligne[0] = ligne[0], i
        for j, y in enumerate(b, 1):
            avant, ligne[j] = ligne[j], min(ligne[j] + 1, ligne[j - 1] + 1, avant + (x != y))
    return ligne[-1]


def lire(chemin):
    frequence, x = scipy.io.wavfile.read(chemin)
    return frequence, x.astype(numpy.float64) / 32768


def spectre(x):
    """Spectre moyen à long terme en dB : le timbre, quel que soit le déroulé de la phrase."""
    trames = numpy.lib.stride_tricks.sliding_window_view(x, 1024)[::256]
    trames = trames[numpy.sqrt((trames**2).mean(1)) > 0.01] * numpy.hanning(1024)
    p = (numpy.abs(numpy.fft.rfft(trames)) ** 2).mean(0)
    return 10 * numpy.log10(p[3:341] + 1e-12)  # 70 Hz à 8 kHz


lignes = ["| série | phrase | durée | mots faux | transcription |", "|---|---|---|---|---|"]
totaux = {}
for serie in ("reference", "moteur-int8", "moteur-f32"):
    for n, phrase in enumerate(phrases, 1):
        wav = son / f"{serie}-{n}.wav"
        _, x = lire(wav)
        # Le tableau et non le chemin : le décodeur de faster-whisper casse avec les PyAV récents.
        a16 = scipy.signal.resample_poly(x, 2, 3).astype(numpy.float32)
        segments, _ = oreille.transcribe(a16, language="fr", beam_size=5)
        texte = " ".join(s.text.strip() for s in segments)
        faux = erreurs(mots(phrase), mots(texte))
        t = totaux.setdefault(serie, [0, 0, 0.0])
        t[0] += faux; t[1] += len(mots(phrase)); t[2] += len(x) / 24000
        lignes.append(f"| {serie} | {n} | {len(x) / 24000:.2f} s | {faux} | {texte} |")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-b:a", "96k", sortie / f"{serie}-{n}.mp3"], check=True)
lignes += ["", "| série | mots faux / mots | durée totale |", "|---|---|---|"]
lignes += [f"| {s} | {f}/{m} | {d:.2f} s |" for s, (f, m, d) in totaux.items()]
lignes += ["", "Température 0 (sans bruit), moteur contre référence, échantillon par échantillon :", "",
           "| série | phrase | durées (réf. / moteur) | corrélation | rapport signal/écart |", "|---|---|---|---|---|"]
for serie in ("moteur-int8", "moteur-f32"):
    for n in range(1, len(phrases) + 1):
        _, a = lire(son / f"reference-t0-{n}.wav")
        _, b = lire(son / f"{serie}-t0-{n}.wav")
        m = min(len(a), len(b))
        c = float(numpy.corrcoef(a[:m], b[:m])[0, 1])
        snr = 10 * numpy.log10((a[:m] ** 2).sum() / max(((a[:m] - b[:m]) ** 2).sum(), 1e-12))
        lignes.append(f"| {serie} | {n} | {len(a) / 24000:.2f} / {len(b) / 24000:.2f} s | {c:.4f} | {snr:.1f} dB |")
lignes += ["", "Timbre (écart moyen du spectre à long terme à la référence, dB) :", ""]
ref = numpy.mean([spectre(lire(son / f"reference-{n}.wav")[1]) for n in range(1, len(phrases) + 1)], axis=0)
for serie in ("reference-t0", "moteur-int8", "moteur-f32"):
    s = numpy.mean([spectre(lire(son / f"{serie}-{n}.wav")[1]) for n in range(1, len(phrases) + 1)], axis=0)
    lignes.append(f"- {serie} : {numpy.abs(s - ref).mean():.2f}")
(sortie / "rapport.md").write_text("\n".join(lignes) + "\n", encoding="utf-8")
print("\n".join(lignes))

#!/usr/bin/env python3
"""Écrit src/CARTE.md : chaque morceau de src/, sa taille, et les titres de sections qu'il contient.
À lire AVANT d'ouvrir un morceau : c'est le sommaire du code de Nestor."""
import re, pathlib
RACINE = pathlib.Path(__file__).resolve().parent.parent
SRC = RACINE / "src"
ordre = [l.strip() for l in (SRC / "ordre.txt").read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")]
out = ["# Carte du code de Nestor (fabriquée par outils/carte.py, ne pas modifier)", "",
       "index.html = ces morceaux mis bout à bout, dans cet ordre (src/ordre.txt).", ""]
def propre(t):
    t = re.sub(r"^\s*/\*|\*/\s*$", "", t)
    t = re.sub(r"[=\-]{3,}", "", t).strip(" ·:—")
    return (t[:90] + "…") if len(t) > 90 else t
for p in ordre:
    lignes = (SRC / p).read_text(encoding="utf-8").split("\n")
    titres = []
    for i, l in enumerate(lignes):
        if re.match(r"/\* ?(={3,}|-{5,})", l):
            t = propre(l)
            if not t and i + 1 < len(lignes): t = propre(lignes[i + 1])
            if t: titres.append(f"{i+1}: {t}")
    out.append(f"## {p} ({len(lignes)} l.)")
    out += [f"- {t}" for t in titres]
    out.append("")
(SRC / "CARTE.md").write_text("\n".join(out), encoding="utf-8")
print("src/CARTE.md à jour")

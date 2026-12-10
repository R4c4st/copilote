#!/usr/bin/env python3
"""Fabrique index.html à partir des morceaux de src/ (ordre donné par src/ordre.txt).

index.html est un fichier FABRIQUÉ : on ne le modifie jamais à la main, on modifie src/.
  python3 outils/assembler.py            → réécrit index.html
  python3 outils/assembler.py --verifier → échoue si index.html ne correspond pas à src/
L'appli Android télécharge index.html tel quel : il doit rester un seul fichier.
"""
import sys, pathlib
RACINE = pathlib.Path(__file__).resolve().parent.parent
SRC = RACINE / "src"
ordre = [l.strip() for l in (SRC / "ordre.txt").read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")]
manque = [p for p in ordre if not (SRC / p).is_file()]
if manque: sys.exit("morceaux introuvables : " + ", ".join(manque))
page = "".join((SRC / p).read_text(encoding="utf-8") for p in ordre)
cible = RACINE / "index.html"
if "--verifier" in sys.argv:
    if cible.read_text(encoding="utf-8") != page:
        sys.exit("index.html ne correspond pas à src/ : lance python3 outils/assembler.py (et ne modifie jamais index.html à la main)")
    print("index.html à jour")
else:
    if not cible.exists() or cible.read_text(encoding="utf-8") != page:
        cible.write_text(page, encoding="utf-8"); print(f"index.html refait ({len(ordre)} morceaux)")

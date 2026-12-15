#!/usr/bin/env python3
"""Vérifie qu'aucun mot de la liste privée n'apparaît dans les fichiers suivis par git (index.html compris).
Liste : variable NESTOR_MOTS_INTERDITS (un mot par ligne ou séparés par des virgules), sinon ~/.nestor-mots-interdits.
Comparaison sans casse ni accents, mot entier. Affiche fichier:ligne et le mot masqué, jamais en clair. Code 1 si trouvaille."""
import os, re, subprocess, sys, unicodedata

def plat(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if unicodedata.category(c) != "Mn")

racine = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
brut = os.environ.get("NESTOR_MOTS_INTERDITS")
if brut is None:
    f = os.path.expanduser("~/.nestor-mots-interdits")
    brut = open(f, encoding="utf-8").read() if os.path.exists(f) else ""
mots = sorted({plat(m.strip()) for m in re.split(r"[\n,]", brut) if m.strip()}, key=len, reverse=True)
if not mots:
    print("liste de mots interdits absente : vérification sautée")
    sys.exit(0)
rx = re.compile(r"(?<!\w)(" + "|".join(re.escape(m) for m in mots) + r")(?!\w)")
fichiers = subprocess.run(["git", "ls-files", "-z"], cwd=racine, capture_output=True).stdout.decode().split("\0")
n = 0
for fic in filter(None, fichiers):
    if fic.endswith(".enc"):
        continue
    try:
        data = open(os.path.join(racine, fic), "rb").read()
    except OSError:
        continue
    if b"\0" in data[:8000]:
        continue
    for i, ligne in enumerate(data.decode("utf-8", "replace").split("\n"), 1):
        for m in rx.finditer(plat(ligne)):
            mot = m.group(1)
            print("%s:%d : %s" % (fic, i, mot[0] + "*" * (len(mot) - 1)))
            n += 1
print("mots interdits : %d trouvaille(s)" % n if n else "mots interdits : rien trouvé")
sys.exit(1 if n else 0)

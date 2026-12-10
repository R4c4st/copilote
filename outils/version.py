#!/usr/bin/env python3
"""Passe Nestor au numéro de version suivant, partout où il est écrit, puis refait index.html.
  python3 outils/version.py        → build + 1
  python3 outils/version.py 175    → build = 175
Endroits : version.json, sw.js (nom du cache), src/page/corps.html (NESTOR_BUILD), src/js/01-… (TEMPO_BUILD)."""
import json, re, sys, pathlib, subprocess
R = pathlib.Path(__file__).resolve().parent.parent
v = json.loads((R / "version.json").read_text())
n = int(sys.argv[1]) if len(sys.argv) > 1 else v["build"] + 1
def sub(path, pat, rep):
    p = R / path; t = p.read_text(encoding="utf-8"); t2, k = re.subn(pat, rep, t, count=1)
    if k != 1: sys.exit(f"numéro introuvable dans {path}")
    p.write_text(t2, encoding="utf-8")
sub("version.json", r'"build":\s*\d+', f'"build": {n}')
sub("sw.js", r'copilote-v\d+-\d+', f'copilote-v{n}-1')
sub("src/page/corps.html", r'window\.NESTOR_BUILD = \d+;', f'window.NESTOR_BUILD = {n};')
js = next((R / "src/js").glob("01-*.js"))
sub(str(js.relative_to(R)), r'const TEMPO_BUILD = \d+;', f'const TEMPO_BUILD = {n};')
subprocess.run([sys.executable, str(R / "outils/assembler.py")], check=True)
print(f"Nestor passe en build {n}")

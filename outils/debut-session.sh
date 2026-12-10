#!/bin/sh
# Lancé au début de chaque session Claude Code : installe graphify si besoin et construit le graphe du code
# en arrière-plan (≈ 1 min, sans IA, sans token). Le graphe atterrit dans graphify-out/ (non versionné).
cd "${CLAUDE_PROJECT_DIR:-$(dirname "$0")/..}" || exit 0
( command -v graphify >/dev/null 2>&1 || pip install -q --break-system-packages graphifyy >/dev/null 2>&1 || pip install -q graphifyy >/dev/null 2>&1
  graphify update . >/dev/null 2>&1 ) >/dev/null 2>&1 &
exit 0

#!/bin/sh
# Lancé par Claude Code après chaque modification de fichier (voir .claude/settings.json).
# Refait index.html et la carte si src/ a bougé, et met le graphe à jour en arrière-plan. Ne coûte aucun token.
cd "${CLAUDE_PROJECT_DIR:-$(dirname "$0")/..}" || exit 0
python3 outils/assembler.py >/dev/null && python3 outils/carte.py >/dev/null
command -v graphify >/dev/null 2>&1 && (graphify update . >/dev/null 2>&1 &)
exit 0

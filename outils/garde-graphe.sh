#!/bin/sh
# Rappel graphify avant une recherche ou une lecture (sans effet si graphify n'est pas encore installé).
command -v graphify >/dev/null 2>&1 && [ -f "${CLAUDE_PROJECT_DIR:-.}/graphify-out/graph.json" ] && exec graphify hook-guard "$1"
cat >/dev/null; exit 0

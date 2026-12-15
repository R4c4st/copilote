#!/bin/sh
# Lancé au début de chaque session Claude Code : installe graphify et token-savior si besoin, puis indexe le code
# en arrière-plan (≈ 1 min, sans IA, sans token). Index dans graphify-out/ et .token-savior-cache.json (non versionnés).
cd "${CLAUDE_PROJECT_DIR:-$(dirname "$0")/..}" || exit 0
D="$PWD"
( for p in graphify:graphifyy==0.9.130 ts:token-savior-recall==4.24.0; do
    command -v "${p%%:*}" >/dev/null 2>&1 || pip install -q --break-system-packages "${p#*:}" >/dev/null 2>&1 || pip install -q "${p#*:}" >/dev/null 2>&1
  done
  WORKSPACE_ROOTS="$D" ts --no-daemon use "$D" >/dev/null 2>&1
  graphify update . >/dev/null 2>&1 ) >/dev/null 2>&1 &
exit 0

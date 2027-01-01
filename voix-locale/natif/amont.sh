#!/bin/sh
# Récupère le port Rust officiel (Kyutai, MIT), à un commit fixe, dans `amont/` (non versionné).
set -e
cd "$(dirname "$0")"
COMMIT=04646ed0edc57442c3b5bb1d3465c4b8e9e31d17
[ "$(git -C amont rev-parse HEAD 2>/dev/null)" = "$COMMIT" ] && exit 0
rm -rf amont
git init -q amont
git -C amont fetch -q --depth 1 https://github.com/kyutai-labs/pocket-tts.git "$COMMIT"
git -C amont checkout -q FETCH_HEAD

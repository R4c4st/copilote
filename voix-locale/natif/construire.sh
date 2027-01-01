#!/bin/sh
# Fabrique libvoixlocale.so : arm64 pour le téléphone, x86_64 pour l'émulateur (essais seulement),
# et pour la machine locale (tests JVM). Demande cargo et cargo-ndk, et ANDROID_NDK_HOME.
#   construire.sh [livraison|android|hote|tout]    livraison : arm64 seul
set -e
cd "$(dirname "$0")"
sh amont.sh
quoi=${1:-tout}
if [ "$quoi" = hote ] || [ "$quoi" = tout ]; then
  cargo build --release --locked
fi
if [ "$quoi" != hote ]; then
  export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
  cargo ndk -t arm64-v8a -P 31 -o ../src/main/jniLibs build --release --locked
  if [ "$quoi" != livraison ]; then
    cargo ndk -t x86_64 -P 31 -o ../src/debug/jniLibs build --release --locked
  fi
fi

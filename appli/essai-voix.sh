#!/usr/bin/env bash
# La voix d'Estelle sur la version release, minifiée puis telle que livrée : téléchargement demandé dans les
# réglages, essai, mémoire rendue en arrière-plan. Demande les deux APK signés en débogage, dans essai/.
set -u
dossier=appli/build/captures/emulateur
mkdir -p "$dossier"
p=fr.rc4st.assistant
faux=0
echec() { echo "KO voix : $1" | tee -a journal.log; faux=1; }

capturer() { adb exec-out screencap -p > "$dossier/$1.png"; }
vue() { # L'arbre de l'écran, un nœud par ligne.
  adb shell rm -f /sdcard/vue.xml
  adb shell uiautomator dump /sdcard/vue.xml >/dev/null 2>&1
  adb shell cat /sdcard/vue.xml 2>/dev/null | tr '>' '\n'
}
milieu() { # texte : le centre de ce qui porte exactement ce texte
  vue | grep -E "(text|content-desc)=\"$1\"" | head -1 |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
    awk '{ print int(($1+$3)/2), int(($2+$4)/2) }'
}
toucher() { # texte : fait défiler jusqu'à le trouver, puis le touche
  for _ in $(seq 10); do
    xy=$(milieu "$1")
    if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; return 0; fi
    adb shell input swipe 540 1700 540 900 300
    sleep 1
  done
  echec "« $1 » introuvable"
  return 1
}
attendre() { # motif du journal, secondes
  for _ in $(seq "$2"); do
    adb logcat -d -s voix:* | grep -q "$1" && return 0
    sleep 1
  done
  return 1
}
memoire() { adb shell dumpsys meminfo "$p" | grep -m1 -E "TOTAL PSS:|TOTAL " | awk '{ for (i=1;i<=NF;i++) if ($i ~ /^[0-9]+$/) { print int($i/1024); exit } }'; }

reglages() {
  adb shell am start -S -W -n "$p/.MainActivity" >/dev/null
  sleep 8
  toucher "ma journée" && toucher "Réglages" && toucher "Voix"
}

essayer() { # version
  adb logcat -c
  toucher "Essayer" || return
  if attendre "premier son en" 60; then
    adb logcat -d -s voix:* | grep -E "chargée en|premier son en" | sed "s/.*voix *: /MESURE voix ($1) : /" | tee -a journal.log
    echo "MESURE voix ($1) : $(memoire) Mo avec le modèle" | tee -a journal.log
  else
    echec "aucun son avec la version $1 : $(adb logcat -d -s voix:* AndroidRuntime:E | tail -8)"
  fi
  capturer "voix-$1"
  sleep 6
  adb logcat -c
  adb shell input keyevent KEYCODE_HOME
  sleep 2
  adb shell am send-trim-memory "$p" BACKGROUND 2>/dev/null
  if attendre "mémoire rendue" 150; then
    sleep 2
    echo "MESURE voix ($1) : $(memoire) Mo après libération en arrière-plan" | tee -a journal.log
  else
    echec "la mémoire n'est pas rendue en arrière-plan ($1)"
  fi
}

verifier_plantage() {
  adb logcat -d > voix.log
  grep -qE "FATAL EXCEPTION|ANR in $p|Fatal signal|UnsatisfiedLinkError|NoSuchMethodError" voix.log &&
    echec "plantage ($1) : $(grep -A8 -E 'FATAL EXCEPTION|ANR in|Fatal signal|Error:' voix.log | head -20)"
}

# La version de mise au point est installée : on repart de zéro.
adb uninstall "$p" >/dev/null 2>&1
adb logcat -G 8M

adb install -r -g essai/minifiee.apk || { echec "installation"; exit 1; }
adb logcat -c
if reglages; then
  capturer voix-avant
  toucher "Télécharger"
  if [ -n "$(milieu 'Pas de Wi-Fi. Ce qui est reçu est gardé.')" ]; then
    echo "MESURE voix : réseau de l'émulateur compté comme mobile" | tee -a journal.log
    toucher "En Wi-Fi seulement" && toucher "Télécharger"
  fi
  debut=$SECONDS
  capturer voix-en-route
  for _ in $(seq 60); do
    [ -n "$(milieu Essayer)" ] && break
    adb shell input swipe 540 1700 540 900 300
    sleep 3
  done
  echo "MESURE voix : voix prête à l'écran après environ $((SECONDS - debut)) s" | tee -a journal.log
  essayer minifiee
fi
verifier_plantage minifiee

adb install -r -g essai/release.apk || { echec "mise à jour"; exit 1; }
adb logcat -c
reglages && essayer release
verifier_plantage release

exit $faux

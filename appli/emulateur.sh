#!/usr/bin/env bash
# Sur l'émulateur : de vraies captures de chaque état, et un journal sans erreur GL ni plantage.
set -u
dossier=appli/build/captures/emulateur
mkdir -p "$dossier"
p=fr.rc4st.assistant
echec() { echo "KO émulateur : $1" | tee -a journal.log; faux=1; }
faux=0

adb install -r -g appli/build/outputs/apk/debug/appli-debug.apk || { echec "installation"; exit 1; }
adb logcat -G 8M
adb logcat -c

capturer() { adb exec-out screencap -p > "$dossier/$1.png"; }
demo() { # nom état [attente]
  adb shell am start -S -W -n "$p/.demo.DemoActivity" --es etat "$2" >/dev/null
  sleep "${3:-9}"
  capturer "$1"
}

adb shell settings put global window_animation_scale 1
for e in veille ecoute analyse reponse question carte journee reglages; do demo "$e" "$e"; done
demo veille-mouvement veille 20

# Petit écran, grand texte.
adb shell wm size 720x1480
adb shell wm density 320
adb shell settings put system font_scale 1.3
for e in veille ecoute question carte journee; do demo "petit-$e" "$e"; done
adb shell wm size reset
adb shell wm density reset
adb shell settings put system font_scale 1.0

# Quitter puis revenir : le contexte repart.
demo avant-fond veille 6
adb shell input keyevent KEYCODE_HOME
sleep 4
adb shell am start -W -n "$p/.demo.DemoActivity" >/dev/null
sleep 6
capturer retour-du-fond

# Économie d'énergie : image fixe.
adb shell cmd battery unplug
adb shell settings put global low_power 1
demo economie veille 8
adb shell settings put global low_power 0
adb shell cmd battery reset

# La vraie application : accueil vide, puis le micro touché.
adb shell am start -S -W -n "$p/.MainActivity" >/dev/null
sleep 10
capturer reel-accueil
adb shell uiautomator dump /sdcard/vue.xml >/dev/null
xy=$(adb shell cat /sdcard/vue.xml | tr '>' '\n' | grep 'content-desc="Parler"' | head -1 |
  sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
  awk '{ print int(($1+$3)/2), int(($2+$4)/2) }')
if [ -n "$xy" ]; then
  adb shell input tap $xy
  sleep 2
  capturer reel-micro
else
  echec "le micro n'est pas annoncé sur l'accueil"
fi
adb shell am start -S -W -n "$p/.MainActivity" >/dev/null
sleep 3

adb logcat -d > emulateur.log
grep -E " Rendu *:" emulateur.log | head -200 > "$dossier/rendu.txt"
grep -E "MESURE" emulateur.log | sed 's/.* Rendu *: //' | tee -a journal.log
grep -E "GL prêt" emulateur.log | sed 's/.* Rendu *: //' | head -1 | tee -a journal.log
grep -q "GL prêt" emulateur.log || echec "OpenGL n'a jamais démarré"
grep -qE "erreur GL|repli sans OpenGL" emulateur.log && echec "$(grep -E 'erreur GL|repli sans OpenGL' emulateur.log | head -3)"
grep -qE "FATAL EXCEPTION|ANR in $p" emulateur.log && echec "plantage : $(grep -A6 -E 'FATAL EXCEPTION|ANR in' emulateur.log | head -12)"

python3 -m pip install -q pillow 2>/dev/null
python3 - "$dossier" <<'PY' | tee -a journal.log
import glob, sys
from PIL import Image
for f in sorted(glob.glob(sys.argv[1] + "/*.png")):
    try:
        image = Image.open(f).convert("RGB")
    except Exception:
        print("KO capture illisible :", f)
        continue
    w, h = image.size
    # Le milieu de l'écran, là où vit la constellation.
    milieu = image.crop((0, h // 5, w, h * 7 // 10)).resize((180, 300))
    allumes = sum(1 for c in milieu.getdata() if max(c) > 40)
    nom = f.rsplit("/", 1)[1]
    plein = nom.startswith(("journee", "reglages", "petit-journee", "reel-"))
    print(("KO image vide" if allumes < (40 if plein else 600) else "image"), nom, allumes)
PY
grep -q "^KO " journal.log && faux=1
exit $faux

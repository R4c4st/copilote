#!/usr/bin/env bash
# Sur l'émulateur : de vraies captures de chaque état, et un journal sans plantage.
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
for e in veille ecoute analyse reponse question carte journee reglages parle parle-muet previent dort question-heure cerveau connecteurs carnet; do demo "$e" "$e"; done

# Lire un widget sans l'afficher : le texte doit revenir, et Alma ne doit pas se lire elle-même.
adb shell appwidget grantbind --package "$p" --user 0
adb shell am start -S -W -n "$p/.demo.DemoActivity" --es etat widget >/dev/null
sleep 15
lu=$(adb logcat -d -s essai | grep "widget lie=" | tail -1)
echo "MESURE $lu" | tee -a journal.log
echo "$lu" | grep -q "lie=true lu=\[.*Pleine mer.*\] refuse=true" || echec "lecture du widget : $lu"
# Une étoile en train de naître.
demo note note 7
demo veille-mouvement veille 20
adb shell dumpsys gfxinfo "$p" | grep -E "Total frames|Janky frames:|50th percentile|90th percentile|99th percentile" |
  head -5 | sed 's/^/MESURE /' | tee -a journal.log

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

# Le panneau, avec un doigt qui tremble : « input tap » ne bouge pas et ne voit pas ce défaut.
doigt() { adb shell input swipe "$1" "$2" $(($1 + 3)) $(($2 + 2)) 110; sleep 2; }
milieu() { # texte : le centre de ce qui porte exactement ce texte
  adb shell rm -f /sdcard/vue.xml
  adb shell uiautomator dump /sdcard/vue.xml >/dev/null 2>&1
  adb shell cat /sdcard/vue.xml 2>/dev/null | tr '>' '\n' | grep -E "(text|content-desc)=\"$1\"" | head -1 |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
    awk '{ print int(($1+$3)/2), int(($2+$4)/2) }'
}
toucher() { xy=$(milieu "$1"); if [ -n "$xy" ]; then doigt $xy; else echec "panneau : « $1 » introuvable"; fi; }
dit() { adb logcat -d -s essai | grep -c " essai *: $1"; }
attendu() { [ "$(dit "$1")" -ge 1 ] && echo "MESURE panneau : $2" | tee -a journal.log || echec "panneau : $2, non"; }

demo panneau-ferme panneau 8
adb logcat -c
doigt 60 1500
doigt 1020 1300
[ "$(dit parler)" = 0 ] && echo "MESURE panneau : la grille ne déclenche rien" | tee -a journal.log || echec "la grille ouvre l'écoute"
toucher "Parler à Alma"
attendu parler "son visage ouvre l'écoute"
# Un glissement lent, photographié en route.
adb shell input swipe 540 1900 540 1200 5000 &
sleep 2.5
capturer panneau-mi-course
wait
sleep 2
adb shell am start -S -W -n "$p/.demo.DemoActivity" --es etat panneau >/dev/null
sleep 8
adb logcat -c
# Un petit coup vif depuis la moitié basse.
adb shell input swipe 540 1600 555 1350 70
sleep 3
attendu "tiroir true" "un coup vif l'ouvre"
capturer panneau-ouvert
toucher "Rappeler Camille"
capturer panneau-ligne
toucher "Fait"
attendu "geste Fait" "le bouton Fait répond"
capturer panneau-annuler
toucher "Fermer"
attendu "tiroir false" "Fermer le ferme"
# La ligne à écrire, le clavier levé.
adb shell input swipe 540 1600 555 1350 70
sleep 3
toucher "Ajouter une chose"
sleep 2
capturer panneau-clavier
adb logcat -d > panneau.log
grep -qE "FATAL EXCEPTION" panneau.log && echec "plantage du panneau : $(grep -A8 'FATAL EXCEPTION' panneau.log | head -14)"

# La vraie application : accueil vide, puis le micro touché.
adb shell am start -S -W -n "$p/.MainActivity" >/dev/null
sleep 10
capturer reel-accueil
adb shell uiautomator dump /sdcard/vue.xml >/dev/null
xy=$(adb shell cat /sdcard/vue.xml | tr '>' '\n' | grep 'content-desc="Parler à Alma"' | head -1 |
  sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
  awk '{ print int(($1+$3)/2), int(($2+$4)/2) }')
if [ -n "$xy" ]; then
  doigt $xy
  capturer reel-micro
else
  echec "le visage n'est pas annoncé sur l'accueil"
fi
adb shell am start -S -W -n "$p/.MainActivity" >/dev/null
sleep 3

# L'icône, dans la liste des applications.
adb shell input keyevent KEYCODE_HOME
sleep 3
read -r l h <<< "$(adb shell wm size | tail -1 | sed 's/.*: //' | tr 'x' ' ' | tr -d '\r')"
adb shell input swipe $((l / 2)) $((h * 4 / 5)) $((l / 2)) $((h / 5)) 300
sleep 3
capturer reel-applications

adb logcat -d > emulateur.log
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
    # Le milieu de l'écran, là où vit le visage.
    milieu = image.crop((0, h // 5, w, h * 7 // 10)).resize((180, 300))
    allumes = sum(1 for c in milieu.getdata() if max(c) > 40)
    nom = f.rsplit("/", 1)[1]
    plein = nom.startswith(("journee", "reglages", "cerveau", "petit-journee", "reel-", "panneau-"))
    seuil = 30 if nom.startswith("dort") else 40 if plein else 150
    print(("KO image vide" if allumes < seuil else "image"), nom, allumes)
PY
grep -q "^KO " journal.log && faux=1
exit $faux

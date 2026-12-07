#!/usr/bin/env python3
"""Prototype · le brief du jour en VIDÉO pour l'Apple TV (voie B du lot F).

Image fixe (fond + texte du brief, rendez-vous, météo, trajet) + piste audio (voix du brief, ou silence),
encodée en H.264 / AAC, 1080p par défaut, lisible par l'Apple TV via media_player.play_media.
Seulement Python 3 (bibliothèque standard) et ffmpeg (avec le filtre drawtext). Rien n'est envoyé nulle part,
sauf si --ha est donné : lecture SEULE de sensor.nestor_brief, jeton pris dans la variable d'environnement HA_TOKEN
(jamais dans un fichier ni sur la ligne de commande).

Exemples :
  python3 brief-video.py --json brief.json --sortie brief.mp4
  HA_TOKEN=… python3 brief-video.py --ha http://192.168.1.50:8123 --voix voix.mp3 --sortie /media/nestor/brief.mp4
  python3 brief-video.py --exemple --sortie essai.mp4        (données factices, pour essayer)
"""
import argparse, json, os, subprocess, sys, tempfile, textwrap, urllib.request

EXEMPLE = {"state": "07:30", "attributes": {
    "texte": "Bonjour monsieur. Trois choses aujourd'hui, dont un rendez-vous à 11h. Rien d'urgent.",
    "date": "2026-12-08", "rdv": [{"h": "11:00", "t": "Dentiste"}, {"h": "14:00", "t": "Visite de chantier"}],
    "meteo": {"min": 2, "max": 8, "pluie": 40, "ciel": "nuageux"}, "trajet": {"vers": "Dentiste", "minutes": 18, "source": "estimation Nestor, sans trafic"},
    "mode": "les deux"}}
JOURS = ["lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche"]
MOIS = ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"]


def lire_ha(url, ent):
    tok = os.environ.get("HA_TOKEN", "")
    if not tok:
        sys.exit("HA_TOKEN absent (variable d'environnement)")
    rq = urllib.request.Request(url.rstrip("/") + "/api/states/" + ent, headers={"Authorization": "Bearer " + tok})
    with urllib.request.urlopen(rq, timeout=8) as r:
        return json.load(r)


def propre(s, n):
    # données venues de Home Assistant : du texte, rien d'autre (pas de caractères de contrôle, longueur bornée)
    return "".join(c if c.isprintable() else " " for c in str(s or ""))[:n]


def police():
    for f in ["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/TTF/DejaVuSans.ttf", "/System/Library/Fonts/Supplemental/Arial.ttf", "C:/Windows/Fonts/arial.ttf"]:
        if os.path.exists(f):
            return f
    sys.exit("aucune police trouvée : donnez --police chemin/vers/police.ttf")


def esc_chemin(p):
    return p.replace("\\", "/").replace(":", "\\:").replace("'", "\\'")


def main():
    a = argparse.ArgumentParser(description="Brief de Nestor → vidéo mp4 pour l'Apple TV")
    a.add_argument("--json"); a.add_argument("--ha"); a.add_argument("--entite", default="sensor.nestor_brief"); a.add_argument("--exemple", action="store_true")
    a.add_argument("--fond", help="image de fond (jpg)"); a.add_argument("--voix", help="mp3/wav de la voix du brief")
    a.add_argument("--duree", type=int, default=60, help="secondes si pas de voix (sinon la durée de la voix + 3 s)")
    a.add_argument("--hauteur", type=int, choices=[1080, 2160], default=1080); a.add_argument("--police"); a.add_argument("--sortie", required=True)
    o = a.parse_args()
    s = EXEMPLE if o.exemple else lire_ha(o.ha, o.entite) if o.ha else json.load(open(o.json, encoding="utf-8")) if o.json else sys.exit("--json, --ha ou --exemple")
    at = s.get("attributes", {})
    mode = at.get("mode", "texte")
    H = o.hauteur; W = H * 16 // 9; k = H / 1080
    fnt = esc_chemin(o.police or police())
    tmp = tempfile.mkdtemp(prefix="nestor-video-")

    def fichier(nom, txt):   # drawtext lit un fichier : aucun échappement du texte à gérer
        p = os.path.join(tmp, nom)
        open(p, "w", encoding="utf-8").write(txt)
        return esc_chemin(p)

    d = at.get("date", "")
    try:
        import datetime
        x = datetime.date.fromisoformat(d); entete = f"{JOURS[x.weekday()]} {x.day} {MOIS[x.month - 1]} · brief de {propre(s.get('state'), 5)}"
    except Exception:
        entete = "brief de " + propre(s.get("state"), 5)
    corps = "Brief lu à voix haute." if mode == "voix" else "\n".join(textwrap.wrap(propre(at.get("texte"), 1200), 52)[:12])
    rdv = "\n".join(propre(r.get("h"), 5) + "  " + propre(r.get("t"), 40) for r in (at.get("rdv") or [])[:5]) or "rien aujourd'hui"
    m = at.get("meteo") or {}
    meteo = f"{m.get('min')}° / {m.get('max')}°  {propre(m.get('ciel'), 30)}" + (f"  · pluie {m.get('pluie')} %" if m.get("pluie") is not None else "") if m else "météo absente"
    t = at.get("trajet") or {}
    trajet = f"vers {propre(t.get('vers'), 40)} : {t.get('minutes')} min\n({propre(t.get('source'), 40)})" if t.get("minutes") is not None else "trajet non disponible"

    def dt(nom, txt, x, y, taille, coul, ls=0):
        return f"drawtext=fontfile='{fnt}':textfile='{fichier(nom, txt)}':x={int(x * k)}:y={int(y * k)}:fontsize={int(taille * k)}:fontcolor={coul}:line_spacing={int(ls * k)}:expansion=none"

    filtres = [f"scale={W}:{H}:force_original_aspect_ratio=increase,crop={W}:{H},eq=brightness=-0.25" if o.fond else f"null",
               f"drawbox=x={int(80*k)}:y={int(80*k)}:w={int(560*k)}:h={int(920*k)}:color=0x0a1420@0.6:t=fill",
               f"drawbox=x={int(700*k)}:y={int(80*k)}:w={int(1140*k)}:h={int(920*k)}:color=0x0a1420@0.6:t=fill",
               dt("n.txt", "N.E.S.T.O.R.", 120, 120, 40, "0x2eb8c4"), dt("e.txt", entete, 120, 190, 30, "0x9fb3bd"),
               dt("mt.txt", "MÉTÉO", 120, 290, 24, "0x2eb8c4"), dt("m.txt", meteo, 120, 330, 32, "white"),
               dt("rt.txt", "RENDEZ-VOUS", 120, 440, 24, "0x2eb8c4"), dt("r.txt", rdv, 120, 480, 32, "0xd69e3a", 14),
               dt("tt.txt", "TRAJET", 120, 800, 24, "0x2eb8c4"), dt("t.txt", trajet, 120, 840, 24, "white", 10),
               dt("bt.txt", "BRIEF DU JOUR", 740, 120, 24, "0x2eb8c4"), dt("b.txt", corps, 740, 170, 38, "white", 18)]
    entree_img = ["-loop", "1", "-i", o.fond] if o.fond else ["-f", "lavfi", "-i", f"color=c=0x05080f:s={W}x{H}"]
    if o.voix and mode != "texte":
        entree_son = ["-i", o.voix]; duree = None
    else:
        entree_son = ["-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo"]; duree = o.duree
    cmd = ["ffmpeg", "-y", "-hide_banner", "-loglevel", "error"] + entree_img + entree_son + [
        "-filter_complex", "[0:v]" + ",".join(filtres) + ",format=yuv420p[v]", "-map", "[v]", "-map", "1:a",
        "-c:v", "libx264", "-profile:v", "high", "-level", "5.1" if H == 2160 else "4.1", "-preset", "veryfast", "-tune", "stillimage", "-r", "25", "-g", "250",
        "-c:a", "aac", "-b:a", "128k", "-ar", "48000", "-movflags", "+faststart"]
    cmd += ["-t", str(duree)] if duree else ["-shortest", "-af", "apad=pad_dur=3"]
    subprocess.run(cmd + [o.sortie], check=True)
    print("vidéo prête :", o.sortie)


if __name__ == "__main__":
    main()

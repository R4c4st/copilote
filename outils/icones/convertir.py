#!/usr/bin/env python3
"""Fabrique appli/src/main/assets/icones.bin : toute la collection Lucide en points, plus les 183 fiches françaises.

    python3 -I outils/icones/convertir.py CHEMIN/node_modules

Il faut lucide-static (1.98.0), cairosvg et Pillow. Les fiches (films.json) portent les dessins validés,
dont les 7 Phosphor et le golf : elles sont reprises telles quelles. Les autres icônes Lucide sont converties
comme elles, avec le même détail en ambre, et cherchées par leurs étiquettes anglaises (tags.json).
"""
import io, json, os, re, sys, zlib
import cairosvg
from PIL import Image

ICI = os.path.dirname(os.path.abspath(__file__))
SORTIE = os.path.join(ICI, '..', '..', 'appli', 'src', 'main', 'assets', 'icones.bin')
T = 25

# Le nom français de chaque fiche et son icône d'origine (« ph: » : Phosphor).
ORIGINES = '''Café=coffee Courses=shopping-cart Restaurant=utensils Nourriture=soup Voiture=car-front Colis=package
Maison=house Ampoule=lightbulb Réveil=alarm-clock Golf=ph:golf Calendrier=calendar-days E-mail=mail
Outils=wrench Serveur=server Vidéosurveillance=cctv Document=file-text Téléphone=phone Ordinateur=monitor
Médecin=stethoscope Pharmacie=cross École=school Football=ph:soccer-ball Cinéma=clapperboard Télévision=tv
Pluie=cloud-rain Neige=snowflake Soleil=sun Nuage=cloud Orage=cloud-lightning Fleur=flower-2
Chat=cat Chien=dog Question=circle-question-mark Amour=heart Rappel=bell-ring Médicament=pill
Dentiste=ph:tooth Hôpital=hospital Santé=heart-pulse Lunettes=glasses Enfants=baby Anniversaire=cake
Travail=briefcase Portable=laptop Réunion=users Rendez-vous=calendar-clock SMS=message-circle-more Imprimante=printer
Dossier=folder Wi-Fi=wifi Clé_USB=usb Sécurité=shield-check Checklist=circle-check Pizza=pizza
Burger=hamburger Pain=ph:bread Eau=droplet Cuisine=cooking-pot Bouteille=wine Lampe_salon=lamp
Chauffage=heater Lessive=washing-machine Vaisselle=utensils-crossed Ménage=brush-cleaning Lit=bed Poubelle=trash-2
Clés=key-round Vent=wind Arbre=tree-deciduous Bus=bus-front Train=train-front Avion=plane
Vélo=bike Carte_GPS=map-pin Essence=fuel Parking=circle-parking Marche=person-walking Tennis=tennis-ball
Course=person-running Musculation=dumbbell Natation=person-swimming Musique=music Jeux_vidéo=gamepad-2 Livre=book-open
Photo=camera Horloge=clock Argent=banknote Carte_bancaire=credit-card Cadeau=gift Merci=thumbs-up
Idée=sparkles Joyeux=smile Fatigué=moon-star Fantôme=ghost Lapin=rabbit Poisson=fish
Escargot=snail Papillon=ph:butterfly Robot=bot Croissant=croissant Pop-corn=popcorn Glace=ice-cream-cone
Banane=banana Œuf=egg Parapluie=umbrella Feu=flame Cactus=ph:cactus Fusée=rocket
Valise=luggage Alerte=triangle-alert Annulé=circle-x Balance=weight Bateau=sailboat Batterie=battery-medium
Boussole=compass Cadenas=lock Caméra=video Cardio=activity Casque_audio=headphones Chrono=timer
Cible=target Cloud=cloud-upload Douche=shower-head Drapeau=flag Étoile=star Info=info
Lecture=play Lune=moon Micro=mic Crayon=pencil Œil=eye Pause=pause
Pomme=apple Promo=tag Recharge=battery-charging Recherche=search Réglages=settings Robot_aspirateur=robot-vacuum
Sablier=hourglass Sac=shopping-bag Smartphone=smartphone Température=thermometer Thé=ph:tea-bag Ticket=receipt-euro
Trophée=trophy Réseau=network Routeur=router Prise_réseau=ethernet-port Câble=cable Badge=id-card
Porte=door-open Alarme=siren Chantier=hard-hat Perceuse=drill Marteau=hammer Électricité=zap
Prise=plug Camionnette=truck Usine=factory Immeuble=building-2 Contrat=file-pen-line Graphique=chart-column
Coiffeur=scissors Vaccin=syringe Brosse_à_dents=toothbrush Vétérinaire=paw-print Bière=beer Hôtel=hotel
Montagne=mountain Plage=tree-palm Billet=ticket Carte=map Vêtements=shirt Jardin=shovel
Rugby=rugby-ball Basket=basketball Fête=party-popper Diplôme=graduation-cap Banque=landmark Courrier=mailbox
Recyclage=recycle Balai=ph:broom Appel_manqué=phone-missed'''

# Les étiquettes anglaises de ce qui ne vient pas de Lucide.
PHOSPHOR = {
    'golf': 'golf;golf course;putt;green', 'soccer-ball': 'soccer;football;soccer ball', 'tooth': 'tooth;dentist;teeth',
    'bread': 'bread;bakery;loaf', 'butterfly': 'butterfly;insect', 'cactus': 'cactus;desert;plant',
    'tea-bag': 'tea;tea bag;infusion', 'broom': 'broom;sweep;cleaning',
}


def rend(svg):
    image = Image.open(io.BytesIO(cairosvg.svg2png(svg.encode(), output_width=T * 8, output_height=T * 8)))
    return image.convert('RGBA').split()[3].resize((T, T), Image.BOX)


def niveau(v):
    return min(1, max(0, (v / 255 - .14) * 1.6))


def convertir(chemin):
    """Les cases d'une icône Lucide : 0 éteinte, 1 à 10 blanche, 11 à 20 ambre."""
    svg = re.sub(r'<!--.*?-->', '', open(chemin, encoding='utf-8').read(), flags=re.S)
    tete, corps = re.search(r'(<svg.*?>)(.*)</svg>', svg, re.S).groups()
    tete = re.sub(r'stroke-width="[^"]+"', 'stroke-width="1"', tete)
    tete = tete.replace('viewBox="0 0 24 24"', 'viewBox="-0.5 -0.5 25 25"').replace('currentColor', '#fff')
    parties = [rend(tete + p.replace('currentColor', '#fff') + '</svg>') for p in re.findall(r'<\w+[^>]*?/>', corps)]
    ambre = []
    if len(parties) > 1:
        # Le détail ambré : une petite partie du dessin ; un détail qui va par deux s'allume par deux.
        encre = [sum(p.tobytes()) / 255 for p in parties]
        total = sum(encre)
        groupes = []
        for j, e in enumerate(encre):
            if .03 < e / total < .34:
                g = [q for q in range(len(encre)) if abs(encre[q] - e) < .07 * e + .15]
                if sum(encre[q] for q in g) / total < .46:
                    groupes.append((sum(encre[q] for q in g), g))
        if groupes:
            ambre = max(groupes)[1]
    cases = bytearray(T * T)
    for y in range(T):
        for x in range(T):
            blanc = max([niveau(p.getpixel((x, y))) for j, p in enumerate(parties) if j not in ambre] or [0])
            chaud = max([niveau(parties[j].getpixel((x, y))) for j in ambre] or [0])
            q = round(max(blanc, chaud) * 10)
            if q >= 1:
                cases[y * T + x] = q + 10 if chaud >= blanc and ambre else q
    return bytes(cases)


def lire_fiche(image):
    def case(c):
        if c == ' ':
            return 0
        if c == '#':
            return 10
        if c == 'o':
            return 20
        return int(c) if c.isdigit() else ord(c) - ord('a') + 11
    assert len(image) == T and all(len(l) == T for l in image)
    return bytes(case(c) for l in image for c in l)


def main():
    lucide = os.path.join(sys.argv[1], 'lucide-static')
    etiquettes = json.load(open(os.path.join(lucide, 'tags.json'), encoding='utf-8'))
    origines = dict(p.split('=') for p in ORIGINES.split())
    origines = {k.replace('_', ' '): v for k, v in origines.items()}
    origines['Fait'] = origines.pop('Checklist')
    lignes, dessins, prises = [], [], set()

    def ajouter(nom, geste, francais, anglais, cases):
        dessin = zlib.compress(cases, 9)
        champs = [nom, geste, ';'.join(francais), ';'.join(anglais), str(len(dessin))]
        assert not any('\t' in c or '\n' in c for c in champs)
        lignes.append('\t'.join(champs))
        dessins.append(dessin)

    for f in json.load(open(os.path.join(ICI, 'films.json'), encoding='utf-8')):
        origine = origines[f['nom']]
        if origine.startswith('ph:'):
            ident = origine[3:]
            anglais = PHOSPHOR[ident].split(';')
            if anglais[0] != ident:
                anglais.insert(0, ident)
        else:
            ident = origine
            anglais = [ident] + [t.lower() for t in etiquettes.get(ident, [])]
        prises.add(ident)
        ajouter(f['nom'], f['geste'], f['mots'], [a.replace(';', ' ') for a in anglais], lire_fiche(f['formes'][0]['images'][0]))
    fiches = len(lignes)
    for ident in sorted(etiquettes):
        chemin = os.path.join(lucide, 'icons', ident + '.svg')
        if ident in prises or not os.path.exists(chemin):
            continue
        anglais = [ident] + [t.lower().replace(';', ' ').replace('\t', ' ').replace('\n', ' ') for t in etiquettes[ident]]
        ajouter(ident, 'apparait', [], anglais, convertir(chemin))

    index = zlib.compress('\n'.join(lignes).encode(), 9)
    os.makedirs(os.path.dirname(SORTIE), exist_ok=True)
    with open(SORTIE, 'wb') as s:
        s.write(b'ALMI' + bytes([1]) + len(index).to_bytes(4, 'big') + index + b''.join(dessins))
    print(f'{fiches} fiches, {len(lignes) - fiches} autres icônes, {os.path.getsize(SORTIE)} octets')


main()

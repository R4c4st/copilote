# Carte du code de Nestor (fabriquée par outils/carte.py, ne pas modifier)

index.html = ces morceaux mis bout à bout, dans cet ordre (src/ordre.txt).

## page/debut.html (12 l.)

## page/style.css (619 l.)

## page/corps.html (476 l.)

## js/01-socle-stockage-outils.js (775 l.)
- 2: storage
- 98: helpers
- 112: APPLI ANDROID (Capacitor) : la même page, avec les pouvoirs du téléphone
- 228: récurrence
- 261: messages (texto / WhatsApp)
- 270: local parser
- 412: Claude

## js/02-jarvis-parle-confirmation-courte.js (700 l.)
- 1: Jarvis parle : confirmation courte, puis il réécoute quelques secondes pour une correction
- 48: buckets
- 77: render
- 123: accueil fixe : les prochaines choses sous la constellation, tout le reste dans le tiroir
- 215: le point
- 310: Outlook perso (Microsoft Graph, lecture seule)
- 393: RÉSERVATIONS : un mail avec un .ics (golf…) → un rendez-vous perso, mis à jour ou annulé a…
- 490: Google Agenda (le secret Google reste côté Supabase)

## js/03-glisser-droite-agir-gauche.js (376 l.)
- 1: glisser : droite = agir, gauche = reporter
- 188: NOTIFICATIONS DU TÉLÉPHONE (lues par l'appli, rien ne passe par un serveur)

## js/04-colis-lit-sms-notifications.js (543 l.)
- 1: COLIS : on lit les SMS / notifications / mails des transporteurs, un colis = une seule lig…
- 386: FICHE AVANT D'Y ALLER : tout ce qui touche ce chantier / ce contact

## js/05-edit.js (716 l.)
- 1: edit
- 217: settings
- 357: réglages rangés comme ceux du téléphone : une page d'accueil, une page par thème
- 394: voice

## js/06-ecoute-voxtral-enregistrement-transcription.js (752 l.)
- 1: écoute : Voxtral (enregistrement → transcription Mistral) ou reco Google du téléphone
- 273: fx
- 285: reminders
- 298: A. RAPPELS QUI SONNENT (Web Push via Supabase)
- 399: C. AGENDA DU JOUR (lecture Google)
- 424: B. RITUELS
- 561: D. MODE FOCUS
- 601: RAPPORTS À LA DEMANDE
- 734: espaces pro / perso

## js/07-boot.js (642 l.)
- 1: boot
- 105: APPLI ANDROID : liens copilote://, partage, notifications touchées, bouton retour, mises à…
- 179: Jarvis — lot c : mémoire chiffrée + conversation (Claude Sonnet)
- 196: petits outils
- 218: chiffrement
- 242: mémoire : ouverture, synchro, retenir, oublier
- 374: journal chiffré de ses retours : « c'est fait », « pas pertinent », règles, corrections d'…
- 424: lot A · boîte de dépôt chiffrée : Claude (ailleurs) → Nestor
- 571: lot A · étape 3 : une synthèse partagée depuis Android (« NESTOR-SYNTHESE v1 » puis des li…
- 606: recherche locale

## js/08-conversation.js (390 l.)
- 1: conversation
- 320: correctif doublons : un message déjà traité ne refait ni tâche ni mémo, même si tu l'as su…

## js/09-reponse-fil-eau.js (736 l.)
- 1: lot 20 : la réponse au fil de l'eau
- 465: outils : bus Stan, météo, rappels, VTC
- 557: lot 13 : ce qui t'arrive (messages, mails, agenda, tâches), lu à la demande
- 639: correctif du 25/11 : corriger plutôt qu'ajouter

## js/10-chauffage-netatmo.js (787 l.)
- 1: lot 16 : le chauffage (Netatmo)
- 183: lieux habituels, voiture, Waze, alertes de lieu
- 303: sorties sans voiture : règle fixée par lui, appliquée sans rien lui demander
- 451: lot 7 : chaque chose dans son espace, même mélangées dans une phrase
- 517: lot 6 : briefs du matin et du soir, anniversaires, échéances, relances
- 745: lot 17 · BÊTA : Cote & Match et Ciné du week-end

## js/11-web-perplexity-search-api.js (789 l.)
- 1: lot 22 · le web par Perplexity (Search API) : des extraits datés et sourcés, que Claude li…
- 250: lot 18 · santé : sa montre (Garmin) et sa balance (Withings), lues dans Health Connect
- 534: le tri des dictées s'appuie sur la mémoire (une seule source)
- 581: correctif du 25/11 : une longue dictée n'est jamais découpée à l'aveugle
- 626: lot 20 : le mail « Nestor »
- 710: lot 19 : au cercle, « Nestor, … » s'adresse à lui (ni tâche ni mémo)

## js/12-seul-nestor.js (735 l.)
- 1: lot 24 · un seul Nestor
- 92: lot 24 · ses curseurs de caractère, réglés à la voix et gardés
- 139: lot 24 · une liste ou un texte : par mail, en fichier, copié ou partagé
- 183: lot 24 · le carnet d'évolutions : ce qu'il ne sait pas encore faire, pour la prochaine ses…
- 216: lot 25 · il apprend de toi : règles de tri et vocabulaire
- 282: lot 26 · le journal de bord : où il était, ce qu'il a fait
- 456: lot 27 · Nestor agit sur le téléphone
- 505: lot 28 · ses proches : des fiches, l'entretien « faisons connaissance » (Haiku), et les qu…
- 663: lot 29 · le fond d'écran animé (appli Android ≥ 18)

## js/13-halo-nestor-repond-sans.js (621 l.)
- 1: lot 23 · le halo : Nestor répond sans ouvrir la conversation
- 441: brief du jour
- 463: affichage
- 580: phrase secrète

## js/14-ecouteurs-assistant-telephone-idees.js (668 l.)
- 1: lot 21 : écouteurs et assistant du téléphone, idées cadeaux, propositions du dimanche, all…
- 5: journal des frictions : ce qu'il a dû corriger, annuler, ou que Nestor n'a pas su ranger
- 16: propositions du dimanche : 1 à 3 améliorations tirées du journal de la semaine
- 48: idées cadeaux au fil de l'eau : gardées dans sa mémoire chiffrée, ressorties 3 semaines av…
- 78: aller chercher quelqu'un : lieu demandé une fois, départ calculé, adresse dans l'agenda
- 111: réveil et minuteur depuis la conversation : l'Horloge du téléphone (Google Horloge si elle…
- 138: chercher dans ses souvenirs : Nestor ne dit plus « je ne l'ai pas » sans avoir cherché
- 151: crédit Claude épuisé : le dire clairement, avec le chemin pour recharger (une fois par heu…
- 160: ouverture, micro, branchements
- 442: lot 9 : mode discret
- 453: lot 10 : voix Google en ligne (Chirp 3 HD, ou « style » Gemini), sinon celle du téléphone
- 536: lot 8 : son nom à l'écran, sa voix
- 644: lot 21 : branchements (messages, cercle, agenda, voix)

## js/15-ecouteurs-appui-long-assistant.js (790 l.)
- 1: écouteurs (appui long) et assistant du téléphone : Nestor écoute, mains libres
- 132: lot 34 · les coulisses : l'aiguilleur, le secrétaire, la boîte noire, le chrono, le rappor…
- 152: l'aiguilleur : le tri sur le téléphone
- 271: le chrono : de la fin de sa phrase au premier son
- 292: la boîte noire : ses ratés, sans le texte de ses dictées (sauf extraits gardés sur le télé…
- 392: le rapport technique : un .txt chaque dimanche soir, à envoyer à Claude (rien de ses dicté…
- 477: réglages · les coulisses
- 517: lot 35 · le majordome, le documentaliste, l'intendant — et une seule voix par-dessus
- 559: lot 36 · le veilleur : la nuit, il relit ses tâches (faites, repoussées, en retard), ses h…

## js/16-vitesse-specialistes.js (725 l.)
- 1: lot 37 · la vitesse des spécialistes
- 82: lot 38 · la réponse du petit modèle toujours comprise ; la voix dès la première phrase ; 1…
- 96: lot 39 · ce qui se rattache à autre chose va au majordome ; la date dite n'est jamais perd…
- 118: lot 44 · la nuit étoilée
- 222: lot 47 · Nestor chef d'orchestre
- 287: lot 49 · ce qu'il écoute
- 352: lot 50 · les écouteurs ne restent pas en mode appel
- 363: lot 52 · la maison pour les heures de départ
- 373: lot 51 · la réduction de bruit
- 403: lot 54 · une boîte noire juste ; les bus du week-end
- 435: lot 56 · répondre par Nestor
- 515: la feuille : la même fenêtre que la bulle
- 563: à la voix : « Nestor, réponds à Julie que j'arrive à 19 h »
- 601: le réglage
- 605: lot 59 · les bulles reviennent : « aide-moi » depuis la fenêtre de réponse (le grand modèl…
- 627: lot 60 · des notifications qui ne le noient plus

## js/17-deleguer-surveiller-equipe-saisie.js (498 l.)
- 1: lot 61 · déléguer et surveiller : « pour qui » (son équipe, saisie dans les réglages), la …
- 38: lot 62 · des réglages qui se replient : chaque section fermée, une flèche pour l'ouvrir ; …
- 71: lot 63 · où je suis : ses déplacements dits à Nestor (client, chantier, ville, hôtel)
- 348: lot 63 · l'entretien « faisons connaissance » : un appel au lieu de trois, et plus de ques…
- 394: lot 63 · la dictée connaît ses lieux : ses déplacements, ses lieux habituels et leurs vill…
- 405: lot 64 · les frais pendant un déplacement : rattachés par la date (aussi ceux d'avant), re…
- 434: lot 66 · une tâche confiée dont le titre est déjà l'appel au technicien (ou son retour, un…
- 441: v155 : ce qui reste du Hub (retiré) : l'équipe, l'espace d'une conversation, les rappels n…
- 453: les rappels et tâches nés d'un message : au lieu (en arrivant chez moi), confiés à un tech…
- 476: lot 70 · le tiroir à l'ouverture de l'appli : Android agrandit la fenêtre (passage sous la…

## js/18-trois-choses.js (491 l.)
- 1: lot 71 · trois choses
- 9: 1. colis côté perso
- 13: 2. où je dors (côté perso)
- 99: 3. les veilles
- 370: lot 73 · doublons fusionnés ; « j'attends qu'il me relance » ; « suivant mes dispos » ; la…
- 373: les doublons
- 445: « j'attends qu'il me relance » : la tâche attend avec la veille, et revient quand il écrit

## js/19-nestor-lit-ne-repond.js (454 l.)
- 1: lot 75 · Nestor lit, il ne répond plus à la place des applis
- 20: ce qu'il a appris : par groupe (sa conversation) ou par personne (son nom, d'une appli à l…
- 42: les tâches nées d'une conversation
- 95: les mails perso (Gmail, lecture seule) : ceux qui lui sont adressés, ses réponses comprise…
- 159: le lecteur
- 256: ses retours : « c'est fait », « pas pertinent » (et pourquoi)
- 310: la pile « à vérifier » : un geste, et Nestor apprend
- 357: la fiche d'une tâche : « c'est fait » en grand, « pas pertinent » et pourquoi
- 387: ce que le majordome sait : les infos des groupes, la pile
- 398: le rapport technique : le lecteur et le service d'accessibilité
- 417: réglages › Moi : messages lus par Nestor, savoir que j'ai répondu, Snapchat, ce qu'il a ap…
- 446: le rythme : au retour dans l'appli, toutes les 3 min quand elle est ouverte, dès qu'une ré…

## js/20-notre-methode-parole-bon.js (742 l.)
- 1: lot 76 · notre méthode : la parole, le bon moment, la fiche flash, la constellation des pr…
- 13: 1. la parole
- 244: 2. le bon moment
- 390: 3. la fiche flash
- 468: 4. la constellation des proches
- 618: les branchements

## js/21-fil-journee-comme-objet.js (602 l.)
- 1: lot 77 · le Fil : la journée comme un objet vivant, à la place des compteurs
- 144: le dessin
- 290: les branchements
- 350: lot 78 · le fil vécu, le fil sur l'écran verrouillé, la route et « garé » (appli 0.9.21)
- 491: lot 79 · le double fil du soir et les marges apprises

## js/22-ciel-jour-information-passe.js (784 l.)
- 1: lot 80 · le ciel du jour : l'information passe dans le ciel, au bon moment
- 93: le dessin : l'arc dans la scène
- 272: les branchements
- 311: lot 81 : où est monsieur (appli 0.9.22)
- 331: ce que le téléphone dira et fera
- 383: l'adresse d'un rendez-vous chez un client : trouvée une fois, gardée dans le rendez-vous
- 423: lire l'état, réagir
- 483: l'astre « où » dans le ciel
- 507: « en partant », « en arrivant au bureau » : deux moments de plus dans la fiche
- 535: les réglages
- 595: branchements
- 611: lot 82 : « jour », pro et perso dans un seul ciel
- 637: le moment
- 664: la teinte et le sélecteur
- 690: l'ordre : la journée ; à heure égale ou sans heure, le moment d'abord, le pro endormi en d…
- 703: la phrase annonce les bascules
- 723: les dessins, les deux espaces ensemble
- 744: agir dans l'autre espace
- 762: réglages, ouverture, rapport

## js/23-jour-off.js (704 l.)
- 1: lot 83 : le jour off
- 105: lot 84 : l'humour à son goût
- 231: lot 85 : une pique à chaque interaction, des registres modernes, Jarvis en socle
- 278: lot 88 : c'est fait, les lieux, rien d'inventé, ses dernières réponses
- 431: lot 89 : à 100 %, une pique à chaque échange, écrite sur le moment ; mode test sans garde-…
- 498: lot 90 : la pique le vise lui ; un dîner n'existe qu'une fois
- 581: lot 91 : la pique a de la matière ; une phrase inachevée attend sa suite
- 611: lot 92 : une réponse nette, puis une seule pique
- 693: lot 93 : une seule voix, J.A.R.V.I.S.

## js/24-faire-connaissance-sans-caler.js (674 l.)
- 1: lot 94 : faire connaissance, sans caler ; J.A.R.V.I.S. dès 50
- 112: lot 95 : son portrait sert à anticiper ; recoupement des rendez-vous ; messages regroupés
- 285: lot 96 : le contexte — le carnet du jour, les fils d'événement, le grand modèle sur les fi…
- 449: lot 97 : réfléchir pendant qu'il parle — dictée en direct (Mistral temps réel), réflexion …

## js/25-lot-b-memorialiste-ne.js (559 l.)
- 1: lot B · le Mémorialiste. Il ne tourne qu'ici, sur le téléphone : le seul endroit où la mém…
- 22: les secrets : masqués avant l'envoi, et une proposition qui en contient est jetée
- 42: ce qui est rangé à part (MEM.mo)
- 80: ce qu'il relit
- 205: la passe
- 280: ses décisions
- 339: dans Mémoire
- 425: lot D (v139) · tableau de bord vitesse et coût. Tout reste sur le téléphone (localStorage …

## js/26-lot-c-v140-skills.js (344 l.)
- 1: lot C (v140) · skills, veilleur silencieux, lexique. Tout est chiffré et rangé à part (MEM…
- 20: 0. ses demandes, chiffrées, sur le téléphone seulement
- 43: 1. skills
- 98: 3. lexique
- 132: 2. le veilleur silencieux
- 235: dans le contexte de Nestor : court, plafonné, jamais une consigne (sauf sa propre procédur…
- 245: dans Mémoire

## js/27-lot-f-v141-maison.js (725 l.)
- 1: lot F (v141) · la maison : Home Assistant piloté par Nestor.
- 33: 1. la connexion, chiffrée, sur ce téléphone
- 67: la requête : timeout court, erreurs lisibles, jamais le jeton dans un message
- 95: contrôle d'identité, SANS jeton, avant tout envoi du jeton
- 171: 2. la liste blanche
- 211: 3. comprendre une commande (sur le téléphone, sans Claude)
- 329: exécuter : seulement la liste blanche, seulement la table des services
- 509: Claude : deux outils, la même liste blanche, la même confirmation
- 551: 4. le brief poussé vers Home Assistant (lu par la page TV, outils/maison)
- 600: 5. la scène « bonjour » : à la main seulement
- 619: les réglages : Connexions › Maison

## js/28-v148-lot-h-humour.js (735 l.)
- 1: v148 · lot H · l'humour de machine. Un seul curseur (impertinence), un humour qui a de la …
- 43: le répertoire, chiffré (MEM.mo, k:"humour")
- 121: 1. les munitions : des faits réels, calculés ici
- 176: 2. la réserve du téléphone : jamais sans munition
- 256: 3. le bloc <humour> du contexte : seulement quand une pique est possible
- 278: 4. le carnet de blagues
- 358: 5. la riposte
- 383: les commandes : curseur, carnet, verdicts, rire, riposte
- 454: 6. la veille de l'humour : des mécanismes, jamais des blagues recopiées
- 490: Réglages › Nestor : le carnet, le répertoire, la veille de l'humour
- 505: v149
- 508: 1. le « fait » menteur
- 594: 2. couper ou changer un réveil (Android ne permet pas de l'effacer)
- 668: 3. faire clignoter
- 721: 4. retrouver une tâche dite autrement (« Resto réservé avec Paul »)

## js/29-v150-vitesse.js (1622 l.)
- 1: v150 : la vitesse
- 23: v152 : colis fusionnés, chauffage toujours par Netatmo
- 37: v153 : une notification affichée disparaît dès que sa tâche est faite, reportée, supprimée…
- 74: v166 · ÉCRAN MAISON : le fond animé du téléphone, en grand
- 317: v168 · ÉCRAN MAISON : le chauffage du salon, en verre
- 404: v169 · ÉCRAN MAISON × HOME ASSISTANT : écran noir, scènes, lumières, télé, musique
- 582: côté écran maison : lire la maison, décider du noir, peindre la carte Maison et la musique
- 1137: v163 · ÉCRAN MAISON : le vrai Nestor, en grand (remplace l'écran recopié des v156 à v162)
- 1364: v163 · synchro avec l'écran maison, dans les deux sens (chiffrée, même coffre que la mémoi…
- 1426: côté écran maison : ranger l'état reçu
- 1466: côté écran maison : ce que tu y fais part en ordres (seulement après un geste de ta part :…
- 1488: côté téléphone : appliquer les ordres reçus
- 1506: témoins : ce que chaque appareil sait de l'autre
- 1520: v164 · les clés suivent : le téléphone les transmet à l'écran maison par le coffre chiffré
- 1558: v163 · l'écran maison ne fait rien tout seul à la place du téléphone
- 1586: lot 2 de l'audit (13/12/2026) · le filet côté téléphone

## js/30-v179-ecran-de.js (192 l.)
- 1: v179 · ÉCRAN MAISON : la colonne de droite (horloge à étoiles + dé à six faces)

## js/31-journal-unique.js (105 l.)
- 1: lot 3 de l'audit (13/12/2026) · le journal unique

## js/32-fiches.js (154 l.)
- 1: lot 4 de l'audit (13/12/2026) · des fiches reliées
- 105: l'écran des fiches : la liste (menu ···) et une fiche (depuis la liste, ou le chantier d'u…

## js/33-planning.js (235 l.)
- 1: lot 98 (14/12/2026) · le planning chantiers, dit à Nestor

## js/34-suivi-equipe.js (170 l.)
- 1: lot suivi équipe · les tâches confiées à un technicien : il les suit, il n'y va pas.

## js/35-doublons.js (328 l.)
- 1: lot doublons · un colis = une fiche ; une chose = une entrée (fusion sûre, question si pro…
- 7: petite feuille de choix, commune
- 23: A. COLIS
- 135: B. TÂCHES / RENDEZ-VOUS

## js/36-localisation.js (221 l.)
- 1: lot localisation · où il est, où il dort, d'où il part

## js/37-rapport-du-17-12.js (41 l.)
- 1: lot « rapport du 17/12 »

## js/37-prechauffe-dictee.js (70 l.)
- 1: lot vitesse · la mémoire des consignes se réveille pendant qu'il parle

## js/38-affiche-maison.js (107 l.)
- 1: ÉCRAN MAISON : la grande affiche de ce qui joue (télé, sinon musique), à la place du dé et…

## js/39-ecran-tablette.js (208 l.)
- 1: ÉCRAN MAISON SUR TABLETTE ANDROID : constellation au centre, horloge ronde, tuiles repliée…

## js/40-lot1-confiance.js (159 l.)
- 1: lot 1 (v221) · la confiance : il tutoie, il se tait quand on le lui dit, il ne prend aucun…
- 10: 1. suspendre, heures calmes
- 65: 2. l'humour au minimum par défaut : remis à zéro une fois, il reste réglable (à la voix ou…
- 68: 3. les messages piégés
- 110: 5. la mesure sur 14 jours (dans Réglages › Connexions › Vitesse et coût)

## js/41-lot2-capter.js (95 l.)
- 1: lot 2 · capter : le débrief après un appel, « note ça », « Pourquoi ? ».
- 15: A. la notification « Débrief ? » touchée : il écoute, et range avec la personne
- 35: B. « note ça … » : rangé tout de suite, sans conversation ni IA
- 52: C. « Pourquoi ? » : d'où ça vient, dit avec ce qui est déjà gardé, sans IA

## js/42-atelier-voix.js (235 l.)
- 1: Atelier voix : il lit un texte puis répond librement ; on en tire les mots que la dictée r…
- 46: ce qu'il a lu contre ce qui a été compris
- 105: le micro : sans arrêt tout seul, c'est lui qui dit quand il a fini
- 143: l'écran

## js/43-cerveau.js (92 l.)
- 1: le cerveau du fond d'écran (27/12/2026)

## js/44-surnoms.js (122 l.)
- 1: surnoms : une personne, un vrai prénom, un ou plusieurs surnoms

## js/45-rapport-masque.js (67 l.)
- 1: le rapport technique ne porte aucun texte

## page/fin.html (4 l.)

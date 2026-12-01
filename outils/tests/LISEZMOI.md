# Tests de non-régression de Nestor

Scripts Playwright (Chrome sans écran) qui chargent `index.html` avec un faux pont natif (`TN`) et des réponses d'IA simulées.
Aucune clé, aucune donnée personnelle : les noms sont fictifs.

- Le dépôt doit être cloné dans `/home/claude/copilote` (chemin écrit dans les scripts).
- Créer `/tmp/nt` (captures d'écran) puis lancer un script : `cd outils/tests && python3 test.py`.
- Chaque script affiche un JSON ; le champ `errors` (erreurs JavaScript de la page) doit être vide.
- `test17.py` couvre le fond d'écran animé (lots 29 à 33).
- `test18.py` couvre les coulisses (lot 34) : aiguilleur, secrétaire, boîte noire, chrono, rapport technique, « ça c'est raté ».
- `test19.py` couvre les spécialistes (lot 35) : documentaliste, intendant, majordome qui réfléchit plus, une seule voix.
- `test20.py` couvre le veilleur (lot 36) : signaux de la nuit, une requête par jour, pressentiment, « bien vu » / « à côté ».
- `test21.py` couvre la vitesse des spécialistes (lot 37) : préchauffe de Haiku, mémoire des consignes, mode diagnostic, rapport.
- `test22.py` couvre le lot 38 : réponse du petit modèle toujours lue, voix Mistral dès la première phrase, silence de 1,5 s.
- `test23.py` couvre le lot 39 : ce qui se rattache à une autre tâche va au majordome ; la date dite complétée si un spécialiste l'oublie.
- `test24.py` couvre la grande inspection (lot 40) : proches, épingle, entretien, idées cadeaux, dates, récurrences, notes, bulle.
- `test25.py` couvre la liste (lots 42 et 46) : tout en haut du tiroir, repliée avec l'aperçu des articles, dépliée d'un appui, pastille « liste », et plus de pastille au changement d'espace (lot 43).
- `test26.py` couvre la nuit étoilée (lot 44) : jamais / automatique / toujours, lever et coucher du soleil, fondu, ciel, barres Android, lisibilité de nuit, jour inchangé.
- `test27.py` couvre Nestor chef d'orchestre (lots 47 et 53 : tri et spécialistes en effort « low », raison des pannes d'outils) : qui a préparé chaque réponse, l'essentiel des recherches gardé, le fil après une pause, le tri qui dit pourquoi il est vide, le rapport par version et par usage.
- `test28.py` couvre ce qu'il écoute (lot 49) : relevé natif simulé, musique / podcasts / vidéos, outil mes_ecoutes, réglage page Moi, coupure, effacement, appli trop ancienne.
- `test29.py` couvre les écouteurs (lot 50) : rendus dès que sa phrase est captée, rouverts pour répondre à une question de Nestor, toujours rendus à la fin, même après un incident.
- `test30.py` couvre la maison pour les heures de départ (lot 52) : reconnue sous « Domicile » ou « Chez moi », un bouton pour la faire enregistrer par Nestor, au plus un message par jour.
- `test31.py` couvre la réduction de bruit (lot 51) : fin de phrase simulée chez lui, avec une hésitation, dans un magasin, dans la rue (comparée à l'ancien seuil), micro des écouteurs dans l'appli, consigne, fil, rapport, et la vraie captation avec un micro simulé.
- `test32.py` couvre le lot 54 : l'entretien en effort « low », le veilleur avec de la place et la raison s'il ne dit rien, les petits appels, la boîte noire (modification / correction / filet de la date), les bus du week-end par un arrêt voisin.
- `test33.py` couvre le lot 56 (répondre par Nestor) : la flèche sur « Répondre à… », la feuille (même fenêtre que la bulle, servie par un petit serveur local pour que la page et la fenêtre partagent la même origine), le décryptage et son étoile, deux suggestions, la dictée en direct, l'envoi par le bouton « Répondre », la tâche cochée, la promesse notée, « ouvrir », le message préparé, le raccourci de la bulle, l'outil vocal (relu avant envoi), le réglage, l'ancienne appli, puis la bulle seule (NestorBulle simulé). Lot 59 : le bouton « aide-moi » (le majordome, le fil en contexte, un message court à l'écran).
- `test34.py` couvre le lot 57 : l'entretien « faisons connaissance » enchaîne (« c'est noté » + fiche → la question suivante dans la même réponse), un seul appel quand la question est déjà là ou quand il referme l'entretien, la conversation normale inchangée.
- `test35.py` couvre les lots 60 à 62 : les canaux (urgent, rappel, info), les boutons Fait / Reporter / De côté, le jour chargé en silence, le récapitulatif « en attente » (simulé à 10 h), la feuille « Reporter » (suivi compris), « pour qui » dans la feuille d'édition, le suivi 2 h après une intervention confiée, la question « c'est pour qui ? » sur un mail, les réglages repliables et la mémoire par thèmes.
- `test36.py` couvre le lot 63 : où je suis (le déplacement dit à Nestor, l'hôtel et ses nuits, la bande du jour en pro seulement et sa feuille, le contexte de Claude, les briefs du matin et du soir, la météo du lieu, la météo et le trajet demandés sans lieu, le départ en voiture depuis l'hôtel, le rappel du matin où il quitte l'hôtel en canal normal et Waze, le journal, terminer / retirer / annuler, les réglages), l'entretien en un seul appel (prénoms repérés, contacts cherchés sur le téléphone avant l'appel, questions déjà posées, thèmes) et la dictée qui connaît ses lieux. Données d'exemple seulement.
- `test37.py` couvre le lot 64 : les frais discrets (le nombre à l'accueil, jamais la somme), rattachés aux déplacements par la date de la dépense (« pendant … » sur la page Frais, la note de frais), le bilan groupé par déplacement avec sous-totaux, « le bilan de mon déplacement chez … » (la période du déplacement, sans filtre de chantier), un frais compté à sa date. Données d'exemple seulement.
- `test38.py` couvre le lot 65 : la phrase d'accueil. Les comptes de Nestor (aujourd'hui, retards, urgentes, premier rendez-vous, demain), la phrase locale, le contrôle de la phrase de Haiku (réflexion à voix haute, mauvais nombre, retard ou urgence inventés, heure inventée, guillemets, trop longue), la phrase écartée notée dans la boîte noire, les faits envoyés sans les intitulés, la phrase de Nestor qui revient dès qu'une tâche est cochée.

package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.*

class Cas(val nom: String, val verif: Banc.() -> Boolean)

private val MARDI = quand("2027-01-05", "15:00")
private val JEUDI = quand("2027-01-07", "09:00")

private fun Banc.seule() = fa.entrees.values.single()
private fun Banc.posee(): Entree { noter("c1", "Visite", MARDI); synchro(); return seule() }

val CAS = listOf(
    Cas("autorisation : sans la règle, pas d'ordre") {
        coeur.retirerRegle("agenda", at)
        refuse(Action.ProjeterAgenda, Origine.ParRegle("agenda"))
    },
    Cas("autorisation : demande inventée ou ancienne refusée") {
        val d = demande(); at += H
        refuse(Action.LancerMinuteur(60, ""), d) && refuse(Action.LancerMinuteur(60, ""), Origine.Demande("e999"))
    },
    Cas("autorisation : une demande ne vaut qu'une fois, même après redémarrage") {
        val d = demande()
        val a = Action.LancerMinuteur(60, "")
        ordre(a, d)
        val deux = refuse(a, d)
        demarrer()
        deux && refuse(a, d)
    },
    Cas("interrupteur : réglage coupé, rien n'est écrit ; rallumé, tout part, même après redémarrage") {
        actif = false; noter("c1", "Visite", MARDI); synchro()
        val rien = fa.entrees.isEmpty()
        actif = true; demarrer(); synchro()
        rien && fa.entrees.size == 1
    },

    Cas("agenda : une entrée de 30 min, marquée") {
        val e = posee()
        e.titre == "Visite" && e.debut == MARDI && e.fin == MARDI + 30 * MIN && e.chose == "c1" && e.agenda == "perso"
    },
    Cas("agenda : trois passes, une écriture") { posee(); synchro(); synchro(); fa.ecritures == 1 },
    Cas("agenda : les secondes ne déclenchent rien") {
        noter("c1", "Visite", MARDI + 12_345); synchro(); synchro()
        fa.ecritures == 1 && seule().debut == MARDI && questions().isEmpty()
    },
    Cas("agenda : date corrigée ou reportée, même entrée déplacée") {
        val id = posee().id
        planifier("c1", JEUDI); synchro(); val un = seule().id == id && seule().debut == JEUDI
        reporter("c1", JEUDI + H); synchro()
        un && seule().id == id && seule().debut == JEUDI + H && questions().isEmpty()
    },
    Cas("agenda : faite efface, rouverte recrée") {
        posee(); finir("c1"); synchro()
        val vide = fa.entrees.isEmpty() && registre.traces.isEmpty()
        rouvrir("c1"); synchro()
        vide && fa.entrees.size == 1
    },
    Cas("agenda : abandonnée efface") { posee(); abandonner("c1"); synchro(); fa.entrees.isEmpty() },
    Cas("agenda : oubliée efface, sans laisser de compte rendu") {
        posee(); coeur.oublierChose("c1", at); synchro()
        fa.entrees.isEmpty() && evts(FAITE).isEmpty() && registre.traces.isEmpty()
    },
    Cas("agenda : oubliée et marque perdue, retrouvée par ce qu'on a gardé") {
        fa.perdreLaMarque(posee().id); coeur.oublierChose("c1", at); synchro()
        fa.entrees.isEmpty()
    },
    Cas("agenda : les entrées des autres sont intactes") {
        fa.aLui("x", "Visite", MARDI + H)
        fa.entrees["y"] = Entree("y", "perso", "Visite", MARDI, MARDI + H, "inconnue-ici")
        val avant = fa.entrees.toMap()
        noter("c1", "Visite", MARDI); synchro(); finir("c1"); synchro()
        fa.entrees == avant
    },
    Cas("agenda : la sienne existe déjà à la même heure, rien n'est créé") {
        fa.aLui("x", "visite ", MARDI)
        noter("c1", "Visite", MARDI); synchro(); finir("c1"); synchro()
        fa.entrees.keys == setOf("x")
    },
    Cas("agenda : passé d'avant l'activation non envoyé, reporté ensuite envoyé") {
        noter("c1", "Vieux", quand("2027-01-01")); synchro()
        val rien = fa.entrees.isEmpty()
        reporter("c1", MARDI); synchro()
        rien && fa.entrees.size == 1
    },
    Cas("agenda : compte rendu et pourquoi") {
        posee()
        val cr = evts(FAITE).single()
        pourquoiAction(coeur, cr.id, at) == ("Ajoutée à ton agenda" to "Ta règle : « Écrire dans mon agenda ».")
    },
    Cas("main : déplacée, une seule question, l'entrée reste") {
        fa.aLaMain(posee().id, debut = MARDI - 30 * MIN); synchro(); synchro(); demarrer(); synchro()
        questions().size == 1 && texte() == "« Visite » est passée à 14 h 30 dans ton agenda : je suis ?" &&
            seule().debut == MARDI - 30 * MIN && chose("c1").prevue == MARDI
    },
    Cas("main : déplacée d'un jour, le jour est dit") {
        fa.aLaMain(posee().id, debut = JEUDI); synchro()
        texte() == "« Visite » est passée au jeudi 7 janvier à 9 h dans ton agenda : je suis ?"
    },
    Cas("main : « Oui » déplace la chose, sans compter un report") {
        fa.aLaMain(posee().id, debut = JEUDI); synchro(); repondre(SUIVRE)
        val p = synchro(); synchro()
        p.cerveau && chose("c1").prevue == JEUDI && chose("c1").reports == 0 && seule().debut == JEUDI && ouvertes().isEmpty()
    },
    Cas("main : « Non, remets » réécrit ; redéplacée, la question revient") {
        val id = posee().id
        fa.aLaMain(id, debut = JEUDI); synchro(); repondre(REMETTRE); synchro()
        val remise = seule().debut == MARDI
        fa.aLaMain(id, debut = JEUDI); synchro()
        remise && seule().debut == JEUDI && ouvertes().size == 1
    },
    Cas("main : la chose bouge aussi, la vieille question est retirée") {
        fa.aLaMain(posee().id, debut = JEUDI); synchro()
        planifier("c1", JEUDI + H); synchro()
        val une = ouvertes().size == 1
        planifier("c1", JEUDI); synchro()
        une && ouvertes().isEmpty() && seule().debut == JEUDI
    },
    Cas("main : titre et durée changés, gardés au déplacement") {
        val id = posee().id
        fa.aLaMain(id, titre = "Visite (porte B)", fin = MARDI + 2 * H); synchro()
        reporter("c1", JEUDI); synchro()
        seule().titre == "Visite (porte B)" && seule().fin == JEUDI + 2 * H && questions().isEmpty()
    },
    Cas("main : faite après un déplacement à la main, effacée et question retirée") {
        fa.aLaMain(posee().id, debut = JEUDI); synchro(); finir("c1"); synchro()
        fa.entrees.isEmpty() && ouvertes().isEmpty()
    },
    Cas("main : supprimée, pas recréée, on demande si c'est abandonné") {
        posee(); fa.entrees.clear(); synchro(); synchro(); demarrer(); synchro()
        fa.entrees.isEmpty() && questions().size == 1 && texte() == "« Visite » n'est plus dans ton agenda : tu l'abandonnes ?"
    },
    Cas("main : supprimée puis « Abandonner »") {
        posee(); fa.entrees.clear(); synchro(); repondre(ABANDONNER); synchro()
        chose("c1").etat == EtatChose.ABANDONNEE && fa.entrees.isEmpty() && registre.traces.isEmpty()
    },
    Cas("main : supprimée puis « Garder », jamais recréée ; une nouvelle date, si") {
        posee(); fa.entrees.clear(); synchro(); repondre(GARDER); synchro(); synchro()
        val rien = fa.entrees.isEmpty() && chose("c1").etat == EtatChose.OUVERTE && questions().size == 1
        reporter("c1", JEUDI); synchro()
        rien && seule().debut == JEUDI
    },
    Cas("synchro : ligne remplacée, marque gardée") {
        fa.remplacer(posee().id, marque = true); synchro(); reporter("c1", JEUDI); synchro()
        seule().debut == JEUDI && questions().isEmpty() && fa.ecritures == 2
    },
    Cas("synchro : ligne remplacée et marque perdue, ni doublon ni geste") {
        fa.remplacer(posee().id, marque = false); synchro(); synchro()
        fa.entrees.size == 1 && fa.ecritures == 1 && questions().isEmpty()
    },
    Cas("synchro : ligne remplacée, reconnue par son identité serveur") {
        val id = posee().id
        fa.entrees[id] = fa.entrees.getValue(id).copy(synchro = "srv1"); synchro()
        fa.remplacer(id, marque = false); reporter("c1", JEUDI); synchro()
        seule().debut == JEUDI && questions().isEmpty()
    },
    Cas("synchro : marque perdue, même ligne : toujours la nôtre") {
        fa.perdreLaMarque(posee().id); reporter("c1", JEUDI); synchro()
        seule().debut == JEUDI && fa.entrees.size == 1
    },
    Cas("synchro : un identifiant réutilisé par une autre entrée n'est pas touché") {
        val id = posee().id
        fa.entrees.clear(); fa.aLui(id, "Anniversaire", JEUDI); val avant = seule()
        finir("c1"); synchro()
        seule() == avant
    },
    Cas("synchro : notre copie en double est retirée") {
        val e = posee(); fa.entrees["copie"] = e.copy(id = "copie"); synchro()
        seule().id == e.id
    },
    Cas("panne : réponse perdue, pas de doublon") {
        fa.panne = Genre.PANNE; fa.effet = true
        noter("c1", "Visite", MARDI); val r = essai(); synchro()
        r == null && fa.entrees.size == 1 && fa.ecritures == 1
    },
    Cas("panne : création perdue puis chose déplacée, aucune question") {
        fa.panne = Genre.PANNE; fa.effet = true
        noter("c1", "Visite", MARDI); essai(); planifier("c1", JEUDI); synchro()
        seule().debut == JEUDI && questions().isEmpty()
    },
    Cas("panne : déplacement perdu puis redéplacé, aucune question") {
        posee(); fa.panne = Genre.PANNE; fa.effet = true
        planifier("c1", JEUDI); essai(); planifier("c1", JEUDI + H); synchro()
        seule().debut == JEUDI + H && questions().isEmpty()
    },
    Cas("panne : effacement perdu puis chose rouverte, recréée sans question") {
        posee(); fa.panne = Genre.PANNE; fa.effet = true
        finir("c1"); essai(); rouvrir("c1"); synchro()
        fa.entrees.size == 1 && questions().isEmpty()
    },
    Cas("panne : rien n'a eu lieu, créée à la passe suivante") {
        fa.panne = Genre.PANNE
        noter("c1", "Visite", MARDI); essai(); synchro()
        fa.entrees.size == 1
    },
    Cas("panne : coupure à la deuxième écriture, puis redémarrage") {
        noter("c1", "a", MARDI); synchro()
        noter("c2", "b", MARDI + H); noter("c3", "c", MARDI + 2 * H)
        fa.panne = Genre.PANNE; essai(); demarrer(); synchro()
        fa.entrees.values.map { it.chose }.sortedBy { it } == listOf("c1", "c2", "c3")
    },
    Cas("panne : permission retirée en cours de route") {
        posee(); fa.coupure = Genre.REFUS
        reporter("c1", JEUDI); val r = essai()
        fa.coupure = null; synchro()
        r == null && seule().debut == JEUDI && questions().isEmpty()
    },
    Cas("agenda supprimé : rien n'est conclu, rien n'est écrit") {
        posee(); fa.calendriers.removeAll { it.id == "perso" }; fa.entrees.clear()
        synchro()
        fa.entrees.isEmpty() && questions().isEmpty() && registre.traces.size == 1
    },
    Cas("agenda supprimé : un autre choisi, les choses y sont remises sans question") {
        posee(); fa.calendriers.removeAll { it.id == "perso" }; fa.entrees.clear()
        cible = "autre"; synchro()
        seule().agenda == "autre" && questions().isEmpty()
    },
    Cas("autre agenda choisi : nos entrées déménagent") {
        posee(); cible = "autre"; synchro()
        seule().agenda == "autre" && seule().chose == "c1"
    },
    Cas("débrancher en retirant : les nôtres seulement") {
        fa.aLui("x", "Visite", JEUDI)
        noter("c1", "Visite", MARDI); synchro(); noter("c2", "b", JEUDI); synchro()
        retirerTout()
        fa.entrees.keys == setOf("x") && registre.traces.isEmpty()
    },

    Cas("réveil : 7 h demandé à 10 h, pour demain, jamais dit réglé") {
        val s = horloge(Action.PoserReveil(7, 0, ""), "réveille-moi à 7h")
        s.etat == EtatSonnerie.DEMANDE && s.resultat.message == "Réveil à 7 h demain, demandé à l'Horloge." &&
            fh.demandes == listOf("reveil 7:0") && evts(FAITE).isEmpty() &&
            pourquoiAction(coeur, s.resultat.evenement!!, at)?.second == "Tu me l'as demandé : « réveille-moi à 7h »."
    },
    Cas("minuteur : durée dite, bornée à 24 h") {
        horloge(Action.LancerMinuteur(5400, "")).resultat.message == "Minuteur de 1 h 30 min, demandé à l'Horloge." &&
            horloge(Action.LancerMinuteur(90_000, "")).etat == EtatSonnerie.ECHEC && fh.demandes.size == 1
    },
    Cas("horloge absente : dit") {
        fh.panne = Genre.INTROUVABLE
        horloge(Action.PoserReveil(7, 0, "")).etat == EtatSonnerie.SANS_HORLOGE
    },
    Cas("réveil dans moins de 24 h : demandé tout de suite") {
        rappelDeReveil(quand("2027-01-05", "09:00"), at, PARIS) == null &&
            rappelDeReveil(quand("2027-01-04", "18:00"), at, PARIS) == null
    },
    Cas("réveil au-delà : rappel la veille à 20 h") {
        rappelDeReveil(quand("2027-01-07", "06:45"), at, PARIS) == quand("2027-01-06", "20:00") &&
            rappelDeReveil(quand("2027-01-05", "11:00"), at, PARIS) == quand("2027-01-04", "20:00")
    },
    Cas("réveil du soir au-delà : rappel après l'heure de la veille") {
        rappelDeReveil(quand("2027-01-06", "22:00"), at, PARIS) == quand("2027-01-05", "22:05")
    },
    Cas("changement d'heure : 2 h 30 la nuit du passage à l'été devient 3 h 30") {
        prochaineFois(2, 30, quand("2027-03-28", "01:00"), PARIS).toInstant().toEpochMilli() == quand("2027-03-28", "03:30")
    },
    Cas("changement d'heure : 7 h la veille, 8 h de sommeil au printemps, 10 à l'automne") {
        prochaineFois(7, 0, quand("2027-03-27", "22:00"), PARIS).toInstant().toEpochMilli() == quand("2027-03-27", "22:00") + 8 * H &&
            prochaineFois(7, 0, quand("2027-10-30", "22:00"), PARIS).toInstant().toEpochMilli() == quand("2027-10-30", "22:00") + 10 * H
    },
    Cas("changement d'heure : le rappel de la veille reste à 20 h") {
        rappelDeReveil(quand("2027-03-29", "07:00"), quand("2027-03-26"), PARIS) == quand("2027-03-28", "20:00")
    },
    Cas("agenda à travers un changement d'heure : l'instant est gardé") {
        noter("c1", "a", quand("2027-03-28", "15:00")); synchro()
        seule().debut == quand("2027-03-28", "15:00") && seule().fin - seule().debut == 30 * MIN
    },

    Cas("lecture : refusés, annulés et les nôtres exclus") {
        val o = listOf(
            Occurrence("1", "Réunion", MARDI, MARDI + H, false),
            Occurrence("2", "Refusée", MARDI, MARDI + H, false, refusee = true),
            Occurrence("3", "Annulée", MARDI, MARDI + H, false, annulee = true),
            Occurrence("4", "La nôtre", MARDI, MARDI + H, false),
            Occurrence("5", "Visite", MARDI, MARDI + H, false),
        )
        rendezVous(o, setOf("4"), setOf(empreinte("Visite") to MARDI), at, PARIS).map { it.titre } == listOf("Réunion")
    },
    Cas("lecture : journée entière ramenée aux jours d'ici, récurrent répété") {
        val jour = { j: Int -> java.time.LocalDate.of(2027, 1, j).toEpochDay() * 86_400_000 }
        val o = listOf(
            Occurrence("1", "Hier", jour(3), jour(4), true),
            Occurrence("2", "Aujourd'hui", jour(4), jour(5), true),
            Occurrence("3", "Cours", MARDI, MARDI + H, false),
            Occurrence("3", "Cours", MARDI + 24 * H, MARDI + 25 * H, false),
        )
        val r = rendezVous(o, emptySet(), emptySet(), at, PARIS)
        r.map { it.titre } == listOf("Aujourd'hui", "Cours", "Cours") && r[0].debut == quand("2027-01-04", "00:00")
    },
    Cas("doublon : l'événement reçu est déjà là, rien n'est écrit et il n'est jamais touché") {
        fa.aLui("ics", "RESERVATION GOLF DE PONT-VERT 18 TROUS", MARDI + 5 * MIN)
        val recu = fa.entrees.getValue("ics")
        noter("c1", "Partie de golf avec Camille", MARDI); synchro(); demarrer(); synchro()
        val rattachee = fa.entrees.values.single() == recu && fa.ecritures == 0 && registre.traces.getValue("c1").rattachee
        finir("c1"); synchro(); retirerTout()
        rattachee && fa.entrees["ics"] == recu && registre.traces.isEmpty()
    },
    Cas("doublon : l'événement reçu arrive après, notre entrée part, la sienne reste") {
        noter("c1", "Golf avec Camille", MARDI); synchro()
        val avant = fa.entrees.size == 1
        fa.aLui("ics", "Golf de Pont-Vert : départ 15 h 00", MARDI)
        val recu = fa.entrees.getValue("ics")
        synchro(); synchro()
        avant && fa.entrees.values.single() == recu && registre.traces.getValue("c1").rattachee && questions().isEmpty()
    },
    Cas("doublon : notre entrée retouchée à la main reste") {
        noter("c1", "Golf avec Camille", MARDI); synchro()
        fa.aLaMain(fa.entrees.keys.single(), titre = "Golf, prendre les balles")
        fa.aLui("ics", "Golf de Pont-Vert", MARDI)
        synchro(); fa.entrees.size == 2
    },
    Cas("doublon : autre sujet à la même heure, ou même sujet à 20 minutes, les deux sont écrits") {
        fa.aLui("ics", "Dentiste", MARDI)
        fa.aLui("ics2", "Golf de Pont-Vert", JEUDI + 20 * MIN)
        noter("c1", "Appeler le garage", MARDI); noter("c2", "Golf avec Camille", JEUDI); synchro()
        fa.entrees.values.count { it.chose != null } == 2
    },
    Cas("doublon : le départ a sa propre entrée de 15 minutes, même tout près du rendez-vous") {
        fa.aLui("ics", "Golf de Pont-Vert", MARDI)
        noter("c1", "Départ golf Pont-Vert", MARDI - 15 * MIN); synchro()
        val d = fa.entrees.values.single { it.chose == "c1" }
        d.debut == MARDI - 15 * MIN && d.fin - d.debut == 15 * MIN
    },
    Cas("doublon : la chose change d'heure, le lien tombe et notre entrée est écrite") {
        fa.aLui("ics", "Golf de Pont-Vert", MARDI)
        val recu = fa.entrees.getValue("ics")
        noter("c1", "Golf avec Camille", MARDI); synchro()
        reporter("c1", JEUDI); synchro()
        fa.entrees["ics"] == recu && fa.entrees.values.single { it.chose == "c1" }.debut == JEUDI
    },
    Cas("doublon : la phrase du golf, même si l'IA rend deux actes") {
        fa.aLui("ics", "Golf de Pont-Vert - Parcours 18 trous", quand("2027-01-05", "11:30"))
        noter("c1", "Partie de golf avec Camille", quand("2027-01-05", "11:30"))
        noter("c2", "Départ golf Pont-Vert", quand("2027-01-05", "10:00"))
        synchro()
        fa.entrees.values.map { it.titre to it.debut }.sortedBy { it.second } == listOf(
            "Départ golf Pont-Vert" to quand("2027-01-05", "10:00"),
            "Golf de Pont-Vert - Parcours 18 trous" to quand("2027-01-05", "11:30"),
        )
    },
    Cas("lecture : un événement rattaché n'est pas montré en plus de la chose, ses autres fois si") {
        val o = listOf(
            Occurrence("1", "Golf de Pont-Vert", MARDI, MARDI + H, false),
            Occurrence("1", "Golf de Pont-Vert", MARDI + 24 * H, MARDI + 25 * H, false),
        )
        rendezVous(o, emptySet(), emptySet(), at, PARIS, rattaches = setOf("1" to MARDI)).single().debut == MARDI + 24 * H
    },
    Cas("lecture : la journée entière tient à l'ouest du méridien") {
        val zone = java.time.ZoneId.of("America/Montreal")
        val d = java.time.LocalDate.of(2027, 1, 4)
        val midi = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val r = rendezVous(
            listOf(Occurrence("1", "Férié", d.toEpochDay() * 86_400_000, (d.toEpochDay() + 1) * 86_400_000, true)),
            emptySet(), emptySet(), midi, zone,
        )
        r.single().debut == d.atStartOfDay(zone).toInstant().toEpochMilli()
    },
)

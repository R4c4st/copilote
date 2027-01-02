package fr.rc4st.assistant

import fr.rc4st.assistant.agenda.EtatAgenda
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.organisation.Colis
import fr.rc4st.assistant.organisation.Espace
import fr.rc4st.assistant.organisation.LigneTiroir
import fr.rc4st.assistant.organisation.Moment
import fr.rc4st.assistant.organisation.Statut
import fr.rc4st.assistant.organisation.Tache
import fr.rc4st.assistant.organisation.VueTiroir
import fr.rc4st.assistant.ui.EtatUi

/** Un panneau rempli, aux noms inventés. */
fun panneau(agenda: AgendaDuTelephone? = null) = EtatUi(
    maintenant = CerveauDemo.maintenant,
    zone = CerveauDemo.zone,
    flux = CerveauDemo.flux,
    pret = true,
    agenda = EtatAgenda(actif = agenda != null, cible = agenda),
    tiroir = VueTiroir(
        lignes = listOf(
            LigneTiroir("rdv:e1", "Réunion d'agence", "rendez-vous · 14 h 00", Moment.MAINTENANT, null, evenement = "e1"),
            ligne("devis", "Envoyer le devis", "16 h 30", Moment.MAINTENANT, Espace.PRO, urgent = true),
            ligne("soeur", "Rappeler ma sœur", "appel · 18 h 30", Moment.SOIR, Espace.PERSO),
            ligne("badges", "Commander les badges", "", Moment.AUJOURDHUI, Espace.PRO),
        ),
        colis = listOf(Colis("c1", Statut.DISPO, transporteur = "Chronopost", code = "482913", lieu = "Tabac des Tilleuls")),
        faites = 3,
        reglees = listOf(
            Tache("f1", "Réserver la salle"), Tache("f2", "Poster le courrier"), Tache("f3", "Appeler Camille"),
        ),
    ),
)

fun ligne(id: String, titre: String, detail: String, moment: Moment, espace: Espace, urgent: Boolean = false) =
    LigneTiroir(id, titre, detail, moment, espace, urgent, tache = Tache(id, titre, espace = espace))

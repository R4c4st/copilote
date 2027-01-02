package fr.rc4st.assistant.modeles

import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val CONSIGNE_RELECTURE =
    "Tu es relecteur. Signale les erreurs, oublis et risques de l'ébauche, sans la réécrire. Garde les pseudonymes tels quels."

private class Annule : RuntimeException()

private val SANS_FRAIS = setOf(Issue.QUOTA, Issue.CLE_INVALIDE, Issue.INJOIGNABLE, Issue.RECHERCHE_FERMEE)

/** Pour le coupe-circuit : nul, cela ne dit rien du fournisseur. */
private fun succes(issue: Issue) = when (issue) {
    Issue.ANNULEE, Issue.INJOIGNABLE, Issue.RECHERCHE_FERMEE -> null
    Issue.REUSSIE, Issue.REFUS -> true
    else -> false
}

private fun issue(e: ErreurFournisseur) = when (e) {
    is ErreurFournisseur.Delai -> Issue.DELAI
    is ErreurFournisseur.Quota -> Issue.QUOTA
    is ErreurFournisseur.Refus -> Issue.REFUS
    is ErreurFournisseur.Panne -> Issue.PANNE
    is ErreurFournisseur.CleInvalide -> Issue.CLE_INVALIDE
    is ErreurFournisseur.Injoignable -> Issue.INJOIGNABLE
    is ErreurFournisseur.RechercheFermee -> Issue.RECHERCHE_FERMEE
}

class Routeur(
    fournisseurs: List<Fournisseur>,
    private val config: Configuration,
    private val masque: Masque,
    private val signaler: (Signal) -> Unit = {},
    private val tracer: (Trace) -> Unit = {},
    private val chrono: () -> Long = System::currentTimeMillis,
    registre: Registre? = null,
) {
    val budget = Budget(config, signaler, registre)
    private val circuit = CoupeCircuit(registre)
    private val parId = fournisseurs.associateBy { it.id }

    private class Essai(
        val issue: Issue, val texte: String = "", val transmis: String = "",
        val appels: List<Appel> = emptyList(), val suite: Any? = null,
    )

    /** La clé a changé : les échecs d'avant ne comptent plus. */
    fun oublierPannes() = circuit.oublier()

    private fun autorises(role: Role) =
        config.roles[role]?.fournisseurs.orEmpty().filter { it in parId && it in config.accords }

    fun demander(
        role: Role,
        demande: Demande,
        at: Long,
        surMorceau: ((String) -> Unit)? = null,
        annulation: Annulation = Annulation(),
    ): Resultat {
        require(role != Role.RELECTURE) { "La relecture passe par relire()" }
        val liste = autorises(role)
        if (liste.isEmpty()) return Echec(Motif.AUCUN_AUTORISE)
        var precedent: String? = null
        var appele = false
        var plafond = false
        var ecarte = false
        var derniere: Issue? = null
        for ((rang, id) in liste.withIndex()) {
            if (annulation.annulee) return Echec(Motif.ANNULE)
            val accord = config.accords.getValue(id)
            if (demande.sensibilite > accord.sensibiliteMax) { precedent = id; continue }
            // Tout autre que le titulaire du rôle ne reçoit que la version masquée.
            val session = if (rang > 0) masque.session(demande.systeme, demande.texte) else null
            val envoi = if (session == null) demande else
                demande.copy(systeme = session.masquer(demande.systeme), texte = session.masquer(demande.texte))
            val reservation = budget.reserver(role, coutMaximal(accord.tarif, envoi), at)
            if (reservation == null) { plafond = true; precedent = id; continue }
            if (!circuit.admet(id, at)) {
                budget.regulariser(reservation, 0)
                ecarte = true; precedent = id; continue
            }
            appele = true
            val essai = appeler(role, id, envoi, reservation, at, session, surMorceau, annulation, precedent)
            derniere = essai.issue
            when {
                essai.issue == Issue.REUSSIE -> return Proposition(essai.texte, id, Etat.COMPLETE, essai.appels, essai.suite)
                essai.issue == Issue.ANNULEE ->
                    return if (essai.transmis.isEmpty()) Echec(Motif.ANNULE) else Proposition(essai.transmis, id, Etat.ANNULEE)
                essai.transmis.isNotEmpty() -> return Proposition(essai.transmis, id, Etat.INTERROMPUE)
                essai.issue == Issue.REFUS -> return Echec(Motif.REFUS_DU_MODELE, essai.issue)
                else -> precedent = id
            }
        }
        return Echec(
            when {
                appele -> Motif.INDISPONIBLE
                plafond -> Motif.PLAFOND
                ecarte -> Motif.INDISPONIBLE
                else -> Motif.SENSIBILITE
            },
            derniere,
        )
    }

    /**
     * Une recherche sur internet, comptée dans le budget du rôle, réservée avant de partir. La question seule
     * part. [Echec] si elle n'a rien donné.
     */
    fun chercher(
        question: String, at: Long, delaiMs: Long, annulation: Annulation = Annulation(), approfondie: Boolean = false,
    ): Resultat {
        val id = autorises(Role.RAPIDE).firstOrNull() ?: return Echec(Motif.AUCUN_AUTORISE)
        val tarif = config.accords.getValue(id).tarif
        val reservation = budget.reserver(Role.RAPIDE, coutMaximalRecherche(tarif) * if (approfondie) 2 else 1, at) ?: return Echec(Motif.PLAFOND)
        // Son propre coupe-circuit : une recherche en panne ne coupe pas la compréhension.
        val voie = "$id/recherche"
        if (!circuit.admet(voie, at)) {
            budget.regulariser(reservation, 0)
            return Echec(Motif.INDISPONIBLE)
        }
        val jour = Instant.ofEpochMilli(at).atZone(config.fuseau)
            .format(DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.FRENCH))
        val debut = chrono()
        var reponse: Reponse? = null
        var issue = try {
            val f = parId.getValue(id)
            reponse = if (approfondie) f.approfondir(question, jour, delaiMs, annulation)
            else f.chercher(question, jour, delaiMs, annulation)
            Issue.REUSSIE
        } catch (e: ErreurFournisseur) {
            issue(e)
        } catch (_: Exception) {
            Issue.PANNE
        }
        if (annulation.annulee) issue = Issue.ANNULEE
        val cout = reponse?.let { cout(tarif, it.jetonsEntree, it.jetonsCache, it.jetonsSortie, it.jetonsEcrits) + it.recherches * tarif.recherche }
            ?: if (issue in SANS_FRAIS) 0 else reservation.montant
        // Coupée, sa dépense n'est pas connue : la réservation reste.
        budget.regulariser(reservation, if (reponse?.partielle == true) reservation.montant else cout)
        circuit.noter(voie, succes(issue), at)
        tracer(Trace(Role.RAPIDE, voie, chrono() - debut, cout, issue, null))
        val texte = reponse?.texte.orEmpty()
        return if (issue == Issue.REUSSIE && texte.isNotBlank()) Proposition(texte, id, Etat.COMPLETE, pages = reponse?.pages.orEmpty())
        else Echec(Motif.INDISPONIBLE, issue)
    }

    /** Une seule passe, un seul relecteur d'un autre éditeur ; l'ébauche n'est pas modifiée. */
    fun relire(demande: Demande, ebauche: Proposition, at: Long): Relecture {
        val auteur = config.accords[ebauche.auteur]?.editeur
            ?: return Relecture.NonRelue(Motif.AUCUN_AUTORISE)
        val autres = autorises(Role.RELECTURE).filter { config.accords.getValue(it).editeur != auteur }
        if (autres.isEmpty()) return Relecture.NonRelue(Motif.AUCUN_AUTORISE)
        val id = autres.firstOrNull { demande.sensibilite <= config.accords.getValue(it).sensibiliteMax }
            ?: return Relecture.NonRelue(Motif.SENSIBILITE)

        val texte = "Demande :\n${demande.systeme}\n${demande.texte}\n\nÉbauche :\n${ebauche.texte}"
        // Un nom que le masque ne connaît pas : on renonce plutôt que de l'envoyer.
        if (masque.restesSuspects(texte).isNotEmpty()) return Relecture.NonRelue(Motif.NOM_INCONNU)
        val session = masque.session(texte)
        val envoi = demande.copy(systeme = CONSIGNE_RELECTURE, texte = session.masquer(texte))
        val reservation = budget.reserver(Role.RELECTURE, coutMaximal(config.accords.getValue(id).tarif, envoi), at)
            ?: return Relecture.NonRelue(Motif.PLAFOND)
        if (!circuit.admet(id, at)) {
            budget.regulariser(reservation, 0)
            return Relecture.NonRelue(Motif.INDISPONIBLE)
        }
        val essai = appeler(Role.RELECTURE, id, envoi, reservation, at, session, null, Annulation(), null)
        return when (essai.issue) {
            Issue.REUSSIE -> Relecture.Remarques(essai.texte, id)
            Issue.REFUS -> Relecture.NonRelue(Motif.REFUS_DU_MODELE)
            else -> Relecture.NonRelue(Motif.INDISPONIBLE)
        }
    }

    private fun appeler(
        role: Role, id: String, envoi: Demande, reservation: Budget.Reservation, at: Long,
        session: Masque.Session?, surMorceau: ((String) -> Unit)?, annulation: Annulation, repliDe: String?,
    ): Essai {
        val transmis = StringBuilder()
        fun transmettre(s: String) {
            if (s.isEmpty()) return
            transmis.append(s) // avant l'appel : même si l'auditeur échoue, une partie a pu être dite
            surMorceau!!(s)
        }
        val flux = session?.flux()
        val relais: ((String) -> Unit)? = surMorceau?.let {
            { morceau ->
                if (annulation.annulee) throw Annule()
                transmettre(flux?.ajouter(morceau) ?: morceau)
            }
        }
        val debut = chrono()
        var reponse: Reponse? = null
        var issue = try {
            val delai = minOf(config.roles.getValue(role).delaiMs, envoi.delaiMs ?: Long.MAX_VALUE)
            reponse = parId.getValue(id).demander(envoi, delai, relais, annulation)
            if (flux != null && surMorceau != null && !annulation.annulee) transmettre(flux.terminer())
            Issue.REUSSIE
        } catch (e: ErreurFournisseur) {
            issue(e)
        } catch (_: Exception) {
            Issue.PANNE
        }
        if (annulation.annulee) issue = Issue.ANNULEE

        // Sans décompte, on ne sait pas ce qui sera facturé : on garde le maximum, sauf rejet à l'entrée.
        val cout = reponse?.let { cout(config.accords.getValue(id).tarif, it.jetonsEntree, it.jetonsCache, it.jetonsSortie, it.jetonsEcrits) }
            ?: if (issue in SANS_FRAIS) 0 else reservation.montant
        budget.regulariser(reservation, cout)
        circuit.noter(id, succes(issue), at)
        tracer(Trace(role, id, chrono() - debut, cout, issue, repliDe))
        if (issue == Issue.CLE_INVALIDE) signaler(Signal.CleRefusee(id))

        val texte = reponse?.texte.orEmpty()
        return Essai(
            issue, session?.retablir(texte) ?: texte, transmis.toString(), reponse?.appels.orEmpty(), reponse?.suite,
        )
    }
}

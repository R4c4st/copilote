package fr.rc4st.assistant.branchement

import android.content.Context
import fr.rc4st.assistant.cle.CleIllisible
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.sauvegarde.Remplacement
import java.io.File
import java.io.IOException

/*
 * POINT DE BRANCHEMENT DU CERVEAU, le seul.
 * Appelé une fois par processus (voir Appli) : StockFichier verrouille le fichier.
 */
fun ouvrirCerveau(contexte: Context): CerveauReel {
    val dossier = contexte.filesDir
    val journal = File(dossier, "journal")
    return CerveauReel(journal, {
        // Une restauration coupée se termine (ou s'annule) avant toute lecture.
        try {
            Remplacement(dossier).reprendre()
        } catch (e: IOException) {
            throw CleIllisible("La restauration n'a pas pu se terminer.", e)
        }
        CleLocale(dossier, TrousseauAndroid()).obtenir(donneesPresentes = journal.length() > 0)
    })
}

package fr.rc4st.assistant.branchement

import android.content.Context
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.prise.Cerveau
import java.io.File

/*
 * POINT DE BRANCHEMENT DU CERVEAU, le seul.
 * Appelé une fois par processus (voir Appli) : StockFichier verrouille le fichier.
 */
fun ouvrirCerveau(contexte: Context): Cerveau {
    val dossier = contexte.filesDir
    val journal = File(dossier, "journal")
    return CerveauReel(journal, { CleLocale(dossier, TrousseauAndroid()).obtenir(donneesPresentes = journal.length() > 0) })
}

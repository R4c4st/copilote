package fr.rc4st.voix

import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Sur émulateur : vrai téléchargement, vrai moteur, vrai AudioTrack. */
@RunWith(AndroidJUnit4::class)
class VoixSurAndroidTest {
    private fun mesure(texte: String) {
        Log.i("MESURE", texte)
    }

    private class Temoin : SuiviLecture {
        val debut = CountDownLatch(1)
        val fin = CountDownLatch(1)

        @Volatile var niveauMax = 0f

        @Volatile var echec: Throwable? = null

        @Volatile var depart = 0L

        override fun debut() {
            depart = System.nanoTime()
            debut.countDown()
        }

        override fun niveau(valeur: Float) {
            niveauMax = maxOf(niveauMax, valeur)
        }

        override fun fin() = fin.countDown()

        override fun echec(cause: Throwable) {
            echec = cause
            debut.countDown()
            fin.countDown()
        }
    }

    @Test
    fun telechargeDitEtSArrete() {
        val dossier = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "voix")
        var t = System.nanoTime()
        Modele.telecharger(dossier)
        mesure("android telechargement=${(System.nanoTime() - t) / 1_000_000_000}s")
        assertTrue(Modele.verifier(dossier))
        val avant = Debug.getPss() / 1024
        t = System.nanoTime()
        val moteur = MoteurVoix.charger(dossier)
        mesure("android charge=${(System.nanoTime() - t) / 1_000_000}ms memoire=+${Debug.getPss() / 1024 - avant}Mo")

        val temoin = Temoin()
        val lecteur = LecteurFlux(temoin)
        t = System.nanoTime()
        moteur.dire("C'est noté. Appeler le garage, demain à 14 h.", lecteur::ajouter)
        val calcul = (System.nanoTime() - t) / 1_000_000
        lecteur.terminer()
        assertTrue("pas de début", temoin.debut.await(10, TimeUnit.SECONDS))
        assertTrue("pas de fin", temoin.fin.await(30, TimeUnit.SECONDS))
        assertEquals(null, temoin.echec)
        assertTrue("niveau nul", temoin.niveauMax > 0.1f)
        mesure("android son_apres=${(temoin.depart - t) / 1_000_000}ms calcul=${calcul}ms niveau_max=${temoin.niveauMax} memoire=+${Debug.getPss() / 1024 - avant}Mo")

        // Une phrase très courte part aussi.
        val court = Temoin()
        LecteurFlux(court).apply {
            ajouter(FloatArray(1920) { 0.1f })
            terminer()
        }
        assertTrue("le son court n'est pas fini", court.fin.await(10, TimeUnit.SECONDS))
        assertEquals(null, court.echec)

        // Arrêt en pleine lecture.
        val arret = Temoin()
        val coupe = LecteurFlux(arret)
        val annulation = Annulation()
        val calculant = thread {
            moteur.dire("Votre colis vous attend à la boulangerie. Il fera beau demain. Bonne soirée à vous.", coupe::ajouter, annulation)
        }
        assertTrue(arret.debut.await(20, TimeUnit.SECONDS))
        Thread.sleep(200)
        t = System.nanoTime()
        annulation.annuler()
        coupe.arreter()
        val duree = (System.nanoTime() - t) / 1e6
        calculant.join(5_000)
        mesure("android arret_appel=%.1fms calcul_libere=%.0fms".format(duree, (System.nanoTime() - t) / 1e6))
        assertTrue("arrêt trop lent : $duree ms", duree < 50)
        assertEquals(1L, arret.fin.count)

        moteur.fermer()
        mesure("android ferme memoire=+${Debug.getPss() / 1024 - avant}Mo")
    }
}

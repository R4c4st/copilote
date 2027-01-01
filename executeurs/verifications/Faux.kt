package fr.rc4st.assistant.executeurs

class FauxAgenda : ServiceAgenda {
    val calendriers = mutableListOf(
        AgendaDuTelephone("perso", "Perso", "camille@exemple.test", true),
        AgendaDuTelephone("autre", "Autre", "camille@exemple.test", true),
    )
    val entrees = LinkedHashMap<String, Entree>()
    /** Rappels posés sur nos créations : doit rester vide. */
    var ecritures = 0
    private var n = 0

    /** La prochaine écriture échoue ; [effet] : elle a pourtant eu lieu. */
    var panne: Genre? = null
    var effet = false
    var coupure: Genre? = null

    private fun lecture() { coupure?.let { throw Panne(it) } }

    private fun <T> ecriture(geste: () -> T): T {
        lecture()
        val p = panne ?: return geste()
        panne = null
        if (effet) geste()
        throw Panne(p)
    }

    override fun agendas(): List<AgendaDuTelephone> { lecture(); return calendriers.toList() }
    override fun marquees(): List<Entree> { lecture(); return entrees.values.filter { it.chose != null } }
    override fun lire(id: String): Entree? { lecture(); return entrees[id] }
    override fun parSynchro(synchro: String): Entree? { lecture(); return entrees.values.firstOrNull { it.synchro == synchro } }
    override fun debutantA(debut: Long): List<Entree> { lecture(); return entrees.values.filter { it.debut == debut } }

    override fun entre(de: Long, a: Long): List<Entree> { lecture(); return entrees.values.filter { !it.journee && it.debut in de..a } }

    override fun creer(agenda: String, titre: String, debut: Long, fin: Long, chose: String) = ecriture {
        val id = "g${++n}"
        entrees[id] = Entree(id, agenda, titre, debut, fin, chose)
        ecritures++
        id
    }

    override fun deplacer(id: String, debut: Long, fin: Long) = ecriture {
        val e = entrees[id] ?: throw Panne(Genre.INTROUVABLE)
        entrees[id] = e.copy(debut = debut, fin = fin, journee = false)
        ecritures++
        Unit
    }

    override fun effacer(id: String) = ecriture {
        entrees.remove(id) ?: throw Panne(Genre.INTROUVABLE)
        ecritures++
        Unit
    }

    /** Geste de l'utilisateur dans son agenda. */
    fun aLaMain(id: String, titre: String? = null, debut: Long? = null, fin: Long? = null) {
        val e = entrees.getValue(id)
        val d = debut ?: e.debut
        entrees[id] = e.copy(titre = titre ?: e.titre, debut = d, fin = fin ?: (d + e.fin - e.debut))
    }

    /** La synchro remplace la ligne : nouvel identifiant, marque gardée ou non. */
    fun remplacer(id: String, marque: Boolean): String {
        val e = entrees.remove(id)!!
        val neuf = "s${++n}"
        entrees[neuf] = e.copy(id = neuf, chose = e.chose.takeIf { marque })
        return neuf
    }

    fun perdreLaMarque(id: String) { entrees[id] = entrees.getValue(id).copy(chose = null) }
    fun aLui(id: String, titre: String, debut: Long, agenda: String = "perso") {
        entrees[id] = Entree(id, agenda, titre, debut, debut + 3_600_000)
    }
}

class FauxRegistre : RegistreAgenda {
    val traces = LinkedHashMap<String, Trace>()
    override fun lire(): Map<String, Trace> = LinkedHashMap(traces)
    override fun ecrire(chose: String, trace: Trace?) {
        if (trace == null) traces.remove(chose) else traces[chose] = trace
    }
}

class FauxHorloge : ServiceHorloge {
    val demandes = ArrayList<String>()
    var panne: Genre? = null
    override fun reveil(heure: Int, minute: Int, libelle: String) {
        panne?.let { throw Panne(it) }
        demandes += "reveil $heure:$minute"
    }
    override fun minuteur(secondes: Int, libelle: String) {
        panne?.let { throw Panne(it) }
        demandes += "minuteur $secondes"
    }
}

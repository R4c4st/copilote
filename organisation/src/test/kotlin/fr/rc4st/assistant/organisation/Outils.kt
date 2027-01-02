package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

val PARIS: ZoneId = ZoneId.of("Europe/Paris")

/** « 2027-03-10T14:00 » à Paris. */
fun a(quand: String): Long = LocalDateTime.parse(quand).atZone(PARIS).toInstant().toEpochMilli()

fun jour(s: String): LocalDate = LocalDate.parse(s)

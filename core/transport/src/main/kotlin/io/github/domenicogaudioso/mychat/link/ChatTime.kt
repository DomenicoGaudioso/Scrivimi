package io.github.domenicogaudioso.mychat.link

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Date e orari dei messaggi, in italiano, come su WhatsApp. */
object ChatTime {
    private val italian = Locale.ITALIAN
    private val clock = DateTimeFormatter.ofPattern("HH:mm", italian)
    private val dayThisYear = DateTimeFormatter.ofPattern("EEEE d MMMM", italian)
    private val dayOtherYear = DateTimeFormatter.ofPattern("d MMMM yyyy", italian)
    private val shortDate = DateTimeFormatter.ofPattern("dd/MM/yy", italian)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", italian)

    fun day(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** true se prima del messaggio delle [current] va mostrata l'etichetta del giorno. */
    fun startsNewDay(previous: Long?, current: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        current > 0L && (previous == null || previous <= 0L || day(previous, zone) != day(current, zone))

    /** Quante etichette del giorno compaiono in una lista di messaggi (serve per scorrere in fondo). */
    fun dayBreaks(times: List<Long>, zone: ZoneId = ZoneId.systemDefault()): Int =
        times.indices.count { startsNewDay(times.getOrNull(it - 1), times[it], zone) }

    /** "14:32" sotto ogni messaggio. */
    fun clock(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (millis <= 0L) "" else clock.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** Separatore tra i giorni nella chat: "Oggi", "Ieri", "Lunedì 15 dicembre", "3 marzo 2025". */
    fun dayLabel(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val date = day(millis, zone)
        val today = day(now, zone)
        val label = when {
            date == today -> "Oggi"
            date == today.minusDays(1) -> "Ieri"
            date.year == today.year -> dayThisYear.format(date)
            else -> dayOtherYear.format(date)
        }
        return label.replaceFirstChar { it.titlecase(italian) }
    }

    /** Orario nella lista chat: oggi l'ora, poi "Ieri", il giorno della settimana, infine la data. */
    fun listLabel(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0L) return ""
        val date = day(millis, zone)
        val today = day(now, zone)
        val days = ChronoUnit.DAYS.between(date, today)
        val label = when {
            days <= 0L -> clock(millis, zone)
            days == 1L -> "Ieri"
            days < 7L -> weekday.format(date)
            else -> shortDate.format(date)
        }
        return label.replaceFirstChar { it.titlecase(italian) }
    }
}

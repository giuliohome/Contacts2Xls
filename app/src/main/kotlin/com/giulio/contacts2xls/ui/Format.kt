package com.giulio.contacts2xls.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Le iniziali da mettere nel disco: la prima e l'ultima parola. Vuoto se il nome non ha lettere, per esempio se è un numero. */
fun initials(name: String): String {
    val first = name.split(' ', '\u00A0').mapNotNull { word -> word.firstOrNull()?.let { word.codePointAt(0) } }.filter(Character::isLetter)
    val shown = if (first.size > 1) listOf(first.first(), first.last()) else first
    return shown.joinToString("") { String(Character.toChars(Character.toUpperCase(it))) }
}

/** Un numero va a capo solo intero: gli spazi che ha dentro non si spezzano. */
fun String.unbroken(): String = replace(' ', '\u00A0')

/** Un testo andato a capo per uno schermo largo: ogni paragrafo torna una riga sola, che va a capo dove serve qui. */
fun String.rewrapped(): String =
    split(BLANK_LINES).joinToString("\n\n") { paragraph -> paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") }.trim()

private val BLANK_LINES = Regex("""\n[ \t]*\n""")

/** Quanti giorni fa era [at], contando le mezzanotti. */
fun daysAgo(at: Long, now: Long, zone: ZoneId): Long = ChronoUnit.DAYS.between(dayOf(at, zone), dayOf(now, zone))

fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** Il giorno dentro il nome di un file: niente maiuscole e niente spazi, così va bene dovunque lo si salvi. */
fun LocalDate.inFileName(pattern: String, locale: Locale): String =
    format(DateTimeFormatter.ofPattern(pattern, locale)).lowercase(locale).replace(' ', '-')

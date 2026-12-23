package com.giulio.contacts2xls.ui

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `le iniziali sono quelle della prima e dell'ultima parola`() {
        assertEquals("BL", initials("Beatrice Lodi"))
        assertEquals("AR", initials("anna maria Rossi"))
        assertEquals("E", initials("Elettricista"))
        assertEquals("ÈÒ", initials("  èlia  òscar "))
    }

    @Test
    fun `quello che non è una lettera non conta`() {
        assertEquals("MU", initials("Marta (ufficio) Uno"))
        assertEquals("I", initials("3 Italia"))
        assertEquals("", initials("+39 333 1234567"))
        assertEquals("", initials(""))
        assertEquals("", initials("\uD83D\uDE80"))
    }

    @Test
    fun `una lettera fuori dal piano base non si spezza`() = assertEquals("\uD801\uDC00", initials("\uD801\uDC28bc"))

    @Test
    fun `un testo andato a capo per un altro schermo torna a paragrafi`() {
        assertEquals("Prima riga e seconda.\n\nAltro paragrafo.", "\n  Prima riga\n  e seconda.\n \n\nAltro\nparagrafo.\n".rewrapped())
    }

    @Test
    fun `i giorni si contano a mezzanotte`() {
        val rome = ZoneId.of("Europe/Rome")
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(rome).toInstant().toEpochMilli()

        assertEquals(0, daysAgo(at(22, 0), now = at(22, 23), rome))
        assertEquals(1, daysAgo(at(21, 23), now = at(22, 0), rome))
        assertEquals(12, daysAgo(at(10, 12), now = at(22, 11), rome))
    }

    @Test
    fun `il giorno nel nome del file segue la lingua`() {
        val day = LocalDate.of(2026, 12, 22)
        assertEquals("22-dicembre", day.inFileName("d-MMMM", Locale.ITALIAN))
        assertEquals("december-22", day.inFileName("MMMM-d", Locale.ENGLISH))
    }
}

package com.giulio.contacts2xls.ui

import com.giulio.contacts2xls.data.Person
import com.giulio.contacts2xls.data.Phone
import com.giulio.contacts2xls.data.Account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChoiceTest {

    private val people = List(8) { row -> person(id = 10L + row, "Persona $row", "333 000000$row") }

    private fun chosen(vararg rows: Int) = rows.map { people[it].id }.toSet()

    @Test
    fun `un tratto è fatto di righe vicine tutte scelte`() {
        val chosen = chosen(1, 2, 3, 6)
        assertEquals(1..3, people.runAround(2, chosen))
        assertEquals(6..6, people.runAround(6, chosen))
        assertNull(people.runAround(5, chosen))
        assertEquals(0..7, people.runAround(0, chosen(0, 1, 2, 3, 4, 5, 6, 7)))
    }

    @Test
    fun `tirando in giù si aggiunge, risalendo si toglie`() {
        val before = chosen(1, 2, 3, 6)
        assertEquals(chosen(1, 2, 3, 4, 5, 6), people.pulled(before, from = 3, to = 5))
        assertEquals(before, people.pulled(before, from = 3, to = 3))
        assertEquals(chosen(1, 6), people.pulled(before, from = 3, to = 1))
    }

    @Test
    fun `chi era già scelto più in là lo resta anche se si torna indietro`() {
        val before = chosen(1, 5)
        val far = people.pulled(before, from = 1, to = 6)
        assertEquals(chosen(1, 2, 3, 4, 5, 6), far)
        assertEquals(before, people.pulled(before, from = 1, to = 1))
    }

    @Test
    fun `trascinando si sceglie nei due sensi`() {
        assertEquals(chosen(0, 3, 4, 5), people.swept(chosen(0), from = 5, to = 3))
        assertEquals(chosen(0, 3, 4, 5), people.swept(chosen(0), from = 3, to = 5))
    }

    @Test
    fun `nel file si va in ordine di elenco`() {
        val places = people.placesInFile(chosen(6, 1, 3))
        assertEquals(mapOf(people[1].id to 1, people[3].id to 2, people[6].id to 3), places)
    }

    @Test
    fun `si cerca per inizio di parola`() {
        val book = listOf(person(1, "Anna Bianchi"), person(2, "Bruno Savelli"), person(3, "Fabbri (bar)"))
        assertEquals(listOf(1L, 3L), book.matching("b").map { it.id }.filter { it != 2L })
        assertEquals(listOf(1L), book.matching("BIAN").map { it.id })
        assertEquals(listOf(3L), book.matching(" bar ").map { it.id })
        assertEquals(emptyList<Long>(), book.matching("nna").map { it.id })
        assertEquals(book, book.matching("  "))
    }

    @Test
    fun `si cerca per pezzo di numero, comunque sia scritto`() {
        val book = listOf(person(1, "Anna", "+39 333 123-4567"), person(2, "Bar 2", "02 5550 0112"))
        assertEquals(listOf(1L), book.matching("3331").map { it.id })
        assertEquals(listOf(1L), book.matching("333 12").map { it.id })
        assertEquals(listOf(2L), book.matching("bar 2").map { it.id })
    }

    private fun person(id: Long, name: String, vararg numbers: String) =
        Person(id, lookupKey = "$id", name, numbers.map { Phone(it, label = "", Account.None) })
}

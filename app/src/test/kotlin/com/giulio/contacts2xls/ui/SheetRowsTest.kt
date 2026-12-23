package com.giulio.contacts2xls.ui

import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Entry
import com.giulio.contacts2xls.data.Outcome
import com.giulio.contacts2xls.data.Standing
import com.giulio.contacts2xls.data.person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetRowsTest {

    private var id = 0

    private fun row(name: String, standing: Standing, chosen: Boolean = standing == Standing.New || standing is Standing.NewNumber) =
        ComparedRow(++id, Entry(name, "333 000000$id"), standing, chosen)

    private val newNumber = Standing.NewNumber(person("Bruno", "02 1234567"))

    private fun List<SheetItem>.inWords() = map {
        when (it) {
            is SheetItem.Title -> "${it.outcome} ${it.count}"
            is SheetItem.Line -> it.row.entry.name
        }
    }

    @Test
    fun `le righe si raggruppano per quello che succederà, e dentro restano in ordine`() {
        val rows = listOf(
            row("Dario", Standing.Present),
            row("Bruno", newNumber),
            row("Carla", Standing.New),
            row("Elena", Standing.Incomplete),
            row("Anna", Standing.New),
        )

        assertEquals(
            listOf("NEW 2", "Carla", "Anna", "NEW_NUMBER 1", "Bruno", "TO_CHECK 1", "Elena", "PRESENT 1", "Dario"),
            rows.grouped().inWords(),
        )
    }

    @Test
    fun `chi ha due numeri è un contatto solo, ma i numeri nuovi si contano tutti`() {
        assertEquals("NEW 1", listOf(row("Anna", Standing.New), row("Anna", Standing.New)).grouped().inWords().first())
        assertEquals("NEW_NUMBER 2", listOf(row("Bruno", newNumber), row("Bruno", newNumber)).grouped().inWords().first())
    }

    @Test
    fun `si sceglie solo quello che si può importare`() {
        val rows = listOf(row("Anna", Standing.OtherName(person("Anna Rossi"))), row("Bruno", Standing.Repeated), row("", Standing.Incomplete))

        val title = rows.grouped().first() as SheetItem.Title

        assertEquals(3, title.count)
        assertEquals(listOf("Anna"), title.importable.map { it.entry.name })
    }

    @Test
    fun `il gruppo cambia quando il suo titolo è passato`() {
        val items = listOf(row("Anna", Standing.New), row("Bruno", newNumber)).grouped()

        // NEW, Anna, NEW_NUMBER, Bruno
        assertEquals(
            listOf(Outcome.NEW, Outcome.NEW, Outcome.NEW, Outcome.NEW_NUMBER),
            items.indices.map { items.titleAt(it)?.outcome },
        )
        assertEquals(null, emptyList<SheetItem>().titleAt(0))
    }

    @Test
    fun `una riga trova il suo posto senza trascinarsi l'elenco`() {
        val row = row("Anna", Standing.Unknown)

        assertNotEquals(SheetItem.Line(row).key, SheetItem.Line(row.copy(standing = Standing.New)).key)
        assertEquals(SheetItem.Line(row.copy(standing = Standing.Present)).key, SheetItem.Line(row.copy(standing = Standing.New)).key)
    }

    @Test
    fun `la terra copre una riga nuova intera, e di chi c'è già solo il numero`() {
        val anna = SheetItem.Line(row("Anna", Standing.New))
        val bruno = SheetItem.Line(row("Bruno", newNumber))
        val left = SheetItem.Line(row("Carla", Standing.New, chosen = false))

        assertTrue(anna.startsAshore && anna.endsAshore)
        assertTrue(!bruno.startsAshore && bruno.endsAshore)
        assertFalse(left.startsAshore || left.endsAshore)
        assertFalse(null.startsAshore || null.endsAshore)
    }
}

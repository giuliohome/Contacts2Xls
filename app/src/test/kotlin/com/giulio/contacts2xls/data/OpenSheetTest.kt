package com.giulio.contacts2xls.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSheetTest {

    private val anna = Entry("Anna Bianchi", "333 1234567")
    private val bruno = Entry("Bruno Neri", "333 7654321")
    private val carla = Entry("Carla Verdi", "02 1234567")

    private fun sheet(vararg entries: Entry) =
        OpenSheet.of("content://foglio", "foglio.xlsx", ExcelFormat.XLSX, writable = true, entries.toList())

    private fun OpenSheet.chosen(vararg people: Person) =
        comparedWith(PhoneIndex(people.toList())).filter { it.chosen }.map { it.entry.name }

    @Test
    fun `una modifica rimessa a posto non è più una modifica`() {
        val sheet = sheet(anna, bruno)

        val edited = sheet.edited(1, anna.copy(name = "Anna Rossi"))

        assertFalse(sheet.isModified)
        assertTrue(edited.isModified)
        assertFalse(edited.edited(1, anna).isModified)
    }

    @Test
    fun `togliere una riga non cambia le altre`() {
        val sheet = sheet(anna, bruno, carla).without(2)

        assertEquals(listOf(1 to anna, 3 to carla), sheet.rows.map { it.id to it.entry })
    }

    @Test
    fun `le righe aggiunte non prendono l'identità di quelle tolte da poco`() {
        assertEquals(listOf(2 to bruno, 3 to carla, 4 to anna), sheet(anna, bruno).without(1).plus(listOf(carla, anna)).rows.map { it.id to it.entry })
        assertEquals(listOf(1 to anna, 3 to carla), sheet(anna, bruno).without(2).plus(listOf(carla)).rows.map { it.id to it.entry })
    }

    @Test
    fun `una riga tolta per sbaglio torna com'era e dov'era`() {
        val sheet = sheet(anna, bruno, carla).deciding(listOf(2), toImport = false)

        assertEquals(sheet, sheet.without(2).returning(sheet.rows[1], at = 1))
        // Anche se intanto le altre non ci sono più.
        assertEquals(listOf(bruno), sheet.without(1).without(2).without(3).returning(sheet.rows[1], at = 1).entries)
    }

    @Test
    fun `si importa quello che manca, se chi usa l'app non decide altro`() {
        val sheet = sheet(anna, bruno, carla)
        val phone = person("Anna Bianchi", "333 1234567")

        assertEquals(listOf("Bruno Neri", "Carla Verdi"), sheet.chosen(phone))
        assertEquals(listOf("Carla Verdi"), sheet.deciding(listOf(2), toImport = false).chosen(phone))
    }

    @Test
    fun `quello che c'è già non si importa neanche insistendo`() {
        val sheet = sheet(anna).deciding(listOf(1), toImport = true)

        assertEquals(emptyList<String>(), sheet.chosen(person("Anna Bianchi", "333 1234567")))
    }

    @Test
    fun `un numero salvato con un altro nome si importa solo se lo si chiede`() {
        val sheet = sheet(anna)
        val phone = person("Mamma di Luca", "333 1234567")

        assertEquals(emptyList<String>(), sheet.chosen(phone))
        assertEquals(listOf("Anna Bianchi"), sheet.deciding(listOf(1), toImport = true).chosen(phone))
    }

    @Test
    fun `se la rubrica non si può leggere non si importa niente`() {
        val rows = sheet(anna, bruno).comparedWith(phone = null)

        assertEquals(listOf(Standing.Unknown, Standing.Unknown), rows.map { it.standing })
        assertEquals(emptyList<Addition>(), rows.toAdditions())
    }

    @Test
    fun `correggere una riga fa dimenticare la decisione presa su com'era prima`() {
        val sheet = sheet(anna).deciding(listOf(1), toImport = false).edited(1, bruno)

        assertEquals(listOf("Bruno Neri"), sheet.chosen())
    }

    @Test
    fun `la bozza si ritrova com'era`() {
        val sheet = sheet(anna, bruno).without(1).plus(listOf(carla)).deciding(listOf(2), toImport = false)

        val again = Json.decodeFromString<OpenSheet>(Json.encodeToString(sheet))

        assertEquals(sheet, again)
        assertTrue(again.isModified)
    }
}

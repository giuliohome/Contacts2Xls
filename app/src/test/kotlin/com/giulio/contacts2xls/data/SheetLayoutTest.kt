package com.giulio.contacts2xls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetLayoutTest {

    private val google = Account("com.google", "anna@example.com")
    private val anna = Entry("Anna Bianchi", "+39 333 1234567", "Cellulare", google)
    private val marco = Entry("Marco Neri", "02 1234567", "Casa")

    private fun sheet(vararg rows: String, name: String = "Foglio1") =
        RawSheet(name, rows.map { row -> if (row.isEmpty()) emptyList() else row.split("|").map { it.trim() } })

    private fun RawSheet.read(): SheetContent? = listOf(this).read()

    private val written = RawSheet(SHEET_NAME, listOf(anna, marco).toCells(italian = true))

    @Test
    fun `quello che scrive l'app lo rilegge uguale, in tutte e due le lingue`() {
        for (italian in listOf(true, false)) {
            val cells = listOf(anna, marco).toCells(italian)
            assertEquals(SheetContent(listOf(anna, marco), ours = true), RawSheet(SHEET_NAME, cells).read())
        }
    }

    @Test
    fun `nome, numero e account stanno dove li cerca la prima versione dell'app`() {
        val cells = listOf(anna).toCells(italian = true)
        assertEquals(listOf("", "Nome", "Numero", "Tipo di account", "Account", "Tipo"), cells[0])
        assertEquals(listOf("", "Anna Bianchi", "+39 333 1234567", "com.google", "anna@example.com", "Cellulare"), cells[1])
    }

    @Test
    fun `i fogli delle vecchie versioni non hanno intestazione`() {
        val old = sheet("", "|Anna Bianchi|333 1234567|com.google|anna@example.com", "|007|187", name = SHEET_NAME)
        val expected = listOf(Entry("Anna Bianchi", "333 1234567", account = google), Entry("007", "187"))
        assertEquals(SheetContent(expected, ours = true), old.read())
    }

    @Test
    fun `si salva sopra a un file solo se non si perde niente`() {
        fun RawSheet.with(row: Int, column: Int, text: String) = copy(
            cells = cells.mapIndexed { at, cells -> if (at != row) cells else List(maxOf(cells.size, column + 1)) { if (it == column) text else cells.getOrElse(it) { "" } } },
        )
        val enriched = mapOf(
            "una nota nella prima colonna" to listOf(written.with(row = 2, column = 0, "chiamare lunedì")),
            "una nota nell'angolo" to listOf(written.with(row = 0, column = 0, "Aggiornato a maggio")),
            "una colonna col titolo" to listOf(written.with(row = 0, column = 6, "Compleanno").with(row = 1, column = 6, "3 marzo")),
            "una colonna senza titolo" to listOf(written.with(row = 1, column = 7, "da richiamare")),
            "un titolo sopra" to listOf(written.copy(cells = listOf(listOf("", "Clienti di Livorno")) + written.cells)),
            "un totale sotto" to listOf(written.copy(cells = written.cells + listOf(listOf("", "", "", "", "", "2 contatti")))),
            "un commento" to listOf(written.copy(hasMore = true)),
            "un altro foglio" to listOf(written, sheet("Ordine|Euro", "Anna|25")),
        )
        assertTrue(written.read()!!.ours)
        for ((what, sheets) in enriched) {
            val content = sheets.read()!!
            assertEquals(what, listOf(anna, marco), content.entries.take(2))
            assertFalse(what, content.ours)
        }
        assertTrue("una riga vuota non è niente", written.copy(cells = written.cells + listOf(emptyList(), listOf(" "))).read()!!.ours)
    }

    @Test
    fun `un foglio fatto a mano si capisce dai titoli`() {
        val content = sheet(
            "Rubrica del condominio",
            "",
            "Interno|COGNOME|Nome|Tel.|Email",
            "1|Bianchi|Anna|333 1234567|anna@example.com",
            "2|Neri|Marco|02 1234567|",
        ).read()!!
        assertEquals(listOf(Entry("Anna Bianchi", "333 1234567"), Entry("Marco Neri", "02 1234567")), content.entries)
        assertFalse("ha colonne che andrebbero perse", content.ours)
    }

    @Test
    fun `più colonne di numeri fanno più righe`() {
        val content = sheet("Nome|Cellulare|Casa", "Anna|333 1234567|02 1234567", "Marco||06 7654321").read()!!
        assertEquals(
            listOf(
                Entry("Anna", "333 1234567", "Cellulare"),
                Entry("Anna", "02 1234567", "Casa"),
                Entry("Marco", "06 7654321", "Casa"),
            ),
            content.entries,
        )
    }

    @Test
    fun `i contatti esportati da Google si leggono`() {
        val content = sheet(
            "First Name|Middle Name|Last Name|Notes|Phone 1 - Label|Phone 1 - Value",
            "Anna||Bianchi||Mobile|+39 333 1234567",
        ).read()!!
        assertEquals(listOf(Entry("Anna Bianchi", "+39 333 1234567", "Mobile")), content.entries)
    }

    @Test
    fun `nei file di Google il nome non si ripete e nessun numero si perde`() {
        val content = sheet(
            "Name|Given Name|Additional Name|Family Name|Phone 1 - Type|Phone 1 - Value|Phone 2 - Type|Phone 2 - Value",
            "Anna Maria Bianchi|Anna|Maria|Bianchi|* Mobile|333 1234567 ::: 333 7654321|Home|02 1234567",
            "Officina Neri||||Work|06 1234567||",
        ).read()!!
        assertEquals(
            listOf(
                Entry("Anna Maria Bianchi", "333 1234567", "Mobile"),
                Entry("Anna Maria Bianchi", "333 7654321", "Mobile"),
                Entry("Anna Maria Bianchi", "02 1234567", "Home"),
                Entry("Officina Neri", "06 1234567", "Work"),
            ),
            content.entries,
        )
    }

    @Test
    fun `il nome si prende intero, o si mette insieme`() {
        for ((titles, cells) in listOf(
            "Nome|Cognome|Telefono" to "Anna|Bianchi|333 1234567",
            "Cognome|Nome|Telefono" to "Bianchi|Anna|333 1234567",
            "Nome e cognome|Cognome|Telefono" to "Anna Bianchi|Bianchi|333 1234567",
            "Name|Given Name|Family Name|Phone" to "Anna Bianchi|Anna|Bianchi|333 1234567",
            "Name|Given Name|Family Name|Phone" to "|Anna|Bianchi|333 1234567",
            "First Name|Last Name|Organization Name|Phone" to "||Anna Bianchi|333 1234567",
        )) {
            assertEquals(titles, listOf(Entry("Anna Bianchi", "333 1234567")), sheet(titles, cells).read()!!.entries)
        }
    }

    @Test
    fun `il telefono si riconosce anche in un titolo mai visto`() {
        for ((title, label) in listOf(
            "Numero di cellulare" to "Cellulare",
            "N. telefono ufficio" to "Lavoro",
            "Telefono 2" to "",
            "Numeri" to "",
            "Contatti telefonici" to "",
            "Casa" to "Casa",
        )) {
            val content = sheet("Cognome|Nome|$title", "Bianchi|Anna|333 1234567", "Neri|Anna|02 1234567").read()!!
            assertEquals(title, listOf(Entry("Anna Bianchi", "333 1234567", label), Entry("Anna Neri", "02 1234567", label)), content.entries)
        }
    }

    @Test
    fun `un titolo che parla di telefoni non basta, se sotto non ci sono numeri`() {
        val content = sheet("Nome|Tipo di telefono|Numero|Telefono casa", "Anna|Android|12|02 1234567", "Marco|iPhone|7|06 7654321").read()!!
        assertEquals(listOf(Entry("Anna", "02 1234567", "Casa"), Entry("Marco", "06 7654321", "Casa")), content.entries)
    }

    @Test
    fun `due numeri nella stessa cella sono due righe`() {
        val both = listOf("333 1234567", "02 7654321")
        for (cell in listOf("333 1234567 / 02 7654321", "333 1234567; 02 7654321", "333 1234567 - 02 7654321", "333 1234567\n02 7654321")) {
            assertEquals(cell, both, sheet("Nome|Telefono", "Anna|$cell").read()!!.entries.map { it.number })
        }
        for (one in listOf("02/1234567", "02 1234567/8", "333-123-4567", "800 123456,,3#")) {
            assertEquals(listOf(one), sheet("Nome|Telefono", "Anna|$one").read()!!.entries.map { it.number })
        }
    }

    @Test
    fun `senza titoli si guarda che cosa c'è nelle celle`() {
        val content = sheet("333 1234567|Anna|Milano|12/10/1990", "02 1234567|Marco|Roma|1/2/1985").read()!!
        assertEquals(listOf(Entry("Anna", "333 1234567"), Entry("Marco", "02 1234567")), content.entries)
        assertFalse(content.ours)
    }

    @Test
    fun `i titoli che non si conoscono non finiscono tra i contatti`() {
        val content = sheet("Chi|Dove chiamare", "Anna|333 1234567", "Marco|02 1234567").read()!!
        assertEquals(listOf("Anna", "Marco"), content.entries.map { it.name })
    }

    @Test
    fun `una riga col solo nome resta, una vuota no`() {
        val content = sheet("Nome|Numero", "Anna|", "|", "", "|333 1234567").read()!!
        assertEquals(listOf(Entry("Anna", ""), Entry("", "333 1234567")), content.entries)
    }

    @Test
    fun `senza numeri di telefono non c'è niente da leggere`() {
        assertNull(sheet().read())
        assertNull(sheet("333 1234567", "02 1234567").read())
    }

    @Test
    fun `prezzi, date e CAP non sono numeri di telefono`() {
        val expenses = sheet("Spesa|Euro|Data|CAP", "Affitto|1.250,75|12/10/2026|57121", "Pane|2,50|3/11/2026|57128", "Auto|18500|1/12/2026|20121")
        assertNull(expenses.read())
        val people = sheet("Chi|Dove chiamare", "Anna|333 1234567", name = "Amici")
        assertEquals(listOf(Entry("Anna", "333 1234567")), listOf(expenses, people).read()!!.entries)
    }

    @Test
    fun `tra più fogli vince quello dell'app, poi quello con i titoli`() {
        val guessed = sheet("Marco|02 1234567", name = "Vecchi")
        val titled = sheet("Nome|Telefono", "Bruno|06 1234567", name = "Clienti")
        assertEquals("Bruno", listOf(guessed, titled).read()!!.entries.single().name)
        assertEquals(listOf(anna, marco), listOf(guessed, titled, written).read()!!.entries)
    }

    @Test
    fun `un foglio con i soli titoli è vuoto ma va bene`() =
        assertTrue(RawSheet(SHEET_NAME, emptyList<Entry>().toCells(italian = false)).read()!!.entries.isEmpty())
}

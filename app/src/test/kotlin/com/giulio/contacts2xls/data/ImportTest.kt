package com.giulio.contacts2xls.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ImportTest {

    private val marco = person("Marco Rossi", "333 1111111")

    @Test
    fun `chi ha due numeri nel foglio diventa un contatto solo`() {
        val mobile = Entry("Anna Bianchi", "333 2222222")
        val home = Entry("anna  bianchi ", "02 3333333")

        val additions = additions(listOf(mobile to Standing.New, home to Standing.New))

        assertEquals(listOf(Addition.NewPerson("Anna Bianchi", listOf(mobile, home))), additions)
    }

    @Test
    fun `un numero nuovo va alla persona che c'è già`() {
        val first = Entry("Marco Rossi", "02 4444444")
        val second = Entry("Marco Rossi", "02 5555555")

        val additions = additions(listOf(first to Standing.NewNumber(marco), second to Standing.NewNumber(marco)))

        assertEquals(listOf(Addition.NewNumbers(marco, listOf(first, second))), additions)
    }

    @Test
    fun `un numero salvato con un altro nome si può importare lo stesso`() {
        val entry = Entry("Marco ufficio", "333 1111111")

        assertEquals(
            listOf(Addition.NewPerson("Marco ufficio", listOf(entry))),
            additions(listOf(entry to Standing.OtherName(marco))),
        )
    }

    @Test
    fun `quello che c'è già e quello che manca di qualcosa non si aggiunge`() {
        val entry = Entry("Marco Rossi", "333 1111111")

        assertEquals(
            emptyList<Addition>(),
            additions(listOf(entry to Standing.Present, entry to Standing.Repeated, entry to Standing.Incomplete)),
        )
    }

    @Test
    fun `un'importazione lunga si divide senza perdere nessuno`() {
        val many = List(250) { Addition.NewPerson("Persona $it", List(1 + it % 3) { n -> Entry("Persona $it", "333 $n") }) }

        val batches = many.inBatches(limit = 100)

        assertEquals(many, batches.flatten())
        assertEquals(emptyList<Int>(), batches.map { batch -> batch.sumOf { 3 + it.phones.size } }.filter { it > 100 })
    }

    @Test
    fun `le persone restano nell'ordine del foglio`() {
        val sheet = listOf(Entry("Zoe", "333 1"), Entry("Anna", "333 2"), Entry("Zoe", "333 3"))

        assertEquals(listOf("Zoe", "Anna"), additions(sheet.map { it to Standing.New }).map { it.phones.first().name })
    }
}

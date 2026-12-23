package com.giulio.contacts2xls.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleTest {

    private val google = Account("com.google", "anna@example.com")
    private val whatsapp = Account("com.whatsapp", "WhatsApp")

    private fun row(id: Long, name: String, number: String, account: Account = google) =
        NumberRow(id, "chiave$id", name, Phone(number, "Cellulare", account))

    @Test
    fun `lo stesso numero in due account conta una volta`() {
        val people = listOf(
            row(1, "Anna", "333 1234567"),
            row(1, "Anna", "+393331234567", whatsapp),
            row(1, "Anna", "02 7654321"),
        ).toPeople()

        assertEquals(listOf("333 1234567", "02 7654321"), people.single().phones.map { it.number })
        assertEquals(google, people.single().phones.first().account)
    }

    @Test
    fun `due persone con lo stesso nome restano due`() {
        val people = listOf(row(1, "Marco Rossi", "333 1111111"), row(2, "Marco Rossi", "333 2222222")).toPeople()

        assertEquals(listOf(1L, 2L), people.map { it.id })
    }

    @Test
    fun `l'ordine è quello di Android anche se i numeri di una persona non sono vicini`() {
        val people = listOf(row(2, "Anna", "333 1"), row(1, "Bruno", "333 2"), row(2, "Anna", "333 3")).toPeople()

        assertEquals(listOf("Anna", "Bruno"), people.map { it.name })
        assertEquals(2, people.first().phones.size)
    }

    @Test
    fun `quello che non è un numero si tiene com'è`() {
        val people = listOf(row(1, "Anna", "chiedere"), row(1, "Anna", "chiedere", whatsapp)).toPeople()

        assertEquals(listOf("chiedere"), people.single().phones.map { it.number })
    }
}

package com.giulio.contacts2xls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparisonTest {

    private val anna = person("Anna Bianchi", "+39 333 1234567")
    private val marco = person("Marco Neri", "02 1234567", "347 7654321")
    private val index = PhoneIndex(listOf(anna, marco))

    private fun standingOf(name: String, number: String) = index.compare(listOf(Entry(name, number))).single()

    @Test
    fun `chi non c'è è nuovo`() = assertEquals(Standing.New, standingOf("Carla Verdi", "340 1112223"))

    @Test
    fun `chi c'è con lo stesso numero c'è già, comunque siano scritti`() {
        assertEquals(Standing.Present, standingOf("Anna Bianchi", "3331234567"))
        assertEquals(Standing.Present, standingOf("  anna  BIANCHI ", "0039 333 123 4567"))
        assertEquals("anche se è il secondo numero", Standing.Present, standingOf("Marco Neri", "+39 347 7654321"))
    }

    @Test
    fun `un altro numero di chi c'è già è un numero nuovo`() =
        assertEquals(Standing.NewNumber(anna), standingOf("Anna Bianchi", "02 9998887"))

    @Test
    fun `chi in rubrica non ha ancora un numero non è nuovo`() {
        val zoe = Person(id = 9, lookupKey = "9", name = "Zoe", phones = emptyList())
        assertEquals(listOf(Standing.NewNumber(zoe)), PhoneIndex(listOf(anna, zoe)).compare(listOf(Entry("Zoe", "340 1112223"))))
    }

    @Test
    fun `un numero che c'è già sotto un altro nome si dice di chi è`() =
        assertEquals(Standing.OtherName(anna), standingOf("Annina", "333 1234567"))

    @Test
    fun `se due persone hanno lo stesso nome basta che il numero sia di una`() {
        val homonym = person("Anna Bianchi", "06 5554443")
        val index = PhoneIndex(listOf(anna, homonym))
        assertEquals(listOf(Standing.Present), index.compare(listOf(Entry("Anna Bianchi", "06 5554443"))))
    }

    @Test
    fun `una riga ripetuta conta una volta sola`() {
        val rows = listOf(
            Entry("Carla Verdi", "340 1112223"),
            Entry("carla verdi", "+39 3401112223"),
            Entry("Carla Verdi", "02 3334445"),
        )
        assertEquals(listOf(Standing.New, Standing.Repeated, Standing.New), index.compare(rows))
    }

    @Test
    fun `senza nome o senza numero la riga è incompleta`() {
        for (entry in listOf(Entry("", "340 1112223"), Entry("Carla", ""), Entry("Carla", "da chiedere"), Entry(" ", " "))) {
            assertEquals(Standing.Incomplete, index.compare(listOf(entry)).single())
        }
    }

    @Test
    fun `importando tutto si aggiunge solo quello che manca`() {
        assertTrue(Standing.New.isAddition)
        assertTrue(Standing.NewNumber(anna).isAddition)
        for (other in listOf(Standing.Present, Standing.OtherName(anna), Standing.Repeated, Standing.Incomplete)) {
            assertFalse(other.toString(), other.isAddition)
        }
    }

    @Test
    fun `con la rubrica vuota è tutto nuovo`() =
        assertEquals(listOf(Standing.New), PhoneIndex(emptyList()).compare(listOf(Entry("Anna", "333 1234567"))))

    @Test
    fun `dopo un'importazione si ritrova chi è entrato`() {
        val anna = person("Anna Bianchi", "333 1234567", "02 1111111")
        val phone = PhoneIndex(listOf(anna, person("Bruno Neri", "333 7654321"), person("Ufficio", "02 1111111")))

        val found = phone.peopleIn(listOf(Entry("anna bianchi", "+39 333 1234567"), Entry("Anna Bianchi", "02 1111111"), Entry("Zoe", "333 9")))

        assertEquals(listOf(anna), found)
    }
}

fun person(name: String, vararg numbers: String, account: Account = Account.None) =
    Person(id = name.hashCode().toLong(), lookupKey = name, name, numbers.map { Phone(it, label = "", account) })

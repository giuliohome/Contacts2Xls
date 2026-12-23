package com.giulio.contacts2xls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {

    private fun assertSame(vararg numbers: String) = forEachPair(numbers) { a, b ->
        assertTrue("$a e $b", Dialed.of(a)!!.sameAs(Dialed.of(b)!!))
        assertEquals("$a e $b si devono incontrare", Dialed.of(a)!!.key, Dialed.of(b)!!.key)
    }

    private fun assertDifferent(vararg numbers: String) =
        forEachPair(numbers) { a, b -> assertFalse("$a e $b", Dialed.of(a)!!.sameAs(Dialed.of(b)!!)) }

    private fun forEachPair(numbers: Array<out String>, check: (String, String) -> Unit) {
        for (a in numbers) for (b in numbers) if (a != b) check(a, b)
    }

    @Test
    fun `spazi, trattini e parentesi non contano`() =
        assertSame("333 123 4567", "3331234567", "333-123.4567", "(333) 1234567", "333\u00A01234567")

    @Test
    fun `con e senza prefisso internazionale è lo stesso numero`() {
        assertSame("+39 333 1234567", "0039 333 1234567", "333 1234567")
        assertSame("+39 333 1234567", "39 333 1234567")
        assertSame("+39 02 1234567", "02 1234567")
        assertSame("+378 0549 991234", "0549 991234")
    }

    @Test
    fun `quello che c'è davanti al numero non conta`() =
        assertSame("+39 333 1234567", "(+39) 333 1234567", "Tel. +39 333 1234567", "tel:+393331234567", "\u202A+39 333 1234567\u202C", "(0039) 333 1234567")

    @Test
    fun `il più davanti può essersi perso in Excel`() {
        assertSame("393331234567", "333 1234567", "+39 333 1234567")
        assertSame("39021234567", "02 1234567")
        assertDifferent("33312345", "39 333 12345")
    }

    @Test
    fun `lo zero e l'uno che si compongono solo dall'interno non contano`() {
        assertSame("+44 20 7946 0958", "020 7946 0958")
        assertSame("+1 (555) 123-4567", "1-555-123-4567", "555 123 4567")
        assertSame("+44 (0)20 7946 0958", "+44 20 7946 0958", "0044 (0)20 7946 0958", "(+44) (0)20 7946 0958")
        assertSame("+39 (0)6 1234567", "+39 06 1234567")
    }

    @Test
    fun `un altro Paese o un'altra cifra è un altro numero`() {
        assertDifferent("+39 333 1234567", "+41 333 1234567")
        assertDifferent("333 1234567", "333 1234568", "334 1234567")
        assertDifferent("02 1234567", "06 1234567")
    }

    @Test
    fun `i numeri corti sono uguali solo se sono identici`() {
        assertSame("187", "187 ")
        assertDifferent("187", "+39 333 1230187", "4187")
    }

    @Test
    fun `quello che si digita dopo la risposta non fa parte del numero`() = assertSame("800 123456", "800123456,,3#")

    @Test
    fun `senza cifre non c'è un numero`() {
        assertNull(Dialed.of(""))
        assertNull(Dialed.of("da chiedere"))
        assertNull(Dialed.of("+"))
    }

    @Test
    fun `un numero si riconosce da com'è scritto`() {
        for (number in listOf("+39 333 1234567", "02/1234567", "(02) 12-34-56", "187", "*123#", "\u202A333.1234567\u202C")) {
            assertTrue(number, looksLikeNumber(number))
        }
        for (other in listOf("Mario", "Via Roma 12", "12/10/1990", "1990-10-12", "7", "1250.75", "1.250,5", "mario@example.com", "")) {
            assertFalse(other, looksLikeNumber(other))
        }
        assertFalse("un CAP, o un numero breve", looksLikeFullNumber("57121"))
    }
}

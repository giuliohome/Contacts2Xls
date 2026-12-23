package com.giulio.contacts2xls.ui

import com.giulio.contacts2xls.data.Person
import com.giulio.contacts2xls.data.person
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersTest {

    private val people = listOf("Anna", "Aldo", "Bruno", "Carla", "Ciro", "Cora", "Zoe").map { person(it) }
    private val sections = people.sections { it.take(1) }

    @Test
    fun `ogni lettera va dalla sua prima riga alla prima della lettera dopo`() =
        assertEquals(listOf(Section("A", 0, 2), Section("B", 2, 3), Section("C", 3, 6), Section("Z", 6, 7)), sections)

    @Test
    fun `una lettera che ricompare più giù non si ripete`() {
        val again = (people + person("Alfa")).sections { it.take(1) }
        assertEquals(listOf("A", "B", "C", "Z"), again.map { it.label })
        assertEquals(8, again.last().end)
    }

    @Test
    fun `senza nessuno non c'è indice`() = assertEquals(emptyList<Section>(), emptyList<Person>().sections { it })

    @Test
    fun `con un posto solo la lente è tutta sua`() {
        val alone = listOf(Section("A", 0, 9)).indexed(2f, 6f, WIDTH, Lens(letter = 22f, inside = 6f, outside = 4f))
        assertEquals(34f, alone.lensEnd - alone.lensStart)
    }

    @Test
    fun `nella lente ci sono le lettere che si vedono`() {
        val index = indexAt(2f, 5f)
        assertEquals(listOf(0f, 1f, 1f, 0f), index.letters.map { it.inLens })
        assertTrue(index.lensStart < index.letters[1].center && index.lensEnd > index.letters[2].center)
        assertTrue(index.lensStart > index.letters[0].center && index.lensEnd < index.letters[3].center)
    }

    @Test
    fun `le lettere riempiono sempre tutto lo spazio, in ordine`() {
        for (step in 0..40) {
            val index = indexAt(step / 10f, step / 10f + 3)
            val centers = index.letters.map { it.center }
            assertEquals(centers.sorted(), centers)
            assertTrue(centers.first() > 0f && centers.last() < WIDTH)
            assertTrue("lente a $step", index.lensStart in 0f..WIDTH && index.lensEnd in index.lensStart..WIDTH)
        }
    }

    @Test
    fun `scorrendo l'elenco la lente non fa scatti`() {
        var before = indexAt(0f, 3f)
        for (step in 1..400) {
            val now = indexAt(step / 100f, step / 100f + 3)
            assertTrue("a $step", abs(now.lensStart - before.lensStart) < 3f && abs(now.lensEnd - before.lensEnd) < 3f)
            for ((a, b) in before.letters zip now.letters) assertTrue("lettera a $step", abs(a.center - b.center) < 3f)
            before = now
        }
    }

    private fun indexAt(first: Float, last: Float) = sections.indexed(first, last, WIDTH, Lens(letter = 22f, inside = 6f, outside = 4f))

    private companion object {
        const val WIDTH = 300f
    }
}

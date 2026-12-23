package com.giulio.contacts2xls.data

import com.giulio.contacts2xls.data.RecentFile.Origin
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "memory.json") }

    private suspend fun reopened() = Memory(JsonFile(file, Remembered.serializer())).apply { open() }

    private fun recent(uri: String, at: Long) = RecentFile(uri, "$uri.xlsx", contacts = 3, at = at, origin = Origin.SAVED)

    @Test
    fun `quello che si ricorda si ritrova riaprendo l'app`() = runTest {
        val google = Account("com.google", "anna@example.com")
        reopened().update { it.with(recent("a", at = 1)).copy(destination = google, format = ExcelFormat.XLS) }

        val again = reopened().remembered.value!!

        assertEquals(listOf("a"), again.files.map { it.uri })
        assertEquals(google, again.destination)
        assertEquals(ExcelFormat.XLS, again.format)
    }

    @Test
    fun `i contatti vanno dove si era scelto, finché quell'account c'è`() {
        val google = Account("com.google", "anna@example.com")
        val destinations = Destinations(listOf(Account.None, google), default = Account.None, services = emptyMap())

        assertEquals(google, destinations.preferring(google))
        assertEquals(Account.None, destinations.preferring(Account("com.google", "tolta@example.com")))
        assertEquals(Account.None, destinations.preferring(null))
    }

    @Test
    fun `un file rovinato non ferma l'app`() = runTest {
        file.writeText("{ rovinato")

        assertEquals(Remembered(), reopened().remembered.value)
    }

    @Test
    fun `lo stesso file sta nell'elenco una volta, in cima`() {
        val remembered = Remembered().with(recent("a", at = 1)).with(recent("b", at = 2)).with(recent("a", at = 3))

        assertEquals(listOf("a" to 3L, "b" to 2L), remembered.files.map { it.uri to it.at })
    }

    @Test
    fun `l'elenco non cresce per sempre`() {
        val remembered = (1..40).fold(Remembered()) { it, n -> it.with(recent("$n", at = n.toLong())) }

        assertEquals("40", remembered.files.first().uri)
        assertEquals(12, remembered.files.size)
    }

    @Test
    fun `un file che si ritrova solo qui non esce mai dall'elenco`() {
        val old = Remembered(files = listOf("x", "y").map { recent(it, at = 0).copy(isHidden = true) })

        val remembered = (1..40).fold(old) { it, n -> it.with(recent("$n", at = n.toLong())) }

        assertEquals(listOf("x", "y"), remembered.files.takeLast(2).map { it.uri })
        assertEquals(14, remembered.files.size)
    }
}

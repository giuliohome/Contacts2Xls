package com.giulio.contacts2xls.data

import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quello che su un computer non si può provare: il lettore di XML di Android, e i file che passano da un'altra app. */
class DocumentsTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val documents = Documents(context)
    private val folder = File(context.getExternalFilesDir(null), "prove").apply { mkdirs() }

    private val entries = listOf(
        Entry("Nicolò Àlvarez", "+39 333 1234567", "Cellulare", Account("com.google", "anna@example.com")),
        Entry("Łukasz 李小龙 😀", "02 1234567", "Casa"),
        Entry("Bar <Stella> & figli", "0586 1234567", "Barca \"nuova\""),
    )

    private fun uriOf(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    private fun problem(block: suspend () -> Unit) =
        assertThrows(SheetFailed::class.java) { runBlocking { block() } }.problem

    @After
    fun togliLeProve() {
        folder.deleteRecursively()
    }

    @Test
    fun unFileScrittoSiRilegge() = runBlocking {
        for ((name, format) in listOf("prova.xlsx" to ExcelFormat.XLSX, "prova.xls" to ExcelFormat.XLS)) {
            val uri = uriOf(File(folder, name).apply { createNewFile() })

            documents.write(uri, format, entries)

            assertEquals(SheetContent(entries, ours = true), documents.read(uri))
            assertEquals(name, documents.nameOf(uri))
        }
    }

    @Test
    fun riscrivereUnFilePiuCortoNonLasciaResti() = runBlocking {
        val file = File(folder, "corto.xlsx").apply { createNewFile() }
        documents.write(uriOf(file), ExcelFormat.XLSX, List(500) { Entry("Persona $it", "333 ${1_000_000 + it}") })
        val long = file.length()

        documents.write(uriOf(file), ExcelFormat.XLSX, entries)

        assertTrue("${file.length()} e $long", file.length() < long)
        assertEquals(entries, documents.read(uriOf(file)).entries)
    }

    @Test
    fun unFileCheNonEUnFoglioSiRiconosce() {
        val text = File(folder, "note.xlsx").apply { writeText("solo due righe\ndi testo") }

        assertEquals(SheetProblem.NOT_EXCEL, problem { documents.read(uriOf(text)) })
        assertEquals(SheetProblem.CANNOT_OPEN, problem { documents.read(uriOf(File(folder, "non c'è.xlsx"))) })
        assertEquals(SheetProblem.CANNOT_SAVE, problem { documents.write(Uri.parse("content://nessuno/1"), ExcelFormat.XLSX, entries) })
    }

    @Test
    fun unFoglioChePuntaFuoriDaSeStessoNonSiApre() = runBlocking {
        val good = File(folder, "buono.xlsx").apply { createNewFile() }
        documents.write(uriOf(good), ExcelFormat.XLSX, entries)
        val bad = File(folder, "cattivo.xlsx")
        ZipInputStream(good.inputStream()).use { input ->
            ZipOutputStream(bad.outputStream()).use { output ->
                for (part in generateSequence { input.nextEntry }) {
                    output.putNextEntry(ZipEntry(part.name))
                    val text = input.readBytes().decodeToString()
                    val declared = "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///proc/self/status\">]>"
                    output.write(text.replaceFirst("?>", "?>$declared").toByteArray())
                }
            }
        }

        assertEquals(SheetProblem.CANNOT_OPEN, problem { documents.read(uriOf(bad)) })
    }

    @Test
    fun iFileDelleVecchieVersioniSiRitrovano() = runBlocking {
        val old = File(context.getExternalFilesDir(null), "MyExportedContacts.xls").apply { createNewFile() }
        try {
            documents.write(uriOf(old), ExcelFormat.XLS, entries)

            val found = documents.fromOldVersions().single { it.name == old.name }

            assertEquals(entries, documents.read(Uri.parse(found.uri)).entries)
        } finally {
            old.delete()
        }
        Unit
    }
}

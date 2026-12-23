package com.giulio.contacts2xls.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import jxl.Workbook
import jxl.format.Colour
import jxl.write.Label
import jxl.write.Number
import jxl.write.NumberFormat
import jxl.write.WritableCellFeatures
import jxl.write.WritableCellFormat
import jxl.write.WritableWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcelFileTest {

    private val google = Account("com.google", "anna@example.com")
    private val people = listOf(
        Entry("Anna Bianchi", "+39 333 1234567", "Cellulare", google),
        Entry("Nicolò «Nik» D'Àvila & figli", "02 1234567", "Casa"),
        Entry("山田 太郎 🍣", "0049 30 1234567", "<Büro>"),
        Entry("Servizio clienti", "187"),
    )

    private fun write(entries: List<Entry>, format: ExcelFormat, italian: Boolean = true) =
        ByteArrayOutputStream().also { writeContacts(entries, format, italian, it) }.toByteArray()

    private fun problemOf(input: InputStream) =
        assertThrows(SheetFailed::class.java) { readContacts(input) }.problem

    @Test
    fun `quello che si salva si rilegge uguale`() {
        for (format in ExcelFormat.entries) for (italian in listOf(true, false)) {
            val content = readContacts(write(people, format, italian).inputStream())
            assertEquals("$format", SheetContent(people, ours = true), content)
        }
    }

    @Test
    fun `anche una rubrica grande`() {
        val many = List(5_000) { Entry("Persona $it", "+39 333 ${1_000_000 + it}", "Cellulare", google) }
        for (format in ExcelFormat.entries) assertEquals(many, readContacts(write(many, format).inputStream()).entries)
    }

    @Test
    fun `i caratteri che in un foglio non possono stare non rovinano il file`() {
        val odd = listOf(Entry("Anna\u0000\u0007 _x0041_\tBianchi", "333 1234567"))
        assertEquals(odd, readContacts(write(odd, ExcelFormat.XLSX).inputStream()).entries)
    }

    @Test
    fun `un file della prima versione dell'app si apre ancora`() {
        val file = ByteArrayOutputStream()
        // Le stesse chiamate che faceva XlsFiles.save fino alla 1.21.
        val workbook = Workbook.createWorkbook(file)
        val sheet = workbook.createSheet("Contacts", 1)
        for ((column, text) in listOf("Anna Bianchi", "+39 333 1234567", "com.google", "anna@example.com").withIndex()) {
            sheet.addCell(Label(column + 1, 1, text))
        }
        workbook.write()
        workbook.close()
        val expected = listOf(Entry("Anna Bianchi", "+39 333 1234567", account = google))
        assertEquals(SheetContent(expected, ours = true), readContacts(file.toByteArray().inputStream()))
    }

    @Test
    fun `un numero scritto senza apostrofo torna una fila di cifre`() {
        assertEquals("393331234567", plainDigits("3.93331234567E11"))
        assertEquals("3331234567", plainDigits("3331234567.0"))
        assertEquals("3331234560", plainDigits("3331234560"))
        assertEquals("0", plainDigits("0.0"))
        assertEquals("il rumore dopo la quindicesima cifra", "333.1234567", plainDigits("333.12345670000003"))
        assertEquals("anche se è un testo", "da chiedere", plainDigits("da chiedere"))
        assertEquals("senza riempire la memoria di zeri", "1E2000000000", plainDigits("1E2000000000"))
        assertEquals("se la cella ne vuole dieci", "0586123456", plainDigits("586123456", digitsShownBy("0000 000000")))
        assertEquals("un formato qualunque", "586123456", plainDigits("586123456", digitsShownBy("#,##0")))

        val file = ByteArrayOutputStream()
        val workbook = Workbook.createWorkbook(file)
        val sheet = workbook.createSheet("Foglio1", 0)
        sheet.addCell(Label(0, 0, "Nome"))
        sheet.addCell(Label(1, 0, "Telefono"))
        sheet.addCell(Label(0, 1, "Anna"))
        sheet.addCell(Number(1, 1, 393331234567.0))
        sheet.addCell(Label(0, 2, "Bruno"))
        sheet.addCell(Number(1, 2, 586123456.0, WritableCellFormat(NumberFormat("0000000000"))))
        workbook.write()
        workbook.close()
        assertEquals(
            listOf(Entry("Anna", "393331234567"), Entry("Bruno", "0586123456")),
            readContacts(file.toByteArray().inputStream()).entries,
        )
    }

    /** Un file dell'app con qualcosa in più, come se dopo lo si fosse aperto in Excel. */
    private fun enriched(how: (WritableWorkbook) -> Unit): SheetContent {
        val file = ByteArrayOutputStream()
        val workbook = Workbook.createWorkbook(file)
        val sheet = workbook.createSheet(SHEET_NAME, 0)
        for ((row, cells) in people.toCells(italian = true).withIndex()) for ((column, text) in cells.withIndex()) sheet.addCell(Label(column, row, text))
        how(workbook)
        workbook.write()
        workbook.close()
        return readContacts(file.toByteArray().inputStream())
    }

    @Test
    fun `quello che salvando sparirebbe da un xls si vede`() {
        assertTrue(enriched {}.ours)
        val colored = WritableCellFormat().apply { setBackground(Colour.YELLOW) }
        val additions = mapOf<String, (WritableWorkbook) -> Unit>(
            "un foglio nascosto" to { it.createSheet("Prezzi", 1).settings.isHidden = true },
            "una riga colorata" to { it.getSheet(0).addCell(Label(1, 1, "Anna Bianchi", colored)) },
            "un commento" to { book -> book.getSheet(0).addCell(Label(1, 1, "Anna Bianchi").apply { setCellFeatures(WritableCellFeatures().apply { setComment("da richiamare") }) }) },
        )
        for ((what, how) in additions) {
            val content = enriched(how)
            assertEquals(what, people, content.entries)
            assertFalse(what, content.ours)
        }
    }

    @Test
    fun `quello che salvando sparirebbe da un xlsx si vede`() {
        val parts = partsOf(people)
        assertTrue(readContacts(zipped(parts)).ours)
        val book = "xl/workbook.xml"
        val links = "xl/_rels/workbook.xml.rels"
        fun Map<String, String>.adding(part: String, before: String, xml: String) = this + (part to getValue(part).replace(before, xml + before))
        val additions = mapOf(
            "un foglio nascosto" to parts.adding(book, "</sheets>", """<sheet name="Prezzi" sheetId="2" state="hidden" r:id="rId9"/>"""),
            "un foglio che è un grafico" to parts.adding(book, "</sheets>", """<sheet name="Grafico1" sheetId="2" r:id="rId9"/>""")
                .adding(links, "</Relationships>", """<Relationship Id="rId9" Type="x/chartsheet" Target="chartsheets/sheet1.xml"/>"""),
            "una macro" to parts.adding(links, "</Relationships>", """<Relationship Id="rId9" Type="x/vbaProject" Target="vbaProject.bin"/>"""),
            "una riga colorata" to parts.adding("xl/styles.xml", "</fills>", """<fill><patternFill patternType="solid"/></fill>"""),
            "un commento" to parts + ("xl/worksheets/_rels/sheet1.xml.rels" to
                """<Relationships><Relationship Id="rId1" Type="x/comments" Target="../comments1.xml"/></Relationships>"""),
        )
        for ((what, changed) in additions) {
            val content = readContacts(zipped(changed))
            assertEquals(what, people, content.entries)
            assertFalse(what, content.ours)
        }
    }

    @Test
    fun `gli accenti di un vecchio xls non si perdono`() {
        val file = ByteArrayOutputStream()
        val workbook = Workbook.createWorkbook(file)
        val sheet = workbook.createSheet("Foglio1", 0)
        sheet.addCell(Label(0, 0, "#####"))
        sheet.addCell(Label(1, 0, "333 1234567"))
        workbook.write()
        workbook.close()
        // JExcelApi scrive due byte per lettera, Excel quando può uno solo: nello stesso posto ci stanno dieci lettere.
        val bytes = file.toByteArray()
        val place = "#####".toByteArray(Charsets.UTF_16LE)
        val start = bytes.indices.first { at -> place.indices.all { bytes.getOrNull(at + it) == place[it] } }
        byteArrayOf(10, 0, 0).copyInto(bytes, start - 3)
        "Nicolò Già".toByteArray(charset("windows-1252")).copyInto(bytes, start)

        assertEquals(listOf(Entry("Nicolò Già", "333 1234567")), readContacts(bytes.inputStream()).entries)
    }

    @Test
    fun `se i fogli sono tanti si prende quello con i contatti`() {
        val file = ByteArrayOutputStream()
        val workbook = Workbook.createWorkbook(file)
        workbook.createSheet("Note", 0).addCell(Label(0, 0, "Da ordinare"))
        val sheet = workbook.createSheet("Clienti", 1)
        sheet.addCell(Label(0, 0, "Anna"))
        sheet.addCell(Label(1, 0, "333 1234567"))
        workbook.write()
        workbook.close()
        assertEquals(listOf(Entry("Anna", "333 1234567")), readContacts(file.toByteArray().inputStream()).entries)
    }

    /** Un .xlsx con quello che gli altri programmi ci mettono, e l'app no: nomi, maiuscole e indirizzi cambiano. */
    private fun xlsx(sheet: String, vararg others: Pair<String, String>): InputStream {
        val parts = mapOf(
            "_rels/.rels" to """<Relationships><Relationship Id="a" Type="x/officeDocument" Target="xl/book.xml"/></Relationships>""",
            "xl/book.xml" to """<workbook xmlns:r="r"><sheets><sheet name="Vecchi" state="hidden" r:id="rId6"/>
                <sheet name="Foglio1" r:id="rId7"/></sheets></workbook>""",
            "xl/_rels/book.xml.rels" to """<Relationships><Relationship Id="rId5" Type="x/sharedStrings" Target="SharedStrings.xml"/>
                <Relationship Id="rId6" Type="x/worksheet" Target="old.xml"/>
                <Relationship Id="rId7" Type="x/worksheet" Target="/xl/worksheets/Foglio.xml"/></Relationships>""",
            "xl/old.xml" to """<worksheet><sheetData><row><c t="str"><v>Bruno</v></c><c><v>3339999999</v></c></row></sheetData></worksheet>""",
            "xl/worksheets/Foglio.xml" to sheet,
        ) + others
        return zipped(parts)
    }

    private fun zipped(parts: Map<String, String>, charset: Charset = Charsets.UTF_8): InputStream {
        val file = ByteArrayOutputStream()
        ZipOutputStream(file).use { zip ->
            for ((name, xml) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(xml.toByteArray(charset))
            }
        }
        return file.toByteArray().inputStream()
    }

    @Test
    fun `i testi con più stili, quelli dentro la cella e i salti si leggono`() {
        val content = readContacts(
            xlsx(
                """<x:worksheet xmlns:x="m"><x:sheetData>
                    <x:row r="1"><x:c r="B1" t="s"><x:v>0</x:v></x:c><x:c r="D1" t="inlineStr"><x:is><x:t>Tel.</x:t></x:is></x:c></x:row>
                    <x:row r="5"><x:c r="B5" t="s"><x:v>1</x:v></x:c><x:c r="D5"><x:v>3.331234567E9</x:v></x:c></x:row>
                    <x:row><x:c/><x:c t="str"><x:f>A1</x:f><x:v>Marco</x:v></x:c><x:c/><x:c t="e"><x:v>#N/A</x:v></x:c></x:row>
                </x:sheetData></x:worksheet>""",
                "xl/sharedStrings.xml" to
                    """<sst><si><t>Nome</t></si><si><r><t>An</t></r><r><t xml:space="preserve">na </t></r><rPh><t>アンナ</t></rPh></si></sst>""",
            ),
        )
        assertEquals(listOf(Entry("Anna", "3331234567"), Entry("Marco", "")), content.entries)
        assertFalse(content.ours)
    }

    @Test
    fun `un file che non è di Excel si riconosce anche se il nome dice di sì`() {
        assertEquals(SheetProblem.NOT_EXCEL, problemOf("Nome;Numero\nAnna;333 1234567".byteInputStream()))
        assertEquals(SheetProblem.NOT_EXCEL, problemOf("".byteInputStream()))
        val otherZip = ByteArrayOutputStream()
        ZipOutputStream(otherZip).use { it.putNextEntry(ZipEntry("word/document.xml")) }
        assertEquals(SheetProblem.NOT_EXCEL, problemOf(otherZip.toByteArray().inputStream()))
    }

    @Test(timeout = 20_000) // JExcelApi da sola non finirebbe mai
    fun `di un file tagliato a metà non si mostra solo un pezzo`() {
        for (format in ExcelFormat.entries) {
            val good = write(people, format)
            for (size in 4 until good.size step 97) {
                val entries = try {
                    readContacts(good.copyOf(size).inputStream()).entries
                } catch (_: SheetFailed) {
                    continue
                }
                assertEquals("$format, $size byte su ${good.size}", people, entries)
            }
        }
    }

    @Test
    fun `un file senza numeri lo dice`() =
        assertEquals(SheetProblem.NO_NUMBERS, problemOf(xlsx("<worksheet><sheetData/></worksheet>")))

    @Test
    fun `un DOCTYPE non si apre`() {
        val bomb = """<!DOCTYPE x [<!ENTITY a "aaaaaaaaaa">]><worksheet><sheetData/></worksheet>"""
        assertEquals(SheetProblem.CANNOT_OPEN, problemOf(xlsx(bomb)))
        for (charset in listOf(Charsets.UTF_16LE, Charsets.UTF_16BE)) {
            assertEquals("$charset", SheetProblem.CANNOT_OPEN, problemOf(zipped(mapOf("_rels/.rels" to bomb), charset)))
        }
    }

    @Test
    fun `poche celle lontane non riempiono la memoria`() {
        val far = (1..1_000).joinToString("") { """<row r="$it"><c r="XFD$it"><v>1</v></c></row>""" }
        assertEquals(SheetProblem.CANNOT_OPEN, problemOf(xlsx("<worksheet><sheetData>$far</sheetData></worksheet>")))
    }

    @Test
    fun `lo zero davanti resta, se la cella lo faceva vedere`() {
        val parts = partsOf(listOf(Entry("Anna", "PLACE")))
        val styles = parts.getValue("xl/styles.xml")
            .replace("<fonts", """<numFmts count="1"><numFmt numFmtId="164" formatCode="0000000000"/></numFmts><fonts""")
            .replace("</cellXfs>", """<xf numFmtId="164"/></cellXfs>""")
        val sheet = parts.getValue("xl/worksheets/sheet1.xml").replace(Regex("""<c r="C2" [^>]*><v>\d+</v></c>"""), """<c r="C2" s="3"><v>586123456</v></c>""")
        val content = readContacts(zipped(parts + mapOf("xl/styles.xml" to styles, "xl/worksheets/sheet1.xml" to sheet)))
        assertEquals(listOf(Entry("Anna", "0586123456")), content.entries)
    }

    /** Le parti di un `.xlsx`, nell'ordine in cui sono scritte. */
    private fun partsOf(entries: List<Entry>): Map<String, String> = buildMap {
        ZipInputStream(write(entries, ExcelFormat.XLSX).inputStream()).use { zip ->
            while (true) put((zip.nextEntry ?: break).name, zip.readBytes().decodeToString())
        }
    }

    @Test
    fun `nel file ci sono tutte le parti che servono a Excel`() {
        val names = partsOf(people).keys
        assertEquals("Excel lo vuole per primo", "[Content_Types].xml", names.first())
        assertTrue(names.containsAll(listOf("_rels/.rels", "xl/workbook.xml", "xl/styles.xml", "xl/worksheets/sheet1.xml")))
    }

    @Test
    fun `uno spazio in fondo si dichiara, se no chi apre il file lo butta`() {
        fun strings(name: String) = partsOf(listOf(Entry(name, "333 1234567"))).getValue("xl/sharedStrings.xml")
        assertTrue("""<t xml:space="preserve">Anna </t>""" in strings("Anna "))
        assertFalse("xml:space" in strings("Anna Bianchi"))
    }
}

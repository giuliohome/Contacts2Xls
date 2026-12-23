package com.giulio.contacts2xls.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.ParserConfigurationException
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

// Il formato .xlsx, cioè uno zip di file XML. Per un foglio di solo testo ne bastano pochi, e si leggono e scrivono qui.

// ── Leggere ─────────────────────────────────────────────────────────────

/** Una rubrica di diecimila numeri sta in due mega. Oltre questo limite lo zip è fatto apposta per riempire la memoria. */
private const val MAX_BYTES = 32 * 1024 * 1024

/** Le misure più grandi che Excel accetta. */
private const val MAX_ROWS = 1_048_576
private const val MAX_COLUMNS = 16_384

/** Quanti posti possono occupare in memoria tutti i fogli. Con i vuoti che ha davanti, una cella sola ne occupa migliaia. */
private const val MAX_PLACES = 5_000_000

internal fun readXlsx(input: InputStream): List<RawSheet> {
    val parts = unzip(input)
    try {
        val book = parts.linksOf("").values.find { it.isA("officeDocument") }?.path
        val sheets = parts[book]?.let { parse(it, SheetList()).sheets } ?: throw SheetFailed(SheetProblem.NOT_EXCEL)
        val links = parts.linksOf(book.orEmpty())
        fun shared(kind: String) = parts[links.values.find { it.isA(kind) }?.path]
        val texts = shared("sharedStrings")?.let { parse(it, SharedStrings()).strings }.orEmpty()
        val styles = shared("styles")?.let { parse(it, Styles()) }
        val hasMore = links.values.any { it.isA("vbaProject") } || styles != null && styles.fills > OUR_FILLS
        var room = MAX_PLACES
        return sheets.map { (name, id) ->
            // Uno nascosto o fatto di un solo grafico non si legge, ma si deve sapere che c'è: salvando sopra al file sparirebbe.
            val path = links[id]?.takeIf { it.isA("worksheet") }?.path
            val cells = parts[path]?.let { parse(it, SheetCells(texts, styles?.widths.orEmpty(), room)) }
            if (cells != null) room = cells.room
            RawSheet(name, cells?.rows.orEmpty(), hasMore || path != null && parts.linksOf(path).values.any { it.isContent })
        }
    } catch (e: SAXException) {
        throw SheetFailed(SheetProblem.CANNOT_OPEN, e)
    }
}

/** I file XML dello zip. I nomi sono in minuscolo: qualche programma li scrive con maiuscole diverse. */
private fun unzip(input: InputStream): Map<String, ByteArray> {
    val parts = mutableMapOf<String, ByteArray>()
    var room = MAX_BYTES
    ZipInputStream(input).use { zip ->
        while (true) {
            val name = (zip.nextEntry ?: break).name.lowercase()
            if (!name.endsWith(".xml") && !name.endsWith(".rels")) continue
            val bytes = zip.readUpTo(room)
            room -= bytes.size
            parts[name] = bytes
        }
    }
    return parts
}

private fun InputStream.readUpTo(limit: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return bytes.toByteArray()
        if (bytes.size() + count > limit) throw IOException("troppo grande per essere una rubrica")
        bytes.write(buffer, 0, count)
    }
}

/** Dove stanno le altre parti non è detto: lo dice, per ogni file che ne cita, quello con i suoi collegamenti. */
private fun Map<String, ByteArray>.linksOf(path: String): Map<String, Link> {
    val folder = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
    val links = this["${folder}_rels/${path.substringAfterLast('/')}.rels"] ?: return emptyMap()
    return parse(links, Links(folder)).byId
}

private fun <T : Part> parse(xml: ByteArray, part: T): T {
    if (DOCTYPE.any { xml.contains(it) }) throw SAXException("DOCTYPE")
    val parser = try {
        SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
    } catch (e: ParserConfigurationException) {
        throw IOException(e)
    }
    parser.parse(InputSource(xml.inputStream()), part)
    return part
}

/**
 * Excel non lo scrive mai: se c'è, serve a riempire la memoria. Va cercato prima di leggere, perché il parser di Android
 * una volta partito non si ferma. Capisce da sé anche UTF-16, nei due versi.
 */
private val DOCTYPE = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).map { "<!DOCTYPE".toByteArray(it) }

/** Un file dello zip. Conta solo il nome degli elementi: il prefisso e il namespace cambiano da un programma all'altro. */
private abstract class Part : DefaultHandler() {

    /** Il testo dell'elemento che si sta leggendo; null se non interessa. */
    protected var text: StringBuilder? = null

    override fun characters(characters: CharArray, start: Int, length: Int) {
        text?.append(characters, start, length)
    }

    protected fun takeText(): String = text?.toString().orEmpty().also { text = null }
}

private class Link(private val type: String, val path: String) {
    /** Il tipo è un indirizzo web, e ne esistono due versioni: conta l'ultima parola. */
    fun isA(kind: String) = type.endsWith("/$kind")

    /** Se porta a qualcosa che si vede nel foglio, come un commento o un grafico. */
    val isContent: Boolean get() = !isA("printerSettings") && !isA("hyperlink")
}

/** [folder] è quella da cui partono gli indirizzi, se non partono dalla radice dello zip. */
private class Links(private val folder: String) : Part() {
    val byId = mutableMapOf<String, Link>()

    override fun startElement(uri: String?, name: String, qName: String?, attributes: Attributes) {
        if (name != "Relationship") return
        val target = attributes.getValue("Target").orEmpty()
        val path = if (target.startsWith('/')) target.drop(1) else folder + target
        byId[attributes.getValue("Id").orEmpty()] = Link(attributes.getValue("Type").orEmpty(), path.lowercase())
    }
}

/** I nomi dei fogli e il loro id, nell'ordine in cui si vedono. Quelli nascosti sono senza id. */
private class SheetList : Part() {
    val sheets = mutableListOf<Pair<String, String?>>()

    override fun startElement(uri: String?, name: String, qName: String?, attributes: Attributes) {
        if (name != "sheet") return
        val isVisible = attributes.getValue("state").orEmpty() in listOf("", "visible")
        // L'id è in un altro namespace, che ha due indirizzi: conta solo che si chiami «id».
        val id = (0 until attributes.length).firstOrNull { attributes.getLocalName(it) == "id" }
        sheets += attributes.getValue("name").orEmpty() to id?.takeIf { isVisible }?.let { attributes.getValue(it) }
    }
}

private class Styles : Part() {
    /** Per ogni stile di cella, quante cifre fa vedere come minimo: vedi [digitsShownBy]. */
    val widths = mutableListOf<Int>()

    /** Di quanti colori è lo sfondo delle celle. */
    var fills = 0
        private set
    private val formats = mutableMapOf<String, Int>()

    /** Le celle citano solo gli stili di questo elenco. Ce n'è un altro con gli stessi elementi. */
    private var isForCells = false

    override fun startElement(uri: String?, name: String, qName: String?, attributes: Attributes) {
        when (name) {
            "numFmt" -> formats[attributes.getValue("numFmtId").orEmpty()] = digitsShownBy(attributes.getValue("formatCode").orEmpty())
            "fill" -> fills++
            "cellXfs" -> isForCells = true
            "xf" -> if (isForCells) widths += formats[attributes.getValue("numFmtId")] ?: 0
        }
    }

    override fun endElement(uri: String?, name: String, qName: String?) {
        if (name == "cellXfs") isForCells = false
    }
}

/** I testi del file, che le celle citano per posizione. Uno con più stili è spezzato in più «t». */
private class SharedStrings : Part() {
    val strings = mutableListOf<String>()
    private val pieces = StringBuilder()

    /** Vero dentro la pronuncia, che Excel aggiunge ai testi giapponesi. */
    private var phonetic = false

    override fun startElement(uri: String?, name: String, qName: String?, attributes: Attributes) {
        when (name) {
            "si" -> pieces.clear()
            "rPh" -> phonetic = true
            "t" -> if (!phonetic) text = StringBuilder()
        }
    }

    override fun endElement(uri: String?, name: String, qName: String?) {
        when (name) {
            "t" -> pieces.append(takeText())
            "rPh" -> phonetic = false
            "si" -> strings += unescape(pieces.toString())
        }
    }
}

/** [widths] sono quelle di [Styles], [room] i posti che restano: vedi [MAX_PLACES]. */
private class SheetCells(private val shared: List<String>, private val widths: List<Int>, var room: Int) : Part() {
    val rows = mutableListOf<List<String>>()
    private var row = mutableListOf<String>()
    private var column = 0
    private var type: String? = null
    private var width = 0
    private val value = StringBuilder()
    private var phonetic = false

    override fun startElement(uri: String?, name: String, qName: String?, attributes: Attributes) {
        when (name) {
            "row" -> {
                // Le righe vuote nel file non ci sono, e il numero di quella dopo fa un salto.
                val number = attributes.getValue("r")?.toIntOrNull() ?: (rows.size + 1)
                repeat(number.coerceAtMost(MAX_ROWS) - 1 - rows.size) { rows.add(emptyList()) }
                row = mutableListOf()
                column = -1
            }
            "c" -> {
                // Se non dice dov'è, viene subito dopo quella di prima.
                column = attributes.getValue("r")?.let { columnOf(it) } ?: (column + 1)
                type = attributes.getValue("t")
                width = attributes.getValue("s")?.toIntOrNull()?.let { widths.getOrNull(it) } ?: 0
                value.clear()
            }
            "rPh" -> phonetic = true
            "v", "t" -> if (!phonetic) text = StringBuilder()
        }
    }

    override fun endElement(uri: String?, name: String, qName: String?) {
        when (name) {
            "v", "t" -> value.append(takeText())
            "rPh" -> phonetic = false
            "c" -> {
                val cell = cellText()
                if (cell.isNotEmpty() && column in 0..<MAX_COLUMNS) {
                    while (row.size <= column) {
                        if (--room < 0) throw SAXException("troppo grande per essere una rubrica")
                        row += ""
                    }
                    row[column] = cell
                }
            }
            "row" -> rows.add(row)
        }
    }

    private fun cellText(): String = when (type) {
        "s" -> value.toString().trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
        "inlineStr", "str" -> unescape(value.toString())
        "e" -> "" // un errore, come #N/D
        "b" -> value.toString()
        else -> plainDigits(value.toString().trim(), width)
    }
}

/** «C12» è la colonna 2: le colonne si contano da zero. */
private fun columnOf(reference: String): Int =
    reference.takeWhile { it in 'A'..'Z' }.fold(0) { column, letter -> column * 26 + (letter - 'A' + 1) } - 1

/** Excel scrive così i caratteri che in XML non possono stare: un ritorno a capo di Windows è _x000D_. */
private val ESCAPE = Regex("_x([0-9A-Fa-f]{4})_")

private fun unescape(text: String): String =
    if ("_x" !in text) text else ESCAPE.replace(text) { it.groupValues[1].toInt(16).toChar().toString() }

// ── Scrivere ────────────────────────────────────────────────────────────

internal fun writeXlsx(sheet: RawSheet, output: OutputStream) {
    val strings = LinkedHashMap<String, Int>()
    val cells = sheetXml(sheet) { text -> strings.getOrPut(text) { strings.size } }
    val zip = ZipOutputStream(output)
    fun part(name: String, xml: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n" + xml).encodeToByteArray())
        zip.closeEntry()
    }
    part("[Content_Types].xml", CONTENT_TYPES)
    part("_rels/.rels", PACKAGE_RELATIONSHIPS)
    part("xl/workbook.xml", workbookXml(sheet.name))
    part("xl/_rels/workbook.xml.rels", WORKBOOK_RELATIONSHIPS)
    part("xl/styles.xml", STYLES)
    part("xl/sharedStrings.xml", sharedStringsXml(strings.keys))
    part("xl/worksheets/sheet1.xml", cells)
    zip.finish()
}

/**
 * Le celle sono tutte testo, e lo sono le colonne per quelle che si scriveranno poi in Excel: se fossero numeri
 * perderebbero il «+» e gli zeri davanti. L'ordine degli elementi lo impone il formato, e Excel rifiuta il file se cambia.
 */
private fun sheetXml(sheet: RawSheet, indexOf: (String) -> Int): String = buildString {
    val columns = sheet.cells.first().indices
    append("""<worksheet xmlns="$MAIN">""")
    append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""")
    append("""<selection pane="bottomLeft" activeCell="B2" sqref="B2"/></sheetView></sheetViews>""")
    append("""<sheetFormatPr defaultRowHeight="15"/><cols>""")
    for (column in columns) {
        append("""<col min="${column + 1}" max="${column + 1}" width="${sheet.columnWidth(column)}" style="$TEXT_STYLE" customWidth="1"/>""")
    }
    append("</cols><sheetData>")
    for ((row, values) in sheet.cells.withIndex()) {
        append("""<row r="${row + 1}">""")
        for ((column, value) in values.withIndex()) if (value.isNotEmpty()) {
            append("""<c r="${reference(column, row)}" s="${if (row == 0) HEADER_STYLE else TEXT_STYLE}" t="s">""")
            append("<v>${indexOf(value)}</v></c>")
        }
        append("</row>")
    }
    append("</sheetData>")
    // Senza questo Excel segna ogni numero di telefono con un triangolo verde.
    val all = "${reference(0, 0)}:${reference(columns.last, sheet.cells.lastIndex)}"
    append("""<ignoredErrors><ignoredError sqref="$all" numberStoredAsText="1"/></ignoredErrors></worksheet>""")
}

/** «C12» per la colonna 2 e la riga 11. Le colonne dell'app sono sei: una lettera basta. */
private fun reference(column: Int, row: Int) = "${'A' + column}${row + 1}"

private fun sharedStringsXml(strings: Collection<String>): String = buildString {
    append("""<sst xmlns="$MAIN" uniqueCount="${strings.size}">""")
    for (text in strings) {
        // Senza, chi apre il file può buttare gli spazi in fondo. Lo schema non lo prevede: Excel lo mette solo se serve.
        val space = if (text.trim() == text) "" else " xml:space=\"preserve\""
        append("<si><t$space>${escape(text)}</t></si>")
    }
    append("</sst>")
}

private fun workbookXml(name: String) =
    """<workbook xmlns="$MAIN" xmlns:r="$RELATIONS"><sheets><sheet name="${escape(name)}" sheetId="1" r:id="rId1"/></sheets></workbook>"""

private fun escape(text: String): String = buildString {
    for (char in ESCAPE.replace(text) { "_x005F" + it.value }) when {
        char == '&' -> append("&amp;")
        char == '<' -> append("&lt;")
        char == '>' -> append("&gt;")
        char == '"' -> append("&quot;")
        // In XML non può stare nemmeno come entità.
        char < ' ' && char !in "\t\n\r" || char == '\uFFFE' || char == '\uFFFF' -> append("_x${char.code.toString(16).uppercase().padStart(4, '0')}_")
        else -> append(char)
    }
}

private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val RELATIONS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006"
private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

private const val CONTENT_TYPES = """<Types xmlns="$PACKAGE/content-types">""" +
    """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
    """<Default Extension="xml" ContentType="application/xml"/>""" +
    """<Override PartName="/xl/workbook.xml" ContentType="$TYPE.sheet.main+xml"/>""" +
    """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="$TYPE.worksheet+xml"/>""" +
    """<Override PartName="/xl/styles.xml" ContentType="$TYPE.styles+xml"/>""" +
    """<Override PartName="/xl/sharedStrings.xml" ContentType="$TYPE.sharedStrings+xml"/></Types>"""

private const val PACKAGE_RELATIONSHIPS = """<Relationships xmlns="$PACKAGE/relationships">""" +
    """<Relationship Id="rId1" Type="$RELATIONS/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

private const val WORKBOOK_RELATIONSHIPS = """<Relationships xmlns="$PACKAGE/relationships">""" +
    """<Relationship Id="rId1" Type="$RELATIONS/worksheet" Target="worksheets/sheet1.xml"/>""" +
    """<Relationship Id="rId2" Type="$RELATIONS/styles" Target="styles.xml"/>""" +
    """<Relationship Id="rId3" Type="$RELATIONS/sharedStrings" Target="sharedStrings.xml"/></Relationships>"""

/** Le posizioni in cellXfs, qui sotto. */
private const val HEADER_STYLE = 1
private const val TEXT_STYLE = 2

/** Due obbligatori, che Excel usa come vuole lui, e quello dei titoli. */
private const val OUR_FILLS = 3

/** Il formato 49 è «Testo». */
private const val STYLES = """<styleSheet xmlns="$MAIN">""" +
    """<fonts count="2"><font><sz val="11"/><name val="Calibri"/><family val="2"/></font>""" +
    """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/><family val="2"/></font></fonts>""" +
    """<fills count="$OUR_FILLS"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""" +
    """<fill><patternFill patternType="solid"><fgColor rgb="FF00553A"/><bgColor indexed="64"/></patternFill></fill></fills>""" +
    """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
    """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
    """<cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
    """<xf numFmtId="49" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/>""" +
    """<xf numFmtId="49" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs>""" +
    """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""

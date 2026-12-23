package com.giulio.contacts2xls.data

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import jxl.Cell
import jxl.CellView
import jxl.ErrorCell
import jxl.NumberCell
import jxl.Sheet
import jxl.Workbook
import jxl.WorkbookSettings
import jxl.format.Colour
import jxl.format.Pattern
import jxl.read.biff.BiffException
import jxl.read.biff.PasswordException
import jxl.write.Label
import jxl.write.NumberFormats
import jxl.write.WritableCellFormat
import jxl.write.WritableFont
import jxl.write.WritableSheet
import jxl.write.WriteException

// Il formato .xls, con la libreria JExcelApi.

internal fun readXls(input: InputStream): List<RawSheet> {
    // Anche un .xlsx con la password è un file di questo tipo: dentro c'è l'altro, cifrato.
    val bytes = input.readBytes()
    if (bytes.contains(ENCRYPTED_PACKAGE)) throw SheetFailed(SheetProblem.PASSWORD)
    if (!bytes.isWhole()) throw SheetFailed(SheetProblem.CANNOT_OPEN)
    val workbook = try {
        Workbook.getWorkbook(bytes.inputStream(), settings())
    } catch (e: PasswordException) {
        throw SheetFailed(SheetProblem.PASSWORD, e)
    } catch (e: BiffException) {
        throw SheetFailed(SheetProblem.NOT_EXCEL, e)
    } catch (e: RuntimeException) {
        // Su un file rovinato JExcelApi si ferma dove capita, di solito leggendo oltre la fine.
        throw SheetFailed(SheetProblem.CANNOT_OPEN, e)
    }
    return try {
        // Uno per volta: JExcelApi legge un foglio solo quando glielo si chiede così.
        List(workbook.numberOfSheets) { workbook.getSheet(it).read() }
    } finally {
        workbook.close()
    }
}

private const val BLOCK = 512

/** Dove l'intestazione elenca i blocchi di indice, e quanti ce ne stanno. */
private const val INDEX_LIST = 76
private const val INDEX_BLOCKS = 109
private const val FREE = -1

/**
 * Se ci sono tutti i blocchi che il file dice di usare. Di un file tagliato a metà, per esempio da uno scaricamento
 * interrotto, JExcelApi può cercare per sempre la parte che manca.
 */
private fun ByteArray.isWhole(): Boolean {
    val blocks = size / BLOCK - 1 // il primo è l'intestazione, e non si conta
    if (blocks < 1) return false
    fun int(at: Int) = (3 downTo 0).fold(0) { value, byte -> value shl 8 or (this[at + byte].toInt() and 0xFF) }
    val indexes = List(INDEX_BLOCKS) { int(INDEX_LIST + 4 * it) }.filter { it >= 0 }
    if (indexes.any { it >= blocks }) return false
    // Ogni numero di un indice parla di un blocco: il primo del blocco 0, il secondo dell'1, e così via.
    val uses = indexes.flatMap { index -> List(BLOCK / 4) { int((index + 1) * BLOCK + 4 * it) } }
    return uses.indexOfLast { it != FREE } < blocks
}

/** Un foglio nascosto non si legge, ma si deve sapere che c'è: salvando sopra al file sparirebbe. */
private fun Sheet.read(): RawSheet {
    val cells = if (settings.isHidden) emptyList() else List(rows) { getRow(it).toList() }
    val hasComments = cells.flatten().any { it.cellFeatures?.comment != null }
    // I titoli li colora anche l'app.
    val isColored = cells.drop(1).flatten().any { it.cellFormat != null && it.cellFormat.pattern != Pattern.NONE }
    return RawSheet(name, cells.map { row -> row.map { it.text() } }, hasMore = hasComments || isColored || numberOfImages > 0)
}

private fun Cell.text(): String = when (this) {
    is NumberCell -> plainDigits(value.toString(), digitsShownBy(cellFormat?.format?.formatString.orEmpty()))
    is ErrorCell -> "" // come #N/D
    else -> contents
}

internal fun writeXls(sheet: RawSheet, output: OutputStream) {
    val workbook = Workbook.createWorkbook(output, settings())
    try {
        workbook.createSheet(sheet.name, 0).fill(sheet)
        workbook.write()
        workbook.close()
    } catch (e: WriteException) {
        throw IOException(e)
    }
}

private fun WritableSheet.fill(sheet: RawSheet) {
    val header = WritableCellFormat(WritableFont(WritableFont.ARIAL, 10, WritableFont.BOLD), NumberFormats.TEXT)
    header.setBackground(Colour.LIGHT_GREEN)
    // Testo, come le colonne: se no Excel butta via il «+» e gli zeri davanti.
    val text = WritableCellFormat(NumberFormats.TEXT)
    for ((row, cells) in sheet.cells.withIndex()) for ((column, value) in cells.withIndex()) {
        if (value.isNotEmpty()) addCell(Label(column, row, value, if (row == 0) header else text))
    }
    for (column in sheet.cells.first().indices) {
        setColumnView(column, CellView().apply {
            setSize(sheet.columnWidth(column) * CHARACTER)
            setFormat(text)
        })
    }
    settings.verticalFreeze = 1
}

/** Le larghezze sono in duecentocinquantaseiesimi di carattere. */
private const val CHARACTER = 256

/**
 * La lingua del telefono non deve cambiare quello che finisce nel file, e il garbage collector sa da sé quando passare.
 * I testi senza lettere fuori dall'alfabeto occidentale, nel file, sono di un byte a lettera: senza [encoding] JExcelApi li
 * leggerebbe come UTF-8, e gli accenti andrebbero persi.
 */
private fun settings() = WorkbookSettings().apply {
    locale = Locale.ROOT
    encoding = "windows-1252"
    setGCDisabled(true)
    setSuppressWarnings(true) // per ultimo: ogni WorkbookSettings nuovo riaccende gli avvisi
}

private val ENCRYPTED_PACKAGE = "EncryptedPackage".toByteArray(Charsets.UTF_16LE)

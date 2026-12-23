package com.giulio.contacts2xls.data

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs

enum class ExcelFormat(val extension: String, val mime: String) {

    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),

    /** Quello di Excel fino al 2003, e dell'app fino alla 1.21. */
    XLS("xls", "application/vnd.ms-excel");

    companion object {
        /** Il formato che ci si aspetta da un file con questo nome. */
        fun named(name: String): ExcelFormat = if (name.endsWith(".xls", ignoreCase = true)) XLS else XLSX
    }
}

/** Perché un file non si legge o non si scrive. */
enum class SheetProblem {
    NOT_EXCEL,
    PASSWORD,
    NO_NUMBERS,
    CANNOT_OPEN,
    CANNOT_SAVE,
}

class SheetFailed(val problem: SheetProblem, cause: Throwable? = null) : IOException(problem.name, cause)

/** Legge i contatti da un file di Excel. Il formato si riconosce dai primi byte, perché il nome può mentire. */
fun readContacts(input: InputStream): SheetContent {
    val sheets = try {
        val file = BufferedInputStream(input)
        when (file.peekFormat()) {
            ExcelFormat.XLSX -> readXlsx(file)
            ExcelFormat.XLS -> readXls(file)
            null -> throw SheetFailed(SheetProblem.NOT_EXCEL)
        }
    } catch (e: SheetFailed) {
        throw e
    } catch (e: IOException) {
        throw SheetFailed(SheetProblem.CANNOT_OPEN, e)
    }
    return sheets.read() ?: throw SheetFailed(SheetProblem.NO_NUMBERS)
}

/** [italian] decide la lingua dei titoli delle colonne. Per rileggerli va bene qualunque lingua. */
fun writeContacts(entries: List<Entry>, format: ExcelFormat, italian: Boolean, output: OutputStream) {
    val sheet = RawSheet(SHEET_NAME, entries.toCells(italian))
    when (format) {
        ExcelFormat.XLSX -> writeXlsx(sheet, output)
        ExcelFormat.XLS -> writeXls(sheet, output)
    }
}

private val ZIP_START = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
private val OLE_START = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())

private fun BufferedInputStream.peekFormat(): ExcelFormat? {
    mark(ZIP_START.size)
    val start = ByteArray(ZIP_START.size)
    var filled = 0
    while (filled < start.size) {
        val count = read(start, filled, start.size - filled)
        if (count < 0) break
        filled += count
    }
    reset()
    return when {
        start.contentEquals(ZIP_START) -> ExcelFormat.XLSX
        start.contentEquals(OLE_START) -> ExcelFormat.XLS
        else -> null
    }
}

/**
 * Un numero di telefono scritto in Excel senza apostrofo diventa un numero vero, e nel file può stare come 3.93331234567E11:
 * qui torna a essere la fila delle sue cifre. Lo zero davanti Excel l'ha buttato via, a meno che il formato della cella non
 * voglia sempre almeno [width] cifre.
 */
internal fun plainDigits(number: String, width: Int = 0): String {
    val value = number.toBigDecimalOrNull(EXCEL_PRECISION) ?: return number
    val digits = when {
        value.signum() == 0 -> BigDecimal.ZERO.toPlainString()
        // Un esponente enorme diventerebbe un testo di miliardi di zeri.
        abs(value.scale()) > LONGEST_NUMBER -> return number
        else -> value.stripTrailingZeros().toPlainString()
    }
    return if (digits.all(Char::isAsciiDigit)) digits.padStart(width, '0') else digits
}

/** Quante cifre fa vedere un formato fatto solo di zeri, come «0000000000» o «000 0000000»; 0 per tutti gli altri. */
internal fun digitsShownBy(format: String): Int {
    val zeros = format.filterNot { it in " -/()\\\"" }
    return if (zeros.length <= LONGEST_NUMBER && zeros.all { it == '0' }) zeros.length else 0
}

/** Excel non ricorda più di quindici cifre: quelle dopo sono solo rumore. */
private val EXCEL_PRECISION = MathContext(15)

private const val LONGEST_NUMBER = 40

/** Se dentro c'è [part], byte per byte. */
internal fun ByteArray.contains(part: ByteArray): Boolean {
    for (start in 0..size - part.size) {
        if (this[start] == part[0] && part.indices.all { this[start + it] == part[it] }) return true
    }
    return false
}

/** Larga abbastanza per il testo più lungo della colonna, ma non più di mezzo schermo di un computer. */
internal fun RawSheet.columnWidth(column: Int): Int =
    cells.maxOf { row -> row.getOrNull(column)?.length ?: 0 }.let { if (it == 0) 3 else (it + 3).coerceIn(10, 42) }

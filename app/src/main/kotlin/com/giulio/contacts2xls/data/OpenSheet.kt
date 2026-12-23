package com.giulio.contacts2xls.data

import kotlinx.serialization.Serializable

/**
 * Un file aperto, con le modifiche non ancora salvate. Si salva anche come bozza, così se Android chiude l'app non si
 * perde niente.
 */
@Serializable
data class OpenSheet(
    val uri: String,
    val name: String,
    val format: ExcelFormat,
    /** Se ci si può salvare sopra: se no, le modifiche vanno in un file nuovo. */
    val writable: Boolean,
    val rows: List<Row>,
    /** Com'era l'ultima volta che è stato aperto o salvato. */
    val saved: List<Entry>,
    /** Le righe per cui ha deciso chi usa l'app: importarla o no. Per le altre vale [Standing.isAddition]. */
    val decided: Map<Int, Boolean> = emptyMap(),
    /** Quando è stato aperto: distingue un file da quello aperto dopo, anche se è lo stesso. */
    val openedAt: Long = 0,
    /** L'identità della prossima riga. Una già usata non torna: la sua riga, se tolta per sbaglio, può tornare lei. */
    private val nextId: Int = rows.size + 1,
) {
    /** Una riga del foglio. L'[id] resta suo anche se le righe sopra cambiano. */
    @Serializable
    data class Row(val id: Int, val entry: Entry)

    val entries: List<Entry> get() = rows.map { it.entry }

    val isModified: Boolean get() = entries != saved

    fun edited(id: Int, entry: Entry): OpenSheet =
        copy(rows = rows.map { if (it.id == id) it.copy(entry = entry) else it }, decided = decided - id)

    fun without(id: Int): OpenSheet = copy(rows = rows.filter { it.id != id })

    /** Rimette dov'era una riga appena tolta. */
    fun returning(row: Row, at: Int): OpenSheet = copy(rows = rows.toMutableList().apply { add(at.coerceAtMost(size), row) })

    /** Le righe nuove vanno in fondo, come in un foglio. */
    fun plus(added: List<Entry>): OpenSheet =
        copy(rows = rows + added.mapIndexed { index, entry -> Row(nextId + index, entry) }, nextId = nextId + added.size)

    fun deciding(ids: Collection<Int>, toImport: Boolean): OpenSheet = copy(decided = decided + ids.associateWith { toImport })

    /** Lo stesso foglio, appena salvato in [uri]. */
    fun savedAs(uri: String, name: String, format: ExcelFormat): OpenSheet =
        copy(uri = uri, name = name, format = format, writable = true, saved = entries)

    companion object {
        fun of(uri: String, name: String, format: ExcelFormat, writable: Boolean, entries: List<Entry>, openedAt: Long = 0) = OpenSheet(
            uri,
            name,
            format,
            writable,
            rows = entries.mapIndexed { index, entry -> Row(index + 1, entry) },
            saved = entries,
            openedAt = openedAt,
        )
    }
}

/** Una riga del foglio accanto al telefono. */
data class ComparedRow(
    val id: Int,
    val entry: Entry,
    val standing: Standing,
    /** Se verrà importata. */
    val chosen: Boolean,
)

/** Mette ogni riga accanto a quello che c'è sul telefono; [phone] è null se non si può leggere. */
fun OpenSheet.comparedWith(phone: PhoneIndex?): List<ComparedRow> {
    val standings = phone?.compare(entries) ?: List(rows.size) { Standing.Unknown }
    return rows.zip(standings) { row, standing ->
        ComparedRow(row.id, row.entry, standing, chosen = standing.isImportable && decided[row.id] ?: standing.isAddition)
    }
}

/** Che cosa succede alle righe importando: l'ordine è quello in cui si vedono. */
enum class Outcome { NEW, NEW_NUMBER, TO_CHECK, PRESENT, UNKNOWN }

val Standing.outcome: Outcome
    get() = when (this) {
        Standing.New -> Outcome.NEW
        is Standing.NewNumber -> Outcome.NEW_NUMBER
        is Standing.OtherName, Standing.Repeated, Standing.Incomplete -> Outcome.TO_CHECK
        Standing.Present -> Outcome.PRESENT
        Standing.Unknown -> Outcome.UNKNOWN
    }

/** Quello che c'è già, com'è scritto o due volte nel foglio, non si importa; e nemmeno quello a cui manca un pezzo. */
val Standing.isImportable: Boolean get() = isAddition || this is Standing.OtherName

fun List<ComparedRow>.toAdditions(): List<Addition> = additions(filter { it.chosen }.map { it.entry to it.standing })

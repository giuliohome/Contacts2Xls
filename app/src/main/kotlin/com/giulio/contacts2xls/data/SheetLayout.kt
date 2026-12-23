package com.giulio.contacts2xls.data

/** Le celle di un foglio, riga per riga. Le righe possono avere lunghezze diverse. */
typealias Cells = List<List<String>>

/** Il foglio che scrive l'app, dalla prima versione. */
const val SHEET_NAME = "Contacts"

/** Un foglio come sta nel file, prima di capire che cosa c'è nelle colonne. */
data class RawSheet(
    val name: String,
    val cells: Cells,
    /** Se nel file c'è anche altro: commenti, immagini, grafici, macro, righe colorate. */
    val hasMore: Boolean = false,
)

/** I contatti di un file. [ours] è vero se salvandoci sopra non si cancella niente di quello che c'è. */
data class SheetContent(val entries: List<Entry>, val ours: Boolean)

/** Le righe da scrivere, con sopra l'intestazione. */
fun List<Entry>.toCells(italian: Boolean): Cells {
    val titles = OUR_COLUMNS.map { it.title(italian) }
    val rows = map { with(it) { listOf(name, number, account.type, account.name, label) } }
    // La colonna A resta vuota, come nei fogli delle prime versioni.
    return (listOf(titles) + rows).map { listOf("") + it }
}

/**
 * Trova nomi e numeri nei fogli di un file: quelli di quest'app, anche di tanti anni fa, e quelli fatti a mano. Se sono più
 * d'uno vale quello dell'app, poi il primo con i titoli delle colonne: solo se nessuno li ha si guarda che cosa c'è nelle
 * celle. null se non c'è nemmeno un numero di telefono.
 */
fun List<RawSheet>.read(): SheetContent? {
    val sheets = sortedByDescending { it.name == SHEET_NAME }
    fun first(columnsOf: (RawSheet) -> Columns?) = sheets.firstNotNullOfOrNull { sheet -> columnsOf(sheet)?.let { sheet to it } }
    val (sheet, columns) = first { it.titledColumns() ?: it.oldColumns() } ?: first { it.guessColumns() } ?: return null
    val entries = sheet.cells.drop(columns.firstRow).flatMap { columns.entriesIn(it) }
    return SheetContent(entries, ours = size == 1 && sheet.holdsOnly(entries))
}

/** Se riscrivendolo verrebbe uguale. Se no c'è dell'altro, per esempio una nota o una colonna in più. */
private fun RawSheet.holdsOnly(entries: List<Entry>): Boolean {
    val present = cells.withoutBlanks()
    return name == SHEET_NAME && !hasMore && listOf(true, false).any { italian ->
        val ours = entries.toCells(italian).withoutBlanks()
        // Fino alla 1.21 l'intestazione non c'era.
        present == ours || present == ours.drop(1)
    }
}

private fun Cells.withoutBlanks(): Cells =
    map { row -> row.map { it.trim() }.dropLastWhile { it.isEmpty() } }.filter { it.isNotEmpty() }

// ── Le colonne ──────────────────────────────────────────────────────────

private class Columns(
    /** Dove cercare il nome, un modo dopo l'altro finché ce n'è uno: ogni modo sono le colonne da mettere in fila. */
    val names: List<List<Int>>,
    val numbers: List<NumberColumn>,
    val label: Int? = null,
    val accountType: Int? = null,
    val accountName: Int? = null,
    val firstRow: Int,
    /** Se in una cella può esserci più di un numero. In quelle scritte dall'app ce n'è sempre uno. */
    val canShareCells: Boolean = true,
) {
    /** Una riga per ogni numero. Se c'è solo il nome la si tiene, e l'app dirà che è incompleta. */
    fun entriesIn(row: List<String>): List<Entry> {
        fun cell(column: Int?) = column?.let { row.getOrNull(it) }.orEmpty().trim()
        val name = names.map { parts -> parts.map { cell(it) }.filter { it.isNotEmpty() }.joinToString(" ") }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val account = Account(cell(accountType), cell(accountName))
        val found = numbers.flatMap { column ->
            val label = column.kind.ifEmpty { cell(column.label ?: label).removePrefix(PREFERRED) }
            numbersIn(cell(column.place)).map { Entry(name, it, label, account) }
        }
        return found.ifEmpty { if (name.isEmpty()) emptyList() else listOf(Entry(name, "", cell(label), account)) }
    }

    private fun numbersIn(cell: String): List<String> {
        if (cell.isEmpty()) return emptyList()
        val parts = if (canShareCells) cell.split(BETWEEN_NUMBERS) else return listOf(cell)
        return if (parts.all(::looksLikeFullNumber)) parts else listOf(cell)
    }
}

/** Una colonna di numeri. Che numeri sono lo dice il suo titolo, o riga per riga la colonna [label]. */
private class NumberColumn(val place: Int, val kind: String = "", val label: Int? = null)

/** Che cosa separa due numeri nella stessa cella. I due punti sono quelli di Google; una virgola da sola è una pausa. */
private val BETWEEN_NUMBERS = Regex("""\s*(?::::|[/\n]|[,;]\s|\s[-–]\s)\s*""")

/** Google lo mette davanti al tipo del numero principale. */
private const val PREFERRED = "* "

/** Le colonne in cui almeno metà delle celle piene, da [firstRow] in giù, passa [test]. */
private fun RawSheet.columnsWhere(firstRow: Int = 0, test: (String) -> Boolean): Set<Int> {
    val filled = HashMap<Int, Int>()
    val good = HashMap<Int, Int>()
    for (row in cells.drop(firstRow)) for ((column, text) in row.withIndex()) if (text.isNotBlank()) {
        filled.merge(column, 1, Int::plus)
        if (test(text)) good.merge(column, 1, Int::plus)
    }
    return good.keys.filterTo(sortedSetOf()) { good.getValue(it) * 2 >= filled.getValue(it) }
}

/** Quante righe di titoli e di note può esserci sopra l'intestazione di un foglio fatto a mano. */
private const val HEADER_WITHIN = 10

/** Le colonne come le dicono i titoli. */
private fun RawSheet.titledColumns(): Columns? {
    for ((index, row) in cells.take(HEADER_WITHIN).withIndex()) {
        val header = Header(row)
        if (header.names.isEmpty()) continue
        val numbers = header.numbers(plausible = columnsWhere(index + 1, ::looksLikeNumber))
        if (numbers.isNotEmpty()) return Columns(
            header.names,
            numbers,
            label = header[Field.LABEL],
            accountType = header[Field.ACCOUNT_TYPE],
            accountName = header[Field.ACCOUNT_NAME],
            firstRow = index + 1,
            canShareCells = !header.isOurs,
        )
    }
    return null
}

/** I fogli delle versioni fino alla 1.21: niente intestazione, la prima riga e la prima colonna vuote. */
private fun RawSheet.oldColumns(): Columns? {
    val isOld = name == SHEET_NAME && cells.size > 1 && cells.first().all { it.isBlank() } &&
        cells.all { row -> row.size <= 5 && row.firstOrNull().isNullOrBlank() }
    if (!isOld) return null
    return Columns(listOf(listOf(1)), listOf(NumberColumn(2)), accountType = 3, accountName = 4, firstRow = 1, canShareCells = false)
}

/**
 * Senza titoli che si conoscono i numeri stanno dove le celle sembrano numeri. Quelli corti non bastano: possono essere
 * prezzi, date o CAP. Il nome è nella prima colonna di parole, a meno che almeno il suo titolo si capisca.
 */
private fun RawSheet.guessColumns(): Columns? {
    val numbers = columnsWhere(test = ::looksLikeFullNumber)
    val firstRow = cells.indexOfFirst { row -> numbers.any { looksLikeNumber(row.getOrNull(it).orEmpty()) } }
    if (firstRow < 0) return null
    val titled = cells.take(firstRow).flatMap { Header(it).names }.filter { parts -> parts.none { it in numbers } }
    val words = columnsWhere { text -> text.any(Char::isLetter) }.take(1)
    val names = titled.ifEmpty { listOf(words) }
    return if (names.all { it.isEmpty() }) null else Columns(names, numbers.map { NumberColumn(it) }, firstRow = firstRow)
}

// ── I titoli ────────────────────────────────────────────────────────────

/** Che cosa può esserci in una colonna, e con quali titoli si riconosce. Il primo è quello che scrive l'app. */
private enum class Field(private val english: List<String>, private val italian: List<String>) {
    /** Quello intero; o solo quello di battesimo, se il cognome sta in un'altra colonna. */
    NAME(listOf("Name"), listOf("Nome")),
    FULL_NAME(
        listOf("Full name", "Display name", "Contact name"),
        listOf("Nome e cognome", "Cognome e nome", "Nome cognome", "Cognome nome", "Nome completo", "Nominativo"),
    ),
    GIVEN_NAME(listOf("First name", "Given name"), listOf("Nome di battesimo")),
    MIDDLE_NAME(listOf("Middle name", "Additional name"), listOf("Secondo nome")),
    SURNAME(listOf("Last name", "Surname", "Family name"), listOf("Cognome")),

    /** Chi è, quando un nome non c'è: per esempio un negozio. */
    WHO(
        listOf("Contact", "Company", "Organization", "Organization name", "Organization 1 name", "Customer", "Client"),
        listOf("Contatto", "Azienda", "Società", "Ditta", "Ragione sociale", "Cliente", "Referente"),
    ),

    /** Se accanto c'è un telefono, può essere il numero civico. */
    NUMBER(listOf("Number", "Numbers"), listOf("Numero", "Numeri")),
    PHONE(listOf("Phone", "Phone number", "Telephone", "Tel"), listOf("Telefono", "Numero di telefono", "Recapito")),
    ACCOUNT_TYPE(listOf("Account type"), listOf("Tipo di account")),
    ACCOUNT_NAME(listOf("Account"), listOf("Account")),
    LABEL(listOf("Type", "Label"), listOf("Tipo", "Etichetta"));

    fun title(italian: Boolean): String = (if (italian) this.italian else english).first()

    companion object {
        private val inEnglish = byTitle { it.english }
        private val inItalian = byTitle { it.italian }

        private fun byTitle(titles: (Field) -> List<String>) =
            entries.flatMap { field -> titles(field).map { it.asTitle() to field } }.toMap()

        fun titled(title: String): Field? = inEnglish[title] ?: inItalian[title]

        fun isItalian(title: String): Boolean = title in inItalian && title !in inEnglish
    }
}

/** Dalla colonna B in poi. Le prime quattro sono al posto che avevano nella prima versione dell'app. */
private val OUR_COLUMNS = listOf(Field.NAME, Field.NUMBER, Field.ACCOUNT_TYPE, Field.ACCOUNT_NAME, Field.LABEL)

/** Che numero è, quando lo dice il titolo della colonna. Il nome è quello di Android, che importandolo lo riconosce. */
private enum class Kind(val english: String, val italian: String, private vararg val words: String) {
    MOBILE("Mobile", "Cellulare", "mobile", "cell", "cellphone", "cellulare", "cellulari", "smartphone"),
    HOME("Home", "Casa", "home", "casa", "fisso", "abitazione"),
    WORK("Work", "Lavoro", "work", "office", "business", "lavoro", "ufficio"),
    MAIN("Main", "Principale", "main", "primary", "principale"),
    OTHER("Other", "Altro", "other", "altro");

    companion object {
        fun saidBy(word: String): Kind? = entries.find { word in it.words }
    }
}

/** Basta una di queste parole a fare la colonna di un numero. */
private val PHONE_WORDS = setOf("phone", "phones", "telephone", "tel", "telefono", "telefoni", "telefonico", "telefonici")

/** Una riga che può essere quella dei titoli. */
private class Header(row: List<String>) {
    private val titles = row.map { it.asTitle() }
    private val fields = titles.map { Field.titled(it) }
    private val isItalian = titles.any { Field.isItalian(it) }

    val isOurs: Boolean = fields == listOf(null) + OUR_COLUMNS

    operator fun get(field: Field): Int? = fields.indexOf(field).takeIf { it >= 0 }

    /** Vale quello intero. Se non c'è, si mettono insieme i pezzi. */
    val names: List<List<Int>>
        get() {
            val given = this[Field.GIVEN_NAME]
            val whole = this[Field.FULL_NAME] ?: this[Field.NAME].takeIf { given != null }
            val pieces = listOf(given ?: this[Field.NAME], this[Field.MIDDLE_NAME], this[Field.SURNAME])
            return listOf(listOf(whole), pieces, listOf(this[Field.WHO])).map { it.filterNotNull() }.filter { it.isNotEmpty() }
        }

    /** [plausible] sono le colonne in cui sotto il titolo ci sono dei numeri: se il titolo dice poco, conta anche quello. */
    fun numbers(plausible: Set<Int>): List<NumberColumn> {
        val phones = titles.indices.filter { fields[it] == Field.PHONE || it in plausible && (fields[it] == Field.NUMBER || speaksOfPhones(it)) }
        return phones.ifEmpty { listOfNotNull(this[Field.NUMBER]) }.map { column ->
            NumberColumn(column, kindOf(column)?.let { if (isItalian) it.italian else it.english }.orEmpty(), labelOf(column))
        }
    }

    private fun wordsOf(column: Int) = titles[column].split(' ')

    private fun kindOf(column: Int): Kind? = wordsOf(column).firstNotNullOfOrNull { Kind.saidBy(it) }

    /** «N. telefono ufficio», «Cellulare 2», o anche solo «Casa». */
    private fun speaksOfPhones(column: Int): Boolean =
        wordsOf(column).any { it in PHONE_WORDS || Kind.saidBy(it) == Kind.MOBILE } ||
            wordsOf(column).filterNot { it.all(Char::isDigit) }.let { words -> words.isNotEmpty() && words.all { Kind.saidBy(it) != null } }

    /** Nei file di Google ogni numero ha accanto la sua colonna del tipo: «Phone 1 - Label» e «Phone 1 - Value». */
    private fun labelOf(column: Int): Int? {
        if ("value" !in titles[column]) return null
        return listOf("label", "type").map { titles.indexOf(titles[column].replace("value", it)) }.firstOrNull { it >= 0 }
    }
}

/** Maiuscole e punteggiatura non contano: «TEL.» è «Tel», «Phone 1 - Value» è «Phone 1 Value». */
private fun String.asTitle() = map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").asKey()

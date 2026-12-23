package com.giulio.contacts2xls.data

/** Che cosa succede a una riga del foglio se la si importa: dipende da quello che c'è già sul telefono. */
sealed interface Standing {

    /** Sul telefono non c'è né il nome né il numero. */
    data object New : Standing

    /** Il nome c'è, ma non con questo numero. */
    data class NewNumber(val person: Person) : Standing

    /** C'è già, con lo stesso nome. */
    data object Present : Standing

    /** Il numero c'è già, ma con un altro nome. */
    data class OtherName(val person: Person) : Standing

    /** Più su nel foglio c'è già una riga uguale. */
    data object Repeated : Standing

    /** Senza un nome o senza un numero non si può importare. */
    data object Incomplete : Standing

    /** Non si sa: la rubrica non si può leggere, o non si è ancora letta. */
    data object Unknown : Standing
}

/**
 * Se importando tutto si importa anche questa. Un numero che c'è già sotto un altro nome no: di solito è la stessa
 * persona scritta in un altro modo, e chi la vuole due volte la importa da sola.
 */
val Standing.isAddition: Boolean get() = this is Standing.New || this is Standing.NewNumber

/** La rubrica del telefono, pronta per cercarci un nome o un numero senza scorrerla ogni volta. */
class PhoneIndex(people: List<Person>) {

    private val byName: Map<String, List<Person>> = people.groupBy { it.name.asKey() }

    private val byNumber: Map<String, List<Pair<Dialed, Person>>> = people
        .flatMap { person -> person.phones.mapNotNull { phone -> Dialed.of(phone.number)?.to(person) } }
        .groupBy { (number, _) -> number.key }

    fun named(name: String): List<Person> = byName[name.asKey()].orEmpty()

    fun withNumber(number: Dialed): List<Person> =
        byNumber[number.key].orEmpty().filter { (known, _) -> known.sameAs(number) }.map { (_, person) -> person }

    /** Le persone di cui parlano [entries], ognuna una volta. */
    fun peopleIn(entries: List<Entry>): List<Person> = entries
        .flatMap { entry -> Dialed.of(entry.number)?.let { withNumber(it) }.orEmpty().filter { it.name.asKey() == entry.name.asKey() } }
        .distinctBy { it.id }
}

/** Confronta le righe del foglio con la rubrica del telefono. La risposta ha lo stesso ordine delle righe. */
fun PhoneIndex.compare(entries: List<Entry>): List<Standing> {
    val seen = mutableMapOf<Pair<String, String>, MutableList<Dialed>>()
    return entries.map { entry ->
        val number = Dialed.of(entry.number)
        if (number == null || entry.name.isBlank()) return@map Standing.Incomplete
        val above = seen.getOrPut(entry.name.asKey() to number.key) { mutableListOf() }
        val repeated = above.any { it.sameAs(number) }
        above += number
        if (repeated) Standing.Repeated else standing(entry.name, number)
    }
}

private fun PhoneIndex.standing(name: String, number: Dialed): Standing {
    val sameNumber = withNumber(number)
    val sameName = named(name)
    return when {
        sameNumber.any { it.name.asKey() == name.asKey() } -> Standing.Present
        sameName.isNotEmpty() -> Standing.NewNumber(sameName.first())
        sameNumber.isNotEmpty() -> Standing.OtherName(sameNumber.first())
        else -> Standing.New
    }
}

/** Due nomi sono lo stesso anche se cambiano le maiuscole o gli spazi. */
fun String.asKey(): String = trim().replace(SPACES, " ").lowercase()

private val SPACES = Regex("""[\s\u00A0]+""")

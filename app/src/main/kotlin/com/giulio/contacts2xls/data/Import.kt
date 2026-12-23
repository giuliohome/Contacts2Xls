package com.giulio.contacts2xls.data

/** Quello che un'importazione aggiunge al telefono. Non cambia e non toglie mai niente di quello che c'è già. */
sealed interface Addition {

    /** I numeri da aggiungere. Il nome dentro ogni riga è quello scritto nel foglio. */
    val phones: List<Entry>

    data class NewPerson(val name: String, override val phones: List<Entry>) : Addition

    data class NewNumbers(val person: Person, override val phones: List<Entry>) : Addition
}

/** Per ogni persona Android vuole due o tre operazioni, più una per numero. */
private val Addition.operations: Int get() = 3 + phones.size

/** Divide un'importazione lunga in gruppi da non più di [limit] operazioni. */
fun List<Addition>.inBatches(limit: Int): List<List<Addition>> {
    val batches = mutableListOf<MutableList<Addition>>()
    var room = 0
    for (addition in this) {
        if (addition.operations > room) {
            batches += mutableListOf<Addition>()
            room = limit
        }
        batches.last() += addition
        room -= addition.operations
    }
    return batches
}

/**
 * Raccoglie per persona le righe da importare: chi nel foglio ha due numeri diventa un contatto solo. Le righe che non
 * aggiungono niente si saltano, anche se qualcuno le ha scelte.
 */
fun additions(chosen: List<Pair<Entry, Standing>>): List<Addition> {
    val phones = LinkedHashMap<Any, MutableList<Entry>>()
    for ((entry, standing) in chosen) when (standing) {
        is Standing.New, is Standing.OtherName -> phones.getOrPut(entry.name.asKey()) { mutableListOf() } += entry
        is Standing.NewNumber -> phones.getOrPut(standing.person) { mutableListOf() } += entry
        Standing.Present, Standing.Repeated, Standing.Incomplete, Standing.Unknown -> Unit
    }
    return phones.map { (whose, entries) ->
        if (whose is Person) Addition.NewNumbers(whose, entries) else Addition.NewPerson(entries.first().name.trim(), entries)
    }
}

package com.giulio.contacts2xls.ui

import com.giulio.contacts2xls.data.Person

// La scelta delle persone nell'elenco, senza niente di grafico. Chi è scelto si riconosce dall'id.

/** Le righe tutte scelte intorno a [index], o null se quella riga non è scelta. */
fun List<Person>.runAround(index: Int, chosen: Set<Long>): IntRange? {
    fun isChosen(i: Int) = getOrNull(i)?.id in chosen
    if (!isChosen(index)) return null
    var first = index
    while (isChosen(first - 1)) first--
    var last = index
    while (isChosen(last + 1)) last++
    return first..last
}

/**
 * Chi è scelto tirando la maniglia di un tratto dalla sua ultima riga, [from], fino a [to]: scendendo si aggiungono le
 * righe che si incontrano, risalendo si tolgono. [before] è chi era scelto prima di cominciare a tirare.
 */
fun List<Person>.pulled(before: Set<Long>, from: Int, to: Int): Set<Long> =
    if (to >= from) before + idsIn(from..to) else before - idsIn(to + 1..from)

/** Chi è scelto trascinando il dito da una riga [from], in su o in giù, fino a [to]. */
fun List<Person>.swept(before: Set<Long>, from: Int, to: Int): Set<Long> = before + idsIn(minOf(from, to)..maxOf(from, to))

private fun List<Person>.idsIn(rows: IntRange): Set<Long> = slice(rows).mapTo(mutableSetOf()) { it.id }

/** Che posto avrà nel file ognuno di quelli scelti, contando da 1. Si contano le persone, non le righe. */
fun List<Person>.placesInFile(chosen: Set<Long>): Map<Long, Int> {
    val places = HashMap<Long, Int>()
    for (person in this) if (person.id in chosen) places[person.id] = places.size + 1
    return places
}

/** Chi ha [query] nel nome, all'inizio di una parola, o in un numero. */
fun List<Person>.matching(query: String): List<Person> {
    val text = query.trim()
    if (text.isEmpty()) return this
    val digits = text.filter { it.isDigit() }
    // «333 12» è un numero, «Bar 2» no.
    val isNumber = digits.isNotEmpty() && text.none { it.isLetter() }
    return filter { person ->
        person.name.hasWordStarting(text) || isNumber && person.phones.any { phone -> digits in phone.number.filter { it.isDigit() } }
    }
}

private fun String.hasWordStarting(text: String): Boolean {
    var at = indexOf(text, ignoreCase = true)
    while (at >= 0) {
        if (at == 0 || !this[at - 1].isLetterOrDigit()) return true
        at = indexOf(text, at + 1, ignoreCase = true)
    }
    return false
}

package com.giulio.contacts2xls.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.util.lerp
import com.giulio.contacts2xls.data.Person
import kotlin.math.max
import kotlin.math.min

/** Le persone che cominciano con la stessa lettera, dalla riga [start] fino a quella prima di [end]. */
@Immutable
data class Section(val label: String, val start: Int, val end: Int)

/** Divide l'elenco, che è già in ordine, secondo la lettera che [labelOf] dà a ogni nome. */
fun List<Person>.sections(labelOf: (String) -> String): List<Section> {
    val starts = LinkedHashMap<String, Int>()
    forEachIndexed { row, person -> starts.getOrPut(labelOf(person.name)) { row } }
    val ends = starts.values.drop(1) + size
    return starts.entries.zip(ends) { (label, start), end -> Section(label, start, end) }
}

/** Una lettera dell'indice: dove sta, e quanto è dentro la lente, da 0 a 1. */
@Immutable
data class Letter(val start: Float, val end: Float, val inLens: Float) {
    val center: Float get() = (start + end) / 2
}

/** L'indice in un certo momento: la lente va da [lensStart] a [lensEnd]. */
@Immutable
data class Index(val letters: List<Letter>, val lensStart: Float, val lensEnd: Float)

/** Le misure della lente: quanto è larga una lettera lì dentro, e lo spazio fra le lettere e il bordo, dentro e fuori. */
@Immutable
data class Lens(val letter: Float, val inside: Float, val outside: Float)

/**
 * Mette in fila le lettere in [width], e più larghe quelle che si vedono nell'elenco, dalla riga [firstRow] alla
 * [lastRow]. Le righe si contano con la virgola: così la lente scorre insieme all'elenco, senza scatti.
 */
fun List<Section>.indexed(firstRow: Float, lastRow: Float, width: Float, lens: Lens): Index {
    // Una lettera entra nella lente mentre la sua prima riga entra nell'elenco.
    val inLens = map { section -> (min(lastRow, section.end.toFloat()) - max(firstRow, section.start.toFloat())).coerceIn(0f, 1f) }
    val first = inLens.indexOfFirst { it > 0f }
    val last = inLens.indexOfLast { it > 0f }
    val shown = inLens.sum()
    val margin = lens.inside + lens.outside
    val room = (width - 2 * margin * inLens.max() - shown * lens.letter) / max(size - shown, 1f)

    var x = 0f
    val letters = inLens.mapIndexed { i, now ->
        // Il margine si apre dove la lente comincia e si chiude dove finisce.
        val start = x + margin * max(now - (inLens.getOrNull(i - 1) ?: 0f), 0f)
        val end = start + lerp(room, lens.letter, now)
        x = end + margin * max(now - (inLens.getOrNull(i + 1) ?: 0f), 0f)
        Letter(start, end, now)
    }
    if (first < 0) return Index(letters, 0f, 0f)
    // Il bordo della lente passa da una lettera all'altra insieme a quella che entra o che esce.
    val start = lerp(letters[min(first + 1, last)].start, letters[first].start, inLens[first])
    val end = lerp(letters[max(last - 1, first)].end, letters[last].end, inLens[last])
    return Index(letters, start - lens.inside, end + lens.inside)
}

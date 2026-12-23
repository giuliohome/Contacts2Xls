package com.giulio.contacts2xls.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.max
import kotlin.math.min

/**
 * La lingua di terra che dalla riva, a [shore], copre una riga del file fino a [end]. [above] e [below] sono dove
 * arrivano quelle delle righe vicine: se arrivano alla stessa altezza le lingue diventano una sola.
 *
 * Gli angoli che sporgono hanno raggio [round], quelli che rientrano [turn]. Disegna solo il pezzo dentro la riga: il
 * resto di ogni angolo lo disegna la riga accanto.
 */
fun Path.addPatch(shore: Float, end: Float, top: Float, bottom: Float, above: Float, below: Float, round: Float, turn: Float) {
    // Un po' sotto la riva, che è dello stesso colore: così in mezzo non resta una riga.
    val start = shore - OVERLAP
    val tallest = (bottom - top) / 2
    moveTo(start, top)
    addCorner(end, above, top, isTop = true, min(round, tallest), min(turn, tallest))
    addCorner(end, below, bottom, isTop = false, min(round, tallest), min(turn, tallest))
    lineTo(start, bottom)
    close()
}

/** L'angolo fra questa riga, che arriva a [end], e quella vicina, che arriva a [other]. [y] è il confine. */
private fun Path.addCorner(end: Float, other: Float, y: Float, isTop: Boolean, round: Float, turn: Float) {
    val inside = if (isTop) 1f else -1f
    val step = end - other
    if (step >= 0f) {
        // Questa sporge di più: l'angolo è tondo verso fuori.
        val radius = min(round, step / 2)
        val box = Rect(Offset(end - radius, y + inside * radius), radius)
        if (isTop) {
            lineTo(end - radius, y)
            arcTo(box, 270f, 90f, forceMoveTo = false)
        } else {
            lineTo(end, y - radius)
            arcTo(box, 0f, 90f, forceMoveTo = false)
        }
    } else {
        // Sporge di più quella accanto: qui sotto si raccorda.
        val radius = min(turn, -step / 2)
        val box = Rect(Offset(end + radius, y + inside * radius), radius)
        if (isTop) {
            lineTo(end + radius, y)
            arcTo(box, 270f, -90f, forceMoveTo = false)
        } else {
            lineTo(end, y - radius)
            arcTo(box, 180f, -90f, forceMoveTo = false)
        }
    }
}

private const val OVERLAP = 1f

/** Il raccordo che resta su una riga senza terra, quando quella accanto ne ha. */
fun Path.addPatchIfAny(shore: Float, end: Float, top: Float, bottom: Float, above: Float, below: Float, round: Float, turn: Float) {
    if (max(end, max(above, below)) > shore) addPatch(shore, end, top, bottom, above, below, round, turn)
}

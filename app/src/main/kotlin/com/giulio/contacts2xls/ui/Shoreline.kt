package com.giulio.contacts2xls.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/** Un'insenatura: da [top] a [bottom] la riva rientra fino a [end]. */
data class Bay(val top: Float, val bottom: Float, val end: Float)

/** Una curva della riva: [sweep] gradi intorno a ([x], [y]) partendo da [start]. Fra una curva e l'altra si va dritti. */
data class Bend(val x: Float, val y: Float, val radius: Float, val start: Float, val sweep: Float)

/**
 * La riva, dall'alto in basso: una linea verticale a [shore] che ogni insenatura porta verso sinistra.
 *
 * È la traccia di una palla di raggio [turn] che rotola lungo la terraferma: dove non entra, la linea fa una curva.
 * Così due insenature vicine si uniscono da sole, e la riva non ha mai spigoli neanche mentre crescono. Gli angoli
 * delle insenature hanno raggio [round], che è al massimo metà della loro altezza.
 */
fun shoreline(shore: Float, bays: List<Bay>, round: Float, turn: Float): List<Bend> {
    val inlets = bays.filter { it.end < shore }.map { Inlet(it, round, reach = round + turn) }
    val alongShore = shore - turn
    val bends = mutableListOf<Bend>()

    /** La palla ferma in ([x], [y]) tocca prima [from] e poi [to]; null è la riva dritta. */
    fun turnAt(x: Float, y: Float, from: Inlet?, to: Inlet?) {
        val start = from?.angleFrom(x, y) ?: 0f
        val end = to?.angleFrom(x, y) ?: 0f
        if (from != null) bends += Bend(from.x, from.bottom, round, start = 180f, sweep = start)
        bends += Bend(x, y, turn, start, sweep = end - start)
        if (to != null) bends += Bend(to.x, to.top, round, start = 180f + end, sweep = -end)
    }

    for (i in 0..inlets.size) {
        val above = inlets.getOrNull(i - 1)
        val below = inlets.getOrNull(i)
        val between = if (above != null && below != null) above.meeting(below) else null
        if (between != null && between.x < alongShore) {
            turnAt(between.x, between.y, above, below)
        } else {
            if (above != null) turnAt(alongShore, above.bottom + above.distanceAt(alongShore), above, null)
            if (below != null) turnAt(alongShore, below.top - below.distanceAt(alongShore), null, below)
        }
    }
    return bends
}

/** Un'insenatura senza i suoi angoli tondi: la palla li tocca quando il suo centro è a distanza [reach] da qui. */
private class Inlet(bay: Bay, round: Float, private val reach: Float) {

    val x = bay.end + round
    val top = bay.top + round
    val bottom = bay.bottom - round

    /** Quanto sopra o sotto sta la palla che tocca questa insenatura, se il suo centro è a [ballX]. */
    fun distanceAt(ballX: Float): Float = other(max(x - ballX, 0f))

    /** Fin dove arriva a sinistra la palla che tocca questa insenatura, se il suo centro è a [ballY]. */
    private fun edgeAt(ballY: Float): Float = x - other(max(max(top - ballY, ballY - bottom), 0f))

    private fun other(side: Float) = sqrt(max(reach * reach - side * side, 0f))

    /** Dove si ferma la palla fra questa insenatura e quella [below]; null se ci passa in mezzo. */
    fun meeting(below: Inlet): Offset? {
        var high = below.top - reach
        var low = bottom + reach
        if (high > low) return null
        repeat(HALVINGS) {
            val middle = (high + low) / 2
            if (edgeAt(middle) < below.edgeAt(middle)) high = middle else low = middle
        }
        val y = (high + low) / 2
        return Offset(max(edgeAt(y), below.edgeAt(y)), y)
    }

    fun angleFrom(ballX: Float, ballY: Float): Float =
        atan2(ballY.coerceIn(top, bottom) - ballY, max(x - ballX, 0f)) * (180 / PI).toFloat()

    private companion object {
        /** Dimezzando l'intervallo venti volte l'errore è molto meno di un pixel. */
        const val HALVINGS = 20
    }
}

/** Aggiunge la riva a [this], da [top] a [bottom]. */
fun Path.addShoreline(shore: Float, top: Float, bottom: Float, bends: List<Bend>) {
    lineTo(shore, top)
    for (bend in bends) arcTo(Rect(Offset(bend.x, bend.y), bend.radius), bend.start, bend.sweep, forceMoveTo = false)
    lineTo(shore, bottom)
}

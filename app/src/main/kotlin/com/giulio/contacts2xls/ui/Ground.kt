package com.giulio.contacts2xls.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.min

/** Un angolo del territorio del file. [radius] è quanto è tondo, se c'è posto. */
@Immutable
data class Corner(val x: Float, val y: Float, val radius: Float = 0f)

/**
 * Il territorio del file in una schermata: quello che resta è del telefono.
 *
 * Gli angoli sono sempre [CORNERS], in senso antiorario da quello in alto a destra, e i lati sono uno orizzontale e uno
 * verticale. In certe schermate alcuni coincidono, ma ci sono lo stesso: così ogni angolo sa dove andare quando la riva
 * si sposta per diventare quella di un'altra schermata.
 */
@Immutable
class Ground(private val corners: List<Corner>) {

    init {
        require(corners.size == CORNERS) { "${corners.size} angoli" }
    }

    /** A metà strada fra questo e [other]. */
    fun towards(other: Ground, fraction: Float) = Ground(
        corners.zip(other.corners) { a, b ->
            Corner(lerp(a.x, b.x, fraction), lerp(a.y, b.y, fraction), lerp(a.radius, b.radius, fraction))
        },
    )

    fun movedBy(dy: Float) = if (dy == 0f) this else Ground(corners.map { it.copy(y = it.y + dy) })

    /** Dove arriva ai lati della schermata continua ancora, per [left] a sinistra e [right] a destra. */
    fun widenedBy(left: Float, right: Float): Ground {
        if (left == 0f && right == 0f) return this
        val end = corners.maxOf { it.x }
        return Ground(corners.map { it.copy(x = if (it.x <= 0f) it.x - left else if (it.x >= end) it.x + right else it.x) })
    }

    fun addTo(path: Path) {
        for ((i, corner) in corners.withIndex()) {
            val before = corners[(i + CORNERS - 1) % CORNERS]
            val after = corners[(i + 1) % CORNERS]
            path.addCorner(before, corner, after, isFirst = i == 0)
        }
        path.close()
    }

    companion object {
        const val CORNERS = 14
    }
}

private fun Path.addCorner(before: Corner, corner: Corner, after: Corner, isFirst: Boolean) {
    val inX = corner.x - before.x
    val inY = corner.y - before.y
    val outX = after.x - corner.x
    val outY = after.y - corner.y
    // Il raggio non può mangiarsi più di metà di un lato, che ne ha un altro dall'altra parte.
    val radius = min(corner.radius, min(abs(inX) + abs(inY), abs(outX) + abs(outY)) / 2)
    val startX = corner.x - inX.direction() * radius
    val startY = corner.y - inY.direction() * radius
    if (isFirst) moveTo(startX, startY) else lineTo(startX, startY)
    if (radius <= 0f) return
    val center = Offset(startX + outX.direction() * radius, startY + outY.direction() * radius)
    // Si parte dalla parte opposta a dove si sta per andare.
    val start = angleOf(-outX.direction(), -outY.direction())
    val turnsRight = inX.direction() * outY.direction() - inY.direction() * outX.direction() > 0
    arcTo(Rect(center, radius), start, if (turnsRight) 90f else -90f, forceMoveTo = false)
}

private fun Float.direction(): Float = if (this > 0f) 1f else if (this < 0f) -1f else 0f

/** In gradi, in senso orario da destra, come li vuole [Path.arcTo]. */
private fun angleOf(x: Float, y: Float): Float = when {
    x > 0f -> 0f
    x < 0f -> 180f
    y > 0f -> 90f
    else -> 270f
}

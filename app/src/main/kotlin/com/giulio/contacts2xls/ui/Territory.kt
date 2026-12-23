package com.giulio.contacts2xls.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.giulio.contacts2xls.Place

/**
 * Il territorio del file, uno per tutte le schermate. Ognuna dice com'è il suo, e mentre una diventa l'altra se ne
 * disegna uno a metà strada: così non si vede una schermata che ne copre un'altra, ma la riva che si sposta.
 */
@Stable
class Territory {

    private val grounds = mutableStateMapOf<Place, () -> Ground?>()

    /** Com'è nella schermata [place]. [ground] si rilegge a ogni disegno, ed è null finché la schermata non si è misurata. */
    @Composable
    fun In(place: Place, ground: () -> Ground?) {
        val shores = LocalShores.current
        val density = LocalDensity.current
        val latest by rememberUpdatedState {
            with(density) { ground()?.widenedBy(shores.left.toPx(), shores.right.toPx()) }
        }
        DisposableEffect(place) {
            val here = { latest() }
            grounds[place] = here
            onDispose { grounds.remove(place, here) }
        }
    }

    /** La media dei territori, ognuno per quanto conta adesso la sua schermata. */
    fun blended(weight: (Place) -> Float): Ground? {
        var sum: Ground? = null
        var total = 0f
        for ((place, ground) in grounds) {
            val share = weight(place)
            if (share <= 0f) continue
            val next = ground() ?: continue
            total += share
            sum = sum?.towards(next, share / total) ?: next
        }
        return sum
    }
}

/**
 * L'angolo tondo che il file ha a sinistra, in alto se [isTop] o in basso, da mettere sopra un elenco: le righe che
 * scorrono coprono il territorio, e senza spunterebbero dalla parte del telefono.
 */
@Composable
fun ShoreCorner(radius: Dp, isTop: Boolean, modifier: Modifier) {
    val phone = MaterialTheme.shoreColors.phone
    Spacer(
        modifier.size(radius).drawWithCache {
            val side = size.width
            val y = if (isTop) 0f else side
            val outside = Path().apply {
                moveTo(0f, y)
                lineTo(side, y)
                val start = if (isTop) 270f else 90f
                arcTo(Rect(Offset(side, side - y), side), start, if (isTop) -90f else 90f, forceMoveTo = false)
                close()
            }
            onDrawBehind { drawPath(outside, phone) }
        },
    )
}

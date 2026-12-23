package com.giulio.contacts2xls.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.max

/**
 * Un contenuto che passa da una sponda all'altra. L'altra lo copre un po' alla volta, di colore [color] e con la forma
 * di [cover]: fuori si vede [here], dentro [there]. Così un testo cambia colore esattamente sulla linea.
 */
@Composable
fun Crossing(
    /** 0 se è tutto di qua, 1 se è tutto di là. */
    level: State<Float>,
    color: Color,
    /** Disegna in un tracciato vuoto quello che l'altra sponda copre adesso. Falso se non copre niente. */
    cover: DrawScope.(Path) -> Boolean,
    modifier: Modifier = Modifier,
    here: @Composable () -> Unit,
    there: @Composable () -> Unit,
) {
    val isHere by remember { derivedStateOf { level.value <= 0f } }
    val isThere by remember { derivedStateOf { level.value >= 0.999f } }
    val path = remember { Path() }
    Box(modifier, Alignment.CenterStart, propagateMinConstraints = true) {
        if (!isThere) here()
        Spacer(
            Modifier
                .matchParentSize()
                .drawBehind {
                    path.rewind()
                    // Anche fermo di qua: gli angoli delle righe vicine arrivano fin qui.
                    if (cover(path)) clipRect { drawPath(path, color) }
                },
        )
        if (!isHere) {
            Box(
                Modifier
                    // Mentre passa ce ne sono due: TalkBack ne deve leggere una sola.
                    .then(if (isThere) Modifier else Modifier.clearAndSetSemantics {})
                    .drawWithContent { if (isThere) drawContent() else clipPath(path) { this@drawWithContent.drawContent() } },
                Alignment.CenterStart,
                propagateMinConstraints = true,
            ) {
                there()
            }
        }
    }
}

/** Fra una riga e la successiva, quando ne passano molte insieme. */
private const val WAVE_STEP = 22

/** Quanto aspetta la riga che sta [below] righe sotto la prima che si vede. Quelle fuori dallo schermo non si contano. */
fun waveDelay(below: Int): Int = below.coerceIn(1, 16) * WAVE_STEP

/**
 * Quanto di una cosa è passato di là, da 0 a 1. Aspettando [delay] millesimi in più riga dopo riga, un gruppo passa come
 * un'onda.
 */
@Composable
fun tide(isThere: Boolean, delay: Int = 0): State<Float> =
    animateFloatAsState(if (isThere) 1f else 0f, if (delay == 0) Rise else tween(260, delay), label = "marea")

/** Le maree di una riga e delle due vicine. */
@Immutable
class Tides(val above: State<Float>, val here: State<Float>, val below: State<Float>)

/**
 * Ogni riga disegna il suo pezzo di riva, che dipende anche dalle vicine. Il loro livello lo anima da sé: partono nello
 * stesso momento e con la stessa molla, quindi due righe disegnano sempre la stessa linea.
 */
@Composable
fun tides(isAboveThere: Boolean, isThere: Boolean, isBelowThere: Boolean, delay: Int): Tides {
    val above = tide(isAboveThere, max(delay - WAVE_STEP, 0))
    val here = tide(isThere, delay)
    val below = tide(isBelowThere, if (delay == 0) 0 else delay + WAVE_STEP)
    return remember(above, here, below) { Tides(above, here, below) }
}

private val Rise: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 400f, visibilityThreshold = 0.001f)

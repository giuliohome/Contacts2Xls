package com.giulio.contacts2xls.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Un dito che trascina qualcosa lungo l'elenco. Dice a che riga è arrivato, e vicino ai bordi fa scorrere l'elenco. */
@Stable
class ListDrag(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    /** Quanto sono alte le fasce in cui l'elenco scorre da solo. */
    private val edge: Float,
) {
    /** L'altezza del dito nell'elenco; null se non si sta trascinando. */
    var y by mutableStateOf<Float?>(null)
        private set

    private var onRow: (Int) -> Unit = {}
    private var share = 0f
    private var row: Int? = null
    private var scrolling: Job? = null

    /**
     * [onRow] riceve il posto nell'elenco della riga a cui è arrivato il dito, ogni volta che cambia. Una riga conta
     * quando il dito ne ha passato una parte pari a [share]: 0 appena la tocca, 0.5 a metà.
     */
    fun start(at: Float, share: Float = 0f, onRow: (Int) -> Unit) {
        this.onRow = onRow
        this.share = share
        row = null
        moveTo(at)
        scrolling = scope.launch { scrollAtEdges() }
    }

    fun moveTo(at: Float) {
        y = at
        report()
    }

    fun stop() {
        y = null
        scrolling?.cancel()
    }

    private fun report() {
        val now = rowAt(y ?: return)
        if (now == null || now == row) return
        row = now
        onRow(now)
    }

    private fun rowAt(y: Float): Int? {
        val rows = list.layoutInfo.visibleItemsInfo.filter { it.contentType == PERSON }
        // Sopra la prima che si vede non se ne sa niente: basta dire che è più su.
        return rows.lastOrNull { it.offset + it.size * share <= y }?.index ?: rows.firstOrNull()?.let { if (share > 0f) it.index - 1 else it.index }
    }

    private suspend fun scrollAtEdges() {
        var before = withFrameNanos { it }
        while (scope.isActive) {
            val now = withFrameNanos { it }
            val seconds = (now - before) / 1e9f
            before = now
            val y = y ?: return
            val bottom = list.layoutInfo.viewportEndOffset.toFloat()
            // Più il dito è vicino al bordo, più corre: fino a una decina di righe al secondo.
            val pull = if (y < edge) (y - edge) / edge else if (y > bottom - edge) (y - bottom + edge) / edge else 0f
            if (pull == 0f) continue
            list.scrollBy(pull.coerceIn(-1f, 1f) * FASTEST * edge * seconds)
            report()
        }
    }

    private companion object {
        const val FASTEST = 10f
    }
}

/** Distingue le persone dal resto dell'elenco. */
const val PERSON = "persona"

@Composable
fun rememberListDrag(list: LazyListState): ListDrag {
    val scope = rememberCoroutineScope()
    val edge = with(LocalDensity.current) { 64.dp.toPx() }
    return remember(list, scope, edge) { ListDrag(list, scope, edge) }
}

/** Tenendo premuto e poi trascinando: da qui in poi il dito non è più né un tocco né uno scorrimento. */
fun Modifier.dragAfterLongPress(onStart: (y: Float) -> Unit, onMove: (y: Float) -> Unit, onEnd: () -> Unit): Modifier =
    pointerInput(onStart, onMove, onEnd) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            onStart(held.position.y)
            try {
                do {
                    // Prima delle righe e dell'elenco, che così non si accorgono di niente.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    if (finger != null && finger.pressed) onMove(finger.position.y)
                    event.changes.forEach { it.consume() }
                } while (finger != null && finger.pressed)
            } finally {
                onEnd()
            }
        }
    }

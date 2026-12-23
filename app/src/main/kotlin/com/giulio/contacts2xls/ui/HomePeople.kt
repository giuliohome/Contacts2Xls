package com.giulio.contacts2xls.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.data.Person
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Qualche persona della rubrica, in fila verso il file. Chi passa la riva diventa una cella, esattamente sulla linea: è
 * tutta l'app in una riga. A riposo la linea sta sempre fra una persona e l'altra.
 */
@Composable
fun HomePeople(people: List<Person>, onPick: (Person) -> Unit, modifier: Modifier = Modifier) {
    val shores = LocalShores.current
    BoxWithConstraints(modifier.fillMaxWidth().height(Size)) {
        val shore = maxWidth - shores.strip
        // Il primo sta sotto il titolo, e uno sta in mezzo a una striscia da 64.
        val first = 48.dp
        val last = shore + 32.dp
        val pitch = (last - first) / max(((last - first) / 66.dp).roundToInt(), 1)
        val state = rememberLazyListState()
        LazyRow(
            state = state,
            contentPadding = PaddingValues(start = first - pitch / 2),
            flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        ) {
            items(people, key = { it.id }) { person ->
                Crosser(person, shore = with(LocalDensity.current) { (shores.left + shore).toPx() }, onClick = { onPick(person) }, Modifier.width(pitch))
            }
        }
    }
}

private val Size = 48.dp

/** Una persona, che da [shore] in poi è una cella. [shore] si conta dal bordo dello schermo. */
@Composable
private fun Crosser(person: Person, shore: Float, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    val initials = remember(person.name) { initials(person.name) }
    var left by remember { mutableFloatStateOf(0f) }
    Box(modifier.height(Size), Alignment.Center) {
        Box(
            Modifier
                .size(Size)
                .onPlaced { left = it.positionInRoot().x }
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = person.name },
        ) {
            PersonDisc(
                person.name,
                Size,
                Modifier.drawWithContent { clipRect(right = shore - left) { this@drawWithContent.drawContent() } },
            )
            Box(
                Modifier
                    .size(Size)
                    .drawWithContent { clipRect(left = shore - left) { this@drawWithContent.drawContent() } }
                    .background(colors.fileRaised, RoundedCornerShape(3.dp)),
                Alignment.Center,
            ) {
                val textSize = with(LocalDensity.current) { 23.dp.toSp() }
                Text(initials, color = colors.onFile, style = FileType.landing.copy(fontSize = textSize), maxLines = 1)
            }
        }
    }
}

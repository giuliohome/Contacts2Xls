package com.giulio.contacts2xls.ui

import android.icu.text.AlphabeticIndex
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Person
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Le lettere con cui comincia qualcuno, nell'ordine della lingua del telefono. */
@Composable
fun rememberSections(people: List<Person>): State<List<Section>> {
    val locale = LocalConfiguration.current.locales[0]
    return produceState(emptyList(), people, locale) {
        value = withContext(Dispatchers.Default) {
            val index = AlphabeticIndex<Unit>(locale).buildImmutableIndex()
            people.sections { name ->
                val bucket = index.getBucket(index.getBucketIndex(name))
                if (bucket.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) bucket.label else "#"
            }
        }
    }
}

/**
 * L'indice sotto l'elenco. La lente sta sulle lettere che si vedono, e scorre con loro; trascinandoci il dito si va
 * dritti a una lettera. Un segno verde dice in quali lettere c'è qualcuno di scelto.
 */
@Composable
fun LetterIndex(
    sections: List<Section>,
    list: LazyListState,
    /** Quante cose ci sono nell'elenco prima delle persone. */
    before: Int,
    hasChosen: (Section) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.shoreColors
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val letters = remember(sections, density) {
        // Non crescono con il testo: devono starci tutte.
        val style = PhoneType.label.copy(fontSize = with(density) { 19.dp.toSp() })
        sections.map { measurer.measure(it.label, style) }
    }
    val path = remember { Path() }
    // Dov'è il dito, e su quale lettera.
    var finger by remember { mutableStateOf<Offset?>(null) }
    var picked by remember { mutableIntStateOf(0) }
    val current by remember(sections) { derivedStateOf { sections.at(list.firstVisibleItemIndex - before) } }

    fun goTo(section: Int) {
        picked = section
        scope.launch { list.scrollToItem(sections[section].start + before) }
    }

    val description = stringResource(R.string.letters)
    Box(
        modifier
            .height(48.dp)
            .systemGestureExclusion()
            .semantics {
                contentDescription = description
                stateDescription = sections[current].label
                progressBarRangeInfo = ProgressBarRangeInfo(current.toFloat(), 0f..sections.lastIndex.toFloat(), (sections.size - 2).coerceAtLeast(0))
                setProgress { goTo(it.roundToInt().coerceIn(sections.indices)); true }
            }
            .pointerInput(sections) {
                val side = SIDE.toPx()
                fun letterAt(x: Float) = ((x - side) / (size.width - 2 * side) * sections.size).toInt().coerceIn(sections.indices)
                fun touch(at: Offset) {
                    val letter = letterAt(at.x)
                    if (finger == null || letter != picked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        goTo(letter)
                    }
                    finger = at
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    touch(down.position)
                    do {
                        val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (move != null && move.pressed) touch(move.position)
                        move?.consume()
                    } while (move != null && move.pressed)
                    finger = null
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val side = SIDE.toPx()
            val rows = list.rowsInView(before)
            val lens = Lens(letter = 22.dp.toPx(), inside = 6.dp.toPx(), outside = 4.dp.toPx())
            val index = sections.indexed(rows.start, rows.endInclusive, size.width - 2 * side, lens)
            // Se sono troppo fitte se ne scrive una sì e una no.
            val every = if ((size.width - 2 * side) / sections.size < 13.dp.toPx()) 2 else 1

            fun drawLetters(color: Color, mark: Color) = index.letters.forEachIndexed { i, letter ->
                if (letter.inLens == 0f && i % every != 0) return@forEachIndexed
                val at = Offset(side + letter.center, size.height / 2 - 1.dp.toPx())
                drawLetter(letters[i], at, scale = lerp(14f / 19f, 1f, letter.inLens), color)
                if (hasChosen(sections[i])) {
                    val dot = 4.dp.toPx()
                    drawRect(mark, Offset(at.x - dot / 2, at.y + lerp(9.dp.toPx(), 12.dp.toPx(), letter.inLens)), Size(dot, dot))
                }
            }

            drawLetters(colors.onPhone, mark = colors.file)
            path.rewind()
            val tall = 38.dp.toPx()
            val top = (size.height - tall) / 2
            path.addRoundRect(RoundRect(side + index.lensStart, top, side + index.lensEnd, top + tall, CornerRadius(tall / 2)))
            drawPath(path, colors.phoneStrong)
            clipPath(path) { drawLetters(colors.onPhoneStrong, mark = colors.onPhoneStrong) }
        }
        finger?.let { at ->
            // Sotto il dito la lettera non si vede: la si ripete più su, grande.
            Disc(
                96.dp,
                colors.phoneStrong,
                Modifier.offset { IntOffset((at.x - 48.dp.toPx()).roundToInt().coerceAtLeast(0), -112.dp.roundToPx()) },
            ) {
                Text(sections[picked].label, color = colors.onPhoneStrong, style = PhoneType.place)
            }
        }
    }
}

private val SIDE = 8.dp

private fun DrawScope.drawLetter(letter: TextLayoutResult, at: Offset, scale: Float, color: Color) = withTransform({
    translate(at.x - letter.size.width / 2f, at.y - letter.size.height / 2f)
    scale(scale, scale, Offset(letter.size.width / 2f, letter.size.height / 2f))
}) { drawText(letter, color) }

/** Le righe che si vedono, contate con la virgola: 2,5 vuol dire che della terza si vede metà. */
private fun LazyListState.rowsInView(before: Int): ClosedFloatingPointRange<Float> {
    val seen = layoutInfo.visibleItemsInfo
    val first = seen.firstOrNull() ?: return 0f..0f
    val last = seen.last()
    val top = first.index - first.offset.toFloat() / first.size
    val bottom = last.index + (layoutInfo.viewportEndOffset - last.offset).toFloat().coerceAtMost(last.size.toFloat()) / last.size
    return (top - before).coerceAtLeast(0f)..(bottom - before).coerceAtLeast(0f)
}

/** La lettera a cui appartiene una riga. */
private fun List<Section>.at(row: Int): Int = indexOfLast { it.start <= row }.coerceAtLeast(0)

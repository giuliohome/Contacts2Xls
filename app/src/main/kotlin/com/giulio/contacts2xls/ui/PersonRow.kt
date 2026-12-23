package com.giulio.contacts2xls.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Person
import kotlin.math.max
import kotlin.math.min

/**
 * Una persona dell'elenco. Quando è scelta l'acqua del file arriva dalla striscia e si chiude intorno al suo disco, e
 * nella striscia compare il posto che avrà nel file. Se la striscia è larga c'è tutta la riga, come sarà nel file.
 */
@Composable
fun PersonRow(
    person: Person,
    /** Il posto nel file, contando da 1; null se non è scelta. */
    place: Int?,
    isAboveChosen: Boolean,
    isBelowChosen: Boolean,
    /** Di quanto aspetta rispetto alla prima riga, quando se ne scelgono molte insieme. */
    delay: Int,
    onToggle: () -> Unit,
    onReachNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.shoreColors
    val shores = LocalShores.current
    val strip = shores.strip
    val tides = tides(isAboveChosen, place != null, isBelowChosen, delay)
    val level = tides.here
    val isLanding by remember { derivedStateOf { level.value > 0f } }

    val placeInFile = if (place == null) null else stringResource(R.string.picked_place, place)
    val pickNext = stringResource(R.string.pick_next)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            // Il pezzo di riva deve essere alto quanto la riga, anche se nella striscia il nome va a capo.
            .then(if (shores.isWide) Modifier.height(IntrinsicSize.Min) else Modifier)
            .toggleable(place != null, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
            .semantics {
                if (placeInFile != null) stateDescription = placeInFile
                if (onReachNext != null) customActions = listOf(CustomAccessibilityAction(pickNext) { onReachNext(); true })
            }
            .drawBehind { landing(strip.toPx(), if (shores.isWide) 1 else person.phones.size, level.value, colors.fileRaised, colors.fileLine) },
        Alignment.CenterEnd,
        propagateMinConstraints = true,
    ) {
        Crossing(
            level,
            colors.file,
            cover = { path -> path.addBay(this, size.width - strip.toPx(), tides.above.value, level.value, tides.below.value) },
            here = { PersonText(person, isInFile = false, Modifier.padding(end = strip)) },
            there = { PersonText(person, isInFile = true, Modifier.padding(end = strip)) },
        )
        if (isLanding) Landed(person, rememberLast(place), level, Modifier.wrapContentSize(Alignment.CenterEnd).width(strip))
    }
}

/** Il disco, il nome e i numeri, con i colori della sponda in cui si trovano. */
@Composable
fun PersonText(
    person: Person,
    isInFile: Boolean,
    modifier: Modifier,
    /** I numeri da scrivere in grassetto. */
    new: Set<String> = emptySet(),
) {
    val colors = MaterialTheme.shoreColors
    val text = if (isInFile) colors.onFile else colors.onPhone
    val soft = if (isInFile) colors.onFileSoft else colors.onPhoneSoft
    Row(
        modifier.fillMaxWidth().padding(start = 24.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isInFile) {
            Disc(44.dp, colors.chosen) { Icon(painterResource(R.drawable.ic_tick_phone), null, Modifier.size(27.dp), colors.onFileStrong) }
        } else {
            PersonDisc(person.name, 44.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(person.name.ifBlank { stringResource(R.string.unnamed) }, color = text, style = PhoneType.name)
            Text(remember(person, soft, new) { person.numbers(soft, new) }, color = text, style = PhoneType.number)
        }
    }
}

/** Quanto è larga la colonna dei posti: tutta la striscia, se è stretta. */
val PlaceWidth = 64.dp

/** Chi è arrivato nel file: a che posto e, se nella striscia ci sta, con quello che ci sarà scritto. TalkBack lo sa già dalla riga. */
@Composable
private fun Landed(person: Person, place: Int?, level: State<Float>, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    Row(
        modifier.clearAndSetSemantics {}.graphicsLayer {
            alpha = level.value.coerceIn(0f, 1f)
            // Arriva dal telefono, quindi da sinistra.
            translationX = (level.value - 1) * PlaceWidth.toPx() / 2
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${place ?: ""}",
            Modifier.width(PlaceWidth),
            colors.onFile,
            style = FileType.landing,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        if (LocalShores.current.isWide) Column(Modifier.weight(1f).padding(top = 5.dp, end = 12.dp, bottom = 5.dp)) {
            Text(person.name.ifBlank { stringResource(R.string.unnamed) }, color = colors.onFile, style = FileType.name)
            Text(remember(person, colors) { person.numbers(colors.onFileSoft) }, color = colors.onFile, style = PhoneType.number)
        }
    }
}

/** Un numero per riga, ognuno con il suo tipo: se non ci stanno, va a capo il tipo. */
fun Person.numbers(soft: Color, new: Set<String> = emptySet()) = buildAnnotatedString {
    phones.forEachIndexed { i, phone ->
        if (i > 0) append('\n')
        withStyle(SpanStyle(fontWeight = if (phone.number in new) FontWeight.Bold else null)) { append(phone.number.unbroken()) }
        if (phone.label.isNotEmpty()) withStyle(SpanStyle(color = soft)) { append("  ${phone.label.unbroken()}") }
    }
}

// ── La marea ────────────────────────────────────────────────────────────

/** Il pezzo di riva di questa riga. Falso se è dritta, e non c'è niente da disegnare. */
private fun Path.addBay(row: DrawScope, shore: Float, above: Float, level: Float, below: Float): Boolean = with(row) {
    if (max(level, max(above, below)) <= 0f) return false
    val end = 16.dp.toPx()
    val round = min(30.dp.toPx(), size.height / 2)
    // Delle vicine conta solo il bordo: basta che ci stiano gli angoli.
    val near = 2 * round
    fun bay(top: Float, height: Float, level: Float) = Bay(top, top + height, end = lerp(shore, end, level))
    val bays = listOf(bay(-near, near, above), bay(0f, size.height, level), bay(size.height, near, below))
    // Un po' sotto la striscia, che è dello stesso colore: così in mezzo non resta una riga.
    moveTo(shore + 1f, -near)
    addShoreline(shore, top = -near, bottom = size.height + near, shoreline(shore, bays, round, turn = 14.dp.toPx()))
    lineTo(shore + 1f, size.height + near)
    close()
    return true
}

/** La cella nella striscia: una riga per ogni numero che la persona porta nel file. */
private fun DrawScope.landing(strip: Float, numbers: Int, level: Float, raised: Color, line: Color) {
    val shore = size.width - strip
    if (level > 0f) drawRect(raised, Offset(shore, 0f), Size(strip, size.height), alpha = level.coerceIn(0f, 1f))
    val stroke = 1.dp.toPx()
    drawLine(line, Offset(shore, stroke / 2), Offset(size.width, stroke / 2), stroke)
    if (level > 0f) for (i in 1 until numbers) {
        val y = size.height * i / numbers
        drawLine(line, Offset(size.width - strip / 4, y), Offset(size.width, y), stroke, alpha = level.coerceIn(0f, 1f))
    }
}

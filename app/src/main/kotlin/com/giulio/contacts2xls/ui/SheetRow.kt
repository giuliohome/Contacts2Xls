package com.giulio.contacts2xls.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Entry
import com.giulio.contacts2xls.data.Standing
import com.giulio.contacts2xls.data.isImportable
import kotlin.math.min

/**
 * Una riga del foglio. Se si importa la copre la terra del telefono, che arriva da sinistra: tutta se è una persona
 * nuova, solo il numero se la persona c'è già. Il resto è del file e resta com'è.
 */
@Composable
fun SheetRow(
    row: ComparedRow,
    /** Se la terra della riga di sopra, e di quella di sotto, tocca questa. */
    isLandAbove: Boolean,
    isLandBelow: Boolean,
    /** Di quanto aspetta rispetto alla prima riga, quando se ne scelgono molte insieme. */
    delay: Int,
    isEnabled: Boolean,
    onEdit: () -> Unit,
    onChoose: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.shoreColors
    val shores = LocalShores.current
    val side = shores.strip
    val tides = tides(isLandAbove, row.chosen, isLandBelow, delay)
    val isKnown = row.standing is Standing.NewNumber
    Box(
        modifier
            .fillMaxWidth()
            .clickable(isEnabled, stringResource(R.string.row_edit), Role.Button, onClick = onEdit)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(colors.fileLine, Offset(side.toPx(), y), Offset(size.width, y), 1.dp.toPx())
            },
    ) {
        Column(Modifier.padding(start = side)) {
            if (isKnown) {
                Land(tides.above, Dry, tides.here) { NameText(row, it, Modifier.padding(start = 14.dp, top = 14.dp, end = 10.dp, bottom = 3.dp)) }
            }
            Box(Modifier.drawBehind { seam(colors.phoneDisc, min(tides.here.value, if (isKnown) 0f else tides.below.value)) }) {
                Land(if (isKnown) Dry else tides.above, tides.here, if (isKnown) Dry else tides.below, Modifier.heightIn(min = if (isKnown) 0.dp else 64.dp)) { isAshore ->
                    Column(
                        Modifier.fillMaxWidth().padding(end = if (row.standing.isImportable) CheckWidth else 10.dp),
                        Arrangement.Center,
                    ) {
                        if (!isKnown) NameText(row, isAshore, Modifier.padding(start = 14.dp, top = 9.dp, end = 10.dp))
                        Column(Modifier.padding(start = 14.dp, top = if (isKnown) 6.dp else 0.dp, bottom = 9.dp)) {
                            if (row.entry.number.isNotBlank()) NumberText(row, isAshore)
                            Reason(row, isAshore)
                        }
                    }
                }
                if (row.standing.isImportable) {
                    val label = stringResource(R.string.row_import, row.entry.name)
                    Box(Modifier.matchParentSize(), Alignment.CenterEnd) {
                        Check(ToggleableState(row.chosen), colors.box, colors.onBox, label, isEnabled, Modifier.fillMaxHeight()) { onChoose(!row.chosen) }
                    }
                }
            }
        }
        Row(Modifier.matchParentSize().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(PlaceWidth), Alignment.Center) { Arrival(row, tides.here) }
            if (shores.isWide) InPhone(row, Modifier.width(side - PlaceWidth - 12.dp))
        }
    }
}

/** Il titolo di un gruppo, con quante righe ha e che fine faranno. La casella le sceglie o le lascia tutte insieme. */
@Composable
fun GroupTitle(
    title: SheetItem.Title,
    isLandAbove: Boolean,
    isLandBelow: Boolean,
    isEnabled: Boolean,
    onChoose: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.shoreColors
    val tides = tides(isLandAbove, isThere = false, isLandBelow, delay = 0)
    val (label, note) = title.outcome.words(title.count)
    Box(modifier.fillMaxWidth().padding(start = LocalShores.current.strip)) {
        Land(tides.above, Dry, tides.below, Modifier.heightIn(min = Touch)) {
            Text(
                buildAnnotatedString {
                    append("${title.count} $label")
                    withStyle(SpanStyle(colors.onFileSoft, FileType.note.fontSize, FontWeight.Normal)) { append(" $note") }
                },
                Modifier
                    .padding(start = 14.dp, top = 10.dp, end = if (title.importable.size > 1) CheckWidth else 12.dp, bottom = 6.dp)
                    .semantics { heading() },
                colors.onFile,
                style = FileType.name,
            )
        }
        // Per una riga sola basta la sua casella.
        if (title.importable.size > 1) {
            val chosen = title.importable.count { it.chosen }
            val state = when (chosen) {
                0 -> ToggleableState.Off
                title.importable.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            }
            Box(Modifier.matchParentSize(), Alignment.CenterEnd) {
                Check(state, colors.chosen, colors.onChosen, stringResource(R.string.group_choose), isEnabled) { onChoose(state != ToggleableState.On) }
            }
        }
    }
}

// ── La terra ────────────────────────────────────────────────────────────

/** Un pezzo di riga che la terra può coprire. Si raccorda con quella che tocca il bordo di sopra e quello di sotto. */
@Composable
private fun Land(
    above: State<Float>,
    level: State<Float>,
    below: State<Float>,
    modifier: Modifier = Modifier,
    content: @Composable (isAshore: Boolean) -> Unit,
) = Crossing(
    level,
    MaterialTheme.shoreColors.phone,
    cover = { path -> path.addLand(this, above.value, level.value, below.value) },
    modifier.fillMaxWidth(),
    here = { content(false) },
    there = { content(true) },
)

private fun Path.addLand(row: DrawScope, above: Float, level: Float, below: Float): Boolean = with(row) {
    val end = size.width - LandMargin.toPx()
    addPatchIfAny(
        shore = 0f,
        end = lerp(0f, end, level),
        top = 0f,
        bottom = size.height,
        above = lerp(0f, end, above),
        below = lerp(0f, end, below),
        round = 8.dp.toPx(),
        turn = 14.dp.toPx(),
    )
    true
}

/** Fra due righe di terra attaccate, una linea dice dove finisce una e comincia l'altra. */
private fun DrawScope.seam(color: Color, level: Float) {
    if (level > 0f) drawLine(color, Offset(14.dp.toPx(), size.height), Offset(size.width - LandMargin.toPx() - 12.dp.toPx(), size.height), 1.5.dp.toPx(), alpha = level.coerceAtMost(1f))
}

/** Niente terra. */
private object Dry : State<Float> {
    override val value = 0f
}

/** Quanto file si vede ancora a destra della terra. */
private val LandMargin = 8.dp

// ── Le parole ───────────────────────────────────────────────────────────

@Composable
private fun NameText(row: ComparedRow, isAshore: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    val color = if (isAshore) colors.phoneStrong else if (row.standing == Standing.Present) colors.onFileSoft else colors.onFile
    Text(row.entry.name.ifBlank { stringResource(R.string.unnamed) }, modifier, color, style = FileType.name)
}

@Composable
private fun NumberText(row: ComparedRow, isAshore: Boolean) {
    val colors = MaterialTheme.shoreColors
    val soft = if (isAshore) colors.onPhoneSoft else colors.onFileSoft
    val color = if (isAshore) colors.phoneStrong else if (row.standing == Standing.Present) soft else colors.onFile
    Text(remember(row.entry, soft) { row.entry.numberWithType(soft) }, color = color, style = PhoneType.number.copy(fontWeight = if (isAshore) FontWeight.Bold else null))
}

private fun Entry.numberWithType(soft: Color) = buildAnnotatedString {
    append(number.unbroken())
    if (label.isNotEmpty()) withStyle(SpanStyle(soft, fontWeight = FontWeight.Normal)) { append("  ${label.unbroken()}") }
}

/** Perché una riga sta dove sta, quando non è ovvio. */
@Composable
private fun Reason(row: ComparedRow, isAshore: Boolean) {
    val colors = MaterialTheme.shoreColors
    when (val standing = row.standing) {
        Standing.New -> if (!isAshore) Text(stringResource(R.string.row_skipped), color = colors.onFileSoft, style = FileType.note)
        is Standing.NewNumber -> {
            val known = standing.person.phones.firstOrNull()?.number?.unbroken()
            val reason = when {
                !isAshore -> stringResource(R.string.row_number_skipped)
                // Se la striscia è larga i numeri che ha già sono scritti lì.
                known == null || LocalShores.current.isWide -> null
                else -> stringResource(R.string.row_besides, known)
            }
            if (reason != null) Text(reason, color = if (isAshore) colors.onPhoneSoft else colors.onFileSoft, style = PhoneType.note)
        }
        is Standing.OtherName -> Warning(stringResource(R.string.row_other_name, standing.person.name))
        Standing.Repeated -> Warning(stringResource(R.string.row_repeated))
        Standing.Incomplete -> Warning(stringResource(if (row.entry.number.isBlank()) R.string.row_no_number else R.string.row_no_name))
        Standing.Present, Standing.Unknown -> Unit
    }
}

@Composable
private fun Warning(text: String) {
    val colors = MaterialTheme.shoreColors
    Text(
        text,
        Modifier.padding(top = 2.dp).background(colors.warning, RoundedCornerShape(4.dp)).padding(horizontal = 7.dp),
        colors.onWarning,
        style = PhoneType.label,
    )
}

/** Quello che il telefono ha già, o avrà. Nella striscia larga si confronta con la riga che ha accanto. */
@Composable
private fun InPhone(row: ComparedRow, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    val standing = row.standing
    val person = when (standing) {
        is Standing.NewNumber -> standing.person
        is Standing.OtherName -> standing.person.takeIf { !row.chosen }
        else -> null
    }
    // TalkBack legge la riga del foglio, che dice già tutto.
    Column(modifier.clearAndSetSemantics {}) {
        when {
            person != null -> {
                Text(person.name, color = colors.onPhone, style = PhoneType.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(remember(person, colors) { person.numbers(colors.onPhoneSoft) }, color = colors.onPhone, style = PhoneType.number, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            standing == Standing.Present -> {
                Text(row.entry.name, color = colors.onPhone, style = PhoneType.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.entry.number.unbroken(), color = colors.onPhone, style = PhoneType.number, maxLines = 1)
            }
            row.chosen -> Text(stringResource(R.string.row_new_contact), color = colors.onPhoneSoft, style = PhoneType.number)
        }
    }
}

// ── La casella e il disco ───────────────────────────────────────────────

/** Una casella da spuntare, larga da toccare. */
@Composable
private fun Check(state: ToggleableState, fill: Color, mark: Color, label: String, isEnabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val outline = MaterialTheme.shoreColors.onFileSoft
    Box(
        modifier
            .width(CheckWidth)
            .heightIn(min = Touch)
            .triStateToggleable(state, isEnabled, Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        val shape = RoundedCornerShape(4.dp)
        Box(
            if (state == ToggleableState.Off) Modifier.size(28.dp).border(2.dp, outline, shape) else Modifier.size(28.dp).background(fill, shape),
            Alignment.Center,
        ) {
            when (state) {
                ToggleableState.On -> Icon(painterResource(R.drawable.ic_tick_file), null, Modifier.size(23.dp), mark)
                ToggleableState.Indeterminate -> Box(Modifier.size(14.dp, 4.dp).background(mark))
                ToggleableState.Off -> Unit
            }
        }
    }
}

private val CheckWidth = 56.dp

/** Chi è, nella striscia del telefono. Chi c'è già ha il suo disco; chi entra ha un posto vuoto, che scegliendolo si riempie. */
@Composable
private fun Arrival(row: ComparedRow, level: State<Float>) {
    when (val standing = row.standing) {
        Standing.New -> NewPlace(level)
        is Standing.NewNumber -> PersonDisc(standing.person.name, 40.dp)
        is Standing.OtherName -> if (row.chosen) NewPlace(level) else PersonDisc(standing.person.name, 40.dp)
        Standing.Present -> PersonDisc(row.entry.name, 40.dp)
        Standing.Repeated, Standing.Incomplete, Standing.Unknown -> Unit
    }
}

@Composable
private fun NewPlace(level: State<Float>) {
    val colors = MaterialTheme.shoreColors
    Box(Modifier.size(40.dp), Alignment.Center) {
        Spacer(Modifier.matchParentSize().graphicsLayer { alpha = (1 - level.value).coerceIn(0f, 1f) }.border(2.dp, colors.phoneOutline, CircleShape))
        Box(
            Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = level.value
                    scaleY = level.value
                }
                .background(colors.phoneRaised, CircleShape),
            Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_plus_phone), null, Modifier.size(20.dp), colors.onPhone)
        }
    }
}

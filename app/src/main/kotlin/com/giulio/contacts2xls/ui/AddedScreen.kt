package com.giulio.contacts2xls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Added
import com.giulio.contacts2xls.data.Person
import kotlinx.coroutines.delay

/** Com'è andata un'importazione: chi è entrato nel telefono, uno per uno. Finché si è qui si può ancora annullare. */
@Composable
fun AddedScreen(
    added: Added,
    newcomers: List<Person>,
    isUndoing: Boolean,
    territory: Territory,
    onUndo: () -> Unit,
    onDone: () -> Unit,
) {
    val shores = LocalShores.current
    val colors = MaterialTheme.shoreColors
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var stripTop by remember { mutableIntStateOf(0) }
    territory.In(Place.ADDED) {
        if (size == IntSize.Zero) null else with(density) { phoneGround(size, shores.strip.toPx(), stripTop.toFloat(), size.height.toFloat(), StripRound.toPx()) }
    }
    // Entrano una volta sola, non a ogni ritorno.
    var haveEntered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(newcomers.isNotEmpty()) {
        if (newcomers.isEmpty()) return@LaunchedEffect
        delay(ENTER + STAGGER * STAGGERED + 100L)
        haveEntered = true
    }

    Column(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        Column(Modifier.onSizeChanged { stripTop = it.height }.statusBarsPadding().padding(start = 24.dp, top = 10.dp, end = 16.dp, bottom = 14.dp)) {
            Text(
                if (added.entries.isEmpty()) stringResource(R.string.added_nothing) else stringResource(R.string.added_title, added.summary()),
                Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                colors.phoneStrong,
                style = PhoneType.title,
            )
            if (added.refused.isNotEmpty()) {
                Text(
                    pluralStringResource(R.plurals.added_refused, added.refused.size, added.refused.size),
                    Modifier.padding(top = 8.dp).background(colors.warning, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                    colors.onWarning,
                    style = PhoneType.label,
                )
            }
        }
        val numbers = remember(added) { added.entries.mapTo(mutableSetOf()) { it.number } }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(newcomers, key = { _, person -> person.id }) { i, person ->
                Newcomer(person, numbers, wait = if (haveEntered) null else i.coerceAtMost(STAGGERED) * STAGGER)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, top = 8.dp, end = shores.strip + 16.dp, bottom = 10.dp), Arrangement.spacedBy(4.dp)) {
            if (added.entries.isNotEmpty()) {
                TextTap(
                    stringResource(if (isUndoing) R.string.undoing else R.string.added_undo),
                    PhoneType.label,
                    { if (!isUndoing) onUndo() },
                    color = colors.onPhone,
                )
            }
            ToPhoneButton(stringResource(R.string.done), note = null, onDone, enabled = !isUndoing, icon = R.drawable.ic_tick_phone)
        }
    }
}

/** Chi è entrato: arriva dalla striscia del file, dove resta la cella da cui è stato copiato. */
@Composable
private fun Newcomer(person: Person, new: Set<String>, wait: Int?) {
    val colors = MaterialTheme.shoreColors
    val strip = LocalShores.current.strip
    val entered = remember { Animatable(if (wait == null) 1f else 0f) }
    LaunchedEffect(Unit) { if (wait != null) entered.animateTo(1f, tween(ENTER, wait + BEFORE, FoldEasing)) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(colors.fileLine, Offset(size.width - strip.toPx(), y), Offset(size.width, y), 1.dp.toPx())
            }
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonText(
            person,
            isInFile = false,
            Modifier.weight(1f).graphicsLayer {
                translationX = (1 - entered.value) * size.width
                alpha = entered.value
            },
            new = new,
        )
        Row(Modifier.width(strip).graphicsLayer { alpha = entered.value }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(PlaceWidth), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_tick_file), null, Modifier.size(24.dp), colors.onFileSoft)
            }
            // La riga del foglio, com'era.
            if (LocalShores.current.isWide) Column(Modifier.weight(1f).padding(top = 5.dp, end = 12.dp, bottom = 5.dp).clearAndSetSemantics {}) {
                Text(person.name, color = colors.onFile, style = FileType.name)
                val copied = remember(person, new) { person.copy(phones = person.phones.filter { it.number in new }) }
                Text(remember(copied, colors) { copied.numbers(colors.onFileSoft) }, color = colors.onFile, style = PhoneType.number)
            }
        }
    }
}

/** Quanti entrano uno dopo l'altro: gli altri sono più giù, e si trovano già dentro. */
private const val STAGGERED = 12
private const val STAGGER = 45
private const val ENTER = 380

/** Prima si sposta la riva. */
private const val BEFORE = 200

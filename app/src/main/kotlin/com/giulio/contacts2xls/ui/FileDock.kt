package com.giulio.contacts2xls.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.Account
import com.giulio.contacts2xls.data.Addition
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Destinations
import com.giulio.contacts2xls.data.Standing
import com.giulio.contacts2xls.data.toAdditions

// In basso c'è sempre dove si va. Da un file di solito nel telefono; se è appena stato salvato, dovunque serva.

@Composable
private fun Dock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    content = content,
)

// ── Verso il telefono ───────────────────────────────────────────────────

/** Il pulsante che porta nel telefono le righe scelte. Dice prima che cosa cambia, e mentre importa a che punto è. */
@Composable
fun ImportDock(
    rows: List<ComparedRow>,
    /** Vero finché non si sa ancora chi c'è già. */
    isLoading: Boolean,
    /** Quanti sono stati importati finora e in tutto; null se non si sta importando. */
    progress: Pair<Int, Int>?,
    destination: @Composable () -> Unit,
    onImport: () -> Unit,
    onStop: () -> Unit,
) = Dock {
    val additions = remember(rows) { rows.toAdditions() }
    val shores = LocalShores.current
    // Se no sta già più in alto.
    if (!shores.isTight && !shores.isWide) destination()
    when {
        progress != null -> ImportProgress(progress.first, progress.second, onStop)
        additions.isNotEmpty() -> ToPhoneButton(
            pluralStringResource(R.plurals.import_some, additions.size, additions.size),
            stringResource(R.string.import_note_rest, additions.summary()),
            onImport,
        )
        else -> {
            val nothing = when {
                isLoading -> R.string.loading
                rows.isNotEmpty() && rows.all { it.standing == Standing.Present } -> R.string.import_none
                else -> R.string.import_none_selected
            }
            ToPhoneButton(stringResource(nothing), note = null, onImport, enabled = false)
        }
    }
}

/** Dove finiscono i contatti nuovi, e quanto cresce la rubrica. */
@Composable
fun PhoneDestination(
    rows: List<ComparedRow>,
    /** Quanti contatti ci sono adesso; null finché non si sa. */
    people: Int?,
    destinations: Destinations?,
    destination: Account?,
    color: Color,
    soft: Color,
    onChange: (Account) -> Unit,
) {
    // La rubrica conta solo chi ha un numero: chi c'era senza, e adesso ne riceve uno, è uno in più.
    val newPeople = remember(rows) { rows.toAdditions().count { it is Addition.NewPerson || it is Addition.NewNumbers && it.person.phones.isEmpty() } }
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch).padding(start = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_phone), null, Modifier.size(26.dp), color)
        Column(Modifier.weight(1f)) {
            Text(if (destinations == null || destination == null) "" else destinations.nameOf(destination), color = color, style = PhoneType.label)
            Text(
                when {
                    people == null -> ""
                    newPeople == 0 -> stringResource(R.string.book_stays, people)
                    else -> stringResource(R.string.book_grows, people, people + newPeople)
                },
                color = soft,
                style = PhoneType.note,
            )
        }
        if (destinations != null && destinations.all.size > 1) Box {
            val question = stringResource(R.string.account_title)
            TextTap(stringResource(R.string.change), PhoneType.label, { menu = true }, Modifier.semantics { contentDescription = question }, color)
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                for (account in destinations.all) DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(destinations.serviceOf(account), style = PhoneType.name)
                            Text(if (account.isNone) stringResource(R.string.account_phone_note) else account.name, style = PhoneType.note)
                        }
                    },
                    onClick = { menu = false; onChange(account) },
                    trailingIcon = if (account == destination) ({ MenuIcon(R.drawable.ic_tick_phone) }) else null,
                )
            }
        }
    }
}

/** La pillola si riempie da destra, da dove arrivano i contatti. */
@Composable
private fun ImportProgress(done: Int, total: Int, onStop: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    val level = animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, MaterialTheme.motionScheme.slowEffectsSpec(), label = "importazione")
    val text = stringResource(R.string.importing, done, total)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val label = @Composable { color: Color -> Box(Modifier.padding(horizontal = 26.dp), Alignment.CenterStart) { Text(text, color = color, style = PhoneType.name) } }
        Crossing(
            level,
            colors.phoneStrong,
            cover = { path -> path.addRect(Rect(size.width * (1 - level.value), 0f, size.width, size.height)); true },
            Modifier
                .weight(1f)
                .heightIn(min = 72.dp)
                .clip(PhoneShape)
                .background(colors.phoneRaised)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(done.toFloat(), 0f..total.toFloat().coerceAtLeast(1f)) },
            here = { label(colors.onPhone) },
            there = { label(colors.onPhoneStrong) },
        )
        TextTap(stringResource(R.string.importing_stop), PhoneType.name, onStop, color = colors.phoneStrong)
    }
}

/** Senza vedere la rubrica non si può dire che cosa cambia: prima si chiede il permesso. */
@Composable
fun PermissionDock(permission: ContactsPermission) = Dock {
    val colors = MaterialTheme.shoreColors
    val isForGood = permission.isDeniedForGood
    Column(Modifier.padding(start = 8.dp, top = 4.dp)) {
        Text(stringResource(R.string.permission_title), color = colors.phoneStrong, style = PhoneType.name)
        Text(stringResource(if (isForGood) R.string.permission_settings_text else R.string.permission_file_text), color = colors.onPhoneSoft, style = PhoneType.note)
    }
    ToPhoneButton(
        stringResource(if (isForGood) R.string.permission_settings else R.string.permission_allow),
        note = null,
        onClick = if (isForGood) permission::openSettings else permission::askToRead,
        icon = null,
    )
}

// ── Il file appena salvato ──────────────────────────────────────────────

/** Il telefono non è cambiato: in basso c'è ancora il file, con quello che di solito si fa dopo. */
@Composable
fun SavedDock(people: Int, onShare: () -> Unit, onOpen: () -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    Dock(Modifier.padding(start = LocalShores.current.strip)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).background(colors.chosen, FileShape), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_tick_file), null, Modifier.size(26.dp), colors.onChosen)
            }
            Text(pluralStringResource(R.plurals.saved_title, people, people), color = colors.onFile, style = FileType.action)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FileAction(stringResource(R.string.share), R.drawable.ic_share, onShare, isMain = true)
            FileAction(stringResource(R.string.open_with), R.drawable.ic_open, onOpen)
            FileAction(stringResource(R.string.done), icon = null, onDone)
        }
    }
}

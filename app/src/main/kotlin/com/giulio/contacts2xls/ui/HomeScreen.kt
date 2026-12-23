package com.giulio.contacts2xls.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.Work
import com.giulio.contacts2xls.data.Person
import com.giulio.contacts2xls.data.RecentFile

/**
 * La schermata iniziale. In alto il telefono, in basso il file, e in mezzo i due bracci con cui uno prende qualcosa
 * dall'altro.
 */
@Composable
fun HomeScreen(
    people: List<Person>?,
    files: List<RecentFile>,
    /** Il file che si sta aprendo. */
    opening: Work.Opening?,
    territory: Territory,
    onExport: () -> Unit,
    onPick: (Person) -> Unit,
    onImport: () -> Unit,
    onOpen: (RecentFile) -> Unit,
    onShare: (RecentFile) -> Unit,
    onForget: (RecentFile) -> Unit,
    onAbout: () -> Unit,
) {
    val shores = LocalShores.current
    val colors = MaterialTheme.shoreColors
    val scroll = rememberScrollState()
    val parts = remember { HomeParts() }
    val export = remember { MutableInteractionSource() }
    val import = remember { MutableInteractionSource() }
    val exportReach by reachOf(export)
    val importReach by reachOf(import)

    val density = LocalDensity.current
    territory.In(Place.HOME) {
        parts.ground(density, shores.strip, exportReach = 20.dp - PressReach * exportReach, importReach = 20.dp - PressReach * importReach)
            ?.movedBy(-scroll.value.toFloat())
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                // Senza l'elastico di Android: allungherebbe i testi, ma non il territorio che hanno sotto.
                .verticalScroll(scroll, overscrollEffect = null)
                .onSizeChanged { parts.size = it.toSize() },
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(
                Modifier.fillMaxWidth().heightIn(min = Touch).padding(start = 24.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneLine(stringResource(R.string.app_name), colors.phoneStrong, PhoneType.name, Modifier.weight(1f))
                TextTap(stringResource(R.string.how_it_works), PhoneType.label, onAbout, color = colors.onPhone)
            }
            // Con lo schermo basso e largo i due posti stanno uno accanto all'altro, così sotto si vedono tutti e due i bracci.
            val isSideBySide = shores.isWide && shores.isTight
            Row(Modifier.fillMaxWidth().onPlaced { parts.phone = it.boundsInParent() }) {
                Column(Modifier.weight(1f)) {
                    OneLine(stringResource(R.string.phone), colors.phoneStrong, PhoneType.place, Modifier.padding(start = 22.dp).semantics { heading() })
                    Text(
                        if (people == null) stringResource(R.string.phone_closed) else pluralStringResource(R.plurals.phone_count, people.size, people.size),
                        Modifier.padding(start = 24.dp, top = 2.dp, end = 8.dp),
                        colors.onPhoneSoft,
                        style = PhoneType.number,
                    )
                }
                Box(Modifier.width(shores.strip)) { if (isSideBySide) ExcelTitle(Modifier.padding(start = 24.dp, top = 6.dp, end = 16.dp)) }
            }
            if (!people.isNullOrEmpty() && !shores.isTight) HomePeople(people, onPick, Modifier.padding(top = 14.dp))
            Spacer(Modifier.height(18.dp))

            ExportArm(export, onExport, Modifier.onPlaced { parts.exportArm = it.boundsInParent() })
            Spacer(Modifier.height(if (isSideBySide) 22.dp else 28.dp))
            Box(Modifier.fillMaxWidth().onPlaced { parts.excel = it.boundsInParent() }) {
                if (isSideBySide) Spacer(Modifier.height(22.dp)) else ExcelTitle(Modifier.padding(start = 80.dp, top = 18.dp, end = 16.dp, bottom = 20.dp))
            }
            ImportArm(import, opening, onImport, Modifier.onPlaced { parts.importArm = it.boundsInParent() })

            RecentFiles(files, onOpen, onShare, onForget)
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.no_internet),
                Modifier.padding(start = 80.dp, top = 20.dp, end = 24.dp, bottom = 20.dp),
                colors.onFileSoft,
                style = FileType.note,
            )
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        BarCovers(scroll)
    }
}

@Composable
private fun ExcelTitle(modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    Column(modifier) {
        Text(stringResource(R.string.excel), Modifier.semantics { heading() }, colors.onFile, style = FileType.place)
        Text(stringResource(R.string.excel_note), color = colors.onFileSoft, style = FileType.note)
    }
}

// ── I due bracci ────────────────────────────────────────────────────────

/** Il braccio verde che entra nel telefono a prendere qualcuno. La sua forma è un pezzo di territorio, non un riquadro. */
@Composable
private fun ExportArm(interaction: MutableInteractionSource, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = 30.dp, top = 8.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Disc(72.dp, colors.chosen) { Icon(painterResource(R.drawable.ic_person), null, Modifier.size(38.dp), colors.onFileStrong) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.export), color = colors.onFile, style = FileType.action)
            Text(stringResource(R.string.export_note), color = colors.onFileSoft, style = FileType.note)
        }
        Icon(painterResource(R.drawable.ic_to_file), null, Modifier.size(32.dp), colors.onFile)
    }
}

/** Il braccio giallo che entra nel file a prendere una tabella. */
@Composable
private fun ImportArm(interaction: MutableInteractionSource, opening: Work.Opening?, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clickable(interaction, indication = null, enabled = opening == null, role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, top = 10.dp, end = 32.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_to_phone), null, Modifier.size(32.dp), colors.phoneStrong)
        Column(Modifier.weight(1f).padding(start = 32.dp, end = 10.dp)) {
            Text(stringResource(R.string.import_), color = colors.phoneStrong, style = PhoneType.action)
            val note = when {
                opening == null -> stringResource(R.string.import_note)
                opening.name == null -> stringResource(R.string.opening_file)
                else -> stringResource(R.string.opening, opening.name)
            }
            Text(note, color = colors.onPhoneSoft, style = PhoneType.note)
        }
        if (!LocalShores.current.isTight) {
            Box(Modifier.size(60.dp).background(colors.file, RoundedCornerShape(4.dp)), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_sheet), null, Modifier.size(36.dp), colors.chosen)
            }
        }
    }
}

/** Da 0 a 1: premuto, un braccio si allunga ancora un po' verso quello che sta per prendere. */
@Composable
private fun reachOf(interaction: MutableInteractionSource) =
    interaction.collectIsPressedAsState().let { pressed ->
        animateFloatAsState(if (pressed.value) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "braccio")
    }

private val PressReach = 10.dp

// ── I file recenti ──────────────────────────────────────────────────────

@Composable
private fun RecentFiles(files: List<RecentFile>, onOpen: (RecentFile) -> Unit, onShare: (RecentFile) -> Unit, onForget: (RecentFile) -> Unit) {
    val colors = MaterialTheme.shoreColors
    Text(
        stringResource(R.string.recent),
        Modifier.padding(start = 80.dp, top = 14.dp, bottom = 8.dp).semantics { heading() },
        colors.onFile,
        style = FileType.name,
    )
    if (files.isEmpty()) {
        Text(
            stringResource(R.string.recent_empty),
            Modifier.padding(start = 80.dp, end = 24.dp),
            colors.onFileSoft,
            style = FileType.note,
        )
    }
    for (file in files) RecentFileRow(file, { onOpen(file) }, { onShare(file) }, { onForget(file) })
}

@Composable
private fun RecentFileRow(file: RecentFile, onOpen: () -> Unit, onShare: () -> Unit, onForget: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .drawBehind { drawLine(colors.fileLine, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.more),
                onLongClick = { menu = true },
                onClick = onOpen,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(64.dp), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_sheet), null, Modifier.size(26.dp), colors.onFileSoft)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)) {
            FileName(file.name, colors.onFile)
            Text(file.story(), color = colors.onFileSoft, style = FileType.note)
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.share)) },
                    onClick = { menu = false; onShare() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.recent_forget)) },
                    onClick = { menu = false; onForget() },
                )
            }
        }
        IconTap(R.drawable.ic_share, stringResource(R.string.share_file, file.name), onShare, Modifier.padding(end = 8.dp), tint = colors.onFile)
    }
}

// ── Il territorio ───────────────────────────────────────────────────────

/** Dove stanno i pezzi della schermata, che si sa solo dopo averli misurati. */
@Stable
private class HomeParts {
    var size by mutableStateOf(Size.Zero)
    var phone by mutableStateOf(Rect.Zero)
    var exportArm by mutableStateOf(Rect.Zero)
    var excel by mutableStateOf(Rect.Zero)
    var importArm by mutableStateOf(Rect.Zero)

    /** I bracci si fermano a [exportReach] dal bordo sinistro e a [importReach] dal destro. */
    fun ground(density: Density, strip: Dp, exportReach: Dp, importReach: Dp): Ground? = with(density) {
        if (size == Size.Zero) return null
        val right = size.width
        val shore = right - strip.toPx()
        val phoneSide = 64.dp.toPx()
        val round = 28.dp.toPx()
        val turn = 14.dp.toPx()
        val exportEnd = exportReach.toPx()
        val importEnd = right - importReach.toPx()
        Ground(
            listOf(
                Corner(right, phone.top + 4.dp.toPx()),
                Corner(shore, phone.top + 4.dp.toPx(), round),
                Corner(shore, exportArm.top, turn),
                Corner(exportEnd, exportArm.top, 46.dp.toPx()),
                Corner(exportEnd, exportArm.bottom, 46.dp.toPx()),
                Corner(shore, exportArm.bottom, turn),
                Corner(shore, excel.top, turn),
                Corner(phoneSide, excel.top, round),
                Corner(phoneSide, importArm.top, turn),
                Corner(importEnd, importArm.top, 8.dp.toPx()),
                Corner(importEnd, importArm.bottom, 8.dp.toPx()),
                Corner(0f, importArm.bottom),
                Corner(0f, size.height),
                Corner(right, size.height),
            ),
        )
    }
}

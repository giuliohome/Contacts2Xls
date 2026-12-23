package com.giulio.contacts2xls.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.Entry
import com.giulio.contacts2xls.data.OpenSheet
import com.giulio.contacts2xls.data.Outcome
import kotlinx.coroutines.launch

/** Un file aperto. Ogni riga dice che cosa succede importandola; quelle da importare le copre la terra del telefono. */
@Composable
fun FileScreen(
    sheet: OpenSheet,
    rows: List<ComparedRow>,
    /** Falso mentre si salva o si importa. */
    isEnabled: Boolean,
    territory: Territory,
    /** Se in basso c'è il telefono, dove si importa, o ancora il file, appena salvato. */
    isDockAshore: Boolean,
    onChoose: (Collection<Int>, Boolean) -> Unit,
    onEdit: (Int, Entry) -> Unit,
    onRemove: (Int) -> Unit,
    onPutBack: (OpenSheet.Row, at: Int) -> Unit,
    onAdd: (Entry) -> Unit,
    onAddFromPhone: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    /** Dove finiscono i contatti importati, con i colori della sponda su cui si trova. */
    destination: @Composable (color: Color, soft: Color) -> Unit,
    dock: @Composable () -> Unit,
) {
    val shores = LocalShores.current
    val colors = MaterialTheme.shoreColors
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var stripTop by remember { mutableIntStateOf(0) }
    var dockHeight by remember { mutableIntStateOf(0) }
    // Se la striscia è larga il pulsante per importare ci sta dentro, e in basso non serve altro telefono.
    val isDockInStrip = isDockAshore && shores.isWide
    val list = rememberLazyListState()
    territory.In(Place.FILE) {
        val dock = if (isDockAshore && !shores.isWide) dockHeight else null
        if (size == IntSize.Zero) null else with(density) {
            // Se scorre tutto, in alto può passare la terra di una riga: allora l'angolo si raddrizza, se no resta un buco.
            val hidden = if (!shores.isTight) 0 else if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset
            val topRound = (24.dp.toPx() - hidden).coerceAtLeast(0f)
            fileGround(size, shores.strip.toPx(), stripTop.toFloat(), dock?.toFloat(), topRound, DockRound.toPx())
        }
    }

    val items = remember(rows) { rows.grouped() }
    val titles = remember(items) { items.filterIsInstance<SheetItem.Title>() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    // Il primo titolo sta fermo sopra l'elenco. Con il testo grande invece scorre tutto, anche i riquadri.
    val before = if (shores.isTight) 1 else -1
    val current by remember(items, before) { derivedStateOf { items.titleAt(list.firstVisibleItemIndex - before) } }
    val snackbar = remember { SnackbarHostState() }
    val removed = stringResource(R.string.row_removed)
    val undo = stringResource(R.string.undo)
    // La prima riga che si vedeva scegliendone tante insieme: passano a onda, da lì in giù. null se se n'è toccata una.
    var waveTop by remember { mutableStateOf<Int?>(null) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }

    // Mentre si salva o si importa il foglio non si tocca.
    LaunchedEffect(isEnabled) { if (!isEnabled) editing = null }

    fun choose(rows: List<ComparedRow>, toImport: Boolean) {
        waveTop = if (rows.size > 1) list.firstVisibleItemIndex else null
        haptics.performHapticFeedback(if (toImport) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onChoose(rows.map { it.id }, toImport)
    }

    fun remove(id: Int) {
        val at = sheet.rows.indexOfFirst { it.id == id }
        val row = sheet.rows.getOrNull(at) ?: return
        onRemove(id)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) onPutBack(row, at)
        }
    }

    val summary = @Composable { modifier: Modifier ->
        Column(modifier, Arrangement.spacedBy(4.dp)) {
            AnimatedVisibility(sheet.isModified) { Unsaved(sheet.writable, isEnabled, onSave) }
            Outcomes(titles, current) { title ->
                // Subito sotto il titolo, che è già scritto in alto.
                val index = items.indexOf(title) + if (shores.isTight) 0 else 1
                scope.launch { list.animateScrollToItem(index + before) }
            }
        }
    }

    val rowsBefore = @Composable {
        // Quello che nella striscia larga sta accanto, in quella stretta sta sotto.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(shores.strip), Alignment.Center) {
                if (!shores.isWide) PhoneMark()
                else if (isDockAshore) Box(Modifier.padding(start = 12.dp, end = 12.dp)) { destination(colors.onPhone, colors.onPhoneSoft) }
            }
            Column(Modifier.weight(1f).padding(top = 8.dp, bottom = 4.dp)) {
                summary(Modifier.padding(start = 14.dp, end = if (shores.isWide) 16.dp else 0.dp))
                if (isDockAshore && !shores.isWide) Box(Modifier.padding(start = 14.dp, end = 12.dp)) { destination(colors.onFile, colors.onFileSoft) }
            }
        }
    }

    Column(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        Column(Modifier.onSizeChanged { stripTop = it.height }.statusBarsPadding()) {
            FileBar(sheet.name, isEnabled, onType = { editing = NEW_ROW }, onAddFromPhone, onBack)
            if (!shores.isTight && !shores.isWide) summary(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 12.dp))
        }
        if (!shores.isTight) {
            if (shores.isWide) rowsBefore()
            Box(Modifier.fillMaxWidth().heightIn(min = Touch)) {
                val isLandBelow by remember(items) { derivedStateOf { items.getOrNull(list.firstVisibleItemIndex - before).startsAshore } }
                current?.let { title ->
                    GroupTitle(title, isLandAbove = false, isLandBelow, isEnabled, onChoose = { choose(title.importable, it) })
                }
                if (!shores.isWide) Box(Modifier.align(Alignment.CenterStart).width(shores.strip), Alignment.Center) { PhoneMark() }
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = PaddingValues(bottom = with(density) { if (isDockInStrip) dockHeight.toDp() else 0.dp }),
            ) {
                if (shores.isTight) item("summary") { rowsBefore() }
                itemsIndexed(if (shores.isTight) items else items.drop(1), key = { _, item -> item.key }, contentType = { _, item -> item::class }) { row, item ->
                    val index = row + if (shores.isTight) 0 else 1
                    val isLandAbove = items.getOrNull(index - 1).endsAshore
                    val isLandBelow = items.getOrNull(index + 1).startsAshore
                    when (item) {
                        is SheetItem.Title -> GroupTitle(
                            item,
                            isLandAbove,
                            isLandBelow,
                            isEnabled,
                            onChoose = { choose(item.importable, it) },
                            Modifier.animateItem(),
                        )
                        is SheetItem.Line -> SheetRow(
                            item.row,
                            isLandAbove,
                            isLandBelow,
                            delay = waveTop?.let { waveDelay(index - before - it) } ?: 0,
                            isEnabled,
                            onEdit = { editing = item.row.id },
                            onChoose = { choose(listOf(item.row), it) },
                            Modifier.animateItem(),
                        )
                    }
                }
                if (sheet.rows.isEmpty()) item("empty") {
                    Text(
                        stringResource(R.string.sheet_empty),
                        Modifier.padding(start = shores.strip + 14.dp, top = 12.dp, end = 16.dp),
                        colors.onFile,
                        style = FileType.note,
                    )
                }
            }
            if (isDockAshore && !shores.isWide) ShoreCorner(DockRound, isTop = false, Modifier.align(Alignment.BottomStart).padding(start = shores.strip))
            if (isDockInStrip) {
                Box(Modifier.align(Alignment.BottomStart).width(shores.strip).onSizeChanged { dockHeight = it.height }.coveringRows(colors.phone)) { dock() }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomEnd).padding(start = if (shores.isWide) shores.strip else 0.dp)) {
                Snackbar(
                    it,
                    shape = FileShape,
                    containerColor = colors.fileStrong,
                    contentColor = colors.onFileStrong,
                    actionColor = colors.onFileStrong,
                )
            }
        }
        if (!isDockInStrip) Box(Modifier.onSizeChanged { dockHeight = it.height }) { dock() }
    }

    editing?.let { id ->
        val entry = sheet.rows.firstOrNull { it.id == id }?.entry
        RowEditor(
            entry,
            onDone = { if (entry == null) onAdd(it) else onEdit(id, it) },
            onRemove = if (entry == null) null else ({ remove(id) }),
            onDismiss = { editing = null },
        )
    }
}

private val DockRound = 28.dp

/** Le righe che scorrono sotto al pulsante svaniscono un po' prima, se no spunterebbero dei dischi tagliati a metà. */
private fun Modifier.coveringRows(phone: Color) = drawBehind {
    val fade = 32.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(phone.copy(alpha = 0f), phone), -fade, 0f), Offset(0f, -fade), Size(size.width, fade))
    drawRect(phone)
}

/** Una riga che non c'è ancora: quelle del foglio cominciano da 1. */
private const val NEW_ROW = 0

/** Il file, con a sinistra la striscia del telefono. In basso c'è altro telefono, alto [dock]; o ancora il file, se è null. */
private fun fileGround(size: IntSize, strip: Float, stripTop: Float, dock: Float?, topRound: Float, bottomRound: Float): Ground {
    val right = size.width.toFloat()
    val bottom = size.height.toFloat()
    val dockTop = bottom - (dock ?: 0f)
    return Ground(
        listOf(
            Corner(right, 0f),
            Corner(0f, 0f),
            Corner(0f, stripTop / 2),
            Corner(0f, stripTop / 2),
            Corner(0f, stripTop),
            Corner(0f, stripTop),
            Corner(0f, stripTop),
            Corner(strip, stripTop, topRound),
            Corner(strip, dockTop, if (dock == null) 0f else bottomRound),
            Corner(right, dockTop),
            Corner(right, bottom),
            Corner(0f, bottom),
            Corner(0f, bottom),
            Corner(right, bottom),
        ),
    )
}

// ── In alto ─────────────────────────────────────────────────────────────

@Composable
private fun FileBar(name: String, isEnabled: Boolean, onType: () -> Unit, onAddFromPhone: () -> Unit, onBack: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTap(R.drawable.ic_back_file, stringResource(R.string.back), onBack, tint = colors.onFile)
        FileName(name, colors.onFile, Modifier.weight(1f).padding(start = 4.dp, end = 4.dp).semantics { heading() }, FileType.title)
        Box {
            val label = stringResource(R.string.add_row_description)
            TextTap(
                stringResource(R.string.add_row),
                FileType.name,
                { if (isEnabled) menu = true },
                Modifier.semantics { contentDescription = label },
                colors.onFile,
                R.drawable.ic_plus_file,
            )
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.add_row_typed)) }, { menu = false; onType() }, leadingIcon = { MenuIcon(R.drawable.ic_edit) })
                DropdownMenuItem({ Text(stringResource(R.string.add_row_from_phone)) }, { menu = false; onAddFromPhone() }, leadingIcon = { MenuIcon(R.drawable.ic_phone) })
            }
        }
    }
}

/** In cima alla striscia, per dire di chi è. */
@Composable
private fun PhoneMark() = Icon(painterResource(R.drawable.ic_phone), null, Modifier.size(24.dp), MaterialTheme.shoreColors.onPhone)

/** Finché le modifiche sono solo nell'app, lo dice. */
@Composable
private fun Unsaved(isWritable: Boolean, isEnabled: Boolean, onSave: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    Row(
        Modifier.fillMaxWidth().border(1.5.dp, colors.fileLine, CellShape).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.unsaved), Modifier.weight(1f), colors.onFile, style = FileType.note)
        TextTap(stringResource(if (isWritable) R.string.save else R.string.save_copy), FileType.name, { if (isEnabled) onSave() }, color = colors.fileStrong)
    }
}

/** Quante righe finiscono in ogni gruppo. Toccando un riquadro si va al gruppo; quello giallo è il gruppo che si vede. */
@Composable
private fun Outcomes(titles: List<SheetItem.Title>, current: SheetItem.Title?, onGo: (SheetItem.Title) -> Unit) {
    BoxWithConstraints {
        val width = constraints.maxWidth
        val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
        Layout(
            content = { for (title in titles) OutcomeCell(title, title == current) { onGo(title) } },
            // Alta così anche finché non si sa quante sono, se no poi salterebbe tutto più giù.
            Modifier.heightIn(min = 66.dp).horizontalScroll(rememberScrollState()).selectableGroup(),
        ) { cells, _ ->
            // Se ci stanno tutti si allargano fino in fondo alla riga, se no la riga scorre.
            val own = cells.map { it.maxIntrinsicWidth(Constraints.Infinity) }
            val spare = (width - own.sum() - gap * (cells.size - 1)).coerceAtLeast(0) / cells.size.coerceAtLeast(1)
            val placed = cells.mapIndexed { i, cell -> cell.measure(Constraints.fixedWidth(own[i] + spare)) }
            layout((placed.sumOf { it.width + gap } - gap).coerceAtLeast(0), placed.maxOfOrNull { it.height } ?: 0) {
                var x = 0
                for (cell in placed) {
                    cell.placeRelative(x, 0)
                    x += cell.width + gap
                }
            }
        }
    }
}

@Composable
private fun OutcomeCell(title: SheetItem.Title, isCurrent: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    val color = if (isCurrent) colors.onChosen else colors.onFile
    Column(
        Modifier
            .clip(CellShape)
            .background(if (isCurrent) colors.chosen else colors.fileRaised)
            .selectable(isCurrent, role = Role.Tab, onClick = onClick)
            .padding(start = 10.dp, top = 7.dp, end = 12.dp, bottom = 7.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutcomeMark(title.outcome, color)
            Text("${title.count}", color = color, style = FileType.count)
        }
        Text(title.outcome.words(title.count).first, color = color, style = FileType.note, maxLines = 1)
    }
}

private val CellShape = RoundedCornerShape(4.dp)

/** Una cella del telefono più o meno piena: del tutto se la persona è nuova, a metà se di nuovo ha solo il numero. */
@Composable
private fun OutcomeMark(outcome: Outcome, color: Color) {
    Canvas(Modifier.size(20.dp, 18.dp)) {
        val line = 1.6.dp.toPx()
        drawRect(color, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
        when (outcome) {
            Outcome.NEW -> drawRect(color)
            Outcome.NEW_NUMBER -> drawRect(color, Offset(0f, size.height / 2), Size(size.width, size.height / 2))
            Outcome.TO_CHECK -> {
                val wide = 2.4.dp.toPx()
                val left = (size.width - wide) / 2
                drawRect(color, Offset(left, 4.dp.toPx()), Size(wide, 6.dp.toPx()))
                drawRect(color, Offset(left, 11.6.dp.toPx()), Size(wide, wide))
            }
            Outcome.PRESENT -> drawCircle(color, 4.6.dp.toPx())
            Outcome.UNKNOWN -> Unit
        }
    }
}

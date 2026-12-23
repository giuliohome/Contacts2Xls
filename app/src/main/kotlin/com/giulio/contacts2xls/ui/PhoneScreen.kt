package com.giulio.contacts2xls.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.R
import com.giulio.contacts2xls.Work
import com.giulio.contacts2xls.data.ExcelFormat
import com.giulio.contacts2xls.data.Person
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Dove va chi si sceglie. */
@Immutable
sealed interface Landing {
    data class NewFile(val name: String, val format: ExcelFormat) : Landing
    data class OpenFile(val name: String) : Landing
}

/** I contatti del telefono. Chi si sceglie passa dalla parte del file, e nella striscia si vede in che posto. */
@Composable
fun PhoneScreen(
    place: Place,
    /** null se non si possono leggere, o non si sono ancora letti. */
    people: List<Person>?,
    permission: ContactsPermission,
    chosen: Set<Long>,
    query: String,
    landing: Landing,
    /** Che cosa sta facendo l'app: intanto il pulsante lo dice, e aspetta. */
    work: Work?,
    territory: Territory,
    onChoose: (Set<Long>) -> Unit,
    onSearch: (String) -> Unit,
    onFormat: (ExcelFormat) -> Unit,
    onLand: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    val shores = LocalShores.current
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var stripTop by remember { mutableIntStateOf(0) }
    var dockHeight by remember { mutableIntStateOf(0) }
    territory.In(place) {
        // Se la striscia è larga il pulsante ci sta dentro, e in basso non serve altro file.
        val dock = if (shores.isWide || people == null) 0 else dockHeight
        if (size == IntSize.Zero) null else with(density) { phoneGround(size, shores.strip.toPx(), stripTop.toFloat(), (size.height - dock).toFloat(), StripRound.toPx()) }
    }

    val everyone = people.orEmpty()
    val shown = remember(everyone, query) { everyone.matching(query) }
    val list = rememberLazyListState()
    val choice = remember(list) { Choosing(list) }
    val scope = rememberCoroutineScope()

    val search = @Composable { modifier: Modifier -> SearchField(query, everyone.size, onSearch, modifier) }
    val destination = @Composable { color: Color, soft: Color -> Destination(landing, onFormat, color, soft) }
    val dock = @Composable { modifier: Modifier ->
        Column(
            modifier
                .onSizeChanged { dockHeight = it.height }
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!shores.isWide && !shores.isTight && !isTyping()) destination(MaterialTheme.shoreColors.onFile, MaterialTheme.shoreColors.onFileSoft)
            LandButton(everyone.size, everyone.count { it.id in chosen }, landing, work) {
                if (chosen.isEmpty() && landing is Landing.NewFile) scope.launch {
                    // Prima si vede che passano tutti, poi si sceglie la cartella.
                    choice.wave()
                    onChoose(everyone.mapTo(mutableSetOf()) { it.id })
                    delay(450)
                    onLand()
                } else {
                    onLand()
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().onSizeChanged { size = it }.then(if (shores.isWide) Modifier.imePadding() else Modifier)) {
        Column(Modifier.onSizeChanged { stripTop = it.height }.statusBarsPadding()) {
            PhoneBar(
                shown = shown,
                chosen = chosen,
                onChoose = { choice.wave(); onChoose(it) },
                onDelete = onDelete,
                onBack = onBack,
            )
            if (people != null && !shores.isTight && !shores.isWide) search(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp))
        }
        Box(Modifier.weight(1f)) {
            if (!permission.canRead) AskForContacts(permission, Modifier.padding(end = shores.strip))
            if (people != null) {
                PeopleList(
                    shown = shown,
                    everyone = everyone,
                    chosen = chosen,
                    query = query,
                    landing = landing,
                    choice = choice,
                    onChoose = onChoose,
                    search = search,
                    destination = destination,
                    bottom = with(density) { if (shores.isWide) dockHeight.toDp() else 0.dp },
                )
                if (shores.isWide) dock(Modifier.align(Alignment.BottomEnd).width(shores.strip).background(MaterialTheme.shoreColors.file))
            }
        }
        if (people != null && !shores.isWide) dock(Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun isTyping() = WindowInsets.isImeVisible

val StripRound = 28.dp

/** Il territorio del file accanto all'elenco: una striscia a destra, e in basso il pulsante. */
fun phoneGround(size: IntSize, strip: Float, stripTop: Float, dockTop: Float, round: Float): Ground {
    val right = size.width.toFloat()
    val bottom = size.height.toFloat()
    val shore = right - strip
    return Ground(
        listOf(
            Corner(right, stripTop),
            Corner(shore, stripTop, round),
            Corner(shore, dockTop, round),
            Corner(0f, dockTop),
            Corner(0f, bottom),
            Corner(shore, bottom),
            Corner(shore, bottom),
            Corner(strip, bottom),
            Corner(strip, bottom),
            Corner(right, bottom),
            Corner(right, bottom),
            Corner(0f, bottom),
            Corner(0f, bottom),
            Corner(right, bottom),
        ),
    )
}

// ── In alto ─────────────────────────────────────────────────────────────

@Composable
private fun PhoneBar(
    /** Chi si vede adesso: durante una ricerca «tutti» sono loro. */
    shown: List<Person>,
    chosen: Set<Long>,
    onChoose: (Set<Long>) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.shoreColors
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTap(R.drawable.ic_back_phone, stringResource(R.string.back), onBack, tint = colors.phoneStrong)
        OneLine(stringResource(R.string.phone), colors.phoneStrong, PhoneType.title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() })
        if (shown.isNotEmpty()) {
            val areChosen = shown.all { it.id in chosen }
            TextTap(
                stringResource(if (areChosen) R.string.select_none else R.string.select_all),
                PhoneType.label,
                {
                    val people = shown.mapTo(mutableSetOf()) { it.id }
                    onChoose(if (areChosen) chosen - people else chosen + people)
                },
                color = colors.onPhone,
            )
        }
        if (chosen.isNotEmpty()) Box {
            IconTap(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, tint = colors.onPhone)
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(pluralStringResource(R.plurals.delete_menu, chosen.size, chosen.size)) },
                    onClick = { menu = false; asking = true },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_remove), null) },
                )
            }
        }
    }
    if (asking) DeleteDialog(chosen.size, onDelete = { asking = false; onDelete() }, onDismiss = { asking = false })
}

@Composable
private fun SearchField(query: String, people: Int, onSearch: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.shoreColors
    val focus = LocalFocusManager.current
    val hint = pluralStringResource(R.plurals.search_contacts, people, people)
    BasicTextField(
        value = query,
        onValueChange = onSearch,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = hint },
        textStyle = PhoneType.number.copy(color = colors.onPhone),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        singleLine = true,
        cursorBrush = SolidColor(colors.phoneStrong),
    ) { field ->
        Row(
            Modifier
                .heightIn(min = 52.dp)
                .background(colors.phoneRaised, PhoneShape)
                .border(1.5.dp, colors.phoneOutline, PhoneShape)
                .padding(start = 18.dp, end = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(24.dp), colors.onPhone)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, colors.onPhoneSoft, style = PhoneType.number)
                field()
            }
            if (query.isNotEmpty()) {
                IconTap(R.drawable.ic_close, stringResource(R.string.search_clear), { onSearch("") }, size = 20.dp, tint = colors.onPhone)
            }
        }
    }
}

// ── L'elenco ────────────────────────────────────────────────────────────

/** Come si è scelto l'ultima volta in [list]: da qui dipendono la maniglia e l'onda. */
private class Choosing(val list: LazyListState) {
    /** L'ultima persona toccata: la maniglia sta in fondo al suo tratto. */
    var last by mutableStateOf<Long?>(null)

    /** La prima riga che si vedeva scegliendone tante insieme: passano a onda, da lì in giù. null se se n'è toccata una. */
    var waveTop by mutableStateOf<Int?>(null)
        private set

    fun wave() {
        waveTop = list.firstVisibleItemIndex
        last = null
    }

    fun touch(person: Long) {
        waveTop = null
        last = person
    }
}

@Composable
private fun PeopleList(
    shown: List<Person>,
    everyone: List<Person>,
    chosen: Set<Long>,
    query: String,
    landing: Landing,
    choice: Choosing,
    onChoose: (Set<Long>) -> Unit,
    search: @Composable (Modifier) -> Unit,
    destination: @Composable (color: Color, soft: Color) -> Unit,
    /** Quanto è coperto in basso. */
    bottom: Dp,
) {
    val shores = LocalShores.current
    val colors = MaterialTheme.shoreColors
    val haptics = LocalHapticFeedback.current
    val list = choice.list
    val drag = rememberListDrag(list)
    val places = remember(everyone, chosen) { everyone.placesInFile(chosen) }
    val sections by rememberSections(everyone)
    // Se il posto è poco la ricerca e il nome del file scorrono via con le persone.
    val before = if (shores.isTight) 1 else 0
    val now by rememberUpdatedState(Now(shown, chosen, onChoose))

    fun sweepFrom(y: Float) {
        var from = -1
        val chosenBefore = now.chosen
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        drag.start(y) { item ->
            val row = item - before
            if (from < 0) from = row else haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            now.people.getOrNull(row)?.let { choice.touch(it.id) }
            now.onChoose(now.people.swept(chosenBefore, from, row))
        }
    }

    val header = @Composable {
        val picked = @Composable { modifier: Modifier -> Picked(places.size, everyone.size, landing, modifier) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (shores.isWide || shores.isTight) search(Modifier.padding(start = 16.dp, top = 4.dp, end = 12.dp))
                if (shores.isTight && !shores.isWide) Box(Modifier.padding(start = 20.dp, top = 8.dp, end = 8.dp)) { destination(colors.onPhone, colors.onPhoneSoft) }
                picked(Modifier.padding(start = 24.dp, end = 8.dp))
            }
            Box(Modifier.width(shores.strip), Alignment.Center) {
                if (shores.isWide) Box(Modifier.padding(start = 12.dp, top = 12.dp, end = 16.dp)) { destination(colors.onFile, colors.onFileSoft) }
                else Icon(painterResource(R.drawable.ic_sheet), null, Modifier.size(24.dp), colors.onFile)
            }
        }
    }

    Column {
        if (!shores.isTight) header()
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .dragAfterLongPress(onStart = ::sweepFrom, onMove = drag::moveTo, onEnd = drag::stop),
                list,
                contentPadding = PaddingValues(bottom = bottom),
            ) {
                if (shores.isTight) item("header") { header() }
                itemsIndexed(shown, key = { _, person -> person.id }, contentType = { _, _ -> PERSON }) { row, person ->
                    val next = shown.getOrNull(row + 1)
                    PersonRow(
                        person = person,
                        place = places[person.id],
                        isAboveChosen = shown.getOrNull(row - 1)?.id in chosen,
                        isBelowChosen = next?.id in chosen,
                        delay = choice.waveTop?.let { waveDelay(row + before - it) } ?: 0,
                        onToggle = {
                            val isChosen = person.id in chosen
                            haptics.performHapticFeedback(if (isChosen) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            choice.touch(person.id)
                            onChoose(if (isChosen) chosen - person.id else chosen + person.id)
                        },
                        onReachNext = if (person.id in chosen && next != null && next.id !in chosen) ({ onChoose(chosen + next.id) }) else null,
                    )
                }
                if (shown.isEmpty()) item("nobody") {
                    Text(
                        if (query.isBlank()) stringResource(R.string.phone_empty) else stringResource(R.string.search_nobody, query.trim()),
                        Modifier.padding(start = 24.dp, top = 12.dp, end = shores.strip + 16.dp),
                        colors.onPhone,
                        style = PhoneType.number,
                    )
                }
            }
            if (shores.isWide && shores.isTight) ShoreCorner(StripRound, isTop = true, Modifier.align(Alignment.TopEnd).padding(end = shores.strip - StripRound))
            PullHandle(list, drag, before, now, choice, Modifier.align(Alignment.TopEnd).padding(end = shores.strip - PlaceWidth))
        }
        val isLong by remember { derivedStateOf { list.canScrollForward || list.canScrollBackward } }
        if (sections.size > 1 && isLong && query.isBlank() && !isTyping()) {
            LetterIndex(
                sections,
                list,
                before,
                hasChosen = { section -> (section.start until section.end).any { everyone.getOrNull(it)?.id in chosen } },
                Modifier.fillMaxWidth().padding(end = shores.strip).then(if (shores.isWide) Modifier.navigationBarsPadding() else Modifier),
            )
        }
    }
    // Una ricerca nuova comincia dall'alto. Quella di prima, girando il telefono, si ritrova dov'era.
    var searched by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != searched && query.isNotEmpty()) list.scrollToItem(0)
        searched = query
    }
}

/**
 * Quello che i gesti leggono mentre il dito è giù, e che intanto può cambiare. Finché non cambia è uguale a sé stesso: se no
 * l'elenco, che lo scrive e lo legge, si rifarebbe a ogni fotogramma.
 */
private data class Now(val people: List<Person>, val chosen: Set<Long>, val onChoose: (Set<Long>) -> Unit)

/** Quanti sono scelti; se nessuno, che cosa fare. */
@Composable
private fun Picked(chosen: Int, people: Int, landing: Landing, modifier: Modifier) {
    Box(modifier.heightIn(min = 40.dp), Alignment.CenterStart) {
        Text(
            when {
                chosen > 0 -> pluralStringResource(R.plurals.picked, chosen, chosen, people)
                landing is Landing.OpenFile -> stringResource(R.string.pick_for_file)
                else -> stringResource(R.string.pick_for_excel)
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            MaterialTheme.shoreColors.onPhone,
            style = PhoneType.label,
        )
    }
}

/** La maniglia in fondo all'ultimo tratto toccato: tirandola giù la marea si prende altre righe, tirandola su le lascia. */
@Composable
private fun PullHandle(list: LazyListState, drag: ListDrag, before: Int, now: Now, choice: Choosing, modifier: Modifier) {
    val colors = MaterialTheme.shoreColors
    val haptics = LocalHapticFeedback.current
    val latest by rememberUpdatedState(now)
    var isPulling by remember { mutableStateOf(false) }
    val run = remember(now, choice.last) {
        val row = now.people.indexOfFirst { it.id == choice.last }
        now.people.runAround(row, now.chosen)
    }
    if (run == null && !isPulling) return

    Box(
        modifier
            .offset {
                val end = run?.last?.let { row -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == row + before } }
                val y = drag.y.takeIf { isPulling } ?: end?.let { (it.offset + it.size).toFloat() }
                // Se il fondo del tratto non si vede, neanche la maniglia.
                IntOffset(0, (y ?: -1000f).roundToInt() - (Touch / 2).roundToPx())
            }
            .width(PlaceWidth)
            .systemGestureExclusion()
            .pointerInput(Unit) {
                var from = 0
                var chosenBefore = emptySet<Long>()
                var grabbed = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        val people = latest.people
                        val tract = people.runAround(people.indexOfFirst { it.id == choice.last }, latest.chosen)
                        val end = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == (tract?.last ?: -1) + before }
                        if (tract != null && end != null) {
                            isPulling = true
                            from = tract.last
                            chosenBefore = latest.chosen
                            grabbed = (end.offset + end.size).toFloat()
                            // Una riga si unisce quando la maniglia ne ha passato la metà.
                            drag.start(grabbed, share = 0.5f) { item ->
                                val to = (item - before).coerceAtLeast(tract.first)
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                people.getOrNull(to)?.let { choice.touch(it.id) }
                                latest.onChoose(people.pulled(chosenBefore, from, to))
                            }
                        }
                    },
                    onDragEnd = { drag.stop(); isPulling = false },
                    onDragCancel = { drag.stop(); isPulling = false },
                ) { change, dy ->
                    change.consume()
                    if (isPulling) {
                        grabbed += dy
                        drag.moveTo(grabbed)
                    }
                }
            }
            .size(Touch)
            .clearAndSetSemantics {},
        Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).background(colors.file, RoundedCornerShape(10.dp)).padding(3.dp).background(colors.fileStrong, RoundedCornerShape(7.dp)),
            Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_pull), null, Modifier.size(20.dp), colors.onFileStrong)
        }
    }
}

// ── In basso ────────────────────────────────────────────────────────────

/** Il file in cui finisce chi si sceglie. */
@Composable
private fun Destination(landing: Landing, onFormat: (ExcelFormat) -> Unit, color: Color, soft: Color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Touch).padding(start = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_sheet), null, Modifier.size(26.dp), color)
        when (landing) {
            is Landing.OpenFile -> FileName(landing.name, color, Modifier.weight(1f))
            is Landing.NewFile -> {
                val shores = LocalShores.current
                Column(Modifier.weight(1f)) {
                    FileName("${landing.name}.${landing.format.extension}", color)
                    if (!shores.isWide || !shores.isTight) Text(stringResource(R.string.new_file_note), color = soft, style = FileType.note)
                    // Nella striscia accanto al nome non ci sta.
                    if (shores.isWide) FormatMenu(landing.format, onFormat, color, Modifier.offset(x = (-8).dp))
                }
                if (!shores.isWide) FormatMenu(landing.format, onFormat, color)
            }
        }
    }
}

@Composable
private fun FormatMenu(format: ExcelFormat, onFormat: (ExcelFormat) -> Unit, color: Color, modifier: Modifier = Modifier) {
    var isOpen by remember { mutableStateOf(false) }
    val label = stringResource(R.string.file_format)
    Box(modifier) {
        Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextTap(".${format.extension}", PhoneType.label, { isOpen = true }, color = color, iconAfter = R.drawable.ic_expand)
        }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            for (choice in ExcelFormat.entries) {
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(".${choice.extension}", style = PhoneType.name)
                            val note = if (choice == ExcelFormat.XLSX) R.string.format_xlsx else R.string.format_xls
                            Text(stringResource(note), style = PhoneType.note)
                        }
                    },
                    onClick = { isOpen = false; onFormat(choice) },
                    trailingIcon = if (choice == format) ({ Icon(painterResource(R.drawable.ic_tick_phone), null, Modifier.size(24.dp)) }) else null,
                )
            }
        }
    }
}

/** Se non si è scelto nessuno, esporta tutti. */
@Composable
private fun LandButton(people: Int, chosen: Int, landing: Landing, work: Work?, onClick: () -> Unit) {
    val (title, note) = when {
        work is Work.Saving -> stringResource(R.string.saving) to null
        work is Work.Deleting -> stringResource(R.string.deleting) to null
        landing is Landing.OpenFile && chosen == 0 -> stringResource(R.string.add_none) to stringResource(R.string.add_none_note)
        landing is Landing.OpenFile -> pluralStringResource(R.plurals.add_some, chosen, chosen) to stringResource(R.string.add_some_note, landing.name)
        chosen == 0 || chosen == people -> stringResource(R.string.export_all) to stringResource(R.string.export_all_note, people)
        else -> pluralStringResource(R.plurals.export_some, chosen, chosen) to stringResource(R.string.export_some_note)
    }
    ToFileButton(title, note, onClick, enabled = work == null && people > 0 && (chosen > 0 || landing is Landing.NewFile))
}

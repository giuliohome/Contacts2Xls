package com.giulio.contacts2xls.ui

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giulio.contacts2xls.ContactsViewModel
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.Work
import com.giulio.contacts2xls.data.ComparedRow
import com.giulio.contacts2xls.data.ExcelFormat
import com.giulio.contacts2xls.data.OpenSheet
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** L'app: una schermata alla volta, sopra un territorio solo. */
@Composable
fun ContactsScreen(viewModel: ContactsViewModel) {
    val colors = MaterialTheme.shoreColors
    val permission = rememberContactsPermission()
    LaunchedEffect(permission.canRead) { viewModel.contactsAllowed(permission.canRead) }
    val pickers = rememberFilePickers(viewModel)

    val territory = remember { Territory() }
    val folding = remember { SeekableTransitionState(viewModel.place) }
    val transition = rememberTransition(folding, label = "schermata")
    val weights = Place.entries.associateWith { transition.weightOf(it) }
    FoldBetweenPlaces(folding, viewModel)
    val activity = LocalActivity.current
    LaunchedEffect(viewModel.isOver) { if (viewModel.isOver) activity?.finishAndRemoveTask() }

    // Andando avanti e tornando, una schermata si ritrova com'era. Dall'inizio invece si riparte da capo. La chiave è il nome:
    // l'hash di un enum cambia a ogni avvio, e dopo che Android ha chiuso l'app non si ritroverebbe più niente.
    val states = rememberSaveableStateHolder()
    LaunchedEffect(folding.currentState) {
        if (folding.currentState == Place.HOME) for (place in Place.entries) if (place != Place.HOME) states.removeState(place.name)
    }

    CompositionLocalProvider(LocalShores provides rememberShores()) {
        SystemBars(viewModel.place, isJustSaved = viewModel.justSaved != null)
        val path = remember { Path() }
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.phone)
                // Di traverso, di lato ci sono i tre tasti o la fotocamera: lì arriva il territorio, ma niente da leggere o toccare.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .drawBehind {
                    val ground = territory.blended { weights.getValue(it).value } ?: return@drawBehind
                    path.rewind()
                    ground.addTo(path)
                    drawPath(path, colors.file)
                },
        ) {
            transition.AnimatedContent(
                // Una schermata lascia il posto prima che arrivi l'altra: in mezzo si vede solo la riva che si sposta.
                transitionSpec = { fadeIn(tween(ARRIVE, delayMillis = FOLD - ARRIVE)) togetherWith fadeOut(tween(LEAVE)) using null },
            ) { place ->
                Box(Modifier.deaf(place != viewModel.place)) {
                    states.SaveableStateProvider(place.name) { Screen(place, viewModel, permission, pickers, territory) }
                }
            }
        }
        Questions(viewModel, pickers)
    }
}

/** Una schermata che se ne va non sente più le dita: un tocco in ritardo non deve far partire niente. */
private fun Modifier.deaf(isDeaf: Boolean): Modifier = if (!isDeaf) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** Quanto conta una schermata, da 0 a 1: si danno il cambio mentre una diventa l'altra. */
@Composable
private fun Transition<Place>.weightOf(place: Place): State<Float> =
    animateFloat({ tween(FOLD, easing = FoldEasing) }, label = place.name) { if (it == place) 1f else 0f }

private const val FOLD = 420
private const val LEAVE = 110
private const val ARRIVE = 240
val FoldEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/**
 * Una schermata si piega fino a diventare quella nuova. Il gesto «indietro» la piega verso quella di prima, e la segue
 * finché il dito non decide.
 */
@Composable
private fun FoldBetweenPlaces(folding: SeekableTransitionState<Place>, viewModel: ContactsViewModel) {
    LaunchedEffect(viewModel.place) { folding.animateTo(viewModel.place) }

    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = viewModel.place != Place.HOME) { gesture ->
        val here = viewModel.place
        val wayBack = viewModel.wayBack
        try {
            gesture.collect { if (wayBack != null) folding.seekTo(it.progress, targetState = wayBack) }
            // Se intanto è arrivata un'altra schermata, il gesto non era per lei.
            if (viewModel.place == here) viewModel.back() else folding.animateTo(viewModel.place)
        } catch (e: CancellationException) {
            // Il dito ha cambiato idea. Prima di dirlo Android riporta indietro la piega: resta solo da fermarla dove si è.
            scope.launch { folding.snapTo(viewModel.place) }
            throw e
        }
    }
}

/** L'ora e i tre tasti stanno a volte sul giallo e a volte sul verde: cambiano colore quando gli passa sotto la riva. */
@Composable
private fun SystemBars(place: Place, isJustSaved: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    // Sul giallo si legge il nero, ma solo nel tema chiaro. Sul verde sempre il bianco.
    val isPhoneLight = MaterialTheme.shoreColors.phone.luminance() > 0.5f
    val isPhoneAbove = place != Place.FILE
    val isWide = LocalShores.current.isWide
    val density = LocalDensity.current
    val keys = WindowInsets.tappableElement
    val isPhoneUnderKeys = when {
        // Con il telefono di traverso i tasti stanno di lato: a sinistra è quasi tutto del telefono, a destra del file.
        keys.getLeft(density, LayoutDirection.Ltr) > 0 -> true
        keys.getRight(density, LayoutDirection.Ltr) > 0 -> false
        else -> when (place) {
            Place.ADDED -> true
            Place.PHONE, Place.PHONE_TO_FILE -> isWide
            Place.FILE -> !isWide && !isJustSaved
            Place.HOME, Place.ABOUT -> false
        }
    }
    LaunchedEffect(isPhoneLight, isPhoneAbove, isPhoneUnderKeys) {
        delay(FOLD / 2L)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = isPhoneLight && isPhoneAbove
            isAppearanceLightNavigationBars = isPhoneLight && isPhoneUnderKeys
        }
    }
}

// ── Le schermate ────────────────────────────────────────────────────────

/** Le finestre di Android per scegliere un file. La risposta può arrivare quando la schermata che chiedeva non c'è più. */
private class FilePickers(val open: () -> Unit, val export: (NewFile) -> Unit, val saveCopy: (NewFile) -> Unit)

@Composable
private fun rememberFilePickers(viewModel: ContactsViewModel): FilePickers {
    val open = rememberLauncherForActivityResult(OpenExcel) { uri -> if (uri != null) viewModel.open(uri) }
    val export = rememberLauncherForActivityResult(CreateExcel) { uri -> if (uri != null) viewModel.export(uri) }
    val copy = rememberLauncherForActivityResult(CreateExcel) { uri -> if (uri != null) viewModel.saveIn(uri) }
    return remember(open, export, copy) { FilePickers({ open.launch(Unit) }, export::launch, copy::launch) }
}

@Composable
private fun Screen(place: Place, viewModel: ContactsViewModel, permission: ContactsPermission, pickers: FilePickers, territory: Territory) {
    val context = LocalContext.current
    val people by viewModel.people.collectAsStateWithLifecycle()
    // La freccia in alto fa la stessa strada del gesto.
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val onBack: () -> Unit = { dispatcher?.onBackPressed() }
    val remembered by viewModel.remembered.collectAsStateWithLifecycle()
    when (place) {
        Place.HOME -> HomeScreen(
            people = people,
            files = remembered?.files.orEmpty(),
            opening = viewModel.work as? Work.Opening,
            territory = territory,
            onExport = { viewModel.go(Place.PHONE) },
            onPick = { viewModel.choose(setOf(it.id)); viewModel.go(Place.PHONE) },
            onImport = pickers.open,
            onOpen = { viewModel.open(it.uri.toUri(), it.name) },
            onShare = { viewModel.give(it.uri, it.name, context::share) },
            onForget = { viewModel.forget(it.uri) },
            onAbout = { viewModel.go(Place.ABOUT) },
        )

        Place.PHONE, Place.PHONE_TO_FILE -> {
            val newFile = NewFile(newFileName(), remembered?.format ?: ExcelFormat.XLSX)
            val openName = rememberLast(viewModel.sheet)?.name
            PhoneScreen(
                place = place,
                people = people,
                permission = permission,
                chosen = viewModel.chosen,
                query = viewModel.query,
                landing = if (place == Place.PHONE || openName == null) Landing.NewFile(newFile.name, newFile.format) else Landing.OpenFile(openName),
                work = viewModel.work,
                territory = territory,
                onChoose = viewModel::choose,
                onSearch = viewModel::search,
                onFormat = viewModel::use,
                onLand = { if (place == Place.PHONE) pickers.export(newFile) else viewModel.addChosen() },
                onDelete = { permission.toWrite(viewModel::deleteChosen) },
                onBack = onBack,
            )
        }

        Place.FILE -> {
            val rows by viewModel.compared.collectAsStateWithLifecycle()
            val file = rememberLast(viewModel.sheet?.let { OpenFile(it, rows, viewModel.justSaved) }) ?: return
            // Un altro file si guarda dall'inizio, anche se arriva al posto di quello aperto.
            key(file.sheet.openedAt) { FileContent(file, viewModel, permission, pickers, territory, onBack) }
        }

        Place.ADDED -> {
            val newcomers by viewModel.newcomers.collectAsStateWithLifecycle()
            AddedScreen(
                added = rememberLast(viewModel.imported) ?: return,
                newcomers = rememberLast(newcomers.ifEmpty { null }).orEmpty(),
                isUndoing = viewModel.work is Work.Deleting,
                territory = territory,
                onUndo = viewModel::undoImport,
                onDone = viewModel::back,
            )
        }

        Place.ABOUT -> AboutScreen(territory, onBack)
    }
}

/** Un file aperto, com'era l'ultima volta che si è visto. */
private class OpenFile(val sheet: OpenSheet, val rows: List<ComparedRow>, val justSaved: Int?)

@Composable
private fun FileContent(
    file: OpenFile,
    viewModel: ContactsViewModel,
    permission: ContactsPermission,
    pickers: FilePickers,
    territory: Territory,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.shoreColors
    val people by viewModel.people.collectAsStateWithLifecycle()
    val remembered by viewModel.remembered.collectAsStateWithLifecycle()
    var isWithoutViewer by remember { mutableStateOf(false) }
    val sheet = file.sheet
    // Leggere la rubrica e cercarci ogni riga può chiedere un attimo.
    val isLoading = people == null || file.rows.isEmpty() && sheet.rows.isNotEmpty()
    val destination = @Composable { color: Color, soft: Color ->
        PhoneDestination(
            file.rows,
            people.orEmpty().size.takeIf { !isLoading },
            viewModel.destinations,
            viewModel.destinations?.preferring(remembered?.destination),
            color,
            soft,
            viewModel::sendTo,
        )
    }
    LaunchedEffect(permission.canRead) { if (permission.canRead) viewModel.findDestinations() }

    FileScreen(
        sheet = sheet,
        rows = file.rows,
        isEnabled = viewModel.work == null,
        territory = territory,
        isDockAshore = file.justSaved == null,
        onChoose = viewModel::decide,
        onEdit = viewModel::edit,
        onRemove = viewModel::remove,
        onPutBack = viewModel::putBack,
        onAdd = { viewModel.add(listOf(it)) },
        onAddFromPhone = { viewModel.go(Place.PHONE_TO_FILE) },
        onSave = { save(sheet, viewModel, pickers) },
        onBack = onBack,
        destination = destination,
        dock = {
            if (file.justSaved != null) {
                SavedDock(
                    file.justSaved,
                    onShare = { viewModel.give(sheet.uri, sheet.name, context::share) },
                    onOpen = { isWithoutViewer = viewModel.give(sheet.uri, sheet.name, context::view) == Handover.NO_APP },
                    onDone = viewModel::back,
                )
            } else if (!permission.canRead) {
                PermissionDock(permission)
            } else {
                ImportDock(
                    file.rows,
                    isLoading = isLoading,
                    progress = (viewModel.work as? Work.Importing)?.let { it.done to it.total },
                    destination = { destination(colors.onPhone, colors.onPhoneSoft) },
                    onImport = { permission.toWrite(viewModel::import) },
                    onStop = viewModel::stopImporting,
                )
            }
        },
    )
    if (isWithoutViewer) NoViewerDialog(onDismiss = { isWithoutViewer = false })
}

/** Dà un file a un'altra app nel modo [how]. */
private fun ContactsViewModel.give(uri: String, name: String, how: (Uri, String) -> Handover): Handover {
    val outcome = how(uri.toUri(), name)
    if (outcome == Handover.NO_FILE) lost(uri.toUri(), name)
    return outcome
}

private fun save(sheet: OpenSheet, viewModel: ContactsViewModel, pickers: FilePickers) {
    if (sheet.writable) viewModel.save() else pickers.saveCopy(NewFile(sheet.name.substringBeforeLast('.'), sheet.format))
}

/** Quello che si mette davanti a qualunque schermata. */
@Composable
private fun Questions(viewModel: ContactsViewModel, pickers: FilePickers) {
    viewModel.trouble?.let { TroubleDialog(it, viewModel::settle) }
    val sheet = viewModel.sheet
    if (viewModel.leaving && sheet != null) {
        LeaveDialog(sheet.name, sheet.writable, onSave = { save(sheet, viewModel, pickers) }, onDiscard = viewModel::leave, onDismiss = viewModel::stay)
    }
}

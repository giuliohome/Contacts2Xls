package com.giulio.contacts2xls.ui

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.giulio.contacts2xls.Place
import com.giulio.contacts2xls.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Come funziona l'app: le due sponde, che cosa cambia importando, che fine fanno i contatti. In fondo di che cosa è fatta. */
@Composable
fun AboutScreen(territory: Territory, onBack: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    val shores = LocalShores.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var size by remember { mutableStateOf(Size.Zero) }
    var phoneTop by remember { mutableFloatStateOf(0f) }
    var fileTop by remember { mutableFloatStateOf(0f) }
    territory.In(Place.ABOUT) {
        if (size == Size.Zero) null else with(density) { aboutGround(size, shores.strip.toPx(), phoneTop, fileTop, 28.dp.toPx(), 14.dp.toPx()) }.movedBy(-scroll.value.toFloat())
    }
    var part by remember { mutableStateOf<Part?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll, overscrollEffect = null).onSizeChanged { size = it.toSize() }) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(R.drawable.ic_back_phone, stringResource(R.string.back), onBack, tint = colors.phoneStrong)
                OneLine(stringResource(R.string.how_it_works), colors.phoneStrong, PhoneType.title, Modifier.padding(start = 4.dp).semantics { heading() })
            }
            Column(Modifier.padding(top = 8.dp).onPlaced { phoneTop = it.positionInParent().y }) {
                PhoneNote(R.string.about_phone, R.string.about_phone_text, R.drawable.ic_to_file)
                PhoneNote(R.string.about_import, R.string.about_import_text, R.drawable.ic_plus_file)
                Spacer(Modifier.height(20.dp))
            }
            Column(Modifier.onPlaced { fileTop = it.positionInParent().y }) {
                FileNote(R.string.about_file, R.string.about_file_text, R.drawable.ic_to_phone)
                FileNote(R.string.about_private, R.string.about_private_text, R.drawable.ic_lock)
                AboutApp(onPart = { part = it })
            }
            Spacer(Modifier.height(20.dp).weight(1f))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        BarCovers(scroll, phoneSide = shores.strip)
    }
    part?.let { LicenseSheet(it, onDismiss = { part = null }) }
}

/** Il telefono sopra, il file sotto. Di ognuno, accanto all'altro, continua a vedersi la striscia. */
private fun aboutGround(size: Size, strip: Float, phoneTop: Float, fileTop: Float, round: Float, turn: Float): Ground {
    val right = size.width
    val shore = right - strip
    val middle = (phoneTop + fileTop) / 2
    return Ground(
        listOf(
            Corner(right, phoneTop),
            Corner(shore, phoneTop, round),
            Corner(shore, middle),
            Corner(shore, middle),
            Corner(shore, middle),
            Corner(shore, middle),
            Corner(shore, fileTop, round),
            Corner(strip, fileTop, round),
            Corner(strip, size.height),
            Corner(strip, size.height),
            Corner(strip, size.height),
            Corner(strip, size.height),
            Corner(strip, size.height),
            Corner(right, size.height),
        ),
    )
}

// ── Le spiegazioni ──────────────────────────────────────────────────────
// Ognuna sta sulla sponda di cui parla. Il suo segno sta sull'altra, dove finisce quello che racconta.

@Composable
private fun PhoneNote(title: Int, text: Int, @DrawableRes icon: Int) {
    val colors = MaterialTheme.shoreColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 24.dp, top = 14.dp, end = 16.dp, bottom = 6.dp), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), Modifier.semantics { heading() }, colors.phoneStrong, style = PhoneType.action)
            Text(stringResource(text), color = colors.onPhone, style = PhoneType.number)
        }
        Box(Modifier.width(LocalShores.current.strip), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(28.dp), colors.onFile) }
    }
}

@Composable
private fun FileNote(title: Int, text: Int, @DrawableRes icon: Int) = OnFile(icon) {
    val colors = MaterialTheme.shoreColors
    Text(stringResource(title), Modifier.semantics { heading() }, colors.onFile, style = FileType.landing)
    Text(stringResource(text), color = colors.onFile, style = FileType.note)
}

@Composable
private fun OnFile(@DrawableRes icon: Int, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(LocalShores.current.strip), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(28.dp), MaterialTheme.shoreColors.phoneStrong)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 16.dp, end = 20.dp, bottom = 6.dp), Arrangement.spacedBy(3.dp)) { content() }
    }
}

// ── Di che cosa è fatta ─────────────────────────────────────────────────

@Composable
private fun AboutApp(onPart: (Part) -> Unit) {
    val colors = MaterialTheme.shoreColors
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var isOpen by remember { mutableStateOf(false) }
    OnFile(R.drawable.ic_code) {
        Text(stringResource(R.string.about_version, version), Modifier.semantics { heading() }, colors.onFile, style = FileType.landing)
        Text(stringResource(R.string.about_version_text), color = colors.onFile, style = FileType.note)
    }
    Column(Modifier.padding(start = LocalShores.current.strip, top = 8.dp)) {
        Line(stringResource(R.string.about_code), SOURCE.removePrefix("https://"), R.drawable.ic_open) { context.openLink(SOURCE) }
        Line(stringResource(R.string.about_licenses), stringResource(R.string.about_licenses_note), R.drawable.ic_expand) { isOpen = !isOpen }
        AnimatedVisibility(isOpen) {
            Column { for (part in Parts) Line(part.name, part.license, icon = null) { onPart(part) } }
        }
    }
}

private const val SOURCE = "https://github.com/giuliohome/Contacts2Xls"

@Composable
private fun Line(title: String, note: String, @DrawableRes icon: Int?, onClick: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .drawBehind { drawLine(colors.fileLine, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, top = 8.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onFile, style = FileType.name)
            Text(note, color = colors.onFileSoft, style = FileType.note)
        }
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), colors.onFile)
    }
}

/** Una cosa che sta nell'app e che ha fatto qualcun altro. */
private class Part(val name: String, val license: String, @RawRes val text: Int)

private val Parts = listOf(
    Part("AndroidX, Jetpack Compose", "Apache License 2.0", R.raw.license_apache),
    Part("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0", R.raw.license_apache),
    Part("Java Excel API (JExcelApi)", "GNU LGPL 2.1", R.raw.license_lgpl),
    Part("National Park", "SIL Open Font License 1.1", R.raw.license_national_park),
    Part("Big Shoulders", "SIL Open Font License 1.1", R.raw.license_big_shoulders),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicenseSheet(part: Part, onDismiss: () -> Unit) {
    val colors = MaterialTheme.shoreColors
    val resources = LocalResources.current
    val text by produceState("", part) {
        value = withContext(Dispatchers.IO) { resources.openRawResource(part.text).bufferedReader().use { it.readText() } }.rewrapped()
    }
    ModalBottomSheet(
        onDismiss,
        shape = FileShape,
        containerColor = colors.file,
        contentColor = colors.onFile,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.fileLine) },
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = false),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp)) {
            Text(part.name, Modifier.semantics { heading() }, style = FileType.title)
            Text(text, style = PhoneType.note)
        }
    }
}

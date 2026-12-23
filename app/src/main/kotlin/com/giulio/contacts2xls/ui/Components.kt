package com.giulio.contacts2xls.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.giulio.contacts2xls.R

/** L'ultimo valore che c'era: serve a quello che sta uscendo, quando il suo contenuto non c'è già più. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}

/**
 * Scorrendo, dove Android ha l'ora e i tre tasti non deve passare niente: non si leggerebbero né le righe né loro. Con i
 * gesti al posto dei tasti, in basso non c'è niente da coprire.
 *
 * In alto è tutto del telefono. In basso è del file, tranne a sinistra per una larghezza di [phoneSide].
 */
@Composable
fun BoxScope.BarCovers(scroll: ScrollState, phoneSide: Dp = 0.dp) {
    val colors = MaterialTheme.shoreColors
    val shores = LocalShores.current

    /** Da un bordo all'altro dello schermo, che di lato può continuare oltre la schermata; o a partire da [from]. */
    fun DrawScope.fill(color: Color, from: Dp = -shores.left) =
        drawRect(color, Offset(from.toPx(), 0f), Size(size.width + (shores.right - from).toPx(), size.height))

    Spacer(
        Modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .drawBehind { if (scroll.canScrollBackward) fill(colors.phone) },
    )
    Spacer(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.tappableElement)
            .drawBehind {
                if (!scroll.canScrollForward) return@drawBehind
                fill(colors.phone)
                if (phoneSide > 0.dp) fill(colors.file, from = phoneSide) else fill(colors.file)
            },
    )
}

/** Quello che si tocca non è mai più piccolo di così. */
val Touch = 48.dp

/** Un segno da toccare. [label] lo legge TalkBack. */
@Composable
fun IconTap(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 26.dp, tint: Color = LocalContentColor.current) {
    Box(
        modifier
            .size(Touch)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, Modifier.size(size), tint)
    }
}

/** Una parola da toccare, in alto o accanto a un'altra cosa. */
@Composable
fun TextTap(
    text: String,
    style: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    @DrawableRes icon: Int? = null,
    @DrawableRes iconAfter: Int? = null,
) {
    Row(
        modifier
            .heightIn(min = Touch)
            .widthIn(min = Touch)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp))
            Text(text, style = style)
            if (iconAfter != null) Icon(painterResource(iconAfter), null, Modifier.size(16.dp))
        }
    }
}

/** Un titolo che deve stare su una riga: con il testo grande si stringe, invece di spezzarsi a metà parola. */
@Composable
fun OneLine(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier, overflow: TextOverflow = TextOverflow.Ellipsis) = Text(
    text,
    modifier,
    color,
    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.6f, maxFontSize = style.fontSize, stepSize = 1.sp),
    overflow = overflow,
    maxLines = 1,
    style = style,
)

/** Il nome di un file. Se proprio non ci sta si accorcia in mezzo: in fondo c'è il tipo, che si deve vedere. */
@Composable
fun FileName(name: String, color: Color, modifier: Modifier = Modifier, style: TextStyle = FileType.name) =
    OneLine(name, color, style, modifier, TextOverflow.MiddleEllipsis)

/** Il disco di una persona, con le sue iniziali: solo un disegno, il nome è scritto accanto. */
@Composable
fun PersonDisc(name: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.shoreColors
    val initials = remember(name) { initials(name) }
    Disc(size, colors.phoneDisc, modifier) {
        if (initials.isEmpty()) {
            Icon(painterResource(R.drawable.ic_person), null, Modifier.size(size * 0.5f), colors.onPhoneDisc)
        } else {
            // Non cresce con il testo: il disco resta quello.
            val textSize = with(LocalDensity.current) { (size * 0.36f).toSp() }
            Text(initials, color = colors.onPhoneDisc, style = PhoneType.name.copy(fontSize = textSize), maxLines = 1)
        }
    }
}

@Composable
fun Disc(size: Dp, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(size).background(color, CircleShape).clearAndSetSemantics {}, Alignment.Center) { content() }
}

// ── I due pulsanti grandi ───────────────────────────────────────────────

/** Manda qualcosa nel file: squadrato, e con la freccia verso destra. */
@Composable
fun ToFileButton(
    title: String,
    note: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int = R.drawable.ic_to_file,
) {
    val colors = MaterialTheme.shoreColors
    BigButton(FileShape, colors.fileStrong, colors.onFileStrong, colors.onFile, colors.onFileSoft, enabled, onClick, modifier) {
        ButtonText(title, note, FileType.button, FileType.note, Modifier.weight(1f))
        if (enabled) Icon(painterResource(icon), null, Modifier.size(32.dp))
    }
}

/** Manda qualcosa nel telefono: tondo, e con la freccia verso sinistra. */
@Composable
fun ToPhoneButton(
    title: String,
    note: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = R.drawable.ic_to_phone,
) {
    val colors = MaterialTheme.shoreColors
    BigButton(PhoneShape, colors.phoneStrong, colors.onPhoneStrong, colors.onPhone, colors.phoneOutline, enabled, onClick, modifier) {
        if (icon != null && enabled) Icon(painterResource(icon), null, Modifier.size(32.dp))
        ButtonText(title, note, PhoneType.action, PhoneType.note, Modifier.weight(1f).padding(start = if (icon == null) 6.dp else 0.dp))
    }
}

/** Spento resta solo il contorno, con scritto perché. */
@Composable
private fun BigButton(
    shape: Shape,
    color: Color,
    contentColor: Color,
    offColor: Color,
    outline: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else offColor) {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clip(shape)
                .then(if (enabled) Modifier.background(color) else Modifier.border(1.5.dp, outline, shape))
                .clickable(enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Una cosa che si può fare con un file. Quella [isMain] è piena, le altre hanno solo il contorno. */
@Composable
fun FileAction(text: String, @DrawableRes icon: Int?, onClick: () -> Unit, isMain: Boolean = false) {
    val colors = MaterialTheme.shoreColors
    val color = if (isMain) colors.onFileStrong else colors.onFile
    Row(
        Modifier
            .heightIn(min = 52.dp)
            .clip(FileShape)
            .then(if (isMain) Modifier.background(colors.fileStrong) else Modifier.border(1.5.dp, colors.onFileSoft, FileShape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), color)
        Text(text, color = color, style = FileType.name)
    }
}

/** Un segno accanto a una voce di menu, che dice già tutto. */
@Composable
fun MenuIcon(@DrawableRes icon: Int) = Icon(painterResource(icon), null, Modifier.size(24.dp))

@Composable
private fun ButtonText(title: String, note: String?, titleStyle: TextStyle, noteStyle: TextStyle, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = titleStyle)
        if (note != null) Text(note, style = noteStyle)
    }
}

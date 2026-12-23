package com.giulio.contacts2xls.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.giulio.contacts2xls.R

/**
 * I colori dicono dove sta una cosa: giallo e tondo è il telefono, verde e squadrato è il file. Una cosa cambia colore
 * solo quando sta per cambiare posto. Per questo non seguono i colori dello sfondo di Android.
 *
 * Il colore non è mai l'unico segnale: con lui cambiano la forma, un segno e una parola. I contrasti sono verificati
 * nei due temi, anche per chi è daltonico. [phoneRaised], [phoneDisc], [fileRaised] e [fileLine] si distinguono poco dal
 * loro fondo, e da soli non dicono niente.
 */
@Immutable
data class ShoreColors(
    // ── Il telefono ──
    val phone: Color,
    /** Il campo di ricerca, e il posto vuoto di chi sta per entrare in rubrica. */
    val phoneRaised: Color,
    /** Le persone, quando non succede niente. */
    val phoneDisc: Color,
    val onPhoneDisc: Color,
    val onPhone: Color,
    val onPhoneSoft: Color,
    /** I titoli, il pulsante, e quello che sta per entrare nel telefono. */
    val phoneStrong: Color,
    val onPhoneStrong: Color,
    val phoneOutline: Color,

    // ── Il file ──
    val file: Color,
    /** Le celle in cui atterra chi è scelto. */
    val fileRaised: Color,
    val fileLine: Color,
    val onFile: Color,
    val onFileSoft: Color,

    /** La casella per scegliere una riga del file. */
    val box: Color,
    val onBox: Color,
) {
    // Uguali nei due temi: stanno sempre sul verde.

    /** Il pulsante e la maniglia. */
    val fileStrong = Color(0xFFEFFFF6)
    val onFileStrong = Color(0xFF00402B)

    /** Il disco di chi è scelto. */
    val chosen = Color(0xFFFFCF1F)
    val onChosen = Color(0xFF2A1D00)

    /** Le righe che da sole non si possono importare: l'unico altro colore dell'app. */
    val warning = Color(0xFFFFE4DC)
    val onWarning = Color(0xFF7A1505)
}

private val LightColors = ShoreColors(
    phone = Color(0xFFFFCF1F),
    phoneRaised = Color(0xFFFFE588),
    phoneDisc = Color(0xFFF5B301),
    onPhoneDisc = Color(0xFF2A1D00),
    onPhone = Color(0xFF2A1D00),
    onPhoneSoft = Color(0xFF594200),
    phoneStrong = Color(0xFF2A1D00),
    onPhoneStrong = Color(0xFFFFCF1F),
    phoneOutline = Color(0xFF7A5A00),
    file = Color(0xFF00553A),
    fileRaised = Color(0xFF0F6F4F),
    fileLine = Color(0xFF2C8061),
    onFile = Color.White,
    onFileSoft = Color(0xFFBFEAD5),
    box = Color(0xFF00553A),
    onBox = Color(0xFFFFCF1F),
)

private val DarkColors = ShoreColors(
    phone = Color(0xFF1F1700),
    phoneRaised = Color(0xFF3D3008),
    phoneDisc = Color(0xFF5A4500),
    onPhoneDisc = Color(0xFFFFE08A),
    onPhone = Color(0xFFFFF0BF),
    onPhoneSoft = Color(0xFFDDC27A),
    phoneStrong = Color(0xFFFFCF1F),
    onPhoneStrong = Color(0xFF1F1700),
    phoneOutline = Color(0xFFA5852A),
    file = Color(0xFF0E7853),
    fileRaised = Color(0xFF0A6345),
    fileLine = Color(0xFF38A27C),
    onFile = Color.White,
    onFileSoft = Color(0xFFDDF9EA),
    box = Color(0xFFFFCF1F),
    onBox = Color(0xFF1F1700),
)

// Lo sfondo è anche in res/values*/colors.xml: è il colore della finestra prima di Compose.

/** Per i pezzi di Material, che qui sono pochi e stanno tutti su un foglio giallo: menu, finestre, campi di testo. */
private fun ColorScheme.onPhone(colors: ShoreColors) = copy(
    primary = colors.phoneStrong,
    onPrimary = colors.onPhoneStrong,
    primaryContainer = colors.phoneRaised,
    onPrimaryContainer = colors.onPhone,
    inversePrimary = colors.chosen,
    secondary = colors.onPhoneSoft,
    onSecondary = colors.phone,
    secondaryContainer = colors.phoneRaised,
    onSecondaryContainer = colors.onPhone,
    tertiary = colors.file,
    onTertiary = colors.onFile,
    tertiaryContainer = colors.fileRaised,
    onTertiaryContainer = colors.onFile,
    background = colors.phone,
    onBackground = colors.onPhone,
    surface = colors.phone,
    onSurface = colors.onPhone,
    surfaceVariant = colors.phoneRaised,
    onSurfaceVariant = colors.onPhoneSoft,
    surfaceTint = colors.phone,
    inverseSurface = colors.file,
    inverseOnSurface = colors.onFile,
    error = colors.onWarning,
    onError = colors.warning,
    errorContainer = colors.warning,
    onErrorContainer = colors.onWarning,
    outline = colors.phoneOutline,
    outlineVariant = colors.phoneDisc,
    surfaceBright = colors.phoneRaised,
    surfaceDim = colors.phone,
    surfaceContainerLowest = colors.phone,
    surfaceContainerLow = colors.phone,
    surfaceContainer = colors.phone,
    surfaceContainerHigh = colors.phone,
    surfaceContainerHighest = colors.phoneRaised,
)

private val LightScheme = lightColorScheme().onPhone(LightColors)
private val DarkScheme = darkColorScheme().onPhone(DarkColors)

// ── I caratteri ─────────────────────────────────────────────────────────

private val NationalPark = FontFamily(
    Font(R.font.national_park_regular, FontWeight.Normal),
    Font(R.font.national_park_bold, FontWeight.Bold),
)

private val BigShoulders = FontFamily(
    Font(R.font.big_shoulders_regular, FontWeight.Normal),
    Font(R.font.big_shoulders_bold, FontWeight.Bold),
)

/** Il telefono parla in National Park, tondo come i cartelli dei parchi. Suoi sono anche tutti i numeri di telefono. */
object PhoneType {
    val place = style(54, 58, FontWeight.Bold).copy(letterSpacing = (-0.015).em)
    val title = style(30, 36, FontWeight.Bold).copy(lineBreak = LineBreak.Heading)
    val action = style(22, 28, FontWeight.Bold).copy(lineBreak = LineBreak.Heading)
    val name = style(18, 22, FontWeight.Bold)
    val number = style(16, 20, FontWeight.Normal)
    val label = style(15, 20, FontWeight.Bold)
    val note = style(15, 20, FontWeight.Normal)

    private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
        fontFamily = NationalPark,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        // Le cifre hanno tutte la stessa larghezza: in una colonna di numeri si incolonnano.
        fontFeatureSettings = "tnum",
    )
}

/** Il file parla in Big Shoulders, stretto e squadrato come le celle. È più grande perché è più stretto. */
object FileType {
    val place = style(60, 60, FontWeight.Bold)
    val action = style(33, 37, FontWeight.Bold)
    val title = style(32, 38, FontWeight.Bold)
    val button = style(30, 34, FontWeight.Bold)
    val count = style(27, 30, FontWeight.Bold)
    val landing = style(24, 28, FontWeight.Bold)
    val name = style(22, 26, FontWeight.Bold)
    val note = style(18, 22, FontWeight.Normal)

    private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
        fontFamily = BigShoulders,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = 0.012.em,
    )
}

/** Si crea quando serve: [PhoneType] prende i caratteri da questo file, e non devono aspettarsi a vicenda. */
private val ShoreTypography by lazy {
    with(PhoneType) {
        Typography(
            displayLarge = place,
            displayMedium = place,
            displaySmall = title,
            headlineLarge = title,
            headlineMedium = title,
            headlineSmall = action,
            titleLarge = action,
            titleMedium = name,
            titleSmall = label,
            bodyLarge = number,
            bodyMedium = number,
            bodySmall = note,
            labelLarge = label,
            labelMedium = label,
            labelSmall = note,
        )
    }
}

private val ShoreShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Sul telefono tutto finisce tondo. */
val PhoneShape = CircleShape

/** Nel file tutto finisce squadrato. */
val FileShape = RoundedCornerShape(8.dp)

private val LocalShoreColors = staticCompositionLocalOf { LightColors }

val MaterialTheme.shoreColors: ShoreColors
    @Composable
    @ReadOnlyComposable
    get() = LocalShoreColors.current

@Composable
fun ContactsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val selection = TextSelectionColors(handleColor = colors.phoneStrong, backgroundColor = colors.phoneDisc)
    CompositionLocalProvider(LocalShoreColors provides colors, LocalTextSelectionColors provides selection) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = ShoreShapes,
            typography = ShoreTypography,
            content = content,
        )
    }
}

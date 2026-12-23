package com.giulio.contacts2xls.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Come le due sponde si dividono lo schermo. */
@Immutable
data class Shores(
    /** Quanto si vede dell'altra sponda: si vede sempre, perché è lì che si va. */
    val strip: Dp,
    /** Se la striscia è larga abbastanza da scriverci. */
    val isWide: Boolean,
    /** Se il posto è poco, perché lo schermo è basso o il testo è grande: quello che può scorre via. */
    val isTight: Boolean,
    /** Quanto lo schermo continua ai lati delle schermate, sotto i tre tasti o la fotocamera. */
    val left: Dp = 0.dp,
    val right: Dp = 0.dp,
)

val LocalShores = compositionLocalOf { Shores(strip = 64.dp, isWide = false, isTight = false) }

@Composable
fun rememberShores(): Shores {
    val window = LocalWindowInfo.current.containerDpSize
    val density = LocalDensity.current
    val edges = WindowInsets.safeDrawing
    val left = with(density) { edges.getLeft(density, LayoutDirection.Ltr).toDp() }
    val right = with(density) { edges.getRight(density, LayoutDirection.Ltr).toDp() }
    return remember(window, density.fontScale, left, right) {
        val isWide = window.width >= 600.dp
        Shores(
            strip = if (isWide) (window.width - left - right) * 0.4f else 64.dp,
            isWide = isWide,
            isTight = density.fontScale > 1.25f || window.height < 700.dp,
            left = left,
            right = right,
        )
    }
}

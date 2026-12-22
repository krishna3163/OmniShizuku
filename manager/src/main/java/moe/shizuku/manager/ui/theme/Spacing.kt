package moe.shizuku.manager.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * 4dp-based spacing and elevation tokens for OmniShizuku M3 Expressive layouts.
 */
@Immutable
object OmniSpacing {
    val Xxs = 2.dp
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Xxxl = 32.dp
    val Section = 40.dp
    val TouchTargetMin = 48.dp
    val ScreenHorizontal = 16.dp
    val CardPadding = 16.dp
    val ListGap = 2.dp
}

@Immutable
object OmniElevation {
    val None = 0.dp
    val Low = 1.dp
    val Medium = 3.dp
    val High = 6.dp
    val Highest = 12.dp
}

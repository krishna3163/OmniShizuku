package moe.shizuku.manager.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object GlassPillDefaults {
    @Composable
    fun containerColor(alpha: Float = 0.66f): Color =
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)

    @Composable
    fun containerBorderColor(alpha: Float = 0.48f): Color =
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha)

    @Composable
    fun containerBorderBrush(alpha: Float = 0.48f): Brush =
        SolidColor(containerBorderColor(alpha))

    @Composable
    fun activePillColor(useSecondary: Boolean = false, alpha: Float = 0.22f): Color =
        if (useSecondary) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = alpha)
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = alpha)
        }

    @Composable
    fun activePillBorderColor(useSecondary: Boolean = false, alpha: Float = 0.60f): Color =
        if (useSecondary) {
            MaterialTheme.colorScheme.secondary.copy(alpha = alpha)
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = alpha)
        }
}

@Composable
fun GlassPillSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    containerColor: Color = GlassPillDefaults.containerColor(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderBrush: Brush = SolidColor(GlassPillDefaults.containerBorderColor()),
    borderWidth: Dp = 1.dp,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(borderWidth, borderBrush),
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        content = content
    )
}

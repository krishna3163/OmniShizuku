package moe.shizuku.manager.ui.compose

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ChipColors
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

object BounceDefaults {
    const val PillPressedScale = 0.94f
    const val ButtonPressedScale = 0.95f
    const val CardPressedScale = 0.975f
    const val IconPressedScale = 0.90f

    val SpringSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Checks whether the system has animations disabled / reduced motion active
 * via [Settings.Global.ANIMATOR_DURATION_SCALE].
 */
fun isSystemReducedMotion(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }
}

@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) { isSystemReducedMotion(context) }
}

/**
 * Applies a subtle, spring-physics scale bounce on press/release using [graphicsLayer]
 * so layout passes and unnecessary recompositions are avoided.
 * Respects Android reduced-motion / animator duration scale settings.
 */
fun Modifier.bounceScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = BounceDefaults.PillPressedScale
): Modifier = composed {
    val reducedMotion = rememberReducedMotionEnabled()
    if (!enabled || reducedMotion) {
        return@composed this
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = BounceDefaults.SpringSpec,
        label = "global_bounce_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Clickable modifier with consistent global spring bounce interaction.
 */
fun Modifier.bounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = BounceDefaults.PillPressedScale,
    role: Role? = null,
    onClickLabel: String? = null,
    indication: Indication? = null,
    useDefaultIndication: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedIndication = if (useDefaultIndication) indication ?: LocalIndication.current else indication
    this
        .bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = pressedScale
        )
        .clickable(
            interactionSource = interactionSource,
            indication = resolvedIndication,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick
        )
}

@Composable
fun BouncyFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(
        containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = GlassPillDefaults.activePillColor(useSecondary = false),
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
    ),
    border: BorderStroke? = BorderStroke(
        width = 1.dp,
        color = if (selected) {
            GlassPillDefaults.activePillBorderColor(useSecondary = false)
        } else {
            GlassPillDefaults.containerBorderColor(alpha = 0.50f)
        }
    ),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors,
        border = border,
        interactionSource = interactionSource
    )
}

@Composable
fun BouncyAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    border: BorderStroke? = null,
    chipColors: ChipColors = AssistChipDefaults.assistChipColors(
        containerColor = GlassPillDefaults.containerColor(alpha = 0.76f),
        labelColor = MaterialTheme.colorScheme.onSurface,
        leadingIconContentColor = MaterialTheme.colorScheme.primary
    ),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    AssistChip(
        onClick = onClick,
        label = label,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = chipColors,
        border = border ?: BorderStroke(1.dp, GlassPillDefaults.containerBorderColor(alpha = 0.50f)),
        interactionSource = interactionSource
    )
}

@Composable
fun BouncySuggestionChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    shape: Shape = CircleShape,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    SuggestionChip(
        onClick = onClick,
        label = label,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        enabled = enabled,
        icon = icon,
        shape = shape,
        colors = SuggestionChipDefaults.suggestionChipColors(
            containerColor = GlassPillDefaults.containerColor(alpha = 0.74f),
            labelColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor(alpha = 0.50f)),
        interactionSource = interactionSource
    )
}

@Composable
fun BouncyActionPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.ButtonPressedScale
        ),
        enabled = enabled,
        shape = CircleShape,
        colors = colors,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.IconPressedScale
        ),
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun BouncyFilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.IconPressedScale
        ),
        enabled = enabled,
        shape = shape,
        colors = colors,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun BouncyFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FloatingActionButtonDefaults.shape,
    containerColor: Color = FloatingActionButtonDefaults.containerColor,
    contentColor: Color = contentColorFor(containerColor),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = true,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun BouncySmallFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FloatingActionButtonDefaults.smallShape,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = contentColorFor(containerColor),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = true,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        content = content
    )
}

package moe.shizuku.manager.ui.components.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.SlidingPillSegmentedControl
import moe.shizuku.manager.ui.theme.OmniMotion
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing
import moe.shizuku.manager.ui.theme.rememberReducedMotionEnabled

private val DefaultContentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

@Composable
private fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource
): Modifier {
    val reducedMotion = rememberReducedMotionEnabled()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.96f else 1f,
        animationSpec = OmniMotion.fastSpatialSpec(reducedMotion),
        label = "omni_press_scale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun OmniPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        contentPadding = DefaultContentPadding,
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            .expressivePressScale(interactionSource),
        content = content
    )
}

@Composable
fun OmniDestructiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        contentPadding = DefaultContentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        ),
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            .expressivePressScale(interactionSource),
        content = content
    )
}

@Composable
fun OmniTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = GlassPillDefaults.activePillColor(useSecondary = true, alpha = 0.82f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        border = BorderStroke(1.dp, GlassPillDefaults.activePillBorderColor(useSecondary = true, alpha = 0.28f)),
        contentPadding = DefaultContentPadding,
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            .expressivePressScale(interactionSource),
        content = content
    )
}

@Composable
fun OmniOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = GlassPillDefaults.containerColor(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.primary
        ),
        border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor()),
        contentPadding = DefaultContentPadding,
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            .expressivePressScale(interactionSource),
        content = content
    )
}

@Composable
fun OmniElevatedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    ElevatedButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        contentPadding = DefaultContentPadding,
        elevation = ButtonDefaults.elevatedButtonElevation(defaultElevation = 2.dp),
        interactionSource = interactionSource,
        modifier = modifier
            .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
            .expressivePressScale(interactionSource),
        content = content
    )
}

@Composable
fun OmniTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.Button,
        modifier = modifier.defaultMinSize(minHeight = OmniSpacing.TouchTargetMin),
        content = content
    )
}

@Composable
fun OmniFilledIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.SmallFab,
        modifier = modifier.defaultMinSize(minWidth = OmniSpacing.TouchTargetMin, minHeight = OmniSpacing.TouchTargetMin),
        content = content
    )
}

@Composable
fun OmniTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.SmallFab,
        modifier = modifier.defaultMinSize(minWidth = OmniSpacing.TouchTargetMin, minHeight = OmniSpacing.TouchTargetMin),
        content = content
    )
}

@Composable
fun OmniOutlinedIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapes.SmallFab,
        modifier = modifier.defaultMinSize(minWidth = OmniSpacing.TouchTargetMin, minHeight = OmniSpacing.TouchTargetMin),
        content = content
    )
}

@Composable
fun OmniFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    FloatingActionButton(
        onClick = onClick,
        shape = OmniShapes.Fab,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier,
        content = content
    )
}

@Composable
fun OmniSmallFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    SmallFloatingActionButton(
        onClick = onClick,
        shape = OmniShapes.SmallFab,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier,
        content = content
    )
}

@Composable
fun OmniLargeFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    LargeFloatingActionButton(
        onClick = onClick,
        shape = OmniShapes.LargeFab,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier,
        content = content
    )
}

@Composable
fun OmniExtendedFab(
    text: @Composable () -> Unit,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true
) {
    ExtendedFloatingActionButton(
        text = text,
        icon = icon,
        onClick = onClick,
        expanded = expanded,
        shape = OmniShapes.Fab,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
    )
}

@Composable
fun OmniSegmentedButtonRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    SlidingPillSegmentedControl(
        options = options,
        selectedIndex = selectedIndex,
        onOptionSelected = onSelect,
        modifier = modifier,
        showIndicatorDot = true
    )
}

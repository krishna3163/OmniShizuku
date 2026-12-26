package moe.shizuku.manager.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.bounceScale

/*
 * The two buttons this app puts a word in.
 *
 * A control whose whole content is a word is a pill here rather than a bare label. Material reads
 * such a label as tertiary next to a filled button, which is wrong for the way this app uses them:
 * a dialog's two choices are peers, and the pair below says which one is being asked for by filling
 * it and leaving the other on the surface. The shape is what makes them read as one row of the same
 * thing, so both are pills and neither is a link.
 *
 * They are sized for a dialog footer and a snackbar rather than for a page: a row of them has to fit
 * beside a title, and the default padding of a filled button is generous enough to push the third
 * one off the edge.
 */

/** The light pill: the action the screen is asking for. */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PillPadding,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * The dark pill: every other action, styled with the app's translucent glassmorphism pill look
 * and hairline glass border.
 */
@Composable
fun PillButtonQuiet(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(
        containerColor = GlassPillDefaults.containerColor(alpha = 0.80f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.bounceScale(
            interactionSource = interactionSource,
            enabled = enabled,
            pressedScale = BounceDefaults.PillPressedScale
        ),
        enabled = enabled,
        shape = CircleShape,
        colors = colors,
        border = BorderStroke(1.dp, GlassPillDefaults.containerBorderColor()),
        contentPadding = PillPadding,
        interactionSource = interactionSource,
        content = content
    )
}

private val PillPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

package moe.shizuku.manager.ui.component

import androidx.compose.foundation.border
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.bounceClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniTokens

/**
 * An action that explains itself: an icon on a tinted plate, what it does, and why it might
 * not. A row says the same thing in text and leaves the reason to be read out of a sentence;
 * for the choices that decide how the service is started, the icon carries the identity and
 * the body carries the trade, so the screen can be read at a glance.
 *
 * Shape and colour follow the rest of this app: the same tight corner as the other cards
 * (8-12px per Awesome Design MD principles), the same hairline outline on the pure black
 * theme, where a card would otherwise be the same colour as the page.
 */
@Composable
fun ExpressiveCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    /**
     * Something to the right of the text, for a card that has more to say about itself than it
     * says: the chevron on a card that opens and closes, and nothing else so far.
     */
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.bounceClickable(enabled = enabled, pressedScale = BounceDefaults.CardPressedScale, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                if (LocalAmoledTheme.current) {
                    Modifier.border(
                        width = OmniTokens.hairlineWidth,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = OmniTokens.shapeMedium
                    )
                } else {
                    Modifier
                }
            ),
        shape = OmniTokens.shapeMedium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            // Centred against the whole card, not its first line: the body can run to
            // several lines, and an icon pinned to the top reads as belonging to that line
            // rather than to the action.
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                if (!body.isNullOrBlank()) {
                    Text(
                        text = body,
                        style = OmniTokens.bodyMedium(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            trailing?.invoke()
        }
    }
}

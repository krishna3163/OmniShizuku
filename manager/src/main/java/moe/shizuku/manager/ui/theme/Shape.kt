package moe.shizuku.manager.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * Varied, intentional Material 3 Expressive shape families for OmniShizuku.
 *
 * Distinct shapes separate primary actions (pill / soft-square FAB), content cards
 * (large 24dp corners), grouped list segments (top/middle/bottom), and sheets/dialogs.
 */
@Immutable
object OmniShapes {
    val None = RoundedCornerShape(0.dp)
    val ExtraSmall = RoundedCornerShape(4.dp)
    val Small = RoundedCornerShape(10.dp)
    val Medium = RoundedCornerShape(16.dp)
    val Large = RoundedCornerShape(24.dp)
    val ExtraLarge = RoundedCornerShape(32.dp)
    val Pill = CircleShape

    // Component-specific expressive treatments
    val Button: CornerBasedShape = Pill
    val ButtonPressed: CornerBasedShape = Small
    val Fab: CornerBasedShape = RoundedCornerShape(20.dp)
    val SmallFab: CornerBasedShape = RoundedCornerShape(14.dp)
    val LargeFab: CornerBasedShape = RoundedCornerShape(28.dp)
    val Card: CornerBasedShape = Large
    val CardCompact: CornerBasedShape = Medium
    val Chip: CornerBasedShape = RoundedCornerShape(12.dp)
    val Badge: CornerBasedShape = Pill
    val Dialog: CornerBasedShape = ExtraLarge
    val BottomSheet: CornerBasedShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SearchBar: CornerBasedShape = Pill
    val InputField: CornerBasedShape = RoundedCornerShape(16.dp)

    // Segmented list group shapes
    val SegmentTop: CornerBasedShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    val SegmentMiddle: CornerBasedShape = RoundedCornerShape(6.dp)
    val SegmentBottom: CornerBasedShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    val SegmentSingle: CornerBasedShape = Large

    /**
     * Resolves the appropriate Material 3 [Shapes] scale for the user's corner-radius preference.
     */
    fun forPreference(cornerRadius: String): Shapes = when (cornerRadius) {
        "Small" -> Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(14.dp),
            extraLarge = RoundedCornerShape(20.dp)
        )
        "Large" -> Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        )
        "ExtraLarge" -> Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(24.dp),
            large = RoundedCornerShape(32.dp),
            extraLarge = RoundedCornerShape(40.dp)
        )
        "Full" -> Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            small = RoundedCornerShape(20.dp),
            medium = RoundedCornerShape(28.dp),
            large = RoundedCornerShape(36.dp),
            extraLarge = RoundedCornerShape(48.dp)
        )
        else -> OmniShizukuShapes
    }
}

val OmniShizukuShapes = Shapes(
    extraSmall = OmniShapes.ExtraSmall,
    small = OmniShapes.Small,
    medium = OmniShapes.Medium,
    large = OmniShapes.Large,
    extraLarge = OmniShapes.ExtraLarge
)

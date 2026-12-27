// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.components.core

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * Shared component size scale used across unified Omni* components.
 */
enum class OmniComponentSize {
    SMALL,
    MEDIUM,
    LARGE
}

/**
 * Shared interaction/display state replacing scattered Boolean parameter combos.
 */
@Immutable
sealed interface OmniInteractionState {
    data object Ready : OmniInteractionState
    data object Loading : OmniInteractionState
    data object Disabled : OmniInteractionState
    data class Error(val message: String) : OmniInteractionState

    val isInteractive: Boolean
        get() = this is Ready
}

/**
 * Surface selection visual state for cards, containers, and list items.
 */
enum class OmniSurfaceState {
    DEFAULT,
    SELECTED,
    DISABLED
}

/**
 * Applies consistent accessibility semantics for interactive Omni* components.
 */
fun Modifier.omniSemantics(
    contentDescription: String? = null,
    role: Role? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false
): Modifier = semantics {
    if (contentDescription != null) {
        this.contentDescription = contentDescription
    }
    if (role != null) {
        this.role = role
    }
    if (!enabled) {
        disabled()
    }
    if (isLoading) {
        stateDescription = "Loading"
    }
}

// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates global audio session (sessionId = 0) ownership between SoundMaster DSP,
 * Volume Booster, and Bass Booster so competing effects do not double-process audio.
 */
object AudioEffectOwnershipCoordinator {
    enum class Owner(val displayName: String) {
        NONE("None"),
        SOUND_MASTER("SoundMaster DSP"),
        VOLUME_BOOSTER("Volume Booster"),
        BASS_BOOSTER("Bass Booster")
    }

    private val _activeOwner = MutableStateFlow(Owner.NONE)
    val activeOwner: StateFlow<Owner> = _activeOwner.asStateFlow()

    private val releaseCallbacks = mutableMapOf<Owner, () -> Unit>()

    @Synchronized
    fun registerReleaseCallback(owner: Owner, onRelease: () -> Unit) {
        if (owner != Owner.NONE) {
            releaseCallbacks[owner] = onRelease
        }
    }

    @Synchronized
    fun acquire(newOwner: Owner): Owner {
        val previous = _activeOwner.value
        if (previous != Owner.NONE && previous != newOwner) {
            runCatching { releaseCallbacks[previous]?.invoke() }
        }
        _activeOwner.value = newOwner
        return previous
    }

    @Synchronized
    fun release(owner: Owner) {
        if (_activeOwner.value == owner) {
            _activeOwner.value = Owner.NONE
        }
    }
}

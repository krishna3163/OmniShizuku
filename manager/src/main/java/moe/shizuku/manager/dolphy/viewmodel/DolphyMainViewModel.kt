package moe.shizuku.manager.dolphy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import moe.shizuku.manager.dolphy.utils.DolphyRepository

class DolphyMainViewModel : ViewModel() {
    private val _currentSection = MutableStateFlow<DolphySection>(DolphySection.BLUETOOTH)
    val currentSection = _currentSection.asStateFlow()

    private val _isAnimating = MutableStateFlow(false)
    val isAnimating = _isAnimating.asStateFlow()

    init {
        DolphyRepository.initialize()
    }

    fun navigateTo(section: DolphySection) {
        if (_currentSection.value != section) {
            _isAnimating.value = true
            _currentSection.value = section
            viewModelScope.launch {
                _isAnimating.value = false
            }
        }
    }

    fun onBackPress() {
        if (_currentSection.value != DolphySection.BLUETOOTH) {
            navigateTo(DolphySection.BLUETOOTH)
        }
    }
}

enum class DolphySection {
    BLUETOOTH,
    NFC,
    IR,
    NETWORK,
    QR,
    PLUGINS,
    SETTINGS
}
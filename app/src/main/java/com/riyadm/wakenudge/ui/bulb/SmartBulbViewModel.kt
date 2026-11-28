package com.riyadm.wakenudge.ui.bulb

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.riyadm.wakenudge.domain.model.SmartBulbSettings
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.engine.bulb.BulbLiveState
import com.riyadm.wakenudge.engine.bulb.BulbPhase
import com.riyadm.wakenudge.engine.bulb.SmartBulbController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SmartBulbViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val controller: SmartBulbController,
) : ViewModel() {

    val bulbSettings: StateFlow<SmartBulbSettings> = settings.settings
        .map { it.smartBulb }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmartBulbSettings())

    val liveState: StateFlow<BulbLiveState> = controller.liveState

    fun update(transform: (SmartBulbSettings) -> SmartBulbSettings) {
        viewModelScope.launch {
            settings.update { current ->
                val updated = transform(current.smartBulb)
                controller.previewPhase(controller.liveState.value.phase, updated)
                current.copy(smartBulb = updated)
            }
        }
    }

    fun previewPhase(phase: BulbPhase) {
        controller.previewPhase(phase, bulbSettings.value)
    }

    fun testWebhook(phase: BulbPhase = liveState.value.phase.takeIf { it != BulbPhase.OFF } ?: BulbPhase.SUNRISE) {
        viewModelScope.launch {
            controller.triggerEvent(phase, "Test", bulbSettings.value)
        }
    }
}

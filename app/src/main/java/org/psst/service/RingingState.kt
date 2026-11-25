package org.psst.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object RingingState {
    private val _activeAlarmId = MutableStateFlow<Long?>(null)
    val activeAlarmId: StateFlow<Long?> = _activeAlarmId.asStateFlow()

    fun start(alarmId: Long) {
        _activeAlarmId.value = alarmId
    }

    fun stop() {
        _activeAlarmId.value = null
    }
}

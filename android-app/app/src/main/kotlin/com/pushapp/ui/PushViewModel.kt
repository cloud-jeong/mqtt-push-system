package com.pushapp.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pushapp.data.PushMessage
import com.pushapp.data.PushType
import com.pushapp.data.repository.NotificationRepository
import com.pushapp.service.MqttForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class PushUiState(
    val messages: List<PushMessage> = emptyList(),
    val unreadCount: Int = 0,
    val isConnected: Boolean = false,
    val deviceId: String = "",
    val filter: FilterType = FilterType.ALL
)

enum class FilterType { ALL, ALARM, NOTIFICATION, UNREAD }

@HiltViewModel
class PushViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NotificationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PushUiState())
    val uiState: StateFlow<PushUiState> = _uiState.asStateFlow()

    private val deviceId: String by lazy {
        context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            .getString("device_id", null)
            ?: UUID.randomUUID().toString().also { id ->
                context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    .edit().putString("device_id", id).apply()
            }
    }

    init {
        _uiState.update { it.copy(deviceId = deviceId) }

        // 메시지 목록 관찰
        viewModelScope.launch {
            repository.messages.collect { messages ->
                _uiState.update { state ->
                    val filtered = filterMessages(messages, state.filter)
                    state.copy(
                        messages = filtered,
                        unreadCount = messages.count { !it.isRead }
                    )
                }
            }
        }

        // 실시간 MQTT 메시지 관찰
        viewModelScope.launch {
            MqttForegroundService.messageFlow.collect { message ->
                _uiState.update { it.copy(isConnected = true) }
            }
        }
    }

    // ── MQTT 서비스 시작 ──────────────────────────────────
    fun startMqttService() {
        Intent(context, MqttForegroundService::class.java).apply {
            action = MqttForegroundService.ACTION_START
            putExtra(MqttForegroundService.EXTRA_DEVICE_ID, deviceId)
            context.startForegroundService(this)
        }
    }

    fun stopMqttService() {
        Intent(context, MqttForegroundService::class.java).apply {
            action = MqttForegroundService.ACTION_STOP
            context.startService(this)
        }
    }

    fun markAsRead(messageId: String) {
        viewModelScope.launch { repository.markAsRead(messageId) }
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearAll() }
    }

    fun setFilter(filter: FilterType) {
        viewModelScope.launch {
            _uiState.update { state ->
                val filtered = filterMessages(repository.messages.value, filter)
                state.copy(messages = filtered, filter = filter)
            }
        }
    }

    private fun filterMessages(messages: List<PushMessage>, filter: FilterType) =
        when (filter) {
            FilterType.ALL -> messages
            FilterType.ALARM -> messages.filter { it.type == PushType.ALARM }
            FilterType.NOTIFICATION -> messages.filter { it.type == PushType.NOTIFICATION }
            FilterType.UNREAD -> messages.filter { !it.isRead }
        }
}

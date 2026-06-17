package com.pushapp.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

// ── 도메인 모델 ───────────────────────────────────────────
enum class PushType { ALARM, NOTIFICATION, SILENT, COMMAND }

data class PushMessage(
    val id: String,
    val title: String,
    val body: String,
    val type: PushType,
    val topic: String,
    val receivedAt: Long,
    val data: Map<String, String> = emptyMap(),
    var isRead: Boolean = false
)

// ── Repository ────────────────────────────────────────────
package com.pushapp.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pushapp.data.PushMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("notifications", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _messages = MutableStateFlow<List<PushMessage>>(loadFromPrefs())
    val messages: StateFlow<List<PushMessage>> = _messages.asStateFlow()

    suspend fun save(message: PushMessage) {
        _messages.update { current ->
            (listOf(message) + current).take(200) // 최대 200개 유지
        }
        persistToPrefs(_messages.value)
    }

    suspend fun markAsRead(messageId: String) {
        _messages.update { list ->
            list.map { if (it.id == messageId) it.copy(isRead = true) else it }
        }
    }

    suspend fun clearAll() {
        _messages.value = emptyList()
        prefs.edit().clear().apply()
    }

    val unreadCount: Int get() = _messages.value.count { !it.isRead }

    private fun loadFromPrefs(): List<PushMessage> {
        val json = prefs.getString("messages", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<PushMessage>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) { emptyList() }
    }

    private fun persistToPrefs(messages: List<PushMessage>) {
        prefs.edit().putString("messages", gson.toJson(messages)).apply()
    }
}

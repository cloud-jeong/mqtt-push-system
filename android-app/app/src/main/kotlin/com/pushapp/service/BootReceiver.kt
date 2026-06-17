package com.pushapp.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 기기 부팅 완료 시 MQTT 서비스 자동 재시작
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {

            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val deviceId = prefs.getString("device_id", null) ?: return

            Intent(context, MqttForegroundService::class.java).apply {
                action = MqttForegroundService.ACTION_START
                putExtra(MqttForegroundService.EXTRA_DEVICE_ID, deviceId)
                context.startForegroundService(this)
            }
        }
    }
}

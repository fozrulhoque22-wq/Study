package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private const val TAG = "BatteryReceiver"

/**
 * Smart Battery BroadcastReceiver announcing charger connect/disconnect events via Hinglish TTS.
 */
class BatteryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val enabled = try {
            runBlocking { SettingsRepository(context).preferencesFlow.first().batteryAnnouncerEnabled }
        } catch (_: Exception) {
            true
        }

        when (action) {
            Intent.ACTION_POWER_CONNECTED -> {
                val percent = readBatteryPercent(context)
                AssistantStateBus.updateBattery(percent, charging = true)
                val message = "Charging lag gaya hai, abhi battery $percent percent hai."
                AssistantStateBus.addLog(message)
                Log.d(TAG, message)
                if (enabled) {
                    TtsManager.speak(context, message)
                }
            }

            Intent.ACTION_POWER_DISCONNECTED -> {
                val percent = readBatteryPercent(context)
                AssistantStateBus.updateBattery(percent, charging = false)
                val message = "Charger hat gaya hai, abhi battery $percent percent hai."
                AssistantStateBus.addLog(message)
                Log.d(TAG, message)
                if (enabled) {
                    TtsManager.speak(context, message)
                }
            }

            Intent.ACTION_BOOT_COMPLETED -> {
                val (percent, charging) = DeviceControlHelper.getBatteryStatus(context)
                AssistantStateBus.addLog("Device booted — Battery $percent% (${if (charging) "charging" else "on battery"})")
            }
        }
    }

    private fun readBatteryPercent(context: Context): Int {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryIntent = context.registerReceiver(null, filter)
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else 0
    }
}

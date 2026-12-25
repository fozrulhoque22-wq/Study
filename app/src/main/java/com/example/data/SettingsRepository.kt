package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.assistantDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "assistant_preferences",
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONLINE_MODE = booleanPreferencesKey("online_mode")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val BATTERY_ANNOUNCER = booleanPreferencesKey("battery_announcer")
        val CALLER_ANNOUNCER = booleanPreferencesKey("caller_announcer")
        val NOTIFICATION_READER = booleanPreferencesKey("notification_reader")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val SLEEP_PHRASE = stringPreferencesKey("sleep_phrase")
        val PREFERRED_MODEL = stringPreferencesKey("preferred_model")
    }

    val preferencesFlow: Flow<AssistantPreferences> = context.applicationContext.assistantDataStore.data
        .map { prefs ->
            AssistantPreferences(
                onlineMode = prefs[Keys.ONLINE_MODE] ?: true,
                ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                batteryAnnouncerEnabled = prefs[Keys.BATTERY_ANNOUNCER] ?: true,
                callerAnnouncerEnabled = prefs[Keys.CALLER_ANNOUNCER] ?: true,
                notificationReaderEnabled = prefs[Keys.NOTIFICATION_READER] ?: false,
                wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "wake up",
                sleepPhrase = prefs[Keys.SLEEP_PHRASE] ?: "go offline",
                preferredModel = prefs[Keys.PREFERRED_MODEL] ?: "gemini-4-hydrogen",
            )
        }

    suspend fun setOnlineMode(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.ONLINE_MODE] = enabled }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.applicationContext.assistantDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setBatteryAnnouncerEnabled(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.BATTERY_ANNOUNCER] = enabled }
    }

    suspend fun setCallerAnnouncerEnabled(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.CALLER_ANNOUNCER] = enabled }
    }

    suspend fun setNotificationReaderEnabled(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.NOTIFICATION_READER] = enabled }
    }

    suspend fun setWakeSleepPhrases(wake: String, sleep: String) {
        context.applicationContext.assistantDataStore.edit {
            it[Keys.WAKE_PHRASE] = wake.trim().lowercase().ifEmpty { "wake up" }
            it[Keys.SLEEP_PHRASE] = sleep.trim().lowercase().ifEmpty { "go offline" }
        }
    }

    suspend fun setPreferredModel(modelName: String) {
        val allowed = if (modelName == "gemini-3.5-flash-lite") "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
        context.applicationContext.assistantDataStore.edit { it[Keys.PREFERRED_MODEL] = allowed }
    }
}

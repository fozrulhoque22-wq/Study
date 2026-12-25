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
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_LOCALE = stringPreferencesKey("voice_locale")
        val BATTERY_ANNOUNCER = booleanPreferencesKey("battery_announcer")
        val CALLER_ANNOUNCER = booleanPreferencesKey("caller_announcer")
        val NOTIFICATION_READER = booleanPreferencesKey("notification_reader")
        val PACKAGE_ALERTS = booleanPreferencesKey("package_alerts")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val SLEEP_PHRASE = stringPreferencesKey("sleep_phrase")
        val PREFERRED_MODEL = stringPreferencesKey("preferred_model")
        val COMPANION_NAME = stringPreferencesKey("companion_name")
        val USER_NICKNAME = stringPreferencesKey("user_nickname")
        val PERSONA = stringPreferencesKey("companion_persona")
        val CUSTOM_PERSONA_NOTE = stringPreferencesKey("custom_persona_note")
    }

    val preferencesFlow: Flow<AssistantPreferences> = context.applicationContext.assistantDataStore.data
        .map { prefs ->
            AssistantPreferences(
                onlineMode = prefs[Keys.ONLINE_MODE] ?: true,
                ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.08f,
                voiceLocale = prefs[Keys.VOICE_LOCALE] ?: "hi-IN",
                batteryAnnouncerEnabled = prefs[Keys.BATTERY_ANNOUNCER] ?: true,
                callerAnnouncerEnabled = prefs[Keys.CALLER_ANNOUNCER] ?: true,
                notificationReaderEnabled = prefs[Keys.NOTIFICATION_READER] ?: false,
                packageAlertsEnabled = prefs[Keys.PACKAGE_ALERTS] ?: true,
                wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "hey aiko",
                sleepPhrase = prefs[Keys.SLEEP_PHRASE] ?: "go offline",
                preferredModel = prefs[Keys.PREFERRED_MODEL] ?: "gemini-4-hydrogen",
                companionName = prefs[Keys.COMPANION_NAME] ?: "Aiko",
                userNickname = prefs[Keys.USER_NICKNAME] ?: "Dost",
                persona = prefs[Keys.PERSONA] ?: CompanionPersona.CARING.name,
                customPersonaNote = prefs[Keys.CUSTOM_PERSONA_NOTE] ?: "",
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

    suspend fun setVoicePitch(pitch: Float) {
        context.applicationContext.assistantDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.75f, 1.45f) }
    }

    suspend fun setVoiceLocale(localeTag: String) {
        val safe = when (localeTag) {
            "hi-IN", "en-IN", "en-US" -> localeTag
            else -> "hi-IN"
        }
        context.applicationContext.assistantDataStore.edit { it[Keys.VOICE_LOCALE] = safe }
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

    suspend fun setPackageAlertsEnabled(enabled: Boolean) {
        context.applicationContext.assistantDataStore.edit { it[Keys.PACKAGE_ALERTS] = enabled }
    }

    suspend fun setWakeSleepPhrases(wake: String, sleep: String) {
        context.applicationContext.assistantDataStore.edit {
            it[Keys.WAKE_PHRASE] = wake.trim().lowercase().ifEmpty { "hey aiko" }
            it[Keys.SLEEP_PHRASE] = sleep.trim().lowercase().ifEmpty { "go offline" }
        }
    }

    suspend fun setPreferredModel(modelName: String) {
        val allowed = if (modelName == "gemini-3.5-flash-lite") "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
        context.applicationContext.assistantDataStore.edit { it[Keys.PREFERRED_MODEL] = allowed }
    }

    suspend fun setPersonaProfile(
        companionName: String,
        userNickname: String,
        persona: CompanionPersona,
        customNote: String,
    ) {
        context.applicationContext.assistantDataStore.edit {
            it[Keys.COMPANION_NAME] = companionName.trim().ifEmpty { "Aiko" }.take(24)
            it[Keys.USER_NICKNAME] = userNickname.trim().ifEmpty { "Dost" }.take(24)
            it[Keys.PERSONA] = persona.name
            it[Keys.CUSTOM_PERSONA_NOTE] = customNote.trim().take(300)
        }
    }
}

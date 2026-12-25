package com.example.service

import com.example.data.AssistantMode
import com.example.data.CapturedNotification
import com.example.data.CompanionMood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared in-process reactive bridge connecting Android Services/Receivers with Aiko's Compose UI.
 */
object AssistantStateBus {

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _assistantMode = MutableStateFlow(AssistantMode.ONLINE)
    val assistantMode: StateFlow<AssistantMode> = _assistantMode.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _voiceRms = MutableStateFlow(0f)
    val voiceRms: StateFlow<Float> = _voiceRms.asStateFlow()

    private val _companionMood = MutableStateFlow(CompanionMood.IDLE)
    val companionMood: StateFlow<CompanionMood> = _companionMood.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _lastSpokenText = MutableStateFlow("")
    val lastSpokenText: StateFlow<String> = _lastSpokenText.asStateFlow()

    private val _batteryPercent = MutableStateFlow(-1)
    val batteryPercent: StateFlow<Int> = _batteryPercent.asStateFlow()

    private val _isCharging = MutableStateFlow(false)
    val isCharging: StateFlow<Boolean> = _isCharging.asStateFlow()

    private val _lastCaller = MutableStateFlow("No recent calls")
    val lastCaller: StateFlow<String> = _lastCaller.asStateFlow()

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    private val _notificationListenerConnected = MutableStateFlow(false)
    val notificationListenerConnected: StateFlow<Boolean> = _notificationListenerConnected.asStateFlow()

    private val _latestScreenText = MutableStateFlow("")
    val latestScreenText: StateFlow<String> = _latestScreenText.asStateFlow()

    private val _capturedNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val capturedNotifications: StateFlow<List<CapturedNotification>> = _capturedNotifications.asStateFlow()

    private val _packageEvents = MutableStateFlow<List<String>>(emptyList())
    val packageEvents: StateFlow<List<String>> = _packageEvents.asStateFlow()

    private val _eventLog = MutableStateFlow<List<String>>(emptyList())
    val eventLog: StateFlow<List<String>> = _eventLog.asStateFlow()

    private fun refreshMood() {
        _companionMood.value = when {
            _isSpeaking.value -> CompanionMood.SPEAKING
            _isThinking.value -> CompanionMood.THINKING
            _isListening.value -> CompanionMood.LISTENING
            _assistantMode.value == AssistantMode.OFFLINE -> CompanionMood.OFFLINE
            else -> CompanionMood.IDLE
        }
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
        addLog(if (running) "Aiko service started" else "Aiko service stopped")
    }

    fun setAssistantMode(mode: AssistantMode) {
        _assistantMode.value = mode
        refreshMood()
        addLog("Mode switched to ${mode.label}")
    }

    fun setListening(listening: Boolean) {
        _isListening.value = listening
        if (!listening) _voiceRms.value = 0f
        refreshMood()
    }

    fun setSpeaking(speaking: Boolean) {
        _isSpeaking.value = speaking
        if (!speaking) _voiceRms.value = 0f
        refreshMood()
    }

    fun setThinking(thinking: Boolean) {
        _isThinking.value = thinking
        refreshMood()
    }

    fun setVoiceRms(normalizedRms: Float) {
        _voiceRms.value = normalizedRms.coerceIn(0f, 1f)
    }

    fun setLastTranscript(text: String) {
        _lastTranscript.value = text
        if (text.isNotBlank()) addLog("Heard: $text")
    }

    fun setLastSpokenText(text: String) {
        _lastSpokenText.value = text
    }

    fun updateBattery(percent: Int, charging: Boolean) {
        _batteryPercent.value = percent
        _isCharging.value = charging
    }

    fun setLastCaller(caller: String) {
        _lastCaller.value = caller
        addLog("Call event: $caller")
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityConnected.value = connected
        addLog(if (connected) "Accessibility helper connected" else "Accessibility helper disconnected")
    }

    fun setNotificationListenerConnected(connected: Boolean) {
        _notificationListenerConnected.value = connected
        addLog(if (connected) "Notification reader connected" else "Notification reader disconnected")
    }

    fun setLatestScreenText(text: String) {
        _latestScreenText.value = text
    }

    fun pushNotification(item: CapturedNotification) {
        _capturedNotifications.update { current ->
            (listOf(item) + current).distinctBy { "${it.packageName}:${it.title}:${it.content}" }.take(25)
        }
    }

    fun pushPackageEvent(event: String) {
        _packageEvents.update { current -> (listOf(event) + current).take(15) }
        addLog(event)
    }

    fun addLog(entry: String) {
        _eventLog.update { current -> (listOf(entry) + current).take(30) }
    }
}

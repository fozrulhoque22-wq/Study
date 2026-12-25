package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AssistantMode
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "AssistantService"
private const val SERVICE_CHANNEL_ID = "studyflow_assistant_channel"
private const val NOTIFICATION_ID = 1042

class AssistantService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var batteryReceiver: BatteryReceiver? = null
    private var packageReceiver: PackageReceiver? = null
    private var currentMode: AssistantMode = AssistantMode.ONLINE
    private var wakePhrase: String = "hey aiko"
    private var sleepPhrase: String = "go offline"
    private var destroyed: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        TtsManager.ensureInitialized(this)
        registerDynamicBatteryReceiver()
        registerDynamicPackageReceiver()
        acquirePartialWakeLock()

        serviceScope.launch {
            val prefs = SettingsRepository(this@AssistantService).preferencesFlow.first()
            wakePhrase = prefs.wakePhrase
            sleepPhrase = prefs.sleepPhrase
            TtsManager.setSpeechRate(prefs.speechRate)
            TtsManager.setVoicePitch(prefs.voicePitch)
            TtsManager.setLocalePreference(prefs.voiceLocale)
            currentMode = if (prefs.onlineMode) AssistantMode.ONLINE else AssistantMode.OFFLINE
            AssistantStateBus.setAssistantMode(currentMode)
            updateNotification()
        }

        DeviceControlHelper.getBatteryStatus(this)
        AssistantStateBus.setServiceRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                TtsManager.speak(this, "Aiko standby par ja rahi hai. Take care!")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MODE -> {
                val next = if (currentMode == AssistantMode.ONLINE) {
                    AssistantMode.OFFLINE
                } else {
                    AssistantMode.ONLINE
                }
                switchMode(next, announce = true)
            }
            ACTION_SET_ONLINE -> switchMode(AssistantMode.ONLINE, announce = true)
            ACTION_SET_OFFLINE -> switchMode(AssistantMode.OFFLINE, announce = true)
            else -> {
                promoteToForeground()
                if (currentMode == AssistantMode.ONLINE) {
                    scheduleListenRestart(delayMs = 500L)
                }
            }
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        val hasAudio = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (hasAudio) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground with requested type", e)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                    )
                } catch (inner: Exception) {
                    Log.e(TAG, "Fallback specialUse startForeground failed", inner)
                }
            }
        }
    }

    private fun switchMode(target: AssistantMode, announce: Boolean) {
        currentMode = target
        AssistantStateBus.setAssistantMode(target)
        serviceScope.launch {
            SettingsRepository(this@AssistantService).setOnlineMode(target == AssistantMode.ONLINE)
        }
        updateNotification()
        if (target == AssistantMode.ONLINE) {
            if (announce) {
                TtsManager.speak(this, "Haan dost, Aiko online hai! Bolo kya help chahiye?")
            }
            scheduleListenRestart(delayMs = 900L)
        } else {
            stopListening()
            if (announce) {
                TtsManager.speak(this, "Offline standby mode active hai. Zaroorat ho toh bula lena.")
            }
        }
    }

    private fun scheduleListenRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartListeningRunnable)
        if (!destroyed) {
            mainHandler.postDelayed(restartListeningRunnable, delayMs)
        }
    }

    private val restartListeningRunnable = Runnable {
        if (!destroyed && currentMode == AssistantMode.ONLINE) {
            startVoiceListening()
        }
    }

    private fun startVoiceListening() {
        val hasAudio = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudio || !SpeechRecognizer.isRecognitionAvailable(this)) {
            AssistantStateBus.setListening(false)
            return
        }

        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(listener)
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            AssistantStateBus.setListening(true)
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.w(TAG, "SpeechRecognizer start failed", e)
            AssistantStateBus.setListening(false)
        }
    }

    private fun stopListening() {
        mainHandler.removeCallbacks(restartListeningRunnable)
        AssistantStateBus.setListening(false)
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            AssistantStateBus.setListening(true)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            // Normalize typical SpeechRecognizer rmsdB (-2..10) into 0f..1f for Aiko's wave rings
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            AssistantStateBus.setVoiceRms(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            AssistantStateBus.setListening(false)
        }

        override fun onError(error: Int) {
            AssistantStateBus.setListening(false)
            if (currentMode == AssistantMode.ONLINE && !destroyed) {
                scheduleListenRestart(delayMs = 1500L)
            }
        }

        override fun onResults(results: Bundle?) {
            AssistantStateBus.setListening(false)
            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                AssistantStateBus.setLastTranscript(spoken)
                handleVoiceCommand(spoken)
            }
            if (currentMode == AssistantMode.ONLINE && !destroyed) {
                scheduleListenRestart(delayMs = 1200L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleVoiceCommand(raw: String) {
        val lower = raw.lowercase()
        when {
            lower.contains(sleepPhrase) || lower.contains("sleep mode") || lower.contains("go offline") -> {
                switchMode(AssistantMode.OFFLINE, announce = true)
            }
            lower.contains(wakePhrase) || lower.contains("go online") || lower.contains("wake up") -> {
                switchMode(AssistantMode.ONLINE, announce = true)
            }
            lower.contains("battery") -> {
                val (percent, charging) = DeviceControlHelper.getBatteryStatus(this)
                val state = if (charging) "charge ho rahi hai" else "charging par nahi hai"
                TtsManager.speak(this, "Abhi battery $percent percent hai aur phone $state.")
            }
            lower.contains("open youtube") -> {
                DeviceControlHelper.launchYouTube(this)
                TtsManager.speak(this, "YouTube open kar diya!")
            }
            lower.contains("open chrome") -> {
                DeviceControlHelper.launchChrome(this)
                TtsManager.speak(this, "Chrome open kar diya!")
            }
            lower.startsWith("search ") -> {
                val query = raw.substringAfter(" ").trim()
                DeviceControlHelper.launchChrome(this, query)
                TtsManager.speak(this, "$query Chrome me search kar rahi hoon.")
            }
            lower.startsWith("open ") -> {
                val target = raw.removePrefix("open ").removePrefix("Open ").trim()
                val res = DeviceControlHelper.launchAppByName(this, target)
                TtsManager.speak(
                    this,
                    if (res.isSuccess) "$target open kar diya." else "$target app nahi mila.",
                )
            }
            lower.contains("read screen") || lower.contains("screen padho") -> {
                val text = StudyAccessibilityService.instance?.readScreenContent().orEmpty()
                if (text.isNotBlank()) {
                    TtsManager.speak(this, text.take(240))
                } else {
                    TtsManager.speak(this, "Accessibility service enable kijiye screen padhne ke liye.")
                }
            }
            lower.contains("scroll down") -> {
                StudyAccessibilityService.instance?.performScroll(forward = true)
            }
            lower.contains("scroll up") -> {
                StudyAccessibilityService.instance?.performScroll(forward = false)
            }
            lower.contains("answer call") -> {
                DeviceControlHelper.answerIncomingCall(this)
            }
            lower.contains("end call") || lower.contains("cut call") || lower.contains("decline call") -> {
                DeviceControlHelper.declineIncomingCall(this)
            }
            lower.contains("read notifications") -> {
                val top = AssistantStateBus.capturedNotifications.value.firstOrNull()
                if (top != null) {
                    TtsManager.speak(this, "${top.appName}: ${top.title}. ${top.content.take(160)}")
                } else {
                    TtsManager.speak(this, "Abhi koi nayi notification nahi hai.")
                }
            }
        }
    }

    private fun registerDynamicBatteryReceiver() {
        if (batteryReceiver != null) return
        val receiver = BatteryReceiver()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        batteryReceiver = receiver
    }

    private fun registerDynamicPackageReceiver() {
        if (packageReceiver != null) return
        val receiver = PackageReceiver()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        packageReceiver = receiver
    }

    private fun acquirePartialWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AikoCompanion::WakeLock")
                .apply {
                    setReferenceCounted(false)
                    acquire(10 * 60 * 1000L)
                }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquisition skipped", e)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(SERVICE_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SERVICE_CHANNEL_ID,
                    getString(R.string.notification_channel_assistant),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps Aiko Companion active for wake/sleep, TTS, and alerts"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AssistantService::class.java).apply { action = ACTION_TOGGLE_MODE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AssistantService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusText = if (currentMode == AssistantMode.ONLINE) {
            getString(R.string.assistant_notification_online)
        } else {
            getString(R.string.assistant_notification_offline)
        }

        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.assistant_notification_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_toggle_mode), toggleIntent)
            .addAction(0, getString(R.string.action_stop_service), stopIntent)
            .build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        destroyed = true
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        batteryReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        batteryReceiver = null
        packageReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        packageReceiver = null
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        serviceScope.cancel()
        AssistantStateBus.setServiceRunning(false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.ASSISTANT_START"
        const val ACTION_STOP = "com.example.action.ASSISTANT_STOP"
        const val ACTION_TOGGLE_MODE = "com.example.action.ASSISTANT_TOGGLE_MODE"
        const val ACTION_SET_ONLINE = "com.example.action.ASSISTANT_SET_ONLINE"
        const val ACTION_SET_OFFLINE = "com.example.action.ASSISTANT_SET_OFFLINE"

        fun start(context: Context) {
            val intent = Intent(context, AssistantService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AssistantService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun setMode(context: Context, mode: AssistantMode) {
            val intent = Intent(context, AssistantService::class.java).apply {
                action = if (mode == AssistantMode.ONLINE) ACTION_SET_ONLINE else ACTION_SET_OFFLINE
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

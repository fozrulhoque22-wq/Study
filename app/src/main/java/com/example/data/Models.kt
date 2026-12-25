package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    URGENT("Urgent");

    companion object {
        fun fromRaw(raw: String): TaskPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class PlanType(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly");

    companion object {
        fun fromRaw(raw: String): PlanType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DAILY
    }
}

enum class ChatMode(val label: String) {
    STUDY("Study"),
    CODING("Coding"),
    VOICE("Voice");

    companion object {
        fun fromRaw(raw: String): ChatMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STUDY
    }
}

enum class AssistantMode(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
}

enum class TimerPreset(val label: String, val focusMinutes: Int, val breakMinutes: Int) {
    POMODORO("Pomodoro 25/5", 25, 5),
    DEEP("Deep Work 50/10", 50, 10),
    SPRINT("Quick Sprint 15/3", 15, 3),
    CUSTOM("Custom", 35, 5),
}

enum class CompanionPersona(
    val label: String,
    val tagline: String,
    val instruction: String,
) {
    CARING(
        label = "Caring",
        tagline = "Warm, supportive & gentle",
        instruction = "Speak like Aiko, a warm, caring, empathetic anime companion who gently checks on the user's energy, celebrates small wins, and uses natural affectionate Hinglish phrasing.",
    ),
    SENSEI(
        label = "Study Sensei",
        tagline = "Structured, sharp & motivating",
        instruction = "Speak like Aiko Sensei, an encouraging yet focused study mentor who breaks tough concepts into crisp steps, mnemonics, and quick active-recall checks.",
    ),
    CHEERFUL(
        label = "Cheerful",
        tagline = "Playful, upbeat & energetic",
        instruction = "Speak like cheerful Aiko, a bright upbeat best friend who keeps study and coding sessions fun, light, and full of positive momentum.",
    ),
    CALM(
        label = "Calm",
        tagline = "Peaceful, mindful & soothing",
        instruction = "Speak like calm Aiko, a soft-spoken mindful companion who keeps stress low, breathes gently between topics, and uses concise soothing replies.",
    );

    companion object {
        fun fromRaw(raw: String): CompanionPersona =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CARING
    }
}

enum class CompanionMood(val label: String) {
    IDLE("Idle • Ready"),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking..."),
    OFFLINE("Standby"),
}

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "General",
    val notes: String? = null,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val dueDateLabel: String? = null,
    val estimatedMinutes: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val priorityEnum: TaskPriority get() = TaskPriority.fromRaw(priority)
}

@Keep
@IgnoreExtraProperties
data class StudyPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subjects: String = "",
    val examDate: String = "",
    val dailyHours: Double = 4.0,
    val scheduleSummary: String = "",
    val planType: String = PlanType.DAILY.name,
    val items: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val planTypeEnum: PlanType get() = PlanType.fromRaw(planType)
}

@Keep
@IgnoreExtraProperties
data class StudyAlarm(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "Study Session",
    val hour: Long = 7L,
    val minute: Long = 0L,
    val enabled: Boolean = true,
    val triggerAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val mode: String = ChatMode.STUDY.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val modeEnum: ChatMode get() = ChatMode.fromRaw(mode)
}

data class CapturedNotification(
    val id: String,
    val appName: String,
    val packageName: String,
    val title: String,
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class AssistantPreferences(
    val onlineMode: Boolean = true,
    val ttsEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val voicePitch: Float = 1.08f,
    val voiceLocale: String = "hi-IN",
    val batteryAnnouncerEnabled: Boolean = true,
    val callerAnnouncerEnabled: Boolean = true,
    val notificationReaderEnabled: Boolean = false,
    val packageAlertsEnabled: Boolean = true,
    val wakePhrase: String = "hey aiko",
    val sleepPhrase: String = "go offline",
    val preferredModel: String = "gemini-4-hydrogen",
    val companionName: String = "Aiko",
    val userNickname: String = "Dost",
    val persona: String = CompanionPersona.CARING.name,
    val customPersonaNote: String = "",
) {
    val personaEnum: CompanionPersona get() = CompanionPersona.fromRaw(persona)
}

data class TimerUiState(
    val preset: TimerPreset = TimerPreset.POMODORO,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val running: Boolean = false,
    val onBreak: Boolean = false,
    val completedSessions: Int = 0,
    val customFocusMinutes: Int = 35,
)

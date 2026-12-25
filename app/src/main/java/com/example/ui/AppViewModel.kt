package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AssistantPreferences
import com.example.data.ChatMessage
import com.example.data.ChatMode
import com.example.data.CompanionPersona
import com.example.data.GeminiRepository
import com.example.data.GeneratedStudyPlan
import com.example.data.PlanType
import com.example.data.SettingsRepository
import com.example.data.StudyAlarm
import com.example.data.StudyPlan
import com.example.data.StudyRepository
import com.example.data.StudyTask
import com.example.data.TaskPriority
import com.example.data.TimerPreset
import com.example.data.TimerUiState
import com.example.data.UiState
import com.example.service.AssistantStateBus
import com.example.service.StudyAccessibilityService
import com.example.service.TtsManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AppViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

class AppViewModel(
    private val studyRepository: StudyRepository,
    private val settingsRepository: SettingsRepository,
    private val geminiRepository: GeminiRepository,
    private val currentUserId: String,
) : ViewModel() {

    // --- Real-time Firestore Streams with two-tier CancellationException unwrapping ---
    val tasksState: StateFlow<UiState<List<StudyTask>>> = studyRepository.observeTasks(currentUserId)
        .map<List<StudyTask>, UiState<List<StudyTask>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError("tasks", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val plansState: StateFlow<UiState<List<StudyPlan>>> = studyRepository.observeStudyPlans(currentUserId)
        .map<List<StudyPlan>, UiState<List<StudyPlan>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError("studyPlans", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val alarmsState: StateFlow<UiState<List<StudyAlarm>>> = studyRepository.observeAlarms(currentUserId)
        .map<List<StudyAlarm>, UiState<List<StudyAlarm>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError("alarms", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val chatState: StateFlow<UiState<List<ChatMessage>>> = studyRepository.observeChatMessages(currentUserId)
        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
        .catch { error -> emit(unwrapFirestoreError("chatMessages", error)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val preferences: StateFlow<AssistantPreferences> = settingsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AssistantPreferences())

    // --- AI Plan Generation State ---
    private val _planGenerationState = MutableStateFlow<UiState<GeneratedStudyPlan?>>(UiState.Success(null))
    val planGenerationState: StateFlow<UiState<GeneratedStudyPlan?>> = _planGenerationState.asStateFlow()

    // --- AI Chat Streaming State ---
    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    // --- Transient User Banner / Error Message ---
    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    // --- Pomodoro / Focus Timer State ---
    private val _timerState = MutableStateFlow(TimerUiState())
    val timerState: StateFlow<TimerUiState> = _timerState.asStateFlow()
    private var timerJob: Job? = null

    private fun unwrapFirestoreError(label: String, error: Throwable): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error observing $label", root)
        return UiState.Error(root.localizedMessage ?: "Failed to load $label.")
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearChatError() {
        _chatError.value = null
    }

    // --- Task Actions ---
    fun addTask(
        title: String,
        subject: String,
        notes: String?,
        priority: TaskPriority,
        dueDateLabel: String?,
        estimatedMinutes: Int,
    ) {
        viewModelScope.launch {
            studyRepository.addTask(
                userId = currentUserId,
                title = title,
                subject = subject,
                notes = notes,
                priority = priority,
                dueDateLabel = dueDateLabel,
                estimatedMinutes = estimatedMinutes,
            ).onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not add task." }
                .onSuccess { _feedbackMessage.value = "Task added" }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        subject: String,
        notes: String?,
        priority: TaskPriority,
        dueDateLabel: String?,
        estimatedMinutes: Int,
        completed: Boolean,
    ) {
        viewModelScope.launch {
            studyRepository.updateTask(
                userId = currentUserId,
                taskId = taskId,
                title = title,
                subject = subject,
                notes = notes,
                priority = priority,
                dueDateLabel = dueDateLabel,
                estimatedMinutes = estimatedMinutes,
                completed = completed,
            ).onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update task." }
                .onSuccess { _feedbackMessage.value = "Task updated" }
        }
    }

    fun toggleTaskCompleted(task: StudyTask) {
        viewModelScope.launch {
            studyRepository.toggleTaskCompleted(currentUserId, task.id, !task.completed)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to update task." }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            studyRepository.deleteTask(currentUserId, taskId)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to delete task." }
        }
    }

    // --- AI Study Plan Generator ---
    fun generateAndSaveStudyPlan(
        subjects: String,
        examDate: String,
        dailyHours: Double,
        planType: PlanType,
    ) {
        if (subjects.isBlank() || examDate.isBlank()) {
            _planGenerationState.value = UiState.Error("Enter subjects and your target exam date.")
            return
        }
        viewModelScope.launch {
            _planGenerationState.value = UiState.Loading
            AssistantStateBus.setThinking(true)
            try {
                val model = preferences.value.preferredModel
                val plan = geminiRepository.generateStudyPlan(
                    subjects = subjects.trim(),
                    examDate = examDate.trim(),
                    dailyHours = dailyHours,
                    planType = planType,
                    preferredModel = model,
                )
                studyRepository.saveStudyPlan(
                    userId = currentUserId,
                    title = plan.title,
                    subjects = subjects.trim(),
                    examDate = examDate.trim(),
                    dailyHours = dailyHours,
                    scheduleSummary = plan.summary,
                    planType = planType,
                    items = plan.blocks,
                ).onFailure {
                    _feedbackMessage.value = "Generated plan but could not sync: ${it.localizedMessage}"
                }
                _planGenerationState.value = UiState.Success(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Study plan generation timed out", e)
                _planGenerationState.value = UiState.Error("Plan generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study plan generation failed", e)
                _planGenerationState.value = UiState.Error(e.localizedMessage ?: "Failed to generate study plan.")
            } finally {
                AssistantStateBus.setThinking(false)
            }
        }
    }

    fun deleteStudyPlan(planId: String) {
        viewModelScope.launch {
            studyRepository.deleteStudyPlan(currentUserId, planId)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not delete plan." }
        }
    }

    // --- AI Chat & Coding Assistant ---
    fun sendChatMessage(
        prompt: String,
        mode: ChatMode,
        includeScreenContext: Boolean = false,
        onSpeakReply: ((String) -> Unit)? = null,
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _isChatSending.value) return
        val history = (chatState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _isChatSending.value = true
            _chatError.value = null
            _streamingReply.value = ""
            AssistantStateBus.setThinking(true)

            studyRepository.addChatMessage(currentUserId, "user", clean, mode)
                .onFailure { Log.w(TAG, "Failed to persist user chat message", it) }

            try {
                val screenContext = if (includeScreenContext) {
                    StudyAccessibilityService.instance?.readScreenContent()
                        ?.ifBlank { AssistantStateBus.latestScreenText.value }
                } else {
                    null
                }
                val reply = geminiRepository.streamChatReply(
                    history = history,
                    userMessage = clean,
                    mode = mode,
                    prefs = preferences.value,
                    screenContext = screenContext,
                    onPartial = { partial -> _streamingReply.value = partial },
                )
                studyRepository.addChatMessage(currentUserId, "model", reply, mode)
                    .onFailure { Log.w(TAG, "Failed to persist assistant message", it) }

                if (mode == ChatMode.VOICE && preferences.value.ttsEnabled && onSpeakReply != null) {
                    onSpeakReply(reply)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _chatError.value = "AI response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _chatError.value = e.localizedMessage ?: "Could not get AI response."
            } finally {
                AssistantStateBus.setThinking(false)
                _streamingReply.value = null
                _isChatSending.value = false
            }
        }
    }

    fun clearChatHistory() {
        val messages = (chatState.value as? UiState.Success)?.data.orEmpty()
        if (messages.isEmpty()) return
        viewModelScope.launch {
            studyRepository.clearChatHistory(currentUserId, messages)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not clear chat." }
        }
    }

    // --- Study Alarms ---
    fun addAlarm(label: String, hour: Int, minute: Int, triggerAtMillis: Long, onScheduled: (String) -> Unit) {
        viewModelScope.launch {
            studyRepository.addAlarm(currentUserId, label, hour, minute, triggerAtMillis)
                .onSuccess { alarmId ->
                    onScheduled(alarmId)
                    _feedbackMessage.value = "Alarm scheduled"
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not save alarm." }
        }
    }

    fun toggleAlarm(alarm: StudyAlarm, enabled: Boolean, nextTriggerMillis: Long) {
        viewModelScope.launch {
            studyRepository.setAlarmEnabled(currentUserId, alarm.id, enabled, nextTriggerMillis)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update alarm." }
        }
    }

    fun deleteAlarm(alarmId: String) {
        viewModelScope.launch {
            studyRepository.deleteAlarm(currentUserId, alarmId)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not delete alarm." }
        }
    }

    // --- Preferences ---
    fun setOnlineMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOnlineMode(enabled) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTtsEnabled(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        TtsManager.setSpeechRate(rate)
        viewModelScope.launch { settingsRepository.setSpeechRate(rate) }
    }

    fun setVoicePitch(pitch: Float) {
        TtsManager.setVoicePitch(pitch)
        viewModelScope.launch { settingsRepository.setVoicePitch(pitch) }
    }

    fun setVoiceLocale(localeTag: String) {
        TtsManager.setLocalePreference(localeTag)
        viewModelScope.launch { settingsRepository.setVoiceLocale(localeTag) }
    }

    fun setBatteryAnnouncerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBatteryAnnouncerEnabled(enabled) }
    }

    fun setCallerAnnouncerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCallerAnnouncerEnabled(enabled) }
    }

    fun setNotificationReaderEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationReaderEnabled(enabled) }
    }

    fun setPackageAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPackageAlertsEnabled(enabled) }
    }

    fun setPreferredModel(modelName: String) {
        viewModelScope.launch { settingsRepository.setPreferredModel(modelName) }
    }

    fun setWakeSleepPhrases(wake: String, sleep: String) {
        viewModelScope.launch {
            settingsRepository.setWakeSleepPhrases(wake, sleep)
            _feedbackMessage.value = "Wake & sleep phrases saved"
        }
    }

    fun setPersonaProfile(
        companionName: String,
        userNickname: String,
        persona: CompanionPersona,
        customNote: String,
    ) {
        viewModelScope.launch {
            settingsRepository.setPersonaProfile(companionName, userNickname, persona, customNote)
            _feedbackMessage.value = "${companionName.ifBlank { "Aiko" }} persona updated"
        }
    }

    // --- Pomodoro / Focus Timer ---
    fun selectPreset(preset: TimerPreset) {
        timerJob?.cancel()
        val mins = if (preset == TimerPreset.CUSTOM) _timerState.value.customFocusMinutes else preset.focusMinutes
        _timerState.update {
            it.copy(
                preset = preset,
                totalSeconds = mins * 60,
                remainingSeconds = mins * 60,
                running = false,
                onBreak = false,
            )
        }
    }

    fun setCustomMinutes(minutes: Int) {
        val safe = minutes.coerceIn(5, 120)
        timerJob?.cancel()
        _timerState.update {
            it.copy(
                preset = TimerPreset.CUSTOM,
                customFocusMinutes = safe,
                totalSeconds = safe * 60,
                remainingSeconds = safe * 60,
                running = false,
                onBreak = false,
            )
        }
    }

    fun toggleTimerRunning(onPhaseCompleted: (String) -> Unit) {
        val current = _timerState.value
        if (current.running) {
            timerJob?.cancel()
            _timerState.update { it.copy(running = false) }
            return
        }
        _timerState.update { it.copy(running = true) }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_timerState.value.running && _timerState.value.remainingSeconds > 0) {
                delay(1_000L)
                _timerState.update { state ->
                    if (state.remainingSeconds > 0) state.copy(remainingSeconds = state.remainingSeconds - 1)
                    else state
                }
            }
            val ended = _timerState.value
            if (ended.running && ended.remainingSeconds == 0) {
                val nextOnBreak = !ended.onBreak
                val nextMinutes = if (nextOnBreak) ended.preset.breakMinutes else {
                    if (ended.preset == TimerPreset.CUSTOM) ended.customFocusMinutes else ended.preset.focusMinutes
                }
                val newCompleted = if (!ended.onBreak) ended.completedSessions + 1 else ended.completedSessions
                _timerState.value = ended.copy(
                    running = false,
                    onBreak = nextOnBreak,
                    totalSeconds = nextMinutes * 60,
                    remainingSeconds = nextMinutes * 60,
                    completedSessions = newCompleted,
                )
                onPhaseCompleted(
                    if (nextOnBreak) {
                        "Shabaash! Focus session complete ho gaya. Ab $nextMinutes minute ka break lo."
                    } else {
                        "Break khatam! Chalo next focus session start karte hain."
                    },
                )
            }
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        val state = _timerState.value
        val mins = if (state.onBreak) state.preset.breakMinutes else {
            if (state.preset == TimerPreset.CUSTOM) state.customFocusMinutes else state.preset.focusMinutes
        }
        _timerState.update {
            it.copy(
                totalSeconds = mins * 60,
                remainingSeconds = mins * 60,
                running = false,
            )
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}

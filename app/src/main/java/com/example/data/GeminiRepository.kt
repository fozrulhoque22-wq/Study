package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedStudyPlan(
    val title: String,
    val summary: String,
    val blocks: List<String>,
)

class GeminiRepository {

    private val studyPlanSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise title for the study schedule"),
            "summary" to Schema.string(description = "1-2 sentence strategy overview"),
            "blocks" to Schema.array(
                items = Schema.string(),
                description = "Up to 20 ordered study blocks formatted as 'Day/Slot • Time | Subject — Focus topic (Duration)'",
            ),
        ),
    )

    private fun planConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = studyPlanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = planConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = planConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = chatConfig(level),
            systemInstruction = content { text(systemPrompt) },
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStudyPlan(
        subjects: String,
        examDate: String,
        dailyHours: Double,
        planType: PlanType,
        preferredModel: String,
    ): GeneratedStudyPlan {
        val prompt = """
            Build a realistic, high-retention ${planType.label.lowercase()} study schedule.
            Subjects: $subjects
            Target Exam Date: $examDate
            Available Study Hours Per Day: $dailyHours
            Requirements:
            - Include focused blocks, short Pomodoro breaks, and active recall revision.
            - Format each block concisely like: "Day 1 • 09:00–10:30 | Physics — Electrostatics numericals (90m)".
            - Keep blocks count between 5 and ${if (planType == PlanType.DAILY) 8 else 18}.
        """.trimIndent()

        val primary = if (preferredModel == "gemini-3.5-flash-lite") fallbackPlanModel else primaryPlanModel
        val jsonString = runWithFallback(primary, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("Gemini returned an empty study plan. Please try again.")
        }

        val json = JSONObject(jsonString)
        val title = json.optString("title", "${planType.label} Study Flow")
        val summary = json.optString("summary", "Balanced focus schedule with active recall and breaks.")
        val blocksArray = json.optJSONArray("blocks")
        val blocks = buildList {
            if (blocksArray != null) {
                for (i in 0 until blocksArray.length()) {
                    val item = blocksArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        if (blocks.isEmpty()) {
            error("Could not parse schedule blocks from response.")
        }
        return GeneratedStudyPlan(title = title, summary = summary, blocks = blocks)
    }

    suspend fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        mode: ChatMode,
        prefs: AssistantPreferences,
        screenContext: String? = null,
        onPartial: (String) -> Unit,
    ): String {
        val personaBlock = buildString {
            append("Your name is ${prefs.companionName}. Address the user warmly as ${prefs.userNickname}. ")
            append(prefs.personaEnum.instruction)
            if (prefs.customPersonaNote.isNotBlank()) {
                append(" Additional persona guidance: ${prefs.customPersonaNote}")
            }
        }
        val systemPrompt = when (mode) {
            ChatMode.STUDY ->
                "$personaBlock Act as a supportive study companion and planner. Explain concepts clearly with bullets, quick checks, and warm Hinglish phrasing when helpful."
            ChatMode.CODING ->
                "$personaBlock Act as an idea-to-code engineering partner. Turn ideas into clean, complete, runnable code inside fenced markdown blocks (e.g. ```kotlin ... ```), with brief architecture notes and concise explanations."
            ChatMode.VOICE ->
                "$personaBlock Speak naturally in concise Hinglish (Roman Hindi + English mix) suitable for Text-to-Speech output. Reply in 1-3 short warm spoken sentences with zero markdown symbols."
        }

        val primaryName = if (prefs.preferredModel == "gemini-3.5-flash-lite") "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
        val primaryLevel = if (primaryName == "gemini-3.5-flash-lite") ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        val primary = createChatModel(primaryName, primaryLevel, systemPrompt)
        val fallback = createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        val formattedHistory: List<Content> = history.takeLast(12).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.text)
            }
        }

        val fullPrompt = if (!screenContext.isNullOrBlank()) {
            "Current device screen context:\n${screenContext.take(1200)}\n\nUser request: $userMessage"
        } else {
            userMessage
        }

        val reply = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = formattedHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartial(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (reply.isBlank()) {
            error("Model returned an empty response.")
        }
        return reply
    }
}

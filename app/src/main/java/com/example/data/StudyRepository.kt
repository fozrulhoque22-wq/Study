package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireAuthorizedUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: error("Please sign in with Google to save your data.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user write." }
        return uid
    }

    // --- Real-Time Streams ---
    fun observeTasks(userId: String): Flow<List<StudyTask>> {
        val path = "users/$userId/tasks"
        return db.collection("users").document(userId).collection("tasks")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(StudyTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(error, userId, path)
                throw error
            }
    }

    fun observeStudyPlans(userId: String): Flow<List<StudyPlan>> {
        val path = "users/$userId/studyPlans"
        return db.collection("users").document(userId).collection("studyPlans")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(StudyPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(error, userId, path)
                throw error
            }
    }

    fun observeAlarms(userId: String): Flow<List<StudyAlarm>> {
        val path = "users/$userId/alarms"
        return db.collection("users").document(userId).collection("alarms")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(StudyAlarm::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(error, userId, path)
                throw error
            }
    }

    fun observeChatMessages(userId: String): Flow<List<ChatMessage>> {
        val path = "users/$userId/chatMessages"
        return db.collection("users").document(userId).collection("chatMessages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(error, userId, path)
                throw error
            }
    }

    private fun logStreamErrorIfActive(error: Throwable, userId: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    // --- Task CRUD ---
    suspend fun addTask(
        userId: String,
        title: String,
        subject: String,
        notes: String?,
        priority: TaskPriority,
        dueDateLabel: String?,
        estimatedMinutes: Int,
    ): Result<Unit> {
        var path = "users/$userId/tasks"
        return try {
            val uid = requireAuthorizedUid(userId)
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
            val cleanSubject = subject.trim().ifEmpty { "General" }.take(80)
            val cleanMinutes = estimatedMinutes.coerceIn(5, 600)
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to cleanTitle,
                "subject" to cleanSubject,
                "priority" to priority.name,
                "completed" to false,
                "estimatedMinutes" to cleanMinutes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            notes?.trim()?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it.take(1000) }
            dueDateLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { payload["dueDateLabel"] = it.take(40) }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        userId: String,
        taskId: String,
        title: String,
        subject: String,
        notes: String?,
        priority: TaskPriority,
        dueDateLabel: String?,
        estimatedMinutes: Int,
        completed: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(taskId.isNotBlank()) { "Task ID is required." }
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
            val updateMap = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "subject" to subject.trim().ifEmpty { "General" }.take(80),
                "priority" to priority.name,
                "completed" to completed,
                "estimatedMinutes" to estimatedMinutes.coerceIn(5, 600),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            notes?.trim()?.takeIf { it.isNotEmpty() }?.let { updateMap["notes"] = it.take(1000) }
            dueDateLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { updateMap["dueDateLabel"] = it.take(40) }
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(updateMap)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(taskId.isNotBlank()) { "Task ID is required." }
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Study Plan CRUD ---
    suspend fun saveStudyPlan(
        userId: String,
        title: String,
        subjects: String,
        examDate: String,
        dailyHours: Double,
        scheduleSummary: String,
        planType: PlanType,
        items: List<String>,
    ): Result<Unit> {
        var path = "users/$userId/studyPlans"
        return try {
            val uid = requireAuthorizedUid(userId)
            val docRef = db.collection("users").document(uid).collection("studyPlans").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Study Plan" }.take(160),
                "subjects" to subjects.trim().ifEmpty { "General Studies" }.take(500),
                "examDate" to examDate.trim().ifEmpty { "Upcoming" }.take(40),
                "dailyHours" to dailyHours.coerceIn(0.5, 16.0),
                "scheduleSummary" to scheduleSummary.trim().ifEmpty { "AI-generated schedule" }.take(600),
                "planType" to planType.name,
                "items" to items.take(40).map { it.take(300) },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyPlan(userId: String, planId: String): Result<Unit> {
        val path = "users/$userId/studyPlans/$planId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(planId.isNotBlank())
            db.collection("users").document(uid).collection("studyPlans").document(planId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Alarms CRUD ---
    suspend fun addAlarm(
        userId: String,
        label: String,
        hour: Int,
        minute: Int,
        triggerAtMillis: Long,
    ): Result<String> {
        var path = "users/$userId/alarms"
        return try {
            val uid = requireAuthorizedUid(userId)
            val docRef = db.collection("users").document(uid).collection("alarms").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "label" to label.trim().ifEmpty { "Study Alarm" }.take(100),
                "hour" to hour.coerceIn(0, 23),
                "minute" to minute.coerceIn(0, 59),
                "enabled" to true,
                "triggerAtMillis" to triggerAtMillis.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setAlarmEnabled(
        userId: String,
        alarmId: String,
        enabled: Boolean,
        triggerAtMillis: Long,
    ): Result<Unit> {
        val path = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(alarmId.isNotBlank())
            db.collection("users").document(uid).collection("alarms").document(alarmId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "triggerAtMillis" to triggerAtMillis.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(userId: String, alarmId: String): Result<Unit> {
        val path = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireAuthorizedUid(userId)
            require(alarmId.isNotBlank())
            db.collection("users").document(uid).collection("alarms").document(alarmId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Chat Messages ---
    suspend fun addChatMessage(
        userId: String,
        role: String,
        text: String,
        mode: ChatMode,
    ): Result<Unit> {
        var path = "users/$userId/chatMessages"
        return try {
            val uid = requireAuthorizedUid(userId)
            val safeRole = if (role == "model") "model" else "user"
            val cleanText = text.trim().take(12000)
            require(cleanText.isNotEmpty()) { "Message text cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("chatMessages").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to safeRole,
                "text" to cleanText,
                "mode" to mode.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(userId: String, messages: List<ChatMessage>): Result<Unit> {
        return try {
            val uid = requireAuthorizedUid(userId)
            val batch = db.batch()
            val col = db.collection("users").document(uid).collection("chatMessages")
            messages.filter { it.id.isNotBlank() }.forEach { msg ->
                batch.delete(col.document(msg.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId/chatMessages")
            Result.failure(e)
        }
    }
}

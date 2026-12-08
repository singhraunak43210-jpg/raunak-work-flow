package com.example.data

import android.content.Context
import com.example.R
import com.example.model.DailyHabit
import com.example.model.DailyTask
import com.example.model.DateKeyUtils
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.example.model.TimeBlock
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DayFlowRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user write." }
        return uid
    }

    fun observeTasks(userId: String): Flow<List<DailyTask>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/tasks"
        emitAll(
            db.collection("users").document(uid).collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHabits(userId: String): Flow<List<DailyHabit>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/habits"
        emitAll(
            db.collection("users").document(uid).collection("habits")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DailyHabit::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addTask(
        userId: String,
        title: String,
        notes: String,
        dateKey: String,
        priority: TaskPriority,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ): Result<Unit> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            val cleanNotes = notes.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 160) {
                "Task title must be between 1 and 160 characters."
            }
            require(cleanNotes.length <= 500) {
                "Notes cannot exceed 500 characters."
            }
            require(DATE_KEY_REGEX.matches(dateKey)) {
                "Invalid date format."
            }
            val boundedMinutes = estimatedMinutes.coerceIn(5, 480).toLong()

            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "notes" to cleanNotes.ifBlank { null },
                "dateKey" to dateKey,
                "completed" to false,
                "priority" to priority.name,
                "timeBlock" to timeBlock.name,
                "category" to category.name,
                "estimatedMinutes" to boundedMinutes,
                "focusMinutesSpent" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTaskDetails(
        userId: String,
        taskId: String,
        title: String,
        notes: String,
        dateKey: String,
        priority: TaskPriority,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val cleanTitle = title.trim()
            val cleanNotes = notes.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 160) {
                "Task title must be between 1 and 160 characters."
            }
            require(cleanNotes.length <= 500) {
                "Notes cannot exceed 500 characters."
            }
            require(DATE_KEY_REGEX.matches(dateKey)) {
                "Invalid date format."
            }
            val boundedMinutes = estimatedMinutes.coerceIn(5, 480).toLong()

            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "notes" to cleanNotes,
                    "dateKey" to dateKey,
                    "priority" to priority.name,
                    "timeBlock" to timeBlock.name,
                    "category" to category.name,
                    "estimatedMinutes" to boundedMinutes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompletion(
        userId: String,
        taskId: String,
        completed: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path

            val updates = mapOf(
                "completed" to completed,
                "completedAt" to if (completed) FieldValue.serverTimestamp() else FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logTaskFocusMinutes(
        userId: String,
        taskId: String,
        newTotalFocusMinutes: Long,
        markCompleted: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val boundedFocus = newTotalFocusMinutes.coerceIn(0L, 1440L)
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "focusMinutesSpent" to boundedFocus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (markCompleted) {
                updates["completed"] = true
                updates["completedAt"] = FieldValue.serverTimestamp()
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rolloverTasksToToday(
        userId: String,
        tasks: List<DailyTask>,
        todayKey: String = DateKeyUtils.todayDateKey()
    ): Result<Unit> {
        val path = "users/$userId/tasks"
        return try {
            val uid = requireUserId(userId)
            require(DATE_KEY_REGEX.matches(todayKey)) { "Invalid target date." }
            if (tasks.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            val colRef = db.collection("users").document(uid).collection("tasks")
            tasks.filter { it.id.isNotBlank() }.forEach { task ->
                batch.update(
                    colRef.document(task.id),
                    mapOf(
                        "dateKey" to todayKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addHabit(
        userId: String,
        title: String,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ): Result<Unit> {
        var docPath = "users/$userId/habits"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) {
                "Habit title must be between 1 and 120 characters."
            }
            val boundedMinutes = estimatedMinutes.coerceIn(5, 240).toLong()
            val docRef = db.collection("users").document(uid).collection("habits").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "timeBlock" to timeBlock.name,
                "category" to category.name,
                "estimatedMinutes" to boundedMinutes,
                "streakCount" to 0L,
                "lastCompletedDateKey" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleHabitToday(
        userId: String,
        habit: DailyHabit,
        todayKey: String = DateKeyUtils.todayDateKey(),
        yesterdayKey: String = DateKeyUtils.yesterdayDateKey(todayKey)
    ): Result<Unit> {
        var docPath = "users/$userId/habits/${habit.id}"
        return try {
            val uid = requireUserId(userId)
            require(habit.id.isNotBlank()) { "Habit ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("habits").document(habit.id)
            docPath = docRef.path

            val currentlyDoneToday = habit.lastCompletedDateKey == todayKey
            val (nextDateKey, nextStreak) = if (currentlyDoneToday) {
                val decremented = (habit.streakCount - 1L).coerceAtLeast(0L)
                val restoredDate = if (decremented > 0L) yesterdayKey else ""
                restoredDate to decremented
            } else {
                val continued = if (habit.lastCompletedDateKey == yesterdayKey) {
                    (habit.streakCount + 1L).coerceAtMost(10000L)
                } else {
                    1L
                }
                todayKey to continued
            }

            docRef.update(
                mapOf(
                    "lastCompletedDateKey" to nextDateKey,
                    "streakCount" to nextStreak,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateHabit(
        userId: String,
        habitId: String,
        title: String,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ): Result<Unit> {
        var docPath = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUserId(userId)
            require(habitId.isNotBlank()) { "Habit ID must not be blank." }
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) {
                "Habit title must be between 1 and 120 characters."
            }
            val boundedMinutes = estimatedMinutes.coerceIn(5, 240).toLong()
            val docRef = db.collection("users").document(uid).collection("habits").document(habitId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "timeBlock" to timeBlock.name,
                    "category" to category.name,
                    "estimatedMinutes" to boundedMinutes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHabit(userId: String, habitId: String): Result<Unit> {
        var docPath = "users/$userId/habits/$habitId"
        return try {
            val uid = requireUserId(userId)
            require(habitId.isNotBlank()) { "Habit ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("habits").document(habitId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val DATE_KEY_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    }
}

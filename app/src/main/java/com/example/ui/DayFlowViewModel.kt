package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DayFlowRepository
import com.example.model.DailyHabit
import com.example.model.DailyTask
import com.example.model.DateKeyUtils
import com.example.model.TaskCategory
import com.example.model.TaskPriority
import com.example.model.TimeBlock
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class FocusSessionState(
    val task: DailyTask,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean,
    val elapsedSecondsThisSession: Int = 0
)

class DayFlowViewModel(
    private val repository: DayFlowRepository,
    val currentUserId: String
) : ViewModel() {

    val tasksState: StateFlow<UiState<List<DailyTask>>> = repository.observeTasks(currentUserId)
        .map<List<DailyTask>, UiState<List<DailyTask>>> { tasks ->
            val sorted = tasks.sortedWith(
                compareBy<DailyTask> { it.completed }
                    .thenBy { it.timeBlockEnum.ordinal }
                    .thenBy { it.priorityEnum.ordinal }
                    .thenByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            )
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing tasks", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to sync your tasks"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val habitsState: StateFlow<UiState<List<DailyHabit>>> = repository.observeHabits(currentUserId)
        .map<List<DailyHabit>, UiState<List<DailyHabit>>> { habits ->
            val sorted = habits.sortedWith(
                compareBy<DailyHabit> { it.timeBlockEnum.ordinal }
                    .thenByDescending { it.streakCount }
                    .thenBy { it.title.lowercase() }
            )
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing habits", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to sync your habits"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _selectedDateKey = MutableStateFlow(DateKeyUtils.todayDateKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _selectedTimeBlock = MutableStateFlow<TimeBlock?>(null)
    val selectedTimeBlock: StateFlow<TimeBlock?> = _selectedTimeBlock.asStateFlow()

    private val _showCompleted = MutableStateFlow(true)
    val showCompleted: StateFlow<Boolean> = _showCompleted.asStateFlow()

    private val _focusSession = MutableStateFlow<FocusSessionState?>(null)
    val focusSession: StateFlow<FocusSessionState?> = _focusSession.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var timerJob: Job? = null

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun selectTimeBlock(timeBlock: TimeBlock?) {
        _selectedTimeBlock.value = if (_selectedTimeBlock.value == timeBlock) null else timeBlock
    }

    fun toggleShowCompleted() {
        _showCompleted.value = !_showCompleted.value
    }

    fun addTask(
        title: String,
        notes: String = "",
        dateKey: String = _selectedDateKey.value,
        priority: TaskPriority = TaskPriority.MEDIUM,
        timeBlock: TimeBlock = _selectedTimeBlock.value ?: TimeBlock.ANYTIME,
        category: TaskCategory = TaskCategory.PERSONAL,
        estimatedMinutes: Int = 25
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addTask(
                userId = currentUserId,
                title = title,
                notes = notes,
                dateKey = dateKey,
                priority = priority,
                timeBlock = timeBlock,
                category = category,
                estimatedMinutes = estimatedMinutes
            )
            _isSaving.value = false
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save task")
            }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        notes: String,
        dateKey: String,
        priority: TaskPriority,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateTaskDetails(
                userId = currentUserId,
                taskId = taskId,
                title = title,
                notes = notes,
                dateKey = dateKey,
                priority = priority,
                timeBlock = timeBlock,
                category = category,
                estimatedMinutes = estimatedMinutes
            )
            _isSaving.value = false
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update task")
            }
        }
    }

    fun toggleTaskCompleted(task: DailyTask) {
        viewModelScope.launch {
            val result = repository.toggleTaskCompletion(
                userId = currentUserId,
                taskId = task.id,
                completed = !task.completed
            )
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update task status")
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val result = repository.deleteTask(currentUserId, taskId)
            result.onSuccess {
                _snackbarEvents.tryEmit("Task deleted")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not delete task")
            }
        }
    }

    fun rolloverOverdueTasks(overdueTasks: List<DailyTask>) {
        if (overdueTasks.isEmpty()) return
        viewModelScope.launch {
            val today = DateKeyUtils.todayDateKey()
            val result = repository.rolloverTasksToToday(currentUserId, overdueTasks, today)
            result.onSuccess {
                _selectedDateKey.value = today
                _snackbarEvents.tryEmit("Moved ${overdueTasks.size} task(s) to Today")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not move overdue tasks")
            }
        }
    }

    fun addHabit(
        title: String,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addHabit(
                userId = currentUserId,
                title = title,
                timeBlock = timeBlock,
                category = category,
                estimatedMinutes = estimatedMinutes
            )
            _isSaving.value = false
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not create habit")
            }
        }
    }

    fun updateHabit(
        habitId: String,
        title: String,
        timeBlock: TimeBlock,
        category: TaskCategory,
        estimatedMinutes: Int
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateHabit(
                userId = currentUserId,
                habitId = habitId,
                title = title,
                timeBlock = timeBlock,
                category = category,
                estimatedMinutes = estimatedMinutes
            )
            _isSaving.value = false
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update habit")
            }
        }
    }

    fun toggleHabitToday(habit: DailyHabit) {
        viewModelScope.launch {
            val result = repository.toggleHabitToday(currentUserId, habit)
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not check in habit")
            }
        }
    }

    fun deleteHabit(habitId: String) {
        viewModelScope.launch {
            val result = repository.deleteHabit(currentUserId, habitId)
            result.onSuccess {
                _snackbarEvents.tryEmit("Habit removed")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not delete habit")
            }
        }
    }

    fun startFocusSession(task: DailyTask) {
        timerJob?.cancel()
        val durationSec = task.estimatedMinutes.toInt().coerceIn(5, 120) * 60
        _focusSession.value = FocusSessionState(
            task = task,
            totalSeconds = durationSec,
            remainingSeconds = durationSec,
            isRunning = true,
            elapsedSecondsThisSession = 0
        )
        launchTicker()
    }

    fun toggleFocusPause() {
        val current = _focusSession.value ?: return
        if (current.isRunning) {
            timerJob?.cancel()
            _focusSession.value = current.copy(isRunning = false)
        } else {
            _focusSession.value = current.copy(isRunning = true)
            launchTicker()
        }
    }

    fun extendFocusFiveMinutes() {
        _focusSession.update { state ->
            state?.copy(
                totalSeconds = state.totalSeconds + 300,
                remainingSeconds = state.remainingSeconds + 300
            )
        }
    }

    fun finishFocusSession(markTaskCompleted: Boolean) {
        val session = _focusSession.value ?: return
        timerJob?.cancel()
        _focusSession.value = null

        val loggedMinutes = ((session.elapsedSecondsThisSession + 59) / 60).coerceAtLeast(1)
        val newTotal = (session.task.focusMinutesSpent + loggedMinutes).coerceAtMost(1440L)

        viewModelScope.launch {
            val result = repository.logTaskFocusMinutes(
                userId = currentUserId,
                taskId = session.task.id,
                newTotalFocusMinutes = newTotal,
                markCompleted = markTaskCompleted
            )
            result.onSuccess {
                val msg = if (markTaskCompleted) {
                    "Completed \"${session.task.title}\" (+${loggedMinutes}m focus)"
                } else {
                    "Logged ${loggedMinutes}m focus on \"${session.task.title}\""
                }
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save focus progress")
            }
        }
    }

    fun dismissFocusSession() {
        timerJob?.cancel()
        _focusSession.value = null
    }

    private fun launchTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _focusSession.value ?: break
                if (!current.isRunning) break
                if (current.remainingSeconds <= 1) {
                    _focusSession.value = current.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        elapsedSecondsThisSession = current.elapsedSecondsThisSession + 1
                    )
                    break
                } else {
                    _focusSession.value = current.copy(
                        remainingSeconds = current.remainingSeconds - 1,
                        elapsedSecondsThisSession = current.elapsedSecondsThisSession + 1
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    private companion object {
        const val TAG = "DayFlowVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

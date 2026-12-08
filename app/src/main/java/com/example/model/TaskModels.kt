package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TimeBlock(val label: String) {
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    ANYTIME("Anytime");

    companion object {
        fun fromRaw(raw: String?): TimeBlock =
            entries.firstOrNull { it.name == raw } ?: ANYTIME
    }
}

enum class TaskCategory(val label: String) {
    WORK("Work"),
    PERSONAL("Personal"),
    HEALTH("Health"),
    LEARNING("Learning"),
    ERRANDS("Errands");

    companion object {
        fun fromRaw(raw: String?): TaskCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

@Keep
@IgnoreExtraProperties
data class DailyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val dateKey: String = DateKeyUtils.todayDateKey(),
    val completed: Boolean = false,
    val priority: String = TaskPriority.MEDIUM.name,
    val timeBlock: String = TimeBlock.ANYTIME.name,
    val category: String = TaskCategory.PERSONAL.name,
    val estimatedMinutes: Long = 25L,
    val focusMinutesSpent: Long = 0L,
    @ServerTimestamp val completedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: TaskPriority get() = TaskPriority.fromRaw(priority)
    val timeBlockEnum: TimeBlock get() = TimeBlock.fromRaw(timeBlock)
    val categoryEnum: TaskCategory get() = TaskCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class DailyHabit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val timeBlock: String = TimeBlock.MORNING.name,
    val category: String = TaskCategory.HEALTH.name,
    val estimatedMinutes: Long = 15L,
    val streakCount: Long = 0L,
    val lastCompletedDateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val timeBlockEnum: TimeBlock get() = TimeBlock.fromRaw(timeBlock)
    val categoryEnum: TaskCategory get() = TaskCategory.fromRaw(category)

    fun isCompletedOn(dateKey: String): Boolean = lastCompletedDateKey == dateKey
}

object DateKeyUtils {
    private val keyFormatter: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val shortDayFormatter: SimpleDateFormat
        get() = SimpleDateFormat("EEE", Locale.US)

    private val dayNumberFormatter: SimpleDateFormat
        get() = SimpleDateFormat("d", Locale.US)

    private val fullDisplayFormatter: SimpleDateFormat
        get() = SimpleDateFormat("EEEE, MMM d", Locale.US)

    fun todayDateKey(): String = keyFormatter.format(Calendar.getInstance().time)

    fun offsetDateKey(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return keyFormatter.format(cal.time)
    }

    fun yesterdayDateKey(referenceDateKey: String = todayDateKey()): String {
        val cal = parseToCalendar(referenceDateKey) ?: Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return keyFormatter.format(cal.time)
    }

    fun dateWindowKeys(): List<String> = (-1..5).map { offsetDateKey(it) }

    fun shortDayName(dateKey: String): String {
        val today = todayDateKey()
        if (dateKey == today) return "Today"
        val date = parseToCalendar(dateKey)?.time ?: return dateKey
        return shortDayFormatter.format(date)
    }

    fun dayNumber(dateKey: String): String {
        val date = parseToCalendar(dateKey)?.time ?: return ""
        return dayNumberFormatter.format(date)
    }

    fun friendlyHeader(dateKey: String): String {
        val today = todayDateKey()
        val tomorrow = offsetDateKey(1)
        val yesterday = offsetDateKey(-1)
        return when (dateKey) {
            today -> "Today"
            tomorrow -> "Tomorrow"
            yesterday -> "Yesterday"
            else -> {
                val date = parseToCalendar(dateKey)?.time ?: return dateKey
                fullDisplayFormatter.format(date)
            }
        }
    }

    fun fullFormattedDate(dateKey: String): String {
        val date = parseToCalendar(dateKey)?.time ?: return dateKey
        return fullDisplayFormatter.format(date)
    }

    private fun parseToCalendar(dateKey: String): Calendar? {
        return try {
            val date = keyFormatter.parse(dateKey) ?: return null
            Calendar.getInstance().apply { time = date }
        } catch (_: Exception) {
            null
        }
    }
}

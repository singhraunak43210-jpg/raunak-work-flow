package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DailyTask
import com.example.model.DateKeyUtils
import com.example.model.TimeBlock

@Composable
fun TodayScreen(
    tasksState: UiState<List<DailyTask>>,
    selectedDateKey: String,
    selectedTimeBlock: TimeBlock?,
    showCompleted: Boolean,
    onSelectDate: (String) -> Unit,
    onSelectTimeBlock: (TimeBlock?) -> Unit,
    onToggleShowCompleted: () -> Unit,
    onQuickAddTask: (String) -> Unit,
    onToggleTask: (DailyTask) -> Unit,
    onStartFocus: (DailyTask) -> Unit,
    onEditTask: (DailyTask) -> Unit,
    onRolloverOverdue: (List<DailyTask>) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayKey = remember { DateKeyUtils.todayDateKey() }
    val dateWindow = remember { DateKeyUtils.dateWindowKeys() }
    var quickInput by remember { mutableStateOf("") }

    when (tasksState) {
        UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier.fillMaxSize()
            ) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = tasksState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }

        is UiState.Success -> {
            val allTasks = tasksState.data
            val overdueTasks = remember(allTasks, todayKey) {
                allTasks.filter { !it.completed && it.dateKey < todayKey }
            }
            val openCountsByDate = remember(allTasks) {
                allTasks.filter { !it.completed }.groupingBy { it.dateKey }.eachCount()
            }
            val dayTasks = remember(allTasks, selectedDateKey) {
                allTasks.filter { it.dateKey == selectedDateKey }
            }
            val completedCount = remember(dayTasks) { dayTasks.count { it.completed } }
            val remainingMinutes = remember(dayTasks) {
                dayTasks.filter { !it.completed }.sumOf { it.estimatedMinutes.toInt() }
            }
            val filteredTasks = remember(dayTasks, selectedTimeBlock, showCompleted) {
                dayTasks.filter { task ->
                    (selectedTimeBlock == null || task.timeBlockEnum == selectedTimeBlock) &&
                        (showCompleted || !task.completed)
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier.fillMaxSize()
            ) {
                item(key = "progress_hero") {
                    DailyProgressHeroCard(
                        dateKey = selectedDateKey,
                        completedCount = completedCount,
                        totalCount = dayTasks.size,
                        remainingMinutes = remainingMinutes
                    )
                }

                if (overdueTasks.isNotEmpty()) {
                    item(key = "rollover_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${overdueTasks.size} unfinished from earlier",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Carry them into Today to stay on track",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = { onRolloverOverdue(overdueTasks) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("rollover_today_button")
                                ) {
                                    Text("Move")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "date_strip") {
                    DateStripSelector(
                        dateKeys = dateWindow,
                        selectedDateKey = selectedDateKey,
                        openCountsByDate = openCountsByDate,
                        onSelectDate = onSelectDate
                    )
                }

                item(key = "quick_capture") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = quickInput,
                            onValueChange = { if (it.length <= 160) quickInput = it },
                            placeholder = {
                                Text("Quick add for ${DateKeyUtils.friendlyHeader(selectedDateKey)}...")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (quickInput.isNotBlank()) {
                                        onQuickAddTask(quickInput)
                                        quickInput = ""
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_add_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = {
                                if (quickInput.isNotBlank()) {
                                    onQuickAddTask(quickInput)
                                    quickInput = ""
                                }
                            },
                            enabled = quickInput.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("quick_add_submit")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add quick task"
                            )
                        }
                    }
                }

                item(key = "filter_chips") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTimeBlock == null,
                                onClick = { onSelectTimeBlock(null) },
                                label = { Text("All") }
                            )
                        }
                        items(TimeBlock.entries) { block ->
                            FilterChip(
                                selected = selectedTimeBlock == block,
                                onClick = { onSelectTimeBlock(block) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = timeBlockIcon(block),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(block.label) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = !showCompleted,
                                onClick = onToggleShowCompleted,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (showCompleted) {
                                            Icons.Rounded.Visibility
                                        } else {
                                            Icons.Rounded.VisibilityOff
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (showCompleted) "Hide Done" else "Hidden Done") }
                            )
                        }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item(key = "empty_tasks") {
                        AnimatedVisibility(visible = true) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_empty_tasks),
                                        contentDescription = "Clear task list illustration",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = if (dayTasks.isEmpty()) {
                                            stringResource(R.string.empty_tasks_title)
                                        } else {
                                            "No matching tasks"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (dayTasks.isEmpty()) {
                                            stringResource(R.string.empty_tasks_subtitle)
                                        } else {
                                            "Try clearing a filter or showing completed tasks."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        TaskItemCard(
                            task = task,
                            onToggleComplete = { onToggleTask(task) },
                            onStartFocus = { onStartFocus(task) },
                            onEdit = { onEditTask(task) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

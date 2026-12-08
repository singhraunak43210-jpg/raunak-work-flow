package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.DayFlowRepository
import com.example.model.DailyHabit
import com.example.model.DailyTask
import com.example.model.DateKeyUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class DayFlowTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TODAY(R.string.nav_today, Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle),
    HABITS(R.string.nav_habits, Icons.Rounded.Repeat, Icons.Outlined.Repeat),
    INSIGHTS(R.string.nav_insights, Icons.Rounded.BarChart, Icons.Outlined.BarChart)
}

@Composable
fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            DayFlowMainShell(
                currentUser = user,
                currentUserId = user.uid
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayFlowMainShell(
    currentUser: FirebaseUser,
    currentUserId: String
) {
    val viewModel: DayFlowViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                DayFlowViewModel(DayFlowRepository(db), currentUserId)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val habitsState by viewModel.habitsState.collectAsStateWithLifecycle()
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val selectedTimeBlock by viewModel.selectedTimeBlock.collectAsStateWithLifecycle()
    val showCompleted by viewModel.showCompleted.collectAsStateWithLifecycle()
    val focusSession by viewModel.focusSession.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(DayFlowTab.TODAY) }
    var showTaskSheet by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<DailyTask?>(null) }
    var showHabitSheet by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<DailyHabit?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (activeTab != DayFlowTab.TODAY) {
        BackHandler { activeTab = DayFlowTab.TODAY }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    DayFlowTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        title = {
                            Text(
                                text = when (activeTab) {
                                    DayFlowTab.TODAY -> DateKeyUtils.friendlyHeader(selectedDateKey)
                                    DayFlowTab.HABITS -> stringResource(R.string.nav_habits)
                                    DayFlowTab.INSIGHTS -> stringResource(R.string.nav_insights)
                                },
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp
                        ) {
                            DayFlowTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (activeTab == DayFlowTab.TODAY || activeTab == DayFlowTab.HABITS) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                if (activeTab == DayFlowTab.TODAY) {
                                    editingTask = null
                                    showTaskSheet = true
                                } else {
                                    editingHabit = null
                                    showHabitSheet = true
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null
                                )
                            },
                            text = {
                                Text(
                                    text = if (activeTab == DayFlowTab.TODAY) {
                                        stringResource(R.string.add_task)
                                    } else {
                                        stringResource(R.string.add_habit)
                                    }
                                )
                            },
                            modifier = Modifier.testTag("main_fab")
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val contentModifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()

                    when (activeTab) {
                        DayFlowTab.TODAY -> TodayScreen(
                            tasksState = tasksState,
                            selectedDateKey = selectedDateKey,
                            selectedTimeBlock = selectedTimeBlock,
                            showCompleted = showCompleted,
                            onSelectDate = viewModel::selectDate,
                            onSelectTimeBlock = viewModel::selectTimeBlock,
                            onToggleShowCompleted = viewModel::toggleShowCompleted,
                            onQuickAddTask = { title -> viewModel.addTask(title = title) },
                            onToggleTask = viewModel::toggleTaskCompleted,
                            onStartFocus = viewModel::startFocusSession,
                            onEditTask = { task ->
                                editingTask = task
                                showTaskSheet = true
                            },
                            onRolloverOverdue = viewModel::rolloverOverdueTasks,
                            modifier = contentModifier
                        )

                        DayFlowTab.HABITS -> HabitsScreen(
                            habitsState = habitsState,
                            onToggleHabitToday = viewModel::toggleHabitToday,
                            onEditHabit = { habit ->
                                editingHabit = habit
                                showHabitSheet = true
                            },
                            modifier = contentModifier
                        )

                        DayFlowTab.INSIGHTS -> InsightsScreen(
                            tasksState = tasksState,
                            habitsState = habitsState,
                            currentUser = currentUser,
                            onSignOut = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    if (showTaskSheet) {
        val currentEditing = editingTask
        TaskEditorSheet(
            existingTask = currentEditing,
            defaultDateKey = selectedDateKey,
            onDismiss = { showTaskSheet = false },
            onSave = { title, notes, dateKey, priority, timeBlock, category, estimatedMinutes ->
                if (currentEditing == null) {
                    viewModel.addTask(
                        title = title,
                        notes = notes,
                        dateKey = dateKey,
                        priority = priority,
                        timeBlock = timeBlock,
                        category = category,
                        estimatedMinutes = estimatedMinutes
                    )
                } else {
                    viewModel.updateTask(
                        taskId = currentEditing.id,
                        title = title,
                        notes = notes,
                        dateKey = dateKey,
                        priority = priority,
                        timeBlock = timeBlock,
                        category = category,
                        estimatedMinutes = estimatedMinutes
                    )
                }
                showTaskSheet = false
            },
            onDelete = if (currentEditing != null) {
                {
                    viewModel.deleteTask(currentEditing.id)
                    showTaskSheet = false
                }
            } else null
        )
    }

    if (showHabitSheet) {
        val currentHabit = editingHabit
        HabitEditorSheet(
            existingHabit = currentHabit,
            onDismiss = { showHabitSheet = false },
            onSave = { title, timeBlock, category, estimatedMinutes ->
                if (currentHabit == null) {
                    viewModel.addHabit(title, timeBlock, category, estimatedMinutes)
                } else {
                    viewModel.updateHabit(currentHabit.id, title, timeBlock, category, estimatedMinutes)
                }
                showHabitSheet = false
            },
            onDelete = if (currentHabit != null) {
                {
                    viewModel.deleteHabit(currentHabit.id)
                    showHabitSheet = false
                }
            } else null
        )
    }

    val activeFocus = focusSession
    if (activeFocus != null) {
        FocusTimerDialog(
            session = activeFocus,
            onTogglePause = viewModel::toggleFocusPause,
            onAddFiveMinutes = viewModel::extendFocusFiveMinutes,
            onFinishAndComplete = { viewModel.finishFocusSession(markTaskCompleted = true) },
            onSaveAndStop = { viewModel.finishFocusSession(markTaskCompleted = false) },
            onDismiss = viewModel::dismissFocusSession
        )
    }
}

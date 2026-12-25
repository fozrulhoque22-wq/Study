package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AssistantMode
import com.example.data.StudyTask
import com.example.data.TaskPriority
import com.example.data.UiState
import com.example.service.AssistantService
import com.example.service.AssistantStateBus
import com.example.ui.AppViewModel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import com.example.service.DeviceControlHelper
import com.example.service.TtsManager
import com.example.ui.components.AikoHeroView
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.priorityColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: AppViewModel,
    userName: String,
    onNavigateToPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val serviceRunning by AssistantStateBus.isServiceRunning.collectAsStateWithLifecycle()
    val assistantMode by AssistantStateBus.assistantMode.collectAsStateWithLifecycle()
    val companionMood by AssistantStateBus.companionMood.collectAsStateWithLifecycle()
    val isSpeaking by AssistantStateBus.isSpeaking.collectAsStateWithLifecycle()
    val isListening by AssistantStateBus.isListening.collectAsStateWithLifecycle()
    val voiceRms by AssistantStateBus.voiceRms.collectAsStateWithLifecycle()
    val lastSpoken by AssistantStateBus.lastSpokenText.collectAsStateWithLifecycle()
    val lastTranscript by AssistantStateBus.lastTranscript.collectAsStateWithLifecycle()
    val batteryPercent by AssistantStateBus.batteryPercent.collectAsStateWithLifecycle()
    val isCharging by AssistantStateBus.isCharging.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf("ALL") }
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<StudyTask?>(null) }

    val allTasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val filteredTasks = remember(allTasks, selectedFilter) {
        when (selectedFilter) {
            "ACTIVE" -> allTasks.filter { !it.completed }
            "DONE" -> allTasks.filter { it.completed }
            "HIGH" -> allTasks.filter { it.priorityEnum == TaskPriority.HIGH || it.priorityEnum == TaskPriority.URGENT }
            else -> allTasks
        }
    }
    val completedCount = remember(allTasks) { allTasks.count { it.completed } }
    val pendingMinutes = remember(allTasks) { allTasks.filter { !it.completed }.sumOf { it.estimatedMinutes } }
    val effectiveNickname = prefs.userNickname.ifBlank { userName.substringBefore(' ').ifBlank { "Dost" } }
    val effectiveSubtitle = when {
        isSpeaking && lastSpoken.isNotBlank() -> lastSpoken
        isListening && lastTranscript.isNotBlank() -> "Heard: $lastTranscript"
        lastTranscript.isNotBlank() -> "Last heard: $lastTranscript"
        else -> ""
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTask = null
                    showTaskDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("add_task_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add study task")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Animated Aiko Companion Hero Card
            item {
                AikoHeroView(
                    companionName = prefs.companionName,
                    userNickname = effectiveNickname,
                    persona = prefs.personaEnum,
                    mood = companionMood,
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    voiceRms = voiceRms,
                    lastSubtitle = effectiveSubtitle,
                    tasksSummary = "$completedCount/${allTasks.size} done • ${pendingMinutes}m queued",
                    onQuickGreet = {
                        val greeting = "Namaste $effectiveNickname! Main ${prefs.companionName} hoon. Aaj study aur coding milkar rock karte hain!"
                        TtsManager.speak(context, greeting)
                    },
                )
            }

            // Quick Assistant & Battery Control Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (prefs.onlineMode) {
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (prefs.onlineMode) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                        contentDescription = "Assistant listening mode",
                                        tint = if (prefs.onlineMode) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (prefs.onlineMode) "Online Listening" else "Offline Standby",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (serviceRunning) "Background service active" else "Tap switch to activate service",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = prefs.onlineMode,
                                onCheckedChange = { enabled ->
                                    viewModel.setOnlineMode(enabled)
                                    if (serviceRunning) {
                                        AssistantService.setMode(
                                            context,
                                            if (enabled) AssistantMode.ONLINE else AssistantMode.OFFLINE,
                                        )
                                    } else if (enabled) {
                                        AssistantService.start(context)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                    checkedTrackColor = MaterialTheme.colorScheme.secondary,
                                ),
                                modifier = Modifier.testTag("online_offline_toggle"),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MiniMetricChip(
                                icon = if (isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                label = if (batteryPercent >= 0) "$batteryPercent%" else "--%",
                                subtitle = if (isCharging) "Charging" else "Battery",
                                accent = if (isCharging) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            MiniMetricChip(
                                icon = Icons.Rounded.TaskAlt,
                                label = "${allTasks.count { !it.completed }}",
                                subtitle = "Pending",
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f),
                            )
                            MiniMetricChip(
                                icon = Icons.Rounded.Schedule,
                                label = if (serviceRunning) "ON" else "OFF",
                                subtitle = "Service",
                                accent = if (serviceRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNavigateToPermissions() },
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val res = DeviceControlHelper.launchYouTube(context)
                                    viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Could not open YouTube" })
                                },
                                label = { Text("YouTube") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("quick_youtube_chip"),
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val res = DeviceControlHelper.launchChrome(context)
                                    viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Could not open Chrome" })
                                },
                                label = { Text("Chrome") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("quick_chrome_chip"),
                            )
                            FilterChip(
                                selected = assistantMode == AssistantMode.ONLINE,
                                onClick = {
                                    if (!serviceRunning) {
                                        AssistantService.start(context)
                                    } else {
                                        val next = if (assistantMode == AssistantMode.ONLINE) AssistantMode.OFFLINE else AssistantMode.ONLINE
                                        viewModel.setOnlineMode(next == AssistantMode.ONLINE)
                                        AssistantService.setMode(context, next)
                                    }
                                },
                                label = { Text(if (serviceRunning) "Wake" else "Start") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("quick_wake_chip"),
                            )
                        }
                    }
                }
            }

            // Task Section Header + Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Study Tasks",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${filteredTasks.size} items",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = listOf("ALL" to "All", "ACTIVE" to "Active", "HIGH" to "High Priority", "DONE" to "Completed")
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = selectedFilter == key,
                                onClick = { selectedFilter = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("filter_chip_${key.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Task List Content
            when (val state = tasksState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        GlassCard(
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredTasks.isEmpty()) {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TaskAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No study tasks here yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Tap + to add a task or generate a schedule in Planner.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredTasks, key = { it.id }) { task ->
                            TaskItemCard(
                                task = task,
                                onToggleComplete = { viewModel.toggleTaskCompleted(task) },
                                onEdit = {
                                    editingTask = task
                                    showTaskDialog = true
                                },
                                onDelete = { viewModel.deleteTask(task.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTaskDialog) {
        TaskEditorDialog(
            existingTask = editingTask,
            onDismiss = { showTaskDialog = false },
            onSave = { title, subject, notes, priority, dueLabel, minutes ->
                val target = editingTask
                if (target == null) {
                    viewModel.addTask(title, subject, notes, priority, dueLabel, minutes)
                } else {
                    viewModel.updateTask(
                        taskId = target.id,
                        title = title,
                        subject = subject,
                        notes = notes,
                        priority = priority,
                        dueDateLabel = dueLabel,
                        estimatedMinutes = minutes,
                        completed = target.completed,
                    )
                }
                showTaskDialog = false
            },
        )
    }
}

@Composable
private fun MiniMetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TaskItemCard(
    task: StudyTask,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val pColor = priorityColor(task.priorityEnum)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        borderColor = if (task.completed) MaterialTheme.colorScheme.outlineVariant else pColor.copy(alpha = 0.28f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onToggleComplete,
                modifier = Modifier.testTag("task_toggle_${task.id}"),
            ) {
                Icon(
                    imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (task.completed) "Mark incomplete" else "Mark complete",
                    tint = if (task.completed) MaterialTheme.colorScheme.secondary else pColor,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onEdit() }
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(label = task.priorityEnum.label, color = pColor)
                    Text(
                        text = "${task.subject} • ${task.estimatedMinutes}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!task.dueDateLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Due: ${task.dueDateLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit task",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    existingTask: StudyTask?,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, TaskPriority, String?, Int) -> Unit,
) {
    var title by remember(existingTask) { mutableStateOf(existingTask?.title.orEmpty()) }
    var subject by remember(existingTask) { mutableStateOf(existingTask?.subject ?: "Physics") }
    var notes by remember(existingTask) { mutableStateOf(existingTask?.notes.orEmpty()) }
    var dueLabel by remember(existingTask) { mutableStateOf(existingTask?.dueDateLabel.orEmpty()) }
    var priority by remember(existingTask) { mutableStateOf(existingTask?.priorityEnum ?: TaskPriority.MEDIUM) }
    var minutes by remember(existingTask) { mutableIntStateOf((existingTask?.estimatedMinutes ?: 45L).toInt()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingTask == null) "New Study Task" else "Edit Study Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_title_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minutes.toString(),
                        onValueChange = { raw ->
                            raw.toIntOrNull()?.let { minutes = it.coerceIn(5, 600) }
                        },
                        label = { Text("Mins") },
                        singleLine = true,
                        modifier = Modifier.width(86.dp),
                    )
                }
                OutlinedTextField(
                    value = dueLabel,
                    onValueChange = { dueLabel = it },
                    label = { Text("Due label (optional)") },
                    placeholder = { Text("Today 6 PM / Friday") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TaskPriority.entries) { option ->
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(title, subject, notes.ifBlank { null }, priority, dueLabel.ifBlank { null }, minutes)
                },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_task_button"),
            ) {
                Text(if (existingTask == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

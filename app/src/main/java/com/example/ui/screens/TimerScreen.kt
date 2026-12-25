package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudyAlarm
import com.example.data.TimerPreset
import com.example.data.UiState
import com.example.service.AlarmScheduler
import com.example.service.TtsManager
import com.example.ui.AppViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.IndigoTertiary
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun TimerScreen(viewModel: AppViewModel) {
    val context = LocalContext.current
    val timer by viewModel.timerState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var showAlarmDialog by remember { mutableStateOf(false) }

    val progress = if (timer.totalSeconds > 0) {
        timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat()
    } else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 350),
        label = "timer_arc",
    )

    val mins = timer.remainingSeconds / 60
    val secs = timer.remainingSeconds % 60
    val formattedTime = remember(mins, secs) { String.format(Locale.US, "%02d:%02d", mins, secs) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Focus & Alarms",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Pomodoro timer with Hinglish voice cues & local study alarms",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TimerPreset.entries) { preset ->
                            FilterChip(
                                selected = timer.preset == preset,
                                onClick = { viewModel.selectPreset(preset) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("timer_preset_${preset.name.lowercase()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Box(
                        modifier = Modifier.size(224.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 14.dp.toPx()
                            val diameter = size.minDimension - stroke
                            val topLeft = Offset(stroke / 2f, stroke / 2f)
                            drawArc(
                                color = ColorTrackDark,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                            val brush = if (timer.onBreak) {
                                Brush.sweepGradient(listOf(EmeraldSecondary, CyanPrimary, EmeraldSecondary))
                            } else {
                                Brush.sweepGradient(listOf(CyanPrimary, IndigoTertiary, CyanPrimary))
                            }
                            drawArc(
                                brush = brush,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            StatusPill(
                                label = if (timer.onBreak) "BREAK TIME" else "DEEP FOCUS",
                                color = if (timer.onBreak) EmeraldSecondary else CyanPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = formattedTime,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 44.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${timer.completedSessions} sessions completed",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (timer.preset == TimerPreset.CUSTOM) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Custom focus: ${timer.customFocusMinutes} minutes",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Slider(
                            value = timer.customFocusMinutes.toFloat(),
                            onValueChange = { viewModel.setCustomMinutes(it.toInt()) },
                            valueRange = 5f..120f,
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = { viewModel.resetTimer() },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("timer_reset_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer")
                        }
                        Button(
                            onClick = {
                                viewModel.toggleTimerRunning { spoken ->
                                    if (prefs.ttsEnabled) {
                                        TtsManager.speak(context, spoken)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (timer.onBreak) EmeraldSecondary else CyanPrimary,
                                contentColor = MaterialTheme.colorScheme.background,
                            ),
                            modifier = Modifier
                                .height(52.dp)
                                .width(164.dp)
                                .testTag("timer_start_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (timer.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (timer.running) "Pause" else "Start Focus")
                        }
                    }
                }
            }
        }

        // Study Alarms Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Study Alarms",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                OutlinedButton(
                    onClick = { showAlarmDialog = true },
                    modifier = Modifier.testTag("add_alarm_button"),
                ) {
                    Icon(Icons.Rounded.AlarmAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Alarm")
                }
            }
        }

        when (val state = alarmsState) {
            is UiState.Loading -> {}
            is UiState.Error -> {
                item {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No alarms scheduled yet. Add a morning or revision reminder above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                } else {
                    items(state.data, key = { it.id }) { alarm ->
                        AlarmRowCard(
                            alarm = alarm,
                            onToggle = { enabled ->
                                val nextTrigger = AlarmScheduler.nextTriggerMillis(alarm.hour.toInt(), alarm.minute.toInt())
                                if (enabled) {
                                    AlarmScheduler.scheduleAlarm(context, alarm.id, alarm.label, nextTrigger)
                                } else {
                                    AlarmScheduler.cancelAlarm(context, alarm.id)
                                }
                                viewModel.toggleAlarm(alarm, enabled, nextTrigger)
                            },
                            onDelete = {
                                AlarmScheduler.cancelAlarm(context, alarm.id)
                                viewModel.deleteAlarm(alarm.id)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showAlarmDialog) {
        AddAlarmDialog(
            onDismiss = { showAlarmDialog = false },
            onSave = { label, hour, minute ->
                val trigger = AlarmScheduler.nextTriggerMillis(hour, minute)
                viewModel.addAlarm(label, hour, minute, trigger) { alarmId ->
                    AlarmScheduler.scheduleAlarm(context, alarmId, label, trigger)
                }
                showAlarmDialog = false
            },
        )
    }
}

private val ColorTrackDark = androidx.compose.ui.graphics.Color(0xFF1F2B47)

@Composable
private fun AlarmRowCard(
    alarm: StudyAlarm,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val timeText = String.format(Locale.US, "%02d:%02d", alarm.hour.toInt(), alarm.minute.toInt())
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = timeText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 26.sp,
                    color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = alarm.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = alarm.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete alarm",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun AddAlarmDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int, Int) -> Unit,
) {
    val context = LocalContext.current
    var label by remember { mutableStateOf("Morning Revision") }
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Study Alarm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Alarm Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, pickedHour, pickedMin ->
                                hour = pickedHour
                                minute = pickedMin
                            },
                            hour,
                            minute,
                            true,
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Time: ${String.format(Locale.US, "%02d:%02d", hour, minute)} (Tap to change)",
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label.trim().ifEmpty { "Study Alarm" }, hour, minute) },
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Launch
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.AssistantService
import com.example.service.AssistantStateBus
import com.example.service.DeviceControlHelper
import com.example.service.StudyAccessibilityService
import com.example.service.TtsManager
import com.example.ui.AppViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill

@Composable
fun ToolsScreen(
    viewModel: AppViewModel,
    onOpenCamera: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val serviceRunning by AssistantStateBus.isServiceRunning.collectAsStateWithLifecycle()
    val a11yConnected by AssistantStateBus.accessibilityConnected.collectAsStateWithLifecycle()
    val notifConnected by AssistantStateBus.notificationListenerConnected.collectAsStateWithLifecycle()
    val lastCaller by AssistantStateBus.lastCaller.collectAsStateWithLifecycle()
    val capturedNotifs by AssistantStateBus.capturedNotifications.collectAsStateWithLifecycle()
    val packageEvents by AssistantStateBus.packageEvents.collectAsStateWithLifecycle()
    val eventLog by AssistantStateBus.eventLog.collectAsStateWithLifecycle()

    var appOrUrlQuery by remember { mutableStateOf("") }
    var screenSnapshot by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Smart Tools", style = MaterialTheme.typography.headlineLarge)
                Text(
                    text = "Device control, CameraX, Accessibility, Calls & Notifications",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Quick Navigation Tiles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickTile(
                    title = "CameraX",
                    subtitle = "Lens & Capture",
                    icon = Icons.Rounded.CameraAlt,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = onOpenCamera,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_camera_tile"),
                )
                QuickTile(
                    title = "Permissions",
                    subtitle = "Step Setup",
                    icon = Icons.Rounded.Security,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onOpenPermissions,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_permissions_tile"),
                )
                QuickTile(
                    title = "Settings",
                    subtitle = "AI & TTS",
                    icon = Icons.Rounded.Settings,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_settings_tile"),
                )
            }
        }

        // Foreground Background Service Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Background Assistant Service", style = MaterialTheme.typography.titleLarge)
                        StatusPill(
                            label = if (serviceRunning) "RUNNING" else "STOPPED",
                            color = if (serviceRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "Stays active across apps & screen-off for Voice Wake/Sleep, TTS replies, and charger alerts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { AssistantService.start(context) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("start_service_button"),
                        ) {
                            Text("Start Service")
                        }
                        OutlinedButton(
                            onClick = { AssistantService.stop(context) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stop_service_button"),
                        ) {
                            Text("Stop")
                        }
                    }
                }
            }
        }

        // App Launcher, URL & Web Search
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("App & Browser Control", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = appOrUrlQuery,
                        onValueChange = { appOrUrlQuery = it },
                        label = { Text("App name, URL, or search query") },
                        placeholder = { Text("e.g. YouTube, wikipedia.org, Gauss law") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val res = DeviceControlHelper.launchAppByName(context, appOrUrlQuery)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "App not found" })
                            },
                            enabled = appOrUrlQuery.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("App")
                        }
                        FilledTonalButton(
                            onClick = {
                                val res = DeviceControlHelper.openUrl(context, appOrUrlQuery)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Invalid URL" })
                            },
                            enabled = appOrUrlQuery.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("URL")
                        }
                        FilledTonalButton(
                            onClick = {
                                val res = DeviceControlHelper.webSearch(context, appOrUrlQuery)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Search failed" })
                            },
                            enabled = appOrUrlQuery.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Search")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val res = DeviceControlHelper.launchYouTube(context)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "YouTube failed" })
                            },
                            modifier = Modifier.weight(1f).testTag("launch_youtube_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("YouTube")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = DeviceControlHelper.launchChrome(context, appOrUrlQuery)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Chrome failed" })
                            },
                            modifier = Modifier.weight(1f).testTag("launch_chrome_button"),
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (appOrUrlQuery.isBlank()) "Chrome" else "Search Chrome")
                        }
                    }
                }
            }
        }

        // Accessibility Service Controls
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Screen Control", style = MaterialTheme.typography.titleLarge)
                        }
                        StatusPill(
                            label = if (a11yConnected) "CONNECTED" else "OFF",
                            color = if (a11yConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val text = StudyAccessibilityService.instance?.readScreenContent().orEmpty()
                                screenSnapshot = text.ifBlank { "Enable Accessibility Service in Permissions first." }
                                if (text.isNotBlank()) TtsManager.speak(context, text.take(220))
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Read") }
                        OutlinedButton(
                            onClick = {
                                val ok = StudyAccessibilityService.instance?.performScroll(true) ?: false
                                viewModel.showFeedback(if (ok) "Scrolled down" else "Accessibility not active")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Scroll ↓") }
                        OutlinedButton(
                            onClick = {
                                val ok = StudyAccessibilityService.instance?.goHome() ?: false
                                if (!ok) viewModel.showFeedback("Accessibility not active")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Home") }
                    }
                    if (screenSnapshot.isNotBlank()) {
                        Text(
                            text = screenSnapshot.take(300),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Call Control Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Call Control", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Latest: $lastCaller",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Note: Answer/decline actions depend on Android OS version and user-granted Phone permissions.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val res = DeviceControlHelper.answerIncomingCall(context)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Failed" })
                            },
                            modifier = Modifier.weight(1f).testTag("answer_call_button"),
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Answer")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = DeviceControlHelper.declineIncomingCall(context)
                                viewModel.showFeedback(res.getOrElse { it.localizedMessage ?: "Failed" })
                            },
                            modifier = Modifier.weight(1f).testTag("decline_call_button"),
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Decline")
                        }
                    }
                }
            }
        }

        // Notification Reader Feed
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Notification Reader", style = MaterialTheme.typography.titleLarge)
                        }
                        StatusPill(
                            label = if (notifConnected) "ACTIVE" else "OFF",
                            color = if (notifConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (capturedNotifs.isEmpty()) {
                        Text(
                            text = "No notifications captured yet. Enable Notification Listener in Permissions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        capturedNotifs.take(4).forEach { notif ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${notif.appName} • ${notif.title}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        notif.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        TtsManager.speak(context, "${notif.appName}: ${notif.title}. ${notif.content}")
                                    },
                                ) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak notification")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Package Install / Uninstall Alerts
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("App Install / Uninstall Alerts", style = MaterialTheme.typography.titleLarge)
                    }
                    if (packageEvents.isEmpty()) {
                        Text(
                            text = "No package changes logged while Aiko's background service was active.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        packageEvents.take(5).forEach { ev ->
                            Text(
                                text = "• $ev",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Live Event Log
        if (eventLog.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Recent Assistant Activity", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        eventLog.take(6).forEach { entry ->
                            Text(
                                text = "• $entry",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier.clickable { onClick() },
        borderColor = accent.copy(alpha = 0.35f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

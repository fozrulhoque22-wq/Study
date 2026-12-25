package com.example.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.NotificationService
import com.example.service.StudyAccessibilityService
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill

private data class PermissionEntry(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val granted: Boolean,
    val onRequest: () -> Unit,
)

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshTick++ }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshTick++ }

    val entries = remember(refreshTick) {
        val list = mutableListOf(
            PermissionEntry(
                id = "mic",
                title = "Microphone (Voice Wake/Sleep)",
                description = "Required for continuous Online listening & voice commands.",
                icon = Icons.Rounded.Mic,
                granted = isGranted(context, Manifest.permission.RECORD_AUDIO),
                onRequest = { singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            ),
            PermissionEntry(
                id = "camera",
                title = "CameraX Control",
                description = "Allows opening, switching lenses, and capturing photos.",
                icon = Icons.Rounded.CameraAlt,
                granted = isGranted(context, Manifest.permission.CAMERA),
                onRequest = { singlePermLauncher.launch(Manifest.permission.CAMERA) },
            ),
            PermissionEntry(
                id = "calls",
                title = "Phone & Call Control",
                description = "Detect incoming calls and answer or end calls via voice.",
                icon = Icons.Rounded.Call,
                granted = isGranted(context, Manifest.permission.READ_PHONE_STATE) &&
                    isGranted(context, Manifest.permission.ANSWER_PHONE_CALLS),
                onRequest = {
                    val perms = buildList {
                        add(Manifest.permission.READ_PHONE_STATE)
                        add(Manifest.permission.READ_CALL_LOG)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            add(Manifest.permission.ANSWER_PHONE_CALLS)
                        }
                    }
                    multiPermLauncher.launch(perms.toTypedArray())
                },
            ),
            PermissionEntry(
                id = "contacts",
                title = "Contacts (Caller Name TTS)",
                description = "Resolves caller names so announcements speak who is calling.",
                icon = Icons.Rounded.Contacts,
                granted = isGranted(context, Manifest.permission.READ_CONTACTS),
                onRequest = { singlePermLauncher.launch(Manifest.permission.READ_CONTACTS) },
            ),
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(
                PermissionEntry(
                    id = "notifications",
                    title = "Post Notifications",
                    description = "Shows the background assistant status and study alarms.",
                    icon = Icons.Rounded.NotificationsActive,
                    granted = isGranted(context, Manifest.permission.POST_NOTIFICATIONS),
                    onRequest = { singlePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                ),
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            list.add(
                PermissionEntry(
                    id = "exact_alarms",
                    title = "Exact Study Alarms",
                    description = "Ensures study reminders fire precisely on schedule.",
                    icon = Icons.Rounded.Alarm,
                    granted = alarmManager.canScheduleExactAlarms(),
                    onRequest = {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    },
                ),
            )
        }

        list.add(
            PermissionEntry(
                id = "accessibility",
                title = "Accessibility Service",
                description = "Enables reading screen content, tap, scroll, and typing actions.",
                icon = Icons.Rounded.AccessibilityNew,
                granted = isAccessibilityEnabled(context),
                onRequest = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            ),
        )

        list.add(
            PermissionEntry(
                id = "notif_listener",
                title = "Notification Listener",
                description = "Allows reading incoming notifications aloud via Hinglish TTS.",
                icon = Icons.Rounded.NotificationsNone,
                granted = isNotificationListenerEnabled(context),
                onRequest = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
            ),
        )

        val powerManager = context.getSystemService(PowerManager::class.java)
        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        list.add(
            PermissionEntry(
                id = "battery_opt",
                title = "Keep Alive (Battery Exemption)",
                description = "Optional tip: allow unrestricted background run for screen-off wake.",
                icon = Icons.Rounded.BatterySaver,
                granted = ignoringBattery,
                onRequest = {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                },
            ),
        )
        list
    }

    val grantedCount = entries.count { it.granted }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Permissions Setup", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "$grantedCount of ${entries.size} enabled",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(entries, key = { it.id }) { entry ->
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (entry.granted) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = if (entry.granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (entry.granted) {
                        StatusPill(label = "READY", color = MaterialTheme.colorScheme.secondary)
                    } else {
                        Button(
                            onClick = entry.onRequest,
                            modifier = Modifier.testTag("enable_perm_${entry.id}"),
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("OEM Background Restrictions Guide", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = "Some Android brands stop background voice and package listeners when the screen turns off. Set Aiko Companion to Unrestricted:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OemTipRow("Xiaomi / Redmi / POCO (MIUI/HyperOS)", "Enable Autostart • Battery Saver → No restrictions")
                    OemTipRow("Samsung (One UI)", "Battery → Unrestricted • Add to Never sleeping apps")
                    OemTipRow("Oppo / Realme (ColorOS)", "Allow background activity • Enable Auto-launch")
                    OemTipRow("Vivo / iQOO (FuntouchOS)", "Battery → High background power consumption")
                    OemTipRow("OnePlus (OxygenOS)", "Battery → Don't optimize • Lock Aiko in Recents")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Android limits Accessibility, Notification Listener, Call Screening, and install/uninstall broadcasts to active foreground services and user-approved settings.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("open_app_info_button"),
                    ) {
                        Text("Open App Battery & Info Settings")
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Refresh Permission Status")
            }
        }
    }
}

@Composable
private fun OemTipRow(brand: String, steps: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = brand,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = steps,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, StudyAccessibilityService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val expected = ComponentName(context, NotificationService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners",
    ) ?: return false
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

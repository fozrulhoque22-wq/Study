package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.VerifiedUser
import com.example.data.CompanionPersona
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.AssistantStateBus
import com.example.service.DeviceControlHelper
import com.example.service.TtsManager
import com.example.ui.AppViewModel
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    userEmail: String,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val batteryPercent by AssistantStateBus.batteryPercent.collectAsStateWithLifecycle()

    var wakePhrase by remember(prefs.wakePhrase) { mutableStateOf(prefs.wakePhrase) }
    var sleepPhrase by remember(prefs.sleepPhrase) { mutableStateOf(prefs.sleepPhrase) }
    var companionName by remember(prefs.companionName) { mutableStateOf(prefs.companionName) }
    var userNickname by remember(prefs.userNickname) { mutableStateOf(prefs.userNickname) }
    var selectedPersona by remember(prefs.persona) { mutableStateOf(prefs.personaEnum) }
    var customNote by remember(prefs.customPersonaNote) { mutableStateOf(prefs.customPersonaNote) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Settings & Persona", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = userEmail.ifBlank { "Google Account Active" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Aiko Persona Customization Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Companion Persona", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = companionName,
                            onValueChange = { companionName = it },
                            label = { Text("Companion name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("persona_name_input"),
                        )
                        OutlinedTextField(
                            value = userNickname,
                            onValueChange = { userNickname = it },
                            label = { Text("Your nickname") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("persona_nickname_input"),
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CompanionPersona.entries) { option ->
                            FilterChip(
                                selected = selectedPersona == option,
                                onClick = { selectedPersona = option },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("persona_chip_${option.name.lowercase()}"),
                            )
                        }
                    }
                    Text(
                        text = selectedPersona.tagline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    OutlinedTextField(
                        value = customNote,
                        onValueChange = { customNote = it },
                        label = { Text("Custom vibe or study reminder note") },
                        placeholder = { Text("e.g. Always remind me to drink water & stay calm") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            viewModel.setPersonaProfile(companionName, userNickname, selectedPersona, customNote)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_persona_button"),
                    ) {
                        Text("Save Persona")
                    }
                }
            }
        }

        // AI Engine & API Key Status Card (Firebase AI Logic — no manual API key required)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            ) {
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
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gemini AI Engine", style = MaterialTheme.typography.titleLarge)
                        }
                        StatusPill(label = "MANAGED", color = MaterialTheme.colorScheme.secondary)
                    }

                    Text(
                        text = "Connected via Firebase AI Logic + App Check attestation. No manual Gemini API key is required or stored on device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.preferredModel == "gemini-4-hydrogen",
                            onClick = { viewModel.setPreferredModel("gemini-4-hydrogen") },
                            label = { Text("Hydrogen (Balanced)") },
                        )
                        FilterChip(
                            selected = prefs.preferredModel == "gemini-3.5-flash-lite",
                            onClick = { viewModel.setPreferredModel("gemini-3.5-flash-lite") },
                            label = { Text("Flash-Lite (Fast)") },
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Automatic failover enabled between models",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }

        // Hinglish TTS & Voice Wake/Sleep Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hindi / Hinglish Voice", style = MaterialTheme.typography.titleLarge)
                    }

                    ToggleRow(
                        title = "Voice Feedback (TTS)",
                        subtitle = "Speak replies, timer cues, and alerts",
                        checked = prefs.ttsEnabled,
                        onCheckedChange = { viewModel.setTtsEnabled(it) },
                    )

                    Column {
                        Text("Voice Locale", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("hi-IN" to "Hindi", "en-IN" to "Hinglish / IN", "en-US" to "English US").forEach { (tag, label) ->
                                FilterChip(
                                    selected = prefs.voiceLocale == tag,
                                    onClick = { viewModel.setVoiceLocale(tag) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("voice_locale_$tag"),
                                )
                            }
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Speech Rate", style = MaterialTheme.typography.labelLarge)
                            Text(
                                String.format(Locale.US, "%.2fx", prefs.speechRate),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = prefs.speechRate,
                            onValueChange = { viewModel.setSpeechRate(it) },
                            valueRange = 0.7f..1.4f,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Voice Pitch", style = MaterialTheme.typography.labelLarge)
                            Text(
                                String.format(Locale.US, "%.2fx", prefs.voicePitch),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Slider(
                            value = prefs.voicePitch,
                            onValueChange = { viewModel.setVoicePitch(it) },
                            valueRange = 0.8f..1.35f,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = wakePhrase,
                            onValueChange = { wakePhrase = it },
                            label = { Text("Wake phrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = sleepPhrase,
                            onValueChange = { sleepPhrase = it },
                            label = { Text("Sleep phrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.setWakeSleepPhrases(wakePhrase, sleepPhrase) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Save Phrases")
                        }
                        Button(
                            onClick = {
                                TtsManager.speak(
                                    context,
                                    "Namaste ${prefs.userNickname}! Main ${prefs.companionName} hoon. Online aur Offline mode voice se switch kar sakte ho.",
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_tts_button"),
                        ) {
                            Text("Test Voice")
                        }
                    }
                }
            }
        }

        // Smart Receivers Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Smart Broadcast & Listeners", style = MaterialTheme.typography.titleLarge)

                    ToggleRow(
                        title = "Battery Charger Announcer",
                        subtitle = "\"Charging lag gaya hai...\" / \"Charger hat gaya hai...\"",
                        checked = prefs.batteryAnnouncerEnabled,
                        onCheckedChange = { viewModel.setBatteryAnnouncerEnabled(it) },
                    )
                    ToggleRow(
                        title = "Caller Name Announcer",
                        subtitle = "Speak incoming caller name via TTS",
                        checked = prefs.callerAnnouncerEnabled,
                        onCheckedChange = { viewModel.setCallerAnnouncerEnabled(it) },
                    )
                    ToggleRow(
                        title = "Auto-Read Notifications",
                        subtitle = "Speak incoming app notifications aloud",
                        checked = prefs.notificationReaderEnabled,
                        onCheckedChange = { viewModel.setNotificationReaderEnabled(it) },
                    )
                    ToggleRow(
                        title = "App Install / Uninstall Alerts",
                        subtitle = "Announce newly installed or removed apps where Android permits",
                        checked = prefs.packageAlertsEnabled,
                        onCheckedChange = { viewModel.setPackageAlertsEnabled(it) },
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            val (pct, charging) = DeviceControlHelper.getBatteryStatus(context)
                            val shown = if (pct >= 0) pct else batteryPercent.coerceAtLeast(0)
                            val msg = if (charging) {
                                "Charging lag gaya hai, abhi battery $shown percent hai."
                            } else {
                                "Charger hat gaya hai, abhi battery $shown percent hai."
                            }
                            TtsManager.speak(context, msg)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preview Battery Announcement")
                    }
                }
            }
        }

        // Sign Out
        item {
            Button(
                onClick = { signOutGoogle(context, scope) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

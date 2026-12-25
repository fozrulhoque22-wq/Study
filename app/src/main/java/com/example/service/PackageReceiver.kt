package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Dynamic BroadcastReceiver for package install/uninstall alerts where Android permits.
 * Registered inside AssistantService with a "package" data scheme.
 */
class PackageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pkgName = intent.data?.schemeSpecificPart ?: return
        if (pkgName == context.packageName) return

        val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        if (isReplacing) return

        val alertsEnabled = try {
            runBlocking { SettingsRepository(context).preferencesFlow.first().packageAlertsEnabled }
        } catch (_: Exception) {
            true
        }

        val appLabel = try {
            val info = context.packageManager.getApplicationInfo(pkgName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            pkgName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }

        when (action) {
            Intent.ACTION_PACKAGE_ADDED -> {
                val msg = "Naya app $appLabel install ho gaya hai."
                AssistantStateBus.pushPackageEvent("Installed: $appLabel ($pkgName)")
                if (alertsEnabled) {
                    TtsManager.speak(context, msg, flush = false)
                }
            }

            Intent.ACTION_PACKAGE_REMOVED -> {
                val msg = "$appLabel app uninstall ho gaya hai."
                AssistantStateBus.pushPackageEvent("Removed: $appLabel ($pkgName)")
                if (alertsEnabled) {
                    TtsManager.speak(context, msg, flush = false)
                }
            }
        }
    }
}

package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "DeviceControlHelper"

object DeviceControlHelper {

    fun getBatteryStatus(context: Context): Pair<Int, Boolean> {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val statusIntent = context.registerReceiver(null, filter)
        val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val plugged = statusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = plugged != 0
        if (percent >= 0) {
            AssistantStateBus.updateBattery(percent, charging)
        }
        return percent to charging
    }

    fun launchAppByName(context: Context, queryName: String): Result<String> {
        val target = queryName.trim().lowercase()
        if (target.isEmpty()) return Result.failure(IllegalArgumentException("App name is empty"))
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(mainIntent, 0)
            val matched = apps.firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase()
                label.contains(target) || info.activityInfo.packageName.lowercase().contains(target)
            }
            if (matched != null) {
                val launch = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setClassName(matched.activityInfo.packageName, matched.activityInfo.name)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(launch)
                val appLabel = matched.loadLabel(pm).toString()
                AssistantStateBus.addLog("Launched app: $appLabel")
                Result.success("Opened $appLabel")
            } else {
                Result.failure(NoSuchElementException("App '$queryName' not found"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch app: $queryName", e)
            Result.failure(e)
        }
    }

    fun openUrl(context: Context, rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("URL is empty"))
        val safeUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AssistantStateBus.addLog("Opened URL: $safeUrl")
            Result.success("Opened $safeUrl")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open URL: $safeUrl", e)
            Result.failure(e)
        }
    }

    fun webSearch(context: Context, query: String): Result<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Search query is empty"))
        return try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AssistantStateBus.addLog("Searched web: $clean")
            Result.success("Searching for $clean")
        } catch (_: Exception) {
            openUrl(context, "https://www.google.com/search?q=${Uri.encode(clean)}")
        }
    }

    @SuppressLint("MissingPermission")
    fun answerIncomingCall(context: Context): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(UnsupportedOperationException("Requires Android 8.0+"))
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return Result.failure(SecurityException("Grant Answer Phone Calls permission first"))
        }
        return try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
            AssistantStateBus.addLog("Answered incoming call")
            Result.success("Call answered")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to answer call", e)
            Result.failure(e)
        }
    }

    fun launchYouTube(context: Context): Result<String> {
        val byPkg = tryLaunchPackage(context, "com.google.android.youtube", "YouTube")
        return if (byPkg.isSuccess) byPkg else openUrl(context, "https://www.youtube.com")
    }

    fun launchChrome(context: Context, searchQuery: String = ""): Result<String> {
        if (searchQuery.isNotBlank()) {
            val url = "https://www.google.com/search?q=${Uri.encode(searchQuery.trim())}"
            return try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage("com.android.chrome")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                AssistantStateBus.addLog("Chrome search: $searchQuery")
                Result.success("Searching in Chrome: $searchQuery")
            } catch (_: Exception) {
                openUrl(context, url)
            }
        }
        val byPkg = tryLaunchPackage(context, "com.android.chrome", "Chrome")
        return if (byPkg.isSuccess) byPkg else openUrl(context, "https://www.google.com")
    }

    private fun tryLaunchPackage(context: Context, packageName: String, displayName: String): Result<String> =
        try {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return Result.failure(NoSuchElementException("$displayName not installed"))
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            AssistantStateBus.addLog("Launched $displayName")
            Result.success("Opened $displayName")
        } catch (e: Exception) {
            Result.failure(e)
        }

    @SuppressLint("MissingPermission")
    fun endCurrentCall(context: Context): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("Requires Android 9.0+"))
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return Result.failure(SecurityException("Grant Answer Phone Calls permission first"))
        }
        return try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            @Suppress("DEPRECATION")
            val ended = telecom.endCall()
            if (ended) {
                AssistantStateBus.addLog("Ended/declined call")
                Result.success("Call declined / ended")
            } else {
                Result.failure(IllegalStateException("No active or ringing call"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to end call", e)
            Result.failure(e)
        }
    }

    fun declineIncomingCall(context: Context): Result<String> = endCurrentCall(context)
}

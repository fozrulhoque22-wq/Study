package com.example.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private const val TAG = "CallReceiver"

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val enabled = try {
            runBlocking { SettingsRepository(context).preferencesFlow.first().callerAnnouncerEnabled }
        } catch (_: Exception) {
            true
        }

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                val callerName = resolveCallerName(context, incomingNumber)
                val label = "Incoming call: $callerName"
                AssistantStateBus.setLastCaller(label)
                Log.d(TAG, label)
                if (enabled) {
                    TtsManager.speak(context, "Call aa raha hai, $callerName se.")
                }
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                AssistantStateBus.setLastCaller("Call active")
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                AssistantStateBus.addLog("Call ended / idle")
            }
        }
    }

    companion object {
        fun resolveCallerName(context: Context, phoneNumber: String?): String {
            if (phoneNumber.isNullOrBlank()) return "Unknown caller"
            val hasContacts = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasContacts) return phoneNumber

            return try {
                val uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(phoneNumber),
                )
                context.contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0) ?: phoneNumber
                    } else {
                        phoneNumber
                    }
                } ?: phoneNumber
            } catch (e: Exception) {
                Log.w(TAG, "Contact lookup failed", e)
                phoneNumber
            }
        }
    }
}

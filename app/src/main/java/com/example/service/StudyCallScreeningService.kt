package com.example.service

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@RequiresApi(Build.VERSION_CODES.N)
class StudyCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart
        val callerName = CallReceiver.resolveCallerName(this, number)
        AssistantStateBus.setLastCaller("Screened call: $callerName")

        val shouldAnnounce = try {
            runBlocking { SettingsRepository(this@StudyCallScreeningService).preferencesFlow.first().callerAnnouncerEnabled }
        } catch (_: Exception) {
            true
        }
        if (shouldAnnounce) {
            TtsManager.speak(this, "Incoming call aa raha hai, $callerName se.")
        }

        // Allow incoming call normally without blocking
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)
    }
}

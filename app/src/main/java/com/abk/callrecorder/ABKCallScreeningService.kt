package com.abk.callrecorder

import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Transparent screening handler. It does not block, reject, silence, or hide calls.
 * The user must explicitly select ABK as the system call-screening app.
 */
class ABKCallScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)
    }
}
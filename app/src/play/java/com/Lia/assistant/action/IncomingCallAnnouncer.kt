package com.Lia.assistant.action

import android.content.Context

/**
 * Play-edition no-op stub (keeps Google Play build free of READ_PHONE_STATE call-monitoring permissions).
 */
object IncomingCallAnnouncer {
    fun hasReadPhoneState(context: Context): Boolean = false
    fun hasAnswerPhoneCalls(context: Context): Boolean = false
    fun hasPermissions(context: Context): Boolean = false
    fun setCallback(onRinging: (callerLabel: String) -> Unit) = Unit
    fun start(context: Context, onRinging: (callerLabel: String) -> Unit) = Unit
    fun stop(context: Context) = Unit
}

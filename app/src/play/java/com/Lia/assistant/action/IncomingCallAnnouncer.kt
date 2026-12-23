package com.Lia.assistant.action

import android.content.Context

/**
 * Play-edition no-op stub (keeps Google Play build free of READ_PHONE_STATE call-monitoring permissions).
 */
object IncomingCallAnnouncer {
    fun start(context: Context, onRinging: (callerLabel: String) -> Unit) = Unit
    fun stop(context: Context) = Unit
}

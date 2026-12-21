package com.Lia.assistant.action

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import java.net.URLEncoder

object CommIntents {
    fun placeCallOrDial(context: Context, phoneNumber: String): String {
        val clean = phoneNumber.trim()
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.applicationContext.startActivity(intent)
            if (hasCallPermission) "calling" else "dialer_opened_no_permission"
        } catch (_: ActivityNotFoundException) {
            "dialer_unavailable"
        } catch (_: SecurityException) {
            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.applicationContext.startActivity(dial) }
            "dialer_opened_no_permission"
        }
    }

    fun openSmsComposer(context: Context, phoneNumber: String, message: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${Uri.encode(phoneNumber.trim())}")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openWhatsAppComposer(context: Context, phoneNumber: String, message: String): Boolean {
        val digits = phoneNumber.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, Charsets.UTF_8.name())
        val uri = Uri.parse("https://wa.me/$digits?text=$encoded")
        val pm = context.packageManager
        val targetPackage = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (targetPackage != null) setPackage(targetPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

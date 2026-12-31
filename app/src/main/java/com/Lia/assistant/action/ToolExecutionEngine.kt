package com.Lia.assistant.action

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * Clean, thread-safe native Android tool execution engine with explicit runtime
 * permission guardrails and playful, sassy prompts when permissions are missing.
 */
object ToolExecutionEngine {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

    fun normalizePhoneDigits(number: String): String =
        number.filter { it.isDigit() || it == '+' }

    /**
     * Builds a standardized permission-required payload with a witty, non-explicit
     * sassy prompt so the voice assistant can playfully ask the user to grant access.
     */
    fun buildMissingPermissionResponse(
        toolName: String,
        missingPermissions: List<String>,
        sassyPromptHindi: String,
        sassyPromptEnglish: String
    ): JSONObject = JSONObject()
        .put("result", "permission_required")
        .put("tool", toolName)
        .put("missing_permissions", JSONArray().apply { missingPermissions.forEach { put(it) } })
        .put("sassy_prompt_hindi", sassyPromptHindi)
        .put("sassy_prompt_english", sassyPromptEnglish)
        .put("message", sassyPromptHindi)

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Launches any installed app by exact Android package name first, then by label fallback.
     */
    suspend fun openApp(context: Context, packageNameOrQuery: String): JSONObject {
        val target = packageNameOrQuery.trim()
        if (target.isEmpty()) {
            return JSONObject()
                .put("result", "invalid_argument")
                .put("message", "अरे बॉस, कौन-सा ऐप खोलूँ? नाम या package तो बता दो!")
        }
        val pm = context.applicationContext.packageManager
        val directIntent = runCatching { pm.getLaunchIntentForPackage(target) }.getOrNull()
        if (directIntent != null) {
            directIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.applicationContext.startActivity(directIntent)
                JSONObject()
                    .put("result", "launched")
                    .put("package_name", target)
                    .put("message", "लो बॉस, $target खोल दिया — जादू की तरह!")
            } catch (_: ActivityNotFoundException) {
                JSONObject().put("result", "not_found").put("package_name", target)
            } catch (_: SecurityException) {
                JSONObject().put("result", "failed").put("reason", "security_denied")
            }
        }
        return when (val res = AppLauncher.launch(context, target)) {
            is AppLauncher.Result.Launched -> JSONObject()
                .put("result", "launched")
                .put("label", res.label)
                .put("package_name", res.packageName)
                .put("message", "हो गया बॉस, ${res.label} खुल गया!")
            is AppLauncher.Result.NotFound -> JSONObject()
                .put("result", "not_found")
                .put("query", res.query)
                .put("message", "हूँ, '${res.query}' फ़ोन में मिला ही नहीं बॉस — शायद इंस्टॉल नहीं है?")
            is AppLauncher.Result.Failed -> JSONObject()
                .put("result", "failed")
                .put("reason", res.reason)
        }
    }

    /**
     * Searches Android Contacts Provider by name (or accepts a raw phone number)
     * and places a call via ACTION_CALL after verifying READ_CONTACTS and CALL_PHONE.
     */
    fun searchAndCallContact(context: Context, contactName: String): JSONObject {
        val clean = contactName.trim()
        if (clean.isEmpty()) {
            return JSONObject()
                .put("result", "invalid_argument")
                .put("message", "किसको कॉल लगाऊँ बॉस? नाम तो बोलो!")
        }

        val isNumber = ContactResolver.looksLikePhoneNumber(clean)
        val missing = mutableListOf<String>()
        if (!isNumber && !hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            missing += Manifest.permission.READ_CONTACTS
        }
        if (!hasPermission(context, Manifest.permission.CALL_PHONE)) {
            missing += Manifest.permission.CALL_PHONE
        }
        if (missing.isNotEmpty()) {
            val needLabels = missing.joinToString(" and ") { it.substringAfterLast('.') }
            return buildMissingPermissionResponse(
                toolName = "search_and_call_contact",
                missingPermissions = missing,
                sassyPromptHindi = "उफ़ बॉस, मैं जादूगरनी हूँ पर माइंड-रीडर नहीं! कॉल लगाने के लिए पहले $needLabels permission तो ऑन कर दो।",
                sassyPromptEnglish = "Oh boss, I'm sharp, not psychic! Turn on $needLabels permission first so I can actually dial that call."
            )
        }

        return when (val lookup = ContactResolver.lookup(context, clean)) {
            is ContactResolver.LookupResult.Found -> {
                val status = CommIntents.placeCallOrDial(context, lookup.number)
                JSONObject()
                    .put("result", status)
                    .put("contact_name", lookup.name)
                    .put("phone_number", lookup.number)
                    .put("message", "लगा रही हूँ ${lookup.name} को कॉल, बॉस!")
            }
            is ContactResolver.LookupResult.Ambiguous -> {
                val options = JSONArray()
                lookup.candidates.forEach {
                    options.put(JSONObject().put("name", it.name).put("number", it.number))
                }
                JSONObject()
                    .put("result", "ambiguous_contact")
                    .put("candidates", options)
                    .put("message", "बॉस, इस नाम से एक से ज़्यादा लोग मिले — कौन-से वाले को लगाऊँ?")
            }
            ContactResolver.LookupResult.NoPermission -> buildMissingPermissionResponse(
                toolName = "search_and_call_contact",
                missingPermissions = listOf(Manifest.permission.READ_CONTACTS),
                sassyPromptHindi = "बॉस, Contacts की permission बंद है — ऑन करो फिर तुरंत लगाती हूँ!",
                sassyPromptEnglish = "Boss, Contacts permission is off — flip it on and I'll dial in a blink!"
            )
            ContactResolver.LookupResult.NotFound -> JSONObject()
                .put("result", "not_found")
                .put("query", clean)
                .put("message", "'$clean' नाम का कोई कॉन्टैक्ट नहीं मिला बॉस।")
        }
    }

    /**
     * Resolves a contact name (or uses a raw number) and deep-links into WhatsApp
     * with a pre-filled message URI.
     */
    fun sendWhatsAppMessage(
        context: Context,
        contactNameOrNumber: String,
        message: String
    ): JSONObject {
        val cleanTarget = contactNameOrNumber.trim()
        val cleanMessage = message.trim()
        if (cleanTarget.isEmpty() || cleanMessage.isEmpty()) {
            return JSONObject()
                .put("result", "invalid_argument")
                .put("message", "किसको और क्या भेजना है बॉस, दोनों बताओ ना!")
        }

        val isNumber = ContactResolver.looksLikePhoneNumber(cleanTarget)
        if (!isNumber && !hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            return buildMissingPermissionResponse(
                toolName = "send_whatsapp_message",
                missingPermissions = listOf(Manifest.permission.READ_CONTACTS),
                sassyPromptHindi = "बॉस, पहले Contacts permission ऑन कर दो ताकि मैं $cleanTarget का नंबर ढूँढकर WhatsApp खोल सकूँ!",
                sassyPromptEnglish = "Boss, turn on Contacts permission first so I can track down $cleanTarget and open WhatsApp!"
            )
        }

        return when (val lookup = ContactResolver.lookup(context, cleanTarget)) {
            is ContactResolver.LookupResult.Found -> {
                val ok = CommIntents.openWhatsAppComposer(context, lookup.number, cleanMessage)
                JSONObject()
                    .put("result", if (ok) "whatsapp_opened" else "whatsapp_unavailable")
                    .put("contact_name", lookup.name)
                    .put("phone_number", lookup.number)
                    .put(
                        "message",
                        if (ok) "WhatsApp खोलकर ${lookup.name} का मैसेज भर दिया बॉस — अब बस Send दबा दो!"
                        else "WhatsApp मिला नहीं बॉस, शायद इंस्टॉल नहीं है।"
                    )
            }
            is ContactResolver.LookupResult.Ambiguous -> {
                val options = JSONArray()
                lookup.candidates.forEach {
                    options.put(JSONObject().put("name", it.name).put("number", it.number))
                }
                JSONObject()
                    .put("result", "ambiguous_contact")
                    .put("candidates", options)
            }
            ContactResolver.LookupResult.NoPermission -> buildMissingPermissionResponse(
                toolName = "send_whatsapp_message",
                missingPermissions = listOf(Manifest.permission.READ_CONTACTS),
                sassyPromptHindi = "Contacts permission के बिना नंबर कैसे ढूँढूँ बॉस? थोड़ा साथ दो!",
                sassyPromptEnglish = "Can't search Contacts without permission, boss! Help me out here."
            )
            ContactResolver.LookupResult.NotFound -> JSONObject()
                .put("result", "not_found")
                .put("query", cleanTarget)
                .put("message", "'$cleanTarget' कॉन्टैक्ट्स में नहीं मिला बॉस।")
        }
    }

    /**
     * Opens Gmail (falling back to the default email app) with pre-filled recipient, subject, and body.
     */
    fun sendGmail(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String
    ): JSONObject {
        val email = recipientEmail.trim()
        if (!isValidEmail(email)) {
            return JSONObject()
                .put("result", "invalid_email")
                .put("recipient_email", email)
                .put("message", "बॉस, '$email' सही ईमेल पता नहीं लग रहा — एक बार ठीक से बोलो!")
        }

        val mailUri = Uri.parse(
            "mailto:${Uri.encode(email)}?subject=${Uri.encode(subject.trim())}&body=${Uri.encode(body.trim())}"
        )
        val gmailIntent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
            setPackage("com.google.android.gm")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedGmail = runCatching {
            context.applicationContext.startActivity(gmailIntent)
            true
        }.getOrDefault(false)

        if (launchedGmail) {
            return JSONObject()
                .put("result", "gmail_opened")
                .put("recipient_email", email)
                .put("message", "Gmail तैयार है बॉस — ईमेल भर दिया, बस Send मार दो!")
        }

        val fallbackIntent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedFallback = runCatching {
            context.applicationContext.startActivity(fallbackIntent)
            true
        }.getOrDefault(false)

        return if (launchedFallback) {
            JSONObject()
                .put("result", "email_app_opened")
                .put("recipient_email", email)
                .put("message", "Gmail नहीं मिला तो डिफ़ॉल्ट मेल ऐप खोल दिया बॉस — ड्राफ़्ट तैयार है!")
        } else {
            JSONObject()
                .put("result", "email_app_unavailable")
                .put("recipient_email", email)
                .put("message", "फ़ोन में कोई मेल ऐप नहीं मिला बॉस।")
        }
    }
}

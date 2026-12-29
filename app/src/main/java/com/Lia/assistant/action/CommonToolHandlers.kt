package com.Lia.assistant.action

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.Lia.assistant.core.FrequentCallersStore
import com.Lia.assistant.core.HindiTimeParser
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.JoyaAlarmScheduler
import com.Lia.assistant.core.JoyaAlarmType
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.ZoyaGlowController
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Shared handlers usable in both Direct and Play flavors for IST clock, AlarmManager voice alarms,
 * automatic frequent-callers Favorites, and launching Google Search.
 */
object CommonToolHandlers {
    fun getCurrentTime(): JSONObject = IstTimeHelper.currentIstJson()

    fun setVoiceAlarm(context: Context, args: JSONObject): JSONObject {
        val phrase = args.optString("time_phrase").trim()
        val hasExplicitHour = args.has("hour_24") && !args.isNull("hour_24")
        val parsed = if (hasExplicitHour) {
            val h = args.optInt("hour_24", -1)
            val m = args.optInt("minute", 0)
            if (h in 0..23 && m in 0..59) {
                com.Lia.assistant.core.ParsedVoiceTime(
                    hour24 = h,
                    minute = m,
                    displayHindi = IstTimeHelper.formatHindiLabel(h, m),
                    isAmbiguous = false
                )
            } else {
                HindiTimeParser.parseVoiceTime(phrase)
            }
        } else {
            HindiTimeParser.parseVoiceTime(phrase)
        }

        if (!parsed.isValid) {
            return JSONObject()
                .put("result", "clarification_required")
                .put("question_hindi", parsed.clarificationQuestionHindi)
        }

        val triggerMs = JoyaAlarmScheduler.schedule(
            context = context,
            type = JoyaAlarmType.VOICE_ALARM,
            hour24 = parsed.hour24,
            minute = parsed.minute,
            spokenLabel = parsed.displayHindi
        )
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, true)
        NovaPreferences.putInt(context, NovaPreferences.Keys.CUSTOM_ALARM_HOUR, parsed.hour24)
        NovaPreferences.putInt(context, NovaPreferences.Keys.CUSTOM_ALARM_MINUTE, parsed.minute)
        NovaPreferences.putString(context, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, parsed.displayHindi)
        ZoyaGlowController.triggerAlert("alarm_reminder", parsed.displayHindi.take(20), holdMs = 3_500L)

        return JSONObject()
            .put("result", "alarm_scheduled")
            .put("hour_24", parsed.hour24)
            .put("minute", parsed.minute)
            .put("display_hindi", parsed.displayHindi)
            .put("trigger_epoch_ms", triggerMs)
            .put("confirmation_hindi", "ठीक है बॉस, ${parsed.displayHindi} उठा दूँगी।")
    }

    fun cancelVoiceAlarm(context: Context): JSONObject {
        JoyaAlarmScheduler.cancel(context, JoyaAlarmType.VOICE_ALARM)
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
        NovaPreferences.putString(context, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
        return JSONObject()
            .put("result", "alarm_cancelled")
            .put("confirmation_hindi", "ठीक है, अलार्म हटा दिया गया है।")
    }

    fun getFrequentCallers(context: Context): JSONObject {
        val favorites = FrequentCallersStore.getFavorites(context)
        return JSONObject()
            .put("result", "ok")
            .put("count", favorites.size)
            .put("favorites", FrequentCallersStore.toJsonArray(favorites))
    }

    fun openGoogleSearch(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("query").trim()
        if (query.isEmpty()) {
            return JSONObject().put("error", "missing_query")
        }
        val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
        return JSONObject()
            .put("result", if (opened) "google_search_opened" else "browser_unavailable")
            .put("query", query)
            .put("url", "https://www.google.com/search?q=$encoded")
    }

    fun runHealthCheck(context: Context): JSONObject =
        com.Lia.assistant.core.JoyaHealthCheck.runAndRecord(context).toJson()

    fun triggerEmergencyCall(context: Context): JSONObject {
        val number = NovaPreferences.getString(
            context,
            NovaPreferences.Keys.EMERGENCY_CONTACT_NUMBER,
            ""
        ).trim()
        val name = NovaPreferences.getString(
            context,
            NovaPreferences.Keys.EMERGENCY_CONTACT_NAME,
            "इमरजेंसी संपर्क"
        ).ifBlank { "इमरजेंसी संपर्क" }
        if (number.isEmpty()) {
            return JSONObject()
                .put("result", "emergency_contact_not_set")
                .put("message_hindi", "इमरजेंसी नंबर सेट नहीं है — कृपया सेटिंग्स में नंबर जोड़ें।")
        }
        val status = CommIntents.placeCallOrDial(context, number)
        return JSONObject()
            .put("result", status)
            .put("name", name)
            .put("message_hindi", "$name को तुरंत कॉल लगाई जा रही है।")
    }

    fun saveCustomCommand(context: Context, args: JSONObject): JSONObject {
        val phrase = args.optString("phrase").trim()
        val actionType = args.optString("action_type", "app")
        val target = args.optString("target").trim()
        if (phrase.isEmpty() || target.isEmpty()) {
            return JSONObject().put("error", "missing_phrase_or_target")
        }
        val updated = com.Lia.assistant.core.CustomCommandStore.upsert(
            context,
            com.Lia.assistant.core.CustomCommand(phrase, actionType, target)
        )
        return JSONObject()
            .put("result", "custom_command_saved")
            .put("phrase", phrase)
            .put("count", updated.size)
            .put("confirmation_hindi", "ठीक है, \"$phrase\" शॉर्टकट सेव कर दिया गया है।")
    }

    fun manageShoppingList(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action", "list").trim().lowercase()
        val item = args.optString("item").trim()
        val current = com.Lia.assistant.core.ShoppingAndExpenseStore.loadShopping(context)
        return when (action) {
            "add" -> {
                val updated = com.Lia.assistant.core.ShoppingAndExpenseStore.addShoppingItem(current, item)
                com.Lia.assistant.core.ShoppingAndExpenseStore.saveShopping(context, updated)
                JSONObject()
                    .put("result", "item_added")
                    .put("item", item)
                    .put("count", updated.size)
                    .put("summary_hindi", com.Lia.assistant.core.ShoppingAndExpenseStore.summarizeShoppingHindi(updated))
            }
            "remove" -> {
                val updated = com.Lia.assistant.core.ShoppingAndExpenseStore.removeShoppingItem(current, item)
                com.Lia.assistant.core.ShoppingAndExpenseStore.saveShopping(context, updated)
                JSONObject()
                    .put("result", "item_removed")
                    .put("item", item)
                    .put("count", updated.size)
                    .put("summary_hindi", com.Lia.assistant.core.ShoppingAndExpenseStore.summarizeShoppingHindi(updated))
            }
            "clear" -> {
                com.Lia.assistant.core.ShoppingAndExpenseStore.saveShopping(context, emptyList())
                JSONObject().put("result", "list_cleared").put("summary_hindi", "ख़रीदारी की सूची साफ़ कर दी गई है।")
            }
            else -> JSONObject()
                .put("result", "ok")
                .put("count", current.size)
                .put("summary_hindi", com.Lia.assistant.core.ShoppingAndExpenseStore.summarizeShoppingHindi(current))
        }
    }

    fun logDailyExpense(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action", "summary").trim().lowercase()
        val current = com.Lia.assistant.core.ShoppingAndExpenseStore.loadExpenses(context)
        val todayKey = IstTimeHelper.currentIstJson().optString("date_iso", "")
        return when (action) {
            "add" -> {
                val amount = args.optDouble("amount", 0.0)
                val note = args.optString("note", "ख़र्च").trim()
                if (amount <= 0.0) return JSONObject().put("error", "invalid_amount")
                val updated = com.Lia.assistant.core.ShoppingAndExpenseStore.addExpense(current, amount, note, todayKey)
                com.Lia.assistant.core.ShoppingAndExpenseStore.saveExpenses(context, updated)
                val todayTotal = com.Lia.assistant.core.ShoppingAndExpenseStore.totalForDate(updated, todayKey)
                val fmtAmt = com.Lia.assistant.core.ShoppingAndExpenseStore.formatRupees(amount)
                val fmtToday = com.Lia.assistant.core.ShoppingAndExpenseStore.formatRupees(todayTotal)
                JSONObject()
                    .put("result", "expense_logged")
                    .put("today_total", fmtToday)
                    .put("summary_hindi", "$fmtAmt ($note) दर्ज किया। आज का कुल: $fmtToday।")
            }
            "clear" -> {
                com.Lia.assistant.core.ShoppingAndExpenseStore.saveExpenses(context, emptyList())
                JSONObject().put("result", "expenses_cleared").put("summary_hindi", "ख़र्च का रिकॉर्ड साफ़ कर दिया गया है।")
            }
            else -> {
                val todayTotal = com.Lia.assistant.core.ShoppingAndExpenseStore.totalForDate(current, todayKey)
                val allTotal = com.Lia.assistant.core.ShoppingAndExpenseStore.totalAll(current)
                val fmtToday = com.Lia.assistant.core.ShoppingAndExpenseStore.formatRupees(todayTotal)
                val fmtAll = com.Lia.assistant.core.ShoppingAndExpenseStore.formatRupees(allTotal)
                JSONObject()
                    .put("result", "ok")
                    .put("today_total", fmtToday)
                    .put("all_total", fmtAll)
                    .put("count", current.size)
                    .put("summary_hindi", "आज का कुल ख़र्च $fmtToday है (कुल रिकॉर्ड: $fmtAll)।")
            }
        }
    }

    fun getActionLog(context: Context): JSONObject {
        val logs = com.Lia.assistant.core.JoyaActionLogAndMemory.loadActionLogs(context).take(6)
        val arr = org.json.JSONArray()
        logs.forEach { e -> arr.put(JSONObject().put("action", e.action).put("detail", e.detail)) }
        return JSONObject()
            .put("result", "ok")
            .put("count", logs.size)
            .put("recent", arr)
    }

    fun recordVoiceCorrection(context: Context, args: JSONObject): JSONObject {
        val wrong = args.optString("wrong_text").trim()
        val correct = args.optString("correct_text").trim()
        if (wrong.isEmpty() || correct.isEmpty()) return JSONObject().put("error", "missing_fields")
        val updated = com.Lia.assistant.core.JoyaActionLogAndMemory.saveCorrection(context, wrong, correct)
        return JSONObject()
            .put("result", "correction_saved")
            .put("count", updated.size)
            .put("confirmation_hindi", "ठीक है, अगली बार \"$correct\" सही समझूँगी।")
    }

    fun getSessionDiagnostics(): JSONObject = JSONObject()
        .put("result", "ok")
        .put("summary_hindi", com.Lia.assistant.voice.VoiceSessionManager.getSessionDiagnosticsLine())

    fun getConnectionReport(context: Context): JSONObject {
        val todayKey = IstTimeHelper.currentIstJson().optString("date_iso", "")
        val events = com.Lia.assistant.core.ConnectionLogStore.load(context)
        val count = com.Lia.assistant.core.ConnectionLogStore.countForDate(events, todayKey)
        val report = com.Lia.assistant.core.ConnectionLogStore.buildTodayReportHindi(events, todayKey)
        return JSONObject()
            .put("result", "ok")
            .put("drops_today", count)
            .put("network_type", com.Lia.assistant.voice.NetworkResilience.networkTypeLabel(context))
            .put("summary_hindi", report)
    }

    fun saveUserRule(context: Context, args: JSONObject): JSONObject {
        val rule = args.optString("rule").trim()
        if (rule.length < 3) return JSONObject().put("error", "rule_too_short")
        val updated = com.Lia.assistant.core.UserDoNotRulesStore.save(context, rule)
        return JSONObject()
            .put("result", "rule_saved")
            .put("count", updated.size)
            .put("confirmation_hindi", "ठीक है, याद रखूँगी — ऐसा नहीं करूँगी।")
    }

    fun listUserRules(context: Context): JSONObject {
        val rules = com.Lia.assistant.core.UserDoNotRulesStore.load(context)
        val arr = org.json.JSONArray()
        rules.forEach { arr.put(it) }
        return JSONObject()
            .put("result", "ok")
            .put("count", rules.size)
            .put("rules", arr)
    }

    fun getMessageReports(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("query").trim()
        val todayKey = IstTimeHelper.currentIstJson().optString("date_iso", "")
        val all = com.Lia.assistant.core.MessageAssistantStore.loadReports(context)
        val filtered = when (query.lowercase()) {
            "", "today" -> com.Lia.assistant.core.MessageAssistantStore.sortUrgencyFirst(
                all.filter { todayKey.isEmpty() || it.dateKeyIst == todayKey }
            )
            "urgent" -> com.Lia.assistant.core.MessageAssistantStore.sortUrgencyFirst(
                all.filter { it.isVip || it.riskLevel.priority >= 3 }
            )
            else -> com.Lia.assistant.core.MessageAssistantStore.searchReports(all, query)
        }
        val items = org.json.JSONArray()
        filtered.take(8).forEach { e ->
            items.put(
                JSONObject()
                    .put("sender", e.sender)
                    .put("app", e.appLabel)
                    .put("risk", e.riskLevel.labelHindi)
                    .put("summary_5line", com.Lia.assistant.core.MessageAssistantStore.buildCompactSummaryHindi(e))
            )
        }
        return JSONObject()
            .put("result", "ok")
            .put("count", filtered.size)
            .put("daily_summary_hindi", com.Lia.assistant.core.MessageAssistantStore.buildDailySummaryHindi(all, todayKey))
            .put("reports", items)
    }

    fun setAssistantAwayMode(context: Context, args: JSONObject): JSONObject {
        val enabled = args.optBoolean("enabled", false)
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.AWAY_MODE_ENABLED, enabled)
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.WHATSAPP_AUTO_REPLY_ENABLED, enabled)
        val current = com.Lia.assistant.core.MessageAssistantStore.loadConfig(context)
        val mins = if (args.has("minutes")) args.optInt("minutes", current.sessionMinutes).coerceIn(5, 10) else current.sessionMinutes
        val tone = if (args.has("tone")) com.Lia.assistant.core.AssistantReplyTone.fromStored(args.optString("tone")) else current.tone
        com.Lia.assistant.core.MessageAssistantStore.saveConfig(context, current.copy(sessionMinutes = mins, tone = tone))
        if (!enabled) com.Lia.assistant.core.MessageAssistantStore.resetSessionsForOwnerReturn()
        return JSONObject()
            .put("result", if (enabled) "away_mode_enabled" else "away_mode_disabled")
            .put("minutes", mins)
            .put("tone", tone.name)
            .put(
                "confirmation_hindi",
                if (enabled) "ठीक है, आपका मैसेज असिस्टेंट चालू है ($mins मिनट तक संभालेगा)।"
                else "ठीक है, मैसेज असिस्टेंट बंद कर दिया गया है।"
            )
    }

    fun manageAssistantRule(context: Context, args: JSONObject): JSONObject {
        val listType = args.optString("list_type").trim().lowercase()
        val value = args.optString("value").trim()
        val action = args.optString("action", "add").trim().lowercase()
        if (value.isEmpty()) return JSONObject().put("error", "missing_value")
        val cfg = com.Lia.assistant.core.MessageAssistantStore.loadConfig(context)
        val updated = when (listType) {
            "vip" -> cfg.copy(
                vipSenders = if (action == "remove") cfg.vipSenders.filterNot { it.equals(value, true) }
                else (cfg.vipSenders + value).distinct()
            )
            "blocked" -> cfg.copy(
                blockedSenders = if (action == "remove") cfg.blockedSenders.filterNot { it.equals(value, true) }
                else (cfg.blockedSenders + value).distinct()
            )
            "urgent_word" -> cfg.copy(
                urgentKeywords = if (action == "remove") cfg.urgentKeywords.filterNot { it.equals(value, true) }
                else (cfg.urgentKeywords + value).distinct()
            )
            "app" -> cfg.copy(
                allowedApps = if (action == "remove") cfg.allowedApps - value else cfg.allowedApps + value
            )
            else -> return JSONObject().put("error", "invalid_list_type")
        }
        com.Lia.assistant.core.MessageAssistantStore.saveConfig(context, updated)
        return JSONObject()
            .put("result", "rule_updated")
            .put("list_type", listType)
            .put("value", value)
            .put("action", action)
    }

    fun clearMessageReports(context: Context): JSONObject {
        com.Lia.assistant.core.MessageAssistantStore.clearReports(context)
        return JSONObject()
            .put("result", "reports_cleared")
            .put("confirmation_hindi", "सारी संदेश रिपोर्ट हटा दी गई हैं।")
    }

    fun previewOuterTheme(args: JSONObject): JSONObject {
        val query = args.optString("theme_query").trim()
        val preset = com.Lia.assistant.core.OuterScreenAppearanceStore.findPresetByQuery(query)
            ?: return JSONObject()
                .put("result", "theme_not_found")
                .put("message_hindi", "यह रंग-रूप नहीं मिला — लाल, नीली, हरी, काली (OLED), तिरंगा, दिवाली, होली, या बुज़ुर्ग थीम बोलकर बताइए।")
        val hourIst = java.time.ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour
        val brightWarn = com.Lia.assistant.core.OuterScreenAppearanceStore.isTooBrightForNight(preset, hourIst)
        return JSONObject()
            .put("result", "preview_ready")
            .put("theme_id", preset.id)
            .put("theme_name", preset.nameHindi)
            .put("night_brightness_warning", brightWarn)
            .put("ask_once_hindi", com.Lia.assistant.core.OuterScreenAppearanceStore.previewQuestionHindi(preset, brightWarn))
    }

    fun applyOuterTheme(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("theme_query").trim()
        val confirmed = args.optBoolean("confirmed", false)
        val preset = com.Lia.assistant.core.OuterScreenAppearanceStore.findPresetByQuery(query)
            ?: return JSONObject().put("result", "theme_not_found")
        if (!confirmed) {
            return previewOuterTheme(args)
        }
        val current = com.Lia.assistant.core.OuterScreenAppearanceStore.loadConfig(context)
        val clockRaw = args.optString("clock_style").trim().uppercase()
        val clockStyle = runCatching {
            if (clockRaw.isNotEmpty()) com.Lia.assistant.core.OuterClockStyle.valueOf(clockRaw) else current.clockStyle
        }.getOrDefault(current.clockStyle)
        com.Lia.assistant.core.OuterScreenAppearanceStore.saveConfig(
            context,
            current.copy(themeId = preset.id, clockStyle = clockStyle),
            pushUndoHistory = true
        )
        return JSONObject()
            .put("result", "theme_applied")
            .put("theme_id", preset.id)
            .put("theme_name", preset.nameHindi)
            .put("confirmation_hindi", "लगा दिया गया है: ${preset.nameHindi}। पसंद न आए तो \"पहले जैसा करो\" कहें।")
            .put("os_limit_note", "Android की सिस्टम लॉक स्क्रीन और स्टेटस बार को बदलने के लिए फ़ोन की डिस्प्ले/वॉलपेपर सेटिंग की अनुमति लगती है।")
    }

    fun undoOuterTheme(context: Context): JSONObject {
        val restored = com.Lia.assistant.core.OuterScreenAppearanceStore.undoLast(context)
            ?: com.Lia.assistant.core.OuterScreenAppearanceStore.resetToDefault(context)
        val name = com.Lia.assistant.core.OuterScreenAppearanceStore.presetById(restored.themeId).nameHindi
        return JSONObject()
            .put("result", "restored_previous")
            .put("theme_name", name)
            .put("confirmation_hindi", "पहले जैसा कर दिया गया है: $name।")
    }

    fun setOuterAutoRotate(context: Context, args: JSONObject): JSONObject {
        val enabled = args.optBoolean("enabled", false)
        val current = com.Lia.assistant.core.OuterScreenAppearanceStore.loadConfig(context)
        val sec = if (args.has("interval_seconds")) {
            args.optInt("interval_seconds", current.autoRotateIntervalSec).coerceIn(5, 86_400)
        } else current.autoRotateIntervalSec
        com.Lia.assistant.core.OuterScreenAppearanceStore.saveConfig(
            context,
            current.copy(autoRotateEnabled = enabled, autoRotateIntervalSec = sec),
            pushUndoHistory = true
        )
        return JSONObject()
            .put("result", if (enabled) "auto_rotate_on" else "auto_rotate_off")
            .put("interval_seconds", sec)
            .put(
                "confirmation_hindi",
                if (enabled) "ठीक है, अब हर $sec सेकंड में बिना पूछे नया रंग-रूप बदलता रहेगा। कभी भी रोक सकते हैं।"
                else "अपने आप रंग-रूप बदलना रोक दिया गया है।"
            )
    }

    fun previewAppTheme(args: JSONObject): JSONObject {
        val query = args.optString("theme_query").trim()
        val preset = com.Lia.assistant.core.AppThemeStudioStore.findByQuery(query)
            ?: return JSONObject()
                .put("result", "theme_not_found")
                .put("message_hindi", "यह थीम नहीं मिली — लाल, नीला, हरा, पीला, बैंगनी, काला (AMOLED), अख़बार, दिवाली, होली, ईद, क्रिसमस, तिरंगा, बरसात या पढ़ने का पेपर मोड बोलिए।")
        val hourIst = runCatching { java.time.ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour }.getOrDefault(12)
        val ratio = com.Lia.assistant.core.AppThemeStudioStore.contrastRatio(preset.textPrimaryArgb, preset.backgroundArgb)
        val warnings = com.Lia.assistant.core.AppThemeStudioStore.readabilityWarningsHindi(preset, hourIst)
        return JSONObject()
            .put("result", "preview_ready")
            .put("theme_id", preset.id)
            .put("theme_name", preset.nameHindi)
            .put("contrast_ratio", String.format(java.util.Locale.US, "%.1f", ratio))
            .put("warnings", org.json.JSONArray(warnings))
            .put("has_red_green_pair", preset.hasRedGreenPair)
            .put("symbol_hint", preset.symbolHint)
            .put("ask_once_hindi", com.Lia.assistant.core.AppThemeStudioStore.previewAskOnceHindi(preset, hourIst))
    }

    fun applyAppTheme(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("theme_query").trim()
        val confirmed = args.optBoolean("confirmed", false)
        val preset = com.Lia.assistant.core.AppThemeStudioStore.findByQuery(query)
            ?: return JSONObject().put("result", "theme_not_found")
        if (!confirmed) {
            return previewAppTheme(args)
        }
        val current = com.Lia.assistant.core.AppThemeStudioStore.loadConfig(context)
        val fontRaw = args.optString("font_scale").trim()
        val shapeRaw = args.optString("shape_style").trim()
        val nextFont = if (fontRaw.isNotEmpty()) com.Lia.assistant.core.AppFontScale.fromStored(fontRaw) else current.fontScale
        val nextShape = if (shapeRaw.isNotEmpty()) com.Lia.assistant.core.AppShapeStyle.fromStored(shapeRaw) else current.shapeStyle
        val isFestival = preset.categoryHindi == "त्योहार"
        val nextNonFest = if (isFestival) current.lastNonFestivalThemeId else preset.id
        com.Lia.assistant.core.AppThemeStudioStore.saveConfig(
            context,
            current.copy(
                enabled = true,
                themeId = preset.id,
                fontScale = nextFont,
                shapeStyle = nextShape,
                readingPaperMode = preset.id == "reading_paper",
                lastNonFestivalThemeId = nextNonFest
            ),
            pushUndo = true
        )
        return JSONObject()
            .put("result", "theme_applied")
            .put("theme_id", preset.id)
            .put("theme_name", preset.nameHindi)
            .put("font_scale", nextFont.name)
            .put("shape_style", nextShape.name)
            .put("confirmation_hindi", "लगा दिया गया है: ${preset.nameHindi}। पसंद न आए तो \"पहले जैसा करो\" कहिए।")
            .put("os_limit_note", "ऐप के अंदर के रंग, अक्षर और आकार तुरंत बदलते हैं; फ़ोन का सिस्टम वॉलपेपर, रिंगटोन या लॉन्चर ग्रिड बदलने के लिए फ़ोन की सेटिंग की अनुमति लगती है।")
    }

    fun undoAppTheme(context: Context): JSONObject {
        val restored = com.Lia.assistant.core.AppThemeStudioStore.undo(context)
            ?: com.Lia.assistant.core.AppThemeStudioStore.resetAll(context)
        val name = com.Lia.assistant.core.AppThemeStudioStore.presetById(restored.themeId).nameHindi
        return JSONObject()
            .put("result", "restored_previous")
            .put("theme_id", restored.themeId)
            .put("theme_name", name)
            .put("confirmation_hindi", "पहले जैसा कर दिया गया है: $name।")
    }

    fun resetAppTheme(context: Context): JSONObject {
        com.Lia.assistant.core.AppThemeStudioStore.resetAll(context)
        return JSONObject()
            .put("result", "reset_default")
            .put("confirmation_hindi", "ऐप का रंग-रूप डिफ़ॉल्ट (जोया पर्ल) पर रीसेट कर दिया गया है।")
    }

    fun inspectInstalledApps(context: Context, args: JSONObject): JSONObject {
        val filter = args.optString("filter", "all").trim().lowercase()
        val query = args.optString("query").trim()
        val all = com.Lia.assistant.core.AppManagerCore.listInstalledApps(context)
        val filtered = when (filter) {
            "largest" -> all.sortedByDescending { it.apkSizeBytes }
            "recent" -> all.sortedByDescending { it.firstInstallTimeMs }
            "high_permissions" -> all.filter { it.requestedPermissionsCount >= com.Lia.assistant.core.AppManagerCore.HIGH_PERMISSION_COUNT }
                .sortedByDescending { it.requestedPermissionsCount }
            "system" -> all.filter { it.isSystemApp }
            "duplicates" -> com.Lia.assistant.core.AppManagerCore.findDuplicateLabelApps(all)
            "search" -> if (query.isEmpty()) all else all.filter {
                it.label.contains(query, true) || it.packageName.contains(query, true)
            }
            else -> all
        }
        val storage = com.Lia.assistant.core.AppManagerCore.getStorageSummary()
        val net = com.Lia.assistant.core.AppManagerCore.getNetworkTransportInfo(context)
        return JSONObject()
            .put("result", "ok")
            .put("total_installed", all.size)
            .put("matched_count", filtered.size)
            .put("network", net.labelHindi)
            .put("free_gb", String.format(java.util.Locale.US, "%.1f", storage.freeGb))
            .put("low_storage_warning", storage.isLowStorage)
            .put("apps", com.Lia.assistant.core.AppManagerCore.appsToJsonArray(filtered, limit = 15))
    }

    fun manageAppAction(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase()
        val target = args.optString("target").trim()
        val confirmed = args.optBoolean("confirmed", false)
        if (action == "open_updates") {
            val ok = com.Lia.assistant.core.AppManagerCore.openPlayStoreUpdates(context)
            return JSONObject()
                .put("result", if (ok) "play_store_updates_opened" else "play_store_unavailable")
                .put("message_hindi", if (ok) "Play Store अपडेट वाला पेज खोल दिया है। अपडेट बटन आप ख़ुद दबा दीजिए।" else "Play Store नहीं खुल पाया।")
        }
        if (target.isEmpty()) return JSONObject().put("error", "missing_target")
        val blocked = com.Lia.assistant.core.AppManagerCore.isBlockedAppOrQuery(target)
        if (blocked != null && (action == "update_page" || action == "reinstall")) {
            return JSONObject().put("result", "blocked_unsafe_app").put("warning_hindi", blocked)
        }
        val entry = com.Lia.assistant.core.AppManagerCore.findInstalledApp(context, target)
        val pkg = entry?.packageName ?: target
        val display = entry?.label ?: target
        return when (action) {
            "open_info" -> {
                val ok = com.Lia.assistant.core.AppManagerCore.openAppInfoSettings(context, pkg)
                JSONObject()
                    .put("result", if (ok) "app_info_opened" else "app_not_found")
                    .put("app", display)
                    .put("message_hindi", if (ok) "$display की जानकारी वाला पेज खोल दिया है — यहाँ से permissions, कैश, डेटा और ज़बरदस्ती बंद कर सकते हैं।" else "$display नहीं मिला।")
            }
            "update_page", "reinstall" -> {
                val ok = com.Lia.assistant.core.AppManagerCore.openPlayStoreApp(context, pkg)
                JSONObject()
                    .put("result", if (ok) "play_store_opened" else "play_store_unavailable")
                    .put("app", display)
                    .put("message_hindi", if (ok) "$display का Play Store पेज खोल दिया है — अब स्क्रीन पर Install/Update बटन दबा दीजिए।" else "Play Store नहीं खुल पाया।")
            }
            "uninstall" -> {
                if (entry == null) {
                    return JSONObject().put("result", "app_not_found").put("message_hindi", "$target नाम का ऐप फ़ोन पर नहीं मिला।")
                }
                if (!confirmed) {
                    val sysWarn = if (entry.isSystemApp) "यह सिस्टम ऐप है — इसे हटाने के बजाय Disable करना बेहतर रहेगा। " else ""
                    return JSONObject()
                        .put("result", "confirmation_required")
                        .put("app", display)
                        .put("is_system", entry.isSystemApp)
                        .put("apk_size", com.Lia.assistant.core.AppManagerCore.formatBytes(entry.apkSizeBytes))
                        .put("ask_hindi", "${sysWarn}अनइंस्टॉल करने से $display का डेटा जा सकता है (पहले बैकअप जाँच लें)। क्या आप इसे हटाना चाहते हैं, हाँ या नहीं?")
                }
                val ok = com.Lia.assistant.core.AppManagerCore.openAppUninstall(context, entry.packageName)
                JSONObject()
                    .put("result", if (ok) "uninstall_dialog_opened" else "uninstall_unavailable")
                    .put("app", display)
                    .put("message_hindi", if (ok) "अब स्क्रीन पर Uninstall बटन दबा दीजिए।" else "अनइंस्टॉल स्क्रीन नहीं खुल पाई।")
            }
            else -> JSONObject().put("error", "unknown_app_action")
        }
    }

    fun checkDownloadSafety(context: Context, args: JSONObject): JSONObject {
        val raw = args.optString("url_or_query").trim()
        val sizeMb = args.optDouble("size_mb", 0.0)
        val net = com.Lia.assistant.core.AppManagerCore.getNetworkTransportInfo(context)
        val res = com.Lia.assistant.core.AppManagerCore.checkDownloadSafety(raw, sizeMb, net.isMobile)
        val storage = com.Lia.assistant.core.AppManagerCore.getStorageSummary()
        return JSONObject()
            .put("result", if (res.allowed) "checked" else "blocked_unsafe")
            .put("allowed", res.allowed)
            .put("blocked_reason_hindi", res.blockedReasonHindi)
            .put("is_https", res.isHttps)
            .put("is_trusted_source", res.isTrustedSource)
            .put("is_banking_or_upi", res.isBankingOrUpi)
            .put("network", net.labelHindi)
            .put("low_storage", storage.isLowStorage)
            .put("eta_hindi", com.Lia.assistant.core.AppManagerCore.estimateDownloadTimeHindi(sizeMb, net.isWifi))
            .put("warnings_hindi", org.json.JSONArray(res.warningsHindi))
    }

    fun openChromeOrDownloads(context: Context, args: JSONObject): JSONObject {
        val mode = args.optString("mode").trim().lowercase()
        val q = args.optString("query_or_url").trim()
        return when (mode) {
            "downloads" -> {
                val ok = com.Lia.assistant.core.AppManagerCore.openDownloadsManager(context)
                JSONObject().put("result", if (ok) "downloads_opened" else "unavailable")
                    .put("message_hindi", if (ok) "डाउनलोड की गई फ़ाइलों की सूची खोल दी है।" else "डाउनलोड फ़ोल्डर नहीं खुल पाया।")
            }
            "unknown_sources" -> {
                val ok = com.Lia.assistant.core.AppManagerCore.openUnknownSourcesSettings(context)
                JSONObject().put("result", if (ok) "settings_opened" else "unavailable")
                    .put("message_hindi", if (ok) "APK इंस्टॉल की अनुमति वाली सेटिंग खोल दी है। सिर्फ़ भरोसेमंद स्रोत के लिए चालू करें।" else "सेटिंग नहीं खुल पाई।")
            }
            "play_protect" -> {
                val ok = com.Lia.assistant.core.AppManagerCore.openPlayProtectOrSecurity(context)
                JSONObject().put("result", if (ok) "security_opened" else "unavailable")
                    .put("message_hindi", if (ok) "सुरक्षा / Play Protect सेटिंग खोल दी है।" else "सेटिंग नहीं खुल पाई।")
            }
            "open_url", "search" -> {
                if (q.isEmpty()) return JSONObject().put("error", "missing_query_or_url")
                val safety = com.Lia.assistant.core.AppManagerCore.checkDownloadSafety(q)
                if (!safety.allowed) {
                    return JSONObject().put("result", "blocked_unsafe").put("warning_hindi", safety.blockedReasonHindi)
                }
                val ok = com.Lia.assistant.core.AppManagerCore.openChromeSearchOrUrl(context, q)
                JSONObject()
                    .put("result", if (ok) "chrome_opened" else "browser_unavailable")
                    .put("is_https", safety.isHttps)
                    .put("warnings_hindi", org.json.JSONArray(safety.warningsHindi))
                    .put("message_hindi", if (ok) "Chrome में खोल दिया है।" else "ब्राउज़र नहीं खुल पाया।")
            }
            else -> JSONObject().put("error", "unknown_mode")
        }
    }

    fun getAppRecommendations(args: JSONObject): JSONObject {
        val category = args.optString("category").trim()
        val items = com.Lia.assistant.core.AppManagerCore.curatedRecommendations(category)
        val arr = org.json.JSONArray()
        items.forEach { (name, why) -> arr.put(JSONObject().put("name", name).put("note", why)) }
        return JSONObject()
            .put("result", "ok")
            .put("category", category)
            .put("recommendations", arr)
    }

    fun placeSmartCall(context: Context, args: JSONObject): JSONObject {
        val rawTarget = args.optString("target").trim()
        val isEmergency = args.optBoolean("is_emergency", false) ||
            rawTarget == com.Lia.assistant.core.CallAssistantStore.EMERGENCY_NUMBER_INDIA ||
            rawTarget.equals("आपातकाल", true) || rawTarget.equals("मदद", true)
        val speakerOn = args.optBoolean("speaker_on", false)
        val confirmed = args.optBoolean("confirmed", false)
        val cfg = com.Lia.assistant.core.CallAssistantStore.loadConfig(context)

        if (isEmergency) {
            val status = CommIntents.placeCallOrDial(context, com.Lia.assistant.core.CallAssistantStore.EMERGENCY_NUMBER_INDIA)
            if (speakerOn) com.Lia.assistant.core.CallAssistantStore.adjustCallAudio(context, "speaker_on")
            return JSONObject()
                .put("result", status)
                .put("number", com.Lia.assistant.core.CallAssistantStore.EMERGENCY_NUMBER_INDIA)
                .put("message_hindi", "आपातकालीन नंबर 112 तुरंत लगाया जा रहा है।")
        }
        if (rawTarget.isEmpty()) return JSONObject().put("error", "missing_target")

        val resolvedPair = when {
            rawTarget.equals("last", true) || rawTarget.contains("आख़िरी") -> {
                if (cfg.lastDialedNumber.isBlank()) {
                    return JSONObject().put("result", "no_last_number").put("message_hindi", "पिछला कोई डायल किया नंबर सेव नहीं है।")
                }
                (cfg.lastDialedName.ifBlank { cfg.lastDialedNumber }) to cfg.lastDialedNumber
            }
            rawTarget.all { it.isDigit() || it in "+- ()" } -> rawTarget to rawTarget
            else -> when (val lookup = ContactResolver.lookup(context, rawTarget)) {
                is ContactResolver.LookupResult.Found -> lookup.name to lookup.number
                ContactResolver.LookupResult.NoPermission -> return JSONObject().put("result", "contacts_permission_required")
                ContactResolver.LookupResult.NotFound -> return JSONObject().put("result", "contact_not_found").put("query", rawTarget)
                is ContactResolver.LookupResult.Ambiguous -> return JSONObject()
                    .put("result", "contact_ambiguous")
                    .put("message_hindi", "$rawTarget नाम के कई लोग मिले — बताइए कौन-सा नंबर लगाऊँ?")
            }
        }
        val (name, number) = resolvedPair

        if (cfg.childSafeOnlyAllowed && cfg.childAllowedCallers.none { it.equals(name, true) }) {
            return JSONObject()
                .put("result", "blocked_by_child_mode")
                .put("message_hindi", "बच्चों का सुरक्षित कॉल मोड चालू है — सिर्फ़ तय लोगों को ही कॉल लग सकती है।")
        }

        if (com.Lia.assistant.core.CallAssistantStore.isInternationalNumber(number) && !confirmed) {
            return JSONObject()
                .put("result", "confirmation_required_international")
                .put("number", number)
                .put("ask_hindi", "यह अंतरराष्ट्रीय नंबर ($number) है और इसमें ज़्यादा खर्च लग सकता है। क्या मैं लगाऊँ, हाँ या नहीं?")
        }
        val isRawNumber = rawTarget.all { it.isDigit() || it in "+- ()" }
        if (isRawNumber && !confirmed) {
            return JSONObject()
                .put("result", "confirmation_required_number")
                .put("number", number)
                .put("ask_hindi", "नंबर है $number। क्या मैं यह कॉल लगाऊँ, हाँ या नहीं?")
        }

        val hourIst = runCatching { java.time.ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour }.getOrDefault(12)
        val nightWarn = com.Lia.assistant.core.CallAssistantStore.getNightCallWarningHindi(
            hourIst = hourIst,
            callerName = name,
            vipList = cfg.vipCallers,
            startHour = cfg.quietStartHour,
            endHour = cfg.quietEndHour
        )
        if (nightWarn != null && !confirmed) {
            return JSONObject()
                .put("result", "confirmation_required_night")
                .put("name", name)
                .put("number", number)
                .put("ask_hindi", nightWarn)
        }

        val batteryWarn = com.Lia.assistant.core.CallAssistantStore.getBatteryWarningHindi(context)
        val status = CommIntents.placeCallOrDial(context, number)
        com.Lia.assistant.core.CallAssistantStore.recordLastDialed(context, name, number)
        if (speakerOn) com.Lia.assistant.core.CallAssistantStore.adjustCallAudio(context, "speaker_on")
        return JSONObject()
            .put("result", status)
            .put("name", name)
            .put("number", number)
            .put("battery_warning_hindi", batteryWarn.orEmpty())
            .put("apology_sms_template", com.Lia.assistant.core.CallAssistantStore.buildCallApologySmsHindi())
            .put("message_hindi", buildString {
                append("$name को कॉल लगाई जा रही है।")
                if (batteryWarn != null) append(" $batteryWarn")
            })
    }

    fun setCallAssistantMode(context: Context, args: JSONObject): JSONObject {
        val cur = com.Lia.assistant.core.CallAssistantStore.loadConfig(context)
        val next = cur.copy(
            answerForMeEnabled = if (args.has("answer_for_me")) args.optBoolean("answer_for_me") else cur.answerForMeEnabled,
            answerMaxMinutes = if (args.has("max_minutes")) args.optInt("max_minutes", cur.answerMaxMinutes).coerceIn(10, 20) else cur.answerMaxMinutes,
            seniorCallMode = if (args.has("senior_mode")) args.optBoolean("senior_mode") else cur.seniorCallMode,
            driveHandsFreeOnly = if (args.has("drive_mode")) args.optBoolean("drive_mode") else cur.driveHandsFreeOnly,
            childSafeOnlyAllowed = if (args.has("child_safe_mode")) args.optBoolean("child_safe_mode") else cur.childSafeOnlyAllowed
        )
        com.Lia.assistant.core.CallAssistantStore.saveConfig(context, next)
        return JSONObject()
            .put("result", "updated")
            .put("answer_for_me", next.answerForMeEnabled)
            .put("max_minutes", next.answerMaxMinutes)
            .put("greeting_disclosure", com.Lia.assistant.core.CallAssistantStore.buildAnswerForMeGreetingHindi())
            .put("honesty_note", "Android सामान्य ऐप को सेल्यूलर कॉल के अंदर आवाज़ डालने से रोकता है; पूरा ऑटो-आंसर केवल Default Dialer InCallService पर ही चलता है।")
    }

    fun manageCallVipAndLists(context: Context, args: JSONObject): JSONObject {
        val listType = args.optString("list_type").trim().lowercase()
        val action = args.optString("action", "list").trim().lowercase()
        val value = args.optString("value").trim()
        val note = args.optString("note").trim()
        val cur = com.Lia.assistant.core.CallAssistantStore.loadConfig(context)
        if (listType == "callback_later") {
            return when (action) {
                "add" -> {
                    val updated = com.Lia.assistant.core.CallAssistantStore.addCallLater(context, value, "", note)
                    JSONObject().put("result", "saved").put("count", updated.size)
                        .put("message_hindi", "$value को 'बाद में कॉल करें' सूची में लिख लिया है।")
                }
                "remove" -> {
                    val updated = com.Lia.assistant.core.CallAssistantStore.removeCallLater(context, value)
                    JSONObject().put("result", "removed").put("count", updated.size)
                }
                else -> {
                    val items = com.Lia.assistant.core.CallAssistantStore.loadCallLater(context)
                    val arr = org.json.JSONArray()
                    items.forEach { arr.put(JSONObject().put("name", it.name).put("note", it.note)) }
                    JSONObject().put("result", "ok").put("count", items.size).put("items", arr)
                }
            }
        }
        val currentList = when (listType) {
            "vip" -> cur.vipCallers
            "office" -> cur.officeCallers
            "child_allowed" -> cur.childAllowedCallers
            else -> return JSONObject().put("error", "invalid_list_type")
        }
        val updated = when (action) {
            "add" -> if (value.isNotEmpty()) (currentList + value).distinct() else currentList
            "remove" -> currentList.filterNot { it.equals(value, true) }
            else -> currentList
        }
        if (action == "add" || action == "remove") {
            val nextCfg = when (listType) {
                "vip" -> cur.copy(vipCallers = updated)
                "office" -> cur.copy(officeCallers = updated)
                else -> cur.copy(childAllowedCallers = updated)
            }
            com.Lia.assistant.core.CallAssistantStore.saveConfig(context, nextCfg)
        }
        return JSONObject()
            .put("result", "ok")
            .put("list_type", listType)
            .put("items", org.json.JSONArray(updated))
    }

    fun logOrListCallReports(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action", "list_unread").trim().lowercase()
        return when (action) {
            "save" -> {
                val entry = com.Lia.assistant.core.CallReportEntry(
                    id = java.util.UUID.randomUUID().toString(),
                    callerName = args.optString("caller_name").trim(),
                    number = args.optString("number").trim(),
                    isHiddenNumber = args.optBoolean("is_hidden", false),
                    timestampMs = System.currentTimeMillis(),
                    durationSeconds = args.optInt("duration_seconds", 0),
                    summary = args.optString("summary").trim(),
                    actionItem = args.optString("action_item").trim(),
                    needsAction = args.optBoolean("needs_action", false),
                    isUrgent = args.optBoolean("is_urgent", false)
                )
                val updated = com.Lia.assistant.core.CallAssistantStore.addReport(context, entry)
                JSONObject()
                    .put("result", "report_saved")
                    .put("count", updated.size)
                    .put("compact_hindi", com.Lia.assistant.core.CallAssistantStore.buildCompactReportHindi(entry))
            }
            "mark_read" -> {
                val updated = com.Lia.assistant.core.CallAssistantStore.markAllReportsRead(context)
                JSONObject().put("result", "marked_read").put("count", updated.size)
            }
            "clear" -> {
                com.Lia.assistant.core.CallAssistantStore.clearReports(context)
                JSONObject().put("result", "cleared").put("message_hindi", "सारी कॉल रिपोर्ट मिटा दी गई हैं।")
            }
            else -> {
                val all = com.Lia.assistant.core.CallAssistantStore.loadReports(context)
                val list = if (action == "list_unread") all.filterNot { it.isRead } else all
                val sorted = list.sortedWith(compareByDescending<com.Lia.assistant.core.CallReportEntry> { it.isUrgent || it.needsAction }.thenByDescending { it.timestampMs })
                val arr = org.json.JSONArray()
                sorted.take(10).forEach {
                    arr.put(JSONObject().put("compact_hindi", com.Lia.assistant.core.CallAssistantStore.buildCompactReportHindi(it)).put("is_urgent", it.isUrgent))
                }
                JSONObject().put("result", "ok").put("count", sorted.size).put("reports", arr)
            }
        }
    }

    fun checkCallScamAndAudio(context: Context, args: JSONObject): JSONObject {
        val mode = args.optString("mode").trim().lowercase()
        return if (mode == "audio") {
            val (ok, msg) = com.Lia.assistant.core.CallAssistantStore.adjustCallAudio(context, args.optString("audio_action"))
            JSONObject().put("result", if (ok) "ok" else "failed").put("message_hindi", msg)
        } else {
            val warns = com.Lia.assistant.core.CallAssistantStore.detectCallScamWarningsHindi(args.optString("transcript_text"))
            JSONObject()
                .put("result", "checked")
                .put("is_suspicious", warns.isNotEmpty())
                .put("warnings_hindi", org.json.JSONArray(warns))
        }
    }

    fun openCallSystemScreen(context: Context, args: JSONObject): JSONObject {
        val screen = args.optString("screen").trim()
        val ok = com.Lia.assistant.core.CallAssistantStore.openCallSystemScreen(
            context,
            screen,
            args.optString("title"),
            args.optString("notes")
        )
        return JSONObject()
            .put("result", if (ok) "opened" else "unavailable")
            .put("screen", screen)
    }

    fun routeTaskToApp(context: Context, args: JSONObject): JSONObject {
        val task = args.optString("task_phrase").trim()
        val confirmed = args.optBoolean("confirmed", false)
        val suggestion = com.Lia.assistant.core.UniversalAppControlStore.inferLikelyAppForTask(task)
        if (!confirmed) {
            return JSONObject()
                .put("result", "confirmation_required")
                .put("suggested_app", suggestion.appLabel)
                .put("package_name", suggestion.packageName)
                .put("ask_hindi", suggestion.askHindi)
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(suggestion.packageName)
        if (launchIntent == null) {
            return JSONObject()
                .put("result", "app_not_installed")
                .put("suggested_app", suggestion.appLabel)
                .put("ask_hindi", "${suggestion.appLabel} फ़ोन में नहीं है। क्या मैं Play Store खोल दूँ? Install बटन आप ख़ुद दबाएँगे।")
        }
        val opened = runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.applicationContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
        return JSONObject()
            .put("result", if (opened) "opened" else "failed")
            .put("app", suggestion.appLabel)
            .put("message_hindi", if (opened) "${suggestion.appLabel} खोल दिया है।" else "${suggestion.appLabel} नहीं खुल पाया।")
    }

    fun checkAppActionSafety(args: JSONObject): JSONObject {
        val type = args.optString("action_type").trim().lowercase()
        val text = args.optString("screen_or_text")
        return when (type) {
            "screen_check" -> {
                val sensitive = com.Lia.assistant.core.UniversalAppControlStore.isSensitiveScreenText(text)
                JSONObject()
                    .put("result", "checked")
                    .put("is_sensitive", sensitive)
                    .put("message_hindi", if (sensitive) "यह सुरक्षा/लॉगिन/अनुमति/भुगतान वाली स्क्रीन है — यहाँ मैं कुछ नहीं दबाऊँगी, कृपया आप ख़ुद पूरा करें।" else "यह सामान्य स्क्रीन लग रही है।")
            }
            "unsafe_msg_check" -> {
                val warn = com.Lia.assistant.core.UniversalAppControlStore.detectUnsafeMessageHindi(text)
                JSONObject()
                    .put("result", "checked")
                    .put("is_unsafe", warn != null)
                    .put("warning_hindi", warn.orEmpty())
            }
            else -> {
                val (allowed, msg) = com.Lia.assistant.core.UniversalAppControlStore.canPerformBulkAction(type)
                JSONObject()
                    .put("result", if (allowed) "allowed" else "rate_limited")
                    .put("allowed", allowed)
                    .put("warning_hindi", msg)
            }
        }
    }

    fun manageAppControlSettings(context: Context, args: JSONObject): JSONObject {
        val setting = args.optString("setting").trim().lowercase()
        val value = args.optString("value").trim()
        val appName = args.optString("app_name").trim()
        val steps = args.optString("steps").trim()
        val cur = com.Lia.assistant.core.UniversalAppControlStore.loadConfig(context)
        return when (setting) {
            "silent_read" -> {
                val on = value.equals("true", true) || value.equals("on", true)
                com.Lia.assistant.core.UniversalAppControlStore.saveConfig(context, cur.copy(silentReadOnly = on))
                JSONObject().put("result", "updated").put("silent_read", on)
                    .put("message_hindi", if (on) "ठीक है, अब संदेश चुपचाप सिर्फ़ स्क्रीन पर दिखाऊँगी।" else "चुपचाप पढ़ने वाला मोड बंद कर दिया है।")
            }
            "require_read_prompt" -> {
                val on = value.equals("true", true) || value.equals("on", true)
                com.Lia.assistant.core.UniversalAppControlStore.saveConfig(context, cur.copy(requireReadCommand = on))
                JSONObject().put("result", "updated").put("require_read_prompt", on)
            }
            "stay_on_app" -> {
                val on = value.equals("true", true) || value.equals("on", true)
                com.Lia.assistant.core.UniversalAppControlStore.saveConfig(context, cur.copy(stayOnCurrentApp = on))
                JSONObject().put("result", "updated").put("stay_on_app", on)
            }
            "mute_app" -> {
                val next = cur.mutedNotificationApps + appName.ifBlank { value }
                com.Lia.assistant.core.UniversalAppControlStore.saveConfig(context, cur.copy(mutedNotificationApps = next))
                JSONObject().put("result", "updated").put("muted_count", next.size)
            }
            "unmute_app" -> {
                val target = appName.ifBlank { value }
                val next = cur.mutedNotificationApps.filterNot { it.equals(target, true) }.toSet()
                com.Lia.assistant.core.UniversalAppControlStore.saveConfig(context, cur.copy(mutedNotificationApps = next))
                JSONObject().put("result", "updated").put("muted_count", next.size)
            }
            "save_routine" -> {
                val list = com.Lia.assistant.core.UniversalAppControlStore.saveRoutine(context, value, appName, steps)
                JSONObject().put("result", "routine_saved").put("count", list.size)
            }
            "remove_routine" -> {
                val list = com.Lia.assistant.core.UniversalAppControlStore.removeRoutine(context, value)
                JSONObject().put("result", "routine_removed").put("count", list.size)
            }
            "list_routines" -> {
                val list = com.Lia.assistant.core.UniversalAppControlStore.loadRoutines(context)
                val arr = org.json.JSONArray()
                list.forEach { arr.put(JSONObject().put("name", it.nameHindi).put("app", it.targetApp).put("steps", it.stepsSummary)) }
                JSONObject().put("result", "ok").put("count", list.size).put("routines", arr)
            }
            else -> JSONObject().put("error", "unknown_setting")
        }
    }

    fun openMediaOrDraftEmail(context: Context, args: JSONObject): JSONObject {
        val mode = args.optString("mode").trim().lowercase()
        return when (mode) {
            "now_playing" -> {
                val active = com.Lia.assistant.core.UniversalAppControlStore.isMusicPlayingNow(context)
                JSONObject().put("result", "ok").put("audio_active", active)
                    .put("message_hindi", if (active) "हाँ, अभी गाना या आवाज़ चल रही है।" else "अभी कोई गाना नहीं बज रहा है।")
            }
            "email_draft" -> {
                val recipient = args.optString("recipient")
                val subject = args.optString("subject")
                val body = args.optString("body")
                val ok = com.Lia.assistant.core.UniversalAppControlStore.openEmailDraft(context, recipient, subject, body)
                JSONObject().put("result", if (ok) "draft_opened" else "unavailable")
                    .put("message_hindi", if (ok) "ईमेल का मसौदा खोल दिया है — किसको ($recipient), विषय ($subject) जाँचकर आप ख़ुद भेजें।" else "ईमेल ऐप नहीं खुल पाया।")
            }
            "maps_destination" -> {
                val dest = args.optString("destination").trim()
                val ok = com.Lia.assistant.core.UniversalAppControlStore.openMapsDestination(context, dest)
                JSONObject().put("result", if (ok) "maps_opened" else "unavailable")
                    .put("message_hindi", if (ok) "नक़्शे में $dest खोल दिया है।" else "नक़्शा ऐप नहीं खुल पाया।")
            }
            else -> JSONObject().put("error", "unknown_mode")
        }
    }

    fun tellUniqueStory(context: Context, args: JSONObject): JSONObject {
        val cat = com.Lia.assistant.core.JoyaStoryCategory.fromQuery(args.optString("category"))
        val (story, progress) = com.Lia.assistant.core.JoyaStoryLibrary.nextUniqueStory(context, cat)
        return JSONObject()
            .put("result", "ok")
            .put("story_id", story.id)
            .put("category", cat.displayHindi)
            .put("title", story.title)
            .put("story_hindi", story.bodyHindi)
            .put("style_hint", story.styleHint)
            .put("seen_count", progress.first)
            .put("total_in_category", progress.second)
            .put("instruction", "Narrate this fresh unseen Hindi story with warm emotion and exact requested style — never repeat a story you told before.")
    }

    fun joyaPatternLock(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action", "status").trim().lowercase()
        val phrase = args.optString("phrase", "")
        return when (action) {
            "lock_now" -> {
                val locked = com.Lia.assistant.core.JoyaPatternLockStore.lockNow(context)
                JSONObject()
                    .put("result", if (locked) "joya_locked" else "pattern_not_set")
                    .put(
                        "message_hindi",
                        if (locked) "लॉक लगा दिया है बॉस। अब पैटर्न या बोलकर खोल सकते हो।"
                        else "पहले Home पर Pattern बटन से पैटर्न बना लो बॉस।"
                    )
            }
            "unlock_voice" -> {
                val ok = com.Lia.assistant.core.JoyaPatternLockStore.unlockWithVoice(context, phrase)
                JSONObject()
                    .put("result", if (ok) "joya_unlocked" else "unlock_not_matched")
                    .put(
                        "message_hindi",
                        if (ok) "खुल गया बॉस!"
                        else "बोलकर अनलॉक वाक्य मैच नहीं हुआ — पैटर्न बनाओ या फिर सही वाक्य बोलो।"
                    )
            }
            "open_phone_security" -> {
                val ok = com.Lia.assistant.core.JoyaPatternLockStore.openPhoneSecuritySettings(context)
                JSONObject()
                    .put("result", if (ok) "security_settings_opened" else "unavailable")
                    .put(
                        "message_hindi",
                        "फ़ोन की लॉक स्क्रीन सेटिंग खोल दी है। Android की सुरक्षा के कारण कोई ऐप सिस्टम लॉक पैटर्न नहीं बदल या खोल सकता।"
                    )
            }
            else -> JSONObject()
                .put("result", "ok")
                .put("has_pattern", com.Lia.assistant.core.JoyaPatternLockStore.hasPattern.value)
                .put("enabled", com.Lia.assistant.core.JoyaPatternLockStore.isEnabled.value)
                .put("locked", com.Lia.assistant.core.JoyaPatternLockStore.isLocked.value)
                .put("os_limit_note", "Pattern Lock works inside Joya. Android forbids third-party apps from unlocking the phone's system OS lock screen.")
        }
    }
}

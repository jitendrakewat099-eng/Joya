package com.Lia.assistant.core

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.view.KeyEvent
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.roundToInt

enum class LifeMode(val key: String, val labelHindi: String, val behaviorHindi: String) {
    NORMAL("normal", "सामान्य", "सामान्य आवाज़ और पूरी मदद"),
    DRIVING("driving", "ड्राइविंग", "सिर्फ़ आवाज़, छोटे जवाब, स्क्रीन की ज़रूरत नहीं"),
    SLEEP("sleep", "सोने", "धीमी आवाज़ और सिर्फ़ ज़रूरी सूचनाएँ"),
    FOCUS("focus", "ध्यान", "सारी सूचनाएँ रोकें, सिर्फ़ ख़ास लोगों की कॉल"),
    MEETING("meeting", "मीटिंग", "चुप रहें, संदेश सिर्फ़ स्क्रीन पर दिखाएँ"),
    TRAVEL("travel", "यात्रा", "रास्ता, समय और सामान की याद पर ध्यान"),
    SICK("sick", "बीमारी", "आराम, पानी और दवा की याद (इलाज नहीं बताऊँगी)"),
    GUEST("guest", "मेहमान", "कुछ देर के लिए निजी जानकारी न बोलें");

    companion object {
        fun fromQuery(q: String): LifeMode {
            val l = q.trim().lowercase(Locale.ROOT)
            return when {
                l.contains("driving") || l.contains("ड्राइव") || l.contains("गाड़ी") -> DRIVING
                l.contains("sleep") || l.contains("सोने") || l.contains("नींद") -> SLEEP
                l.contains("focus") || l.contains("ध्यान") -> FOCUS
                l.contains("meeting") || l.contains("मीटिंग") -> MEETING
                l.contains("travel") || l.contains("यात्रा") || l.contains("सफ़र") -> TRAVEL
                l.contains("sick") || l.contains("बीमार") || l.contains("तबीयत") -> SICK
                l.contains("guest") || l.contains("मेहमान") -> GUEST
                else -> NORMAL
            }
        }
    }
}

data class NoteEntry(
    val id: String,
    val title: String,
    val content: String,
    val tagColor: String = "सामान्य", // ज़रूरी/लाल, नीला, हरा, पीला, सामान्य
    val dateStr: String = ""
)

data class SmartReminderEntry(
    val id: String,
    val text: String,
    val dueDateOrTime: String,
    val repeatRule: String = "", // daily, weekly, ""
    val placeTrigger: String = "",
    val done: Boolean = false
)

data class SmartShopItem(
    val id: String,
    val name: String,
    val category: String, // सब्ज़ी, राशन, डेयरी, दवा, अन्य
    val addedCount: Int = 1
)

data class HomeTaskEntry(
    val id: String,
    val task: String,
    val assignee: String = "मैं",
    val done: Boolean = false
)

data class LedgerExpenseEntry(
    val id: String,
    val note: String,
    val amount: Double,
    val category: String,
    val timestampMs: Long
)

data class UdharEntry(
    val id: String,
    val person: String,
    val amount: Double,
    val iOweThem: Boolean, // true = मुझे देना है, false = मुझे लेना है
    val note: String = ""
)

data class PersonEntry(
    val id: String,
    val name: String,
    val relation: String = "",
    val birthday: String = "",
    val lastTalked: String = "",
    val note: String = ""
)

data class LifeProfileConfig(
    val activeMode: LifeMode = LifeMode.NORMAL,
    val customGreeting: String = "नमस्ते जितेंद्र जी",
    val dietPreference: String = "",
    val homeAddressQuery: String = "",
    val monthlyBudgetInr: Double = 0.0,
    val sleepTime: String = "23:00",
    val wakeTime: String = "06:30",
    val seniorSlowVoice: Boolean = false,
    val childSafeOnly: Boolean = false,
    val waterReminderHours: Int = 0
)

/**
 * Separate, modular on-device store & utility hub covering Notes/Reminders, Shopping/Home,
 * Cooking, Travel, Study, Health Habits, Entertainment, Money/Udhar, Work/Calendar,
 * Family/People, Special Modes, and Personal Preferences.
 * Play-safe: zero extra restricted permissions required.
 */
object LifeHubStore {

    // --- Pure helpers (unit-testable) ---

    fun categorizeShopItem(item: String): String {
        val l = item.trim().lowercase(Locale.ROOT)
        return when {
            listOf("आलू", "प्याज़", "प्याज", "टमाटर", "सब्ज़ी", "सब्जी", "धनिया", "मिर्च", "गोभी", "भिंडी", "पालक", "tomato", "onion", "potato", "veg").any { l.contains(it) } -> "सब्ज़ी"
            listOf("दूध", "दही", "पनीर", "मक्खन", "घी", "milk", "curd", "paneer", "butter").any { l.contains(it) } -> "डेयरी"
            listOf("दवा", "गोली", "सिरप", "medicine", "tablet", "bandage").any { l.contains(it) } -> "दवा"
            listOf("आटा", "चावल", "दाल", "तेल", "नमक", "चीनी", "चाय", "मसाला", "साबुन", "rice", "dal", "oil", "sugar", "tea").any { l.contains(it) } -> "राशन"
            else -> "अन्य"
        }
    }

    fun categorizeExpense(note: String): String {
        val l = note.trim().lowercase(Locale.ROOT)
        return when {
            listOf("चाय", "खाना", "नाश्ता", "रोटी", "सब्ज़ी", "food", "tea", "coffee", "lunch", "dinner", "milk", "दूध").any { l.contains(it) } -> "खाना"
            listOf("ऑटो", "कैब", "बस", "ट्रेन", "पेट्रोल", "सफ़र", "auto", "cab", "petrol", "fuel", "ticket").any { l.contains(it) } -> "सफ़र"
            listOf("बिल", "रिचार्ज", "बिजली", "पानी", "किस्त", "emi", "bill", "rent", "किराया").any { l.contains(it) } -> "बिल"
            listOf("दवा", "डॉक्टर", "जाँच", "medicine", "doctor").any { l.contains(it) } -> "दवा"
            listOf("कपड़े", "जूते", "ख़रीद", "खरीद", "shop", "amazon", "flipkart").any { l.contains(it) } -> "ख़रीदारी"
            else -> "अन्य"
        }
    }

    fun scaleAmountForServings(baseQty: Double, baseServings: Int, targetServings: Int): Double {
        if (baseServings <= 0 || targetServings <= 0) return baseQty
        val scaled = baseQty * (targetServings.toDouble() / baseServings.toDouble())
        return (scaled * 100.0).roundToInt() / 100.0
    }

    fun suggestSubstituteHindi(missingItem: String): String {
        val l = missingItem.trim().lowercase(Locale.ROOT)
        return when {
            l.contains("दही") || l.contains("curd") -> "दही न हो तो नींबू का रस या थोड़ा छाछ इस्तेमाल कर सकते हैं।"
            l.contains("नींबू") || l.contains("lemon") -> "नींबू न हो तो अमचूर या थोड़ा सिरका काम आ जाएगा।"
            l.contains("चीनी") || l.contains("sugar") -> "चीनी न हो तो गुड़ या शहद इस्तेमाल कर सकते हैं।"
            l.contains("मक्खन") || l.contains("butter") -> "मक्खन न हो तो घी या थोड़ा तेल चल जाएगा।"
            l.contains("अदरक") || l.contains("ginger") -> "अदरक न हो तो थोड़ी सोंठ (सूखा अदरक) डाल दें।"
            l.contains("टमाटर") || l.contains("tomato") -> "टमाटर न हो तो दही या थोड़ा इमली/अमचूर काम देगा।"
            else -> "'$missingItem' की जगह मिलती-जुलती चीज़ डाल सकते हैं या उसे छोड़कर भी बना सकते हैं।"
        }
    }

    fun suggestQuickRecipesHindi(ingredients: String, dietPref: String = ""): List<String> {
        val l = ingredients.trim().lowercase(Locale.ROOT)
        val fastMode = dietPref.contains("उपवास") || dietPref.contains("व्रत")
        val out = mutableListOf<String>()
        if (fastMode) {
            out.add("साबूदाना खिचड़ी या आलू-मूँगफली फ़लाहारी (उपवास के लिए)")
        }
        if (l.contains("आलू") || l.contains("potato")) out.add("जीरा आलू (15 मिनट): तेल में जीरा, हल्दी, नमक और आलू भूनें।")
        if (l.contains("दाल") || l.contains("dal")) out.add("दाल तड़का: उबली दाल में जीरा, लहसुन और टमाटर का तड़का लगाएँ।")
        if (l.contains("चावल") || l.contains("rice")) out.add("सब्ज़ी पुलाव या जीरा राइस: चावल में जीरा व मनपसंद सब्ज़ी मिलाएँ।")
        if (l.contains("ब्रेड") || l.contains("bread")) out.add("ब्रेड टोस्ट या सैंडविच: सब्ज़ी/मक्खन लगाकर सुनहरा सेकें।")
        if (l.contains("पोहा") || l.contains("poha")) out.add("कांदा पोहा: धुले पोहे में राई, प्याज़, आलू, हल्दी और नींबू मिलाएँ।")
        if (out.isEmpty()) out.add("इन चीज़ों से साधारण खिचड़ी, दलिया या हल्का सब्ज़ी-पराँठा जल्दी बन सकता है।")
        return out
    }

    fun splitBillPerPerson(total: Double, people: Int): Double {
        if (people <= 0) return total
        return ((total / people) * 100.0).roundToInt() / 100.0
    }

    fun simpleInterest(principal: Double, ratePercent: Double, years: Double): Double =
        ((principal * ratePercent * years) / 100.0 * 100.0).roundToInt() / 100.0

    fun percentOf(value: Double, percent: Double): Double =
        ((value * percent) / 100.0 * 100.0).roundToInt() / 100.0

    fun todayDateIst(): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
        return String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    // --- Profile / Modes / Preferences ---

    fun loadProfile(context: Context): LifeProfileConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_PROFILE_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            LifeProfileConfig(
                activeMode = LifeMode.entries.firstOrNull { it.key == o.optString("mode") } ?: LifeMode.NORMAL,
                customGreeting = o.optString("greeting", "नमस्ते जितेंद्र जी"),
                dietPreference = o.optString("diet", ""),
                homeAddressQuery = o.optString("home_addr", ""),
                monthlyBudgetInr = o.optDouble("budget", 0.0),
                sleepTime = o.optString("sleep", "23:00"),
                wakeTime = o.optString("wake", "06:30"),
                seniorSlowVoice = o.optBoolean("senior_slow", false),
                childSafeOnly = o.optBoolean("child_safe", false),
                waterReminderHours = o.optInt("water_hrs", 0)
            )
        }.getOrDefault(LifeProfileConfig())
    }

    fun saveProfile(context: Context, cfg: LifeProfileConfig) {
        val o = JSONObject()
            .put("mode", cfg.activeMode.key)
            .put("greeting", cfg.customGreeting)
            .put("diet", cfg.dietPreference)
            .put("home_addr", cfg.homeAddressQuery)
            .put("budget", cfg.monthlyBudgetInr)
            .put("sleep", cfg.sleepTime)
            .put("wake", cfg.wakeTime)
            .put("senior_slow", cfg.seniorSlowVoice)
            .put("child_safe", cfg.childSafeOnly)
            .put("water_hrs", cfg.waterReminderHours)
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_PROFILE_JSON, o.toString())
    }

    // --- Notes ---

    fun loadNotes(context: Context): List<NoteEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_NOTES_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(NoteEntry(o.optString("id"), o.optString("title"), o.optString("content"), o.optString("tag", "सामान्य"), o.optString("date")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addNote(context: Context, title: String, content: String, tag: String = "सामान्य"): NoteEntry {
        val entry = NoteEntry(UUID.randomUUID().toString(), title.trim().ifBlank { content.trim().take(24) }, content.trim(), tag.trim().ifBlank { "सामान्य" }, todayDateIst())
        persistNotes(context, (listOf(entry) + loadNotes(context)).take(80))
        return entry
    }

    fun appendToNote(context: Context, query: String, extraText: String): NoteEntry? {
        val q = query.trim().lowercase(Locale.ROOT)
        val list = loadNotes(context).toMutableList()
        val idx = if (q.isEmpty()) 0 else list.indexOfFirst { it.title.lowercase(Locale.ROOT).contains(q) || it.content.lowercase(Locale.ROOT).contains(q) }
        if (idx !in list.indices) return null
        val updated = list[idx].copy(content = "${list[idx].content}, ${extraText.trim()}".trim(',', ' '))
        list[idx] = updated
        persistNotes(context, list)
        return updated
    }

    fun searchNotes(context: Context, query: String): List<NoteEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return loadNotes(context)
        return loadNotes(context).filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.content.lowercase(Locale.ROOT).contains(q) ||
                it.dateStr.contains(q) ||
                it.tagColor.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun removeNote(context: Context, id: String): List<NoteEntry> {
        val next = loadNotes(context).filterNot { it.id == id }
        persistNotes(context, next)
        return next
    }

    private fun persistNotes(context: Context, list: List<NoteEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("content", it.content).put("tag", it.tagColor).put("date", it.dateStr))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_NOTES_JSON, arr.toString())
    }

    // --- Reminders ---

    fun loadReminders(context: Context): List<SmartReminderEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_REMINDERS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(SmartReminderEntry(o.optString("id"), o.optString("text"), o.optString("due"), o.optString("repeat"), o.optString("place"), o.optBoolean("done")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addReminder(context: Context, text: String, due: String, repeat: String = "", place: String = ""): SmartReminderEntry {
        val entry = SmartReminderEntry(UUID.randomUUID().toString(), text.trim(), due.trim(), repeat.trim(), place.trim(), false)
        persistReminders(context, (listOf(entry) + loadReminders(context)).take(60))
        return entry
    }

    fun completeReminderAndCleanup(context: Context, idOrText: String): List<SmartReminderEntry> {
        val q = idOrText.trim().lowercase(Locale.ROOT)
        val next = loadReminders(context).filterNot { it.id == idOrText || (q.isNotEmpty() && it.text.lowercase(Locale.ROOT).contains(q)) }
        persistReminders(context, next)
        return next
    }

    private fun persistReminders(context: Context, list: List<SmartReminderEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("text", it.text).put("due", it.dueDateOrTime).put("repeat", it.repeatRule).put("place", it.placeTrigger).put("done", it.done))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_REMINDERS_JSON, arr.toString())
    }

    // --- Smart Shopping & Home Chores / Item Locator ---

    fun loadShopItems(context: Context): List<SmartShopItem> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_SHOP_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(SmartShopItem(o.optString("id"), o.optString("name"), o.optString("cat", "अन्य"), o.optInt("count", 1)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addShopItem(context: Context, name: String): Pair<SmartShopItem, Boolean> {
        val clean = name.trim()
        val list = loadShopItems(context).toMutableList()
        val idx = list.indexOfFirst { it.name.equals(clean, true) }
        val (item, isFrequent) = if (idx >= 0) {
            val next = list[idx].copy(addedCount = list[idx].addedCount + 1)
            list[idx] = next
            next to (next.addedCount >= 3)
        } else {
            val created = SmartShopItem(UUID.randomUUID().toString(), clean, categorizeShopItem(clean), 1)
            list.add(0, created)
            created to false
        }
        persistShopItems(context, list.take(100))
        return item to isFrequent
    }

    fun removeShopItem(context: Context, idOrName: String): List<SmartShopItem> {
        val next = loadShopItems(context).filterNot { it.id == idOrName || it.name.equals(idOrName.trim(), true) }
        persistShopItems(context, next)
        return next
    }

    private fun persistShopItems(context: Context, list: List<SmartShopItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("cat", it.category).put("count", it.addedCount)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_SHOP_JSON, arr.toString())
    }

    fun loadHomeTasks(context: Context): List<HomeTaskEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_HOME_TASKS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(HomeTaskEntry(o.optString("id"), o.optString("task"), o.optString("assignee", "मैं"), o.optBoolean("done")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addHomeTask(context: Context, task: String, assignee: String = "मैं"): List<HomeTaskEntry> {
        val next = (listOf(HomeTaskEntry(UUID.randomUUID().toString(), task.trim(), assignee.trim().ifBlank { "मैं" }, false)) + loadHomeTasks(context)).take(50)
        persistHomeTasks(context, next)
        return next
    }

    fun completeHomeTask(context: Context, idOrTask: String): List<HomeTaskEntry> {
        val next = loadHomeTasks(context).filterNot { it.id == idOrTask || it.task.contains(idOrTask.trim(), true) }
        persistHomeTasks(context, next)
        return next
    }

    private fun persistHomeTasks(context: Context, list: List<HomeTaskEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("task", it.task).put("assignee", it.assignee).put("done", it.done)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_HOME_TASKS_JSON, arr.toString())
    }

    fun saveItemLocation(context: Context, item: String, location: String) {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_ITEM_LOCS_JSON, "{}")
        val o = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        o.put(item.trim().lowercase(Locale.ROOT), location.trim())
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_ITEM_LOCS_JSON, o.toString())
    }

    fun findItemLocation(context: Context, item: String): String? {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_ITEM_LOCS_JSON, "{}")
        val o = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val q = item.trim().lowercase(Locale.ROOT)
        o.optString(q).takeIf { it.isNotBlank() }?.let { return it }
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.contains(q) || q.contains(k)) return o.optString(k)
        }
        return null
    }

    // --- Money / Expenses / Udhar ---

    fun loadExpenses(context: Context): List<LedgerExpenseEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_LEDGER_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(LedgerExpenseEntry(o.optString("id"), o.optString("note"), o.optDouble("amt"), o.optString("cat", "अन्य"), o.optLong("ts")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addExpense(context: Context, note: String, amount: Double, category: String = ""): Pair<LedgerExpenseEntry, String?> {
        val cat = category.trim().ifBlank { categorizeExpense(note) }
        val entry = LedgerExpenseEntry(UUID.randomUUID().toString(), note.trim(), amount, cat, System.currentTimeMillis())
        val next = (listOf(entry) + loadExpenses(context)).take(200)
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("note", it.note).put("amt", it.amount).put("cat", it.category).put("ts", it.timestampMs)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_LEDGER_JSON, arr.toString())
        val budget = loadProfile(context).monthlyBudgetInr
        val monthTotal = next.filter { System.currentTimeMillis() - it.timestampMs <= 30L * 86_400_000L }.sumOf { it.amount }
        val warning = when {
            budget > 0 && monthTotal >= budget -> "चेतावनी: आपका मासिक बजट ₹${budget.toInt()} पूरा/पार हो गया (ख़र्च ₹${monthTotal.toInt()})।"
            budget > 0 && monthTotal >= budget * 0.8 -> "सूचना: आप मासिक बजट के 80% तक पहुँच गए हैं (₹${monthTotal.toInt()}/₹${budget.toInt()})।"
            else -> null
        }
        return entry to warning
    }

    fun loadUdhar(context: Context): List<UdharEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_UDHAR_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(UdharEntry(o.optString("id"), o.optString("person"), o.optDouble("amt"), o.optBoolean("i_owe"), o.optString("note")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addUdhar(context: Context, person: String, amount: Double, iOweThem: Boolean, note: String = ""): List<UdharEntry> {
        val next = (listOf(UdharEntry(UUID.randomUUID().toString(), person.trim(), amount, iOweThem, note.trim())) + loadUdhar(context)).take(80)
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("person", it.person).put("amt", it.amount).put("i_owe", it.iOweThem).put("note", it.note)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_UDHAR_JSON, arr.toString())
        return next
    }

    fun clearUdharPerson(context: Context, personOrId: String): List<UdharEntry> {
        val next = loadUdhar(context).filterNot { it.id == personOrId || it.person.equals(personOrId.trim(), true) }
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("person", it.person).put("amt", it.amount).put("i_owe", it.iOweThem).put("note", it.note)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_UDHAR_JSON, arr.toString())
        return next
    }

    // --- Family & People ---

    fun loadPeople(context: Context): List<PersonEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_PEOPLE_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(PersonEntry(o.optString("id"), o.optString("name"), o.optString("rel"), o.optString("bday"), o.optString("last"), o.optString("note")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePerson(context: Context, name: String, relation: String, birthday: String, note: String): List<PersonEntry> {
        val clean = name.trim()
        val prev = loadPeople(context).filterNot { it.name.equals(clean, true) }
        val next = (listOf(PersonEntry(UUID.randomUUID().toString(), clean, relation.trim(), birthday.trim(), todayDateIst(), note.trim())) + prev).take(50)
        val arr = JSONArray()
        next.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("rel", it.relation).put("bday", it.birthday).put("last", it.lastTalked).put("note", it.note)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_PEOPLE_JSON, arr.toString())
        return next
    }

    // --- Feature Usage Counter (Weekly Summary) ---

    fun recordFeatureUse(context: Context, bucket: String) {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_USAGE_JSON, "{}")
        val o = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        o.put(bucket, o.optInt(bucket, 0) + 1)
        NovaPreferences.putString(context, NovaPreferences.Keys.LIFE_USAGE_JSON, o.toString())
    }

    fun getWeeklyUsageSummaryHindi(context: Context): String {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.LIFE_USAGE_JSON, "{}")
        val o = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val pairs = mutableListOf<Pair<String, Int>>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            pairs.add(k to o.optInt(k, 0))
        }
        if (pairs.isEmpty()) return "अभी उपयोग का हिसाब जमा हो रहा है।"
        val top = pairs.sortedByDescending { it.second }.take(3).joinToString(", ") { "${it.first} (${it.second} बार)" }
        return "सबसे ज़्यादा मदद ली गई: $top।"
    }

    // --- Android System Action Helpers (Play-safe) ---

    fun startNamedTimer(context: Context, label: String, seconds: Int): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(5))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "ज़ोया टाइमर" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openCalendarEventDraft(context: Context, title: String, note: String = "", startInMinutes: Int = 60): Boolean {
        val beginMs = System.currentTimeMillis() + startInMinutes * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, note)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, beginMs + 3_600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openNavigationOrNearby(context: Context, query: String): Boolean {
        val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.applicationContext.startActivity(navIntent); true }.getOrDefault(false)
        if (started) return true
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.applicationContext.startActivity(geoIntent); true }.getOrDefault(false)
    }

    fun sendMediaKey(context: Context, command: String): Boolean {
        val keyCode = when (command.trim().lowercase(Locale.ROOT)) {
            "next", "अगला" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "prev", "previous", "पिछला" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause", "stop", "रोको" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play", "चलाओ" -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            true
        }.getOrDefault(false)
    }

    fun checkStepSensorAvailabilityHindi(context: Context): String {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        return if (sensor != null) {
            "इस फ़ोन में क़दम गिनने का सेंसर मौजूद है। सटीक संख्या देखने के लिए Android Activity Recognition अनुमति और Health ऐप ज़रूरी है।"
        } else {
            "इस फ़ोन में हार्डवेयर स्टेप काउंटर उपलब्ध नहीं है।"
        }
    }
}

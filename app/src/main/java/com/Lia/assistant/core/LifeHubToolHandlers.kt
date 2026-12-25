package com.Lia.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Shared Play-safe tool handlers for all Life Hub modules.
 */
object LifeHubToolHandlers {

    fun manageNotesAndReminders(context: Context, args: JSONObject): JSONObject {
        LifeHubStore.recordFeatureUse(context, "नोट और याद दिलाना")
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val title = args.optString("title").trim()
        val text = args.optString("text").trim()
        val tag = args.optString("tag", "सामान्य").trim()
        return when (action) {
            "add_note" -> {
                val e = LifeHubStore.addNote(context, title, text, tag)
                JSONObject().put("result", "saved").put("id", e.id)
                    .put("message_hindi", "नोट सहेज लिया: '${e.title}' (${e.tagColor})।")
            }
            "search_note" -> {
                val matches = LifeHubStore.searchNotes(context, title.ifBlank { text })
                val arr = JSONArray().apply {
                    matches.take(10).forEach {
                        put(JSONObject().put("title", it.title).put("content", it.content).put("tag", it.tagColor).put("date", it.dateStr))
                    }
                }
                JSONObject().put("result", "ok").put("notes", arr)
                    .put("message_hindi", if (matches.isEmpty()) "यह नोट नहीं मिला।" else "${matches.size} नोट मिले।")
            }
            "append_note" -> {
                val updated = LifeHubStore.appendToNote(context, title, text)
                    ?: return JSONObject().put("result", "not_found").put("message_hindi", "जोड़ने के लिए वह नोट नहीं मिला।")
                JSONObject().put("result", "updated").put("title", updated.title).put("content", updated.content)
                    .put("message_hindi", "'${updated.title}' में जोड़ दिया।")
            }
            "add_reminder" -> {
                val r = LifeHubStore.addReminder(context, text.ifBlank { title }, args.optString("due"), args.optString("repeat"), args.optString("place"))
                val placeNote = if (r.placeTrigger.isNotBlank()) " (ध्यान: अपने आप GPS जियोफेंसिंग के लिए बैकग्राउंड लोकेशन अनुमति चाहिए; अभी यह याद दिलाने वाली सूची में सेव है।)" else ""
                JSONObject().put("result", "saved").put("id", r.id)
                    .put("message_hindi", "रिमाइंडर सहेज लिया: '${r.text}'$placeNote")
            }
            "list_reminders" -> {
                val list = LifeHubStore.loadReminders(context)
                val arr = JSONArray().apply {
                    list.forEach {
                        put(JSONObject().put("text", it.text).put("due", it.dueDateOrTime).put("repeat", it.repeatRule).put("place", it.placeTrigger))
                    }
                }
                JSONObject().put("result", "ok").put("reminders", arr)
                    .put("message_hindi", if (list.isEmpty()) "अभी कोई रिमाइंडर नहीं है।" else "${list.size} रिमाइंडर हैं।")
            }
            "done_reminder" -> {
                val next = LifeHubStore.completeReminderAndCleanup(context, text.ifBlank { title })
                JSONObject().put("result", "removed").put("remaining", next.size)
                    .put("message_hindi", "पूरा हुआ रिमाइंडर हटा दिया गया।")
            }
            "snooze_10m" -> {
                val ok = LifeHubStore.startNamedTimer(context, text.ifBlank { "रिमाइंडर (10 मिनट)" }, 600)
                JSONObject().put("result", if (ok) "snoozed" else "failed")
                    .put("message_hindi", if (ok) "10 मिनट बाद फिर याद दिलाने का टाइमर लगा दिया।" else "टाइमर नहीं खुल सका।")
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun manageHomeAndShopping(context: Context, args: JSONObject): JSONObject {
        LifeHubStore.recordFeatureUse(context, "घर और ख़रीदारी")
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val item = args.optString("item").trim()
        val extra = args.optString("location_or_assignee").trim()
        return when (action) {
            "add_shop" -> {
                val (added, frequent) = LifeHubStore.addShopItem(context, item)
                val hint = if (frequent) " यह चीज़ बार-बार जुड़ रही है — क्या इसे रोज़ की सूची में रख दूँ?" else ""
                JSONObject().put("result", "added").put("category", added.category)
                    .put("message_hindi", "'${added.name}' (${added.category}) जोड़ दिया।$hint")
            }
            "remove_shop" -> {
                val next = LifeHubStore.removeShopItem(context, item)
                JSONObject().put("result", "removed").put("remaining", next.size)
            }
            "list_shop" -> {
                val grouped = LifeHubStore.loadShopItems(context).groupBy { it.category }
                val obj = JSONObject()
                grouped.forEach { (cat, list) -> obj.put(cat, JSONArray(list.map { it.name })) }
                JSONObject().put("result", "ok").put("by_category", obj)
            }
            "add_chore" -> {
                val list = LifeHubStore.addHomeTask(context, item, extra.ifBlank { "मैं" })
                JSONObject().put("result", "saved").put("count", list.size)
                    .put("message_hindi", "काम जोड़ दिया: '$item' (${extra.ifBlank { "मैं" }})।")
            }
            "done_chore" -> {
                val list = LifeHubStore.completeHomeTask(context, item)
                JSONObject().put("result", "removed").put("remaining", list.size)
                    .put("message_hindi", "काम सूची से काट दिया गया।")
            }
            "list_chores" -> {
                val arr = JSONArray().apply {
                    LifeHubStore.loadHomeTasks(context).forEach {
                        put(JSONObject().put("task", it.task).put("assignee", it.assignee))
                    }
                }
                JSONObject().put("result", "ok").put("chores", arr)
            }
            "save_location" -> {
                LifeHubStore.saveItemLocation(context, item, extra)
                JSONObject().put("result", "saved")
                    .put("message_hindi", "याद रख लिया: '$item' '$extra' में रखी है।")
            }
            "find_location" -> {
                val loc = LifeHubStore.findItemLocation(context, item)
                JSONObject().put("result", if (loc != null) "found" else "not_found")
                    .put("location", loc.orEmpty())
                    .put("message_hindi", if (loc != null) "'$item' $loc में रखी है।" else "आपने अभी नहीं बताया कि '$item' कहाँ है।")
            }
            "leaving_home_check" -> JSONObject().put("result", "ok")
                .put("message_hindi", "निकलने से पहले देख लीजिए: गैस बंद है? पंखा/बत्ती बंद है? दरवाज़े का ताला और ज़रूरी चाबी-पर्स साथ हैं?")
            "bedtime_check" -> JSONObject().put("result", "ok")
                .put("message_hindi", "सोने से पहले सब बत्तियाँ बंद करने, दरवाज़ा देखने और सुबह का अलार्म जाँचने की सलाह है। स्मार्ट बल्ब जुड़े हों तो अपने होम ऐप से बंद कर दें।")
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun manageMoneyAndUdhar(context: Context, args: JSONObject): JSONObject {
        LifeHubStore.recordFeatureUse(context, "पैसे का हिसाब")
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val note = args.optString("note_or_person").trim()
        val amount = args.optDouble("amount", 0.0)
        return when (action) {
            "add_expense" -> {
                val (entry, warn) = LifeHubStore.addExpense(context, note, amount, args.optString("category"))
                JSONObject().put("result", "saved").put("category", entry.category)
                    .put("message_hindi", "₹${amount.toInt()} (${entry.category}) दर्ज हो गए।" + (warn?.let { " $it" } ?: ""))
            }
            "summary" -> {
                val now = System.currentTimeMillis()
                val all = LifeHubStore.loadExpenses(context)
                val week = all.filter { now - it.timestampMs <= 7L * 86_400_000L }.sumOf { it.amount }
                val month = all.filter { now - it.timestampMs <= 30L * 86_400_000L }.sumOf { it.amount }
                val budget = LifeHubStore.loadProfile(context).monthlyBudgetInr
                JSONObject().put("result", "ok").put("week_total", week).put("month_total", month).put("budget", budget)
                    .put("message_hindi", "इस हफ़्ते ₹${week.toInt()} और महीने में ₹${month.toInt()} ख़र्च हुए।" + if (budget > 0) " बजट: ₹${budget.toInt()}।" else "")
            }
            "set_budget" -> {
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(monthlyBudgetInr = amount.coerceAtLeast(0.0)))
                JSONObject().put("result", "saved").put("message_hindi", "मासिक बजट ₹${amount.toInt()} तय कर दिया।")
            }
            "add_udhar" -> {
                val iOwe = args.optBoolean("i_owe_them", false)
                LifeHubStore.addUdhar(context, note, amount, iOwe)
                val dir = if (iOwe) "मुझे $note को ₹${amount.toInt()} देने हैं" else "$note से ₹${amount.toInt()} लेने हैं"
                JSONObject().put("result", "saved").put("message_hindi", "उधार दर्ज हो गया: $dir।")
            }
            "list_udhar" -> {
                val arr = JSONArray().apply {
                    LifeHubStore.loadUdhar(context).forEach {
                        put(JSONObject().put("person", it.person).put("amount", it.amount).put("i_owe_them", it.iOweThem))
                    }
                }
                JSONObject().put("result", "ok").put("udhar", arr)
            }
            "clear_udhar" -> {
                LifeHubStore.clearUdharPerson(context, note)
                JSONObject().put("result", "cleared").put("message_hindi", "'$note' का उधार हिसाब हटा दिया गया।")
            }
            "split_bill" -> {
                val people = args.optDouble("rate_or_people", 2.0).toInt().coerceAtLeast(1)
                val share = LifeHubStore.splitBillPerPerson(amount, people)
                JSONObject().put("result", "ok").put("per_person", share)
                    .put("message_hindi", "₹${amount.toInt()} को $people लोगों में बाँटने पर हर किसी का हिस्सा ₹$share होगा।")
            }
            "calc_interest" -> {
                val rate = args.optDouble("rate_or_people", 0.0)
                val years = args.optDouble("years", 1.0)
                val interest = LifeHubStore.simpleInterest(amount, rate, years)
                JSONObject().put("result", "ok").put("interest", interest).put("total", amount + interest)
                    .put("message_hindi", "साधारण ब्याज ₹$interest होगा (कुल ₹${amount + interest})।")
            }
            "calc_percent" -> {
                val pct = args.optDouble("rate_or_people", 0.0)
                val result = LifeHubStore.percentOf(amount, pct)
                JSONObject().put("result", "ok").put("value", result)
                    .put("message_hindi", "₹$amount का $pct% = $result।")
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun manageCookingTravelHealth(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val query = args.optString("query").trim()
        LifeHubStore.recordFeatureUse(context, if (action.contains("recipe") || action.contains("timer")) "खाना/टाइमर" else "सफ़र/मीडिया/सेहत")
        return when (action) {
            "recipe_suggest" -> {
                val diet = LifeHubStore.loadProfile(context).dietPreference
                val recipes = LifeHubStore.suggestQuickRecipesHindi(query, diet)
                JSONObject().put("result", "ok").put("recipes", JSONArray(recipes))
                    .put("message_hindi", recipes.joinToString(" "))
            }
            "substitute" -> {
                val msg = LifeHubStore.suggestSubstituteHindi(query)
                JSONObject().put("result", "ok").put("message_hindi", msg)
            }
            "scale_servings" -> {
                val qty = args.optDouble("base_qty", 1.0)
                val b = args.optInt("base_servings", 4)
                val t = args.optInt("target_servings", 2)
                val out = LifeHubStore.scaleAmountForServings(qty, b, t)
                JSONObject().put("result", "ok").put("scaled_qty", out)
                    .put("message_hindi", "$b की जगह $t लोगों के लिए मात्रा $out रखिए।")
            }
            "start_timer" -> {
                val sec = args.optInt("seconds", 300)
                val label = args.optString("label", "ज़ोया टाइमर")
                val ok = LifeHubStore.startNamedTimer(context, label, sec)
                JSONObject().put("result", if (ok) "started" else "failed")
                    .put("message_hindi", if (ok) "'$label' का टाइमर चालू कर दिया।" else "टाइमर ऐप नहीं खुल सका।")
            }
            "navigate", "nearby" -> {
                val ok = LifeHubStore.openNavigationOrNearby(context, query)
                JSONObject().put("result", if (ok) "opened" else "failed")
                    .put("message_hindi", if (ok) "'$query' का रास्ता खुल गया।" else "नक़्शा ऐप उपलब्ध नहीं है।")
            }
            "go_home_route" -> {
                val home = LifeHubStore.loadProfile(context).homeAddressQuery.ifBlank { query }
                if (home.isBlank()) {
                    return JSONObject().put("result", "missing_home")
                        .put("message_hindi", "कृपया पहले अपना घर का पता बता दीजिए, फिर 'घर चलो' एक शब्द में चलेगा।")
                }
                val ok = LifeHubStore.openNavigationOrNearby(context, home)
                JSONObject().put("result", if (ok) "opened" else "failed")
                    .put("message_hindi", if (ok) "घर का रास्ता खुल गया।" else "नक़्शा ऐप नहीं खुल सका।")
            }
            "step_check" -> {
                val msg = LifeHubStore.checkStepSensorAvailabilityHindi(context)
                JSONObject().put("result", "ok").put("message_hindi", msg)
            }
            "media_control" -> {
                val ok = LifeHubStore.sendMediaKey(context, query)
                JSONObject().put("result", if (ok) "sent" else "failed")
                    .put("message_hindi", if (ok) "मीडिया नियंत्रण भेज दिया ($query)।" else "कोई मीडिया ऐप नहीं चल रहा।")
            }
            "set_diet" -> {
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(dietPreference = query))
                JSONObject().put("result", "saved").put("message_hindi", "खाने की पसंद याद रख ली: '$query'।" )
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun manageModesPeopleWork(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val value = args.optString("value").trim()
        LifeHubStore.recordFeatureUse(context, "मोड/परिवार/काम")
        return when (action) {
            "set_mode" -> {
                val mode = LifeMode.fromQuery(value)
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(activeMode = mode))
                JSONObject().put("result", "ok").put("mode", mode.key)
                    .put("message_hindi", "${mode.labelHindi} मोड चालू हो गया — ${mode.behaviorHindi}।")
            }
            "save_person" -> {
                val list = LifeHubStore.savePerson(context, args.optString("name"), args.optString("relation"), args.optString("birthday"), args.optString("note"))
                JSONObject().put("result", "saved").put("count", list.size)
                    .put("message_hindi", "'${args.optString("name")}' की जानकारी याद रख ली।")
            }
            "list_people" -> {
                val arr = JSONArray().apply {
                    LifeHubStore.loadPeople(context).forEach {
                        put(JSONObject().put("name", it.name).put("relation", it.relation).put("birthday", it.birthday).put("last_talked", it.lastTalked))
                    }
                }
                JSONObject().put("result", "ok").put("people", arr)
            }
            "calendar_event" -> {
                val ok = LifeHubStore.openCalendarEventDraft(context, args.optString("name", value), args.optString("note"), args.optInt("start_in_minutes", 60))
                JSONObject().put("result", if (ok) "opened" else "failed")
                    .put("message_hindi", if (ok) "कैलेंडर में मुलाक़ात का ड्राफ़्ट खुल गया।" else "कैलेंडर ऐप उपलब्ध नहीं है।")
            }
            "set_greeting" -> {
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(customGreeting = value.ifBlank { "नमस्ते जितेंद्र जी" }))
                JSONObject().put("result", "saved").put("message_hindi", "आपका अभिवादन बदलकर '$value' कर दिया।")
            }
            "set_home_address" -> {
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(homeAddressQuery = value))
                JSONObject().put("result", "saved").put("message_hindi", "घर का पता याद रख लिया — अब 'घर चलो' बोलते ही रास्ता खुल जाएगा।")
            }
            "weekly_usage" -> {
                val summary = LifeHubStore.getWeeklyUsageSummaryHindi(context)
                JSONObject().put("result", "ok").put("message_hindi", summary)
            }
            "set_senior_voice" -> {
                val on = value.equals("true", true) || value.equals("on", true) || value.equals("चालू", true)
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(seniorSlowVoice = on))
                JSONObject().put("result", "saved").put("enabled", on)
            }
            "set_child_safe" -> {
                val on = value.equals("true", true) || value.equals("on", true) || value.equals("चालू", true)
                val cur = LifeHubStore.loadProfile(context)
                LifeHubStore.saveProfile(context, cur.copy(childSafeOnly = on))
                JSONObject().put("result", "saved").put("enabled", on)
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }
}

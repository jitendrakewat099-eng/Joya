package com.Lia.assistant.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Separate Gemini function declarations for Jitendra ji's everyday Life Hub modules.
 */
object LifeHubDeclarations {
    fun manageNotesAndReminders(): JSONObject = JSONObject()
        .put("name", "manage_notes_and_reminders")
        .put(
            "description",
            "Create verbatim notes with color tags, search notes by name/date/tag, append to existing notes ('उसमें दूध भी जोड़ो'), add recurring/snooze/place/birthday/bill reminders, list weekly reminders, or mark reminders done (auto-removed)."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "add_note, search_note, append_note, add_reminder, list_reminders, done_reminder, snooze_10m"))
                        .put("title", JSONObject().put("type", "STRING"))
                        .put("text", JSONObject().put("type", "STRING"))
                        .put("tag", JSONObject().put("type", "STRING").put("description", "ज़रूरी, नीला, हरा, पीला, सामान्य"))
                        .put("due", JSONObject().put("type", "STRING"))
                        .put("repeat", JSONObject().put("type", "STRING"))
                        .put("place", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun manageHomeAndShopping(): JSONObject = JSONObject()
        .put("name", "manage_home_and_shopping")
        .put(
            "description",
            "Manage shop-categorized shopping items (सब्ज़ी/राशन/डेयरी/दवा), detect repeat items, track home chores with assignee, save/find where household items are kept ('चाबी कहाँ है'), or trigger leaving-home/bedtime checklists."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "add_shop, remove_shop, list_shop, add_chore, done_chore, list_chores, save_location, find_location, leaving_home_check, bedtime_check"))
                        .put("item", JSONObject().put("type", "STRING"))
                        .put("location_or_assignee", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun manageMoneyAndUdhar(): JSONObject = JSONObject()
        .put("name", "manage_money_and_udhar")
        .put(
            "description",
            "Log categorized expenses with budget warnings, summarize weekly/monthly totals, track Udhar (lend/borrow ledger), split bills, compute simple interest/percentage, or set monthly budget. Never sends money autonomously."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "add_expense, summary, set_budget, add_udhar, list_udhar, clear_udhar, split_bill, calc_interest, calc_percent"))
                        .put("note_or_person", JSONObject().put("type", "STRING"))
                        .put("amount", JSONObject().put("type", "NUMBER"))
                        .put("rate_or_people", JSONObject().put("type", "NUMBER"))
                        .put("years", JSONObject().put("type", "NUMBER"))
                        .put("category", JSONObject().put("type", "STRING"))
                        .put("i_owe_them", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun manageCookingTravelHealth(): JSONObject = JSONObject()
        .put("name", "manage_cooking_travel_health")
        .put(
            "description",
            "Suggest recipes by available ingredients & diet/fasting preference, substitute missing ingredients, scale recipe servings, start named timers (cooking/study/Pomodoro/tea), navigate to destination/'घर चलो'/nearby pharmacy/petrol, check step sensor, or control media playback (play/pause/next/prev)."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "recipe_suggest, substitute, scale_servings, start_timer, navigate, go_home_route, nearby, step_check, media_control, set_diet"))
                        .put("query", JSONObject().put("type", "STRING"))
                        .put("label", JSONObject().put("type", "STRING"))
                        .put("seconds", JSONObject().put("type", "INTEGER"))
                        .put("base_qty", JSONObject().put("type", "NUMBER"))
                        .put("base_servings", JSONObject().put("type", "INTEGER"))
                        .put("target_servings", JSONObject().put("type", "INTEGER"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun manageModesPeopleWork(): JSONObject = JSONObject()
        .put("name", "manage_modes_people_work")
        .put(
            "description",
            "Switch special life modes (सामान्य/ड्राइविंग/सोने/ध्यान/मीटिंग/यात्रा/बीमारी/मेहमान), save/list family/VIP birthdays/relations, open Calendar event draft, save custom greeting or home address, or get weekly most-used features summary."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "set_mode, save_person, list_people, calendar_event, set_greeting, set_home_address, weekly_usage, set_senior_voice, set_child_safe"))
                        .put("value", JSONObject().put("type", "STRING"))
                        .put("name", JSONObject().put("type", "STRING"))
                        .put("relation", JSONObject().put("type", "STRING"))
                        .put("birthday", JSONObject().put("type", "STRING"))
                        .put("note", JSONObject().put("type", "STRING"))
                        .put("start_in_minutes", JSONObject().put("type", "INTEGER"))
                )
                .put("required", JSONArray().put("action"))
        )
}

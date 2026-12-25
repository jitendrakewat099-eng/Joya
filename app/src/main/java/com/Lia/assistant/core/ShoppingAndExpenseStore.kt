package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class ShoppingItem(
    val name: String,
    val checked: Boolean = false
)

data class ExpenseEntry(
    val amount: Double,
    val note: String,
    val dateKey: String,
    val timestampMs: Long
)

/**
 * Strictly device-local shopping list & daily expense tracker.
 * Financial records never leave this device or share with third-party apps.
 */
object ShoppingAndExpenseStore {
    private const val MAX_SHOPPING = 60
    private const val MAX_EXPENSES = 120

    fun normalizeItem(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun addShoppingItem(existing: List<ShoppingItem>, rawName: String): List<ShoppingItem> {
        val clean = rawName.trim()
        if (clean.isEmpty()) return existing
        val norm = normalizeItem(clean)
        if (existing.any { normalizeItem(it.name) == norm }) return existing
        return (listOf(ShoppingItem(clean, false)) + existing).take(MAX_SHOPPING)
    }

    fun removeShoppingItem(existing: List<ShoppingItem>, rawName: String): List<ShoppingItem> {
        val norm = normalizeItem(rawName)
        return existing.filterNot { normalizeItem(it.name) == norm || normalizeItem(it.name).contains(norm) }
    }

    fun summarizeShoppingHindi(items: List<ShoppingItem>, limit: Int = 3): String {
        val pending = items.filterNot { it.checked }
        if (pending.isEmpty()) return "ख़रीदारी की सूची अभी खाली है।"
        val shown = pending.take(limit).joinToString(", ") { it.name }
        val extra = pending.size - limit
        return if (extra > 0) {
            "सूची में: $shown — और $extra और चीज़ें हैं। आगे बताऊँ?"
        } else {
            "सूची में: $shown।"
        }
    }

    fun addExpense(
        existing: List<ExpenseEntry>,
        amount: Double,
        note: String,
        dateKey: String = IstTimeHelper.currentIstJson().optString("date_iso", ""),
        timestampMs: Long = System.currentTimeMillis()
    ): List<ExpenseEntry> {
        if (amount <= 0.0) return existing
        val cleanNote = note.trim().ifBlank { "ख़र्च" }.take(60)
        return (listOf(ExpenseEntry(amount, cleanNote, dateKey, timestampMs)) + existing).take(MAX_EXPENSES)
    }

    fun totalForDate(entries: List<ExpenseEntry>, dateKey: String): Double =
        entries.filter { dateKey.isEmpty() || it.dateKey == dateKey }.sumOf { it.amount }

    fun totalAll(entries: List<ExpenseEntry>): Double = entries.sumOf { it.amount }

    fun formatRupees(amount: Double): String =
        if (amount % 1.0 == 0.0) "₹${amount.toLong()}" else String.format(Locale.US, "₹%.2f", amount)

    fun loadShopping(context: Context): List<ShoppingItem> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.SHOPPING_LIST_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("n").trim()
                    if (name.isNotEmpty()) add(ShoppingItem(name, obj.optBoolean("c", false)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveShopping(context: Context, items: List<ShoppingItem>) {
        val arr = JSONArray()
        items.take(MAX_SHOPPING).forEach { item ->
            arr.put(JSONObject().put("n", item.name).put("c", item.checked))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.SHOPPING_LIST_JSON, arr.toString())
    }

    fun loadExpenses(context: Context): List<ExpenseEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.EXPENSES_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amt = obj.optDouble("a", 0.0)
                    if (amt > 0.0) {
                        add(
                            ExpenseEntry(
                                amount = amt,
                                note = obj.optString("n", "ख़र्च"),
                                dateKey = obj.optString("d", ""),
                                timestampMs = obj.optLong("t", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveExpenses(context: Context, entries: List<ExpenseEntry>) {
        val arr = JSONArray()
        entries.take(MAX_EXPENSES).forEach { e ->
            arr.put(
                JSONObject()
                    .put("a", e.amount)
                    .put("n", e.note)
                    .put("d", e.dateKey)
                    .put("t", e.timestampMs)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.EXPENSES_JSON, arr.toString())
    }
}

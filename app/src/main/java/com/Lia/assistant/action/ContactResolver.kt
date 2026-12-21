package com.Lia.assistant.action

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object ContactResolver {
    data class ContactCandidate(val name: String, val number: String)

    sealed class LookupResult {
        data class Found(val name: String, val number: String) : LookupResult()
        data class Ambiguous(val candidates: List<ContactCandidate>) : LookupResult()
        data object NoPermission : LookupResult()
        data object NotFound : LookupResult()
    }

    private val PHONE_CHARS = Regex("^[0-9\\s+\\-().]+$")

    fun looksLikePhoneNumber(query: String): Boolean {
        val clean = query.trim()
        if (clean.isEmpty() || !PHONE_CHARS.matches(clean)) return false
        val digits = clean.count { it.isDigit() }
        return digits >= 5
    }

    fun normalizeDigits(number: String): String = number.filter { it.isDigit() || it == '+' }

    fun rankCandidates(query: String, candidates: List<ContactCandidate>): List<ContactCandidate> {
        val q = query.trim().lowercase()
        if (q.isEmpty() || candidates.isEmpty()) return emptyList()
        return candidates
            .distinctBy { it.name.lowercase() to normalizeDigits(it.number) }
            .sortedWith(
                compareBy<ContactCandidate> { candidate ->
                    val name = candidate.name.trim().lowercase()
                    when {
                        name == q -> 0
                        name.startsWith(q) -> 1
                        name.contains(q) -> 2
                        else -> 3
                    }
                }.thenBy { it.name.length }
            )
    }

    fun lookup(context: Context, query: String): LookupResult {
        val clean = query.trim()
        if (clean.isEmpty()) return LookupResult.NotFound
        if (looksLikePhoneNumber(clean)) {
            return LookupResult.Found(clean, normalizeDigits(clean))
        }

        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return LookupResult.NoPermission

        val candidates = mutableListOf<ContactCandidate>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$clean%")

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && candidates.size < 5) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val num = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isNotEmpty() && num.isNotEmpty()) {
                        candidates += ContactCandidate(name, num)
                    }
                }
            }
        }

        val ranked = rankCandidates(clean, candidates)
        val best = ranked.firstOrNull() ?: return LookupResult.NotFound
        return LookupResult.Found(best.name, best.number)
    }

    fun lookupAll(context: Context, query: String): List<ContactCandidate> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        if (looksLikePhoneNumber(clean)) {
            return listOf(ContactCandidate(clean, normalizeDigits(clean)))
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val candidates = mutableListOf<ContactCandidate>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                arrayOf("%$clean%"),
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && candidates.size < 5) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val num = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isNotEmpty() && num.isNotEmpty()) {
                        candidates += ContactCandidate(name, num)
                    }
                }
            }
        }
        return rankCandidates(clean, candidates)
    }
}

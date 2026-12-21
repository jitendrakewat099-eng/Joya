package com.Lia.assistant.action

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import kotlin.math.abs

object AppLauncher {
    data class Match(val label: String, val packageName: String)

    fun findApp(query: String, labels: Map<String, String>): Match? {
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty() || labels.isEmpty()) return null

        // 1. Exact label match first
        labels[cleanQuery]?.let { return Match(cleanQuery, it) }

        val queryWords = cleanQuery.split(Regex("\\s+")).filter { it.isNotBlank() }

        // 2. Prefix / word-prefix match only (key length >= 3; never loose substring)
        val candidates = labels.entries.filter { (label, _) ->
            if (label.length < 3) return@filter false
            if (label.startsWith(cleanQuery) || cleanQuery.startsWith(label)) {
                true
            } else {
                val labelWords = label.split(Regex("\\s+")).filter { it.isNotBlank() }
                queryWords.isNotEmpty() && queryWords.all { qw ->
                    labelWords.any { lw -> lw.startsWith(qw) }
                }
            }
        }

        val best = candidates.minByOrNull { abs(it.key.length - cleanQuery.length) } ?: return null
        return Match(best.key, best.value)
    }

    suspend fun launch(context: Context, query: String): Result {
        val labels = InstalledAppLabelCache.get(context)
        val match = findApp(query, labels) ?: return Result.NotFound(query)
        val pm = context.applicationContext.packageManager
        val intent = pm.getLaunchIntentForPackage(match.packageName) ?: return Result.NotFound(query)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.applicationContext.startActivity(intent)
            Result.Launched(match.label, match.packageName)
        } catch (_: ActivityNotFoundException) {
            Result.NotFound(query)
        } catch (_: SecurityException) {
            Result.Failed("Permission denied opening ${match.label}")
        }
    }

    sealed class Result {
        data class Launched(val label: String, val packageName: String) : Result()
        data class NotFound(val query: String) : Result()
        data class Failed(val reason: String) : Result()
    }
}

package com.Lia.assistant.action

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object InstalledAppLabelCache {
    private const val TTL_MS = 15 * 60 * 1000L
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedMap: Map<String, String> = emptyMap()

    @Volatile
    private var cachedAtMs: Long = 0L

    fun prewarm(context: Context) {
        val ctx = context.applicationContext
        scope.launch { get(ctx) }
    }

    suspend fun get(context: Context): Map<String, String> {
        val now = System.currentTimeMillis()
        if (cachedMap.isNotEmpty() && now - cachedAtMs < TTL_MS) {
            return cachedMap
        }
        return mutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (cachedMap.isNotEmpty() && recheckNow - cachedAtMs < TTL_MS) {
                return@withLock cachedMap
            }
            withContext(Dispatchers.IO) {
                val pm = context.applicationContext.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
                val map = LinkedHashMap<String, String>(resolved.size)
                resolved.forEach { info ->
                    val label = info.loadLabel(pm).toString().trim().lowercase()
                    val pkg = info.activityInfo?.packageName.orEmpty()
                    if (label.isNotEmpty() && pkg.isNotEmpty() && !map.containsKey(label)) {
                        map[label] = pkg
                    }
                }
                cachedMap = map
                cachedAtMs = System.currentTimeMillis()
                map
            }
        }
    }

    fun invalidate() {
        cachedMap = emptyMap()
        cachedAtMs = 0L
    }
}

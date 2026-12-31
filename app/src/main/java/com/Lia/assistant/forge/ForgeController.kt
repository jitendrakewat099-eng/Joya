package com.Lia.assistant.forge

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.app.NotificationCompat
import com.Lia.assistant.MainActivity
import com.Lia.assistant.R
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.voice.FirebaseAiChatClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

enum class ForgePhase { IDLE, BUILDING, DONE, FAILED, CANCELLED }

data class ForgeMetrics(
    val chars: Int = 0,
    val sections: Int = 0,
    val elapsedSec: Float = 0f,
    val tokensPerSec: Int = 0
)

data class ForgeUiState(
    val phase: ForgePhase = ForgePhase.IDLE,
    val prompt: String = "",
    val isEdit: Boolean = false,
    val stage: ForgeStage = ForgeStage.IGNITING,
    val progress: Float = 0f,
    val metrics: ForgeMetrics = ForgeMetrics(),
    val sections: List<String> = emptyList(),
    val log: List<String> = emptyList(),
    val logSeq: Int = 0,
    val buildId: Int = 0,
    val file: File? = null,
    val finalHtml: String? = null,
    val error: String? = null
)

sealed class ForgeStartResult {
    data object Started : ForgeStartResult()
    data object MissingKey : ForgeStartResult()
    data object Offline : ForgeStartResult()
    data object Busy : ForgeStartResult()
    data object NothingToEdit : ForgeStartResult()

    fun spokenSummary(): String = when (this) {
        Started -> "Opening the Website Forge and building your site."
        MissingKey -> "Please add your Gemini API key in Settings first."
        Offline -> "You seem offline. Connect to the internet to forge a website."
        Busy -> "The Forge is already building a website right now."
        NothingToEdit -> "There is no active website to edit yet."
    }
}

object ForgeController {
    const val EXTRA_OPEN_FORGE = "com.Lia.assistant.extra.OPEN_FORGE"
    private const val NOTIFICATION_CHANNEL_ID = "lia_forge_done"
    private const val NOTIFICATION_ID = 4202
    private const val EMIT_THROTTLE_MS = 120L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val buildCounter = AtomicInteger(0)

    private val _state = MutableStateFlow(ForgeUiState())
    val state: StateFlow<ForgeUiState> = _state.asStateFlow()

    private val _pendingOpen = MutableStateFlow(false)
    val pendingOpen: StateFlow<Boolean> = _pendingOpen.asStateFlow()

    @Volatile
    var isScreenVisible: Boolean = false

    @Volatile
    private var partialBuffer = StringBuilder()

    private var buildJob: Job? = null

    fun requestOpen() {
        _pendingOpen.value = true
    }

    fun consumePendingOpen() {
        _pendingOpen.value = false
    }

    fun partialHtml(): String = partialBuffer.toString()

    fun websitesDir(context: Context): File =
        File(context.applicationContext.filesDir, "Websites").apply { mkdirs() }

    fun listSavedWebsites(context: Context): List<File> =
        websitesDir(context)
            .listFiles { f -> f.isFile && f.extension.equals("html", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun start(context: Context, prompt: String, isEdit: Boolean = false): ForgeStartResult {
        val ctx = context.applicationContext
        if (_state.value.phase == ForgePhase.BUILDING) return ForgeStartResult.Busy
        val useServerAi = FirebaseAiChatClient.isAvailable()
        if (!useServerAi && !ApiKeyStore.hasKey(ctx)) return ForgeStartResult.MissingKey
        if (!isOnline(ctx)) return ForgeStartResult.Offline

        val cleanPrompt = prompt.trim()
        val currentHtml = _state.value.finalHtml
            ?: _state.value.file?.takeIf { it.exists() }?.runCatching { readText() }?.getOrNull()
        if (isEdit && currentHtml.isNullOrBlank()) return ForgeStartResult.NothingToEdit
        if (cleanPrompt.isEmpty()) return ForgeStartResult.NothingToEdit

        val apiKey = ApiKeyStore.getKey(ctx)
        val systemPrompt = if (isEdit && !currentHtml.isNullOrBlank()) {
            ForgeSystemPrompt.forEdit(currentHtml, cleanPrompt)
        } else {
            ForgeSystemPrompt.forNewSite(cleanPrompt)
        }

        val id = buildCounter.incrementAndGet()
        partialBuffer = StringBuilder()
        val startedAtMs = System.currentTimeMillis()
        var lastEmitMs = 0L
        var lastStage = ForgeStage.IGNITING
        var lastSectionCount = 0
        var lastKbLogged = 0
        val logEntries = ArrayDeque<String>()
        var logSeq = 0

        fun appendLog(line: String) {
            logSeq++
            logEntries.addLast(line)
            while (logEntries.size > 16) logEntries.removeFirst()
        }

        appendLog(ForgeStage.IGNITING.label)
        _state.value = ForgeUiState(
            phase = ForgePhase.BUILDING,
            prompt = cleanPrompt,
            isEdit = isEdit,
            stage = ForgeStage.IGNITING,
            progress = ForgeStage.IGNITING.baseProgress,
            log = logEntries.toList(),
            logSeq = logSeq,
            buildId = id
        )

        buildJob?.cancel()
        buildJob = scope.launch {
            val streamFlow = if (useServerAi) {
                FirebaseAiChatClient.streamWebsite(systemPrompt)
            } else {
                WebsiteForgeClient.streamWebsite(apiKey, systemPrompt)
            }
            streamFlow.collect { event ->
                when (event) {
                    is ForgeStreamEvent.Retrying -> {
                        appendLog(event.reason)
                        _state.value = _state.value.copy(
                            log = logEntries.toList(),
                            logSeq = logSeq
                        )
                    }

                    is ForgeStreamEvent.Chunk -> {
                        partialBuffer.append(event.text)
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs < EMIT_THROTTLE_MS) return@collect
                        lastEmitMs = now

                        val htmlSoFar = partialBuffer.toString()
                        val stage = ForgeStageDetector.detect(htmlSoFar)
                        val sectionNames = ForgeStageDetector.extractSectionNames(htmlSoFar)
                        if (stage != lastStage) {
                            lastStage = stage
                            appendLog(stage.label)
                        }
                        if (sectionNames.size > lastSectionCount) {
                            sectionNames.drop(lastSectionCount).forEach { name ->
                                appendLog("Laying out $name")
                            }
                            lastSectionCount = sectionNames.size
                        }
                        val kb = htmlSoFar.length / 1024
                        if (kb >= lastKbLogged + 10) {
                            lastKbLogged = (kb / 10) * 10
                            appendLog("Streamed ${lastKbLogged} KB")
                        }
                        val elapsed = ((now - startedAtMs) / 1000f).coerceAtLeast(0.1f)
                        val tokPerSec = ((htmlSoFar.length / 4f) / elapsed).toInt()
                        _state.value = _state.value.copy(
                            phase = ForgePhase.BUILDING,
                            stage = stage,
                            progress = ForgeStageDetector.estimateProgress(stage, htmlSoFar.length, false),
                            metrics = ForgeMetrics(
                                chars = htmlSoFar.length,
                                sections = sectionNames.size,
                                elapsedSec = elapsed,
                                tokensPerSec = tokPerSec
                            ),
                            sections = sectionNames,
                            log = logEntries.toList(),
                            logSeq = logSeq
                        )
                    }

                    is ForgeStreamEvent.Finished -> {
                        val outFile = File(websitesDir(ctx), "website_${System.currentTimeMillis()}.html")
                        runCatching { outFile.writeText(event.fullHtml, Charsets.UTF_8) }
                        partialBuffer = StringBuilder(event.fullHtml)
                        val sectionNames = ForgeStageDetector.extractSectionNames(event.fullHtml)
                        val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000f).coerceAtLeast(0.1f)
                        appendLog("Website ready")
                        _state.value = _state.value.copy(
                            phase = ForgePhase.DONE,
                            stage = ForgeStage.POLISHING,
                            progress = 1f,
                            metrics = ForgeMetrics(
                                chars = event.fullHtml.length,
                                sections = sectionNames.size,
                                elapsedSec = elapsed,
                                tokensPerSec = ((event.fullHtml.length / 4f) / elapsed).toInt()
                            ),
                            sections = sectionNames,
                            log = logEntries.toList(),
                            logSeq = logSeq,
                            file = outFile,
                            finalHtml = event.fullHtml,
                            error = null
                        )
                        if (!isScreenVisible) {
                            postReadyNotification(ctx, cleanPrompt)
                        }
                    }

                    is ForgeStreamEvent.Failed -> {
                        appendLog("Build interrupted")
                        _state.value = _state.value.copy(
                            phase = ForgePhase.FAILED,
                            error = event.message,
                            log = logEntries.toList(),
                            logSeq = logSeq
                        )
                    }
                }
            }
        }
        return ForgeStartResult.Started
    }

    fun edit(context: Context, change: String): ForgeStartResult =
        start(context, change, isEdit = true)

    fun retry(context: Context): ForgeStartResult {
        val current = _state.value
        val prompt = current.prompt.ifBlank { return ForgeStartResult.NothingToEdit }
        return start(context, prompt, isEdit = false)
    }

    fun cancel() {
        buildJob?.cancel()
        buildJob = null
        if (_state.value.phase == ForgePhase.BUILDING) {
            _state.value = _state.value.copy(phase = ForgePhase.CANCELLED)
        }
    }

    fun reset() {
        buildJob?.cancel()
        buildJob = null
        partialBuffer = StringBuilder()
        _state.value = ForgeUiState()
    }

    fun openSaved(file: File) {
        val html = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return
        val sections = ForgeStageDetector.extractSectionNames(html)
        partialBuffer = StringBuilder(html)
        _state.value = ForgeUiState(
            phase = ForgePhase.DONE,
            prompt = file.nameWithoutExtension.replace('_', ' '),
            stage = ForgeStage.POLISHING,
            progress = 1f,
            metrics = ForgeMetrics(chars = html.length, sections = sections.size),
            sections = sections,
            buildId = buildCounter.incrementAndGet(),
            file = file,
            finalHtml = html
        )
    }

    fun deleteSaved(file: File): Boolean {
        val deleted = runCatching { file.delete() }.getOrDefault(false)
        if (deleted && _state.value.file?.absolutePath == file.absolutePath) {
            reset()
        }
        return deleted
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun postReadyNotification(context: Context, prompt: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.notification_channel_forge_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_forge_desc)
        }
        manager.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            context,
            42,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_FORGE, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Your website is ready")
            .setContentText(prompt.take(64))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}

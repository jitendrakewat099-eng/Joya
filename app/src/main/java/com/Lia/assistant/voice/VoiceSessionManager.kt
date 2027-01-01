package com.Lia.assistant.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.Lia.assistant.action.ActionExecutor
import com.Lia.assistant.action.AppLauncher
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.action.DeviceControlHelper
import com.Lia.assistant.action.IncomingCallAnnouncer
import com.Lia.assistant.action.InstalledAppLabelCache
import com.Lia.assistant.action.MediaAndStoreHandlers
import com.Lia.assistant.core.ConnectionLogStore
import com.Lia.assistant.core.CustomCommandStore
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.JoyaActionLogAndMemory
import com.Lia.assistant.core.JoyaHealthCheck
import com.Lia.assistant.core.OfflineCommandRouter
import com.Lia.assistant.core.OfflineIntent
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.core.UserDoNotRulesStore
import com.Lia.assistant.core.VoiceControlIntent
import com.Lia.assistant.core.VoiceControlIntentParser
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.data.Personality
import com.Lia.assistant.data.PersonalityRepository
import com.Lia.assistant.data.VoiceOption
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.license.AccessKeyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

object VoiceSessionManager {
    private const val RECONNECT_DELAY_MS = 250L
    private const val MAX_FAST_RECONNECT_ATTEMPTS = 8
    private const val PLAYBACK_SILENCE_WATCHDOG_MS = 300L
    private const val VAD_THRESHOLD = 0.022f

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectMutex = Mutex()
    private val reconnectMutex = Mutex()
    private val sessionEpoch = AtomicLong(0L)

    val latencyTracker = VoiceLatencyTracker()
    private val memory = ConversationMemory()

    private val _state = MutableStateFlow(NovaOrbState.IDLE)
    val state: StateFlow<NovaOrbState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _statusText = MutableStateFlow("Tap to talk")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _isReconnectingSilently = MutableStateFlow(false)
    val isReconnectingSilently: StateFlow<Boolean> = _isReconnectingSilently.asStateFlow()

    private val _showQuietConnectingDot = MutableStateFlow(false)
    val showQuietConnectingDot: StateFlow<Boolean> = _showQuietConnectingDot.asStateFlow()

    private val _powerSaveActive = MutableStateFlow(false)
    val powerSaveActive: StateFlow<Boolean> = _powerSaveActive.asStateFlow()

    private val _lowBandwidthActive = MutableStateFlow(false)
    val lowBandwidthActive: StateFlow<Boolean> = _lowBandwidthActive.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _activeLiveModel = MutableStateFlow(GeminiLiveClient.MODEL)
    val activeLiveModel: StateFlow<String> = _activeLiveModel.asStateFlow()

    private val _currentPersonality = MutableStateFlow(Personality.GF_MODE)
    val currentPersonality: StateFlow<Personality> = _currentPersonality.asStateFlow()

    private val _currentLanguage = MutableStateFlow(LanguagePreference.AUTO)
    val currentLanguage: StateFlow<LanguagePreference> = _currentLanguage.asStateFlow()

    private val _detectedLanguage = MutableStateFlow(DetectedLanguage.UNKNOWN)
    val detectedLanguage: StateFlow<DetectedLanguage> = _detectedLanguage.asStateFlow()

    private val _vadActive = MutableStateFlow(false)
    val vadActive: StateFlow<Boolean> = _vadActive.asStateFlow()

    private val _lastUserTranscript = MutableStateFlow("")
    val lastUserTranscript: StateFlow<String> = _lastUserTranscript.asStateFlow()

    private val _lastAssistantTranscript = MutableStateFlow("")
    val lastAssistantTranscript: StateFlow<String> = _lastAssistantTranscript.asStateFlow()

    private var appContext: Context? = null
    private var liveClient: GeminiLiveClient? = null
    private var audioIO: LiveAudioIO? = null
    private var reconnectJob: Job? = null
    private var watchdogJob: Job? = null
    private var quietDotJob: Job? = null
    private var playbackWatchdogJob: Job? = null
    private var quietTimerJob: Job? = null
    private var quietAckFallbackJob: Job? = null
    private var messageAlertJob: Job? = null
    private var pickupDetector: PhonePickupDetector? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioFocusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var micStartedForEpoch = -1L

    @Volatile
    private var isPlayingTurn = false

    @Volatile
    private var reconnectAttempts = 0

    @Volatile
    private var everConnectedThisSession = false

    @Volatile
    private var activeLiveModelIndex = 0

    @Volatile
    private var rejectedModelsThisBurst = 0

    @Volatile
    private var sessionResumptionHandle: String? = null

    @Volatile
    private var currentAttemptUsedHandle = false

    @Volatile
    private var useSessionExtensions = true

    @Volatile
    private var includeToolsInSetup = true

    @Volatile
    private var pendingTapGreeting = false

    @Volatile
    private var authErrorSpokenThisSession = false

    @Volatile
    private var modelsFailedSpokenThisSession = false

    @Volatile
    private var offlineNotifiedThisDrop = false

    @Volatile
    private var lowBatteryWarnedThisSession = false

    @Volatile
    private var thermalThrottled = false

    @Volatile
    private var audioFocusLostByOtherApp = false

    @Volatile
    private var sessionStartMs = 0L

    @Volatile
    private var sessionDisconnectCount = 0

    @Volatile
    private var lastHeardRawText = ""

    @Volatile
    private var lastSpokenReply = ""

    @Volatile
    private var lastToolName = ""

    @Volatile
    private var lastToolArgsJson = ""

    @Volatile
    private var pendingTurnOnDrop = ""

    @Volatile
    private var lastDisconnectStartMs = 0L

    @Volatile
    private var lastKnownNetworkType = "Unknown"

    @Volatile
    private var lastDisconnectReason = "reconnect"

    @Volatile
    private var lastLiveActivityMs = 0L

    @Volatile
    private var lastConnectAttemptMs = 0L

    @Volatile
    private var lastThinkingStartMs = 0L

    @Volatile
    private var consecutiveSendFailures = 0

    @Volatile
    private var unansweredUserTurn = ""

    @Volatile
    private var pendingWakeGreeting = false

    @Volatile
    private var pendingWakeCommand = ""

    fun queueWakeTrigger(trailingCommand: String) {
        val cmd = trailingCommand.trim()
        if (cmd.isNotEmpty()) {
            pendingWakeCommand = cmd
            pendingWakeGreeting = false
        } else {
            pendingWakeGreeting = true
            pendingWakeCommand = ""
        }
    }

    fun start(context: Context) {
        val ctx = context.applicationContext
        if (_isActive.value) return

        // Enforce flavor access gate (no-op returning allowed in play flavor)
        val licenseCheck = AccessKeyManager.canUseAssistant(ctx)
        if (!licenseCheck.allowed) {
            _state.value = NovaOrbState.ERROR
            _lastError.value = licenseCheck.message
            _statusText.value = licenseCheck.message
            if (!QuietModeController.isSilencedNow()) {
                LocalTtsFallback.speak(ctx, licenseCheck.message)
            }
            return
        }

        if (!ApiKeyStore.hasKey(ctx)) {
            _state.value = NovaOrbState.ERROR
            _lastError.value = "Add your Gemini API key in Settings first."
            _statusText.value = "Gemini API key needed"
            if (!QuietModeController.isSilencedNow()) {
                LocalTtsFallback.speak(ctx, "बॉस, Settings में Gemini API key जोड़ दो या अपडेट कर दो, अभी चाबी नहीं मिली।")
            }
            return
        }

        appContext = ctx
        _isActive.value = true
        _isReconnectingSilently.value = false
        _showQuietConnectingDot.value = false
        _powerSaveActive.value = false
        _lastError.value = null
        _muted.value = false
        _amplitude.value = 0f
        _vadActive.value = false
        _detectedLanguage.value = DetectedLanguage.UNKNOWN
        _lastUserTranscript.value = ""
        _lastAssistantTranscript.value = ""
        _state.value = NovaOrbState.CONNECTING
        _statusText.value = "Connecting..."

        memory.clear()
        latencyTracker.reset()
        EchoGuard.reset()
        quietTimerJob?.cancel(); quietTimerJob = null
        quietAckFallbackJob?.cancel(); quietAckFallbackJob = null
        quietDotJob?.cancel(); quietDotJob = null
        QuietModeController.reset()
        FamilyGreetingController.reset()
        LiveCameraController.resetUserPreference()
        reconnectAttempts = 0
        rejectedModelsThisBurst = 0
        sessionResumptionHandle = null
        currentAttemptUsedHandle = false
        useSessionExtensions = true
        includeToolsInSetup = true
        pendingTapGreeting = !pendingWakeGreeting && pendingWakeCommand.isBlank()
        authErrorSpokenThisSession = false
        modelsFailedSpokenThisSession = false
        everConnectedThisSession = false
        offlineNotifiedThisDrop = false
        lowBatteryWarnedThisSession = false
        thermalThrottled = false
        audioFocusLostByOtherApp = false
        sessionStartMs = System.currentTimeMillis()
        sessionDisconnectCount = 0
        lastHeardRawText = ""
        lastSpokenReply = ""
        lastToolName = ""
        lastToolArgsJson = ""
        pendingTurnOnDrop = ""
        lastDisconnectStartMs = 0L
        lastKnownNetworkType = NetworkResilience.networkTypeLabel(ctx)
        lastDisconnectReason = "reconnect"
        lastLiveActivityMs = System.currentTimeMillis()
        isPlayingTurn = false
        micStartedForEpoch = -1L
        registerAudioFocus(ctx)
        registerNetworkCallback(ctx)
        startConnectionWatchdog(ctx)

        scope.launch { runCatching { JoyaHealthCheck.runAndRecord(ctx) } }

        syncPickupDetector(ctx)
        IncomingCallAnnouncer.start(ctx) { callerLabel ->
            if (QuietModeController.isSilencedNow()) return@start
            val announcement = ZoyaCallHelper.formatAnnouncement(
                template = "बॉस, {caller_name} का फ़ोन आ रहा है।",
                callerDisplayName = callerLabel,
                phoneE164 = null
            )
            ZoyaGlowController.triggerAlert("call_alert", callerLabel.take(20), holdMs = 8_000L, playChime = true)
            val client = liveClient
            if (_isActive.value && client != null && client.isConnected) {
                client.sendClientTextTurn(
                    "Incoming call alert right now from: $callerLabel. Announce loudly and clearly in sweet feminine Hindi: " +
                        "\"$announcement उठा लूँ या काट दूँ?\" " +
                        "If the caller later asks for money, bank details, OTP, or password, give nothing and warn immediately. " +
                        "Note honestly if asked that Android does not let normal apps inject AI voice directly inside a cellular phone call."
                )
            } else {
                LocalTtsFallback.speak(ctx, "$announcement उठा लूँ या काट दूँ?")
            }
        }

        messageAlertJob?.cancel()
        messageAlertJob = scope.launch {
            IncomingMessageEventBus.alerts.collect { alert ->
                val autoReadOn = NovaPreferences.getBoolean(
                    ctx,
                    NovaPreferences.Keys.AUTO_READ_ALL_NOTIFICATIONS,
                    false
                )
                if (!autoReadOn || !_isActive.value || QuietModeController.isSilencedNow()) return@collect
                val ownerRaw = NovaPreferences.getString(
                    ctx,
                    NovaPreferences.Keys.USER_NAME,
                    IdentityResponder.DEFAULT_OWNER_NAME
                ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
                val ownerHindi = IdentityResponder.hindiDisplayName(ownerRaw, "Jitendra", "जितेंद्र")
                val livePrompt = IncomingMessageEventBus.formatLivePrompt(ownerHindi, alert)
                val client = liveClient
                if (client != null && client.isConnected) {
                    client.sendClientTextTurn(livePrompt)
                } else {
                    LocalTtsFallback.speak(ctx, IncomingMessageEventBus.formatSpokenAnnouncement(ownerHindi, alert))
                }
            }
        }

        InstalledAppLabelCache.prewarm(ctx)

        val baseVolume = NovaPreferences.getFloat(ctx, NovaPreferences.Keys.VOICE_VOLUME, 1.0f)
        val volume = effectiveVolume(ctx, baseVolume)
        audioIO = LiveAudioIO(
            context = ctx.applicationContext,
            onMicChunk = { chunk ->
                val client = liveClient
                if (_isActive.value && !_muted.value && !EchoGuard.isMicMuted() && client != null && client.isConnected) {
                    val sent = client.sendAudio(chunk)
                    if (sent) {
                        consecutiveSendFailures = 0
                    } else {
                        consecutiveSendFailures++
                        if (consecutiveSendFailures >= NetworkResilience.maxSendFailures(_lowBandwidthActive.value)) {
                            consecutiveSendFailures = 0
                            preserveUnansweredTurn()
                            client.forceClose()
                            scheduleReconnect(ctx, immediate = true)
                        }
                    }
                }
            },
            onMicAmplitude = { rms ->
                val speakingNow = rms >= VAD_THRESHOLD && !_muted.value && !EchoGuard.isMicMuted()
                _vadActive.value = speakingNow
                if (!isPlayingTurn) {
                    _amplitude.value = if (_muted.value) 0f else rms
                }
                if (speakingNow) {
                    lastLiveActivityMs = System.currentTimeMillis()
                    latencyTracker.markUserSpeechEnd()
                }
            }
        ).apply { setVolume(volume) }

        scope.launch {
            runCatching { connectSession(ctx, isResuming = false) }
                .onFailure { if (_isActive.value) scheduleReconnect(ctx) }
        }
    }

    private suspend fun connectSession(ctx: Context, isResuming: Boolean) {
        connectMutex.withLock {
            if (!_isActive.value) return
            lastConnectAttemptMs = System.currentTimeMillis()
            consecutiveSendFailures = 0
            val epoch = sessionEpoch.incrementAndGet()
            playbackWatchdogJob?.cancel()
            playbackWatchdogJob = null
            if (isPlayingTurn) {
                isPlayingTurn = false
                EchoGuard.notifyPlaybackStopped()
            }

            if (isResuming) {
                liveClient?.forceClose()
            } else {
                liveClient?.disconnect()
            }
            liveClient = null

            val personality = PersonalityRepository.getPersonality(ctx)
            val language = PersonalityRepository.getLanguage(ctx)
            val assistantName = PersonalityRepository.getAssistantName(ctx)
            val silentResume = isResuming && everConnectedThisSession
            if (silentResume) {
                _isReconnectingSilently.value = true
                _state.value = NovaOrbState.LISTENING
                _statusText.value = "$assistantName is listening..."
            } else {
                _isReconnectingSilently.value = false
                _state.value = NovaOrbState.CONNECTING
                _statusText.value = "Connecting..."
            }
            val userName = NovaPreferences.getString(
                ctx,
                NovaPreferences.Keys.USER_NAME,
                IdentityResponder.DEFAULT_OWNER_NAME
            ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
            val speechSpeed = NovaPreferences.getFloat(
                ctx,
                NovaPreferences.Keys.SPEECH_SPEED,
                1.1f
            ).coerceIn(0.6f, 1.6f)
            val voiceName = VoiceOption.toGeminiVoice(PersonalityRepository.getVoiceName(ctx))

            _currentPersonality.value = personality
            _currentLanguage.value = language

            val batteryHint = runCatching {
                val b = DeviceControlHelper.getBatteryStatus(ctx)
                val pct = b.optInt("percent", -1)
                val charging = b.optBoolean("is_charging", false)
                if (pct in 1..20 && !charging) {
                    "Live phone note: battery is low at $pct% and discharging — warmly remind $userName once to charge the phone."
                } else null
            }.getOrNull()

            val cameraHint = when {
                !LiveCameraController.hasPermission(ctx) ->
                    "Live camera status: Camera permission is NOT granted right now. Do NOT pretend you can see $userName; say honestly if asked."
                LiveCameraController.userPausedCamera.value ->
                    "Live camera status: Camera is currently turned OFF by $userName. Do NOT pretend you can see right now until turned back on."
                else -> null
            }

            val resumeNote = if (isResuming) {
                "Weak-network resume: Connection briefly dropped and just reconnected. Continue the conversation smoothly right where it stopped — DO NOT restart or greet again."
            } else null

            val ownerHindi = IdentityResponder.hindiDisplayName(
                rawName = userName,
                defaultEnglish = IdentityResponder.DEFAULT_OWNER_NAME,
                defaultHindi = "जितेंद्र"
            )
            val familyNote = FamilyRelationMatcher.buildRecapNote(
                FamilyGreetingController.activeRelation.value,
                ownerHindi
            )

            val offlineCount = OfflineMessageQueue.pendingCount(ctx)
            val offlineNote = if (offlineCount > 0) {
                "Offline queue note: $offlineCount WhatsApp message(s) are queued waiting for confirmation/send when online."
            } else null

            val moodNote = if (
                personality == com.Lia.assistant.data.Personality.GF_MODE ||
                personality == com.Lia.assistant.data.Personality.COMPANION ||
                JoyaMoodController.mood.value != JoyaMood.HAPPY
            ) {
                JoyaMoodController.promptDirective(
                    mood = JoyaMoodController.mood.value,
                    assistantName = assistantName,
                    userName = userName
                )
            } else null

            val doNotBlock = UserDoNotRulesStore.buildPromptBlock(UserDoNotRulesStore.load(ctx))

            val lowBwPref = NovaPreferences.getString(ctx, NovaPreferences.Keys.LOW_BANDWIDTH_MODE, "AUTO")
            val currentBars = NetworkResilience.signalBars(ctx)
            val lowBw = NetworkResilience.shouldEnableLowBandwidth(lowBwPref, currentBars)
            _lowBandwidthActive.value = lowBw
            audioIO?.lowBandwidthMode = lowBw
            val slowNetHint = if (lowBw) {
                "Slow network mode active (1-2 bars): give short, crisp, complete spoken sentences with zero filler so audio never breaks."
            } else null

            val recap = listOfNotNull(
                resumeNote,
                if (isResuming) memory.recap() else null,
                doNotBlock,
                familyNote,
                moodNote,
                slowNetHint,
                AppLockPolicyController.statusNote(ctx),
                offlineNote,
                batteryHint,
                cameraHint
            ).joinToString("\n").takeIf { it.isNotBlank() }

            val activeMode = com.Lia.assistant.core.JoyaModeStore.mode.value
            val layeredMemoryBlock = com.Lia.assistant.core.LayeredMemoryStore.buildPromptContext(
                l1Summary = com.Lia.assistant.core.LayeredMemoryStore.loadL1(ctx),
                entries = com.Lia.assistant.core.LayeredMemoryStore.loadEntries(ctx),
                query = resumeNote.orEmpty()
            )
            val responseLength = ResponseLengthPref.fromStored(
                NovaPreferences.getString(ctx, NovaPreferences.Keys.RESPONSE_LENGTH_PREF, "NORMAL")
            )
            val prompt = PersonalityPromptBuilder.build(
                personality = personality,
                language = language,
                detectedLanguage = _detectedLanguage.value,
                recap = recap,
                assistantName = assistantName,
                userName = userName,
                speechSpeed = speechSpeed,
                responseLength = responseLength,
                operationalMode = activeMode,
                layeredMemoryBlock = layeredMemoryBlock
            )

            val apiKeyRaw = ApiKeyStore.getKey(ctx)
            val apiKey = com.Lia.assistant.data.ApiBudgetManager.selectHealthyKeys(apiKeyRaw).firstOrNull()
                ?: apiKeyRaw
            val chosenModel = GeminiLiveClient.LIVE_MODEL_CHAIN[
                activeLiveModelIndex.coerceIn(0, GeminiLiveClient.LIVE_MODEL_CHAIN.lastIndex)
            ]
            _activeLiveModel.value = chosenModel
            val handleToUse = if (isResuming && useSessionExtensions) sessionResumptionHandle else null
            currentAttemptUsedHandle = !handleToUse.isNullOrBlank()
            val client = GeminiLiveClient(
                apiKey = apiKey,
                listener = createListener(ctx, epoch, assistantName),
                model = chosenModel
            )
            liveClient = client
            client.connect(
                systemInstruction = prompt,
                voiceName = voiceName,
                lowBandwidth = lowBw,
                resumptionHandle = handleToUse,
                enableSessionExtensions = useSessionExtensions,
                includeTools = includeToolsInSetup && activeMode.allowExternalTools
            )
        }
    }

    private fun createListener(
        ctx: Context,
        epoch: Long,
        assistantName: String
    ): GeminiLiveClient.Listener = object : GeminiLiveClient.Listener {
        private fun isCurrent(): Boolean = _isActive.value && sessionEpoch.get() == epoch

        override fun onSetupComplete() {
            if (!isCurrent()) return
            LocalTtsFallback.stop()
            quietDotJob?.cancel()
            quietDotJob = null
            reconnectAttempts = 0
            rejectedModelsThisBurst = 0
            currentAttemptUsedHandle = false
            if (lastDisconnectStartMs > 0L) {
                val recoveryMs = (System.currentTimeMillis() - lastDisconnectStartMs).coerceAtLeast(0L)
                ConnectionLogStore.record(ctx, lastKnownNetworkType, recoveryMs, lastDisconnectReason)
                lastDisconnectStartMs = 0L
                lastDisconnectReason = "reconnect"
            }
            lastKnownNetworkType = NetworkResilience.networkTypeLabel(ctx)
            everConnectedThisSession = true
            offlineNotifiedThisDrop = false
            _isReconnectingSilently.value = false
            _showQuietConnectingDot.value = false
            _lastError.value = null
            _state.value = NovaOrbState.LISTENING
            _statusText.value = "$assistantName is listening..."
            ZoyaGlowController.triggerAlert("touch_start_listening", "Listening", holdMs = 0L, playChime = true)
            if (micStartedForEpoch != epoch) {
                micStartedForEpoch = epoch
                val ok = audioIO?.startMic() ?: false
                if (!ok) {
                    // Wait briefly for WakeWordStandbyManager's SpeechRecognizer to release the mic hardware, then retry.
                    scope.launch {
                        var started = false
                        repeat(2) {
                            delay(250L)
                            if (!isCurrent()) return@launch
                            if (audioIO?.startMic() == true) {
                                started = true
                                return@repeat
                            }
                        }
                        if (!started && isCurrent()) {
                            _lastError.value = "Microphone unavailable"
                            _state.value = NovaOrbState.ERROR
                            _statusText.value = "Microphone unavailable"
                            if (!QuietModeController.isSilencedNow()) {
                                LocalTtsFallback.speak(ctx, "बॉस, माइक चालू नहीं हो पा रहा है — कृपया माइक्रोफ़ोन अनुमति चेक करो।")
                            }
                        }
                    }
                }
            }
            val queued = pendingTurnOnDrop.trim()
            val wakeCmd = pendingWakeCommand.trim()
            val greetWake = pendingWakeGreeting
            val greetTap = pendingTapGreeting
            if (queued.isNotEmpty()) {
                pendingTurnOnDrop = ""
                pendingWakeCommand = ""
                pendingWakeGreeting = false
                pendingTapGreeting = false
                liveClient?.sendClientTextTurn(
                    "Connection dropped briefly right after the user said: \"$queued\". Respond directly to that without repeating greetings."
                )
            } else if (wakeCmd.isNotEmpty()) {
                pendingWakeCommand = ""
                pendingWakeGreeting = false
                pendingTapGreeting = false
                lastLiveActivityMs = System.currentTimeMillis()
                liveClient?.sendClientTextTurn(wakeCmd)
            } else if (greetWake) {
                pendingWakeGreeting = false
                pendingTapGreeting = false
                lastLiveActivityMs = System.currentTimeMillis()
                liveClient?.sendClientTextTurn(
                    "User just called you by wake word to start a live chat. Greet warmly and briefly in sweet feminine Hindi right now: \"हाँ बॉस, बोलो मैं सुन रही हूँ! आज क्या काम करना है?\""
                )
            } else if (greetTap) {
                pendingTapGreeting = false
                lastLiveActivityMs = System.currentTimeMillis()
                liveClient?.sendClientTextTurn(
                    "User just tapped Talk to start a live chat. Greet warmly and briefly in sweet feminine Hindi right now: \"हाँ बॉस, बोलो मैं सुन रही हूँ!\""
                )
            }
            startLiveCameraIfAllowed(ctx)
        }

        override fun onAudioChunk(bytes: ByteArray) {
            if (!isCurrent()) return
            if (QuietModeController.isSilencedNow()) {
                _amplitude.value = 0f
                return
            }
            if (!isPlayingTurn) {
                isPlayingTurn = true
                EchoGuard.notifyPlaybackStarted()
                latencyTracker.markFirstAudioByte()
            }
            unansweredUserTurn = ""
            lastLiveActivityMs = System.currentTimeMillis()
            val rms = audioIO?.playChunk(bytes) ?: 0f
            _state.value = NovaOrbState.SPEAKING
            _statusText.value = "$assistantName is speaking..."
            if (ZoyaGlowController.canOverrideWithStateGlow()) {
                ZoyaGlowController.triggerAlert("voice_transcription", "Speaking")
            }
            _amplitude.value = rms.coerceIn(0.08f, 1f)
            armPlaybackSilenceWatchdog(epoch, assistantName)
        }

        override fun onInputTranscript(text: String) {
            if (!isCurrent()) return
            val corrected = JoyaActionLogAndMemory.applyCorrections(
                text.trim(),
                JoyaActionLogAndMemory.loadCorrections(ctx)
            )
            val clean = corrected.trim()
            if (clean.isEmpty()) return
            lastLiveActivityMs = System.currentTimeMillis()
            unansweredUserTurn = clean

            // Thinking fillers ("उम्म", "मतलब", trailing "...") — wait patiently without cutting in
            if (VoiceControlIntentParser.isThinkingFiller(clean)) return

            // Track exact words heard for "तुमने क्या सुना" before handling intent
            if (VoiceControlIntentParser.parse(clean) != VoiceControlIntent.WHAT_DID_YOU_HEAR) {
                lastHeardRawText = clean
            }

            // Instant local voice controls — zero cloud latency
            val emergencyKw = NovaPreferences.getString(
                ctx,
                NovaPreferences.Keys.EMERGENCY_KEYWORD,
                "आपातकालीन"
            )
            when (VoiceControlIntentParser.parse(clean, emergencyKw)) {
                VoiceControlIntent.STOP_LISTENING -> {
                    val keepStandby = NovaPreferences.getBoolean(
                        ctx,
                        NovaPreferences.Keys.WAKE_WORD_ENABLED,
                        false
                    )
                    if (!QuietModeController.isSilencedNow()) {
                        val reply = if (keepStandby) {
                            "ठीक है, मैं तैयार हूँ। जब बुलाना हो, नाम ले लेना।"
                        } else {
                            "ठीक है, सुनना बंद कर रही हूँ।"
                        }
                        LocalTtsFallback.speak(ctx, reply)
                    }
                    JoyaActionLogAndMemory.recordAction(
                        ctx,
                        if (keepStandby) "return_to_standby" else "stop_listening",
                        if (keepStandby) "Returned to 24/7 wake-word standby" else "User stopped listening"
                    )
                    if (keepStandby) {
                        VoiceForegroundService.returnToStandby(ctx)
                    } else {
                        VoiceForegroundService.stop(ctx)
                    }
                    return
                }
                VoiceControlIntent.STOP_SPEAKING -> {
                    LocalTtsFallback.stop()
                    audioIO?.flushPlayback()
                    finishPlaybackTurn(assistantName)
                    return
                }
                VoiceControlIntent.WHAT_DID_YOU_HEAR -> {
                    val heard = lastHeardRawText.trim()
                    if (heard.isNotEmpty()) {
                        LocalTtsFallback.speak(ctx, "मैंने यह सुना: $heard")
                    } else {
                        LocalTtsFallback.speak(ctx, "अभी तक कुछ साफ़ नहीं सुना गया।")
                    }
                    return
                }
                VoiceControlIntent.REPEAT_LAST_ACTION -> {
                    val prevName = lastToolName
                    val prevArgs = runCatching { JSONObject(lastToolArgsJson) }.getOrNull()
                    val safeToRepeat = prevName.isNotBlank() &&
                        prevName !in setOf("send_whatsapp_message", "message_contact", "reply_to_notification", "trigger_emergency_call")
                    if (safeToRepeat && prevArgs != null) {
                        scope.launch {
                            ActionExecutor.execute(ctx, prevName, prevArgs)
                            JoyaActionLogAndMemory.recordAction(ctx, "repeat_action", prevName)
                        }
                        LocalTtsFallback.speak(ctx, "ठीक है, वही काम दोबारा कर रही हूँ।")
                    } else {
                        LocalTtsFallback.speak(ctx, "दोहराने के लिए पिछला सुरक्षित काम नहीं मिला।")
                    }
                    return
                }
                VoiceControlIntent.CORRECTION_NO -> {
                    memory.clear()
                }
                VoiceControlIntent.REPEAT_LAST_REPLY -> {
                    val last = lastSpokenReply.ifBlank { _lastAssistantTranscript.value }
                    if (last.isNotBlank()) {
                        LocalTtsFallback.speak(ctx, last)
                    } else {
                        LocalTtsFallback.speak(ctx, "अभी पहले का कोई जवाब नहीं है।")
                    }
                    return
                }
                VoiceControlIntent.EMERGENCY_TRIGGER -> {
                    val num = NovaPreferences.getString(
                        ctx,
                        NovaPreferences.Keys.EMERGENCY_CONTACT_NUMBER,
                        ""
                    ).trim()
                    val label = NovaPreferences.getString(
                        ctx,
                        NovaPreferences.Keys.EMERGENCY_CONTACT_NAME,
                        "इमरजेंसी संपर्क"
                    ).ifBlank { "इमरजेंसी संपर्क" }
                    JoyaActionLogAndMemory.recordAction(ctx, "emergency_trigger", label)
                    if (num.isNotEmpty()) {
                        LocalTtsFallback.speak(ctx, "शांत रहिए, $label को तुरंत कॉल लगा रही हूँ।")
                        CommIntents.placeCallOrDial(ctx, num)
                    } else {
                        LocalTtsFallback.speak(ctx, "मदद के लिए तुरंत 112 पर कॉल करें। इमरजेंसी नंबर सेटिंग्स में जोड़ें।")
                    }
                    return
                }
                VoiceControlIntent.HOW_MANY_DROPS_TODAY -> {
                    val todayKey = IstTimeHelper.currentIstJson().optString("date_iso", "")
                    val report = ConnectionLogStore.buildTodayReportHindi(
                        ConnectionLogStore.load(ctx),
                        todayKey
                    )
                    if (!QuietModeController.isSilencedNow()) {
                        LocalTtsFallback.speak(ctx, report)
                    }
                    return
                }
                VoiceControlIntent.FORGET_REQUEST -> {
                    memory.clear()
                }
                VoiceControlIntent.NEXT_SONG -> {
                    val res = com.Lia.assistant.action.MediaAndStoreHandlers.playQueueStep(ctx, direction = +1)
                    val msg = res.optString("spoken_hindi")
                    if (msg.isNotBlank() && !QuietModeController.isSilencedNow()) {
                        LocalTtsFallback.speak(ctx, msg)
                    }
                    JoyaActionLogAndMemory.recordAction(ctx, "play_next_song", res.optString("result"))
                    return
                }
                VoiceControlIntent.PREVIOUS_SONG -> {
                    val res = com.Lia.assistant.action.MediaAndStoreHandlers.playQueueStep(ctx, direction = -1)
                    val msg = res.optString("spoken_hindi")
                    if (msg.isNotBlank() && !QuietModeController.isSilencedNow()) {
                        LocalTtsFallback.speak(ctx, msg)
                    }
                    JoyaActionLogAndMemory.recordAction(ctx, "play_previous_song", res.optString("result"))
                    return
                }
                VoiceControlIntent.NONE -> Unit
            }

            // Explicit "ऐसा मत करो" user boundary persisted locally across sessions
            if (VoiceControlIntentParser.isDoNotRule(clean)) {
                UserDoNotRulesStore.save(ctx, clean)
                JoyaActionLogAndMemory.recordAction(ctx, "user_rule_saved", clean.take(60))
                if (!QuietModeController.isSilencedNow()) {
                    LocalTtsFallback.speak(ctx, "ठीक है, याद रखूँगी — ऐसा नहीं करूँगी।")
                }
                return
            }

            // Sleep intent reminder cue if an alarm is configured
            if (VoiceControlIntentParser.isSleepIntent(clean)) {
                val alarmEnabled = NovaPreferences.getBoolean(ctx, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
                val alarmLabel = NovaPreferences.getString(ctx, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "").trim()
                if (alarmEnabled && alarmLabel.isNotEmpty() && !QuietModeController.isSilencedNow()) {
                    liveClient?.sendClientTextTurn(
                        "User is going to sleep. Reply warmly in one short Hindi line wishing good night and gently confirming the active alarm: \"$alarmLabel\"."
                    )
                }
            }

            // Weak-network instant local acknowledgement for actionable requests (never spam on short nods)
            if (!QuietModeController.isSilencedNow() &&
                NetworkResilience.isOnline(ctx) &&
                NetworkResilience.signalBars(ctx) in 1..2 &&
                !VoiceControlIntentParser.isShortAffirmation(clean)
            ) {
                LocalTtsFallback.speak(ctx, "ठीक है, कर रही हूँ।")
            }

            // Custom phrase shortcuts (e.g. "घर चलो" -> Maps / App / URL / Call)
            val customMatch = CustomCommandStore.match(clean, CustomCommandStore.load(ctx))
            if (customMatch != null && !QuietModeController.isSilencedNow()) {
                scope.launch {
                    val handled = executeCustomShortcut(ctx, customMatch.actionType, customMatch.target)
                    JoyaActionLogAndMemory.recordAction(ctx, "shortcut", "${customMatch.phrase} (${if (handled) "ok" else "fail"})")
                    if (handled) {
                        LocalTtsFallback.speak(ctx, "ठीक है, ${customMatch.phrase} खोल रही हूँ।")
                    } else {
                        LocalTtsFallback.speak(ctx, "\"${customMatch.phrase}\" शॉर्टकट खुल नहीं पाया — कृपया सेटिंग्स में लक्ष्य जाँचें।")
                    }
                }
                return
            }

            // Zero-internet offline router + local Q&A cache when genuinely offline
            if (!NetworkResilience.isOnline(ctx) && !QuietModeController.isSilencedNow()) {
                if (handleOfflineCommand(ctx, clean)) {
                    return
                }
                JoyaActionLogAndMemory.lookupCachedAnswer(ctx, clean)?.let { cached ->
                    LocalTtsFallback.speak(ctx, cached)
                    return
                }
                pendingTurnOnDrop = clean
            } else if (liveClient?.isConnected != true) {
                pendingTurnOnDrop = clean
            }

            ZoyaGlowPalette.detectGreetingOrWakeAlert(clean)?.let { glow ->
                ZoyaGlowController.setGlow(
                    glow = glow,
                    label = when (glow.alert) {
                        "good_morning_mode" -> "Good Morning"
                        "good_night_mode" -> "Good Night"
                        else -> "Hey $assistantName"
                    },
                    holdMs = 5_000L,
                    playChime = true
                )
            }

            val prevMood = JoyaMoodController.mood.value
            val nextMood = JoyaMoodController.onUserMessage(clean)
            if (nextMood != prevMood) {
                when (nextMood) {
                    JoyaMood.PLAYFUL_POUT ->
                        ZoyaGlowController.triggerAlert("instagram_dm", nextMood.badgeHindi, holdMs = 4_000L)
                    JoyaMood.SOFT_SMILE ->
                        ZoyaGlowController.triggerAlert("vip_contact", nextMood.badgeHindi, holdMs = 4_000L)
                    JoyaMood.HAPPY -> Unit
                }
            }

            val camCmd = CameraCommandParser.parse(clean)
            if (camCmd == CameraVoiceCommand.OFF) {
                LiveCameraController.pauseByUser()
            }

            if (QuietModeController.isSilencedNow()) {
                _lastUserTranscript.value = ""
                if (QuietModeController.isWakeCommand(clean)) {
                    resumeFromQuietMode(QuietEndReason.WOKE_BY_USER, assistantName)
                } else {
                    QuietModeController.recordHeardDuringSilence(clean)
                    memory.add(ConversationMemory.Role.USER, clean)
                }
                return
            }

            if (camCmd == null && LiveCameraController.isRecordingVideo.value && CameraCommandParser.isBareStopCommand(clean)) {
                LiveCameraController.stopVideoRecording()
            } else {
                when (camCmd) {
                    CameraVoiceCommand.ON -> resumeCameraByUser(ctx)
                    CameraVoiceCommand.FRONT -> switchCameraLens(ctx, front = true)
                    CameraVoiceCommand.BACK -> switchCameraLens(ctx, front = false)
                    CameraVoiceCommand.ZOOM_IN -> LiveCameraController.zoomIn()
                    CameraVoiceCommand.ZOOM_OUT -> LiveCameraController.zoomOut()
                    CameraVoiceCommand.TAKE_PHOTO -> capturePhotoInBackground(ctx)
                    CameraVoiceCommand.START_VIDEO -> startVideoInBackground(ctx)
                    CameraVoiceCommand.STOP_VIDEO -> LiveCameraController.stopVideoRecording()
                    else -> Unit
                }
            }

            if (!QuietModeController.isActive()) {
                val quietMins = QuietModeController.parseStartMinutes(clean)
                if (quietMins != null) {
                    armQuietMode(quietMins, epoch, assistantName)
                }
            }

            val ownerName = NovaPreferences.getString(
                ctx,
                NovaPreferences.Keys.USER_NAME,
                IdentityResponder.DEFAULT_OWNER_NAME
            ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
            val detectedRelation = FamilyRelationMatcher.detectRelation(clean, ownerName)
            if (detectedRelation != null &&
                (detectedRelation != FamilyGreetingController.activeRelation.value ||
                    FamilyGreetingController.awaitingIdentity.value)
            ) {
                FamilyGreetingController.setRelation(detectedRelation)
                val ownerHindi = IdentityResponder.hindiDisplayName(ownerName, "Jitendra", "जितेंद्र")
                liveClient?.sendClientTextTurn(
                    FamilyRelationMatcher.buildRelationTonePrompt(detectedRelation, ownerHindi)
                )
            }

            _lastUserTranscript.value = clean
            memory.add(ConversationMemory.Role.USER, clean)
            val detected = LanguageDetector.detect(clean)
            if (detected != DetectedLanguage.UNKNOWN) {
                _detectedLanguage.value = detected
            }
        }

        override fun onOutputTranscript(text: String) {
            if (!isCurrent()) return
            if (QuietModeController.isSilencedNow()) {
                _lastAssistantTranscript.value = ""
                return
            }
            val clean = text.trim()
            if (clean.isEmpty()) return
            lastSpokenReply = clean
            _lastAssistantTranscript.value = clean
            if (lastHeardRawText.isNotBlank()) {
                JoyaActionLogAndMemory.cacheAnswer(ctx, lastHeardRawText, clean)
            }
            memory.add(ConversationMemory.Role.ASSISTANT, clean)
        }

        override fun onToolCall(id: String, name: String, args: JSONObject) {
            if (!isCurrent()) return
            _state.value = NovaOrbState.THINKING
            _statusText.value = "Working on it..."
            latencyTracker.markToolStart()

            if (name == "build_website") {
                val prompt = args.optString("prompt").trim()
                val startResult = ForgeController.start(ctx, prompt, isEdit = false)
                ForgeController.requestOpen()
                val resultJson = JSONObject().put("result", "forge_started")
                    .put("status", startResult.spokenSummary())
                liveClient?.sendToolResponse(id, name, resultJson)
                latencyTracker.markToolEnd()
                return
            }

            if (name == "enter_quiet_mode") {
                val minsRaw = args.optString("minutes").trim().toIntOrNull()
                    ?: args.optInt("minutes", QuietModeController.DEFAULT_QUIET_MINUTES)
                val safeMins = armQuietMode(minsRaw, epoch, assistantName)
                val ack = QuietModeController.ackLineHindi(safeMins)
                val resultJson = JSONObject()
                    .put("result", "quiet_mode_armed")
                    .put("minutes", safeMins)
                    .put("say_once", ack)
                    .put("note", "Say ONLY '$ack' once and then stay completely silent until the timer ends or the user calls you back.")
                liveClient?.sendToolResponse(id, name, resultJson)
                latencyTracker.markToolEnd()
                return
            }

            if (name == "control_camera") {
                val action = args.optString("action").trim().lowercase()
                val resultJson = when (action) {
                    "off", "stop", "pause", "close" -> {
                        LiveCameraController.pauseByUser()
                        JSONObject()
                            .put("result", "camera_off")
                            .put("status", "Camera stopped immediately. Confirm briefly in one line.")
                    }
                    "on", "start", "resume", "open" -> {
                        val started = resumeCameraByUser(ctx)
                        if (started) {
                            JSONObject()
                                .put("result", "camera_on")
                                .put("status", "Live camera turned on.")
                        } else {
                            JSONObject()
                                .put("result", "camera_permission_needed")
                                .put("status", "Camera permission is not granted yet. Tell the user plainly.")
                        }
                    }
                    "front", "selfie" -> {
                        val started = switchCameraLens(ctx, front = true)
                        JSONObject()
                            .put("result", if (started) "camera_front" else "camera_permission_needed")
                            .put("status", if (started) "Switched to front camera." else "Camera permission is missing.")
                    }
                    "back", "rear" -> {
                        val started = switchCameraLens(ctx, front = false)
                        JSONObject()
                            .put("result", if (started) "camera_back" else "camera_permission_needed")
                            .put("status", if (started) "Switched to back camera." else "Camera permission is missing.")
                    }
                    "zoom_in" -> {
                        val level = LiveCameraController.zoomIn()
                        JSONObject()
                            .put("result", "zoomed_in")
                            .put("zoom", String.format(java.util.Locale.US, "%.1f", level))
                            .put("status", "Zoomed in. Confirm briefly like 'हो गया'.")
                    }
                    "zoom_out" -> {
                        val level = LiveCameraController.zoomOut()
                        JSONObject()
                            .put("result", "zoomed_out")
                            .put("zoom", String.format(java.util.Locale.US, "%.1f", level))
                            .put("status", "Zoomed out. Confirm briefly like 'हो गया'.")
                    }
                    "photo", "take_photo", "capture" -> {
                        val started = LiveCameraController.hasPermission(ctx)
                        if (started) {
                            capturePhotoInBackground(ctx)
                            JSONObject()
                                .put("result", "photo_capturing")
                                .put("status", "Photo captured and saved in background to Gallery (Pictures/Joya). Say just 'हो गया'.")
                        } else {
                            JSONObject()
                                .put("result", "camera_permission_needed")
                                .put("status", "Camera permission is missing. Tell the user plainly.")
                        }
                    }
                    "video_start", "start_video", "record" -> {
                        val started = startVideoInBackground(ctx)
                        if (started) {
                            JSONObject()
                                .put("result", "video_started")
                                .put("status", "Background video-only MP4 recording started so voice audio stays uninterrupted. Say just 'हो गया'.")
                        } else {
                            JSONObject()
                                .put("result", "camera_unavailable")
                                .put("status", "Could not start video recording (check camera permission). Tell the user plainly.")
                        }
                    }
                    "video_stop", "stop_video", "stop_recording" -> {
                        val stopped = LiveCameraController.stopVideoRecording()
                        JSONObject()
                            .put("result", if (stopped) "video_saved" else "not_recording")
                            .put("status", if (stopped) "Video stopped and saved to Gallery (Movies/Joya). Say just 'हो गया'." else "No video recording was active.")
                    }
                    "ignore", "forget" -> {
                        JSONObject()
                            .put("result", "ignored")
                            .put("status", "Ignored and not saved. Acknowledge briefly and move on.")
                    }
                    else -> JSONObject().put("error", "Unknown camera action: $action")
                }
                liveClient?.sendToolResponse(id, name, resultJson)
                latencyTracker.markToolEnd()
                return
            }

            if (name == "send_prompt_to_chat") {
                val title = args.optString("title").trim().ifBlank { "Generated Prompt" }
                val promptText = args.optString("prompt_text").trim()
                val delivered = PromptDeliveryController.deliver(title, promptText)
                val resultJson = if (delivered != null) {
                    JSONObject()
                        .put("result", "sent_to_chat")
                        .put("status", "Prompt saved and opened in Chat so the user can copy it. Confirm briefly aloud.")
                } else {
                    JSONObject().put("error", "prompt_text was empty")
                }
                liveClient?.sendToolResponse(id, name, resultJson)
                latencyTracker.markToolEnd()
                if (!isPlayingTurn) {
                    _state.value = NovaOrbState.LISTENING
                    _statusText.value = "$assistantName is listening..."
                }
                return
            }

            lastThinkingStartMs = System.currentTimeMillis()
            scope.launch {
                val licenseCheck = AccessKeyManager.canUseAssistant(ctx)
                val resultJson = if (!licenseCheck.allowed) {
                    JSONObject().put("error", licenseCheck.message)
                } else {
                    lastToolName = name
                    lastToolArgsJson = args.toString()
                    val toolTimeout = NetworkResilience.toolTimeoutMs(_lowBandwidthActive.value)
                    withTimeoutOrNull(toolTimeout) {
                        runCatching { ActionExecutor.execute(ctx, name, args) }
                            .getOrElse { err ->
                                JSONObject().put("error", err.message ?: "Action failed; continue smoothly.")
                            }
                    }?.also { res ->
                        JoyaActionLogAndMemory.recordAction(ctx, name, res.optString("result", "done"))
                    } ?: JSONObject().put("error", "Action timed out; continue talking smoothly.")
                }
                if (isCurrent()) {
                    lastThinkingStartMs = 0L
                    lastLiveActivityMs = System.currentTimeMillis()
                    liveClient?.sendToolResponse(id, name, resultJson)
                    latencyTracker.markToolEnd()
                    if (!isPlayingTurn) {
                        _state.value = NovaOrbState.LISTENING
                        _statusText.value = "$assistantName is listening..."
                    }
                }
            }
        }

        override fun onTurnComplete() {
            if (!isCurrent()) return
            unansweredUserTurn = ""
            finishPlaybackTurn(assistantName)
            if (QuietModeController.phase.value == QuietPhase.ARMING_ACK) {
                quietAckFallbackJob?.cancel()
                quietAckFallbackJob = null
                QuietModeController.activateSilenceNow()
                audioIO?.flushPlayback()
                _amplitude.value = 0f
                _lastAssistantTranscript.value = ""
                _lastUserTranscript.value = ""
            }
            latencyTracker.markTurnComplete()
        }

        override fun onInterrupted() {
            if (!isCurrent()) return
            unansweredUserTurn = ""
            LocalTtsFallback.stop()
            audioIO?.flushPlayback()
            finishPlaybackTurn(assistantName)
        }

        override fun onError(message: String) {
            if (!isCurrent()) return
            _lastError.value = message
            preserveUnansweredTurn()
            val isAuthIssue = message.contains("401") ||
                message.contains("403") ||
                message.contains("missing", ignoreCase = true)
            if (isAuthIssue) {
                if (!authErrorSpokenThisSession && !QuietModeController.isSilencedNow()) {
                    authErrorSpokenThisSession = true
                    LocalTtsFallback.speak(ctx, "बॉस, Gemini API key जुड़ी नहीं है या गलत है। Settings में जाकर ठीक कर दो।")
                }
                _state.value = NovaOrbState.ERROR
                _statusText.value = message
                return
            }
            if (!NetworkResilience.isOnline(ctx) && !QuietModeController.isSilencedNow() && !offlineNotifiedThisDrop) {
                offlineNotifiedThisDrop = true
                val fallbackMsg = "नेटवर्क कमज़ोर है। ऑफ़लाइन कमांड चल रहे हैं, कनेक्शन अपने आप जुड़ जाएगा।"
                LocalTtsFallback.speak(ctx, fallbackMsg)
            }
            val isRateLimited = message.contains("429") || message.contains("quota", ignoreCase = true) ||
                message.contains("rate limit", ignoreCase = true)
            val isModelUnavailable = message.contains("404") ||
                message.contains("unavailable", ignoreCase = true)
            val isServerOrTimeout = message.contains("500") || message.contains("502") ||
                message.contains("503") || message.contains("504") ||
                message.contains("timeout", ignoreCase = true) ||
                message.contains("deadline", ignoreCase = true)
            if (isRateLimited) {
                val rawKeys = ApiKeyStore.getKey(ctx)
                val activeKey = com.Lia.assistant.data.ApiBudgetManager.selectHealthyKeys(rawKeys).firstOrNull()
                    ?: rawKeys
                com.Lia.assistant.data.ApiBudgetManager.markKeyError(activeKey, 429)
            }
            if (isRateLimited || isModelUnavailable || isServerOrTimeout || reconnectAttempts >= 1) {
                val code = when {
                    isRateLimited -> 429
                    isModelUnavailable -> 404
                    isServerOrTimeout -> 503
                    else -> 0
                }
                rotateToNextLiveModel(code, message)
                scheduleReconnect(ctx, immediate = true)
            } else {
                scheduleReconnect(ctx, immediate = reconnectAttempts == 0)
            }
        }

        override fun onClosed() {
            if (!isCurrent()) return
            preserveUnansweredTurn()
            scheduleReconnect(ctx, immediate = true)
        }

        override fun onGoAway() {
            if (!isCurrent()) return
            preserveUnansweredTurn()
            // Proactively rotate the Live WebSocket immediately before Gemini closes it.
            liveClient?.forceClose()
            scheduleReconnect(ctx, immediate = true)
        }

        override fun onSessionResumptionHandle(handle: String) {
            if (!isCurrent()) return
            sessionResumptionHandle = handle.trim().takeIf { it.isNotEmpty() }
        }

        override fun onSetupRejected(code: Int, reason: String) {
            if (!isCurrent()) return
            preserveUnansweredTurn()
            if (currentAttemptUsedHandle) {
                // Stale resumption token — drop it and retry the same model fresh immediately.
                sessionResumptionHandle = null
                currentAttemptUsedHandle = false
                scheduleReconnect(ctx, immediate = true)
                return
            }
            if (useSessionExtensions && code != 404 && code != 429) {
                // Model may not accept contextWindowCompression/sessionResumption on this endpoint — retry minimal setup.
                useSessionExtensions = false
                scheduleReconnect(ctx, immediate = true)
                return
            }
            if (includeToolsInSetup && code != 404 && code != 429) {
                // Tier-3 fallback: retry voice-only setup without large tool declarations so Joya can still talk.
                includeToolsInSetup = false
                scheduleReconnect(ctx, immediate = true)
                return
            }
            useSessionExtensions = true
            includeToolsInSetup = true
            rejectedModelsThisBurst++
            rotateToNextLiveModel(code, reason)
            if (rejectedModelsThisBurst < GeminiLiveClient.LIVE_MODEL_CHAIN.size) {
                // Try the next live model immediately without stalling the user.
                scheduleReconnect(ctx, immediate = true)
            } else {
                rejectedModelsThisBurst = 0
                _lastError.value = reason
                if (!modelsFailedSpokenThisSession && !QuietModeController.isSilencedNow()) {
                    modelsFailedSpokenThisSession = true
                    LocalTtsFallback.speak(ctx, "बॉस, अभी सभी लाइव मॉडल व्यस्त हैं। मैं एक-एक करके दोबारा जोड़ रही हूँ।")
                }
                scheduleReconnect(ctx, immediate = false)
            }
        }
    }

    fun switchLiveModelNow(context: Context): String {
        val nextModel = rotateToNextLiveModel(503, "manual_switch")
        if (_isActive.value) {
            liveClient?.forceClose()
            scheduleReconnect(context.applicationContext, immediate = true)
        }
        return nextModel
    }

    private fun rotateToNextLiveModel(code: Int, reason: String): String {
        val chain = GeminiLiveClient.LIVE_MODEL_CHAIN
        val safeCurrent = activeLiveModelIndex.coerceIn(0, chain.lastIndex)
        val failedModel = chain[safeCurrent]
        GeminiLiveClient.markLiveModelCooldown(failedModel, code, reason)
        val nextIdx = GeminiLiveClient.selectNextLiveModelIndex(safeCurrent)
        activeLiveModelIndex = nextIdx
        val nextModel = chain[nextIdx]
        _activeLiveModel.value = nextModel
        return nextModel
    }

    private fun preserveUnansweredTurn() {
        val pending = unansweredUserTurn.trim()
        if (pending.isNotEmpty() && pendingTurnOnDrop.isBlank()) {
            pendingTurnOnDrop = pending
        }
    }

    private fun armPlaybackSilenceWatchdog(epoch: Long, assistantName: String) {
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = scope.launch {
            delay(PLAYBACK_SILENCE_WATCHDOG_MS)
            if (_isActive.value && sessionEpoch.get() == epoch && isPlayingTurn) {
                finishPlaybackTurn(assistantName)
            }
        }
    }

    private fun finishPlaybackTurn(assistantName: String) {
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        if (isPlayingTurn) {
            isPlayingTurn = false
            EchoGuard.notifyPlaybackStopped()
        }
        _amplitude.value = 0f
        if (_isActive.value) {
            _state.value = NovaOrbState.LISTENING
            _statusText.value = "$assistantName is listening..."
        }
    }

    private fun scheduleReconnect(ctx: Context, immediate: Boolean = false) {
        scope.launch {
            reconnectMutex.withLock {
                if (!_isActive.value) return@withLock
                if (reconnectJob?.isActive == true) return@withLock
                reconnectAttempts++
                sessionDisconnectCount++
                latencyTracker.incrementReconnect()
                if (lastDisconnectStartMs == 0L) {
                    lastDisconnectStartMs = System.currentTimeMillis()
                    lastKnownNetworkType = NetworkResilience.networkTypeLabel(ctx)
                }
                val assistantName = NovaPreferences.getString(
                    ctx,
                    NovaPreferences.Keys.ASSISTANT_NAME,
                    com.Lia.assistant.data.AssistantBrand.NAME
                ).ifBlank { com.Lia.assistant.data.AssistantBrand.NAME }
                // Stay calm & silent during background reconnects; show subtle dot ONLY if delay > 3s
                if (everConnectedThisSession) {
                    _isReconnectingSilently.value = true
                    _state.value = NovaOrbState.LISTENING
                    _statusText.value = "$assistantName is listening..."
                    if (quietDotJob?.isActive != true) {
                        quietDotJob = scope.launch {
                            delay(3_000L)
                            if (_isActive.value && _isReconnectingSilently.value) {
                                _showQuietConnectingDot.value = true
                            }
                        }
                    }
                } else {
                    _state.value = NovaOrbState.CONNECTING
                    _statusText.value = "Connecting..."
                }
                val cooldownWaitMs = GeminiLiveClient.soonestLiveCooldownWaitMs()
                val backoffMs = if (cooldownWaitMs > 0L && !immediate) {
                    cooldownWaitMs
                } else if (immediate && NetworkResilience.isOnline(ctx)) {
                    0L
                } else if (reconnectAttempts <= MAX_FAST_RECONNECT_ATTEMPTS) {
                    NetworkResilience.exponentialBackoffMs(
                        attempt = reconnectAttempts,
                        baseMs = RECONNECT_DELAY_MS,
                        maxMs = 4_000L
                    )
                } else {
                    2_000L
                }
                reconnectJob = scope.launch {
                    try {
                        if (backoffMs > 0L) delay(backoffMs)
                        if (_isActive.value) {
                            runCatching { connectSession(ctx, isResuming = true) }
                                .onFailure { if (_isActive.value) scheduleReconnect(ctx) }
                        }
                    } finally {
                        reconnectJob = null
                    }
                }
            }
        }
    }

    fun getSessionDiagnosticsLine(): String {
        val elapsed = if (sessionStartMs > 0L) (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L) else 0L
        return JoyaActionLogAndMemory.formatSessionHealthLine(elapsed, sessionDisconnectCount, _isActive.value)
    }

    private fun startConnectionWatchdog(ctx: Context) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            var tick = 0
            while (_isActive.value) {
                delay(1_000L)
                if (!_isActive.value) break
                tick++

                // 1 & 2) Check battery & thermal every 10s so 1s voice watchdog stays ultra-lightweight
                if (tick % 10 == 1) {
                    val bm = ctx.getSystemService(BatteryManager::class.java)
                    val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                    if (pct in 1..9 && !lowBatteryWarnedThisSession) {
                        lowBatteryWarnedThisSession = true
                        _powerSaveActive.value = true
                        if (!QuietModeController.isSilencedNow()) {
                            LocalTtsFallback.speak(ctx, "बैटरी 10 प्रतिशत से कम है। मैं हल्के मोड पर चल रही हूँ।")
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val pm = ctx.getSystemService(PowerManager::class.java)
                        val warm = (pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >=
                            PowerManager.THERMAL_STATUS_MODERATE
                        thermalThrottled = warm
                        _powerSaveActive.value = warm || lowBatteryWarnedThisSession
                    }
                }

                // 3) Auto-sleep back to 24/7 wake-word standby when idle (saves API credits)
                val wakeStandbyOn = NovaPreferences.getBoolean(
                    ctx,
                    NovaPreferences.Keys.WAKE_WORD_ENABLED,
                    false
                )
                val idleMinutes = NovaPreferences.getInt(
                    ctx,
                    NovaPreferences.Keys.STANDBY_IDLE_SLEEP_MINUTES,
                    2
                )
                if (wakeStandbyOn && idleMinutes > 0 && !isPlayingTurn) {
                    val idleMs = System.currentTimeMillis() - lastLiveActivityMs
                    if (idleMs >= idleMinutes * 60_000L) {
                        JoyaActionLogAndMemory.recordAction(
                            ctx,
                            "idle_return_to_standby",
                            "Idle ${idleMinutes}m -> back to wake-word standby"
                        )
                        VoiceForegroundService.returnToStandby(ctx)
                        break
                    }
                }

                val now = System.currentTimeMillis()
                val client = liveClient

                // 3.5) Dynamically adapt low-bandwidth mode for 1-2 bar networks (every 2s)
                if (tick % 2 == 0) {
                    val modePref = NovaPreferences.getString(ctx, NovaPreferences.Keys.LOW_BANDWIDTH_MODE, "AUTO")
                    val bars = NetworkResilience.signalBars(ctx)
                    val shouldLowBw = NetworkResilience.shouldEnableLowBandwidth(modePref, bars)
                    val changed = shouldLowBw != _lowBandwidthActive.value
                    _lowBandwidthActive.value = shouldLowBw
                    audioIO?.lowBandwidthMode = shouldLowBw
                    if (changed && shouldLowBw && client?.isConnected == true) {
                        client.sendClientTextTurn(
                            "Note: network dropped to weak signal (1-2 bars). Keep replies extra short and crisp so voice doesn't break."
                        )
                    }
                }

                // 4) Auto-recover unhealthy mic immediately (e.g. right after a phone call ends)
                val io = audioIO
                if (client?.isConnected == true && io != null && !io.isMicHealthy && !audioFocusLostByOtherApp) {
                    runCatching { io.startMic() }
                }

                val lowBwNow = _lowBandwidthActive.value

                // 5) Unstick THINKING state (5s fast / 12s patient on 1-2 bars)
                if (_state.value == NovaOrbState.THINKING &&
                    lastThinkingStartMs > 0L &&
                    now - lastThinkingStartMs > NetworkResilience.thinkingTimeoutMs(lowBwNow)
                ) {
                    lastThinkingStartMs = 0L
                    _state.value = NovaOrbState.LISTENING
                    _statusText.value = "Listening..."
                }

                // 6) Reconnect if dropped OR stalled (6s fast / 14s patient on 1-2 bars)
                val isStalledConnect = client?.isConnected != true &&
                    lastConnectAttemptMs > 0L &&
                    now - lastConnectAttemptMs > NetworkResilience.stalledConnectMs(lowBwNow)
                if (NetworkResilience.isOnline(ctx) && ((everConnectedThisSession && client?.isConnected != true) || isStalledConnect)) {
                    preserveUnansweredTurn()
                    if (isStalledConnect) {
                        client?.forceClose()
                        rotateToNextLiveModel(504, "timeout")
                    }
                    scheduleReconnect(ctx, immediate = !lowBwNow)
                }
            }
        }
    }

    private fun registerAudioFocus(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val listener = AudioManager.OnAudioFocusChangeListener { focusChange ->
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS -> {
                    if (!audioFocusLostByOtherApp) {
                        audioFocusLostByOtherApp = true
                        audioIO?.flushPlayback()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (audioFocusLostByOtherApp) {
                        audioFocusLostByOtherApp = false
                    }
                }
            }
        }
        audioFocusListener = listener
        runCatching {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(listener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        }
    }

    private fun unregisterAudioFocus(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        runCatching {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        }
        audioFocusRequest = null
        audioFocusListener = null
    }

    private fun registerNetworkCallback(ctx: Context) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        unregisterNetworkCallback(ctx)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (!_isActive.value) return
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (!hasInternet) return
                val newType = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    else -> "Other"
                }
                val previous = lastKnownNetworkType
                if (newType != previous && everConnectedThisSession) {
                    lastKnownNetworkType = newType
                    lastDisconnectStartMs = System.currentTimeMillis()
                    lastDisconnectReason = "network_switch:$previous->$newType"
                    scope.launch {
                        if (_isActive.value) {
                            connectSession(ctx, isResuming = true)
                        }
                    }
                } else {
                    lastKnownNetworkType = newType
                }
            }

            override fun onLost(network: Network) {
                if (!_isActive.value || !everConnectedThisSession) return
                if (lastDisconnectStartMs == 0L) {
                    lastDisconnectStartMs = System.currentTimeMillis()
                    lastDisconnectReason = "network_lost"
                }
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun unregisterNetworkCallback(ctx: Context) {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    fun repeatLastReply(context: Context) {
        val last = lastSpokenReply.ifBlank { _lastAssistantTranscript.value }
        if (last.isNotBlank()) {
            LocalTtsFallback.speak(context.applicationContext, last)
        }
    }

    private fun effectiveVolume(ctx: Context, userVolume: Float): Float {
        val clamped = userVolume.coerceIn(0.1f, 1.0f)
        val nightQuiet = NovaPreferences.getBoolean(ctx, NovaPreferences.Keys.NIGHT_QUIET_MODE_ENABLED, true)
        if (!nightQuiet) return clamped
        val hour = java.time.ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour
        val isNight = hour >= 22 || hour <= 6
        return if (isNight) clamped.coerceAtMost(0.55f) else clamped
    }

    private suspend fun executeCustomShortcut(ctx: Context, actionType: String, target: String): Boolean =
        when (actionType) {
            "app" -> AppLauncher.launch(ctx, target) is AppLauncher.Result.Launched
            "url" -> runCatching {
                val safeUrl = if (target.startsWith("http://") || target.startsWith("https://")) target else "https://$target"
                ctx.applicationContext.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)
            "maps" -> runCatching {
                ctx.applicationContext.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(target)}")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)
            "call" -> {
                CommIntents.placeCallOrDial(ctx, target)
                true
            }
            else -> false
        }

    private fun handleOfflineCommand(ctx: Context, text: String): Boolean =
        when (OfflineCommandRouter.classify(text)) {
            OfflineIntent.TIME_IST -> {
                val spoken = IstTimeHelper.currentIstJson().optString("spoken_hindi")
                LocalTtsFallback.speak(ctx, spoken)
                true
            }
            OfflineIntent.BATTERY -> {
                val pct = DeviceControlHelper.getBatteryStatus(ctx).optInt("percent", -1)
                if (pct >= 0) LocalTtsFallback.speak(ctx, "अभी बैटरी $pct प्रतिशत है।")
                true
            }
            OfflineIntent.STORAGE -> {
                val free = MediaAndStoreHandlers.getStorageStatus().optString("free_gb", "")
                if (free.isNotEmpty()) LocalTtsFallback.speak(ctx, "फोन में लगभग $free GB जगह खाली है।")
                true
            }
            OfflineIntent.TORCH_ON -> {
                DeviceControlHelper.applyDirectOrOpenPanel(ctx, "flashlight", "on")
                LocalTtsFallback.speak(ctx, "टॉर्च चालू कर दी।")
                true
            }
            OfflineIntent.TORCH_OFF -> {
                DeviceControlHelper.applyDirectOrOpenPanel(ctx, "flashlight", "off")
                LocalTtsFallback.speak(ctx, "टॉर्च बंद कर दी।")
                true
            }
            OfflineIntent.REQUIRES_INTERNET -> {
                LocalTtsFallback.speak(ctx, OfflineCommandRouter.OFFLINE_INTERNET_REQUIRED_HINDI)
                true
            }
            OfflineIntent.NONE -> false
        }

    fun refreshInstructions(context: Context) {
        val ctx = appContext ?: context.applicationContext
        if (!_isActive.value) return
        scope.launch {
            connectSession(ctx, isResuming = true)
        }
    }

    fun toggleMute() {
        _muted.value = !_muted.value
        if (_muted.value) {
            _amplitude.value = 0f
            _vadActive.value = false
        }
    }

    fun setVolume(volume: Float) {
        audioIO?.setVolume(volume)
    }

    fun ensureCameraStarted(context: Context) {
        val ctx = appContext ?: context.applicationContext
        if (!_isActive.value) return
        startLiveCameraIfAllowed(ctx)
    }

    fun toggleCamera(context: Context) {
        val ctx = appContext ?: context.applicationContext
        if (LiveCameraController.isCameraOn.value && !LiveCameraController.userPausedCamera.value) {
            LiveCameraController.pauseByUser()
        } else {
            resumeCameraByUser(ctx)
        }
    }

    fun switchCameraLens(context: Context, front: Boolean): Boolean {
        val ctx = appContext ?: context.applicationContext
        return LiveCameraController.switchLens(ctx, front) { jpeg ->
            sendLiveVideoFrame(jpeg)
        }
    }

    private fun resumeCameraByUser(ctx: Context): Boolean =
        LiveCameraController.resumeByUser(ctx) { jpeg ->
            sendLiveVideoFrame(jpeg)
        }

    private fun startLiveCameraIfAllowed(ctx: Context) {
        LiveCameraController.startIfAllowed(ctx) { jpeg ->
            sendLiveVideoFrame(jpeg)
        }
    }

    private fun capturePhotoInBackground(ctx: Context) {
        LiveCameraController.capturePhoto(
            context = ctx,
            onFrame = { jpeg -> sendLiveVideoFrame(jpeg) },
            onComplete = { /* silent background completion; voice stays uninterrupted */ }
        )
    }

    private fun startVideoInBackground(ctx: Context): Boolean =
        LiveCameraController.startVideoRecording(ctx) { jpeg ->
            sendLiveVideoFrame(jpeg)
        }

    private fun sendLiveVideoFrame(jpeg: ByteArray) {
        if (!_isActive.value) return
        if (QuietModeController.isSilencedNow()) return
        if (LiveCameraController.userPausedCamera.value) return
        if (_powerSaveActive.value || thermalThrottled || _lowBandwidthActive.value) return
        liveClient?.sendVideoFrame(jpeg)
    }

    private fun armQuietMode(minutes: Int, epoch: Long, assistantName: String): Int {
        val safeMinutes = if (QuietModeController.isActive()) {
            QuietModeController.configuredMinutes
        } else {
            QuietModeController.beginQuiet(minutes)
        }
        quietTimerJob?.cancel()
        quietTimerJob = scope.launch {
            delay(QuietModeController.remainingMs().coerceAtLeast(1_000L))
            if (_isActive.value && sessionEpoch.get() == epoch && QuietModeController.isActive()) {
                resumeFromQuietMode(QuietEndReason.TIMER_EXPIRED, assistantName)
            }
        }
        if (QuietModeController.phase.value == QuietPhase.ARMING_ACK && quietAckFallbackJob?.isActive != true) {
            quietAckFallbackJob = scope.launch {
                delay(4_000L)
                if (_isActive.value && sessionEpoch.get() == epoch && QuietModeController.phase.value == QuietPhase.ARMING_ACK) {
                    QuietModeController.activateSilenceNow()
                    audioIO?.flushPlayback()
                    _amplitude.value = 0f
                    _lastAssistantTranscript.value = ""
                    _lastUserTranscript.value = ""
                }
            }
        }
        return safeMinutes
    }

    private fun resumeFromQuietMode(reason: QuietEndReason, assistantName: String) {
        quietTimerJob?.cancel()
        quietTimerJob = null
        quietAckFallbackJob?.cancel()
        quietAckFallbackJob = null
        val info = QuietModeController.endQuiet(reason) ?: return
        _state.value = NovaOrbState.THINKING
        _statusText.value = "$assistantName is back..."
        val resumePrompt = QuietModeController.buildResumePrompt(info)
        liveClient?.sendClientTextTurn(resumePrompt)
    }

    fun stop() {
        sessionEpoch.incrementAndGet()
        _isActive.value = false
        reconnectJob?.cancel()
        reconnectJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        quietDotJob?.cancel()
        quietDotJob = null
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        quietTimerJob?.cancel()
        quietTimerJob = null
        quietAckFallbackJob?.cancel()
        quietAckFallbackJob = null
        messageAlertJob?.cancel()
        messageAlertJob = null
        QuietModeController.reset()
        FamilyGreetingController.reset()
        pickupDetector?.stop()
        pickupDetector = null
        appContext?.let {
            if (VoiceForegroundService.mode.value != VoiceServiceMode.STANDBY) {
                IncomingCallAnnouncer.stop(it)
            }
            unregisterAudioFocus(it)
            unregisterNetworkCallback(it)
        }
        lastDisconnectStartMs = 0L
        lastDisconnectReason = "reconnect"
        unansweredUserTurn = ""
        lastThinkingStartMs = 0L
        consecutiveSendFailures = 0
        LocalTtsFallback.stop()
        LiveCameraController.stop()
        isPlayingTurn = false
        micStartedForEpoch = -1L

        val client = liveClient
        liveClient = null
        client?.disconnect()

        val audio = audioIO
        audioIO = null
        audio?.release()

        EchoGuard.reset()
        memory.clear()
        _isReconnectingSilently.value = false
        _showQuietConnectingDot.value = false
        _powerSaveActive.value = false
        everConnectedThisSession = false
        sessionResumptionHandle = null
        currentAttemptUsedHandle = false
        useSessionExtensions = true
        includeToolsInSetup = true
        pendingTapGreeting = false
        authErrorSpokenThisSession = false
        modelsFailedSpokenThisSession = false
        rejectedModelsThisBurst = 0
        activeLiveModelIndex = 0
        _activeLiveModel.value = GeminiLiveClient.MODEL
        GeminiLiveClient.clearLiveCooldowns()
        offlineNotifiedThisDrop = false
        thermalThrottled = false
        audioFocusLostByOtherApp = false
        pendingTurnOnDrop = ""
        _amplitude.value = 0f
        _vadActive.value = false
        _muted.value = false
        _state.value = NovaOrbState.IDLE
        _statusText.value = "Tap to talk"
        ZoyaGlowController.resetToIdle()
    }

    fun refreshPickupGreetingSetting(context: Context) {
        val ctx = appContext ?: context.applicationContext
        if (!_isActive.value) return
        syncPickupDetector(ctx)
    }

    private fun syncPickupDetector(ctx: Context) {
        val enabled = NovaPreferences.getBoolean(ctx, NovaPreferences.Keys.PHONE_TOUCH_GREETING, true)
        if (!enabled) {
            pickupDetector?.stop()
            pickupDetector = null
            return
        }
        if (pickupDetector == null) {
            pickupDetector = PhonePickupDetector(ctx) {
                if (!_isActive.value || QuietModeController.isSilencedNow() || isPlayingTurn) return@PhonePickupDetector
                if (FamilyGreetingController.awaitingIdentity.value) return@PhonePickupDetector
                val ownerName = NovaPreferences.getString(
                    ctx,
                    NovaPreferences.Keys.USER_NAME,
                    IdentityResponder.DEFAULT_OWNER_NAME
                ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
                val ownerHindi = IdentityResponder.hindiDisplayName(ownerName, "Jitendra", "जितेंद्र")
                if (AppGuardController.isIntrusionPolicyEnabled(ctx) ||
                    AppLockPolicyController.isSensitiveLockActive(ctx)
                ) {
                    AppGuardController.logEvent(
                        context = ctx,
                        triggerSource = GuardTriggerSource.ACCELEROMETER_MOTION,
                        authStatus = GuardAuthStatus.UNVERIFIED,
                        target = "device_wake",
                        status = "identity_prompted",
                        snapshotRequested = false
                    )
                }
                FamilyGreetingController.markAwaitingIdentity()
                liveClient?.sendClientTextTurn(FamilyRelationMatcher.buildWhoAreYouPrompt(ownerHindi))
            }
        }
        pickupDetector?.start()
    }
}

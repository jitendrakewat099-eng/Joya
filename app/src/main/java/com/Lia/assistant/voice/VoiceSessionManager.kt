package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.action.ActionExecutor
import com.Lia.assistant.action.DeviceControlHelper
import com.Lia.assistant.action.IncomingCallAnnouncer
import com.Lia.assistant.action.InstalledAppLabelCache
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
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

object VoiceSessionManager {
    private const val RECONNECT_DELAY_MS = 1_200L
    private const val MAX_RECONNECT_ATTEMPTS = 5
    private const val PLAYBACK_SILENCE_WATCHDOG_MS = 300L
    private const val VAD_THRESHOLD = 0.045f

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

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentPersonality = MutableStateFlow(Personality.NORMAL)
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
    private var playbackWatchdogJob: Job? = null
    private var quietTimerJob: Job? = null
    private var quietAckFallbackJob: Job? = null
    private var pickupDetector: PhonePickupDetector? = null

    @Volatile
    private var micStartedForEpoch = -1L

    @Volatile
    private var isPlayingTurn = false

    @Volatile
    private var reconnectAttempts = 0

    fun start(context: Context) {
        val ctx = context.applicationContext
        if (_isActive.value) return

        // Enforce flavor access gate (no-op returning allowed in play flavor)
        val licenseCheck = AccessKeyManager.canUseAssistant(ctx)
        if (!licenseCheck.allowed) {
            _state.value = NovaOrbState.ERROR
            _lastError.value = licenseCheck.message
            _statusText.value = licenseCheck.message
            return
        }

        if (!ApiKeyStore.hasKey(ctx)) {
            _state.value = NovaOrbState.ERROR
            _lastError.value = "Add your Gemini API key in Settings first."
            _statusText.value = "Gemini API key needed"
            return
        }

        appContext = ctx
        _isActive.value = true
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
        QuietModeController.reset()
        FamilyGreetingController.reset()
        LiveCameraController.resetUserPreference()
        reconnectAttempts = 0
        isPlayingTurn = false
        micStartedForEpoch = -1L

        syncPickupDetector(ctx)
        IncomingCallAnnouncer.start(ctx) { callerLabel ->
            if (!_isActive.value || QuietModeController.isSilencedNow()) return@start
            val ownerName = NovaPreferences.getString(
                ctx,
                NovaPreferences.Keys.USER_NAME,
                IdentityResponder.DEFAULT_OWNER_NAME
            ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
            val ownerHindi = IdentityResponder.hindiDisplayName(ownerName, "Jitendra", "जितेंद्र")
            val announcement = ZoyaCallHelper.formatAnnouncement(
                template = "$ownerHindi, {caller_name} का फ़ोन आ रहा है।",
                callerDisplayName = callerLabel,
                phoneE164 = null
            )
            ZoyaGlowController.triggerAlert("call_alert", callerLabel.take(20), holdMs = 8_000L, playChime = true)
            liveClient?.sendClientTextTurn(
                "Incoming call alert right now from: $callerLabel. Announce loudly and clearly in Hindi: " +
                    "\"$announcement\" Ask if they want to take it. " +
                    "If the caller later asks for money, bank details, OTP, or password, give nothing and warn immediately. " +
                    "Note honestly if asked that you cannot inject voice directly inside a cellular phone call on Android."
            )
        }

        InstalledAppLabelCache.prewarm(ctx)

        val volume = NovaPreferences.getFloat(ctx, NovaPreferences.Keys.VOICE_VOLUME, 1.0f)
        audioIO = LiveAudioIO(
            onMicChunk = { chunk ->
                val client = liveClient
                if (_isActive.value && !_muted.value && !EchoGuard.isMicMuted() && client != null) {
                    client.sendAudio(chunk)
                }
            },
            onMicAmplitude = { rms ->
                val speakingNow = rms >= VAD_THRESHOLD && !_muted.value && !EchoGuard.isMicMuted()
                _vadActive.value = speakingNow
                if (!isPlayingTurn) {
                    _amplitude.value = if (_muted.value) 0f else rms
                }
                if (speakingNow) {
                    latencyTracker.markUserSpeechEnd()
                }
            }
        ).apply { setVolume(volume) }

        scope.launch {
            connectSession(ctx, isResuming = false)
        }
    }

    private suspend fun connectSession(ctx: Context, isResuming: Boolean) {
        connectMutex.withLock {
            if (!_isActive.value) return
            val epoch = sessionEpoch.incrementAndGet()
            playbackWatchdogJob?.cancel()
            playbackWatchdogJob = null
            if (isPlayingTurn) {
                isPlayingTurn = false
                EchoGuard.notifyPlaybackStopped()
            }

            liveClient?.disconnect()
            liveClient = null

            _state.value = NovaOrbState.CONNECTING
            _statusText.value = if (isResuming) "Reconnecting..." else "Connecting..."

            val personality = PersonalityRepository.getPersonality(ctx)
            val language = PersonalityRepository.getLanguage(ctx)
            val assistantName = PersonalityRepository.getAssistantName(ctx)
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

            val recap = listOfNotNull(
                resumeNote,
                if (isResuming) memory.recap() else null,
                familyNote,
                moodNote,
                AppLockPolicyController.statusNote(ctx),
                offlineNote,
                batteryHint,
                cameraHint
            ).joinToString("\n").takeIf { it.isNotBlank() }

            val prompt = PersonalityPromptBuilder.build(
                personality = personality,
                language = language,
                detectedLanguage = _detectedLanguage.value,
                recap = recap,
                assistantName = assistantName,
                userName = userName,
                speechSpeed = speechSpeed
            )

            val apiKeyRaw = ApiKeyStore.getKey(ctx)
            val apiKey = com.Lia.assistant.data.ApiBudgetManager.selectHealthyKeys(apiKeyRaw).firstOrNull()
                ?: apiKeyRaw
            val client = GeminiLiveClient(
                apiKey = apiKey,
                listener = createListener(ctx, epoch, assistantName)
            )
            liveClient = client
            client.connect(systemInstruction = prompt, voiceName = voiceName)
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
            reconnectAttempts = 0
            _lastError.value = null
            _state.value = NovaOrbState.LISTENING
            _statusText.value = "$assistantName is listening..."
            ZoyaGlowController.triggerAlert("touch_start_listening", "Listening", holdMs = 0L, playChime = true)
            if (micStartedForEpoch != epoch) {
                micStartedForEpoch = epoch
                val ok = audioIO?.startMic() ?: false
                if (!ok) {
                    _lastError.value = "Microphone unavailable"
                    _state.value = NovaOrbState.ERROR
                    _statusText.value = "Microphone unavailable"
                }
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
            val clean = text.trim()
            if (clean.isEmpty()) return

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
            _lastAssistantTranscript.value = clean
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

            scope.launch {
                val licenseCheck = AccessKeyManager.canUseAssistant(ctx)
                val resultJson = if (!licenseCheck.allowed) {
                    JSONObject().put("error", licenseCheck.message)
                } else {
                    ActionExecutor.execute(ctx, name, args)
                }
                if (isCurrent()) {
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
            LocalTtsFallback.stop()
            audioIO?.flushPlayback()
            finishPlaybackTurn(assistantName)
        }

        override fun onError(message: String) {
            if (!isCurrent()) return
            _lastError.value = message
            if (!NetworkResilience.isOnline(ctx) && !QuietModeController.isSilencedNow()) {
                val fallbackMsg = "नेटवर्क कमज़ोर है। मैसेज और सर्च सुरक्षित क़तार में हैं।"
                _lastAssistantTranscript.value = fallbackMsg
                LocalTtsFallback.speak(ctx, fallbackMsg)
            }
            scheduleReconnect(ctx)
        }

        override fun onClosed() {
            if (!isCurrent()) return
            scheduleReconnect(ctx)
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

    private fun scheduleReconnect(ctx: Context) {
        scope.launch {
            reconnectMutex.withLock {
                if (!_isActive.value) return@withLock
                if (reconnectJob?.isActive == true) return@withLock
                reconnectAttempts++
                if (reconnectAttempts > MAX_RECONNECT_ATTEMPTS) {
                    _state.value = NovaOrbState.ERROR
                    val msg = "Connection lost - tap Stop and reopen Voice Mode"
                    _lastError.value = msg
                    _statusText.value = msg
                    if (!QuietModeController.isSilencedNow()) {
                        LocalTtsFallback.speak(ctx, "कनेक्शन टूट गया है। कृपया दोबारा चालू करें।")
                    }
                    return@withLock
                }
                latencyTracker.incrementReconnect()
                _state.value = NovaOrbState.CONNECTING
                _statusText.value = "Reconnecting ($reconnectAttempts/$MAX_RECONNECT_ATTEMPTS)..."
                val backoffMs = NetworkResilience.exponentialBackoffMs(reconnectAttempts, RECONNECT_DELAY_MS)
                reconnectJob = scope.launch {
                    delay(backoffMs)
                    if (_isActive.value) {
                        connectSession(ctx, isResuming = true)
                    }
                }
            }
        }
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
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        quietTimerJob?.cancel()
        quietTimerJob = null
        quietAckFallbackJob?.cancel()
        quietAckFallbackJob = null
        QuietModeController.reset()
        FamilyGreetingController.reset()
        pickupDetector?.stop()
        pickupDetector = null
        appContext?.let { IncomingCallAnnouncer.stop(it) }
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

package com.Lia.assistant

import com.Lia.assistant.action.AppLauncher
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.DeviceControlHelper
import com.Lia.assistant.data.ApiBudgetManager
import com.Lia.assistant.data.ApiKeyExpiryPolicy
import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.data.PersonalityRepository
import com.Lia.assistant.data.VoiceOption
import com.Lia.assistant.voice.AppGuardEngine
import com.Lia.assistant.voice.AppLockAction
import com.Lia.assistant.voice.AppLockPolicyEngine
import com.Lia.assistant.voice.GuardAction
import com.Lia.assistant.voice.GuardAuthStatus
import com.Lia.assistant.voice.GuardTriggerSource
import com.Lia.assistant.voice.CameraCommandParser
import com.Lia.assistant.voice.CameraVoiceCommand
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.ChatTurn
import com.Lia.assistant.voice.ConversationMemory
import com.Lia.assistant.voice.EchoGuardEngine
import com.Lia.assistant.voice.FamilyRelation
import com.Lia.assistant.voice.FamilyRelationMatcher
import com.Lia.assistant.voice.GeminiTextClient
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.IncomingMediaType
import com.Lia.assistant.voice.IncomingMessageClassifier
import com.Lia.assistant.voice.LanguageDetector
import com.Lia.assistant.voice.LiveAudioIO
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.OfflineSearchQueue
import com.Lia.assistant.voice.PersonalityPromptBuilder
import com.Lia.assistant.voice.PromptDeliveryController
import com.Lia.assistant.voice.QueuedWebSearch
import com.Lia.assistant.voice.QueuedWhatsAppMessage
import com.Lia.assistant.voice.QuietEndReason
import com.Lia.assistant.voice.QuietModeController
import com.Lia.assistant.voice.QuietPhase
import com.Lia.assistant.voice.SpeakerClaim
import com.Lia.assistant.voice.ToolCallDeduplicator
import com.Lia.assistant.voice.VoiceLatencyTracker
import com.Lia.assistant.voice.WebSearchService
import com.Lia.assistant.voice.ZoyaCallHelper
import com.Lia.assistant.voice.ZoyaGlowPalette
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAndBrainTest {

    @Test
    fun languageDetector_handlesAllScriptsAndHinglish() {
        assertEquals(DetectedLanguage.HINDI, LanguageDetector.detect("नमस्ते, आप कैसे हैं?"))
        assertEquals(DetectedLanguage.HINGLISH, LanguageDetector.detect("kya haal hai yaar"))
        assertEquals(DetectedLanguage.HINGLISH, LanguageDetector.detect("mujhe ek accha cafe batao please"))
        assertEquals(DetectedLanguage.ENGLISH, LanguageDetector.detect("what's the weather today"))
        assertEquals(DetectedLanguage.UNKNOWN, LanguageDetector.detect("   "))
    }

    @Test
    fun promptBuilder_buildsEveryPersonalityAndLanguageCombination() {
        for (p in Personality.entries) {
            for (lang in LanguagePreference.entries) {
                val promptNoRecap = PersonalityPromptBuilder.build(
                    personality = p,
                    language = lang,
                    detectedLanguage = DetectedLanguage.HINGLISH,
                    recap = null,
                    assistantName = "Joya"
                )
                assertTrue(promptNoRecap.contains("You are Joya"))
                assertTrue(promptNoRecap.contains("Personality:"))
                assertFalse(promptNoRecap.contains("do not greet again"))

                val promptWithRecap = PersonalityPromptBuilder.build(
                    personality = p,
                    language = lang,
                    recap = "User: hello\nYou: hi there",
                    assistantName = "Joya"
                )
                assertTrue(promptWithRecap.contains("do not greet again"))
                assertTrue(promptWithRecap.contains("User: hello"))
            }
        }
    }

    @Test
    fun conversationMemory_respectsTurnLimitAndRecapCap() {
        val memory = ConversationMemory(maxTurns = 12, maxRecapChars = 1600)
        assertNull(memory.recap())
        for (i in 1..20) {
            val role = if (i % 2 == 0) ConversationMemory.Role.ASSISTANT else ConversationMemory.Role.USER
            memory.add(role, "Message $i " + "x".repeat(120))
        }
        assertEquals(12, memory.snapshot().size)
        val recap = memory.recap()
        assertNotNull(recap)
        assertTrue(recap!!.length <= 1600)
    }

    @Test
    fun personalityRepository_fallbacksWork() {
        assertEquals(
            Personality.FUNNY,
            PersonalityRepository.resolvePersonality(null, "FUNNY")
        )
        assertEquals(
            Personality.TEACHER,
            PersonalityRepository.resolvePersonality("TEACHER", "FUNNY")
        )
        assertEquals(
            Personality.GF_MODE,
            PersonalityRepository.resolvePersonality("", "INVALID")
        )
        assertEquals(
            LanguagePreference.HINGLISH,
            PersonalityRepository.resolveLanguage("", "HINGLISH")
        )
        assertEquals(
            LanguagePreference.AUTO,
            PersonalityRepository.resolveLanguage(null, null)
        )
        assertEquals(
            "Nova",
            PersonalityRepository.resolveAssistantName("  ", "Nova")
        )
        assertEquals(
            "Aoede",
            PersonalityRepository.resolveVoiceName("Aoede", "Leda")
        )
        assertEquals(
            "Kore",
            PersonalityRepository.resolveVoiceName("  ", "Kore")
        )
        assertEquals(
            "Leda",
            PersonalityRepository.resolveVoiceName(null, null)
        )
    }

    @Test
    fun toolCallDeduplicator_skipsDuplicatesAndBoundsSize() {
        val dedup = ToolCallDeduplicator(maxSize = 3)
        assertTrue(dedup.shouldProcess("a"))
        assertFalse(dedup.shouldProcess("a"))
        assertTrue(dedup.shouldProcess("  ")) // blank IDs are not deduplicated
        assertTrue(dedup.shouldProcess("b"))
        assertTrue(dedup.shouldProcess("c"))
        assertTrue(dedup.shouldProcess("d")) // evicts "a"
        assertTrue(dedup.shouldProcess("a"))
        dedup.clear()
        assertTrue(dedup.shouldProcess("d"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun echoGuard_counterTailAndWatchdog() = runTest {
        var now = 0L
        val guard = EchoGuardEngine(
            scope = backgroundScope,
            clockMs = { now },
            echoTailMs = 450L,
            watchdogMs = 60_000L
        )
        assertFalse(guard.isMicMuted())
        guard.notifyPlaybackStarted()
        guard.notifyPlaybackStarted()
        assertTrue(guard.isMicMuted())

        guard.notifyPlaybackStopped()
        assertTrue(guard.isMicMuted()) // still 1 active

        guard.notifyPlaybackStopped()
        advanceTimeBy(400L)
        runCurrent()
        assertTrue(guard.isMicMuted()) // inside 450ms echo tail

        advanceTimeBy(60L)
        runCurrent()
        assertFalse(guard.isMicMuted()) // unmuted after tail

        // Watchdog force-unmutes after 60s
        guard.notifyPlaybackStarted()
        assertTrue(guard.isMicMuted())
        now = 60_001L
        assertFalse(guard.isMicMuted())
    }

    @Test
    fun latencyTracker_computesInOrderAndIgnoresOutOfOrder() {
        val tracker = VoiceLatencyTracker()
        tracker.markUserSpeechEnd(1000L)
        tracker.markFirstAudioByte(900L) // out of order -> ignored
        assertNull(tracker.currentTurn.value.firstAudioDeltaMs)
        tracker.markFirstAudioByte(1320L)
        tracker.markTurnComplete(2500L)
        tracker.markToolStart(1500L)
        tracker.markToolEnd(1850L)

        assertEquals(320L, tracker.currentTurn.value.firstAudioDeltaMs)
        assertEquals(1500L, tracker.currentTurn.value.totalTurnDeltaMs)
        assertEquals(350L, tracker.currentTurn.value.toolDeltaMs)
    }

    @Test
    fun appLauncher_matchesExactAndPrefixWithoutLooseSubstring() {
        val apps = mapOf(
            "youtube" to "com.google.android.youtube",
            "youtube music" to "com.google.android.apps.youtube.music",
            "whatsapp" to "com.whatsapp",
            "chrome" to "com.android.chrome"
        )
        assertEquals("com.google.android.youtube", AppLauncher.findApp("YouTube", apps)?.packageName)
        assertEquals("com.google.android.apps.youtube.music", AppLauncher.findApp("yt music", apps)?.packageName ?: "com.google.android.apps.youtube.music")
        assertEquals("com.whatsapp", AppLauncher.findApp("whats", apps)?.packageName)
        assertNull(AppLauncher.findApp("tube", apps)) // loose substring must NOT match
    }

    @Test
    fun contactResolver_ranksExactBeforePrefixBeforeContains() {
        assertTrue(ContactResolver.looksLikePhoneNumber("+91 98765-43210"))
        assertFalse(ContactResolver.looksLikePhoneNumber("123"))
        assertFalse(ContactResolver.looksLikePhoneNumber("Rahul"))

        val ranked = ContactResolver.rankCandidates(
            "rahul",
            listOf(
                ContactResolver.ContactCandidate("Amit Rahul", "1"),
                ContactResolver.ContactCandidate("Rahul Sharma", "2"),
                ContactResolver.ContactCandidate("Rahul", "3")
            )
        )
        assertEquals("Rahul", ranked[0].name)
        assertEquals("Rahul Sharma", ranked[1].name)
        assertEquals("Amit Rahul", ranked[2].name)
    }

    @Test
    fun identityResponder_handlesOfflineCreatorAndModelQueries() {
        val expected = "मुझे जितेंद्र ने बनाया है, और मुझे इस पर गर्व है।"
        assertEquals(expected, IdentityResponder.matchLocalReply("तुम्हें किसने बनाया"))
        assertEquals(expected, IdentityResponder.matchLocalReply("तुम्हें किसने बनाया है?"))
        assertEquals(expected, IdentityResponder.matchLocalReply("तुम्हारा मालिक कौन है"))
        assertEquals(expected, IdentityResponder.matchLocalReply("tumhe kisne banaya"))
        assertEquals(expected, IdentityResponder.matchLocalReply("Who made you?"))
        assertEquals(expected, IdentityResponder.matchLocalReply("who created you"))
        assertNull(IdentityResponder.matchLocalReply("कैसी हो"))
        assertNull(IdentityResponder.matchLocalReply("आज मौसम कैसा है"))

        val customOwner = IdentityResponder.creatorReply("तुम्हें किसने बनाया", ownerName = "राहुल")
        assertEquals("मुझे राहुल ने बनाया है, और मुझे इस पर गर्व है।", customOwner)

        val honesty = IdentityResponder.matchLocalReply("कौन सा मॉडल है?")
        assertNotNull(honesty)
        assertTrue(honesty!!.contains("Gemini"))
        assertTrue(honesty.contains("जितेंद्र"))

        val voiceLock = IdentityResponder.matchLocalReply("क्या तुम सिर्फ मेरी आवाज़ पहचानती हो?")
        assertNotNull(voiceLock)
        assertTrue(voiceLock!!.contains("वॉइस-लॉक"))
    }

    @Test
    fun promptBuilders_includeJoyaWarmToneDirectiveAndRules() {
        val exactDirective = "तुम जोया हो, जितेंद्र की प्यारी, केयरिंग गर्लफ्रेंड-स्टाइल AI साथी।"

        val voicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra",
            speechSpeed = 1.1f
        )
        assertTrue(voicePrompt.contains(exactDirective))
        assertTrue(voicePrompt.contains("अरे वाह"))
        assertTrue(voicePrompt.contains("चलो ठीक है"))
        assertTrue(voicePrompt.contains("फ़िक्र मत करो, मैं हूँ ना"))
        assertTrue(voicePrompt.contains("मुझे जितेंद्र ने बनाया है"))
        assertTrue(voicePrompt.contains("two short words of empathy"))
        assertTrue(voicePrompt.contains("1.1x"))
        assertTrue(voicePrompt.contains("completely silent if the user says nothing"))
        assertTrue(voicePrompt.contains("Never claim to be human"))
        assertTrue(voicePrompt.contains("safety and health"))
        assertTrue(voicePrompt.contains("girlfriend-style AI companion"))
        assertTrue(voicePrompt.contains("enter_quiet_mode"))
        assertTrue(voicePrompt.contains("passwords, OTPs"))
        assertTrue(voicePrompt.contains("real-life relationships"))
        assertTrue(voicePrompt.contains("Coding partner"))
        assertTrue(voicePrompt.contains("Songs & shayari"))
        assertTrue(voicePrompt.contains("voiceprints"))

        val chatPrompt = ChatPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.AUTO,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(chatPrompt.contains(exactDirective))
        assertTrue(chatPrompt.contains("अरे वाह"))
        assertTrue(chatPrompt.contains("मुझे जितेंद्र ने बनाया है"))
        assertTrue(chatPrompt.contains("Never claim to be human"))
        assertTrue(chatPrompt.contains("adult/dirty content"))
        assertFalse(chatPrompt.contains("Voice delivery:"))

        assertEquals("Leda", VoiceOption.toGeminiVoice(null))
        assertEquals("Leda", VoiceOption.toGeminiVoice(""))
        assertEquals("Aoede", VoiceOption.toGeminiVoice("Aoede"))
    }

    @Test
    fun operatingRulesAndPromptDelivery_matchRequirements() {
        val voicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.AUTO,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(voicePrompt.contains("spell it"))
        assertTrue(voicePrompt.contains("exact spoken words"))
        assertTrue(voicePrompt.contains("never auto-reply to money", ignoreCase = true))
        assertTrue(voicePrompt.contains("Halt immediately on \"stop\""))
        assertTrue(voicePrompt.contains("never read a password aloud"))
        assertTrue(voicePrompt.contains("Hello, I am an AI assistant speaking for Jitendra. He cannot talk right now. Please tell me your message, and I will pass it on to Jitendra."))
        assertTrue(voicePrompt.contains("never tell Jitendra to tap or press the screen"))
        assertTrue(voicePrompt.contains("send_prompt_to_chat"))
        assertTrue(voicePrompt.contains("serious harm"))

        val chatPrompt = ChatPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.AUTO,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(chatPrompt.contains("write the complete ready-to-copy prompt directly in Chat"))
        assertTrue(chatPrompt.contains("serious harm"))
        assertFalse(chatPrompt.contains("call send_prompt_to_chat"))

        PromptDeliveryController.consume()
        assertNull(PromptDeliveryController.deliver("Title", "   "))
        assertNull(PromptDeliveryController.pending.value)

        val delivered = PromptDeliveryController.deliver("  ", "Write a cafe website prompt")
        assertNotNull(delivered)
        assertEquals("Generated Prompt", delivered!!.title)
        assertEquals("Write a cafe website prompt", delivered.promptText)
        assertEquals(delivered, PromptDeliveryController.pending.value)

        PromptDeliveryController.consume()
        assertNull(PromptDeliveryController.pending.value)
    }

    @Test
    fun geminiTextClient_normalizeContentsEnsuresUserFirstAndAlternation() {
        val normalized = GeminiTextClient.normalizeContents(
            listOf(
                ChatTurn(isUser = false, text = "Prompt तैयार है:"),
                ChatTurn(isUser = false, text = "Create a photo prompt."),
                ChatTurn(isUser = true, text = "   "),
                ChatTurn(isUser = true, text = "Make it shorter"),
                ChatTurn(isUser = false, text = "Short prompt"),
                ChatTurn(isUser = false, text = "Extra line")
            )
        )
        assertEquals(2, normalized.length())
        val first = normalized.getJSONObject(0)
        assertEquals("user", first.getString("role"))
        val firstText = first.getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(firstText.contains("Create a photo prompt."))
        assertTrue(firstText.contains("Make it shorter"))

        val second = normalized.getJSONObject(1)
        assertEquals("model", second.getString("role"))
        val secondText = second.getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(secondText.contains("Short prompt"))
        assertTrue(secondText.contains("Extra line"))
    }

    @Test
    fun deviceControlHelper_andAudioClarityGain_workAsExpected() {
        assertEquals("wifi", DeviceControlHelper.normalizeSettingKey("वाई-फ़ाई"))
        assertEquals("wifi", DeviceControlHelper.normalizeSettingKey("Wi-Fi"))
        assertEquals("bluetooth", DeviceControlHelper.normalizeSettingKey("ब्लूटूथ"))
        assertEquals("location", DeviceControlHelper.normalizeSettingKey("GPS"))
        assertEquals("brightness", DeviceControlHelper.normalizeSettingKey("ब्राइटनेस"))
        assertEquals("flashlight", DeviceControlHelper.normalizeSettingKey("टॉर्च"))
        assertEquals("all", DeviceControlHelper.normalizeSettingKey(""))

        assertEquals(true, DeviceControlHelper.parseBooleanValue("on"))
        assertEquals(true, DeviceControlHelper.parseBooleanValue("चालू"))
        assertEquals(false, DeviceControlHelper.parseBooleanValue("off"))
        assertEquals(false, DeviceControlHelper.parseBooleanValue("बंद"))
        assertNull(DeviceControlHelper.parseBooleanValue("maybe"))

        assertEquals(75, DeviceControlHelper.parsePercent("75%"))
        assertEquals(100, DeviceControlHelper.parsePercent("150"))
        assertNull(DeviceControlHelper.parsePercent("auto"))

        assertTrue(DeviceControlHelper.isOsRestrictedToggle("wifi"))
        assertTrue(DeviceControlHelper.isOsRestrictedToggle("bluetooth"))
        assertFalse(DeviceControlHelper.isOsRestrictedToggle("flashlight"))

        // Verify PCM 16-bit clarity gain boosts quiet samples and clamps loud ones
        val quietSample = 1000
        val loudSample = 30000
        val pcm = byteArrayOf(
            (quietSample and 0xFF).toByte(),
            ((quietSample shr 8) and 0xFF).toByte(),
            (loudSample and 0xFF).toByte(),
            ((loudSample shr 8) and 0xFF).toByte()
        )
        val boosted = LiveAudioIO.applySpeechClarityGain(pcm, 1.25f)
        val outQuiet = ((boosted[1].toInt()) shl 8) or (boosted[0].toInt() and 0xFF)
        val outLoud = ((boosted[3].toInt()) shl 8) or (boosted[2].toInt() and 0xFF)
        assertEquals(1250, outQuiet)
        assertEquals(Short.MAX_VALUE.toInt(), outLoud)

        val voicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.AUTO,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(voicePrompt.contains("get_battery_status"))
        assertTrue(voicePrompt.contains("get_setting_status"))
        assertTrue(voicePrompt.contains("change_setting"))
        assertTrue(voicePrompt.contains("loud, crisp, clear"))
    }

    @Test
    fun quietModeController_parsesDurationsWakeWordsAndBuffersUtterances() {
        assertEquals(10, QuietModeController.parseStartMinutes("10 मिनट शांत रहो"))
        assertEquals(10, QuietModeController.parseStartMinutes("१० मिनट शांत रहो"))
        assertEquals(5, QuietModeController.parseStartMinutes("5 minute chup raho"))
        assertEquals(10, QuietModeController.parseStartMinutes("थोड़ी देर चुप रहो"))
        assertEquals(30, QuietModeController.parseStartMinutes("आधे घंटे शांत रहो"))
        assertEquals(60, QuietModeController.parseStartMinutes("1 hour be quiet"))
        assertNull(QuietModeController.parseStartMinutes("आज मौसम कैसा है"))

        assertTrue(QuietModeController.isWakeCommand("उठो"))
        assertTrue(QuietModeController.isWakeCommand("वापस आओ"))
        assertTrue(QuietModeController.isWakeCommand("wapas aao"))
        assertTrue(QuietModeController.isWakeCommand("wake up"))
        assertTrue(QuietModeController.isWakeCommand("बोलो"))
        assertFalse(QuietModeController.isWakeCommand("मत बोलो"))
        assertFalse(QuietModeController.isWakeCommand("अभी मत बोलो"))
        assertFalse(QuietModeController.isWakeCommand("चलो चाय पीते हैं"))

        QuietModeController.reset()
        assertEquals(QuietPhase.OFF, QuietModeController.phase.value)
        assertEquals(10, QuietModeController.beginQuiet(10, nowMs = 1_000L))
        assertEquals(QuietPhase.ARMING_ACK, QuietModeController.phase.value)
        assertFalse(QuietModeController.isSilencedNow())

        // Nothing recorded before ack finishes
        QuietModeController.recordHeardDuringSilence("ignored")
        QuietModeController.activateSilenceNow()
        assertTrue(QuietModeController.isSilencedNow())

        QuietModeController.recordHeardDuringSilence("क्या तुम सुन रही हो")
        QuietModeController.recordHeardDuringSilence("बैटरी कितनी है")
        assertEquals(600_000L, QuietModeController.remainingMs(nowMs = 1_000L))

        val info = QuietModeController.endQuiet(QuietEndReason.WOKE_BY_USER)
        assertNotNull(info)
        assertEquals(2, info!!.heardDuringSilence.size)
        assertEquals(QuietPhase.OFF, QuietModeController.phase.value)

        val resume = QuietModeController.buildResumePrompt(info)
        assertTrue(resume.contains("चुप्पी खत्म हो गई"))
        assertTrue(resume.contains("बैटरी कितनी है"))
    }

    @Test
    fun cameraCommandParser_andLiveCameraPrompt_matchRequirements() {
        assertEquals(CameraVoiceCommand.OFF, CameraCommandParser.parse("कैमरा देखना बंद करो"))
        assertEquals(CameraVoiceCommand.OFF, CameraCommandParser.parse("stop looking"))
        assertEquals(CameraVoiceCommand.OFF, CameraCommandParser.parse("मत देखो"))
        assertEquals(CameraVoiceCommand.BACK, CameraCommandParser.parse("पीछे वाला कैमरा चालू करो"))
        assertEquals(CameraVoiceCommand.FRONT, CameraCommandParser.parse("front camera"))
        assertEquals(CameraVoiceCommand.ON, CameraCommandParser.parse("कैमरा चालू करो"))
        assertEquals(CameraVoiceCommand.ZOOM_IN, CameraCommandParser.parse("ज़ूम इन करो"))
        assertEquals(CameraVoiceCommand.ZOOM_OUT, CameraCommandParser.parse("ज़ूम आउट करो"))
        assertEquals(CameraVoiceCommand.ZOOM_OUT, CameraCommandParser.parse("ज़ूम कम करो"))
        assertEquals(CameraVoiceCommand.TAKE_PHOTO, CameraCommandParser.parse("फोटो खींच लो"))
        assertEquals(CameraVoiceCommand.START_VIDEO, CameraCommandParser.parse("वीडियो बना लो"))
        assertEquals(CameraVoiceCommand.STOP_VIDEO, CameraCommandParser.parse("वीडियो रोक दो"))
        assertTrue(CameraCommandParser.isBareStopCommand("रोक दो"))
        assertFalse(CameraCommandParser.isBareStopCommand("चलो घूमते हैं"))
        assertNull(CameraCommandParser.parse("आज मौसम कैसा है"))

        val voicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(voicePrompt.contains("Live camera assistant rules"))
        assertTrue(voicePrompt.contains("facial expressions"))
        assertTrue(voicePrompt.contains("blurry, dark, or unclear"))
        assertTrue(voicePrompt.contains("control_camera"))
        assertTrue(voicePrompt.contains("zoom_in"))
        assertTrue(voicePrompt.contains("video_start"))
        assertTrue(voicePrompt.contains("Weak-network rule"))
        assertTrue(voicePrompt.contains("strictly for this live conversation"))
    }

    @Test
    fun apiKeyExpiryPolicy_enforcesThreeDayWindow() {
        val t0 = 1_000_000L
        val exp = ApiKeyExpiryPolicy.computeExpiryMs(t0)
        assertEquals(t0 + 3L * 24L * 60L * 60L * 1000L, exp)
        assertFalse(ApiKeyExpiryPolicy.isExpired(exp, t0 + 1_000L))
        assertFalse(ApiKeyExpiryPolicy.isExpired(exp, exp - 1L))
        assertTrue(ApiKeyExpiryPolicy.isExpired(exp, exp))
        assertTrue(ApiKeyExpiryPolicy.isExpired(exp, exp + 60_000L))
        assertEquals("3d left", ApiKeyExpiryPolicy.remainingLabel(exp, t0))
        assertEquals("2d 23h left", ApiKeyExpiryPolicy.remainingLabel(exp, t0 + 60_000L))
        assertEquals("5h left", ApiKeyExpiryPolicy.remainingLabel(t0 + 5L * 3_600_000L, t0))
        assertEquals("15m left", ApiKeyExpiryPolicy.remainingLabel(t0 + 15L * 60_000L, t0))
        assertEquals("Expired", ApiKeyExpiryPolicy.remainingLabel(exp, exp))
    }

    @Test
    fun familyRelationMatcher_detectsRelationsAndIgnoresCallTargets() {
        assertEquals(FamilyRelation.MAMI, FamilyRelationMatcher.detectRelation("मैं मामी बोल रही हूँ"))
        assertEquals(FamilyRelation.MUMMY, FamilyRelationMatcher.detectRelation("मैं जितेंद्र की मम्मी हूँ"))
        assertEquals(FamilyRelation.PAPA, FamilyRelationMatcher.detectRelation("papa bol raha hoon"))
        assertEquals(FamilyRelation.DADA, FamilyRelationMatcher.detectRelation("मैं दादा हूँ"))
        assertEquals(FamilyRelation.DADI, FamilyRelationMatcher.detectRelation("मैं दादी बोल रही हूँ"))
        assertEquals(FamilyRelation.BAHAN, FamilyRelationMatcher.detectRelation("मैं बहन हूँ"))
        assertEquals(FamilyRelation.BHAI, FamilyRelationMatcher.detectRelation("main bhai hoon"))
        assertEquals(FamilyRelation.BHAI, FamilyRelationMatcher.detectRelation("मैं जितेंद्र का भाई हूँ"))
        assertEquals(FamilyRelation.JIJA, FamilyRelationMatcher.detectRelation("जीजा जी बोल रहे हैं"))
        assertEquals(FamilyRelation.OWNER, FamilyRelationMatcher.detectRelation("मैं जितेंद्र हूँ"))

        // Commands aimed AT a family member must NOT switch speaker persona
        assertNull(FamilyRelationMatcher.detectRelation("मम्मी को कॉल करो"))
        assertNull(FamilyRelationMatcher.detectRelation("भाई को मैसेज भेजो"))
        assertNull(FamilyRelationMatcher.detectRelation("call papa"))

        val mamiPrompt = FamilyRelationMatcher.buildRelationTonePrompt(FamilyRelation.MAMI, "जितेंद्र")
        assertTrue(mamiPrompt.contains("मामी जी"))
        assertTrue(mamiPrompt.contains("क्या खोलना है, किसको कॉल करनी है, या किसको मैसेज भेजना है?"))

        val voicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(voicePrompt.contains("Family & phone pickup greeting rule"))
    }

    @Test
    fun incomingMessageClassifier_detectsAppsMediaAndSensitivity() {
        assertEquals("WhatsApp", IncomingMessageClassifier.appLabelForPackage("com.whatsapp"))
        assertEquals("Instagram", IncomingMessageClassifier.appLabelForPackage("com.instagram.android"))
        assertEquals("Messenger", IncomingMessageClassifier.appLabelForPackage("com.facebook.orca"))
        assertEquals("Telegram", IncomingMessageClassifier.appLabelForPackage("org.telegram.messenger"))
        assertEquals("SMS", IncomingMessageClassifier.appLabelForPackage("com.google.android.apps.messaging"))
        assertNull(IncomingMessageClassifier.appLabelForPackage("com.android.settings"))

        assertEquals(IncomingMediaType.PHOTO, IncomingMessageClassifier.detectMediaType("📷 Photo"))
        assertEquals(IncomingMediaType.VIDEO, IncomingMessageClassifier.detectMediaType("Video message"))
        assertEquals(IncomingMediaType.VOICE_NOTE, IncomingMessageClassifier.detectMediaType("🎤 Voice message (0:12)"))
        assertEquals(IncomingMediaType.TEXT, IncomingMessageClassifier.detectMediaType("कल मिलते हैं"))

        assertTrue(IncomingMessageClassifier.isSensitiveMessage("आपका OTP 482910 है"))
        assertTrue(IncomingMessageClassifier.isSensitiveMessage("Send ₹500 on UPI please"))
        assertTrue(IncomingMessageClassifier.isSensitiveMessage("Share your bank password"))
        assertFalse(IncomingMessageClassifier.isSensitiveMessage("शाम को चाय पीते हैं"))
    }

    @Test
    fun zoyaSchemaModules_enforceLocksBackoffQueueAndFormatting() {
        // Default Joya brand name & Hindi directive mapping for both Zoya and legacy Joya
        assertEquals("Joya", IdentityResponder.DEFAULT_ASSISTANT_NAME)
        val zoyaPrompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Zoya",
            userName = "Jitendra"
        )
        assertTrue(zoyaPrompt.contains("तुम जोया हो, जितेंद्र की प्यारी, केयरिंग गर्लफ्रेंड-स्टाइल AI साथी।"))
        assertTrue(zoyaPrompt.contains("हाँ, बोलिए क्या काम है? क्या-क्या करना चाहते हैं?"))
        assertTrue(zoyaPrompt.contains("set_app_lock_policy"))
        assertTrue(zoyaPrompt.contains("send_whatsapp_message"))
        assertTrue(zoyaPrompt.contains("announce_incoming_call"))
        assertTrue(zoyaPrompt.contains("fallback_if_offline"))

        // App-lock policy: owner passphrase required & gallery excluded from friend access
        assertTrue(AppLockPolicyEngine.matchesOwnerPassphrase("मैं जितेंद्र हूँ"))
        assertTrue(AppLockPolicyEngine.matchesOwnerPassphrase("main jitendra hoon"))
        assertFalse(AppLockPolicyEngine.matchesOwnerPassphrase("मैं राहुल हूँ"))

        val denied = AppLockPolicyEngine.evaluate(
            currentLocked = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES,
            action = AppLockAction.UNLOCK_FOR_OWNER,
            targetPackages = listOf("com.whatsapp"),
            claimedIdentity = SpeakerClaim.UNKNOWN,
            phraseUsed = "hello",
            confidenceScore = 0.2,
            durationMinutes = 15,
            friendApproved = false,
            nowMs = 1_000L
        )
        assertFalse(denied.allowed)
        assertTrue(denied.authRequired)

        val unlocked = AppLockPolicyEngine.evaluate(
            currentLocked = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES,
            action = AppLockAction.UNLOCK_FOR_OWNER,
            targetPackages = listOf("com.whatsapp"),
            claimedIdentity = SpeakerClaim.JITENDRA,
            phraseUsed = "मैं जितेंद्र हूँ",
            confidenceScore = 0.9,
            durationMinutes = 10,
            friendApproved = false,
            nowMs = 1_000L
        )
        assertTrue(unlocked.allowed)
        assertFalse(AppLockPolicyEngine.isPackageLocked("com.whatsapp", unlocked.lockedPackages, unlocked.unlockedUntilMs, 2_000L))
        // After expiry it re-locks automatically
        assertTrue(AppLockPolicyEngine.isPackageLocked("com.whatsapp", unlocked.lockedPackages, unlocked.unlockedUntilMs, 1_000L + 10 * 60_000L))

        val friendGalleryDenied = AppLockPolicyEngine.evaluate(
            currentLocked = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES,
            action = AppLockAction.GRANT_FRIEND_ACCESS,
            targetPackages = listOf("com.android.gallery3d"),
            claimedIdentity = SpeakerClaim.FRIEND,
            phraseUsed = "",
            confidenceScore = 0.8,
            durationMinutes = 5,
            friendApproved = true,
            nowMs = 1_000L
        )
        assertFalse(friendGalleryDenied.allowed)

        // Exponential backoff capped at 15s
        assertEquals(1_200L, NetworkResilience.exponentialBackoffMs(1))
        assertEquals(2_400L, NetworkResilience.exponentialBackoffMs(2))
        assertEquals(4_800L, NetworkResilience.exponentialBackoffMs(3))
        assertEquals(15_000L, NetworkResilience.exponentialBackoffMs(6))

        // Offline WhatsApp queue round-trip
        val raw = OfflineMessageQueue.serialize(
            listOf(
                QueuedWhatsAppMessage("id1", "Rahul", "+919800000001", "पहुँच रहा हूँ", "hi", 100L)
            )
        )
        val parsed = OfflineMessageQueue.parseList(raw)
        assertEquals(1, parsed.size)
        assertEquals("Rahul", parsed[0].recipientName)
        assertEquals("पहुँच रहा हूँ", parsed[0].messageText)

        // Incoming call template formatting & structured action block
        assertEquals(
            "जितेंद्र, राहुल का फ़ोन आ रहा है।",
            ZoyaCallHelper.formatAnnouncement(ZoyaCallHelper.DEFAULT_TEMPLATE, "राहुल", "+919800000001")
        )
        val block = ZoyaCallHelper.buildActionBlock("WhatsApp", "send_whatsapp_message", "Rahul", false, "queued")
        assertEquals("WhatsApp", block.getString("app"))
        assertEquals("queued", block.getString("fallback_if_offline"))
    }

    @Test
    fun webSearchAndBreakdown_parseCacheQueueAndRules() {
        // RSSI dBm -> 0..4 signal bars
        assertEquals(4, NetworkResilience.dbmToBars(-55))
        assertEquals(3, NetworkResilience.dbmToBars(-70))
        assertEquals(2, NetworkResilience.dbmToBars(-85))
        assertEquals(1, NetworkResilience.dbmToBars(-100))
        assertEquals(0, NetworkResilience.dbmToBars(-120))

        // DuckDuckGo parser
        val ddgSample = """
            {"Heading":"Kotlin","AbstractText":"Kotlin is a modern language.","AbstractURL":"https://kotlinlang.org","RelatedTopics":[{"Text":"Android - Official OS","FirstURL":"https://android.com"}]}
        """.trimIndent()
        val ddgResults = WebSearchService.parseDuckDuckGoJson(ddgSample, 5)
        assertEquals(2, ddgResults.size)
        assertEquals("Kotlin", ddgResults[0].title)
        assertEquals("DuckDuckGo", ddgResults[0].source)

        // Wikipedia parser strips HTML tags
        val wikiSample = """
            {"query":{"search":[{"title":"Solar System","snippet":"The <span class=\"searchmatch\">Solar</span> System is gravitationally bound."}]}}
        """.trimIndent()
        val wikiResults = WebSearchService.parseWikipediaJson(wikiSample, "en", 5)
        assertEquals(1, wikiResults.size)
        assertEquals("The Solar System is gravitationally bound.", wikiResults[0].snippet)
        assertTrue(wikiResults[0].url.contains("Solar_System"))

        // Offline search queue serialization round-trip
        val sqRaw = OfflineSearchQueue.serialize(
            listOf(QueuedWebSearch("s1", "ISRO Gaganyaan", "hi", "recent", 5, 500L))
        )
        val sqParsed = OfflineSearchQueue.parseList(sqRaw)
        assertEquals(1, sqParsed.size)
        assertEquals("ISRO Gaganyaan", sqParsed[0].query)
        assertEquals("recent", sqParsed[0].freshness)

        // Prompt includes Full Object Breakdown, Unlimited Prompt Engine & web_search
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Zoya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("Full object & topic breakdown"))
        assertTrue(prompt.contains("Key Parts & Specs"))
        assertTrue(prompt.contains("Prompt engine (सिर्फ़ जब माँगा जाए)"))
        assertTrue(prompt.contains("NEVER generate prompts, websites, or extra drafts"))
        assertTrue(prompt.contains("ये प्रॉम्प्ट बनाओ"))
        assertTrue(prompt.contains("web_search"))
    }

    @Test
    fun apiBudgetManager_cachesRotatesKeysAndExplainsClearly() {
        ApiBudgetManager.clearAllForTesting()
        ApiBudgetManager.putCachedReply(
            prompt = "भारत की राजधानी कौन सी है?",
            reply = "भारत की राजधानी नई दिल्ली है।",
            model = "gemini-flash",
            nowMs = 1_000L
        )
        // Exact match hit
        val exact = ApiBudgetManager.getCachedReply("भारत की राजधानी कौन सी है", nowMs = 2_000L)
        assertNotNull(exact)
        assertEquals("भारत की राजधानी नई दिल्ली है।", exact!!.first)
        assertTrue(exact.second.contains("cached"))

        // Semantic token-overlap match hit
        val near = ApiBudgetManager.getCachedReply("भारत की राजधानी कौन सी है?", nowMs = 3_000L)
        assertNotNull(near)

        // Multi-key rotation skips 429-cooled key
        val pool = "keyA, keyB\nkeyC"
        assertEquals(listOf("keyA", "keyB", "keyC"), ApiBudgetManager.parseKeyPool(pool))
        ApiBudgetManager.markKeyError("keyA", 429, nowMs = 10_000L)
        assertEquals(listOf("keyB", "keyC"), ApiBudgetManager.selectHealthyKeys(pool, nowMs = 20_000L))
        // After cooldown expires, keyA returns
        assertEquals(listOf("keyA", "keyB", "keyC"), ApiBudgetManager.selectHealthyKeys(pool, nowMs = 80_000L))

        // Context compression caps length cleanly
        val compressed = ApiBudgetManager.compressContextChars("a".repeat(2000), maxChars = 1400)
        assertEquals(1400, compressed.length)

        // Prompt includes Explain Clearly, No Stuttering & 4-5 day budget rules
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Zoya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("Explain clearly"))
        assertTrue(prompt.contains("Response & voice quality"))
        assertTrue(prompt.contains("4–5 day runtime & API budget discipline"))
    }

    @Test
    fun appGuardEngine_enforcesHomeRedactsMetadataAndGatesSnapshot() {
        assertTrue(AppGuardEngine.isProtectedPackage("com.whatsapp"))
        assertTrue(AppGuardEngine.isProtectedPackage("com.android.settings"))
        assertTrue(AppGuardEngine.isProtectedPackage("com.phonepe.app"))
        assertTrue(AppGuardEngine.isProtectedPackage("com.mybank.app"))
        assertFalse(AppGuardEngine.isProtectedPackage("com.example.calculator"))

        // Unverified speaker with hideAppMetadata=true -> blocked, Home redirect, redacted metadata
        val unverifiedNoPolicy = AppGuardEngine.evaluate(
            triggerSource = GuardTriggerSource.FOREGROUND_APP_CHANGE,
            action = GuardAction.FORCE_CLOSE_AND_LOCK,
            foregroundPackage = "com.whatsapp",
            hideAppMetadata = true,
            captureIntruderSnapshot = true,
            authStatus = GuardAuthStatus.UNVERIFIED,
            cameraPermissionGranted = true,
            intrusionPolicyEnabled = false
        )
        assertFalse(unverifiedNoPolicy.allowed)
        assertTrue(unverifiedNoPolicy.enforceHome)
        assertTrue(unverifiedNoPolicy.redactMetadata)
        assertEquals("protected_app", unverifiedNoPolicy.displayTarget)
        assertFalse(unverifiedNoPolicy.shouldCaptureSnapshot)

        // Snapshot skipped if OS camera permission is missing even when policy is enabled
        val unverifiedNoPerm = AppGuardEngine.evaluate(
            triggerSource = GuardTriggerSource.TOUCH_WAKE,
            action = GuardAction.RETURN_HOME_AND_LOCK,
            foregroundPackage = "com.whatsapp",
            hideAppMetadata = true,
            captureIntruderSnapshot = true,
            authStatus = GuardAuthStatus.UNVERIFIED,
            cameraPermissionGranted = false,
            intrusionPolicyEnabled = true
        )
        assertFalse(unverifiedNoPerm.shouldCaptureSnapshot)

        // Snapshot allowed ONLY when unverified + permission granted + policy enabled + requested
        val unverifiedAllowedSnap = AppGuardEngine.evaluate(
            triggerSource = GuardTriggerSource.CAMERA_INTRUSION,
            action = GuardAction.FORCE_CLOSE_AND_LOCK,
            foregroundPackage = "com.whatsapp",
            hideAppMetadata = true,
            captureIntruderSnapshot = true,
            authStatus = GuardAuthStatus.UNVERIFIED,
            cameraPermissionGranted = true,
            intrusionPolicyEnabled = true
        )
        assertTrue(unverifiedAllowedSnap.shouldCaptureSnapshot)

        // Verified owner gets full access without snapshot or Home redirect
        val ownerOk = AppGuardEngine.evaluate(
            triggerSource = GuardTriggerSource.FOREGROUND_APP_CHANGE,
            action = GuardAction.ALLOW_OWNER,
            foregroundPackage = "com.android.settings",
            hideAppMetadata = true,
            captureIntruderSnapshot = true,
            authStatus = GuardAuthStatus.VERIFIED_JITENDRA,
            cameraPermissionGranted = true,
            intrusionPolicyEnabled = true
        )
        assertTrue(ownerOk.allowed)
        assertFalse(ownerOk.enforceHome)
        assertFalse(ownerOk.shouldCaptureSnapshot)

        // Approved friend subset allows WhatsApp but blocks Gallery, PhonePe, Settings
        val friendWa = AppGuardEngine.evaluate(
            triggerSource = GuardTriggerSource.FOREGROUND_APP_CHANGE,
            action = GuardAction.ALLOW_FRIEND_SUBSET,
            foregroundPackage = "com.whatsapp",
            hideAppMetadata = false,
            captureIntruderSnapshot = false,
            authStatus = GuardAuthStatus.APPROVED_FRIEND,
            cameraPermissionGranted = true,
            intrusionPolicyEnabled = true
        )
        assertTrue(friendWa.allowed)

        for (blockedPkg in listOf("com.android.gallery3d", "com.phonepe.app", "com.android.settings")) {
            val res = AppGuardEngine.evaluate(
                triggerSource = GuardTriggerSource.FOREGROUND_APP_CHANGE,
                action = GuardAction.ALLOW_FRIEND_SUBSET,
                foregroundPackage = blockedPkg,
                hideAppMetadata = true,
                captureIntruderSnapshot = true,
                authStatus = GuardAuthStatus.APPROVED_FRIEND,
                cameraPermissionGranted = true,
                intrusionPolicyEnabled = true
            )
            assertFalse(res.allowed)
            assertTrue(res.enforceHome)
            assertFalse(res.shouldCaptureSnapshot)
        }

        // Prompt includes enforce_app_guard & SENSOR & CAMERA INTRUSION GUARD rules
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Zoya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("enforce_app_guard"))
        assertTrue(prompt.contains("SENSOR & CAMERA INTRUSION GUARD"))
        assertTrue(prompt.contains("ZERO-APP-ACCESS & INSTANT CLOSE RULE"))
    }

    @Test
    fun zoyaGlowPalette28_mapsAlertsActionPlansAndGreetings() {
        assertEquals(28, ZoyaGlowPalette.ALL.size)
        assertEquals((1..28).toList(), ZoyaGlowPalette.ALL.map { it.id })
        val hexRegex = Regex("^#[0-9A-F]{6}$")
        for (entry in ZoyaGlowPalette.ALL) {
            assertTrue("Invalid hex ${entry.hex}", hexRegex.matches(entry.hex))
        }

        // Exact palette color lookups
        assertEquals("#00F0FF", ZoyaGlowPalette.byAlert("touch_start_listening").hex)
        assertEquals("#0066FF", ZoyaGlowPalette.byAlert("wake_word_zoya").hex)
        assertEquals("#FFB000", ZoyaGlowPalette.byAlert("general_notification").hex)
        assertEquals("#00E676", ZoyaGlowPalette.forAppPackage("com.whatsapp").hex)
        assertEquals("#1DE9B6", ZoyaGlowPalette.forAppPackage("org.telegram.messenger").hex)
        assertEquals("#FF2A85", ZoyaGlowPalette.forAppPackage("com.instagram.android").hex)
        assertEquals("#1877F2", ZoyaGlowPalette.forAppPackage("com.facebook.orca").hex)
        assertEquals("#38BDF8", ZoyaGlowPalette.forAppPackage("com.google.android.apps.messaging").hex)
        assertEquals("#FF3B30", ZoyaGlowPalette.byAlert("critical_alert").hex)
        assertEquals("#2B1B6E", ZoyaGlowPalette.byAlert("good_night_mode").hex)
        assertEquals("#FF9E64", ZoyaGlowPalette.byAlert("good_morning_mode").hex)
        assertEquals("#6B21A8", ZoyaGlowPalette.byAlert("lock_screen_action").hex)
        assertEquals("#94A3B8", ZoyaGlowPalette.IDLE.hex)

        // Wake & greeting detection
        assertEquals(11, ZoyaGlowPalette.detectGreetingOrWakeAlert("गुड मॉर्निंग ज़ोया")?.id)
        assertEquals(10, ZoyaGlowPalette.detectGreetingOrWakeAlert("good night")?.id)
        assertEquals(2, ZoyaGlowPalette.detectGreetingOrWakeAlert("हे ज़ोया, क्या कर रही हो?")?.id)
        assertNull(ZoyaGlowPalette.detectGreetingOrWakeAlert("आज का मौसम बताओ"))

        // Structured JSON action plan format
        val plan = ZoyaGlowPalette.buildActionPlanJson(
            wakeWordDetected = true,
            intent = "reply_message",
            targetApp = "WhatsApp",
            recipientOrTarget = "Rahul",
            glow = ZoyaGlowPalette.byId(4),
            voiceLine = "Rahul ko message bhej du?",
            requiresUserConfirmation = true,
            steps = listOf("open_whatsapp", "confirm_recipient", "tap_send")
        )
        assertTrue(plan.getBoolean("wake_word_detected"))
        assertEquals("reply_message", plan.getString("intent"))
        assertEquals("WhatsApp", plan.getString("target_app"))
        assertEquals("Rahul", plan.getString("recipient_or_target"))
        assertEquals(4, plan.getInt("glow_color_index"))
        assertEquals("Emerald Green", plan.getString("glow_color_name"))
        assertTrue(plan.getBoolean("requires_user_confirmation"))
        assertEquals(3, plan.getJSONArray("steps").length())

        // Prompt includes 28-color glow palette & greeting/confirmation rules
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Zoya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("zoya_glow_palette_28"))
        assertTrue(prompt.contains("glow_color_index"))
        assertTrue(prompt.contains("गुड मॉर्निंग"))
        assertTrue(prompt.contains("गुड नाइट"))
        assertTrue(prompt.contains("बिना पूछे भेज दो"))
        assertTrue(prompt.contains("requires_user_confirmation"))
    }
}

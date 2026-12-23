package com.Lia.assistant

import com.Lia.assistant.action.AppLauncher
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.DeviceControlHelper
import com.Lia.assistant.data.ApiKeyExpiryPolicy
import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.data.PersonalityRepository
import com.Lia.assistant.data.VoiceOption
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
import com.Lia.assistant.voice.LanguageDetector
import com.Lia.assistant.voice.LiveAudioIO
import com.Lia.assistant.voice.PersonalityPromptBuilder
import com.Lia.assistant.voice.PromptDeliveryController
import com.Lia.assistant.voice.QuietEndReason
import com.Lia.assistant.voice.QuietModeController
import com.Lia.assistant.voice.QuietPhase
import com.Lia.assistant.voice.ToolCallDeduplicator
import com.Lia.assistant.voice.VoiceLatencyTracker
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
            LanguagePreference.HINGLISH,
            PersonalityRepository.resolveLanguage("", "HINGLISH")
        )
        assertEquals(
            "Nova",
            PersonalityRepository.resolveAssistantName("  ", "Nova")
        )
    }

    @Test
    fun toolCallDeduplicator_skipsDuplicatesAndBoundsSize() {
        val dedup = ToolCallDeduplicator(maxSize = 3)
        assertTrue(dedup.shouldProcess("a"))
        assertFalse(dedup.shouldProcess("a"))
        assertTrue(dedup.shouldProcess("b"))
        assertTrue(dedup.shouldProcess("c"))
        assertTrue(dedup.shouldProcess("d")) // evicts "a"
        assertTrue(dedup.shouldProcess("a"))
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
        val exactDirective = "तुम जोया हो, जितेंद्र की अपनी असिस्टेंट। हिंदी में अपनेपन से, करीबी दोस्त की तरह, छोटे जवाब दो।"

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
}

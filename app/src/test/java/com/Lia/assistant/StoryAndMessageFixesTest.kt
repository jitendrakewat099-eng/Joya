package com.Lia.assistant

import com.Lia.assistant.core.InstagramSelectors
import com.Lia.assistant.core.StoryShareHelper
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.IncomingMessageAlert
import com.Lia.assistant.voice.IncomingMessageEventBus
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryAndMessageFixesTest {

    @Test
    fun normalizeMentionHandlePreservesSpellingAndSingleAt() {
        assertEquals("@rohit_sharma", StoryShareHelper.normalizeMentionHandle("rohit_sharma"))
        assertEquals("@sita", StoryShareHelper.normalizeMentionHandle("@@sita,"))
        assertEquals("@rahul123", StoryShareHelper.normalizeMentionHandle("  @rahul 123!  "))
        assertEquals("", StoryShareHelper.normalizeMentionHandle("   "))
        assertEquals("", StoryShareHelper.normalizeMentionHandle("@@@"))
    }

    @Test
    fun storyExtrasSummaryFormatsSongAndMention() {
        assertEquals(
            "@sita • Song: Kesariya",
            StoryShareHelper.buildStoryExtrasSummary("Kesariya", "sita")
        )
        assertEquals(
            "Song: Tum Hi Ho",
            StoryShareHelper.buildStoryExtrasSummary("Tum Hi Ho", "")
        )
        assertEquals(
            "@rohit",
            StoryShareHelper.buildStoryExtrasSummary("", "@rohit")
        )
    }

    @Test
    fun instagramStorySelectorsIncludeMusicMentionAndPublishLabels() {
        assertTrue(InstagramSelectors.DEFAULT_STICKERS.contentLabels.contains("Stickers"))
        assertTrue(InstagramSelectors.DEFAULT_MUSIC_STICKER.contentLabels.contains("Music"))
        assertTrue(InstagramSelectors.DEFAULT_MENTION_STICKER.contentLabels.contains("Mention"))
        assertTrue(InstagramSelectors.DEFAULT_STORY_DONE.contentLabels.contains("Done"))
        assertTrue(InstagramSelectors.DEFAULT_PUBLISH_STORY.contentLabels.contains("Your story"))
    }

    @Test
    fun incomingMessageAnnouncementReadsChatButRedactsSensitiveOtp() {
        val normal = IncomingMessageAlert(
            appLabel = "WhatsApp",
            sender = "Rahul",
            text = "Bhai kahan ho?",
            mediaTypeLabel = "text",
            sensitive = false,
            riskLabelHindi = "सामान्य",
            canQuickReply = true,
            timestampMs = 1_000L
        )
        val spokenNormal = IncomingMessageEventBus.formatSpokenAnnouncement("जितेंद्र", normal)
        assertTrue(spokenNormal.contains("WhatsApp"))
        assertTrue(spokenNormal.contains("Rahul"))
        assertTrue(spokenNormal.contains("Bhai kahan ho?"))

        val sensitive = normal.copy(
            text = "Your OTP is 482910",
            sensitive = true,
            riskLabelHindi = "पैसे/बैंक/OTP"
        )
        val spokenSensitive = IncomingMessageEventBus.formatSpokenAnnouncement("जितेंद्र", sensitive)
        assertFalse(spokenSensitive.contains("482910"))
        assertTrue(spokenSensitive.contains("सुरक्षा"))
    }

    @Test
    fun promptOrdersDirectStoryPostingAndStopsUnrequestedGeneration() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("post_instagram_story"))
        assertTrue(prompt.contains("दोबारा पूछे बिना"))
        assertTrue(prompt.contains("NEVER generate prompts, websites, or extra drafts"))
    }
}

package com.Lia.assistant

import com.Lia.assistant.core.AppManagerCore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppManagerCoreTest {

    @Test
    fun blocksPiratedCrackedAndSpywareApps() {
        val mod = AppManagerCore.checkDownloadSafety("https://example.com/spotify mod apk")
        assertFalse(mod.allowed)
        assertTrue(mod.blockedReasonHindi.contains("पायरेटेड"))

        val spy = AppManagerCore.checkDownloadSafety("whatsapp hack spyware tool")
        assertFalse(spy.allowed)
        assertTrue(spy.blockedReasonHindi.contains("जासूसी"))
    }

    @Test
    fun warnsOnHttpUnknownHostBankingAndLargeMobileDownload() {
        val httpCheck = AppManagerCore.checkDownloadSafety(
            urlOrQuery = "http://random-files.example/sbi-app.apk",
            sizeMb = 80.0,
            isMobileData = true
        )
        assertTrue(httpCheck.allowed)
        assertFalse(httpCheck.isHttps)
        assertFalse(httpCheck.isTrustedSource)
        assertTrue(httpCheck.isBankingOrUpi)
        assertTrue(httpCheck.warningsHindi.any { it.contains("HTTPS") })
        assertTrue(httpCheck.warningsHindi.any { it.contains("भरोसेमंद") })
        assertTrue(httpCheck.warningsHindi.any { it.contains("बैंकिंग") })
        assertTrue(httpCheck.warningsHindi.any { it.contains("मोबाइल डेटा") })

        val mirror = AppManagerCore.checkDownloadSafety("https://www.apkmirror.com/apk/example")
        assertTrue(mirror.isHttps)
        assertTrue(mirror.isTrustedSource)
    }

    @Test
    fun formatsExactSingleAskAndEstimatesDownloadTime() {
        val ask = AppManagerCore.formatDownloadConfirmHindi(
            appName = "VLC",
            developer = "Videolabs",
            sizeText = "38 MB",
            ratingText = "4.6"
        )
        assertTrue(ask.contains("VLC"))
        assertTrue(ask.contains("Videolabs"))
        assertTrue(ask.contains("क्या आप इसे डाउनलोड करना चाहते हैं, हाँ या नहीं?"))

        val etaWifi = AppManagerCore.estimateDownloadTimeHindi(30.0, isWifi = true)
        assertTrue(etaWifi.contains("Wi-Fi"))
        val etaMobile = AppManagerCore.estimateDownloadTimeHindi(120.0, isWifi = false)
        assertTrue(etaMobile.contains("मोबाइल डेटा"))
        assertEquals("1.5 MB", AppManagerCore.formatBytes(1_572_864L))
    }

    @Test
    fun curatedRecommendationsCoverRequestedHindiCategories() {
        assertTrue(AppManagerCore.curatedRecommendations("पढ़ाई").any { it.first == "DIKSHA" })
        assertTrue(AppManagerCore.curatedRecommendations("हल्के").any { it.first.contains("Lite") || it.first.contains("Go") })
        assertTrue(AppManagerCore.curatedRecommendations("बच्चों").any { it.first.contains("Kids") })
    }

    @Test
    fun personalityPromptPreservesAllPriorSectionsAndAddsAppManagerRules() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("Third-layer always-on"))
        assertTrue(prompt.contains("Personal Message Assistant rules"))
        assertTrue(prompt.contains("Outer-Screen Look Studio rules"))
        assertTrue(prompt.contains("App Color & Theme Studio rules"))
        assertTrue(prompt.contains("Phone App Manager Assistant rules"))
        assertTrue(prompt.contains("inspect_installed_apps"))
        assertTrue(prompt.contains("manage_app_action"))
        assertTrue(prompt.contains("check_download_safety"))
        assertTrue(prompt.contains("open_chrome_or_downloads"))
        assertTrue(prompt.contains("get_app_recommendations"))
    }
}

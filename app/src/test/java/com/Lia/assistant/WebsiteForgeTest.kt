package com.Lia.assistant

import com.Lia.assistant.forge.ForgeHtml
import com.Lia.assistant.forge.ForgeIntent
import com.Lia.assistant.forge.ForgeStage
import com.Lia.assistant.forge.ForgeStageDetector
import com.Lia.assistant.forge.SseParser
import com.Lia.assistant.forge.WebsiteForgeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteForgeTest {

    @Test
    fun forgeIntent_matchesCommandsAndIgnoresQuestions() {
        assertNotNull(ForgeIntent.extract("Joya, ek cafe ki website banao"))
        assertNotNull(ForgeIntent.extract("Build me a modern landing page for a gym"))
        assertNull(ForgeIntent.extract("What is a website?"))
        assertNull(ForgeIntent.extract("How do websites work?"))
    }

    @Test
    fun sseParser_parsesTextErrorsFinishReasonAndDone() {
        assertNull(SseParser.extractDataPayload("data: [DONE]"))
        val textJson = """{"candidates":[{"content":{"parts":[{"text":"<h1>"},{"text":"Hi</h1>"}]},"finishReason":"STOP"}]}"""
        val payload = SseParser.extractDataPayload("data: $textJson")
        assertNotNull(payload)
        assertEquals("<h1>Hi</h1>", SseParser.extractText(payload!!))
        assertEquals("STOP", SseParser.extractFinishReason(payload))
        assertNull(SseParser.extractError(payload))

        val errJson = """{"error":{"message":"Service overloaded","status":"UNAVAILABLE"}}"""
        assertEquals("Service overloaded", SseParser.extractError(errJson))
    }

    @Test
    fun forgeHtml_stripsFencesRepairsAndSafetyNetIsIdempotent() {
        val fenced = "```html\n<!DOCTYPE html><html><body><h1>Hi</h1></body></html>\n```"
        val clean = ForgeHtml.stripFences(fenced)
        assertTrue(clean.startsWith("<!DOCTYPE html>"))
        assertTrue(ForgeHtml.looksLikeHtml(clean))
        assertTrue(ForgeHtml.isComplete(clean))

        val truncated = "<!DOCTYPE html><html><body><script>var x=1;"
        val repaired = ForgeHtml.repairTruncated(truncated)
        assertTrue(repaired.contains("</script>"))
        assertTrue(repaired.contains("</body>"))
        assertTrue(repaired.contains("</html>"))

        val once = ForgeHtml.withSafetyNet(clean)
        val twice = ForgeHtml.withSafetyNet(once)
        assertEquals(once, twice)
        assertEquals(1, "data-lia-safety-net=\"1\"".toRegex().findAll(twice).count())
    }

    @Test
    fun stageDetector_progressesAndExtractsSections() {
        val headOnly = "<!DOCTYPE html><html><head><title>Cafe</title></head>"
        assertEquals(ForgeStage.BLUEPRINT, ForgeStageDetector.detect(headOnly))

        val full = """
            <!DOCTYPE html><html><head><style>body{perspective:1000px}</style></head><body>
            <header id="top-nav"></header>
            <section id="hero-cafe"><h1>Roast</h1><canvas id="c"></canvas></section>
            <section id="signature-menu"><h2>Espresso</h2></section>
            ${"<!-- pad -->".repeat(450)}
            </body></html>
        """.trimIndent()
        assertEquals(ForgeStage.POLISHING, ForgeStageDetector.detect(full))
        val names = ForgeStageDetector.extractSectionNames(full)
        assertTrue(names.any { it.contains("Hero", ignoreCase = true) })
        assertTrue(names.any { it.contains("Menu", ignoreCase = true) })
    }

    @Test
    fun errorMapping_translatesOverloadToFriendlyMessage() {
        val mapped = WebsiteForgeClient.mapErrorMessage("HTTP 503: UNAVAILABLE")
        assertTrue(mapped.contains("busy", ignoreCase = true))
        assertFalse(mapped.contains("AIza"))
    }
}

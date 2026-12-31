package com.Lia.assistant

import com.Lia.assistant.action.ToolExecutionEngine
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.WakeWordMatcher
import com.Lia.assistant.voice.ZoyaToolDeclarations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolExecutionEngineTest {

    @Test
    fun emailValidationAcceptsValidAndRejectsInvalidAddresses() {
        assertTrue(ToolExecutionEngine.isValidEmail("boss@example.com"))
        assertTrue(ToolExecutionEngine.isValidEmail("jitendra.dev+app@gmail.com"))
        assertFalse(ToolExecutionEngine.isValidEmail("not-an-email"))
        assertFalse(ToolExecutionEngine.isValidEmail("missing@domain"))
        assertFalse(ToolExecutionEngine.isValidEmail(""))
    }

    @Test
    fun normalizePhoneDigitsPreservesPlusAndDigitsOnly() {
        assertEquals("+919876543210", ToolExecutionEngine.normalizePhoneDigits("+91 (987) 654-3210"))
        assertEquals("112", ToolExecutionEngine.normalizePhoneDigits("1-1-2"))
    }

    @Test
    fun missingPermissionResponseIncludesSassyPromptsAndPermissionList() {
        val json = ToolExecutionEngine.buildMissingPermissionResponse(
            toolName = "search_and_call_contact",
            missingPermissions = listOf("android.permission.CALL_PHONE"),
            sassyPromptHindi = "बॉस, पहले CALL_PHONE permission ऑन कर दो!",
            sassyPromptEnglish = "Boss, turn on CALL_PHONE permission first!"
        )
        assertEquals("permission_required", json.getString("result"))
        assertEquals("search_and_call_contact", json.getString("tool"))
        assertEquals(1, json.getJSONArray("missing_permissions").length())
        assertTrue(json.getString("sassy_prompt_hindi").contains("CALL_PHONE"))
        assertTrue(json.getString("sassy_prompt_english").contains("CALL_PHONE"))
    }

    @Test
    fun zoyaToolDeclarationsExposeRequestedDeviceControlTools() {
        val openApp = ZoyaToolDeclarations.openApp()
        assertEquals("open_app", openApp.getString("name"))
        assertTrue(openApp.getJSONObject("parameters").getJSONObject("properties").has("packageName"))

        val call = ZoyaToolDeclarations.searchAndCallContact()
        assertEquals("search_and_call_contact", call.getString("name"))
        assertTrue(call.getJSONObject("parameters").getJSONObject("properties").has("contactName"))

        val gmail = ZoyaToolDeclarations.sendGmail()
        assertEquals("send_gmail", gmail.getString("name"))
        val gmailProps = gmail.getJSONObject("parameters").getJSONObject("properties")
        assertTrue(gmailProps.has("recipientEmail"))
        assertTrue(gmailProps.has("subject"))
        assertTrue(gmailProps.has("body"))
    }

    @Test
    fun sassyZoyaPersonaAndWakeWordAreConfigured() {
        val persona = Personality.SASSY_ZOYA
        assertEquals("Sassy Zoya", persona.displayName)
        assertTrue(persona.systemInstruction.contains("witty"))
        assertTrue(persona.systemInstruction.contains("non-explicit"))
        assertTrue(persona.systemInstruction.contains("बॉस"))
        assertEquals(Personality.SASSY_ZOYA, Personality.fromStored("SASSY_ZOYA"))
        assertTrue(WakeWordMatcher.match("hey zoya open youtube").matched)
        assertTrue(WakeWordMatcher.match("zoya call mom").matched)
    }
}

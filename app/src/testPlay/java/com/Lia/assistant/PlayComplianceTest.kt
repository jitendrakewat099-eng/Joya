package com.Lia.assistant

import com.Lia.assistant.voice.LiaToolCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayComplianceTest {

    @Test
    fun playToolCatalog_excludesAllAccessibilityAndSocialAgentTools() {
        val decls = LiaToolCatalog.declarations()
        val names = buildSet {
            for (i in 0 until decls.length()) {
                add(decls.getJSONObject(i).getString("name"))
            }
        }
        assertTrue("open_app" in names)
        assertTrue("call_contact" in names)
        assertTrue("message_contact" in names)
        assertTrue("build_website" in names)

        assertFalse("read_screen" in names)
        assertFalse("tap_text" in names)
        assertFalse("type_text" in names)
        assertFalse("scroll_screen" in names)
        assertFalse("execute_social_media_task" in names)
        assertFalse("execute_whatsapp_task" in names)
    }
}

package id.zlyvo.response

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AudienceTest {
    private val rule = Rule(keyword = "test", reply = "ok")
    private val input = Incoming("test", "Anna", "Group")

    @Test fun contactLookupOnlyRunsForRelevantMessages() {
        val contacts = rule.copy(savedContacts = true)
        assertTrue(rule.accepts(input) { error("Unexpected lookup") })
        assertFalse(contacts.accepts(input))
        assertFalse(contacts.accepts(input.copy(text = "other")) { error("Unexpected lookup") })
        assertTrue(contacts.accepts(input) { true })
        assertFalse(contacts.accepts(input) { false })
        assertFalse(contacts.accepts(input.copy(sender = "")) { true })
    }

    @Test fun contactFiltersUseGroupAuthor() {
        assertEquals(Audience.EVERYONE,rule.audience)
        assertEquals(Audience.CONTACTS,rule.copy(savedContacts = true).audience)
        assertEquals(Audience.EXCEPT,rule.copy(deny = "Anna").audience)
        assertEquals(Audience.ONLY,rule.copy(allow = "Anna").audience)
        assertTrue(rule.copy(allow = "Other\nanna").accepts(input))
        assertFalse(rule.copy(allow = "Group").accepts(input))
        assertFalse(rule.copy(deny = "Anna").accepts(input))
        assertTrue(rule.copy(deny = "Other").accepts(input))
        assertFalse(rule.copy(deny = "Other").accepts(input.copy(sender = "")))
        assertTrue(rule.copy(allow = "+62 812-345").accepts(input.copy(phone = "+62812345")))
    }

    @Test fun disabledProfilesAreNeverTried() = runBlocking {
        val off = ChatConfig(model = "off",apiKey = "secret",enabled = false)
        val on = off.copy(model = "on",enabled = true)
        val settings = AiSettings(listOf(off,on,off))
        assertEquals(listOf(on),settings.available)
        assertEquals("on",settings.firstReply({ _, _ -> fail() }) { it.model })
        assertNull(AiSettings(listOf(off)).firstReply({ _, _ -> fail() }) { error("Unexpected API") })
    }

    @Test fun backupPreservesAudienceAndApiState() {
        val settings = AiSettings(listOf(ChatConfig(model = "test",apiKey = "test",enabled = false)))
        val json = encodeConfig(settings,listOf(rule.copy(savedContacts = true)),"testpassword")
        val restored = restoreConfig(json,"testpassword")
        assertEquals(settings,restored.ai)
        assertTrue(restored.rules.single().savedContacts)
    }
}

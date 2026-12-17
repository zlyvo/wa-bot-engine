package id.zlyvo.response

import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val chat = ChatConfig(apiKey="sample-test-credential", model="test-model")
    private val rule = Rule(id=1,keyword=".test",reply="",api=chat.id,approvedFor=chat.id,trigger="STARTS_WITH")

    @Test fun consentBelongsToEndpoint() {
        assertTrue(rule.copy(priority=10).accepts(Incoming(".test")))
        assertFalse(rule.copy(api="new").accepts(Incoming(".test")))
        assertFalse(rule.copy(approvedFor="").accepts(Incoming(".test")))
    }

    @Test fun privateBackupAndDisabledCopies() {
        val json = encodeConfig(chat,listOf(rule))
        assertFalse(json.contains(chat.apiKey))
        val data = restoreConfig(json)
        assertEquals(chat.model, data.chat?.model)
        val saved = data.rules.single()
        assertFalse(saved.enabled)
        assertEquals("",saved.approvedFor)
        assertThrows(Exception::class.java) { encodeConfig(chat,listOf(rule.copy(name=chat.apiKey))) }
        val old = restoreConfig("""{"format":"wa-bot/config-1","profiles":[],"rules":[{"keyword":"hi","reply":"","api":"old"}]}""")
        assertEquals("unlinked",old.rules.single().api)
    }

    @Test fun plainReplyAndPrompt() {
        assertEquals("hello",rule.prompt(" .TeSt hello "))
        assertEquals("Hi",limitedText("Hi"))
        assertTrue(limitedText("😄".repeat(5000)).length <= 4096)
    }

    @Test fun legacyExclusionsAreIgnoredWhenRestoringRules() {
        val data = restoreConfig("""{"format":"wa-bot/config-2","excludedGroups":"Friends","rules":[{"keyword":"hi","reply":"hello"}]}""")
        val restored = data.rules.single().copy(enabled = true)
        assertTrue(restored.accepts(Incoming("hi", group = "Friends")))
        assertFalse(restored.copy(groups = false).accepts(Incoming("hi", group = "Friends")))
        assertFalse(encodeConfig(null, data.rules).contains("excludedGroups"))
    }

    @Test fun contextIsBoundedAndIsolated() {
        var chats: Conversations = emptyMap()
        repeat(8) { chats = chats.append("a", Turn("q$it","a",it.toLong())) }
        chats = chats.append("b", Turn("other","b",9))
        assertEquals(6,chats.getValue("a").size)
        assertEquals("q2",chats.getValue("a").first().prompt)
        assertEquals("other",chats.getValue("b").single().prompt)
        assertTrue(chats.recent(86_400_010).isEmpty())
    }
}

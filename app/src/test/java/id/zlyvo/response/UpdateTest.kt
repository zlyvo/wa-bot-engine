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

    @Test fun quoteAndPrompt() {
        assertEquals("hello",rule.prompt(" .TeSt hello "))
        assertEquals("> .test hello\n\nHi",quotedReply(".test\nhello","Hi"))
        assertTrue(quotedReply("hello", "😄".repeat(5000)).length <= 4096)
    }
}

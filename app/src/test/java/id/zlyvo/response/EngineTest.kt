package id.zlyvo.response

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private val first = Rule(keyword = "halo", reply = "Hai")
    private val second = Rule(keyword = "kak", reply = "Ya?")
    private val active = Options(active = true)

    @Test fun firstMatchingRuleWins() {
        assertEquals(first, matchRule("HALO kak", listOf(first, second)))
        assertEquals(second, matchRule("halo kak", listOf(first.copy(enabled = false), second)))
    }

    @Test fun exactMatchTrimsWhitespace() {
        val rules = listOf(first.copy(exact = true))
        assertNull(matchRule("halo kak", rules))
        assertEquals(rules.first(), matchRule(" Halo ", rules))
    }

    @Test fun invalidRulesDoNotReply() {
        assertNull(matchRule("halo", listOf(first.copy(keyword = " "), first.copy(reply = ""))))
    }

    @Test fun disabledAndDuplicatesAreBlocked() {
        assertFalse(mayReply(Options(), false, null, 0))
        assertFalse(mayReply(active, true, null, 0))
    }

    @Test fun cooldownBoundary() {
        assertTrue(mayReply(active, false, null, 0))
        assertFalse(mayReply(active, false, 500, 30499))
        assertTrue(mayReply(active, false, 500, 30500))
        assertTrue(mayReply(active.copy(seconds = 1), false, 500, 1500))
    }

    @Test fun appsAndMessagesHaveSeparateKeys() {
        assertNotEquals(digest(PERSONAL, "A"), digest(BUSINESS, "A"))
        assertNotEquals(digest("1", "23"), digest("12", "3"))
        assertEquals(digest("a", "1"), digest("a", "1"))
    }
}

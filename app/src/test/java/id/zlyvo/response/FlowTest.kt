package id.zlyvo.response

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FlowTest {
    private val rule = Rule(keyword = ".ai", reply = "OK", trigger = "STARTS_WITH")
    private val message = Incoming(".AI halo", "Ani", "Kelas")
    @Test fun filtersBeforePriority() {
        val high = rule.copy(priority = 3)
        assertEquals(high, selectRule(message, listOf(rule, high)))
        assertEquals(rule, selectRule(message, listOf(rule, high.copy(groups = false))))
        assertFalse(rule.copy(allow = "Ani", deny = "ani").accepts(message))
        assertFalse(rule.copy(sensitive = true).accepts(message))
        assertTrue(rule.copy(allow = "Budi,Ani").accepts(message))
        assertTrue(rule.copy(trigger = "REGEX", keyword = "^\\.ai ").accepts(message))
        assertFalse(rule.copy(trigger = "ENDS_WITH").accepts(message))
        assertTrue(rule.copy(trigger = "ALL_MESSAGES", keyword = "").accepts(message))
    }

    @Test fun staleAndReplay() {
        assertFalse(isFresh(0, 120001))
        val a = Envelope("a", message, null)
        assertEquals(a.key, a.copy().key)
        assertNotEquals(a.key, a.copy(chat = "b").key)
    }

    @Test fun fifo() = runBlocking {
        val output = mutableListOf<Int>()
        val scope = CoroutineScope(Job() + coroutineContext.minusKey(Job))
        val queue = ChatQueue<Int>(scope, 2) { delay(5); output.add(it) }
        repeat(4) { queue.submit("chat", it) }
        withTimeout(2000) { while (output.size < 4) yield() }
        scope.cancel()
        assertEquals(listOf(0,1,2,3), output)
    }
}

package id.zlyvo.response

import org.junit.Assert.*
import org.junit.Test

class ContactFilterTest {
    private val row = contactRow("Doe, Jane", "0812 1234", "+628121234")
    private val other = contactRow("Adi", "0812 0000", "+628120000")
    private val rule = Rule(keyword = "hello", reply = "yes", allow = row + "\n" + other)

    @Test fun matchesInternationalOrLocalPhoneAndFallsBackToName() {
        assertTrue(rule.accepts(Incoming("hello","Jane",phone = "+62 812 1234")))
        assertTrue(rule.accepts(Incoming("hello","0812-1234")))
        assertTrue(rule.accepts(Incoming("hello","doe, jane")))
        assertTrue(rule.accepts(Incoming("hello","Adi")))
        assertFalse(rule.accepts(Incoming("hello","Doe")))
        assertFalse(rule.accepts(Incoming("hello","Doe, Jane",phone = "08129999")))
        assertFalse(rule.copy(deny = other).accepts(Incoming("hello","Adi")))
    }

    @Test fun retainsLegacyAndSelectedEntries() {
        assertEquals(listOf("Ada", "Ben", row), contactEntries("Ada, Ben\n$row\n$row"))
        assertEquals(listOf(row,other), contactEntries(rule.allow))
    }
}

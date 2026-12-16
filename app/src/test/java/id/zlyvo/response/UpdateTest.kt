package id.zlyvo.response

import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val profile = Profile(id="original",name="Bot",base=SERVICE,endpoint="/api/test",
        catalogBound=true, query="q={{args}}")
    private val rule = Rule(id=1,keyword=".test",reply="",api=profile.id,approvedFor=profile.id)

    @Test fun consentBelongsToTheSelectedProfile() {
        assertTrue(rule.copy(priority=10).accepts(Incoming(".test")))
        assertFalse(rule.copy(api="new").accepts(Incoming(".test")))
        assertFalse(rule.copy(approvedFor="").accepts(Incoming(".test")))
    }

    @Test fun privateBackupAndDisabledCopies() {
        val json=encodeConfig(listOf(profile),listOf(rule),"sample-test-credential")
        assertFalse(json.contains("sample-test-credential"))
        assertFalse(json.contains(SERVICE))
        val data=restoreConfig(json,setOf(profile.endpoint))
        val copy=data.profiles.single()
        val saved=data.rules.single()
        assertNotEquals(profile.id,copy.id)
        assertFalse(copy.enabled)
        assertEquals(copy.id,saved.api)
        assertFalse(saved.enabled)
        assertEquals("",saved.approvedFor)
        assertTrue(runCatching { restoreConfig(json,emptySet()) }.isFailure)
        assertTrue(runCatching { encodeConfig(listOf(profile.copy(description="test-secret")),listOf(rule),"test-secret") }.isFailure)
    }

    @Test fun mediaRequiresMatchingType() {
        assertFalse(acceptsMime(emptySet(),"image/jpeg"))
        assertFalse(acceptsMime(setOf("audio/*"),"image/jpeg"))
        assertTrue(acceptsMime(setOf("image/*"),"image/jpeg"))
        assertTrue(acceptsMime(setOf("application/pdf"),"application/pdf"))
    }
}

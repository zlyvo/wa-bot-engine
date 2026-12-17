package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class FallbackTest {
    private val gemini = ChatConfig(apiKey = "test", provider = Provider.GEMINI, model = "gemini-2.5-flash")
    private val cloud = gemini.copy(provider = Provider.CLOUDFLARE, account = "a".repeat(32), model = "@cf/meta/example")

    @Test fun geminiRequestAndResponse() {
        val request = chatRequest(gemini.copy(systemInstruction = "brief"), "hello", listOf(Turn("q", "a", 1)))
        assertEquals("test", request.header("x-goog-api-key"))
        assertNull(request.header("Authorization"))
        assertEquals("/v1beta/models/gemini-2.5-flash:generateContent", request.url.encodedPath)
        val body = Json.parseToJsonElement(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).jsonObject
        assertTrue(body.getValue("systemInstruction").toString().contains("brief"))
        assertEquals("model",body.getValue("contents").jsonArray[1].jsonObject["role"]?.jsonPrimitive?.content)
        assertEquals("OK", assistantText("""{"candidates":[{"content":{"parts":[{"thought":true,"text":"skip"},{"text":"OK"}]}}]}"""))
        assertFalse(gemini.copy(model = "../evil").valid)
    }

    @Test fun cloudflareRequestAndResponse() {
        val request = chatRequest(cloud,"hello")
        assertEquals("Bearer test",request.header("Authorization"))
        assertTrue(request.url.toString().endsWith("/ai/run/@cf/meta/example"))
        assertEquals("OK", assistantText("""{"success":true,"result":{"response":"OK"}}"""))
        assertFalse(cloud.copy(account = "bad").valid)
        assertFalse(cloud.copy(model = "@cf/../evil").valid)
    }

    @Test fun usesPriorityAndStopsAtFirstText() = runBlocking {
        val settings = AiSettings(listOf(gemini,cloud,gemini,cloud), "brief")
        val failed = mutableListOf<Int>()
        var calls = 0
        val text = settings.firstReply({ i, _ -> failed.add(i) }) {
            assertEquals("brief", it.systemInstruction)
            assertEquals(settings.profiles[calls].provider,it.provider)
            when (++calls) {
                1 -> throw ApiFailure(429)
                2 -> " "
                else -> "OK"
            }
        }
        assertEquals("OK",text)
        assertEquals(3,calls)
        assertEquals(listOf(0,1),failed)
    }

    @Test fun cancellationStopsFallback() {
        assertThrows(CancellationException::class.java) {
            runBlocking { AiSettings(listOf(gemini,cloud)).firstReply({ _, _ -> fail() }) { throw CancellationException() } }
        }
    }

    @Test fun migrateSingleConnection() {
        val ai = decodeSettings("""{"model":"sample","apiKey":"test","systemInstruction":"brief"}""")
        assertEquals("brief",ai.systemInstruction)
        assertEquals("", ai.profiles.single().systemInstruction)
        assertTrue(ai.profiles.single().valid)
    }
}

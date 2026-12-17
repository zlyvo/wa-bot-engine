package id.zlyvo.response

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test

class ApiTest {
    private val chat = ChatConfig("https://provider.test/v1", "test-key", "sample")
    @Test fun chatCompletions() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"hello"}}]}"""))
            val prompt = "halo \"bot\"\napa kabar"
            val request = chatRequest(chat, prompt)
            assertEquals("/v1/chat/completions", request.url.encodedPath)
            val local = request.newBuilder().url(server.url(request.url.encodedPath)).build()
            val answer = OkHttpClient().newCall(local).awaitBody { assistantText(it.body!!.string()) }
            assertEquals("hello", answer)
            val received = server.takeRequest()
            assertEquals("POST", received.method)
            assertEquals("Bearer test-key", received.getHeader("Authorization"))
            val body = Json.parseToJsonElement(received.body.readUtf8()).jsonObject
            assertEquals(prompt, body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content)
            assertFalse("reasoning_effort" in body)
        }
    }

    @Test fun effortAndResponses() {
        fun body(c: ChatConfig): JsonObject {
            val buf = okio.Buffer()
            chatRequest(c,"hello").body!!.writeTo(buf)
            return Json.parseToJsonElement(buf.readUtf8()).jsonObject
        }
        val c = chat.copy(effort = "high")
        assertEquals(JsonPrimitive("high"), body(c)["reasoning_effort"])
        val data = body(c.copy(endpoint = "https://example.org/v1/responses/"))
        assertEquals(JsonPrimitive("high"),data["reasoning"]!!.jsonObject["effort"])
        assertEquals(JsonPrimitive("hello"), data["input"])
        assertFalse("messages" in data)
        val raw = """{"output":[{"type":"reasoning"},{"type":"message","content":[
            {"type":"output_text","text":"one"},{"type":"image","url":"https://example.org"},
            {"type":"output_text","text":"two"}]}]}"""
        assertEquals("one\ntwo", assistantText(raw))
        assertEquals("ok",assistantText("""{"output_text":"ok"}"""))
        assertThrows(Exception::class.java) { assistantText("""{"output":[{"type":"image_generation_call"}]}""") }
    }

    @Test fun endpointSafety() {
        listOf("http://host", "https://secret@host", "https://host/?token=x", "https://host/#x").forEach {
            assertFalse(chat.copy(endpoint = it).valid)
        }
        assertNotEquals(chat.id, chat.copy(endpoint = "https://other.test").id)
    }

    @Test fun bothFormatsIncludePriorTurns() {
        for ((endpoint, field) in listOf("chat/completions" to "messages", "responses" to "input")) {
            val buf = okio.Buffer()
            val c = chat.copy(endpoint = chat.endpoint + "/" + endpoint)
            chatRequest(c, "next", listOf(Turn("previous","answer",1))).body!!.writeTo(buf)
            val sequence = Json.parseToJsonElement(buf.readUtf8()).jsonObject.getValue(field).jsonArray
            assertEquals(listOf("user","assistant","user"),sequence.map { it.jsonObject.getValue("role").jsonPrimitive.content })
            assertEquals(listOf("previous","answer","next"),sequence.map { it.jsonObject.getValue("content").jsonPrimitive.content })
        }
    }

    @Test fun optionalInstructionPrecedesHistory() {
        fun body(c: ChatConfig): JsonObject {
            val buf = okio.Buffer()
            chatRequest(c, "next", listOf(Turn("before", "reply", 0))).body!!.writeTo(buf)
            return Json.parseToJsonElement(buf.readUtf8()).jsonObject
        }
        val c = chat.copy(systemInstruction = "Answer briefly.\nUse Indonesian.")
        val messages = body(c).getValue("messages").jsonArray
        assertEquals(JsonPrimitive("system"), messages.first().jsonObject["role"])
        assertEquals(JsonPrimitive(c.systemInstruction), messages.first().jsonObject["content"])
        val responses = c.copy(endpoint = chat.endpoint + "/responses")
        assertEquals(JsonPrimitive(c.systemInstruction), body(responses)["instructions"])
        assertEquals(3,body(responses).getValue("input").jsonArray.size)
        assertFalse("instructions" in body(responses.copy(systemInstruction="  ")))
        assertEquals(3,body(chat.copy(systemInstruction="  ")).getValue("messages").jsonArray.size)
        assertFalse(encodeConfig(c,emptyList()).contains("Answer briefly"))
    }
}

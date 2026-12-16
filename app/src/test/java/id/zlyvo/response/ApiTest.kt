package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test

class ApiTest {
    private val input = Incoming(".ai A&B / \"C\"", "Ani")
    private val vars = Variables(input, ".ai")

    @Test fun encodingAndRequest() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setHeader("Content-Type","application/json")
            .setHeader("Set-Cookie", "private").setBody("""{"data":{"rows":[{"a.b":"halo"}]}}"""))
        server.start()
        try {
            val profile = Profile(base = server.url("/v1").toString(), method = "POST",
                paths = "user={{args.0}}", endpoint = "/{user}", query = "q={{args}}",
                auth = Auth.BEARER, body = """{"question":"{{args}}"}""")
            val fetch = HttpEngine().fetch(Draft(profile,"test-token"), vars, RequestFactory(true))
            val req = server.takeRequest()
            assertEquals("Bearer test-token", req.getHeader("Authorization"))
            assertEquals("A&B / \"C\"", req.requestUrl!!.queryParameter("q"))
            assertEquals("A&B", req.requestUrl!!.pathSegments.last())
            assertEquals("A&B / \"C\"", Paths.value(Json.parseToJsonElement(req.body.readUtf8()), "$.question"))
            assertTrue(fetch.ok)
            assertFalse(fetch.headers.contains("private"))
            val path = Paths.child("$.data.rows[0]", "a.b")
            assertEquals("halo", Paths.value(fetch.tree, path))
            assertEquals("Ani halo", Variables(input, ".ai", fetch.tree).render("{{sender}} {{response.data.rows[0][\"a.b\"]}}"))
        } finally { server.shutdown() }
    }

    @Test fun noRedirect() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/other")))
            val result = HttpEngine().fetch(Draft(Profile(base = server.url("/").toString())), vars, RequestFactory(true))
            assertEquals(302, result.code)
            assertEquals(1, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun rejectUnsafeRequests() {
        listOf("http://example.com","https://{{args}}","https://a:b@example.com").forEach {
            assertTrue(runCatching { RequestFactory().create(Draft(Profile(base = it)), vars) }.isFailure)
        }
        assertTrue(runCatching { Paths.read(null, "$.bad[") }.isFailure)
    }

    @Test fun orderedResponses() = runBlocking {
        val out = mutableListOf<String>()
        val actions = listOf(Action(Source.STATIC_TEXT,"Start",true),
            Action(value = "$.missing", continueOnError = true),
            Action(Source.TEMPLATE,"{{sender}} {{response.answer}}"))
        val result = Fetch(200,10,"",10,"","",Json.parseToJsonElement("""{"answer":"OK"}"""))
        for (f in listOf(null, result))
            assertTrue(runActions(actions,input,".ai",f,{ out.add(it) },{ out.add("error") }))
        assertEquals(listOf("Start","error","Ani OK"),out)
    }

    @Test fun authAndTemplatesAreSeparated() {
        val original = Draft(Profile(name = "Test", base = "https://example.org", auth = Auth.CUSTOM),
            "X-Key=sample-key\nX-Secret=sample-secret")
        assertEquals("•••• ••••", original.redact("sample-key sample-secret"))
        val req = RequestFactory().create(original, vars)
        assertEquals("sample-key", req.header("X-Key"))
        assertEquals("A&B", vars.render("{{args.0}}"))
        assertEquals("", vars.render("{{phone}}"))
    }

    @Test fun errorHttpAndOversize() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(403).setBody("denied"))
            server.enqueue(MockResponse().setBody("a".repeat(1_048_577)))
            val draft = Draft(Profile(base = server.url("/").toString()))
            val client = HttpEngine()
            assertFalse(client.fetch(draft, vars, RequestFactory(true)).ok)
            val error = runCatching { client.fetch(draft, vars, RequestFactory(true)) }.exceptionOrNull()
            assertTrue(error is java.io.IOException)
        } finally { server.shutdown() }
    }

    @Test fun doNotSendLaterActionOnError() = runBlocking {
        val out = mutableListOf<String>()
        val ok = runActions(listOf(Action(value = "$.missing"), Action(Source.STATIC_TEXT, "bad")),
            input, ".ai", Fetch(200, 10, "", 0, "", "", JsonObject(emptyMap())), { out.add(it) }, {})
        assertFalse(ok)
        assertTrue(out.isEmpty())
    }
}

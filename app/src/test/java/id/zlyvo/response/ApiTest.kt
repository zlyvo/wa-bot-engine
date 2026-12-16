package id.zlyvo.response

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetAddress

class ApiTest {
    private val input = Incoming(".ai A&B / \"C\"", "Ani")
    private val vars = Variables(input, ".ai")
    private val profile = Profile(base=SERVICE,endpoint="/api/deepseek",catalogBound=true,query="q={{args}}")

    @Test fun catalogAndQuery() {
        val catalog = parseCatalog(File("src/main/assets/collections.json").readText())
        assertTrue(catalog.size >= 400)
        val deep = catalog.first { it.path=="/api/deepseek" }.configure(Profile())
        assertEquals("q={{args}}",deep.query)
        val req = RequestFactory.create(Draft(deep,"abc"),vars)
        assertEquals("A&B / \"C\"",req.url.queryParameter("q"))
        assertEquals("abc",req.url.queryParameter("apikey"))
        assertEquals(SERVICE + "/api/deepseek", req.url.toString().substringBefore('?'))
        assertEquals("url={{args}}",catalog.first { it.path=="/api/tiktok" }.configure(Profile()).query)
        catalog.forEach { e ->
            val p=e.configure(Profile())
            assertTrue(e.title,validate(p,input,".ai"))
        }
    }

    @Test fun hostKeyAndLegacyLock() {
        listOf(profile.copy(base="https://example.org"),profile.copy(catalogBound=false),
            profile.copy(endpoint="/api/../wrong"),profile.copy(endpoint="//example.org"),
            profile.copy(query="ApiKey=stray")).forEach {
            assertTrue(runCatching {RequestFactory.create(Draft(it,"test"),vars)}.isFailure)
        }
        assertTrue(runCatching {RequestFactory.create(Draft(profile),vars)}.isFailure)
    }

    @Test fun mappingAndTemplate() {
        val tree=Json.parseToJsonElement("""{"data":{"rows":[{"a.b":"halo"}]}}""")
        val path=Paths.child("$.data.rows[0]","a.b")
        assertEquals("halo",Paths.value(tree,path))
        assertEquals("Ani halo",Variables(input,".ai",tree).render("{{sender}} {{response.data.rows[0][\"a.b\"]}}"))
        assertTrue(runCatching { Paths.read(null, "$.bad[") }.isFailure)
    }

    @Test fun orderedMediaAndText() = runBlocking {
        val out = mutableListOf<String>()
        val actions = listOf(Action(Source.STATIC_TEXT,"Start",true),
            Action(value = "$.missing",continueOnError=true),
            Action(Source.TEMPLATE,"{{sender}} {{response.answer}}"),
            Action(value="$.url",kind=Kind.VIDEO))
        val result = Fetch(200,10,"",10,"","",Json.parseToJsonElement("""{"answer":"OK","url":"file"}"""))
        for (f in listOf(null,result))
            assertTrue(runActions(actions,input,".ai",f,{out.add(it)},{out.add("error")}) { _,s,_,_ -> out.add(s) })
        assertEquals(listOf("Start","error","Ani OK","file"),out)
    }

    @Test fun noRetryAfterMappingError() = runBlocking {
        val out=mutableListOf<String>()
        val ok=runActions(listOf(Action(value="$.missing"),Action(Source.STATIC_TEXT,"bad")),
            input,".ai",Fetch(200,10,"",0,"","",JsonObject(emptyMap())),{out.add(it)},{}) {_,_,_,_-> fail()}
        assertFalse(ok)
        assertTrue(out.isEmpty())
    }

    @Test fun downloadLimitAndSignature() {
        assertEquals("audio/ogg",mediaType("OggS123".toByteArray()).first)
        assertEquals("video/mp4",mediaType("1234ftypisom".toByteArray()).first)
        assertEquals("application/pdf",mediaType("%PDF-1".toByteArray()).first)
        assertTrue(runCatching { mediaType("<html>".toByteArray()) }.isFailure)
        val tmp=File.createTempFile("media",".part")
        assertTrue(runCatching {copyBounded(ByteArray(1048577).inputStream(),tmp,1)}.isFailure)
        assertFalse(tmp.exists())
        listOf("127.0.0.1","169.254.169.254","10.0.0.1","::1","fc00::1").forEach {
            assertFalse(publicAddress(InetAddress.getByName(it)))
        }
    }

    @Test fun networkCallback() = runBlocking {
        val server=MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("ok"))
            val call=OkHttpClient().newCall(Request.Builder().url(server.url("/")).build())
            assertEquals("ok",call.awaitBody {it.body!!.string()})
        } finally {server.shutdown()}
    }
}

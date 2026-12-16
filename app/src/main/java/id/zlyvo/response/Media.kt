package id.zlyvo.response

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.*
import java.net.InetAddress
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class Attachment(val file: File, val mime: String, val caption: String,
                      val recipient: String, val pkg: String, val kind: Kind)

fun mediaType(head: ByteArray): Pair<String, String> {
    fun matches(vararg bytes: Int) = head.size >= bytes.size && bytes.indices.all { head[it].toInt() and 255 == bytes[it] }
    val s = head.toString(Charsets.ISO_8859_1)
    return when {
        matches(255,216,255) -> "image/jpeg" to "jpg"
        matches(137,80,78,71,13,10,26,10) -> "image/png" to "png"
        s.startsWith("RIFF") && s.startsWith("WEBP",8) -> "image/webp" to "webp"
        s.startsWith("GIF87a") || s.startsWith("GIF89a") -> "image/gif" to "gif"
        s.startsWith("ftyp",4) && s.startsWith("M4A",8) -> "audio/mp4" to "m4a"
        s.startsWith("ftyp",4) -> "video/mp4" to "mp4"
        s.startsWith("OggS") -> "audio/ogg" to "ogg"
        matches(255,241) || matches(255,249) -> "audio/aac" to "aac"
        s.startsWith("ID3") || matches(255,251) || matches(255,243) || matches(255,242) -> "audio/mpeg" to "mp3"
        s.startsWith("RIFF") && s.startsWith("WAVE",8) -> "audio/wav" to "wav"
        s.startsWith("%PDF-") -> "application/pdf" to "pdf"
        matches(80,75,3,4) -> "application/zip" to "zip"
        else -> throw IOException("Unknown media")
    }
}

internal fun publicAddress(a: InetAddress): Boolean {
    val bytes = a.address
    return !a.isAnyLocalAddress && !a.isLoopbackAddress && !a.isLinkLocalAddress &&
        !a.isSiteLocalAddress && !a.isMulticastAddress &&
        !(bytes.size == 16 && (bytes[0].toInt() and 254) == 252) &&
        !(bytes.size == 4 && (bytes[0].toInt() == 0 ||
            bytes[0].toInt() == 100 && (bytes[1].toInt() and 255) in 64..127))
}

internal fun copyBounded(input: InputStream, target: File, mb: Int, progress: (Long) -> Unit = {}) {
    val limit = mb.coerceIn(1,64) * 1048576L
    try {
        target.outputStream().buffered().use { output ->
            val chunk = ByteArray(32768)
            var total = 0L
            while (true) {
                val count = input.read(chunk)
                if (count < 0) break
                total += count
                if (total > limit) throw IOException("Size limit")
                output.write(chunk,0,count)
                progress(total)
            }
        }
    } catch (e: Exception) {
        target.delete()
        throw e
    }
}

@Singleton
class MediaQueue @Inject constructor(app: Application) {
    private val dir = File(app.cacheDir, "outbox")
    private val lock = Mutex()
    val pending = MutableStateFlow<List<Attachment>>(emptyList())
    val downloaded = MutableStateFlow<Long?>(null)
    private val downloader = OkHttpClient.Builder().followRedirects(false).retryOnConnectionFailure(false)
        .dns(object : Dns {
            override fun lookup(hostname: String) = Dns.SYSTEM.lookup(hostname).filter(::publicAddress)
                .ifEmpty { throw java.net.UnknownHostException() }
        }).build()

    fun clean() {
        val cutoff = System.currentTimeMillis() - 3600000
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        pending.update { list -> list.filter { it.file.exists() } }
    }

    @Synchronized private fun folder(): File {
        dir.mkdirs()
        clean()
        if (dir.walk().filter { it.isFile }.sumOf { it.length() } >= 256L * 1048576) throw IOException("Cache full")
        return File(dir, UUID.randomUUID().toString()).apply { check(mkdirs()) }
    }

    fun buffer(body: ResponseBody, max: Int): File {
        if (body.contentLength() > max * 1048576L) throw IOException("Size limit")
        val target = File(folder(), "temp")
        body.byteStream().use { copyBounded(it, target, max) }
        return target
    }

    suspend fun stage(action: Action, value: String, result: Fetch, input: Incoming,
                      vars: Variables, timeout: Int,
                      deliver: suspend (Attachment) -> Boolean = { false }) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(pending.value.size < 20)
            val temp = File(folder(), "partial")
            var declared = ""
            try {
                downloaded.value = 0
                when (action.source) {
                    Source.RAW_BINARY -> {
                        declared = result.mime
                        requireNotNull(result.binary).inputStream().use { copyBounded(it, temp, action.maxMb) }
                    }
                    Source.BASE64 -> Base64.getDecoder().wrap(value.substringAfter("base64,").byteInputStream())
                        .use { copyBounded(it, temp, action.maxMb) }
                    else -> {
                        val url = value.toHttpUrl()
                        require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() && url.port == 443)
                        // CDN downloads never receive API credentials or cookies.
                        require(url.queryParameterNames.none { it.equals("apikey",true) })
                        val call = downloader.newCall(Request.Builder().url(url).build())
                        call.timeout().timeout(timeout.toLong(),TimeUnit.SECONDS)
                        call.awaitBody { response ->
                            if (!response.isSuccessful) throw IOException()
                            val body = requireNotNull(response.body)
                            declared = body.contentType()?.toString().orEmpty()
                            if (body.contentLength() > action.maxMb * 1048576L) throw IOException()
                            body.byteStream().use { copyBounded(it, temp, action.maxMb) { n -> downloaded.value = n } }
                        }
                    }
                }
                ensureActive()
                val head = temp.inputStream().use { stream ->
                    val bytes = ByteArray(64)
                    bytes.copyOf(stream.read(bytes).coerceAtLeast(0))
                }
                var (mime, ext) = mediaType(head)
                if (ext == "zip" && java.util.zip.ZipFile(temp).use { it.getEntry("word/document.xml") != null }) {
                    mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    ext = "docx"
                }
                val family = mime.substringBefore('/')
                val supplied = declared.substringBefore(';').substringBefore('/')
                require(supplied.isBlank() || supplied == "application" || family == supplied)
                when (action.kind) {
                    Kind.IMAGE, Kind.STICKER -> require(family == "image")
                    Kind.AUDIO, Kind.VOICE_NOTE -> require(family == "audio")
                    Kind.VIDEO -> require(family == "video")
                    Kind.TEXT -> error("Text")
                    else -> Unit
                }
                val name = vars.render(action.filename).substringBeforeLast('.').replace(Regex("[^A-Za-z0-9 _-]"), "_")
                    .take(64).ifBlank { "Media" }
                val target = File(temp.parentFile, "$name.$ext")
                check(temp.renameTo(target))
                val item = Attachment(target, mime, vars.render(action.caption).take(1024),
                    input.group.ifBlank { input.sender }, input.pkg, action.kind)
                ensureActive()
                if (!deliver(item)) pending.update { it + item }
            } finally {
                downloaded.value = null
                temp.delete()
            }
        }
    }

    fun discard(item: Attachment, remove: Boolean) {
        pending.update { it - item }
        if (remove) item.file.delete()
    }
}

fun shareMedia(context: Context, item: Attachment) {
    require(item.pkg == PERSONAL || item.pkg == BUSINESS)
    check(item.file.isFile)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", item.file)
    context.startActivity(Intent(Intent.ACTION_SEND).apply {
        setPackage(item.pkg)
        type = item.mime
        clipData = ClipData.newUri(context.contentResolver, "Media", uri)
        putExtra(Intent.EXTRA_STREAM, uri)
        if (item.caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, item.caption)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    })
}

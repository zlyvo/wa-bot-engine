package id.zlyvo.response

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupPickerTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    @Test fun acceptsUnknownMimeAndValidatesDocument() {
        val picker = BackupPicker()
        val intent = picker.createIntent(app, Unit)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("*/*", intent.type)
        assertFalse(intent.hasExtra(Intent.EXTRA_MIME_TYPES))
        val uri = Uri.parse("content://example.documents/document/backup.json")
        val result = Intent().setDataAndType(uri, "application/octet-stream")
        assertEquals(uri, picker.parseResult(Activity.RESULT_OK, result))
        assertNull(picker.parseResult(Activity.RESULT_CANCELED, result))
        val db = ReplyDatabase.open(app)
        val backup = Backup(app, Vault(app), db)
        val file = app.cacheDir.resolve("import-test.json")
        val keyword = "fixture-" + System.nanoTime()
        try {
            file.writeText("\uFEFF" + """{"format":"wa-bot/config-2","rules":[{"keyword":"$keyword","reply":"ok"}]}""")
            runBlocking { backup.read(Uri.fromFile(file), "") }
            val rule = runBlocking { db.rules().first() }.single { it.keyword == keyword }
            assertFalse(rule.enabled)
            file.writeText("invalid")
            assertThrows(Exception::class.java) { runBlocking { backup.read(Uri.fromFile(file), "") } }
            assertEquals(rule, runBlocking { db.rules().first() }.single { it.keyword == keyword })
        } finally {
            file.delete()
            runBlocking { db.rules().first().filter { it.keyword == keyword }.forEach { db.delete(it) } }
        }
    }
}

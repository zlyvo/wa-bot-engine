package id.zlyvo.response

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidFlowTest {
    @get:org.junit.Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun click(label: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(label).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }

    @Test fun navigateAndEdit() {
        click("API")
        click("Browse endpoints")
        ui.onNodeWithText("Search endpoints").performTextInput("deepseek")
        click("Deepseek Reasoning")
        click("Replies")
        ui.onNodeWithText("JSON Path").assertExists()
        click("Close")
        click("Rules")
        click("Add rule")
        ui.onNodeWithText("Rule name").assertExists()
        ui.onNodeWithText("Priority").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Cooldown (seconds, 0 = default)").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Save").assertIsDisplayed()
        click("Close")
        click("Settings")
        ui.waitUntil(6000) { ui.onAllNodesWithTag("page4").fetchSemanticsNodes().isNotEmpty() }
        val settings = ui.onNodeWithTag("page4")
        settings.performScrollToNode(hasText("Erase all data"))
        ui.onNodeWithText("Erase all data").performScrollTo().assertIsDisplayed()
        settings.performScrollToNode(hasText("Export configuration"))
        ui.onNodeWithText("Export configuration").performScrollTo().assertIsDisplayed()
        settings.performScrollToIndex(0)
        ui.onNodeWithText("Language · English  ▾").performScrollTo()
        click("Language · English  ▾")
        click("Bahasa Indonesia")
        ui.waitUntil(8000) { ui.onAllNodesWithText("Beranda").fetchSemanticsNodes().isNotEmpty() }
        click("Bahasa · Bahasa Indonesia  ▾")
        click("English")
    }

    @Test fun consentSurvivesEditing() {
        val db = ReplyDatabase.open(ui.activity)
        val vault = Vault(ui.activity.application)
        val p = Profile(name="Consent test", base=SERVICE, endpoint="/api/test", catalogBound=true)
        val rule = Rule(name="Saved rule",keyword=".consent",reply="",api=p.id,approvedFor=p.id)
        runBlocking { vault.save(Draft(p)); db.save(rule) }
        try {
            click("API")
            click("Edit rule · Saved rule")
            ui.onNodeWithText("Save").assertIsEnabled()
            ui.onNodeWithText("Rule name").performTextReplacement("Updated rule")
            click("Save")
            click("Edit rule · Updated rule")
            ui.onNodeWithText("Save").assertIsEnabled()
            click("Close")
        } finally {
            runBlocking {
                db.rules().first().filter { it.api==p.id }.forEach { db.delete(it) }
                vault.delete(p.id)
            }
        }
    }

    @Test fun prepareAndShareFile() {
        val ctx = ui.activity.application
        val queue = MediaQueue(ctx)
        val action = Action(source=Source.BASE64, kind=Kind.DOCUMENT, filename="Invoice")
        val input = Incoming("test","Recipient")
        runBlocking {
            queue.stage(action,java.util.Base64.getEncoder().encodeToString("%PDF-1.4".toByteArray()),
                Fetch(200,1,"",0,"","",null),input,Variables(input,"test"),10)
        }
        val item = queue.pending.value.single()
        assertEquals("Invoice.pdf",item.file.name)
        val uri=androidx.core.content.FileProvider.getUriForFile(ctx,ctx.packageName+".files",item.file)
        assertEquals("content",uri.scheme)
        val field = android.app.RemoteInput.Builder("document")
            .setAllowFreeFormInput(false).setAllowDataType("application/pdf", true).build()
        val intent = attachmentIntent(field,null,item,uri)
        assertEquals(uri,android.app.RemoteInput.getDataResultsFromIntent(intent,"document")?.get("application/pdf"))
        assertEquals("%PDF-1.4",ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use {it.readText()})
        queue.discard(item,true)
        assertFalse(item.file.exists())
    }

    @Test fun keystoreRoundTrip() {
        val vault = Vault(ui.activity.application)
        val draft = Draft(Profile(name = "Local", base = SERVICE))
        runBlocking {
            vault.setKey("sample")
            assertEquals("sample", vault.apiKey())
            vault.setKey("")
            assertTrue(vault.apiKey().isEmpty())
            vault.save(draft)
            assertEquals(draft, vault.read(draft.profile.id))
            vault.delete(draft.profile.id)
            assertNull(vault.read(draft.profile.id))
        }
    }

    @Test fun parseMessagesAndDiscardOwnAndSummary() {
        val context = ui.activity
        val me = Person.Builder().setName("Me").build()
        val other = Person.Builder().setName("Other").build()
        val now = System.currentTimeMillis()
        val style = NotificationCompat.MessagingStyle(me).setGroupConversation(true)
            .setConversationTitle("Test group")
            .addMessage("one", now, other).addMessage("two", now + 1, other)
            .addMessage("self", now + 2, me)
        val notification = NotificationCompat.Builder(context, "test").setStyle(style).build()
        @Suppress("DEPRECATION")
        val sbn = StatusBarNotification(PERSONAL, PERSONAL, 1, "test", 1234, 1, 0,
            notification, Process.myUserHandle(), now)
        val adapter = NotificationAdapter(context)
        val items = adapter.parse(sbn)
        assertEquals(listOf("one", "two"), items.map { it.input.text })
        assertTrue(items.all { it.input.isGroup && it.sender == null })
        notification.flags = notification.flags or Notification.FLAG_GROUP_SUMMARY
        assertTrue(adapter.parse(sbn).isEmpty())
    }
}

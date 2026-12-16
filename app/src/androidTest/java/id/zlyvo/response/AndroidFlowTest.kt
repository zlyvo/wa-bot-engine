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
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidFlowTest {
    @get:org.junit.Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun navigateAndEdit() {
        ui.onNodeWithText("API").performClick()
        ui.waitUntil(6000) { ui.onAllNodesWithText("+  Profil API baru").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("+  Profil API baru").performClick()
        ui.onNodeWithText("Nama API").performTextInput("Contoh")
        ui.onNodeWithText("Balasan").performClick()
        ui.onNodeWithText("JSON Path").assertExists()
        ui.onNodeWithText("Tutup").performClick()
        ui.waitUntil(6000) { ui.onAllNodesWithText("Tutup").fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText("Aturan").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.waitUntil(6000) { ui.onAllNodesWithText("Tambah aturan").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Tambah aturan").performClick()
        ui.onNodeWithText("Nama aturan").assertExists()
    }

    @Test fun keystoreRoundTrip() {
        val vault = Vault(ui.activity.application)
        val draft = Draft(Profile(name = "Local", base = "https://example.org", auth = Auth.BEARER), "sample")
        runBlocking {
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

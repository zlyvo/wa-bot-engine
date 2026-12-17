package id.zlyvo.response

import androidx.activity.compose.setContent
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
    @org.junit.Before fun awaitLaunch() {
        ui.waitUntil(10000) { ui.onAllNodesWithText("Service").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(label: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(label).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }

    @Test fun navigateAndEdit() {
        ui.onNodeWithText("Service").assertIsDisplayed()
        ui.onNodeWithText("Auto reply").assertDoesNotExist()
        click("API")
        ui.onNodeWithText("System instruction (optional)").assertExists()
        click("Add API")
        ui.onNodeWithText("API key").performTextInput("key")
        ui.runOnIdle {
            assertEquals(0, ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        ui.onNodeWithText("Model").performTextInput("sample")
        ui.onNodeWithText("Test connection").performScrollTo().assertIsEnabled()
        ui.onNodeWithText("Save").assertIsEnabled()
        click("Close")
        click("Rules")
        click("Add rule")
        ui.onNodeWithText("Rule name").assertExists()
        ui.onNodeWithText("Everyone").performScrollTo().assertIsSelected()
        ui.onNodeWithText("Only contact").performScrollTo().performClick()
        ui.onNodeWithText("Everyone").assertIsNotSelected()
        ui.onNodeWithText("Choose contacts").performScrollTo().assertHasClickAction()
        ui.onNodeWithText("Except contact").performScrollTo().performClick()
        ui.onNodeWithText("Only contact").assertIsNotSelected()
        ui.onNodeWithText("Exclude contacts").performScrollTo().assertExists()
        ui.onNodeWithText("Priority").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Cooldown (seconds, 0 = default)").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Save").assertIsDisplayed()
        click("Close")
        click("Settings")
        ui.waitUntil(6000) { ui.onAllNodesWithTag("page4").fetchSemanticsNodes().isNotEmpty() }
        val settings = ui.onNodeWithTag("page4")
        settings.performScrollToNode(hasText("AI conversation memory"))
        ui.onNodeWithText("Excluded groups").assertDoesNotExist()
        settings.performScrollToNode(hasText("WhatsApp Business"))
        ui.onNodeWithText("Auto reply").assertDoesNotExist()
        ui.onNodeWithText("Service").assertDoesNotExist()
        settings.performScrollToNode(hasTestTag("batterySettings"))
        ui.onNodeWithTag("batterySettings").performScrollTo().assertIsDisplayed().assertHasClickAction()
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

    @Test fun openMetricAndQuickRule() {
        ui.onNodeWithTag("page0").performScrollToNode(hasText("Incoming"))
        ui.onNodeWithText("Incoming").performScrollTo().performClick()
        ui.waitUntil(8000) { ui.onAllNodesWithText("INCOMING").fetchSemanticsNodes().isNotEmpty() }
        click("Home")
        ui.waitUntil(8000) { ui.onAllNodesWithTag("page0").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("page0").performScrollToIndex(0)
        ui.onNodeWithContentDescription("Quick rule").performClick()
        ui.onNodeWithText("Rule name").assertExists()
        click("Close")
    }

    @Test fun accentAndAbout() {
        click("Settings")
        val page = ui.onNodeWithTag("page4")
        page.performScrollToNode(hasContentDescription("Sky blue"))
        ui.onNodeWithContentDescription("Sky blue").performScrollTo().performClick()
        ui.waitUntil(5000) { runBlocking { ui.activity.accentName.first() == "SKY" } }
        ui.onNodeWithContentDescription("Sky blue").assertIsSelected()
        ui.onNodeWithContentDescription("Lime").performClick()
        page.performScrollToNode(hasText("About"))
        ui.onNodeWithText("Version " + BuildConfig.VERSION_NAME).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Visit").performScrollTo().assertHasClickAction()
    }

    @Test fun customAccentAndWatermark() {
        val app = ui.activity.application
        click("Settings")
        val page = ui.onNodeWithTag("page4")
        page.performScrollToNode(hasText("Custom color"))
        ui.onNodeWithText("Custom color").performScrollTo().performClick()
        ui.onNodeWithText("HEX (#RRGGBB)").performTextReplacement("#123456")
        ui.onNodeWithText("Apply").performScrollTo().performClick()
        ui.waitUntil(5000) { runBlocking { app.accentName.first() == "#123456" } }
        assertEquals(androidx.compose.ui.graphics.Color.White,resolveAccent("#123456").foreground())
        page.performScrollToNode(hasText("Watermark text"))
        ui.onNodeWithText("Watermark text").performScrollTo().performTextReplacement("Support")
        ui.onNodeWithText("Save watermark").performScrollTo().performClick()
        ui.waitUntil(5000) { runBlocking { app.watermark.first().text == "Support" } }
        runBlocking {
            app.enableWatermark(false)
            assertFalse(app.watermark.first().enabled)
            app.saveWatermark(DEFAULT_WATERMARK)
            app.enableWatermark(true)
            app.saveAccent("LIME")
        }
    }

    @Test fun clearingLogsKeepsCooldownAndDeduplication() {
        val db = ReplyDatabase.open(ui.activity)
        val now = System.currentTimeMillis()
        val event = Event("test-"+now,now,"INCOMING")
        runBlocking {
            assertTrue(db.acceptIncoming(event))
            db.record(History(event.id,"testchat",false,"test",now,true))
        }
        click("Logs")
        click("Clear logs")
        click("Cancel")
        assertTrue(runBlocking { db.history().first().isNotEmpty() })
        click("Clear logs")
        click("Delete")
        ui.waitUntil(5000) { runBlocking { db.events().first().isEmpty() } }
        runBlocking {
            assertTrue(db.history().first().isEmpty())
            assertTrue(db.counts().first().isEmpty())
            assertEquals(now, db.lastSent("testchat"))
            assertFalse(db.acceptIncoming(event))
        }
    }

    @Test fun chooseMultipleContacts() {
        val rows = listOf(contactRow("Anna","08123456",null), contactRow("Bob","08234567",null))
        var result = emptyList<String>()
        ui.runOnUiThread {
            ui.activity.setContent {
                ContactDialog("Choose contacts", rows, emptyList(), false, {}) { result = it }
            }
        }
        ui.onNodeWithText("Anna").performClick()
        ui.onNodeWithText("Search contacts").performTextInput("0823")
        ui.onNodeWithText("Anna").assertDoesNotExist()
        ui.onNodeWithText("Bob").performClick()
        ui.onNodeWithText("Done (2)").performClick()
        ui.runOnIdle { assertEquals(rows, result) }
    }

    @Test fun reorderApis() {
        val vault = Vault(ui.activity.application)
        val first = ChatConfig(model = "first", apiKey = "test")
        val second = first.copy(model = "second")
        val settings = AiSettings(listOf(first, second), "shared")
        try {
            runBlocking { vault.save(settings) }
            click("API")
            ui.waitUntil(10000) { ui.onAllNodesWithTag("handle0").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithTag("handle0").performTouchInput {
                swipe(center, center.copy(y = center.y + height * 1.8f), 600)
            }
            ui.waitUntil(10000) {
                runBlocking { vault.settings.first() } == settings.copy(profiles = listOf(second, first))
            }
            ui.onNodeWithTag("apiSwitch0").assertIsOn().performClick()
            ui.onNodeWithText("Add API").assertIsEnabled()
            ui.waitUntil(10000) { runBlocking { vault.settings.first() }.available == listOf(first) }
            ui.onNodeWithTag("apiSwitch0").assertIsOff()
        } finally { runBlocking { vault.save(null) } }
    }

    @Test fun consentSurvivesEditing() {
        val db = ReplyDatabase.open(ui.activity)
        val vault = Vault(ui.activity.application)
        val p = ChatConfig(model="test-model",apiKey="sample-key")
        val rule = Rule(name="Saved rule",keyword=".consent",reply="",api=p.id,approvedFor=p.id)
        runBlocking { vault.save(AiSettings(listOf(p))); db.save(rule) }
        try {
            click("API")
            ui.onNodeWithTag("page1").performScrollToNode(hasText("Create rule"))
            click("Create rule")
            ui.onNodeWithText("Save").assertIsEnabled()
            ui.onNodeWithText("I agree to send matching data to this API").assertDoesNotExist()
            click("Close")
            click("Edit rule · Saved rule")
            ui.onNodeWithText("Save").assertIsEnabled()
            ui.onNodeWithText("Rule name").performTextReplacement("Updated rule")
            click("Save")
            click("Edit rule · Updated rule")
            ui.onNodeWithText("Save").assertIsEnabled()
            click("Close")
        } finally {
            runBlocking {
                db.rules().first().filter { it.keyword==rule.keyword }.forEach { db.delete(it) }
                vault.save(null)
            }
        }
    }

    @Test fun keystoreRoundTrip() {
        val vault = Vault(ui.activity.application)
        val chat = AiSettings(listOf(ChatConfig(model="test-model",apiKey="sample-key")), "Be concise")
        runBlocking {
            vault.save(chat)
            assertEquals(chat, vault.settings.first())
            val turn = Turn("previous","reply",System.currentTimeMillis())
            vault.remember("a",turn,chat)
            vault.purgeLegacy()
            assertEquals(listOf(turn), vault.recall("a"))
            assertTrue(vault.recall("b").isEmpty())
            vault.clearMemory()
            assertTrue(vault.recall("a").isEmpty())
            assertEquals(chat, vault.settings.first())
            vault.save(null)
            assertEquals(AiSettings(), vault.settings.first())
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

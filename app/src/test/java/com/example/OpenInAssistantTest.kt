package com.example

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.PromptEngine
import com.example.ui.components.openInAssistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenInAssistantTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val claude = PromptEngine.TARGET_PROFILES.first { it.id == "claude" }
    private val prompt = "My private prompt"

    @Before
    fun setUp() = shadowOf(app).checkActivities(true)

    private fun install(packageName: String, filter: IntentFilter) {
        val component = ComponentName(packageName, "$packageName.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(component)
            addIntentFilterForActivity(component, filter)
        }
    }

    private fun installBrowser() = install("test.browser", IntentFilter(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataScheme("https")
    })

    @Test
    fun installedAppReceivesThePrompt() {
        installBrowser()
        install(claude.androidPackage!!, IntentFilter(Intent.ACTION_SEND).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("text/plain")
        })

        assertTrue(openInAssistant(activity, claude, prompt))

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(claude.androidPackage, intent.`package`)
        assertEquals(prompt, intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun missingAppOpensWebsiteWithoutThePromptInTheAddress() {
        installBrowser()

        assertTrue(openInAssistant(activity, claude, prompt))

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(Uri.parse(claude.webUrl), intent.data)
    }

    @Test
    fun reportsFailureWhenNothingCanOpen() {
        assertFalse(openInAssistant(activity, claude, prompt))
    }
}

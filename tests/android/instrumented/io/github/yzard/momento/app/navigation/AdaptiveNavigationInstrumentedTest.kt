package io.github.yzard.momento.app.navigation

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.app.MomentoApplication
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.core.cache.MediaCacheStore
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.core.model.TokenPair
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import io.github.yzard.momento.feature.timeline.TimelinePeriodPicker
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdaptiveNavigationInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    @Test fun yearPickerHighlightsTheDisplayedYear() {
        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                TimelinePeriodPicker(TimelinePeriod.DAY, LocalDate.of(2026, 10, 15), {}, {})
            }
        }
        rule.onNodeWithText("October 2026").performClick()
        saveScreenshot(rule.onNode(isDialog()), "year-picker")
        fun mentions(value: String) = hasText(value, substring = true) or
            hasContentDescription(value, substring = true)
        // The calendar stays composed underneath the year grid. Its selected day also includes 2026.
        rule.onNode(isSelected() and mentions("2026") and !mentions("October") and !mentions("Oct 15"))
            .assertIsDisplayed()
        rule.onNode(mentions("2027")).performClick()
        rule.onNodeWithText("October 2027").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun phoneDrawerBecomesAPersistentLandscapeRail() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val settings = SettingsStore(context)
        val tokens = EncryptedTokenStore(instrumentation.context)
        val repository = MomentoRepository(settings, tokens, NetworkClient(tokens, MediaCacheStore.get(context)))
        val size = mutableStateOf(DpSize(411.dp, 914.dp))
        val previous = runBlocking { settings.settings.first() }
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val body = when (request.path) {
                        "/api/v1/client/capabilities" -> """{"appVersion":"1","apiVersion":1,"supportedMediaExtensions":[],"features":{"llm":false,"imageTagging":false,"deduplicate":true,"faceDetection":true,"imageAesthetics":false,"screenshotDetection":true,"documentDetection":true},"backup":{"enabled":false,"protocolVersion":1,"maxUploadBytes":0,"maxChunkBytes":0,"sessionExpiryHours":1}}"""
                        "/api/v1/user/get" -> """{"id":1,"username":"fixture","email":"","role":"admin","isReserved":false,"mustChangePassword":false,"isActive":true,"createdAt":""}"""
                        "/api/v1/timeline/list" -> """{"groups":[],"nextCursor":null,"previousCursor":null,"hasOlder":false,"hasNewer":false}"""
                        else -> return MockResponse().setResponseCode(404)
                    }
                    return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
                }
            }
            server.start()
            try {
                runBlocking {
                    settings.setOrigin(server.url("/").toString(), true)
                    settings.setNavigationRailCollapsed(true)
                }
                tokens.saveLoginTokens(TokenPair("fixture", "fixture", "Bearer"))
                tokens.markAuthenticated()
                rule.setContent {
                    val window = size.value
                    DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(window)) {
                        val configuration = Configuration(LocalConfiguration.current).apply {
                            screenWidthDp = window.width.value.toInt()
                            screenHeightDp = window.height.value.toInt()
                        }
                        // Capture the landscape viewport at one pixel per dp.
                        val density = if (window.width > window.height) Density(1f) else LocalDensity.current
                        CompositionLocalProvider(LocalConfiguration provides configuration, LocalDensity provides density) {
                            Box(Modifier.wrapContentSize().size(window).testTag("test-window")) {
                                MomentoApplication(settings, repository, tokens)
                            }
                        }
                    }
                }
                val menu = rule.onNodeWithTag("timeline-menu-button")
                rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Open navigation menu")).fetchSemanticsNodes().isNotEmpty() }
                menu.performClick()
                val panel = rule.onNodeWithTag("navigation-panel")
                val window = rule.onNodeWithTag("test-window")
                val phone = window.fetchSemanticsNode().boundsInRoot
                val drawer = panel.fetchSemanticsNode().boundsInRoot
                assertEquals(phone.top, drawer.top, 1f)
                assertEquals(phone.bottom, drawer.bottom, 1f)
                rule.onNodeWithText("Settings").assertIsDisplayed()
                assertNoSignOut()
                for (title in listOf("Expand navigation", "Collapse navigation")) {
                    rule.onNode(hasText(title) or hasContentDescription(title)).assertDoesNotExist()
                }
                saveScreenshot(window, "phone-drawer")

                rule.runOnIdle { size.value = DpSize(1024.dp, 713.dp) }
                menu.assertDoesNotExist()
                rule.onNodeWithContentDescription("Albums").assertIsDisplayed()
                val landscape = window.fetchSemanticsNode().boundsInRoot
                assertEquals(1024f, landscape.width, 0f)
                assertEquals(713f, landscape.height, 0f)
                assertEquals(80f, panel.fetchSemanticsNode().boundsInRoot.width, 1f)
                val expand = rule.onNodeWithContentDescription("Expand navigation")
                assertNoSignOut()
                assertToggleBelowSettings(expand, rule.onNodeWithContentDescription("Settings"), panel)
                saveScreenshot(window, "landscape-rail")
                expand.performClick()
                rule.waitUntil(5_000) { rule.onAllNodes(hasText("Albums")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText("Albums").assertIsDisplayed()
                assertEquals(280f, panel.fetchSemanticsNode().boundsInRoot.width, 1f)
                assertFalse(runBlocking { SettingsStore(context).settings.first().navigationRailCollapsed })
                val collapse = rule.onNodeWithText("Collapse navigation")
                assertNoSignOut()
                assertToggleBelowSettings(collapse, rule.onNodeWithText("Settings"), panel)
                saveScreenshot(window, "landscape-pane")
                collapse.performClick()
                rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Expand navigation")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithContentDescription("Timeline").performClick()
                rule.waitUntil(5_000) { rule.onAllNodes(hasText("Photos")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithText("Photos").assertIsDisplayed()

                rule.onNodeWithText("Settings").performClick()
                val signOut = rule.onNodeWithText("Sign out")
                signOut.assertIsDisplayed()
                saveScreenshot(window, "settings-sign-out")
                signOut.performClick()
                rule.onNodeWithText("Sign out?").assertIsDisplayed()
                rule.onNodeWithText("Cancel").performClick()
                rule.onNodeWithText("Sign out?").assertDoesNotExist()
                signOut.assertIsDisplayed()
            } finally {
                tokens.clear()
                runBlocking {
                    settings.setNavigationRailCollapsed(previous.navigationRailCollapsed)
                    previous.origin?.let { settings.setOrigin(it, true) }
                }
            }
        }
    }

    private fun assertNoSignOut() {
        for (title in listOf("Logout", "Sign out")) {
            rule.onNode(hasText(title) or hasContentDescription(title)).assertDoesNotExist()
        }
    }

    private fun assertToggleBelowSettings(
        toggle: SemanticsNodeInteraction,
        settings: SemanticsNodeInteraction,
        panel: SemanticsNodeInteraction,
    ) {
        val toggleBounds = toggle.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val settingsBounds = settings.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Toggle $toggleBounds must sit below Settings $settingsBounds", toggleBounds.top >= settingsBounds.bottom)
        assertTrue("Toggle must sit in the bottom half of the panel", toggleBounds.bottom > panel.fetchSemanticsNode().boundsInRoot.center.y)
    }

    private fun saveScreenshot(node: SemanticsNodeInteraction, name: String) {
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        val directory = File(output, "navigation").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { stream ->
            check(node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
    }
}

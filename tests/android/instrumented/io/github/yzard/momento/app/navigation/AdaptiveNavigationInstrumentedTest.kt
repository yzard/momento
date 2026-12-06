package io.github.yzard.momento.app.navigation

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.app.MomentoApplication
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.app.designsystem.momentoColorScheme
import io.github.yzard.momento.app.designsystem.momentoGlassPanelColors
import io.github.yzard.momento.core.cache.MediaCacheStore
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.core.model.TokenPair
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.feature.map.initializeOpenStreetMap
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import io.github.yzard.momento.feature.timeline.TimelinePeriodPicker
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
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
import org.osmdroid.views.MapView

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

    @Test fun phoneDrawerBecomesAPersistentLandscapeRail() {
        withNavigationWindow { settings, size, capabilityRequests ->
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
            val list = rule.onNodeWithTag("navigation-destinations")
            fun arrow(name: String, direction: String) =
                rule.onNodeWithTag("nav-arrow-$name-$direction", useUnmergedTree = true)
            fun railItem(name: String): SemanticsNodeInteraction {
                list.performScrollToNode(hasContentDescription(name))
                return rule.onNodeWithContentDescription(name)
            }
            fun paneItem(name: String): SemanticsNodeInteraction {
                list.performScrollToNode(hasText(name))
                return rule.onNode(hasText(name) and hasAnyAncestor(hasTestTag("navigation-destinations")))
            }
            rule.onNodeWithText("Photos").assertIsDisplayed()
            rule.waitUntil(5_000) { rule.onAllNodes(hasText("Documents")).fetchSemanticsNodes().isNotEmpty() }
            arrow("Albums", "right").assertIsDisplayed()
            saveScreenshot(window, "phone-drawer-arrows")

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
            assertEquals(1, capabilityRequests.get())
            val timeline = rule.onNodeWithContentDescription("Timeline").assertIsSelected()
            saveScreenshot(window, "landscape-rail-submenu")
            val parentBounds = timeline.fetchSemanticsNode().boundsInRoot
            val panelBounds = panel.fetchSemanticsNode().boundsInRoot
            for (child in listOf("Photos", "Videos", "Screenshots", "Documents")) {
                val bounds = rule.onNodeWithContentDescription(child).fetchSemanticsNode().boundsInRoot
                assertTrue("$child must be visible inside $panelBounds, found $bounds", bounds.height > 0 && bounds.width > 0)
                assertTrue("$child $bounds must sit below $parentBounds", bounds.top >= parentBounds.bottom && bounds.height < parentBounds.height)
                assertTrue(bounds.left >= panelBounds.left && bounds.right <= panelBounds.right)
                rule.onNodeWithText(child).assertDoesNotExist()
            }
            railItem("Photos").performClick()
            railItem("Photos").assertIsSelected()
            timeline.assertIsSelected()
            assertEquals(80f, panel.fetchSemanticsNode().boundsInRoot.width, 1f)
            assertTrue(runBlocking { settings.settings.first().navigationRailCollapsed })
            railItem("Collapse Timeline").performClick()
            rule.onNodeWithContentDescription("Photos").assertDoesNotExist()
            railItem("Expand Timeline").performClick()
            railItem("Timeline").performClick()
            railItem("Photos").assertIsNotSelected()
            railItem("Timeline").assertIsSelected()
            expand.performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(hasText("Albums")).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Albums").assertIsDisplayed()
            assertEquals(280f, panel.fetchSemanticsNode().boundsInRoot.width, 1f)
            val reopenedSettings = SettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
            assertFalse(runBlocking { reopenedSettings.settings.first().navigationRailCollapsed })
            val collapse = rule.onNodeWithText("Collapse navigation")
            assertNoSignOut()
            assertToggleBelowSettings(collapse, rule.onNodeWithText("Settings"), panel)
            expand.assertDoesNotExist()
            saveScreenshot(window, "landscape-pane-arrows")
            rule.onNodeWithContentDescription("Collapse Timeline").performClick()
            saveScreenshot(window, "landscape-pane-folded-arrows")
            for (leaf in listOf("Albums", "Map", "Places", "Faces", "Trash")) {
                paneItem(leaf).assertIsDisplayed()
                arrow(leaf, "right").assertIsDisplayed()
                arrow(leaf, "down").assertDoesNotExist()
                rule.onNodeWithContentDescription("Expand $leaf").assertDoesNotExist()
                rule.onNodeWithContentDescription("Collapse $leaf").assertDoesNotExist()
            }
            paneItem("Albums")
            arrow("Albums", "right").performTouchInput { click() }
            paneItem("Albums").assertIsSelected()
            arrow("Albums", "right").assertIsDisplayed()
            arrow("Albums", "down").assertDoesNotExist()
            saveScreenshot(window, "landscape-pane-leaf-right")
            paneItem("Utility")
            arrow("Utility", "right").assertIsDisplayed()
            rule.onNodeWithContentDescription("Expand Utility").performClick()
            paneItem("Deduplicate").assertIsDisplayed()
            arrow("Utility", "down").assertIsDisplayed()
            saveScreenshot(window, "landscape-pane-utility-open")
            paneItem("Albums").assertIsSelected()
            paneItem("Utility")
            rule.onNodeWithContentDescription("Collapse Utility").performClick()
            arrow("Utility", "right").assertIsDisplayed()
            rule.onNodeWithText("Deduplicate").assertDoesNotExist()
            repeat(2) {
                paneItem("Utility").performClick()
                paneItem("Deduplicate").assertIsSelected()
                arrow("Utility", "down").assertIsDisplayed()
            }
            rule.onNodeWithContentDescription("Collapse Utility").performClick()
            collapse.performClick()
            expand.assertIsDisplayed()
            collapse.assertDoesNotExist()
            railItem("Expand Utility").performClick()
            railItem("Deduplicate").performClick()
            railItem("Deduplicate").assertIsSelected()
            railItem("Admin").performClick()
            for (child in listOf("Import", "Metadata", "AI", "User Management")) {
                railItem(child).assertIsDisplayed()
            }
            railItem("Import").assertIsSelected()
            assertEquals(80f, panel.fetchSemanticsNode().boundsInRoot.width, 1f)
            assertNoSignOut()
            assertToggleBelowSettings(expand, rule.onNodeWithContentDescription("Settings"), panel)

            rule.onNodeWithContentDescription("Settings").performClick()
            val signOut = rule.onNodeWithText("Sign out")
            signOut.assertIsDisplayed()
            saveScreenshot(window, "settings-sign-out")
            signOut.performClick()
            rule.onNodeWithText("Sign out?").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.onNodeWithText("Sign out?").assertDoesNotExist()
            signOut.assertIsDisplayed()
        }
    }

    @Test fun permanentNavigationSharesTheContentBackground() {
        withNavigationWindow { settings, size, _ ->
            val window = rule.onNodeWithTag("test-window")
            rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Open navigation menu")).fetchSemanticsNodes().isNotEmpty() }
            for (theme in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
                runBlocking { settings.setThemePreference(theme) }
                val suffix = theme.name.lowercase()
                rule.onNodeWithTag("timeline-menu-button").performClick()
                rule.onNodeWithText("Settings").assertIsDisplayed()
                rule.waitUntil(5_000) { rule.onAllNodes(hasText("Documents")).fetchSemanticsNodes().isNotEmpty() }
                val phone = saveScreenshot(window, "phone-drawer-$suffix")
                val windowBounds = window.fetchSemanticsNode().boundsInRoot
                val drawer = rule.onNodeWithTag("navigation-panel").fetchSemanticsNode().boundsInRoot
                val edge = (drawer.right - windowBounds.left).toInt() - 1
                val middle = phone.height / 2
                assertTrue(
                    "Drawer edge must differ from the scrim in $theme",
                    phone.getPixel(edge, middle) != phone.getPixel(phone.width - 2, middle),
                )

                rule.runOnIdle { size.value = DpSize(1024.dp, 713.dp) }
                val timeline = rule.onNodeWithContentDescription("Timeline")
                    .assertIsSelected().fetchSemanticsNode().boundsInRoot
                val rail = saveScreenshot(window, "rail-$suffix")
                val dark = theme == ThemePreference.DARK
                val background = momentoColorScheme(dark).background
                assertContinuousBackground(rail, 80, background)
                val origin = window.fetchSemanticsNode().boundsInRoot.topLeft
                val sample = rail.getPixel((timeline.left - origin.x).toInt() + 4, (timeline.center.y - origin.y).toInt())
                val selected = momentoGlassPanelColors(dark).selected.compositeOver(background)
                val actual = Color(sample)
                assertTrue("Timeline highlight must differ from $background", sample != background.toArgb())
                val tolerance = 2f / 255f
                assertEquals("Timeline red in $theme", selected.red, actual.red, tolerance)
                assertEquals("Timeline green in $theme", selected.green, actual.green, tolerance)
                assertEquals("Timeline blue in $theme", selected.blue, actual.blue, tolerance)
                rule.onNodeWithContentDescription("Expand navigation").performClick()
                rule.onNodeWithText("Collapse navigation").assertIsDisplayed()
                assertContinuousBackground(saveScreenshot(window, "pane-$suffix"), 280, background)
                rule.onNodeWithText("Collapse navigation").performClick()
                rule.runOnIdle { size.value = DpSize(411.dp, 914.dp) }
            }
        }
    }

    private fun withMapWindow(exercise: (SettingsStore, MutableState<DpSize>) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val location = context.getSharedPreferences("map-location", Context.MODE_PRIVATE)
        val requested = location.all["requested"] as Boolean?
        try {
            // Keep the system permission dialog out of the map gesture.
            location.edit().putBoolean("requested", true).commit()
            initializeOpenStreetMap(context)
            withNavigationWindow { settings, size, _ -> exercise(settings, size) }
        } finally {
            val edit = location.edit()
            if (requested == null) edit.remove("requested") else edit.putBoolean("requested", requested)
            edit.commit()
        }
    }

    private fun selectRailMap() {
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription("Map")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Map").performClick()
        rule.onNodeWithText("Map").assertIsDisplayed()
    }

    private fun mapZoom(): Double {
        var zoom = Double.NaN
        onView(isAssignableFrom(MapView::class.java)).check { view, error ->
            if (error != null) throw error
            zoom = (view as MapView).zoomLevelDouble
        }
        return zoom
    }

    @Test fun mapPinchKeepsPermanentRail() {
        withMapWindow { settings, size ->
            rule.runOnIdle { size.value = DpSize(1024.dp, 713.dp) }
            selectRailMap()
            val window = rule.onNodeWithTag("test-window")
            val changedFrames = mutableListOf<String>()
            for (theme in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
                runBlocking { settings.setThemePreference(theme) }
                for (collapsed in listOf(true, false)) {
                    val mode = if (collapsed) "rail" else "pane"
                    val toggle = if (collapsed) rule.onNodeWithContentDescription("Expand navigation")
                        else rule.onNodeWithText("Collapse navigation")
                    val panel = rule.onNodeWithTag("navigation-panel")
                    val bounds = panel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val width = if (collapsed) 80 else 280
                    assertEquals(width.toFloat(), bounds.width, 0f)
                    toggle.assertIsDisplayed()
                    val name = "$mode-${theme.name.lowercase()}"
                    val baseline = saveScreenshot(window, "map-$name")
                    fun column(frame: Bitmap) = Bitmap.createBitmap(frame, 0, 0, width, frame.height)
                    val reference = column(baseline)
                    val initialZoom = mapZoom()
                    var peakZoom = initialZoom
                    val target = rule.onNodeWithTag("map-view").assertIsDisplayed()
                    val mapBounds = target.fetchSemanticsNode().boundsInRoot
                    val centerX = mapBounds.width / 2f
                    val centerY = mapBounds.height / 2f
                    target.performTouchInput {
                        down(0, Offset(centerX - 48f, centerY))
                        down(1, Offset(centerX + 48f, centerY))
                    }
                    try {
                        for ((index, radius) in listOf(52f, 72f, 104f, 140f, 104f, 72f, 48f).withIndex()) {
                            target.performTouchInput {
                                updatePointerTo(0, Offset(centerX - radius, centerY))
                                updatePointerTo(1, Offset(centerX + radius, centerY))
                                move(48L)
                            }
                            val frame = saveScreenshot(window, "zoom-$name-step${index + 1}")
                            val label = "$name frame ${index + 1}"
                            assertEquals(label, bounds, panel.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
                            toggle.assertIsDisplayed()
                            if (!reference.sameAs(column(frame))) changedFrames.add(label)
                            val zoom = mapZoom()
                            Log.i("MapPinchTest", "$label zoom=$zoom initial=$initialZoom bounds=$bounds")
                            peakZoom = maxOf(peakZoom, zoom)
                        }
                    } finally {
                        target.performTouchInput {
                            up(1)
                            up(0)
                        }
                    }
                    assertTrue("$name zoom stayed at $initialZoom (peak $peakZoom)", peakZoom > initialZoom + 0.1)
                    toggle.performClick()
                }
            }
            assertTrue("Navigation pixels changed in $changedFrames", changedFrames.isEmpty())
        }
    }

    @Test fun foldSizedMapSwitchesFromRailToModalWhenDimensionsSwap() {
        withMapWindow { _, size ->
            rule.runOnIdle { size.value = DpSize(832.dp, 750.dp) }
            selectRailMap()
            val window = rule.onNodeWithTag("test-window")
            rule.onNodeWithContentDescription("Expand navigation").assertIsDisplayed()
            saveScreenshot(window, "map-fold-landscape")
            rule.runOnIdle { size.value = DpSize(750.dp, 832.dp) }
            rule.onNodeWithContentDescription("Expand navigation").assertDoesNotExist()
            val menu = rule.onNodeWithContentDescription("Open navigation menu").assertIsDisplayed()
            saveScreenshot(window, "map-fold-portrait")
            menu.performClick()
            rule.onNodeWithTag("navigation-panel").assertIsDisplayed()
        }
    }

    private fun assertContinuousBackground(image: Bitmap, panelWidth: Int, background: Color) {
        val expected = background.toArgb()
        assertEquals("Page background", expected, image.getPixel(900, 500))
        for ((x, y) in listOf(panelWidth + 2 to 2, 900 to 2, 900 to 40)) {
            assertEquals("Header background at ($x, $y)", expected, image.getPixel(x, y))
        }
        for (x in listOf(0, 2, panelWidth - 1)) {
            for (y in listOf(360, 680)) {
                assertEquals("Navigation background at ($x, $y)", expected, image.getPixel(x, y))
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    private fun withNavigationWindow(
        exercise: (SettingsStore, MutableState<DpSize>, AtomicInteger) -> Unit,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val settings = SettingsStore(context)
        val tokens = EncryptedTokenStore(instrumentation.context)
        val repository = MomentoRepository(settings, tokens, NetworkClient(tokens, MediaCacheStore.get(context)))
        val size = mutableStateOf(DpSize(411.dp, 914.dp))
        val previous = runBlocking { settings.settings.first() }
        MockWebServer().use { server ->
            val capabilityRequests = AtomicInteger()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.path == "/api/v1/client/capabilities") capabilityRequests.incrementAndGet()
                    val body = when (request.path) {
                        "/api/v1/client/capabilities" -> """{"appVersion":"1","apiVersion":1,"supportedMediaExtensions":[],"features":{"llm":false,"imageTagging":false,"deduplicate":true,"faceDetection":true,"imageAesthetics":false,"screenshotDetection":true,"documentDetection":true},"backup":{"enabled":false,"protocolVersion":1,"maxUploadBytes":0,"maxChunkBytes":0,"sessionExpiryHours":1}}"""
                        "/api/v1/user/get" -> """{"id":1,"username":"fixture","email":"","role":"admin","isReserved":false,"mustChangePassword":false,"isActive":true,"createdAt":""}"""
                        "/api/v1/map/version" -> """{"mapVersion":"1"}"""
                        "/api/v1/map/clusters" -> """{"mapVersion":"1","totalCount":0,"clusters":[]}"""
                        "/api/v1/album/list" -> """{"albums":[]}"""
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
                            // The synthetic landscape window excludes the portrait emulator's system bars.
                            val insets = if (window.width > window.height) Modifier.consumeWindowInsets(WindowInsets.safeDrawing) else Modifier
                            Box(Modifier.wrapContentSize().size(window).then(insets).testTag("test-window")) {
                                MomentoApplication(settings, repository, tokens)
                            }
                        }
                    }
                }
                exercise(settings, size, capabilityRequests)
            } finally {
                tokens.clear()
                runBlocking {
                    settings.setThemePreference(previous.themePreference)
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

    private fun saveScreenshot(node: SemanticsNodeInteraction, name: String): Bitmap {
        val image = node.captureToImage().asAndroidBitmap()
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return image
        val directory = File(output, "navigation").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { stream ->
            check(image.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        return image
    }
}

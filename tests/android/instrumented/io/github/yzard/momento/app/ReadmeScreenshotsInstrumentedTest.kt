package io.github.yzard.momento.app

import android.graphics.Bitmap
import android.content.ContentValues
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.core.model.TokenPair
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Run only through build_android_client.sh capture-screenshots, in a disposable emulator. */
class ReadmeScreenshotsInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun captureTimelineAndPlacesWithPublicDemoPhotos() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val assets = instrumentation.context.assets
        val fixture = JSONObject(assets.open("readme/api.json").bufferedReader().use { it.readText() })
        val responses = fixture.getJSONObject("responses")
        val images = fixture.getJSONObject("images")
        val imageRequests = AtomicInteger()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath ?: "/"
                if (images.has(path)) {
                    val bytes = assets.open("readme/${images.getString(path)}").use { it.readBytes() }
                    imageRequests.incrementAndGet()
                    return MockResponse().setHeader("Content-Type", "image/jpeg")
                        .setBody(Buffer().write(bytes))
                }
                if (responses.has(path)) {
                    return MockResponse().setHeader("Content-Type", "application/json")
                        .setBody(responses.getJSONObject(path).toString())
                }
                return MockResponse().setResponseCode(404).setBody("Unknown demo route: $path")
            }
        }
        server.start()
        val settings = SettingsStore(context)
        val tokens = EncryptedTokenStore(context)
        runBlocking {
            settings.setOrigin(server.url("/").toString().trimEnd('/'), allowCleartextTraffic = true)
            settings.setThemePreference(ThemePreference.DARK)
        }
        tokens.saveLoginTokens(TokenPair("readme-demo", "readme-demo-refresh", "bearer"))
        tokens.markAuthenticated()

        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(45_000) { imageRequests.get() >= 6 }
                compose.waitForIdle()
                SystemClock.sleep(2_000)
                fun capture(name: String) {
                    compose.waitForIdle()
                    val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MomentoReadme")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
                    requireNotNull(resolver.openOutputStream(uri)).use { output ->
                        assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    screenshot.recycle()
                }
                capture("android-timeline.png")
                compose.onNodeWithContentDescription("Open navigation menu").performClick()
                compose.onNodeWithText("Places").performClick()
                compose.waitUntil(30_000) {
                    compose.onAllNodesWithText("Lake Tekapo", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                SystemClock.sleep(2_000)
                capture("android-places.png")
            }
        } finally {
            tokens.clear()
            server.shutdown()
        }
    }
}

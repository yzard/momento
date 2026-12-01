package io.github.yzard.momento.feature.viewer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.core.cache.*
import io.github.yzard.momento.core.data.*
import io.github.yzard.momento.core.media.loading.MediaPrefetcher
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.model.TokenPair
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.core.ui.LocalMediaOrigin
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import okio.Buffer
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ViewerFilmstripInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    private fun color(id: Long) = Color.HSVToColor(floatArrayOf((id * 47 % 360).toFloat(), 0.8f, 0.8f))

    @Test fun filmstripStaysPaintedDuringSwipe() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val origin = "http://127.0.0.1:1"
        val settings = SettingsStore(instrumentation.context)
        val tokens = EncryptedTokenStore(instrumentation.context)
        val cache = MediaCacheStore.get(context)
        val repository = MomentoRepository(settings, tokens, NetworkClient(tokens, cache))
        runBlocking { settings.setOrigin(origin, true) }
        tokens.saveLoginTokens(TokenPair("fixture", "fixture", "Bearer"))
        val namespace = repository.cacheNamespace()!!
        val frames = JSONArray()
        val items = (1L..60L).map { Media(it,"$it.png","$it.png","image",width=80,height=80,createdAt="",assetVersion="v") }
        try {
            // Only the normal thumbnail exists on disk. The loopback endpoint cannot serve images.
            for (item in items) {
                val ref = MediaAssetRef("$origin/api/v1/media/" + item.id + "/thumbnail/tiny",item.id,"v",MediaRep.tiny,CacheSubject.media)
                val ticket = cache.disk.prepare(ref.unitKey(namespace)!!, item.id, "v", ref.subject)
                val bitmap = Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888).apply { eraseColor(color(item.id)) }
                val bytes = ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it); it.toByteArray() }
                for (rep in listOf(MediaRep.thumbnail, MediaRep.preview)) {
                    cache.disk.beginRep(ticket,rep,bytes.size.toLong(),"image/png")!!.apply {
                        append(Buffer().write(bytes),0,bytes.size.toLong())
                        complete()
                    }
                }
                cache.disk.discardEmpty(ticket)
                val decoded = runBlocking { MediaPrefetcher.load(context,repository,ref,2,80) }
                assertSame(decoded, MediaPrefetcher.thumbnailInMemory(ref, namespace))
                assertNull(MediaPrefetcher.thumbnailInMemory(ref, "another-login"))
                assertNull(cache.disk.readUnit(ref.unitKey(namespace)!!, MediaRep.tiny, 1))
            }
            val pages = mutableListOf<Int>()
            rule.setContent {
                CompositionLocalProvider(LocalMediaOrigin provides origin) {
                    MomentoTheme(ThemePreference.DARK) { ViewerScreen(items,30,repository,{ pages.add(it) },{},{}) }
                }
            }
            rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            val strip = rule.onNodeWithTag("viewer-filmstrip")
            val prior = mutableMapOf<Long, Int>()
            val matcher = SemanticsMatcher("filmstrip item") { node ->
                node.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { "" }.startsWith("viewer-filmstrip-item-")
            }
            fun sample() {
                val pixels = strip.captureToImage().toPixelMap()
                val bounds = strip.fetchSemanticsNode().boundsInRoot
                val current = mutableMapOf<Long,Int>()
                val row = JSONArray()
                for (node in rule.onAllNodes(matcher).fetchSemanticsNodes()) {
                    val id = node.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag].substringAfterLast('-').toLong()
                    val x = (node.boundsInRoot.center.x - bounds.left).toInt()
                    // The outer fade intentionally composites thumbnail colors with the stage.
                    if (x < 24 * rule.density.density || pixels.width - x < 24 * rule.density.density) continue
                    val actual = pixels[x, pixels.height / 2].toArgb()
                    row.put(JSONArray(listOf(id, node.id, actual)))
                    assertEquals("Thumbnail $id at frame " + frames.length(), color(id), actual)
                    prior[id]?.let { assertEquals(it, node.id) }
                    current[id] = node.id
                }
                assertTrue(current.isNotEmpty())
                prior.clear()
                prior.putAll(current)
                frames.put(row)
            }
            fun assertCentered(id: Long) {
                val selected = rule.onNode(hasTestTag("viewer-filmstrip-item-$id") and isSelected())
                assertEquals(strip.fetchSemanticsNode().boundsInRoot.center.x, selected.fetchSemanticsNode().boundsInRoot.center.x, 1f)
            }
            assertCentered(31)
            sample()
            for (left in listOf(true, false)) {
                rule.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }
                repeat(40) { rule.mainClock.advanceTimeBy(16); sample() }
                assertCentered(if (left) 32 else 31)
            }
            rule.onRoot().performTouchInput { swipeLeft() }
            rule.mainClock.advanceTimeBy(48)
            rule.onRoot().performTouchInput { swipeRight() }
            repeat(40) { rule.mainClock.advanceTimeBy(16); sample() }
            rule.onRoot().performTouchInput { click(center) }
            rule.mainClock.advanceTimeBy(600)
            strip.assertDoesNotExist()
            prior.clear()
            rule.onRoot().performTouchInput { click(center) }
            // The shell fades in over the black canvas. Check image semantics on its first
            // layout frame, then check the unblended bitmap colors after the shell is opaque.
            rule.mainClock.advanceTimeBy(32)
            val revealed = items[pages.last()]
            rule.onNode(hasTestTag("viewer-filmstrip-item-" + revealed.id) and
                hasContentDescription(revealed.originalFilename)).assertExists()
            rule.mainClock.advanceTimeBy(1000)
            sample()
            assertCentered(items[pages.last()].id)
            assertEquals(listOf(30,31,30), pages.take(3))
        } finally {
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let {
                val directory = File(it, "period").apply { mkdirs() }
                File(directory, "android_viewer_strip_framelog.json").writeText(frames.toString())
            }
            rule.mainClock.autoAdvance = true
            rule.runOnIdle { MediaPrefetcher.reset() }
            cache.disk.deleteNamespace(mediaNamespaceKey(origin, namespace))
            tokens.clear()
        }
    }
}

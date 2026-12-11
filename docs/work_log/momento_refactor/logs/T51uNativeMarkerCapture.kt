package io.github.yzard.momento.feature.viewer

import android.graphics.Bitmap
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.app.designsystem.*
import io.github.yzard.momento.app.navigation.*
import io.github.yzard.momento.core.cache.*
import io.github.yzard.momento.core.data.*
import io.github.yzard.momento.core.model.*
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.core.ui.LocalMediaOrigin
import io.github.yzard.momento.feature.map.*
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import java.io.File
import java.io.ByteArrayOutputStream
import okio.Buffer
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class PeriodCaptureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val output get() = File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: ctx.getExternalFilesDir(null)!!.path, "period").also { it.mkdirs() }
    private val origin = "http://127.0.0.1:1"
    private val tokens = EncryptedTokenStore(ctx)
    private val settings = SettingsStore(ctx)
    private val store = MediaCacheStore.get(ctx)
    private val repo = MomentoRepository(settings, tokens, NetworkClient(tokens, store))
    private fun shot(name: String) {
        if ("map_locate" in name) {
            rule.mainClock.advanceTimeBy(1000)
            rule.runOnIdle {
                fun findMap(view: android.view.View): org.osmdroid.views.MapView? {
                    if (view is org.osmdroid.views.MapView) return view
                    if (view is android.view.ViewGroup) for (i in 0 until view.childCount) findMap(view.getChildAt(i))?.let { return it }
                    return null
                }
                val map = requireNotNull(findMap(rule.activity.window.decorView))
                val screen = Class.forName("io.github.yzard.momento.feature.map.NativeMapScreenKt")
                fun anchor(name: String) = screen.getDeclaredField(name).apply { isAccessible = true }.getFloat(null)
                val existing = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>().firstOrNull { it.title == "64 photos" }
                val marker = existing ?: org.osmdroid.views.overlay.Marker(map).apply {
                    val source = Bitmap.createBitmap(120,96,Bitmap.Config.ARGB_8888).apply {
                        eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(47f,0.8f,0.8f)))
                    }
                    val factory = screen.getDeclaredMethod("clusterMarkerDrawable", android.content.Context::class.java, Bitmap::class.java, java.lang.Long.TYPE)
                    factory.isAccessible = true
                    icon = factory.invoke(null, ctx, source, 64L) as android.graphics.drawable.Drawable
                    setAnchor(anchor("CLUSTER_MARKER_ANCHOR_X"), anchor("CLUSTER_MARKER_ANCHOR_Y"))
                    title = "64 photos"
                    map.overlays.add(this)
                }
                val pt = map.projection.fromPixels((map.width*.24).toInt(),(map.height*.935).toInt())
                marker.position = org.osmdroid.util.GeoPoint(pt.latitude,pt.longitude)
                map.invalidate()
                File(output,name + "_marker.txt").writeText(if(existing==null) "Fixture placed a native osmdroid marker using the production cluster drawable and anchor." else "Fixture positioned a marker from the repository.")
            }
            rule.waitForIdle()
            Thread.sleep(250)
        }
        File(output, "$name.png").outputStream().use { inst.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun periodAndMap() {
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        runBlocking { settings.setOrigin(origin, true) }
        val items = library(true)
        ctx.getSharedPreferences("momento_map",0).edit().putString("viewport","38.0,-96.0,5").commit()
        val ns = runBlocking { repo.mapNamespace() }
        store.disk.deleteMapTilesExcept(ns,"fixture",null)
        val markers = listOf(MapCluster("sample", -64.0, -70.0, 64L, 1L,"fixture"))
        for (tile in MapTileGrid.visible(BoundingBox(90.0,-90.0,180.0,-180.0),3)) {
            store.disk.putMapTile(ns,"fixture",tile.id,markers.filter { MapTileGrid.inside(MapTileGrid.bounds(listOf(tile)),it) },System.currentTimeMillis())
        }
        var glass = ""
        var theme by mutableStateOf(ThemePreference.DARK)
        var period by mutableStateOf(TimelinePeriod.DAY)
        var dest by mutableStateOf(Destination.TIMELINE)
        initializeOpenStreetMap(ctx)
        ctx.getSharedPreferences("map-location",0).edit().putBoolean("requested",true).commit()
        rule.setContent {
            MomentoTheme(theme) {
                glass = LocalMomentoGlassState.current.mode.toString()
                val backdrop = rememberMomentoBackdrop()
                CompositionLocalProvider(LocalMediaOrigin provides origin, LocalMomentoBackdrop provides backdrop) {
                Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                    Box(Modifier.fillMaxSize().momentoBackdropSource(backdrop)) {
                    if (dest == Destination.TIMELINE) io.github.yzard.momento.feature.media.MediaGrid(items,repo,emptySet(),false,
                        PaddingValues(),null,null,Modifier.fillMaxSize()) {}
                    if (dest == Destination.MAP) NativeMapScreen(repo, null) { _, _ -> }
                    }
                    ShellOverlay(dest, period, "", {period = it}, {}, {})
                }
                }
            }
        }
        for (t in listOf(ThemePreference.DARK, ThemePreference.LIGHT)) {
            rule.runOnIdle { theme = t; dest = Destination.TIMELINE }
            for (p in listOf(TimelinePeriod.DAY, TimelinePeriod.YEAR)) {
                rule.onNodeWithText(p.label).performTouchInput { click() }
                rule.onNode(hasText(p.label) and isSelected()).assertExists()
                rule.waitForIdle()
                Thread.sleep(700)
                shot("android_${t.name.lowercase()}_period_${p.name.lowercase()}")
            }
            rule.runOnIdle { dest = Destination.MAP }
            rule.onNodeWithContentDescription("Locate me").assertIsDisplayed()
            val map = rule.runOnIdle {
                fun search(view: android.view.View): org.osmdroid.views.MapView? {
                    if (view is org.osmdroid.views.MapView) return view
                    if (view is android.view.ViewGroup) for (i in 0 until view.childCount) {
                        search(view.getChildAt(i))?.let { return it }
                    }
                    return null
                }
                requireNotNull(search(rule.activity.window.decorView))
            }
            val cluster = rule.runOnIdle {
                val pt = map.projection.fromPixels((map.width * 0.20).toInt(), (map.height * 0.92).toInt())
                MapCluster("fixture-marker",pt.latitude,pt.longitude,64L,1L,"fixture")
            }
            val zoom = rule.runOnIdle { map.zoomLevelDouble.toInt() }
            for (tile in MapTileGrid.visible(BoundingBox(85.0,-85.0,180.0,-180.0),zoom)) {
                store.disk.putMapTile(ns,"fixture",tile.id,listOf(cluster).filter { MapTileGrid.inside(MapTileGrid.bounds(listOf(tile)),it) },System.currentTimeMillis())
            }
            rule.runOnIdle { map.controller.setCenter(org.osmdroid.util.GeoPoint(map.mapCenter.latitude + 0.04, map.mapCenter.longitude)) }
            Thread.sleep(1700)
            fun mapDetails(): String = rule.runOnIdle {
                val proj = map.projection.toPixels(org.osmdroid.util.GeoPoint(cluster.lat,cluster.lng),null)
                val markers = map.overlays.filterIsInstance<org.osmdroid.views.overlay.Marker>().map { it.title }
                "viewport=" + map.boundingBox + " position=" + proj + " dimensions=" + map.width + "x" + map.height + " markers=" + markers
            }
            File(output,"android_" + t.name.lowercase() + "_map_fixture.txt").writeText(mapDetails())

            if(t == ThemePreference.DARK) {
                rule.onNodeWithText("Location access is turned off.").assertIsDisplayed()
                shot("android_map_locate_denied")
                rule.runOnIdle { dest = Destination.TIMELINE }
                rule.waitForIdle()
                rule.runOnIdle { dest = Destination.MAP }
                rule.onNodeWithContentDescription("Locate me").assertIsDisplayed()
            }
            File(output,"android_glass_mode.txt").writeText(glass)
            Thread.sleep(900)
            shot("android_${t.name.lowercase()}_map_locate")
        }
    }
    @Test fun narrowDay() = changedScreen("wm size 945x2050", "wm size reset", "android_period_day_360dp", false)
    @Test fun landscapeMap() = changedScreen("wm user-rotation lock 1", "wm user-rotation free", "android_map_locate_landscape", true)
    @Test fun threeButtonMap() = changedScreen("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton",
        "cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural", "android_map_locate_3button", true)
    private fun changedScreen(set: String, restore: String, name: String, map: Boolean) {
        shell(set)
        Thread.sleep(1000)
        try {
            initializeOpenStreetMap(ctx)
            runBlocking { settings.setOrigin(origin, true) }
            ctx.getSharedPreferences("map-location",0).edit().putBoolean("requested",true).commit()
            rule.setContent {
                MomentoTheme(ThemePreference.LIGHT) {
                    Box(Modifier.fillMaxSize()) {
                        if (map) NativeMapScreen(repo,null) { _,_ -> }
                        ShellOverlay(if(map) Destination.MAP else Destination.TIMELINE, TimelinePeriod.DAY,"",{},{},{})
                    }
                }
            }
            rule.waitForIdle()
            shot(name)
        } finally { shell(restore) }
    }
    private fun shell(command: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun library(warm: Boolean): List<Media> {
        runBlocking { settings.setOrigin(origin, true) }
        tokens.saveLoginTokens(TokenPair("fixture", "fixture", "Bearer"))
        return (1L..64L).map { id ->
            val ref = MediaAssetRef.thumbnail(origin,id,"fixture")
            val ticket = store.disk.prepare(ref.unitKey(repo.cacheNamespace())!!, id, "fixture", CacheSubject.media)
            val bitmap = Bitmap.createBitmap(120,96,Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(((id*47)%360).toFloat(),0.8f,0.8f)))
            val bytes = ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it); it.toByteArray() }
            for (rep in MediaRep.entries.filter { warm || it != MediaRep.tiny }) store.disk.beginRep(ticket,rep,bytes.size.toLong(),"image/png")!!.apply {
                append(Buffer().write(bytes),0,bytes.size.toLong()); complete()
            }
            store.disk.discardEmpty(ticket)
            Media(id,"sample-$id.png","sample-$id.png",if(id == 33L) "video" else "image",width=120,height=96,createdAt="",assetVersion="fixture")
        }
    }

    @Test fun warmSwipe() = swipe(true)
    @Test fun gridSwipe() = swipe(false)
    private fun swipe(warm: Boolean) {
        val run = if (warm) "warm" else "grid"
        shell("settings put secure immersive_mode_confirmations confirmed")
        for (setting in listOf("window_animation_scale","transition_animation_scale","animator_duration_scale")) {
            shell("settings put global $setting 1")
        }
        val items = library(warm)
        rule.setContent {
            CompositionLocalProvider(LocalMediaOrigin provides origin) {
                MomentoTheme(ThemePreference.DARK) { ViewerScreen(items,30,repo,{},{},{}) }
            }
        }
        rule.waitForIdle()
        val recording = inst.uiAutomation.executeShellCommand("screenrecord --bit-rate 12000000 --time-limit 18 /sdcard/Movies/period-swipe.mp4")
        Thread.sleep(300)
        shot("android_viewer_still")
        for ((step,left) in listOf(true,true,true,false,false,true,false).withIndex()) {
            rule.onRoot().performTouchInput { if(left) swipeLeft() else swipeRight() }
            shot("android_" + run + "_swipe_${step}_change")
            Thread.sleep(210)
            shot("android_" + run + "_swipe_${step}_settle")
        }
        rule.onRoot().performTouchInput { click(center) }
        Thread.sleep(450)
        rule.onRoot().performTouchInput { click(center) }
        Thread.sleep(450)
        shell("pkill -2 screenrecord")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(recording).use { it.readBytes() }
        shell("cp /sdcard/Movies/period-swipe.mp4 " + File(output, "android_viewer_swipe_$run.mp4").path)
        for (setting in listOf("window_animation_scale","transition_animation_scale","animator_duration_scale")) {
            shell("settings put global $setting 0")
        }
    }
}

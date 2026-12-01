package io.github.yzard.momento.feature.map

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MapLocationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun mapKeepsLocateMeWithoutStepZoomButtons() {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val tokens = io.github.yzard.momento.core.data.EncryptedTokenStore(instrumentation.context)
        val settings = io.github.yzard.momento.core.data.SettingsStore(instrumentation.context)
        val client = io.github.yzard.momento.core.network.NetworkClient(tokens,io.github.yzard.momento.core.cache.MediaCacheStore.get(context))
        val repository = io.github.yzard.momento.core.data.MomentoRepository(settings,tokens,client)
        val location = context.getSharedPreferences("map-location",0)
        val requested = location.getBoolean("requested",false)
        try {
            location.edit().putBoolean("requested",true).commit()
            initializeOpenStreetMap(context)
            compose.setContent {
                io.github.yzard.momento.app.designsystem.MomentoTheme(io.github.yzard.momento.core.data.ThemePreference.LIGHT) {
                    NativeMapScreen(repository,null) { _,_ -> }
                }
            }
            compose.onNodeWithText("Locate me").assertIsDisplayed()
            compose.onNodeWithContentDescription("Zoom in").assertDoesNotExist()
            compose.onNodeWithContentDescription("Zoom out").assertDoesNotExist()
        } finally { location.edit().putBoolean("requested",requested).commit() }
    }
    @Test fun deniedPermissionLeavesMapVisibleWithoutALocationMarker() {
        lateinit var map: MapView
        compose.setContent {
            val context = LocalContext.current
            map = remember { MapView(context).apply { setUseDataConnection(false) } }
            AndroidView(factory = { map })
            LocationFixOverlay(map, remember { mutableStateOf(false) }, CurrentLocationSource { error("Location access is denied") }, false, 0)
        }
        compose.runOnIdle {
            assertTrue(map.isShown)
            assertFalse(map.overlays.any { it is Marker })
        }
    }
}

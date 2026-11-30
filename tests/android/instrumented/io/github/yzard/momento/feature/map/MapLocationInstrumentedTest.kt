package io.github.yzard.momento.feature.map

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MapLocationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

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

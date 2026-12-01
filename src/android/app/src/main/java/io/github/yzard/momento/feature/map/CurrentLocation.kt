package io.github.yzard.momento.feature.map

import io.github.yzard.momento.app.designsystem.MomentoFloatingIconButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.designsystem.MomentoFloatingStatus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.coroutines.resume

internal data class DeviceFix(val latitude: Double, val longitude: Double, val accuracy: Double)
internal fun interface CurrentLocationSource { suspend fun fix(): DeviceFix? }
internal suspend fun currentFix(source: CurrentLocationSource, granted: Boolean): DeviceFix? =
    if (granted) source.fix() else null

internal fun centerOnFix(fix: DeviceFix?, moved: Boolean): Boolean = fix != null && !moved
private fun Location.deviceFix() = DeviceFix(latitude, longitude, accuracy.toDouble().coerceAtLeast(0.0))

private class DeviceLocation(private val context:Context): CurrentLocationSource {
    @SuppressLint("MissingPermission")
    override suspend fun fix(): DeviceFix? {
        val manager=context.getSystemService(LocationManager::class.java) ?: return null
        val providers=try { manager.getProviders(true) } catch (_: SecurityException) { return null }
        val recent=providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos in 0..120_000_000_000L }
            .maxByOrNull { it.elapsedRealtimeNanos }
        if(recent!=null)return recent.deviceFix()
        val provider=listOf(LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER).firstOrNull { it in providers } ?: return null
        return withTimeoutOrNull(10_000){
            suspendCancellableCoroutine { continuation ->
                val signal=CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(manager,provider,signal,ContextCompat.getMainExecutor(context)){
                        if(continuation.isActive)continuation.resume(it?.deviceFix())
                    }
                } catch(_:SecurityException){if(continuation.isActive)continuation.resume(null)} catch (_:IllegalArgumentException){if(continuation.isActive)continuation.resume(null)}
            }
        }
    }
}

private var shownDenied=false

@Composable
internal fun CurrentLocation(map: MapView, moved:MutableState<Boolean>) {
    val context=LocalContext.current
    val source=remember(context){DeviceLocation(context)}
    val permissions=arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION)
    val preferences=remember(context){context.getSharedPreferences("map-location",Context.MODE_PRIVATE)}
    var request by remember {mutableIntStateOf(0)}
    var granted by remember { mutableStateOf(permissions.any{ContextCompat.checkSelfPermission(context,it)==PackageManager.PERMISSION_GRANTED}) }
    var hint by remember {mutableStateOf(false)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        granted=it.values.any { value->value }
        if(!granted&&!shownDenied){hint=true;shownDenied=true}
    }
    LaunchedEffect(request){
        if(!granted && !preferences.getBoolean("requested",false)){
            preferences.edit().putBoolean("requested",true).apply()
            launcher.launch(permissions)
        }else if(!granted&&!shownDenied){shownDenied=true;hint=true}
    }
    LocationFixOverlay(map, moved, source, granted, request)
    LocateControls(hint) { moved.value = false; request++ }
}

@Composable
internal fun LocateControls(hint: Boolean, onLocate: () -> Unit) {
    if (hint) MomentoFloatingStatus("Location access is turned off.")
    MomentoFloatingIconButton(MomentoFloatingSize.LARGE, Icons.Outlined.MyLocation, "Locate me", onLocate, Modifier.testTag("map-locate-button"))
}

@Composable
internal fun LocationFixOverlay(map: MapView, moved: MutableState<Boolean>, source: CurrentLocationSource, granted: Boolean, request: Int) {
    var location by remember { mutableStateOf<Pair<Int, DeviceFix>?>(null) }
    LaunchedEffect(granted, request) { location = null; location = currentFix(source, granted)?.let { request to it } }
    DisposableEffect(location,map){
        val fix=location?.second
        val marker=fix?.let {
            Marker(map).apply {
                position=GeoPoint(it.latitude,it.longitude)
                setAnchor(Marker.ANCHOR_CENTER,Marker.ANCHOR_CENTER)
                icon=GradientDrawable().apply {
                    shape=GradientDrawable.OVAL
                    setColor(Color.rgb(36,128,230))
                    setStroke(2,Color.WHITE)
                    setSize(22,22)
                }
                setOnMarkerClickListener { _,_->false }
                infoWindow=null
            }
        }
        val accuracy=if(marker!=null && fix!=null)Polygon(map).apply {
            points=Polygon.pointsAsCircle(marker.position,fix.accuracy.toDouble())
            fillPaint.color=0x333080ff
            outlinePaint.color=0x773080ff
            infoWindow=null
        } else null
        if(marker!=null){
            if(accuracy!=null)map.overlays.add(0,accuracy)
            map.overlays.add(marker)
            if(centerOnFix(fix,moved.value)){map.controller.setZoom(maxOf(12.0,map.zoomLevelDouble));map.controller.setCenter(marker.position)}
            map.invalidate()
        }
        onDispose { map.overlays.remove(marker);map.overlays.remove(accuracy);map.invalidate() }
    }
}

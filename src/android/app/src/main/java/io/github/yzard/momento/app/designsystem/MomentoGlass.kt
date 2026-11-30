package io.github.yzard.momento.app.designsystem

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

class MomentoBackdrop internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var sourcePositionInWindow by mutableStateOf(Offset.Zero)
    internal var hasRecorded by mutableStateOf(false)
}

val LocalMomentoGlassEnabled = staticCompositionLocalOf { false }
val LocalMomentoBackdrop = staticCompositionLocalOf<MomentoBackdrop?> { null }

internal fun isMomentoGlassAvailable(
    sdkInt: Int,
    powerSaveMode: Boolean,
    animatorDurationScale: Float,
): Boolean = sdkInt >= Build.VERSION_CODES.S && !powerSaveMode && animatorDurationScale > 0f

internal fun currentAnimatorDurationScale(context: Context): Float =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

@Composable
internal fun rememberMomentoGlassEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val powerSaveMode = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        val animatorScale = currentAnimatorDurationScale(context)
        isMomentoGlassAvailable(
            sdkInt = Build.VERSION.SDK_INT,
            powerSaveMode = powerSaveMode,
            animatorDurationScale = animatorScale,
        )
    }
}

@Composable
fun rememberMomentoBackdrop(): MomentoBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MomentoBackdrop(layer) }
}

@Composable
fun Modifier.momentoBackdropSource(backdrop: MomentoBackdrop?): Modifier {
    if (backdrop == null || !LocalMomentoGlassEnabled.current) return this
    return this
        .onGloballyPositioned { coordinates ->
            backdrop.sourcePositionInWindow = coordinates.positionInWindow()
        }
        .drawWithContent {
            val width = size.width.roundToInt()
            val height = size.height.roundToInt()
            if (width > 0 && height > 0) {
                backdrop.layer.record(IntSize(width, height)) {
                    this@drawWithContent.drawContent()
                }
                backdrop.hasRecorded = true
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }
}

@Composable
fun MomentoGlassSurface(
    modifier: Modifier,
    shape: Shape = CircleShape,
    containerColor: Color? = null,
    blurRadius: Dp = momentoGlassBlurRadius,
    backdrop: MomentoBackdrop? = LocalMomentoBackdrop.current,
    content: @Composable () -> Unit,
) {
    val glassEnabled = LocalMomentoGlassEnabled.current
    val colors = momentoFloatingControlColors()
    val useRealGlass = glassEnabled && backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    if (!useRealGlass) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor ?: colors.container,
            contentColor = colors.content,
            border = BorderStroke(1.dp, colors.outline),
            shadowElevation = momentoFloatingElevation,
            tonalElevation = 0.dp,
            content = content,
        )
        return
    }

    val activeBackdrop = requireNotNull(backdrop)
    val surfaceLayer = rememberGraphicsLayer()
    var surfacePositionInWindow by remember { mutableStateOf(Offset.Zero) }
    val fillColor = containerColor ?: colors.glassContainer

    Surface(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                surfacePositionInWindow = coordinates.positionInWindow()
            },
        shape = shape,
        color = Color.Transparent,
        contentColor = colors.content,
        border = BorderStroke(1.dp, colors.outline),
        shadowElevation = momentoFloatingElevation,
        tonalElevation = 0.dp,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .clip(shape)
                .drawWithContent {
                    val width = size.width.roundToInt()
                    val height = size.height.roundToInt()
                    if (activeBackdrop.hasRecorded && width > 0 && height > 0) {
                        val blurPx = blurRadius.toPx()
                        surfaceLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                        val dx = activeBackdrop.sourcePositionInWindow.x - surfacePositionInWindow.x
                        val dy = activeBackdrop.sourcePositionInWindow.y - surfacePositionInWindow.y
                        surfaceLayer.record(IntSize(width, height)) {
                            translate(left = dx, top = dy) {
                                drawLayer(activeBackdrop.layer)
                            }
                        }
                        drawLayer(surfaceLayer)
                    }
                    drawRect(fillColor)
                    drawContent()
                },
        ) {
            content()
        }
    }
}

package io.github.yzard.momento.app.designsystem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.function.Consumer
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class MomentoGlassMode { BLUR, TINT, SOLID }
enum class MomentoGlassMaterial { CHROME, THICK }
enum class MomentoGlassEdge { OUTLINE, BOTTOM_HAIRLINE }
enum class MomentoScrimEdge { TOP, BOTTOM }

data class MomentoGlassState(
    val mode: MomentoGlassMode,
    val crossWindowBlur: Boolean,
)

class MomentoBackdrop internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var sourcePositionInWindow by mutableStateOf(Offset.Zero)
    internal var hasRecorded by mutableStateOf(false)
    private var recordCount = 0
    internal var contentVersion by mutableIntStateOf(0)

    internal fun markRecorded() {
        hasRecorded = true
        recordCount += 1
        contentVersion = recordCount
    }
}

val LocalMomentoGlassState = staticCompositionLocalOf {
    MomentoGlassState(MomentoGlassMode.SOLID, crossWindowBlur = false)
}
val LocalMomentoBackdrop = staticCompositionLocalOf<MomentoBackdrop?> { null }
internal val LocalMomentoGlassNesting = staticCompositionLocalOf { false }

internal fun momentoGlassMode(
    sdkInt: Int,
    powerSaveMode: Boolean,
    reduceTransparency: Boolean,
): MomentoGlassMode = when {
    reduceTransparency -> MomentoGlassMode.SOLID
    sdkInt < Build.VERSION_CODES.S || powerSaveMode -> MomentoGlassMode.TINT
    else -> MomentoGlassMode.BLUR
}

internal fun momentoSurfaceMode(mode: MomentoGlassMode, hasBackdrop: Boolean): MomentoGlassMode =
    if (mode == MomentoGlassMode.BLUR && !hasBackdrop) MomentoGlassMode.TINT else mode

internal fun momentoDialogMode(state: MomentoGlassState): MomentoGlassMode =
    if (state.mode == MomentoGlassMode.BLUR && !state.crossWindowBlur) MomentoGlassMode.TINT else state.mode

internal fun samsungReduceTransparency(settingValue: Int): Boolean = settingValue == 1
internal const val SAMSUNG_REDUCE_TRANSPARENCY_KEY = "accessibility_reduce_transparency"

private fun readPowerSaveMode(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

private fun readSamsungReduceTransparency(context: Context): Boolean {
    val value = Settings.System.getInt(context.contentResolver, SAMSUNG_REDUCE_TRANSPARENCY_KEY, 0)
    return samsungReduceTransparency(value)
}

private fun readCrossWindowBlurEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    return context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
}

@Composable
internal fun rememberMomentoGlassState(): MomentoGlassState {
    val context = LocalContext.current
    var powerSaveMode by remember(context) { mutableStateOf(readPowerSaveMode(context)) }
    var reduceTransparency by remember(context) { mutableStateOf(readSamsungReduceTransparency(context)) }
    var crossWindowBlurEnabled by remember(context) { mutableStateOf(readCrossWindowBlurEnabled(context)) }

    DisposableEffect(context) {
        powerSaveMode = readPowerSaveMode(context)
        reduceTransparency = readSamsungReduceTransparency(context)
        crossWindowBlurEnabled = readCrossWindowBlurEnabled(context)

        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                powerSaveMode = readPowerSaveMode(context)
            }
        }
        ContextCompat.registerReceiver(
            context,
            powerSaveReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val transparencyObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceTransparency = readSamsungReduceTransparency(context)
            }
        }
        val transparencyUri = Settings.System.getUriFor(SAMSUNG_REDUCE_TRANSPARENCY_KEY)
        context.contentResolver.registerContentObserver(transparencyUri, false, transparencyObserver)

        val windowManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(WindowManager::class.java)
        } else {
            null
        }
        val blurListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager != null) {
            Consumer<Boolean> { enabled -> crossWindowBlurEnabled = enabled }.also { listener ->
                windowManager.addCrossWindowBlurEnabledListener(
                    ContextCompat.getMainExecutor(context),
                    listener,
                )
            }
        } else {
            null
        }

        onDispose {
            context.unregisterReceiver(powerSaveReceiver)
            context.contentResolver.unregisterContentObserver(transparencyObserver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager != null && blurListener != null) {
                windowManager.removeCrossWindowBlurEnabledListener(blurListener)
            }
        }
    }

    val mode = momentoGlassMode(
        sdkInt = Build.VERSION.SDK_INT,
        powerSaveMode = powerSaveMode,
        reduceTransparency = reduceTransparency,
    )
    return MomentoGlassState(
        mode = mode,
        crossWindowBlur = mode == MomentoGlassMode.BLUR && crossWindowBlurEnabled,
    )
}

@Composable
fun rememberMomentoBackdrop(): MomentoBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MomentoBackdrop(layer) }
}

/**
 * Records this composable's display list into [backdrop] so sibling [MomentoGlassSurface] overlays
 * can sample and blur it.
 *
 * Placement rules:
 * - The source must be a sibling *under* its glass surfaces, never an ancestor of them.
 * - Place `.background(...)` **after** `.momentoBackdropSource(...)` in the modifier chain so the
 *   recorded layer is opaque and transparent gaps do not blur into halos.
 */
@Composable
fun Modifier.momentoBackdropSource(backdrop: MomentoBackdrop?): Modifier {
    if (backdrop == null || LocalMomentoGlassState.current.mode != MomentoGlassMode.BLUR) return this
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
                backdrop.markRecorded()
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun blurSaturateEffect(radiusPx: Float): RenderEffect {
    val saturationMatrix = ColorMatrix().apply { setSaturation(momentoGlassSaturation) }
    return AndroidRenderEffect.createChainEffect(
        AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(saturationMatrix)),
        AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP),
    ).asComposeRenderEffect()
}

private fun DrawScope.drawGlassHighlight(
    shape: Shape,
    edge: MomentoGlassEdge,
    highlightColor: Color,
) {
    val startX: Float
    val endX: Float
    if (edge == MomentoGlassEdge.BOTTOM_HAIRLINE || shape !is CornerBasedShape) {
        startX = 0f
        endX = size.width
    } else {
        val leftInset = shape.topStart.toPx(size, this).coerceAtMost(size.width / 2f)
        val rightInset = shape.topEnd.toPx(size, this).coerceAtMost(size.width / 2f)
        startX = leftInset
        endX = (size.width - rightInset).coerceAtLeast(startX)
    }
    if (endX <= startX) return
    val y = if (edge == MomentoGlassEdge.OUTLINE) 1.dp.toPx() + 0.5f else 0.5f
    drawLine(
        color = highlightColor,
        start = Offset(startX, y),
        end = Offset(endX, y),
        strokeWidth = 1f,
    )
}

private fun DrawScope.drawBottomHairline(separatorColor: Color) {
    val y = size.height - 0.5f
    drawLine(
        color = separatorColor,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 1f,
    )
}

@Composable
fun ProvideMomentoGlassContent(content: @Composable () -> Unit) {
    val colors = momentoFloatingControlColors()
    val baseScheme = MaterialTheme.colorScheme
    val glassScheme = remember(baseScheme, colors) {
        baseScheme.copy(
            surface = Color.Transparent,
            surfaceVariant = Color.Transparent,
            surfaceContainerLowest = Color.Transparent,
            surfaceContainerLow = Color.Transparent,
            surfaceContainer = Color.Transparent,
            surfaceContainerHigh = Color.Transparent,
            surfaceContainerHighest = Color.Transparent,
            onSurface = colors.content,
            onBackground = colors.content,
            onSurfaceVariant = colors.secondaryContent,
        )
    }
    MaterialTheme(colorScheme = glassScheme) {
        CompositionLocalProvider(
            LocalContentColor provides colors.content,
            LocalMomentoGlassNesting provides true,
            content = content,
        )
    }
}

@Composable
fun MomentoGlassSurface(
    modifier: Modifier,
    shape: Shape,
    material: MomentoGlassMaterial,
    fillOverride: Color?,
    edge: MomentoGlassEdge,
    elevated: Boolean,
    backdrop: MomentoBackdrop?,
    content: @Composable () -> Unit,
) {
    val colors = momentoFloatingControlColors()
    if (LocalMomentoGlassNesting.current) {
        val nestedModifier = modifier
            .clip(shape)
            .then(if (fillOverride != null) Modifier.background(fillOverride, shape) else Modifier)
            .then(if (edge == MomentoGlassEdge.OUTLINE) Modifier.border(1.dp, colors.outline, shape) else Modifier)
        Box(modifier = nestedModifier, propagateMinConstraints = true) {
            ProvideMomentoGlassContent(content)
        }
        return
    }

    val state = LocalMomentoGlassState.current
    val effectiveMode = momentoSurfaceMode(state.mode, backdrop != null)
    val shadowElevation = if (elevated) momentoFloatingElevation else 0.dp
    val border = if (edge == MomentoGlassEdge.OUTLINE) BorderStroke(1.dp, colors.outline) else null

    if (effectiveMode == MomentoGlassMode.SOLID) {
        val fill = fillOverride ?: momentoGlassFill(colors, MomentoGlassMode.SOLID, material)
        Surface(
            modifier = modifier,
            shape = shape,
            color = fill,
            contentColor = colors.content,
            border = border,
            shadowElevation = shadowElevation,
            tonalElevation = 0.dp,
        ) {
            Box(
                modifier = if (edge == MomentoGlassEdge.BOTTOM_HAIRLINE) {
                    Modifier.drawWithContent {
                        drawBottomHairline(colors.separator)
                        drawContent()
                    }
                } else {
                    Modifier
                },
                propagateMinConstraints = true,
            ) {
                ProvideMomentoGlassContent(content)
            }
        }
        return
    }

    if (effectiveMode == MomentoGlassMode.TINT || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val fill = fillOverride ?: momentoGlassFill(colors, MomentoGlassMode.TINT, material)
        Surface(
            modifier = modifier,
            shape = shape,
            color = fill,
            contentColor = colors.content,
            border = border,
            shadowElevation = shadowElevation,
            tonalElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier
                    .clip(shape)
                    .drawWithContent {
                        drawGlassHighlight(shape, edge, colors.highlight)
                        if (edge == MomentoGlassEdge.BOTTOM_HAIRLINE) {
                            drawBottomHairline(colors.separator)
                        }
                        drawContent()
                    },
                propagateMinConstraints = true,
            ) {
                ProvideMomentoGlassContent(content)
            }
        }
        return
    }

    val activeBackdrop = requireNotNull(backdrop)
    val surfaceLayer = rememberGraphicsLayer()
    val density = LocalDensity.current
    val blurRadius = if (material == MomentoGlassMaterial.THICK) momentoThickGlassBlurRadius else momentoGlassBlurRadius
    val blurPx = with(density) { blurRadius.toPx() }.coerceAtLeast(1f)
    val renderEffect = remember(blurPx) { blurSaturateEffect(blurPx) }
    SideEffect {
        surfaceLayer.renderEffect = renderEffect
    }
    var surfacePositionInWindow by remember { mutableStateOf(Offset.Zero) }
    val fill = fillOverride ?: momentoGlassFill(colors, MomentoGlassMode.BLUR, material)
    val firstFrameFill = fillOverride ?: momentoGlassFill(colors, MomentoGlassMode.TINT, material)

    Surface(
        modifier = modifier.onGloballyPositioned { coordinates ->
            surfacePositionInWindow = coordinates.positionInWindow()
        },
        shape = shape,
        color = Color.Transparent,
        contentColor = colors.content,
        border = border,
        shadowElevation = shadowElevation,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .drawWithContent {
                    val version = activeBackdrop.contentVersion
                    val width = size.width.roundToInt()
                    val height = size.height.roundToInt()
                    if (version >= 0 && activeBackdrop.hasRecorded && width > 0 && height > 0) {
                        val pad = ceil(blurPx).toInt()
                        val padF = pad.toFloat()
                        val dx = activeBackdrop.sourcePositionInWindow.x - surfacePositionInWindow.x
                        val dy = activeBackdrop.sourcePositionInWindow.y - surfacePositionInWindow.y
                        surfaceLayer.record(IntSize(width + 2 * pad, height + 2 * pad)) {
                            translate(left = dx + padF, top = dy + padF) {
                                drawLayer(activeBackdrop.layer)
                            }
                        }
                        translate(left = -padF, top = -padF) {
                            drawLayer(surfaceLayer)
                        }
                        drawRect(fill)
                    } else {
                        drawRect(firstFrameFill)
                    }
                    drawGlassHighlight(shape, edge, colors.highlight)
                    if (edge == MomentoGlassEdge.BOTTOM_HAIRLINE) {
                        drawBottomHairline(colors.separator)
                    }
                    drawContent()
                },
            propagateMinConstraints = true,
        ) {
            ProvideMomentoGlassContent(content)
        }
    }
}

@Composable
fun MomentoGlassBar(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    MomentoGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RectangleShape,
        material = MomentoGlassMaterial.CHROME,
        fillOverride = null,
        edge = MomentoGlassEdge.BOTTOM_HAIRLINE,
        elevated = false,
        backdrop = LocalMomentoBackdrop.current,
    ) {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            content()
        }
    }
}

@Composable
fun MomentoEdgeScrim(
    edge: MomentoScrimEdge,
    height: Dp,
    color: Color,
    modifier: Modifier,
) {
    if (LocalMomentoGlassState.current.mode != MomentoGlassMode.TINT) return
    val colors = when (edge) {
        MomentoScrimEdge.TOP -> listOf(color, Color.Transparent)
        MomentoScrimEdge.BOTTOM -> listOf(Color.Transparent, color)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(colors)),
    )
}

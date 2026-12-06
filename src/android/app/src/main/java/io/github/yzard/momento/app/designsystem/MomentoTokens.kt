package io.github.yzard.momento.app.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val momentoMediaScrim = Color.Black.copy(alpha = 0.55f)

enum class MomentoFloatingSize(val height: Dp, val touch: Dp, val icon: Dp) {
    REGULAR(48.dp, 48.dp, 22.dp),
    LARGE(52.dp, 52.dp, 24.dp),
    COMPACT(40.dp, 48.dp, 20.dp),
}

data class FloatingGlassColors(
    val solid: Color,
    val glass: Color,
    val tint: Color,
    val content: Color,
    val secondaryContent: Color,
    val pressed: Color,
    val selected: Color,
    val highlight: Color,
)

private val floatingFill = Color(0xFF292929)
val momentoFloatingGlassColors = FloatingGlassColors(
    solid = Color(0xFF212121),
    glass = floatingFill.copy(alpha = 0.80f),
    tint = floatingFill.copy(alpha = 0.88f),
    content = Color.White,
    secondaryContent = Color.White.copy(alpha = 0.85f),
    pressed = Color.White.copy(alpha = 0.14f),
    selected = Color.White.copy(alpha = 0.22f),
    highlight = Color.White.copy(alpha = 0.16f),
)
val momentoFloatingEdgeInset = 16.dp
val momentoFloatingGroupPadding = 4.dp
val momentoFloatingSegmentPadding = 0.dp
val momentoFloatingBottomSideClearance get() = momentoFloatingEdgeInset + MomentoFloatingSize.LARGE.height + momentoFloatingControlGap
val momentoFloatingInset = 8.dp
val momentoFloatingControlGap = 8.dp
val momentoViewerEdgeInset = 24.dp
val momentoFloatingLabel get() = momentoTypography.labelLarge.copy(fontSize = 15.sp, lineHeight = 20.sp)

val momentoSmallRadius = 10.dp
val momentoMediumRadius = 14.dp
val momentoLargeRadius = 20.dp
val momentoExtraLargeRadius = 28.dp

val momentoNavigationRailWidth = 80.dp
val momentoNavigationPaneWidth = 280.dp

// Match the Material3 DrawerState open and close animation.
fun <T> momentoNavigationPaneTween(): TweenSpec<T> = tween(durationMillis = 256, easing = FastOutSlowInEasing)

const val momentoBareTitleShadowAlphaLight = 0.90f
const val momentoBareTitleShadowAlphaDark = 0.70f
val momentoBareTitleShadowBlur = 6.dp
val momentoBareTitleShadowOffsetLight = DpOffset(0.dp, 0.dp)
val momentoBareTitleShadowOffsetDark = DpOffset(0.dp, 1.dp)

@Composable
fun momentoBareTitleShadow(): Shadow = momentoBareTitleShadow(LocalMomentoDarkTheme.current, LocalDensity.current)

internal fun momentoBareTitleShadow(dark: Boolean, density: Density): Shadow = with(density) {
    val offset = if (dark) momentoBareTitleShadowOffsetDark else momentoBareTitleShadowOffsetLight
    Shadow(
        color = if (dark) Color.Black.copy(alpha = momentoBareTitleShadowAlphaDark)
            else Color.White.copy(alpha = momentoBareTitleShadowAlphaLight),
        offset = Offset(offset.x.toPx(), offset.y.toPx()),
        blurRadius = momentoBareTitleShadowBlur.toPx(),
    )
}

val momentoGridGap = 2.dp
val momentoGlassBlurRadius = 24.dp
val momentoThickGlassBlurRadius = 40.dp
const val momentoGlassSaturation = 1.8f
const val momentoModalScrimAlphaLight = 0.32f
const val momentoModalScrimAlphaDark = 0.55f
const val momentoAuthArtworkAlphaLight = 0.50f
const val momentoAuthArtworkAlphaDark = 0.35f

val momentoStandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
const val momentoQuickDurationMillis = 200

fun <T> momentoQuickTween(): TweenSpec<T> = tween(
    durationMillis = momentoQuickDurationMillis,
    easing = momentoStandardEasing,
)

internal val momentoTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = (-0.75f).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.56f).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.37f).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.30f).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.20f).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.14f).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.10f).sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.14f).sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.11f.sp,
    ),
)

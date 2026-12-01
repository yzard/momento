package io.github.yzard.momento.app.designsystem

import androidx.compose.ui.graphics.Brush
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
fun MomentoFloatingGlassSurface(size: MomentoFloatingSize, modifier: Modifier, content: @Composable () -> Unit) {
    val colors = momentoFloatingGlassColors
    val backdrop = LocalMomentoBackdrop.current
    val mode = momentoSurfaceMode(LocalMomentoGlassState.current.mode, backdrop != null, Build.VERSION.SDK_INT)
    Box(modifier.heightIn(min = size.height).clip(CircleShape), contentAlignment = Alignment.Center) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && mode == MomentoGlassMode.BLUR && backdrop != null) {
            BlurredGlassBackdrop(backdrop, MomentoGlassMaterial.CHROME, colors.glass, colors.tint, Modifier.matchParentSize())
        } else {
            Box(Modifier.matchParentSize().background(if (mode == MomentoGlassMode.SOLID) colors.solid else colors.tint))
        }
        if (mode != MomentoGlassMode.SOLID) {
            Box(Modifier.matchParentSize().drawBehind {
                drawRect(Brush.verticalGradient(listOf(colors.highlight, Color.Transparent), endY = 1.dp.toPx()))
            })
        }
        ProvideMomentoGlassContent(colors.content, colors.secondaryContent, content)
    }
}

@Composable
private fun Modifier.floatingAction(enabled: Boolean, onClick: () -> Unit, selected: Boolean? = null): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val overlay = when {
        pressed -> momentoFloatingGlassColors.pressed
        selected == true -> momentoFloatingGlassColors.selected
        else -> Color.Transparent
    }
    val action = if (selected == null) {
        Modifier.clickable(source, null, enabled, role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected, source, null, enabled, Role.RadioButton, onClick)
    }
    return clip(CircleShape).background(overlay).then(action)
}

@Composable
fun MomentoFloatingIconButton(size: MomentoFloatingSize, icon: ImageVector, contentDescription: String,
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(modifier.size(size.touch), contentAlignment = Alignment.Center) {
        MomentoFloatingGlassSurface(size, Modifier.size(size.height)) {
            Box(Modifier.fillMaxSize().floatingAction(enabled, onClick), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription, Modifier.size(size.icon).alpha(if (enabled) 1f else 0.4f))
            }
        }
    }
}

@Composable
fun MomentoFloatingTextButton(size: MomentoFloatingSize, label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    MomentoFloatingGlassSurface(size, modifier) {
        MomentoFloatingGroupTextSlot(label, onClick, size = size, icon = icon, enabled = enabled)
    }
}

@Composable
fun MomentoFloatingGroup(size: MomentoFloatingSize, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    FloatingGroupRow(size, momentoFloatingGroupPadding, modifier, content)
}

@Composable
fun MomentoFloatingSegmentedGroup(size: MomentoFloatingSize, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    FloatingGroupRow(size, momentoFloatingSegmentPadding, modifier.selectableGroup(), content)
}

@Composable
fun BoxScope.MomentoFloatingBottomCorner(alignment: Alignment, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    require(alignment == Alignment.BottomStart || alignment == Alignment.BottomEnd)
    Column(
        modifier = modifier.align(alignment).windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = momentoFloatingEdgeInset, vertical = momentoFloatingInset),
        horizontalAlignment = if (alignment == Alignment.BottomStart) Alignment.Start else Alignment.End,
        verticalArrangement = Arrangement.spacedBy(momentoFloatingControlGap, Alignment.Bottom),
        content = content,
    )
}

@Composable
private fun FloatingGroupRow(size: MomentoFloatingSize, padding: Dp, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    MomentoFloatingGlassSurface(size, modifier.semantics { isTraversalGroup = true }) {
        Row(Modifier.padding(horizontal = padding), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun MomentoFloatingGroupIconSlot(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val size = MomentoFloatingSize.LARGE
    Box(Modifier.size(size.height).floatingAction(enabled, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size.icon).alpha(if (enabled) 1f else 0.4f))
    }
}

@Composable
fun MomentoFloatingGroupTextSlot(label: String, onClick: () -> Unit, size: MomentoFloatingSize,
    enabled: Boolean = true, selected: Boolean? = null, icon: ImageVector? = null) {
    val slot = if (selected == null) Modifier.padding(horizontal = 16.dp) else Modifier.widthIn(min = size.height)
    Row(Modifier.heightIn(min = size.height).floatingAction(enabled, onClick, selected).then(slot)
        .alpha(if (enabled) 1f else 0.4f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(size.icon))
            Spacer(Modifier.width(momentoFloatingControlGap))
        }
        Text(label, style = momentoFloatingLabel, maxLines = 1)
    }
}

@Composable
fun MomentoFloatingStatus(text: String) {
    MomentoFloatingGlassSurface(MomentoFloatingSize.REGULAR, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(text, Modifier.padding(horizontal = 16.dp), style = momentoFloatingLabel)
    }
}

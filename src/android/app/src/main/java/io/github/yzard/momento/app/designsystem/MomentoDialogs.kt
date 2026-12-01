package io.github.yzard.momento.app.designsystem

import android.os.Build
import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentoAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    text: @Composable () -> Unit,
    confirmLabel: String,
    confirmDestructive: Boolean,
    confirmEnabled: Boolean,
    confirm: () -> Unit,
    dismissLabel: String?,
    dismissEnabled: Boolean,
    dismiss: () -> Unit,
) {
    val state = LocalMomentoGlassState.current
    val colors = momentoGlassPanelColors()
    val fill = momentoGlassFill(colors, momentoDialogMode(state), MomentoGlassMaterial.THICK)
    BasicAlertDialog(onDismissRequest = onDismissRequest) {
        MomentoDialogWindowBlur()
        Surface(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = RoundedCornerShape(momentoLargeRadius),
            color = fill,
            contentColor = colors.content,
            border = BorderStroke(1.dp, colors.outline),
            tonalElevation = 0.dp,
        ) {
            ProvideMomentoGlassContent(colors.content, colors.secondaryContent) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.content,
                    )
                    CompositionLocalProvider(LocalContentColor provides colors.secondaryContent) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            text()
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        if (dismissLabel != null) {
                            TextButton(
                                onClick = dismiss,
                                enabled = dismissEnabled,
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.content),
                            ) {
                                Text(dismissLabel)
                            }
                        }
                        TextButton(
                            onClick = confirm,
                            enabled = confirmEnabled,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (confirmDestructive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    colors.content
                                },
                            ),
                        ) {
                            Text(confirmLabel)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentoModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = LocalMomentoGlassState.current
    val colors = momentoGlassPanelColors()
    val modalScrimAlpha = if (LocalMomentoDarkTheme.current) {
        momentoModalScrimAlphaDark
    } else {
        momentoModalScrimAlphaLight
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        containerColor = momentoGlassFill(colors, momentoDialogMode(state), MomentoGlassMaterial.THICK),
        contentColor = colors.content,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = modalScrimAlpha),
    ) {
        MomentoDialogWindowBlur()
        ProvideMomentoGlassContent(colors.content, colors.secondaryContent) {
            content()
        }
    }
}

@Composable
fun MomentoDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = LocalMomentoGlassState.current
    val colors = momentoGlassPanelColors()
    val fillMode = if (state.mode == MomentoGlassMode.SOLID) MomentoGlassMode.SOLID else MomentoGlassMode.TINT
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(momentoMediumRadius),
        containerColor = momentoGlassFill(colors, fillMode, MomentoGlassMaterial.THICK),
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        ProvideMomentoGlassContent(colors.content, colors.secondaryContent) {
            content()
        }
    }
}

@Composable
internal fun MomentoDialogWindowBlur() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val state = LocalMomentoGlassState.current
    val view = LocalView.current
    val blurRadiusPx = with(LocalDensity.current) { momentoThickGlassBlurRadius.toPx().roundToInt() }
    val active = state.mode == MomentoGlassMode.BLUR && state.crossWindowBlur
    DisposableEffect(view, active, blurRadiusPx) {
        applyWindowBlurBehind(view, active = active, radiusPx = blurRadiusPx)
        onDispose {
            applyWindowBlurBehind(view, active = false, radiusPx = 0)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun applyWindowBlurBehind(view: View, active: Boolean, radiusPx: Int) {
    val dialogWindow = findDialogWindow(view)
    if (dialogWindow != null) {
        if (active) {
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialogWindow.attributes = dialogWindow.attributes.apply {
                blurBehindRadius = radiusPx
            }
        } else {
            dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            dialogWindow.attributes = dialogWindow.attributes.apply {
                blurBehindRadius = 0
            }
        }
        return
    }
    val rootView = view.rootView
    val windowManager = view.context.getSystemService(WindowManager::class.java) ?: return
    val params = rootView.layoutParams as? WindowManager.LayoutParams ?: return
    if (active) {
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        params.blurBehindRadius = radiusPx
    } else {
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        params.blurBehindRadius = 0
    }
    if (rootView.isAttachedToWindow) {
        windowManager.updateViewLayout(rootView, params)
    }
}

private fun findDialogWindow(view: View): Window? {
    var current: Any? = view
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = when (current) {
            is View -> current.parent
            is ViewParent -> current.parent
            else -> null
        }
    }
    return null
}

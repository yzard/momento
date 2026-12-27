package io.github.yzard.momento.app.designsystem

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class MomentoPageLayout(
    val horizontalPadding: Int,
    val topPadding: Int,
    val bottomPadding: Int,
)

fun momentoPageLayout(
    widthDp: Int,
    statusBarInsetDp: Int,
    navigationBarInsetDp: Int,
    hasBottomControls: Boolean,
    edgeToEdgeContent: Boolean,
): MomentoPageLayout {
    require(widthDp >= 0) { "Page width must not be negative" }
    require(statusBarInsetDp >= 0) { "Status bar inset must not be negative" }
    require(navigationBarInsetDp >= 0) { "Navigation bar inset must not be negative" }

    val horizontalPadding = if (edgeToEdgeContent) {
        0
    } else {
        when {
            widthDp < 600 -> 12
            widthDp < 840 -> 20
            else -> 28
        }
    }
    val bottomControlClearance = if (hasBottomControls) (MomentoFloatingSize.LARGE.height + momentoFloatingInset + momentoFloatingControlGap).value.toInt() else 20
    return MomentoPageLayout(
        horizontalPadding = horizontalPadding,
        topPadding = statusBarInsetDp + 80,
        bottomPadding = navigationBarInsetDp + bottomControlClearance,
    )
}

enum class MomentoPageHeaderStyle { BACKDROP, BARE_TITLE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentoPageScaffold(
    onPullRefresh: (suspend () -> Unit)?,
    title: String,
    subtitle: String?,
    titleAction: MomentoPageTitleAction?,
    backContentDescription: String?,
    onBack: (() -> Unit)?,
    trailingContent: (@Composable RowScope.() -> Unit)?,
    headerStyle: MomentoPageHeaderStyle,
    reserveBottomControls: Boolean,
    edgeToEdgeContent: Boolean,
    bottomContent: (@Composable BoxScope.() -> Unit)?,
    modifier: Modifier,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    require((backContentDescription == null) == (onBack == null)) {
        "Back description and action must either both be present or both be absent"
    }

    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val backdrop = rememberMomentoBackdrop()
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .momentoBackdropSource(backdrop)
                .background(MaterialTheme.colorScheme.background),
        ) {
            val padding = PaddingValues(
                start = adaptivePageHorizontalPadding(edgeToEdgeContent),
                top = statusBarPadding + 80.dp,
                end = adaptivePageHorizontalPadding(edgeToEdgeContent),
                bottom = navigationBarPadding + if (reserveBottomControls || bottomContent != null) MomentoFloatingSize.LARGE.height + momentoFloatingInset + momentoFloatingControlGap else 20.dp,
            )
            if (onPullRefresh == null) {
                content(padding)
            } else {
                var refreshing by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                PullToRefreshBox(
                    modifier = Modifier.fillMaxSize(),
                    isRefreshing = refreshing,
                    onRefresh = {
                        if (!refreshing) {
                            refreshing = true
                            scope.launch {
                                try {
                                    onPullRefresh()
                                } finally {
                                    refreshing = false
                                }
                            }
                        }
                    },
                ) { content(padding) }
            }
        }
        CompositionLocalProvider(LocalMomentoBackdrop provides backdrop) {
            when (headerStyle) {
                MomentoPageHeaderStyle.BACKDROP -> MomentoGlassBar(modifier = Modifier.align(Alignment.TopStart)) {
                    MomentoPageHeader(
                        title = title,
                        subtitle = subtitle,
                        titleAction = titleAction,
                        modifier = Modifier,
                        leadingContent = onBack?.let { backAction ->
                            {
                                MomentoFloatingIconButton(MomentoFloatingSize.REGULAR, Icons.AutoMirrored.Filled.ArrowBack, requireNotNull(backContentDescription), backAction)
                            }
                        },
                        trailingContent = trailingContent,
                    )
                }
                MomentoPageHeaderStyle.BARE_TITLE -> {
                    require(subtitle == null && titleAction == null && onBack == null && trailingContent == null) {
                        "Bare-title page headers support a title only"
                    }
                    Box(Modifier.align(Alignment.TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
                        Row(
                            Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MomentoPageTitle(title, momentoBareTitleShadow(), Modifier.testTag("page-title"))
                        }
                    }
                }
            }
            if (bottomContent != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 12.dp),
                    content = bottomContent,
                )
            }
        }
    }
}

@Composable
private fun adaptivePageHorizontalPadding(edgeToEdgeContent: Boolean): Dp {
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    return momentoPageLayout(
        widthDp = screenWidthDp,
        statusBarInsetDp = 0,
        navigationBarInsetDp = 0,
        hasBottomControls = false,
        edgeToEdgeContent = edgeToEdgeContent,
    ).horizontalPadding.dp
}

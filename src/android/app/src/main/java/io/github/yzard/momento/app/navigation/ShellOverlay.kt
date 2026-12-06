package io.github.yzard.momento.app.navigation

import io.github.yzard.momento.app.designsystem.MomentoFloatingIconButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingGlassSurface
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.designsystem.MomentoFloatingSegmentedGroup
import io.github.yzard.momento.app.designsystem.MomentoFloatingBottomCorner
import io.github.yzard.momento.app.designsystem.MomentoFloatingGroupTextSlot
import io.github.yzard.momento.app.designsystem.momentoFloatingGlassColors
import io.github.yzard.momento.app.designsystem.momentoFloatingEdgeInset
import io.github.yzard.momento.app.designsystem.momentoFloatingInset
import io.github.yzard.momento.app.designsystem.momentoFloatingBottomSideClearance
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import io.github.yzard.momento.feature.timeline.normalizedTimelineSearchQuery

@Composable
internal fun ShellOverlay(
    destination: Destination,
    timelinePeriod: TimelinePeriod,
    searchQuery: String,
    selectTimelinePeriod: (TimelinePeriod) -> Unit,
    openMenu: (() -> Unit)?,
    search: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(searchQuery, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(searchQuery))
    }
    val activeSearch = searchQuery.isNotBlank()
    val selection = io.github.yzard.momento.app.designsystem.LocalSelectionDock.current?.content
    val timeline = destination.isTimelinePage() && selection == null
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val floatingColors = momentoFloatingGlassColors

    fun hideKeyboard() {
        editing = false
        focusManager.clearFocus()
        keyboard?.hide()
    }
    fun dismissEditing() {
        draft = TextFieldValue(searchQuery)
        hideKeyboard()
    }
    fun submitSearch() {
        val query = normalizedTimelineSearchQuery(draft.text)
        search(query)
        draft = TextFieldValue(query)
        hideKeyboard()
    }
    fun clearSearch() {
        search("")
        draft = TextFieldValue("")
        hideKeyboard()
    }

    BackHandler(enabled = timeline && editing) { dismissEditing() }
    LaunchedEffect(editing, timeline) {
        if (editing && timeline) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (timeline && editing) {
            Box(Modifier.fillMaxSize().testTag("dismiss-search-keyboard").clickable { dismissEditing() })
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            if (openMenu != null) {
                MomentoFloatingBottomCorner(Alignment.BottomStart, Modifier) {
                    MomentoFloatingIconButton(
                        size = MomentoFloatingSize.LARGE,
                        modifier = Modifier.testTag("timeline-menu-button"),
                        icon = Icons.Outlined.Menu, contentDescription = "Open navigation menu",
                        onClick = { dismissEditing(); openMenu() },
                    )
                }
            }

            if (selection != null) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = momentoFloatingBottomSideClearance, end = momentoFloatingEdgeInset, bottom = momentoFloatingInset),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.testTag("shell-selection-actions")) { selection() }
                }
            }
            if (timeline && !activeSearch && !editing) {
                TimelinePeriodDock(
                    selected = timelinePeriod,
                    select = selectTimelinePeriod,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = momentoFloatingInset),
                )
            }
            if (timeline && (activeSearch || editing)) {
                MomentoFloatingGlassSurface(MomentoFloatingSize.LARGE,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth().padding(start = momentoFloatingBottomSideClearance, end = momentoFloatingBottomSideClearance, bottom = momentoFloatingInset)
                        .testTag("timeline-search-bar"),
                ) {
                    Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                                .onFocusChanged { if (it.isFocused) editing = true }
                                .semantics { contentDescription = "Search photos" },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = floatingColors.content),
                            cursorBrush = SolidColor(floatingColors.content),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (draft.text.isEmpty()) Text("Search photos", color = floatingColors.secondaryContent)
                                    innerTextField()
                                }
                            },
                        )
                    }
                }
            }
            if (timeline) {
                MomentoFloatingBottomCorner(Alignment.BottomEnd, Modifier) {
                    MomentoFloatingIconButton(
                        size = MomentoFloatingSize.LARGE,
                        icon = if (activeSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = if (activeSearch) "Clear search" else if (editing) "Search" else "Open search",
                        modifier = Modifier.testTag("timeline-search-button"),
                        onClick = {
                            when {
                                activeSearch -> clearSearch()
                                editing -> submitSearch()
                                else -> editing = true
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelinePeriodDock(selected: TimelinePeriod, select: (TimelinePeriod) -> Unit, modifier: Modifier) {
    MomentoFloatingSegmentedGroup(MomentoFloatingSize.LARGE, modifier.testTag("timeline-period-dock")) {
        TimelinePeriod.entries.forEach { period ->
            MomentoFloatingGroupTextSlot(period.label, { select(period) }, MomentoFloatingSize.LARGE, selected = selected == period)
        }
    }
}

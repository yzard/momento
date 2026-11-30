package io.github.yzard.momento.app.designsystem

import android.os.Build
import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class MomentoDialogsInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun alertDialogConfirmAndDismissWorkInEveryGlassMode() {
        var mode by mutableStateOf(MomentoGlassMode.SOLID)
        var visible by mutableStateOf(true)
        var confirms = 0
        var dismisses = 0

        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    if (visible) {
                        MomentoAlertDialog(
                            onDismissRequest = { dismisses += 1; visible = false },
                            title = "Dialog title",
                            text = { Text("Dialog explanation") },
                            confirmLabel = "Confirm",
                            confirmDestructive = false,
                            confirmEnabled = true,
                            confirm = { confirms += 1; visible = false },
                            dismissLabel = "Cancel",
                            dismissEnabled = true,
                            dismiss = { dismisses += 1; visible = false },
                        )
                    }
                }
            }
        }

        for (candidate in MomentoGlassMode.entries) {
            val expectedConfirms = confirms + 1
            val expectedDismisses = dismisses + 1
            rule.runOnUiThread {
                mode = candidate
                visible = true
            }
            rule.onNodeWithText("Dialog title").assertIsDisplayed()
            rule.onNodeWithText("Dialog explanation").assertIsDisplayed()
            rule.onNodeWithText("Confirm").performClick()
            rule.runOnIdle { assertEquals(expectedConfirms, confirms) }

            rule.runOnUiThread { visible = true }
            rule.onNodeWithText("Cancel").performClick()
            rule.runOnIdle { assertEquals(expectedDismisses, dismisses) }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun modalBottomSheetShowsContentInEveryGlassMode() {
        var mode by mutableStateOf(MomentoGlassMode.SOLID)
        var visible by mutableStateOf(true)
        var actionClicks = 0

        rule.setContent {
            MomentoTheme(ThemePreference.DARK) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    if (visible) {
                        MomentoModalBottomSheet(onDismissRequest = { visible = false }) {
                            TextButton(onClick = { actionClicks += 1; visible = false }) {
                                Text("Sheet item")
                            }
                        }
                    }
                }
            }
        }

        for (candidate in MomentoGlassMode.entries) {
            val expected = actionClicks + 1
            rule.runOnUiThread {
                mode = candidate
                visible = true
            }
            rule.onNodeWithText("Sheet item").assertIsDisplayed().performClick()
            rule.runOnIdle { assertEquals(expected, actionClicks) }
        }
    }

    @Test
    fun dropdownMenuShowsAndSelectsItemsInEveryGlassMode() {
        var mode by mutableStateOf(MomentoGlassMode.SOLID)
        var expanded by mutableStateOf(true)
        var selections = 0

        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    Box {
                        MomentoDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Menu item") },
                                onClick = { selections += 1; expanded = false },
                            )
                        }
                    }
                }
            }
        }

        for (candidate in MomentoGlassMode.entries) {
            val expected = selections + 1
            rule.runOnUiThread {
                mode = candidate
                expanded = true
            }
            rule.onNodeWithText("Menu item").assertIsDisplayed().performClick()
            rule.runOnIdle { assertEquals(expected, selections) }
        }
    }

    @Test
    fun dialogWindowBlurBehindMatchesCrossWindowBlurCapabilityInBlurMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val windowManager = context.getSystemService(WindowManager::class.java)
        val crossWindowBlur = windowManager?.isCrossWindowBlurEnabled == true
        var dialogView: View? = null

        rule.setContent {
            MomentoTheme(ThemePreference.DARK) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(
                        mode = MomentoGlassMode.BLUR,
                        crossWindowBlur = crossWindowBlur,
                    ),
                ) {
                    MomentoAlertDialog(
                        onDismissRequest = {},
                        title = "Blur check",
                        text = {
                            dialogView = LocalView.current
                            Text("Checking window flags")
                        },
                        confirmLabel = "OK",
                        confirmDestructive = false,
                        confirmEnabled = true,
                        confirm = {},
                        dismissLabel = null,
                        dismissEnabled = true,
                        dismiss = {},
                    )
                }
            }
        }

        rule.waitForIdle()
        val capturedView = dialogView
        assertNotNull(capturedView)
        val window = findTestDialogWindow(requireNotNull(capturedView))
        val params = window?.attributes
            ?: (capturedView.rootView.layoutParams as? WindowManager.LayoutParams)
        assertNotNull(params)
        val hasBlurBehind = (requireNotNull(params).flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
        assertEquals(crossWindowBlur, hasBlurBehind)
    }

    private fun findTestDialogWindow(view: View): Window? {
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
}

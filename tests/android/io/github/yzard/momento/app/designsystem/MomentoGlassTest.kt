package io.github.yzard.momento.app.designsystem

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentoGlassTest {
    @Test
    fun glassModeFollowsApiLevelPowerSaveAndReduceTransparency() {
        assertEquals(
            MomentoGlassMode.BLUR,
            momentoGlassMode(Build.VERSION_CODES.S, powerSaveMode = false, reduceTransparency = false),
        )
        assertEquals(
            MomentoGlassMode.BLUR,
            momentoGlassMode(35, powerSaveMode = false, reduceTransparency = false),
        )
        assertEquals(
            MomentoGlassMode.TINT,
            momentoGlassMode(Build.VERSION_CODES.R, powerSaveMode = false, reduceTransparency = false),
        )
        assertEquals(
            MomentoGlassMode.TINT,
            momentoGlassMode(Build.VERSION_CODES.O, powerSaveMode = false, reduceTransparency = false),
        )
        assertEquals(
            MomentoGlassMode.TINT,
            momentoGlassMode(Build.VERSION_CODES.S, powerSaveMode = true, reduceTransparency = false),
        )
        assertEquals(
            MomentoGlassMode.SOLID,
            momentoGlassMode(Build.VERSION_CODES.S, powerSaveMode = false, reduceTransparency = true),
        )
        assertEquals(
            MomentoGlassMode.SOLID,
            momentoGlassMode(Build.VERSION_CODES.O, powerSaveMode = true, reduceTransparency = true),
        )
    }

    @Test
    fun surfaceModeFallsBackToTintWhenBlurHasNoBackdrop() {
        assertEquals(MomentoGlassMode.TINT, momentoSurfaceMode(MomentoGlassMode.BLUR, hasBackdrop = false))
        assertEquals(MomentoGlassMode.BLUR, momentoSurfaceMode(MomentoGlassMode.BLUR, hasBackdrop = true))
        assertEquals(MomentoGlassMode.TINT, momentoSurfaceMode(MomentoGlassMode.TINT, hasBackdrop = false))
        assertEquals(MomentoGlassMode.TINT, momentoSurfaceMode(MomentoGlassMode.TINT, hasBackdrop = true))
        assertEquals(MomentoGlassMode.SOLID, momentoSurfaceMode(MomentoGlassMode.SOLID, hasBackdrop = false))
        assertEquals(MomentoGlassMode.SOLID, momentoSurfaceMode(MomentoGlassMode.SOLID, hasBackdrop = true))
    }

    @Test
    fun dialogModeRequiresCrossWindowBlurForBlurFill() {
        assertEquals(
            MomentoGlassMode.TINT,
            momentoDialogMode(MomentoGlassState(MomentoGlassMode.BLUR, crossWindowBlur = false)),
        )
        assertEquals(
            MomentoGlassMode.BLUR,
            momentoDialogMode(MomentoGlassState(MomentoGlassMode.BLUR, crossWindowBlur = true)),
        )
        assertEquals(
            MomentoGlassMode.TINT,
            momentoDialogMode(MomentoGlassState(MomentoGlassMode.TINT, crossWindowBlur = false)),
        )
        assertEquals(
            MomentoGlassMode.SOLID,
            momentoDialogMode(MomentoGlassState(MomentoGlassMode.SOLID, crossWindowBlur = false)),
        )
    }

    @Test
    fun samsungReduceTransparencyOnlyMatchesSettingOne() {
        assertTrue(samsungReduceTransparency(1))
        assertFalse(samsungReduceTransparency(0))
        assertFalse(samsungReduceTransparency(2))
    }
}

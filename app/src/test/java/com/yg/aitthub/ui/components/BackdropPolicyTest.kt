package com.yg.aitthub.ui.components

import com.yg.aitthub.data.model.VisualStyle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropPolicyTest {
    @Test
    fun glassRequiresSupportedAcceleratedRenderer() {
        assertTrue(canUseBackdropBlur(VisualStyle.GLASS, false, 32, true))
        assertTrue(canUseBackdropBlur(VisualStyle.GLASS, false, 36, true))
        assertFalse(canUseBackdropBlur(VisualStyle.GLASS, false, 36, false))
    }

    @Test
    fun unsupportedAndKnownProblematicAndroidVersionsUseFallback() {
        (26..31).forEach { sdk ->
            assertFalse("API $sdk must use the scrim fallback", canUseBackdropBlur(VisualStyle.GLASS, false, sdk, true))
        }
    }

    @Test
    fun lowPowerDisablesCaptureAndBlurEvenOnRecentDevices() {
        assertFalse(canUseBackdropBlur(VisualStyle.GLASS, true, 36, true))
    }

    @Test
    fun neumorphismNeverCapturesGlassBackdrop() {
        assertFalse(canUseBackdropBlur(VisualStyle.NEUMORPHISM, false, 36, true))
        assertFalse(canUseBackdropBlur(VisualStyle.NEUMORPHISM, true, 36, true))
    }
}

package com.mitchellmarx.stereoscopic.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StereoGlRemapTest {

    @Test
    void widensScissorOnlyInFullSbsScratchGuiDraw() {
        assertTrue(StereoGlRemap.shouldWidenScissor(true, true, StereoMode.SBS_FULL));
        assertFalse(StereoGlRemap.shouldWidenScissor(true, true, StereoMode.SBS_HALF));
        assertFalse(StereoGlRemap.shouldWidenScissor(true, true, StereoMode.OFF));
        assertFalse(StereoGlRemap.shouldWidenScissor(true, true, null));
        assertFalse(StereoGlRemap.shouldWidenScissor(true, false, StereoMode.SBS_FULL));
        assertFalse(StereoGlRemap.shouldWidenScissor(false, true, StereoMode.SBS_FULL));
    }

    @Test
    void remapsOnlyFullScreenViewportDuringWorldPass() {
        assertTrue(StereoGlRemap.shouldRemapViewport(true, true, 0, 0, 3840, 1052, 3840, 1052, 1920, 1052));
        // Already eye-sized: leave alone.
        assertFalse(StereoGlRemap.shouldRemapViewport(true, true, 1920, 0, 1920, 1052, 3840, 1052, 1920, 1052));
        // Offscreen target, e.g. a shadow map.
        assertFalse(StereoGlRemap.shouldRemapViewport(true, true, 0, 0, 2048, 2048, 3840, 1052, 1920, 1052));
        // Outside a world pass, or disabled, or eye viewport not primed.
        assertFalse(StereoGlRemap.shouldRemapViewport(true, false, 0, 0, 3840, 1052, 3840, 1052, 1920, 1052));
        assertFalse(StereoGlRemap.shouldRemapViewport(false, true, 0, 0, 3840, 1052, 3840, 1052, 1920, 1052));
        assertFalse(StereoGlRemap.shouldRemapViewport(true, true, 0, 0, 3840, 1052, 3840, 1052, 0, 0));
    }
}

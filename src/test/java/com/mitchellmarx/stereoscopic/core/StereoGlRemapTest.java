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
}

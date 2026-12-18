package com.mitchellmarx.stereoscopic.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StereoDisplayTest {

    @Test
    void onlySbsFullUsesTheEyeSizedDisplay() {
        assertTrue(StereoDisplay.wantsLogical(StereoMode.SBS_FULL));
        assertFalse(StereoDisplay.wantsLogical(StereoMode.SBS_HALF));
        assertFalse(StereoDisplay.wantsLogical(StereoMode.OFF));
        assertFalse(StereoDisplay.wantsLogical(null));
    }

    @Test
    void eyeIsHalfTheWindowAndNeverZero() {
        assertEquals(1920, StereoDisplay.eyeWidth(3840));
        assertEquals(960, StereoDisplay.eyeWidth(1921));
        assertEquals(1, StereoDisplay.eyeWidth(1));
        assertEquals(1, StereoDisplay.eyeWidth(0));
    }

    @Test
    void notLogicalUntilSynced() {
        assertFalse(StereoDisplay.isLogical());
        assertFalse(StereoDisplay.isLogicalMode());
    }
}

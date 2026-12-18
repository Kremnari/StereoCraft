package com.mitchellmarx.stereoscopic.cursor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StereoMouseTest {

    @AfterEach
    void reset() {
        StereoMouse.clearLogicalDisplay();
    }

    @Test
    void passThroughWithoutLogicalDisplay() {
        assertEquals(3000, StereoMouse.toLogicalX(3000));
        assertEquals(700, StereoMouse.toLogicalY(700));
        assertEquals(3000, StereoMouse.toRealX(3000));
    }

    @Test
    void sameSizeIsPassThrough() {
        StereoMouse.setLogicalDisplay(3840, 1080, 3840, 1080);
        assertEquals(3000, StereoMouse.toLogicalX(3000));
    }

    @Test
    void eyeSizedDisplayMapsWholeWindowOntoOneEye() {
        StereoMouse.setLogicalDisplay(3840, 1080, 1920, 1080);
        assertEquals(0, StereoMouse.toLogicalX(0));
        assertEquals(960, StereoMouse.toLogicalX(1920));
        assertEquals(1919, StereoMouse.toLogicalX(3839));
        assertEquals(540, StereoMouse.toLogicalY(540));
        assertEquals(1920, StereoMouse.toRealX(960));
    }

    @Test
    void invalidSizesClearTheMapping() {
        StereoMouse.setLogicalDisplay(3840, 1080, 1920, 1080);
        StereoMouse.setLogicalDisplay(0, 1080, 1920, 1080);
        assertEquals(3000, StereoMouse.toLogicalX(3000));
    }
}

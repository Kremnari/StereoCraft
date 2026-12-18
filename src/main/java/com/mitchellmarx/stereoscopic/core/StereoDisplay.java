package com.mitchellmarx.stereoscopic.core;

import com.mitchellmarx.stereoscopic.config.StereoConfig;
import com.mitchellmarx.stereoscopic.cursor.StereoMouse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;

/**
 * SBS_FULL eye-sized logical display.
 *
 * <p>In SBS_FULL each eye shows a whole, undistorted game view at half the window's width. The
 * game is told so: while the mode is on, {@code mc.displayWidth} holds one eye's width, so
 * {@code ScaledResolution}, GUI layout, mouse-to-GUI mapping and every mod that builds scissor
 * rects or pixel coordinates from {@code displayWidth} or {@code scaleFactor} sees one honest
 * mono display. {@link StereoMouse} reports the whole window's mouse range as that display.
 *
 * <p>The window size is still needed where pixels reach the window: the main framebuffer, the
 * final present, screenshots, fullscreen toggling and the eye halves the passes draw into. Those
 * call sites read {@link #windowWidth}/{@link #windowHeight}. The world pass runs with the real
 * width ({@link #beginWorldPass}): it renders into the full-size scratch framebuffer exactly as
 * before, with the projection's own SBS_FULL aspect correction.
 *
 * <p>Vanilla writes the real window size into {@code displayWidth} on resize and fullscreen
 * toggles; {@link #sync} runs at each frame start and after {@code Minecraft.resize} and takes the
 * window size from {@link Display}, so those writes are picked up and turned back into the eye
 * size.
 *
 * <p>Render thread only.
 */
public final class StereoDisplay {

    private static final Logger LOGGER = LogManager.getLogger("StereoscopicDisplay");

    /** True while {@code mc.displayWidth/Height} hold the eye size rather than the window's. */
    private static boolean logical = false;
    /** True inside a world pass, where {@code displayWidth} temporarily holds the window width. */
    private static boolean inWorldPass = false;
    private static int windowW = 0;
    private static int windowH = 0;

    private StereoDisplay() {}

    /** Whether the mode uses an eye-sized logical display. */
    public static boolean wantsLogical(StereoMode mode) {
        return mode != null && mode.isActive() && mode.isFull();
    }

    /** Eye width for a window width: each SBS eye owns half the window. */
    public static int eyeWidth(int windowWidth) {
        return Math.max(1, windowWidth / 2);
    }

    /** True while the game sees the eye-sized display (not during a world pass). */
    public static boolean isLogical() {
        return logical && !inWorldPass;
    }

    /** True while the eye-sized display is in effect, world passes included. */
    public static boolean isLogicalMode() {
        return logical;
    }

    public static int windowWidth(Minecraft mc) {
        return logical ? windowW : mc.displayWidth;
    }

    public static int windowHeight(Minecraft mc) {
        return logical ? windowH : mc.displayHeight;
    }

    /**
     * Bring {@code displayWidth/Height} in line with the current mode and window size. Cheap when
     * nothing changed. Re-lays out the open screen whenever the logical size changes.
     */
    public static void sync(Minecraft mc) {
        if (mc == null || inWorldPass) return;
        final boolean want = wantsLogical(StereoConfig.stereoscopicMode);
        if (!want) {
            if (logical) leave(mc);
            return;
        }
        int realW = Display.isCreated() ? Display.getWidth() : 0;
        int realH = Display.isCreated() ? Display.getHeight() : 0;
        if (realW <= 0 || realH <= 0) {
            // No window size to read: keep what we have, or what vanilla stored.
            realW = logical ? windowW : mc.displayWidth;
            realH = logical ? windowH : mc.displayHeight;
        }
        final int eyeW = eyeWidth(realW);
        if (logical && windowW == realW && windowH == realH
            && mc.displayWidth == eyeW && mc.displayHeight == realH) {
            return;
        }
        windowW = realW;
        windowH = realH;
        mc.displayWidth = eyeW;
        mc.displayHeight = realH;
        if (!logical) {
            LOGGER.info("SBS_FULL logical display on: window {}x{}, eye {}x{}", realW, realH, eyeW, realH);
        }
        logical = true;
        StereoMouse.setLogicalDisplay(realW, realH, eyeW, realH);
        relayout(mc);
    }

    private static void leave(Minecraft mc) {
        logical = false;
        mc.displayWidth = Math.max(1, windowW);
        mc.displayHeight = Math.max(1, windowH);
        StereoMouse.clearLogicalDisplay();
        LOGGER.info("SBS_FULL logical display off: window {}x{}", mc.displayWidth, mc.displayHeight);
        relayout(mc);
    }

    /**
     * Hand vanilla the real window size for code that sizes or moves the window itself
     * (fullscreen toggle). The next {@link #sync} goes back to the eye size.
     */
    public static void suspend(Minecraft mc) {
        if (!logical || inWorldPass) return;
        logical = false;
        mc.displayWidth = Math.max(1, windowW);
        mc.displayHeight = Math.max(1, windowH);
        StereoMouse.clearLogicalDisplay();
    }

    /** The world renders at the window's size into the full-size scratch framebuffer. */
    public static void beginWorldPass(Minecraft mc) {
        if (!logical || inWorldPass) return;
        inWorldPass = true;
        mc.displayWidth = windowW;
        mc.displayHeight = windowH;
    }

    public static void endWorldPass(Minecraft mc) {
        if (!inWorldPass) return;
        inWorldPass = false;
        mc.displayWidth = eyeWidth(windowW);
        mc.displayHeight = windowH;
    }

    private static void relayout(Minecraft mc) {
        if (mc.currentScreen == null) return;
        final ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        mc.currentScreen.setWorldAndResolution(mc, sr.getScaledWidth(), sr.getScaledHeight());
    }
}

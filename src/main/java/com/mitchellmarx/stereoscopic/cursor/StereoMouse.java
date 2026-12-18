package com.mitchellmarx.stereoscopic.cursor;

import org.lwjgl.input.Mouse;

/**
 * Target of {@link com.mitchellmarx.stereoscopic.transformer.MouseRedirectTransformer}: every
 * mod's (and Minecraft's) {@code Mouse.getX/getY/getEventX/getEventY/setCursorPosition} call
 * lands here, so the mouse can be reported in the game's logical display space instead of
 * real window pixels.
 *
 * <p>While no logical display is set this is an exact pass-through. A stereo mode that makes
 * {@code mc.displayWidth} report one eye's width calls {@link #setLogicalDisplay} with the real
 * window size and the logical size, and X is then scaled by {@code logicalW / realW} (Y by
 * {@code logicalH / realH}): the whole window maps onto one eye, which matches what each eye
 * shows.
 *
 * <p>This class lives in the cursor package, which the transformer skips, so the calls below
 * reach the real {@link Mouse}.
 */
public final class StereoMouse {

    private static volatile Mapping mapping = null;

    private StereoMouse() {}

    /** Real window size and the logical display size it is reported as. */
    public static void setLogicalDisplay(int realW, int realH, int logicalW, int logicalH) {
        if (realW <= 0 || realH <= 0 || logicalW <= 0 || logicalH <= 0
            || (realW == logicalW && realH == logicalH)) {
            mapping = null;
        } else {
            mapping = new Mapping(realW, realH, logicalW, logicalH);
        }
    }

    public static void clearLogicalDisplay() {
        mapping = null;
    }

    public static int getX() { return toLogicalX(Mouse.getX()); }
    public static int getY() { return toLogicalY(Mouse.getY()); }
    public static int getEventX() { return toLogicalX(Mouse.getEventX()); }
    public static int getEventY() { return toLogicalY(Mouse.getEventY()); }

    public static void setCursorPosition(int x, int y) {
        Mouse.setCursorPosition(toRealX(x), toRealY(y));
    }

    static int toLogicalX(int x) {
        final Mapping m = mapping;
        return m == null ? x : (int) ((long) x * m.logicalW / m.realW);
    }

    static int toLogicalY(int y) {
        final Mapping m = mapping;
        return m == null ? y : (int) ((long) y * m.logicalH / m.realH);
    }

    static int toRealX(int x) {
        final Mapping m = mapping;
        return m == null ? x : (int) ((long) x * m.realW / m.logicalW);
    }

    static int toRealY(int y) {
        final Mapping m = mapping;
        return m == null ? y : (int) ((long) y * m.realH / m.logicalH);
    }

    private static final class Mapping {
        final int realW, realH, logicalW, logicalH;

        Mapping(int realW, int realH, int logicalW, int logicalH) {
            this.realW = realW;
            this.realH = realH;
            this.logicalW = logicalW;
            this.logicalH = logicalH;
        }
    }
}

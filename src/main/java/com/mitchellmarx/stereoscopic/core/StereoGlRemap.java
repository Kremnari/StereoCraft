package com.mitchellmarx.stereoscopic.core;

import com.gtnewhorizons.angelica.glsm.backend.RenderBackend;
import com.mitchellmarx.stereoscopic.config.StereoConfig;
import net.minecraft.client.Minecraft;

/**
 * Scissor / viewport remapping for stereo rendering, applied at Angelica's render-backend layer.
 *
 * <p><b>Why the backend.</b> Angelica registers launch-classloader transformer exclusions for
 * {@code com.gtnewhorizons.angelica.glsm.GLStateManager} and the {@code ...glsm.GLSM} prefix
 * ({@code AngelicaClientTweaker}), so no transformer, Mixin included, can touch
 * {@code GLSMRasterizer}. The old {@code MixinGLStateManager_StereoRemap} targeted it and was
 * silently never applied. Every scissor/viewport path ends in {@link RenderBackend#scissor} /
 * {@link RenderBackend#viewport}: GLSMRasterizer, GLSMAttribStack pop/restore and display-list
 * playback. The backend classes are not excluded, so the per-backend mixins call into here.
 *
 * <p>Remapping below GLSM leaves GLSM's cached state in caller space. A mod that reads back
 * {@code GL_SCISSOR_BOX} or pops an attrib stack therefore sees the values it set, and a
 * restore goes through the backend (and this remap) again.
 */
public final class StereoGlRemap {

    /** Re-entry guard: the remapped call goes back through the same backend method. */
    private static final ThreadLocal<Boolean> REMAPPING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private StereoGlRemap() {}

    /**
     * SBS_FULL GUI scissor. The screen is drawn once into the full-size scratch FB under a
     * half-width ortho (MixinScaledResolution_StereoFull), so every GUI unit spans 2× the
     * horizontal pixels a {@code scaleFactor}-based scissor assumes. Without this, every
     * scissored GUI (BetterQuesting, GuideNH, Thaumonomicon, GT prospector, Reese's options
     * pages) clips at half its X and width. Y/height are untouched; HALF keeps the full-width
     * layout, so its scissor already matches.
     */
    public static boolean shouldWidenScissor(boolean enabled, boolean inScratchGuiDraw, StereoMode mode) {
        return enabled && inScratchGuiDraw && mode != null && mode.isFull();
    }

    /**
     * World-pass viewport remap. A "reset to full main framebuffer" viewport (vanilla
     * renderWorld, without shaders) during an eye pass is moved to that eye's viewport.
     * Eye-sized and offscreen (shadow map, etc.) viewports never match, so they are left alone.
     */
    public static boolean shouldRemapViewport(boolean enabled, boolean inWorldPass,
                                              int x, int y, int w, int h,
                                              int displayW, int displayH, int eyeW, int eyeH) {
        if (!enabled || !inWorldPass) return false;
        if (eyeW <= 0 || eyeH <= 0) return false;  // eye viewport not primed yet
        return x == 0 && y == 0 && w == displayW && h == displayH;
    }

    /** @return true if the call was reissued remapped and the original must be cancelled. */
    public static boolean remapScissor(RenderBackend backend, int x, int y, int w, int h) {
        if (REMAPPING.get()) return false;
        if (!shouldWidenScissor(StereoConfig.fullSbsGuiScissorFix,
                StereoState.INSTANCE.isInScratchGuiDraw(), StereoConfig.stereoscopicMode)) {
            return false;
        }
        REMAPPING.set(Boolean.TRUE);
        try {
            backend.scissor(x * 2, y, w * 2, h);
        } finally {
            REMAPPING.set(Boolean.FALSE);
        }
        return true;
    }

    /** @return true if the call was reissued remapped and the original must be cancelled. */
    public static boolean remapViewport(RenderBackend backend, int x, int y, int w, int h) {
        if (REMAPPING.get()) return false;
        final StereoState state = StereoState.INSTANCE;
        if (!StereoConfig.worldPassViewportRemap || !state.isInWorldPass()) return false;  // cheap exit
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return false;
        if (!shouldRemapViewport(true, true, x, y, w, h,
                mc.displayWidth, mc.displayHeight, state.getEyeVpW(), state.getEyeVpH())) {
            return false;
        }
        REMAPPING.set(Boolean.TRUE);
        try {
            backend.viewport(state.getEyeVpX(), state.getEyeVpY(), state.getEyeVpW(), state.getEyeVpH());
        } finally {
            REMAPPING.set(Boolean.FALSE);
        }
        return true;
    }
}

package com.mitchellmarx.stereoscopic.mixin.angelica;

import com.gtnewhorizons.angelica.glsm.backend.RenderBackend;
import com.gtnewhorizons.angelica.glsm.backend.Lwjgl2GLRenderBackend;
import com.mitchellmarx.stereoscopic.core.StereoGlRemap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stereo scissor/viewport remap on Angelica's {@link Lwjgl2GLRenderBackend}. The logic, and why it lives at
 * the backend instead of GLSMRasterizer, is in {@link StereoGlRemap}. Only the backend Angelica
 * actually instantiates gets loaded, so the other backend mixins stay dormant.
 */
@Mixin(value = Lwjgl2GLRenderBackend.class, remap = false)
public abstract class MixinLwjgl2GLRenderBackend_StereoRemap {

    @Inject(method = "scissor(IIII)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void stereoscopic$remapScissor(int x, int y, int width, int height, CallbackInfo ci) {
        if (StereoGlRemap.remapScissor((RenderBackend) (Object) this, x, y, width, height)) ci.cancel();
    }

    @Inject(method = "viewport(IIII)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void stereoscopic$remapViewport(int x, int y, int width, int height, CallbackInfo ci) {
        if (StereoGlRemap.remapViewport((RenderBackend) (Object) this, x, y, width, height)) ci.cancel();
    }
}

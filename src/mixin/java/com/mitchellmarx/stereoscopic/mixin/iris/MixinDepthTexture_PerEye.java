package com.mitchellmarx.stereoscopic.mixin.iris;

import com.mitchellmarx.stereoscopic.compat.iris.PerEyeRenderTargetHooks;
import net.coderbot.iris.rendertarget.DepthTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the LEFT-bank {@code noTranslucents} / {@code noHand} depth textures eye-aware.
 *
 * <p>Iris registers the {@code depthtex1} / {@code depthtex2} samplers as
 * {@code renderTargets.getDepthTextureNoTranslucents()::getTextureId}: the getter runs ONCE, at
 * program build, and the sampler keeps the LEFT {@link DepthTexture} object. Swapping the
 * RenderTargets field per eye (MixinRenderTargets) therefore never reached the samplers, and the
 * RIGHT eye sampled the LEFT eye's pre-translucent depth: water and other translucents were
 * shaded against the wrong eye's depth, washing out where the eyes' occluders differ.
 *
 * <p>Instead, a LEFT texture carries a link to its RIGHT sibling ("twin") and answers
 * {@link DepthTexture#getTextureId()} with the twin's id while the right eye is active, so every
 * holder of the object (samplers, copy targets) follows the eye.
 */
@Mixin(value = DepthTexture.class, remap = false)
public abstract class MixinDepthTexture_PerEye implements PerEyeRenderTargetHooks.EyeAwareDepthTexture {

    @Unique private DepthTexture stereoscopic$rightTwin;

    @Override
    public void stereoscopic$setRightTwin(DepthTexture twin) {
        this.stereoscopic$rightTwin = twin;
    }

    @Inject(method = "getTextureId", at = @At("HEAD"), cancellable = true)
    private void stereoscopic$routeToActiveEye(CallbackInfoReturnable<Integer> cir) {
        final DepthTexture twin = stereoscopic$rightTwin;
        if (twin != null && PerEyeRenderTargetHooks.getActiveEye() == 1) {
            cir.setReturnValue(((AccessorGlResource) twin).stereoscopic$getGlId());
        }
    }

    /** resize() must always act on this object's own texture, whichever eye is active. */
    @Redirect(method = "resize",
              at = @At(value = "INVOKE",
                       target = "Lnet/coderbot/iris/rendertarget/DepthTexture;getTextureId()I"))
    private int stereoscopic$resizeOwnTexture(DepthTexture self) {
        return ((AccessorGlResource) self).stereoscopic$getGlId();
    }
}

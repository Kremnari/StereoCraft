package com.mitchellmarx.stereoscopic.mixin.iris;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forces Angelica's shader "parity flip" ({@code AngelicaConfig.shaderParityFlip}, Angelica 2.2+)
 * off for every pipeline, so Iris uses the ALT->MAIN swap-pass copy instead.
 *
 * <p>Parity flip swaps which texture of each flip pair is "current" every
 * {@code prepareRenderTargets()} call, and binds a second, "odd" framebuffer set on odd
 * parities. It is incompatible with the per-eye sibling bank ({@link MixinRenderTargets}):
 * <ul>
 *   <li>the odd framebuffers are not in {@code RenderTargets.ownedFramebuffers}, so the per-eye
 *       attachment walk never rebinds them; on odd parity the RIGHT eye renders into the LEFT
 *       bank while its final pass samples the (never written) RIGHT bank: a black right eye
 *       and a contaminated left eye;</li>
 *   <li>the parity advances once per pipeline pass, i.e. twice per stereo frame, so each eye
 *       would always see the same parity and never alternate its own history.</li>
 * </ul>
 * The swap-pass path is the one {@link MixinFinalPassRenderer} remaps per eye. Applied whether
 * or not stereo is currently on, since the mode can be toggled without a pipeline rebuild.
 */
@Mixin(value = DeferredWorldRenderingPipeline.class, remap = false)
public abstract class MixinDeferredWorldRenderingPipeline_NoParityFlip {

    @ModifyExpressionValue(
        method = "<init>",
        at = @At(value = "FIELD",
                 target = "Lcom/gtnewhorizons/angelica/config/AngelicaConfig;shaderParityFlip:Z",
                 opcode = Opcodes.GETSTATIC)
    )
    private boolean stereoscopic$disableParityFlip(boolean configured) {
        if (configured) {
            LogManager.getLogger("StereoscopicRT")
                .info("Stereoscopic: disabling Angelica shader parity flip for this pipeline (incompatible with per-eye render targets)");
        }
        return false;
    }
}

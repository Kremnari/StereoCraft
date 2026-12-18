package com.mitchellmarx.stereoscopic.mixin.sodium;

import com.gtnewhorizons.angelica.glsm.GLSMMatrices;
import com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer;
import com.mitchellmarx.stereoscopic.config.StereoConfig;
import com.mitchellmarx.stereoscopic.core.StereoState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.embeddedt.embeddium.impl.render.chunk.ChunkRenderMatrices;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Diagnostic only, inert unless {@link StereoConfig#debugMatrixFrames} is set (the GUI probe's
 * {@code set} command): logs the projection the terrain chunk renderer is given and the live GL
 * projection at block-entity render time, to compare with the stereo shear applied in
 * setupCameraTransform.
 */
@Mixin(value = CeleritasWorldRenderer.class, remap = false)
public abstract class MixinCeleritasWorldRenderer_DebugMatrices {

    private static final Logger STEREO_DEBUG = LogManager.getLogger("StereoscopicDebug");

    @Inject(method = "createChunkRenderMatrices", at = @At("RETURN"))
    private void stereoscopic$logTerrainMatrices(CallbackInfoReturnable<ChunkRenderMatrices> cir) {
        if (StereoConfig.debugMatrixFrames <= 0f) return;
        final Matrix4fc p = cir.getReturnValue().projection();
        final Matrix4fc mv = cir.getReturnValue().modelView();
        STEREO_DEBUG.info("terrain matrices eye={} proj m00={} m20={} mv m30={}",
            StereoState.INSTANCE.getCurrentEye(), p.m00(), p.m20(), mv.m30());
    }

    @Inject(method = "renderBlockEntityList", at = @At("HEAD"))
    private void stereoscopic$logBlockEntityMatrices(List<?> list, CeleritasWorldRenderer.TileEntityRenderContext ctx,
                                                     CallbackInfo ci) {
        if (StereoConfig.debugMatrixFrames <= 0f) return;
        final Matrix4f p = GLSMMatrices.getProjectionMatrix();
        final Matrix4f mv = GLSMMatrices.getModelViewMatrix();
        STEREO_DEBUG.info("block entities eye={} count={} GL proj m00={} m20={} mv m30={}",
            StereoState.INSTANCE.getCurrentEye(), list.size(), p.m00(), p.m20(), mv.m30());
    }
}

package com.mitchellmarx.stereoscopic.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mitchellmarx.stereoscopic.core.StereoDisplay;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The window-facing side of the SBS_FULL logical display ({@link StereoDisplay}).
 *
 * <p>While SBS_FULL is on, {@code displayWidth} holds one eye's width. These are the vanilla
 * places that need the window's size instead: the end-of-frame present of the main framebuffer,
 * the F2 screenshot, and the fullscreen toggle (which saves and restores window sizes). The
 * main framebuffer itself is only ever sized by vanilla right after it writes the real window
 * size (resize, fullscreen), so it stays window-sized without a hook.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft_StereoDisplay {

    /** Vanilla just stored the real window size and re-laid out; switch back to the eye size. */
    @Inject(method = "resize", at = @At("RETURN"))
    private void stereoscopic$syncAfterResize(int width, int height, CallbackInfo ci) {
        StereoDisplay.sync((Minecraft) (Object) this);
    }

    @Inject(method = "toggleFullscreen", at = @At("HEAD"))
    private void stereoscopic$realSizeForFullscreenToggle(CallbackInfo ci) {
        StereoDisplay.suspend((Minecraft) (Object) this);
    }

    @Inject(method = "toggleFullscreen", at = @At("RETURN"))
    private void stereoscopic$syncAfterFullscreenToggle(CallbackInfo ci) {
        StereoDisplay.sync((Minecraft) (Object) this);
    }

    /** The main framebuffer is window-sized; present all of it, both eyes. */
    @WrapOperation(
        method = "runGameLoop",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;framebufferRender(II)V"))
    private void stereoscopic$presentAtWindowSize(Framebuffer fb, int width, int height, Operation<Void> original) {
        final Minecraft mc = (Minecraft) (Object) this;
        original.call(fb, StereoDisplay.windowWidth(mc), StereoDisplay.windowHeight(mc));
    }

    /** F2: capture the whole window-sized main framebuffer, both eyes. */
    @WrapOperation(
        method = "func_152348_aa",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ScreenShotHelper;saveScreenshot(Ljava/io/File;IILnet/minecraft/client/shader/Framebuffer;)Lnet/minecraft/util/IChatComponent;"))
    private IChatComponent stereoscopic$screenshotAtWindowSize(File dir, int width, int height, Framebuffer fb,
                                                               Operation<IChatComponent> original) {
        final Minecraft mc = (Minecraft) (Object) this;
        return original.call(dir, StereoDisplay.windowWidth(mc), StereoDisplay.windowHeight(mc), fb);
    }
}

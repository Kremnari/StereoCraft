package com.mitchellmarx.stereoscopic.mixin.iris;

import net.coderbot.iris.gl.GlResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Raw GL id of an Iris {@link GlResource}, bypassing any per-eye redirect on subclass getters. */
@Mixin(value = GlResource.class, remap = false)
public interface AccessorGlResource {
    @Invoker("getGlId")
    int stereoscopic$getGlId();
}

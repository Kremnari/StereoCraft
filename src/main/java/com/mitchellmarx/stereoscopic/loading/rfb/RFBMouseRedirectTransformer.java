package com.mitchellmarx.stereoscopic.loading.rfb;

import com.gtnewhorizons.angelica.loading.shared.AngelicaClassDump;
import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;
import com.mitchellmarx.stereoscopic.transformer.MouseRedirectTransformer;
import org.intellij.lang.annotations.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.jar.Manifest;

/** RfbClassTransformer wrapper for {@link MouseRedirectTransformer}. */
public class RFBMouseRedirectTransformer implements RfbClassTransformer {

    @Pattern("[a-z0-9-]+")
    @Override
    public @NotNull String id() {
        return "mouse-redirect";
    }

    // After Mixin, so call sites that mixins (ours included) merge in are rewritten too.
    @Override
    public @NotNull String @Nullable [] sortAfter() {
        return new String[] {"*", "mixin:mixin"};
    }

    @Override
    public @NotNull String @Nullable [] sortBefore() {
        return new String[] {"lwjgl3ify:redirect"};
    }

    @Override
    public boolean shouldTransformClass(@NotNull ExtensibleClassLoader classLoader,
        @NotNull RfbClassTransformer.Context context, @Nullable Manifest manifest, @NotNull String className,
        @NotNull ClassNodeHandle classNode) {
        // Game and mod classes load through LaunchClassLoader. Skipping the system loader keeps this
        // out of bootstrap, where touching log4j re-entered class loading and overflowed the stack.
        if (context == RfbClassTransformer.Context.SYSTEM) return false;
        if (!classNode.isPresent() || MouseRedirectTransformer.isExcluded(className)) return false;
        return MouseRedirectTransformer.mayReferenceMouse(classNode.getOriginalBytes());
    }

    @Override
    public void transformClass(@NotNull ExtensibleClassLoader classLoader, @NotNull RfbClassTransformer.Context context,
        @Nullable Manifest manifest, @NotNull String className, @NotNull ClassNodeHandle classNode) {
        if (MouseRedirectTransformer.transform(classNode.getNode())) {
            AngelicaClassDump.dumpRFBClass(className, classNode, this);
        }
    }
}

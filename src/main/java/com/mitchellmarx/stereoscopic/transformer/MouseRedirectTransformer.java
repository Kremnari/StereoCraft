package com.mitchellmarx.stereoscopic.transformer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.nio.charset.StandardCharsets;

/**
 * Rewrites {@code Mouse.getX/getY/getEventX/getEventY/setCursorPosition} call sites in every
 * loaded class to {@link com.mitchellmarx.stereoscopic.cursor.StereoMouse}, so the mouse can be
 * reported in the game's logical display space (see that class). Both the LWJGL2 owner and
 * lwjgl3ify's {@code org/lwjglx} owner are matched, so the result does not depend on whether
 * this runs before or after lwjgl3ify's redirect. The replacement is a static method with the
 * same descriptor, so the stack is unchanged.
 *
 * <p>Skipped: LWJGL itself, lwjgl3ify, the JDK, the class loader, and StereoCraft's cursor
 * package (which holds the facade and must reach the real Mouse).
 */
public final class MouseRedirectTransformer {

    /** Lazy, so loading this class during class transformation does not start log4j. */
    private static final class Log {
        static final Logger LOGGER = LogManager.getLogger("StereoscopicMouseRedirect");
    }

    static final String TARGET = "com/mitchellmarx/stereoscopic/cursor/StereoMouse";
    private static final String MOUSE = "org/lwjgl/input/Mouse";
    private static final String MOUSEX = "org/lwjglx/input/Mouse";
    private static final byte[] MOUSE_BYTES = "/input/Mouse".getBytes(StandardCharsets.US_ASCII);

    private static final String[] EXCLUDED_PREFIXES = {
        "org.lwjgl.", "org.lwjglx.", "me.eigenraven.lwjgl3ify.", "java.", "javax.", "jdk.", "sun.",
        "com.gtnewhorizons.retrofuturabootstrap.", "com.mitchellmarx.stereoscopic.cursor.",
        "org.apache.logging.", "org.objectweb.asm.", "org.spongepowered.",
    };

    private static boolean loggedFirst = false;

    public static boolean isExcluded(String className) {
        for (String p : EXCLUDED_PREFIXES) {
            if (className.startsWith(p)) return true;
        }
        return false;
    }

    /** Cheap pre-check on the raw class bytes: does the constant pool mention a Mouse owner? */
    public static boolean mayReferenceMouse(byte[] bytes) {
        if (bytes == null) return false;
        outer:
        for (int i = 0, n = bytes.length - MOUSE_BYTES.length; i <= n; i++) {
            for (int j = 0; j < MOUSE_BYTES.length; j++) {
                if (bytes[i + j] != MOUSE_BYTES[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    static boolean isRedirected(MethodInsnNode min) {
        if (min.getOpcode() != Opcodes.INVOKESTATIC) return false;
        if (!MOUSE.equals(min.owner) && !MOUSEX.equals(min.owner)) return false;
        switch (min.name) {
            case "getX":
            case "getY":
            case "getEventX":
            case "getEventY":
                return "()I".equals(min.desc);
            case "setCursorPosition":
                return "(II)V".equals(min.desc);
            default:
                return false;
        }
    }

    /** Returns true if any call site was rewritten. */
    public static boolean transform(ClassNode cn) {
        int count = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) continue;
            for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode && isRedirected((MethodInsnNode) insn)) {
                    final MethodInsnNode min = (MethodInsnNode) insn;
                    min.owner = TARGET;
                    min.itf = false;
                    count++;
                }
            }
        }
        if (count > 0 && !loggedFirst) {
            loggedFirst = true;
            Log.LOGGER.info("Mouse position calls redirected to StereoMouse (first: {}, {} sites)", cn.name, count);
        } else if (count > 0) {
            Log.LOGGER.debug("Redirected {} Mouse call sites in {}", count, cn.name);
        }
        return count > 0;
    }
}

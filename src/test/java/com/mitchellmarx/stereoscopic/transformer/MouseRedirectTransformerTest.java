package com.mitchellmarx.stereoscopic.transformer;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MouseRedirectTransformerTest {

    /** A class whose one method calls the given static Mouse methods (owner, name, desc). */
    private static byte[] classCalling(String[]... calls) {
        final ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "test/Sample", null, "java/lang/Object", null);
        final MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        mv.visitCode();
        for (String[] c : calls) {
            if (c[2].equals("(II)V")) {
                mv.visitInsn(Opcodes.ICONST_1);
                mv.visitInsn(Opcodes.ICONST_2);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, c[0], c[1], c[2], false);
            } else {
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, c[0], c[1], c[2], false);
                mv.visitInsn(c[2].endsWith("J") ? Opcodes.POP2 : Opcodes.POP);
            }
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static List<String> owners(ClassNode cn) {
        final List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : cn.methods.get(0).instructions.toArray()) {
            if (i instanceof MethodInsnNode) out.add(((MethodInsnNode) i).owner + "." + ((MethodInsnNode) i).name);
        }
        return out;
    }

    private static ClassNode node(byte[] b) {
        final ClassNode cn = new ClassNode();
        new ClassReader(b).accept(cn, 0);
        return cn;
    }

    @Test
    void rewritesPositionCallsForBothOwners() {
        final byte[] b = classCalling(
            new String[] {"org/lwjgl/input/Mouse", "getX", "()I"},
            new String[] {"org/lwjgl/input/Mouse", "getEventY", "()I"},
            new String[] {"org/lwjglx/input/Mouse", "getEventX", "()I"},
            new String[] {"org/lwjgl/input/Mouse", "setCursorPosition", "(II)V"});
        assertTrue(MouseRedirectTransformer.mayReferenceMouse(b));
        final ClassNode cn = node(b);
        assertTrue(MouseRedirectTransformer.transform(cn));
        final String t = MouseRedirectTransformer.TARGET;
        assertEquals(List.of(t + ".getX", t + ".getEventY", t + ".getEventX", t + ".setCursorPosition"), owners(cn));
    }

    @Test
    void leavesDeltasButtonsAndWheelAlone() {
        final ClassNode cn = node(classCalling(
            new String[] {"org/lwjgl/input/Mouse", "getDX", "()I"},
            new String[] {"org/lwjgl/input/Mouse", "getEventButton", "()I"},
            new String[] {"org/lwjgl/input/Mouse", "getDWheel", "()I"}));
        assertFalse(MouseRedirectTransformer.transform(cn));
        assertEquals(List.of("org/lwjgl/input/Mouse.getDX", "org/lwjgl/input/Mouse.getEventButton",
            "org/lwjgl/input/Mouse.getDWheel"), owners(cn));
    }

    @Test
    void precheckAndExclusions() {
        assertFalse(MouseRedirectTransformer.mayReferenceMouse(classCalling()));
        assertTrue(MouseRedirectTransformer.isExcluded("com.mitchellmarx.stereoscopic.cursor.StereoMouse"));
        assertTrue(MouseRedirectTransformer.isExcluded("org.lwjglx.input.Mouse"));
        assertFalse(MouseRedirectTransformer.isExcluded("net.minecraft.client.gui.GuiScreen"));
    }
}

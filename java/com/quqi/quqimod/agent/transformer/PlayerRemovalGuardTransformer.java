package com.quqi.quqimod.agent.transformer;

import com.quqi.quqimod.agent.AgentLog;
import com.quqi.quqimod.agent.SafeClassWriter;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

/**
 * 两层 K 类死亡通道拦截:
 * <ol>
 *   <li>{@code Entity.setRemoved(RemovalReason)V} 方法 HEAD inject(只对 Entity 类)</li>
 *   <li>所有类中 {@code PUTFIELD Entity.removalReason} 指令前置检查</li>
 * </ol>
 * spec 5.2 末段 + 5.1 setRemoved 行。
 */
public final class PlayerRemovalGuardTransformer implements ClassFileTransformer {
    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String REASON_DESC = "Lnet/minecraft/world/entity/Entity$RemovalReason;";
    private static final String RUNTIME = "com/quqi/quqimod/agent/QuqiAgentRuntime";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain pd, byte[] classfileBuffer) {
        boolean isEntity = ENTITY.equals(className);
        if (!isEntity && !hasRemovalReasonConstant(classfileBuffer)) return null;
        try {
            ClassReader cr = new ClassReader(classfileBuffer);
            ClassWriter cw = new SafeClassWriter(cr, ClassWriter.COMPUTE_FRAMES, loader);
            boolean[] modified = {false};
            cr.accept(new Visitor(cw, isEntity, modified), 0);
            return modified[0] ? cw.toByteArray() : null;
        } catch (Throwable t) {
            AgentLog.error("PlayerRemovalGuard transform " + className + " failed", t);
            return null;
        }
    }

    private static boolean hasRemovalReasonConstant(byte[] buf) {
        try {
            ClassReader cr = new ClassReader(buf);
            int n = cr.getItemCount();
            char[] cb = new char[Math.max(32, cr.getMaxStringLength())];
            for (int i = 1; i < n; i++) {
                try {
                    String s = cr.readUTF8(cr.getItem(i), cb);
                    if ("removalReason".equals(s) || "f_146795_".equals(s)) return true;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static final class Visitor extends ClassVisitor {
        private final boolean isEntity;
        private final boolean[] modified;
        Visitor(ClassVisitor next, boolean isEntity, boolean[] mod) {
            super(Opcodes.ASM9, next);
            this.isEntity = isEntity;
            this.modified = mod;
        }
        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor,
                                          String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
            boolean isSetRemoved = isEntity
                && ("setRemoved".equals(name) || "m_142467_".equals(name))
                && ("(" + REASON_DESC + ")V").equals(descriptor);
            return new GuardVisitor(mv, isSetRemoved, modified);
        }
    }

    private static final class GuardVisitor extends MethodVisitor {
        private final boolean injectHead;
        private final boolean[] modified;
        GuardVisitor(MethodVisitor mv, boolean injectHead, boolean[] mod) {
            super(Opcodes.ASM9, mv);
            this.injectHead = injectHead;
            this.modified = mod;
        }
        @Override
        public void visitCode() {
            super.visitCode();
            if (injectHead) {
                modified[0] = true;
                Label continueLabel = new Label();
                com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, continueLabel);
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "shouldBlockRemoval",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, continueLabel);
                super.visitInsn(Opcodes.RETURN);
                super.visitLabel(continueLabel);
            }
        }
        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            if (opcode == Opcodes.PUTFIELD
                    && ENTITY.equals(owner)
                    && ("removalReason".equals(name) || "f_146795_".equals(name))
                    && REASON_DESC.equals(descriptor)) {
                // 栈顶: [..., this, reason]
                modified[0] = true;
                Label writeLabel = new Label();
                Label afterLabel = new Label();
                com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, writeLabel);
                super.visitInsn(Opcodes.DUP2);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "shouldBlockRemoval",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Z", false);
                super.visitJumpInsn(Opcodes.IFEQ, writeLabel);
                super.visitInsn(Opcodes.POP2);
                super.visitJumpInsn(Opcodes.GOTO, afterLabel);
                super.visitLabel(writeLabel);
                super.visitFieldInsn(opcode, owner, name, descriptor);
                super.visitLabel(afterLabel);
                return;
            }
            super.visitFieldInsn(opcode, owner, name, descriptor);
        }
    }
}

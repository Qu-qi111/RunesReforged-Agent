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
 * 给 {@code net.minecraft.network.syncher.SynchedEntityData.set(EntityDataAccessor, Object)V}
 * 方法 HEAD 插入 INVOKESTATIC {@code QuqiAgentRuntime.shouldBlockSyncherSet}。
 *
 * <p>spec 5.3 节模板。
 */
public final class SyncherDataGuardTransformer implements ClassFileTransformer {
    private static final String TARGET = "net/minecraft/network/syncher/SynchedEntityData";
    private static final String RUNTIME = "com/quqi/quqimod/agent/QuqiAgentRuntime";
    // mojang 名 set,SRG 名 m_135381_ (1.20.1 SynchedEntityData.set 的 SRG)
    private static final String SET_DESC =
        "(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;)V";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain pd, byte[] classfileBuffer) {
        if (!TARGET.equals(className)) return null;
        try {
            ClassReader cr = new ClassReader(classfileBuffer);
            ClassWriter cw = new SafeClassWriter(cr, ClassWriter.COMPUTE_FRAMES, loader);
            cr.accept(new Visitor(cw), 0);
            byte[] result = cw.toByteArray();
            AgentLog.info("transformed SynchedEntityData (" + result.length + " bytes)");
            return result;
        } catch (Throwable t) {
            AgentLog.error("transform SynchedEntityData failed", t);
            return null;
        }
    }

    private static final class Visitor extends ClassVisitor {
        Visitor(ClassVisitor next) { super(Opcodes.ASM9, next); }
        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor,
                                          String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
            // 双名匹配 mojang/SRG
            if (("set".equals(name) || "m_135381_".equals(name)) && SET_DESC.equals(descriptor)) {
                return new GuardVisitor(mv);
            }
            return mv;
        }
    }

    private static final class GuardVisitor extends MethodVisitor {
        GuardVisitor(MethodVisitor mv) { super(Opcodes.ASM9, mv); }
        @Override
        public void visitCode() {
            super.visitCode();
            Label continueLabel = new Label();
            com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, continueLabel);
            // ALOAD 0 (this), ALOAD 1 (accessor), ALOAD 2 (value)
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitVarInsn(Opcodes.ALOAD, 2);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "shouldBlockSyncherSet",
                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z", false);
            super.visitJumpInsn(Opcodes.IFEQ, continueLabel);
            super.visitInsn(Opcodes.RETURN);
            super.visitLabel(continueLabel);
        }
    }
}

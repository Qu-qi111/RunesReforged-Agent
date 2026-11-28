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
 * 给 {@code net.minecraft.world.entity.LivingEntity} 的 5 个方法 HEAD 注入
 * INVOKESTATIC {@code QuqiAgentRuntime.isInvincible}。
 *
 * <p>spec 5.1 节模板。setRemoved 走 {@link PlayerRemovalGuardTransformer} 因为 it's on Entity 不在此。
 */
public final class PlayerInvincibilityTransformer implements ClassFileTransformer {
    private static final String TARGET = "net/minecraft/world/entity/LivingEntity";
    private static final String RUNTIME = "com/quqi/quqimod/agent/QuqiAgentRuntime";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain pd, byte[] classfileBuffer) {
        if (!TARGET.equals(className)) return null;
        try {
            ClassReader cr = new ClassReader(classfileBuffer);
            ClassWriter cw = new SafeClassWriter(cr, ClassWriter.COMPUTE_FRAMES, loader);
            cr.accept(new Visitor(cw), 0);
            byte[] result = cw.toByteArray();
            AgentLog.info("transformed LivingEntity (" + result.length + " bytes)");
            return result;
        } catch (Throwable t) {
            AgentLog.error("transform LivingEntity failed", t);
            return null;
        }
    }

    private static final class Visitor extends ClassVisitor {
        Visitor(ClassVisitor next) { super(Opcodes.ASM9, next); }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor,
                                          String signature, String[] exceptions) {
            MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
            // 5 个目标方法(setRemoved 在 PlayerRemovalGuardTransformer)
            // 适配 mojang + SRG 双名
            if (matches(name, "setHealth", "m_21153_") && "(F)V".equals(descriptor)) {
                return new SetHealthVisitor(mv);
            }
            if (matches(name, "hurt", "m_6469_")
                    && "(Lnet/minecraft/world/damagesource/DamageSource;F)Z".equals(descriptor)) {
                return new DamageSourceGuardVisitor(mv, ReturnKind.RETURN_FALSE);
            }
            if (matches(name, "die", "m_6667_")
                    && "(Lnet/minecraft/world/damagesource/DamageSource;)V".equals(descriptor)) {
                return new DamageSourceGuardVisitor(mv, ReturnKind.RETURN_VOID);
            }
            if (matches(name, "getHealth", "m_21223_") && "()F".equals(descriptor)) {
                return new SimpleGuardVisitor(mv, ReturnKind.RETURN_MAX_HEALTH);
            }
            if (matches(name, "isDeadOrDying", "m_21224_") && "()Z".equals(descriptor)) {
                return new SimpleGuardVisitor(mv, ReturnKind.RETURN_FALSE);
            }
            return mv;
        }

        private static boolean matches(String name, String mojang, String srg) {
            return mojang.equals(name) || srg.equals(name);
        }
    }

    private enum ReturnKind { RETURN_VOID, RETURN_FALSE, RETURN_MAX_HEALTH }

    /** 通用 HEAD inject: ALOAD 0; INVOKESTATIC isInvincible; IFEQ continue; <return>; continue: */
    private static final class SimpleGuardVisitor extends MethodVisitor {
        private final ReturnKind kind;
        SimpleGuardVisitor(MethodVisitor mv, ReturnKind k) {
            super(Opcodes.ASM9, mv);
            this.kind = k;
        }
        @Override
        public void visitCode() {
            super.visitCode();
            Label continueLabel = new Label();
            com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, continueLabel);
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "isInvincible",
                "(Ljava/lang/Object;)Z", false);
            super.visitJumpInsn(Opcodes.IFEQ, continueLabel);
            switch (kind) {
                case RETURN_VOID:
                    super.visitInsn(Opcodes.RETURN);
                    break;
                case RETURN_FALSE:
                    super.visitInsn(Opcodes.ICONST_0);
                    super.visitInsn(Opcodes.IRETURN);
                    break;
                case RETURN_MAX_HEALTH:
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC,
                        RUNTIME, "invincibleHealth", "(Ljava/lang/Object;)F", false);
                    super.visitInsn(Opcodes.FRETURN);
                    break;
            }
            super.visitLabel(continueLabel);
        }
    }

    /** hurt/die HEAD: pass the player and current DamageSource to the source-aware guard. */
    private static final class DamageSourceGuardVisitor extends MethodVisitor {
        private final ReturnKind kind;

        DamageSourceGuardVisitor(MethodVisitor mv, ReturnKind kind) {
            super(Opcodes.ASM9, mv);
            this.kind = kind;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            Label continueLabel = new Label();
            com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, continueLabel);
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "blocksDamage",
                "(Ljava/lang/Object;Ljava/lang/Object;)Z", false);
            super.visitJumpInsn(Opcodes.IFEQ, continueLabel);
            if (kind == ReturnKind.RETURN_VOID) {
                super.visitInsn(Opcodes.RETURN);
            } else {
                super.visitInsn(Opcodes.ICONST_0);
                super.visitInsn(Opcodes.IRETURN);
            }
            super.visitLabel(continueLabel);
        }
    }

    /** setHealth: when invincible, block only writes that would lower health (heals pass). */
    private static final class SetHealthVisitor extends MethodVisitor {
        SetHealthVisitor(MethodVisitor mv) { super(Opcodes.ASM9, mv); }
        @Override
        public void visitCode() {
            super.visitCode();
            Label continueLabel = new Label();
            com.quqi.quqimod.agent.ReadyGate.emitSkipUnlessReady(mv, continueLabel);
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.FLOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, RUNTIME, "blocksHealthDecrease",
                "(Ljava/lang/Object;F)Z", false);
            super.visitJumpInsn(Opcodes.IFEQ, continueLabel);
            super.visitInsn(Opcodes.RETURN);
            super.visitLabel(continueLabel);
        }
    }
}

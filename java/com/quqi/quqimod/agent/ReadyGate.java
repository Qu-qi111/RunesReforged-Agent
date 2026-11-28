package com.quqi.quqimod.agent;

import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Handshake gate shared by every injected guard.
 *
 * <p>The agent runs before the game and before RunesReforged itself is loaded, so injected
 * code must never call into the mod unconditionally: if the mod is missing, or is a different
 * version than this agent, the call would fail with {@code NoClassDefFoundError} inside
 * vanilla methods. Instead every injected call site first reads the system property
 * {@link #READY_PROP}; only the mod sets it, and only after it has confirmed that the agent
 * API version ({@link #API_PROP}) matches. When the property is absent the injected code
 * is skipped and the original method runs untouched.
 *
 * <p>The gate uses {@code java.lang.System} only, which every class loader and module can see.
 */
public final class ReadyGate {
    private ReadyGate() {}

    /** Set by this agent in {@code premain}; read by the mod. */
    public static final String API_PROP = "quqimod.agent.api";
    /** Bump on any change to the injected call contract. The mod must expect the same value. */
    public static final String API_VERSION = "1";
    /** Set by the mod once it has verified {@link #API_PROP}; read by injected code. */
    public static final String READY_PROP = "quqimod.agent.ready";

    /**
     * Emits {@code if (System.getProperty(READY_PROP) == null) goto skip;}. Stack-neutral,
     * so the operand stack and locals at {@code skip} equal those at the current position.
     */
    public static void emitSkipUnlessReady(MethodVisitor mv, Label skip) {
        mv.visitLdcInsn(READY_PROP);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperty",
                "(Ljava/lang/String;)Ljava/lang/String;", false);
        mv.visitJumpInsn(Opcodes.IFNULL, skip);
    }
}

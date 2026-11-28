package com.quqi.quqimod.agent;

import java.lang.instrument.Instrumentation;

/**
 * Registers the transformers. They are added as the agent starts (before the game loads any
 * class), so every target class is rewritten as it is first defined and no retransform pass
 * is needed.
 */
public final class QuqiAgentInstaller {
    private QuqiAgentInstaller() {}

    public static void installAll(Instrumentation inst, boolean syncherGuard, boolean removalGuard) {
        inst.addTransformer(new com.quqi.quqimod.agent.transformer.PlayerInvincibilityTransformer(), true);
        if (syncherGuard) {
            inst.addTransformer(new com.quqi.quqimod.agent.transformer.SyncherDataGuardTransformer(), true);
        }
        if (removalGuard) {
            inst.addTransformer(new com.quqi.quqimod.agent.transformer.PlayerRemovalGuardTransformer(), true);
        }
    }
}

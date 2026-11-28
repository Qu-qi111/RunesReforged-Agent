package com.quqi.quqimod.agent;

import java.lang.instrument.Instrumentation;

/**
 * Entry point of the optional RunesReforged hardening agent.
 *
 * <p>Loaded only when the player explicitly adds {@code -javaagent:<this jar>} to the JVM
 * arguments. Options are passed after the equals sign, e.g.
 * {@code -javaagent:RunesReforged-Agent-1.0.0-1.20.1.jar=syncherGuard=true,removalGuard=true}.
 *
 * <p>The agent does nothing visible until RunesReforged itself starts and completes the
 * handshake described in {@link ReadyGate}. It makes no network connections and writes
 * nothing to disk; its only output is a few lines on stderr.
 */
public final class QuqiAgentEntry {
    private QuqiAgentEntry() {}

    public static void premain(String args, Instrumentation inst) {
        try {
            boolean syncherGuard = parseBoolFlag(args, "syncherGuard", true);
            boolean removalGuard = parseBoolFlag(args, "removalGuard", true);
            System.setProperty(ReadyGate.API_PROP, ReadyGate.API_VERSION);
            QuqiAgentInstaller.installAll(inst, syncherGuard, removalGuard);
            AgentLog.info("loaded (api=" + ReadyGate.API_VERSION + ", syncherGuard=" + syncherGuard
                    + ", removalGuard=" + removalGuard + "). Remove this -javaagent argument "
                    + "if you stop using RunesReforged.");
        } catch (Throwable t) {
            AgentLog.error("premain failed; running without hardening", t);
        }
    }

    private static boolean parseBoolFlag(String args, String key, boolean fallback) {
        if (args == null) return fallback;
        for (String kv : args.split(",")) {
            int eq = kv.indexOf('=');
            if (eq > 0 && key.equals(kv.substring(0, eq).trim())) {
                return Boolean.parseBoolean(kv.substring(eq + 1).trim());
            }
        }
        return fallback;
    }
}

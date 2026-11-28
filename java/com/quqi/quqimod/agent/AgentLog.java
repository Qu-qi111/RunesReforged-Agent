package com.quqi.quqimod.agent;

/**
 * Agent 内最小日志。Agent jar 在 System ClassLoader,不能 import log4j (在 mod classpath)。
 * 写 stderr 是 Forge 启动日志可见的最稳路径。
 */
public final class AgentLog {
    private AgentLog() {}

    private static final String PREFIX = "[QuqiAgent] ";

    public static void info(String msg) {
        System.err.println(PREFIX + msg);
    }

    public static void warn(String msg) {
        System.err.println(PREFIX + "WARN: " + msg);
    }

    public static void error(String msg, Throwable t) {
        System.err.println(PREFIX + "ERROR: " + msg);
        if (t != null) t.printStackTrace(System.err);
    }
}

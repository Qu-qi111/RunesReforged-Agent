package com.quqi.quqimod.agent;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ClassWriter used with {@code COMPUTE_FRAMES}. Common super classes are worked out by
 * reading class files as resources instead of loading classes: the agent transforms classes
 * while they are being defined, and loading them again from inside the transformer can fail
 * with circularity or duplicate-definition errors. When a class file cannot be found the
 * answer falls back to {@code java/lang/Object}.
 */
public final class SafeClassWriter extends ClassWriter {
    private static final String OBJECT = "java/lang/Object";

    /** Hierarchy facts per class name. {@code null} value is never stored (see {@link #NONE}). */
    private static final Map<String, Info> CACHE = new ConcurrentHashMap<>();
    private static final Info NONE = new Info(null, false);

    private record Info(String superName, boolean isInterface) {}

    private final ClassLoader loader;

    public SafeClassWriter(ClassReader cr, int flags, ClassLoader loader) {
        super(cr, flags);
        this.loader = loader;
    }

    @Override
    protected String getCommonSuperClass(String type1, String type2) {
        if (type1.equals(type2)) return type1;
        if (OBJECT.equals(type1) || OBJECT.equals(type2)) return OBJECT;
        Info a = info(type1);
        Info b = info(type2);
        if (a == NONE || b == NONE || a.isInterface() || b.isInterface()) return OBJECT;

        Set<String> ancestorsOfA = new HashSet<>(chain(type1));
        for (String t : chain(type2)) {
            if (ancestorsOfA.contains(t)) return t;
        }
        return OBJECT;
    }

    /** {@code type} followed by its super classes, ending with Object (or where the trail goes cold). */
    private List<String> chain(String type) {
        List<String> out = new ArrayList<>();
        String cur = type;
        for (int guard = 0; cur != null && guard < 64; guard++) {
            out.add(cur);
            Info i = info(cur);
            cur = (i == NONE) ? null : i.superName();
        }
        if (out.isEmpty() || !OBJECT.equals(out.get(out.size() - 1))) out.add(OBJECT);
        return out;
    }

    private Info info(String type) {
        Info cached = CACHE.get(type);
        if (cached != null) return cached;
        Info found = read(type);
        CACHE.put(type, found);
        return found;
    }

    private Info read(String type) {
        String resource = type + ".class";
        try (InputStream in = open(resource)) {
            if (in == null) return NONE;
            ClassReader cr = new ClassReader(in);
            return new Info(cr.getSuperName(), (cr.getAccess() & Opcodes.ACC_INTERFACE) != 0);
        } catch (Throwable t) {
            return NONE;
        }
    }

    private InputStream open(String resource) {
        InputStream in = null;
        if (loader != null) in = loader.getResourceAsStream(resource);
        if (in == null) in = ClassLoader.getSystemResourceAsStream(resource);
        return in;
    }
}

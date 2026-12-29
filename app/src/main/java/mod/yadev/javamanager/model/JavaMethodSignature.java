package mod.yadev.javamanager.model;

import java.util.List;

/**
 * Stable identity for a Java method declaration.
 *
 * The canonical key uses length-prefixed parameter types, avoiding ambiguity
 * when generic types contain commas, brackets, or nested declarations.
 */
public final class JavaMethodSignature {
    private final String className;
    private final String methodName;
    private final String canonicalKey;

    public JavaMethodSignature(
            String fullClassName,
            String methodName,
            List<String> parameterTypes) {
        this.className = fullClassName == null ? "" : fullClassName;
        this.methodName = methodName == null ? "" : methodName;
        StringBuilder key = new StringBuilder();
        appendPart(key, this.className);
        appendPart(key, this.methodName);
        int count = parameterTypes == null ? 0 : parameterTypes.size();
        key.append(count).append(':');
        if (parameterTypes != null) {
            for (String type : parameterTypes) appendPart(key, type == null ? "" : type);
        }
        this.canonicalKey = key.toString();
    }

    /** Returns the pre-stage-3 suffix format to preserve existing block IDs. */
    public static String legacySuffix(List<String> parameterTypes) {
        if (parameterTypes == null || parameterTypes.isEmpty()) return "";
        StringBuilder result = new StringBuilder("_");
        for (int i = 0; i < parameterTypes.size(); i++) {
            if (i > 0) result.append('_');
            result.append(parameterTypes.get(i));
        }
        return result.toString();
    }

    public String getCanonicalKey() {
        return canonicalKey;
    }

    /**
     * Deterministic suffix used only when two different signatures sanitize
     * to the same legacy block ID.
     */
    public String getCollisionSuffix() {
        return "_sig_" + Integer.toHexString(canonicalKey.hashCode());
    }

    private static void appendPart(StringBuilder out, String value) {
        out.append(value.length()).append(':').append(value);
    }
}

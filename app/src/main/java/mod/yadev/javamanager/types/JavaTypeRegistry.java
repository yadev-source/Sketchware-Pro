package mod.yadev.javamanager.types;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import mod.yadev.javamanager.resolver.JavaProjectClassIndex;


/**
 * Central registry for Java-to-Sketchware type mappings used by Java Manager.
 *
 * This registry intentionally preserves the type mappings supported by the
 * original JavaManagerBlocks implementation.
 */
public final class JavaTypeRegistry {

    private static final Map<String, JavaTypeInfo> TYPES;

    static {
        Map<String, JavaTypeInfo> types = new HashMap<>();

        register(types, info("void", " ", "", null, "", false),
                "void");

        register(types, info("String", "s", "", "%s", "", false),
                "String", "java.lang.String");
        register(types, info("CharSequence", "s", "", "%s", "", false),
                "CharSequence", "java.lang.CharSequence");

        register(types, info("boolean", "b", "", "%b", "", false),
                "boolean", "Boolean", "java.lang.Boolean");

        register(types, info("byte", "d", "", "%d", "(byte)", false),
                "byte", "Byte", "java.lang.Byte");
        register(types, info("short", "d", "", "%d", "(short)", false),
                "short", "Short", "java.lang.Short");
        register(types, info("int", "d", "", "%d", "(int)", false),
                "int", "Integer", "java.lang.Integer");
        register(types, info("long", "d", "", "%d", "(long)", false),
                "long", "Long", "java.lang.Long");
        register(types, info("float", "d", "", "%d", "(float)", false),
                "float", "Float", "java.lang.Float");
        register(types, info("double", "d", "", "%d", "(double)", false),
                "double", "Double", "java.lang.Double");
        register(types, info("Number", "d", "", "%d", "(double)", false),
                "Number", "java.lang.Number");

        register(types, info("HashMap<String,Object>", "a", "HashMap<String,Object>", "%m.varMap", "", false),
                "HashMap<String,Object>", "java.util.HashMap<String,Object>");
        register(types, info("Map<String,Object>", "a", "Map<String,Object>", "%m.varMap", "", false),
                "Map<String,Object>", "java.util.Map<String,Object>");

        register(types, info("List<String>", "l", "List String", "%m.listStr", "", false),
                "List<String>", "ArrayList<String>", "java.util.List<String>", "java.util.ArrayList<String>");
        register(types, info("List<Double>", "l", "List Number", "%m.listInt", "", false),
                "List<Double>", "ArrayList<Double>", "java.util.List<Double>", "java.util.ArrayList<Double>");
        register(types, info("List<HashMap<String,Object>>", "l", "List Map", "%m.listMap", "", false),
                "List<HashMap<String,Object>>", "ArrayList<HashMap<String,Object>>", "java.util.List<java.util.HashMap<String,Object>>", "java.util.ArrayList<java.util.HashMap<String,Object>>");

        register(types, info("Context", null, "", null, "", true),
                "Context", "android.content.Context");

        TYPES = Collections.unmodifiableMap(types);
    }

    private JavaTypeRegistry() {}

    private static JavaTypeInfo info(
            String javaType,
            String blockType,
            String typeName,
            String placeholder,
            String cast,
            boolean contextType) {
        return new JavaTypeInfo(
                javaType, blockType, typeName, placeholder, cast, contextType);
    }

    private static void register(
            Map<String, JavaTypeInfo> types,
            JavaTypeInfo info,
            String... aliases) {
        for (String alias : aliases) {
            types.put(normalize(alias), info);
        }
    }

    /** Returns registered type information, or null when the type is unknown. */
    public static JavaTypeInfo find(String javaType) {
        if (javaType == null) return null;
        return TYPES.get(normalize(javaType));
    }

    /**
     * Resolves a method return type. Unknown return types retain the legacy
     * variable-like block behavior (type "v", custom type name).
     */
    public static JavaTypeInfo forReturnType(String javaType) {
        String normalized = normalize(javaType);
        JavaTypeInfo info = TYPES.get(normalized);
        if (info != null) {
            if (info.isContextType()) return unknownReturnType(normalized);
            return info;
        }
        return unknownReturnType(normalized);
    }

    /** Returns a registered type only when it can be used as a parameter socket. */
    public static JavaTypeInfo forParameterType(String javaType) {
        JavaTypeInfo info = find(javaType);
        if (info == null || info.getParameterPlaceholder() == null) return null;
        return info;
    }

    /**
     * Resolves a scalar project class as a native Sketchware menu socket carrying
     * the project's fully-qualified Java type.
     *
     * The bundled Rs implementation only creates interactive Ss sockets for
     * the built-in %b, %d, %m and %s prefixes. Using %m therefore keeps the
     * input interactive while Gx retains the FQN as the parameter type.
     */
    public static JavaTypeInfo forProjectParameterType(
            String javaType, JavaProjectClassIndex projectIndex) {
        String normalized = normalize(javaType);
        if (projectIndex == null || normalized.isEmpty()
                || normalized.indexOf('<') >= 0 || normalized.indexOf('>') >= 0
                || normalized.indexOf('[') >= 0 || normalized.indexOf(']') >= 0
                || !projectIndex.containsFullName(normalized)) {
            return null;
        }
        return info(normalized, "v", normalized, "%m." + normalized, "", false);
    }

    /** True when the parameter is supplied automatically by the generated Activity. */
    public static boolean isContextType(String javaType) {
        JavaTypeInfo info = find(javaType);
        return info != null && info.isContextType();
    }

    public static String normalize(String javaType) {
        return javaType == null ? "" : javaType.replaceAll("\\s+", "");
    }

    private static JavaTypeInfo unknownReturnType(String normalized) {
        String typeName = normalized == null ? "" : normalized;
        return info(typeName, "v", typeName, null, "", false);
    }
}

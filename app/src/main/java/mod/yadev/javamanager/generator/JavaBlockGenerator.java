package mod.yadev.javamanager.generator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.model.JavaMethodSignature;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.types.JavaTypeInfo;
import mod.yadev.javamanager.types.JavaTypeRegistry;
import mod.yadev.javamanager.resolver.JavaProjectClassIndex;

/**
 * Converts parsed Java method metadata into a Sketchware block definition.
 *
 * This class owns block presentation and generated Java call formatting.
 * Source discovery, parsing, cache management and collision resolution remain
 * responsibilities of JavaManagerBlocks.
 */
public final class JavaBlockGenerator {

    private static final String BLOCK_COLOR = "#7B1FA2";

    private JavaBlockGenerator() {}

    /**
     * Generates a block definition, or null when the method cannot be represented.
     *
     * @param className simple Java class name used in the palette label
     * @param fullClassName fully-qualified Java class name used in generated code
     * @param method parsed immutable method metadata
     * @param canCreateDefaultInstance whether a no-argument constructor is available
     * @param canCreateContextInstance whether a Context constructor is available
     * @param blockName resolved unique block identifier
     * @param signature method signature used for stable metadata
     */
    public static HashMap<String, Object> generate(
            String className,
            String fullClassName,
            JavaMethodInfo method,
            boolean canCreateDefaultInstance,
            boolean canCreateContextInstance,
            String blockName,
            JavaMethodSignature signature,
            String legacySignature) {
        return generate(className, fullClassName, method, canCreateDefaultInstance,
                canCreateContextInstance, blockName, signature, legacySignature, null);
    }

    public static HashMap<String, Object> generate(
            String className,
            String fullClassName,
            JavaMethodInfo method,
            boolean canCreateDefaultInstance,
            boolean canCreateContextInstance,
            String blockName,
            JavaMethodSignature signature,
            String legacySignature,
            JavaProjectClassIndex projectIndex) {
        if (isEmpty(className) || isEmpty(fullClassName) || method == null
                || isEmpty(blockName) || signature == null) {
            return null;
        }

        boolean isStatic = method.isStatic();
        if (!isStatic && !canCreateDefaultInstance && !canCreateContextInstance) {
            return null;
        }

        ArrayList<String> specParts = new ArrayList<>();
        ArrayList<String> codeArgs = new ArrayList<>();
        List<JavaParameterParser.ParameterInfo> parameters = method.getParameters();

        for (int parameterIndex = 0; parameterIndex < parameters.size(); parameterIndex++) {
            JavaParameterParser.ParameterInfo parameter = parameters.get(parameterIndex);
            if (parameter == null) return null;

            // Context is supplied by the generated Activity, not exposed as a socket.
            if (JavaTypeRegistry.isContextType(parameter.type)) {
                codeArgs.add("getApplicationContext()");
                continue;
            }

            JavaTypeInfo parameterType =
                    JavaTypeRegistry.forParameterType(parameter.type);
            if (parameterType == null) {
                parameterType = JavaTypeRegistry.forProjectParameterType(
                        parameter.type, projectIndex);
            }
            if (parameterType == null) return null;

            String placeholder = parameterType.getParameterPlaceholder();
            // BlockUtil parses custom menu variable specs as
            // %m.<typeName>.<variableName>. A project FQN must remain in the
            // middle segment; the parameter name occupies the final segment.
            if (projectIndex != null
                    && "v".equals(parameterType.getBlockType())
                    && projectIndex.containsFullName(parameterType.getTypeName())) {
                placeholder = "%m." + parameterType.getTypeName()
                        + "." + parameter.name;
            }
            specParts.add(parameter.name + " " + placeholder);
            // Keep the original Java parameter index because Context parameters
            // are hidden from the block but still occupy a Java call position.
            codeArgs.add(parameterType.formatArgument(parameterIndex + 1));
        }

        JavaTypeInfo returnTypeInfo = JavaTypeRegistry.forReturnType(method.getReturnType());
        if (returnTypeInfo == null || returnTypeInfo.getBlockType() == null) return null;

        StringBuilder spec = new StringBuilder(className)
                .append(".").append(method.getMethodName());
        for (String part : specParts) spec.append(" ").append(part);

        String receiver = isStatic
                ? fullClassName
                : (canCreateContextInstance
                        ? "new " + fullClassName + "(getApplicationContext())"
                        : "new " + fullClassName + "()");

        String code = receiver + "." + method.getMethodName()
                + "(" + join(codeArgs, ", ") + ")";
        if (" ".equals(returnTypeInfo.getBlockType())) code += ";";

        HashMap<String, Object> definition = new HashMap<>();
        definition.put("name", blockName);
        definition.put("type", returnTypeInfo.getBlockType());
        definition.put("typeName", returnTypeInfo.getTypeName());
        definition.put("code", code);
        definition.put("color", BLOCK_COLOR);
        definition.put("palette", "-1");
        definition.put("spec", spec.toString());
        definition.put("javaClassName", className);
        definition.put("javaFullClassName", fullClassName);
        definition.put("javaMethodName", method.getMethodName());
        definition.put("javaStatic", isStatic);
        definition.put("javaSignature", legacySignature);
        definition.put("javaCanonicalSignature", signature.getCanonicalKey());
        return definition;
    }

    private static String join(List<String> values, String separator) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) result.append(separator);
            result.append(values.get(i));
        }
        return result.toString();
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }
}

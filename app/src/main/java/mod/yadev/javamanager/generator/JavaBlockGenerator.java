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
 * Instance methods receive an explicit project-object receiver socket. This
 * makes generated blocks operate on the selected field instead of constructing
 * a new object for every call.
 */
public final class JavaBlockGenerator {

    private static final String BLOCK_COLOR = "#7B1FA2";

    private JavaBlockGenerator() {}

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
        ArrayList<String> specParts = new ArrayList<>();
        ArrayList<String> codeArgs = new ArrayList<>();
        int socketIndex = 1;

        if (!isStatic) {
            JavaTypeInfo receiverType =
                    JavaTypeRegistry.forProjectParameterType(fullClassName, projectIndex);
            if (receiverType == null) return null;

            // Native menu sockets compare their class metadata exactly.
            // Use the unique simple project type here; the generator retains
            // the full class name separately for Java source generation.
            specParts.add("this %m." + nativeProjectMenuType(fullClassName, projectIndex));
            codeArgs.add(receiverType.formatArgument(socketIndex++));
        }

        List<JavaParameterParser.ParameterInfo> parameters = method.getParameters();
        for (JavaParameterParser.ParameterInfo parameter : parameters) {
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

            String parameterPlaceholder = parameterType.getParameterPlaceholder();
            if (projectIndex != null
                    && projectIndex.containsFullName(parameterType.getJavaType())) {
                parameterPlaceholder = "%m."
                        + nativeProjectMenuType(parameterType.getJavaType(), projectIndex);
            }
            specParts.add(parameter.name + " " + parameterPlaceholder);
            codeArgs.add(parameterType.formatArgument(socketIndex++));
        }

        JavaTypeInfo returnTypeInfo =
                JavaTypeRegistry.forReturnType(method.getReturnType());
        if (returnTypeInfo == null || returnTypeInfo.getBlockType() == null) return null;

        StringBuilder spec = new StringBuilder(className)
                .append(".").append(method.getMethodName());
        for (String part : specParts) spec.append(" ").append(part);

        String receiver = isStatic ? fullClassName : codeArgs.remove(0);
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

    private static String nativeProjectMenuType(
            String fullClassName, JavaProjectClassIndex projectIndex) {
        if (projectIndex == null || isEmpty(fullClassName)) return fullClassName;
        int separator = fullClassName.lastIndexOf('.');
        String simpleName = separator >= 0
                ? fullClassName.substring(separator + 1) : fullClassName;
        if (projectIndex.findAllBySimpleName(simpleName).size() == 1) {
            return simpleName;
        }
        return fullClassName.replace('.', '~');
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

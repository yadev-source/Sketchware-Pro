package mod.yadev.javamanager.diagnostics;

import java.util.List;

import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.types.JavaTypeInfo;
import mod.yadev.javamanager.types.JavaTypeRegistry;

/**
 * Validates whether parsed Java methods can be represented by Java Manager.
 */
public final class JavaMethodValidator {

    private JavaMethodValidator() {}

    /**
     * Returns null when the method is eligible for block generation.
     * Constructor availability is deliberately not checked: instance methods
     * now receive an existing project object through a receiver socket.
     */
    public static JavaMethodDiagnostic validate(
            String sourceFile,
            String className,
            JavaMethodInfo method,
            boolean canCreateDefaultInstance,
            boolean canCreateContextInstance) {
        if (method == null) {
            return diagnostic("METHOD_METADATA_MISSING", sourceFile, className, "",
                    "Method metadata could not be created.");
        }

        String methodName = method.getMethodName();
        List<JavaParameterParser.ParameterInfo> parameters = method.getParameters();
        for (int i = 0; i < parameters.size(); i++) {
            JavaParameterParser.ParameterInfo parameter = parameters.get(i);
            if (parameter == null) {
                return diagnostic("PARAMETER_METADATA_INVALID", sourceFile,
                        className, methodName,
                        "Parameter #" + (i + 1) + " could not be parsed.");
            }

            if (JavaTypeRegistry.isContextType(parameter.type)) continue;

            JavaTypeInfo type = JavaTypeRegistry.forParameterType(parameter.type);
            if (type == null) {
                return diagnostic("UNSUPPORTED_PARAMETER_TYPE", sourceFile,
                        className, methodName,
                        "Parameter '" + parameter.name + "' uses unsupported type '"
                                + parameter.type + "'.");
            }
        }

        return null;
    }

    public static JavaMethodDiagnostic parameterParseFailure(
            String sourceFile,
            String className,
            String methodName,
            int parameterIndex,
            String rawParameter) {
        String value = rawParameter == null ? "" : rawParameter.trim();
        return diagnostic("PARAMETER_PARSE_FAILED", sourceFile, className, methodName,
                "Parameter #" + parameterIndex + " could not be parsed: '" + value + "'.");
    }

    private static JavaMethodDiagnostic diagnostic(
            String code,
            String sourceFile,
            String className,
            String methodName,
            String message) {
        return new JavaMethodDiagnostic(
                JavaMethodDiagnostic.Severity.WARNING,
                code,
                sourceFile,
                className,
                methodName,
                message);
    }
}

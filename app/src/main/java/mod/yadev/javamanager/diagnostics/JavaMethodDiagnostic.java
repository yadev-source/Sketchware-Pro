package mod.yadev.javamanager.diagnostics;

/**
 * Immutable explanation of a Java method that could not be exposed as a block.
 */
public final class JavaMethodDiagnostic {

    public enum Severity {
        INFO,
        WARNING,
        ERROR
    }

    private final Severity severity;
    private final String code;
    private final String sourceFile;
    private final String className;
    private final String methodName;
    private final String message;

    public JavaMethodDiagnostic(
            Severity severity,
            String code,
            String sourceFile,
            String className,
            String methodName,
            String message) {
        this.severity = severity == null ? Severity.WARNING : severity;
        this.code = safe(code);
        this.sourceFile = safe(sourceFile);
        this.className = safe(className);
        this.methodName = safe(methodName);
        this.message = safe(message);
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getCode() {
        return code;
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public String getClassName() {
        return className;
    }

    public String getMethodName() {
        return methodName;
    }

    public String getMessage() {
        return message;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    @Override
    public String toString() {
        StringBuilder result = new StringBuilder();
        result.append(severity).append(" [").append(code).append("] ");
        if (!sourceFile.isEmpty()) result.append(sourceFile).append(": ");
        if (!className.isEmpty()) result.append(className);
        if (!methodName.isEmpty()) result.append(".").append(methodName);
        if (!message.isEmpty()) result.append(" - ").append(message);
        return result.toString();
    }
}

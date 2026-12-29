package mod.yadev.javamanager.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import mod.yadev.javamanager.parser.JavaMethodParser;
import mod.yadev.javamanager.parser.JavaParameterParser;

/**
 * Immutable method metadata used by Java Manager before block generation.
 */
public final class JavaMethodInfo {
    private final String modifiers;
    private final String returnType;
    private final String methodName;
    private final List<JavaParameterParser.ParameterInfo> parameters;

    public JavaMethodInfo(
            String modifiers,
            String returnType,
            String methodName,
            List<JavaParameterParser.ParameterInfo> parameters) {
        this.modifiers = modifiers == null ? "" : modifiers.trim();
        this.returnType = returnType == null ? "" : returnType.trim();
        this.methodName = methodName == null ? "" : methodName.trim();
        ArrayList<JavaParameterParser.ParameterInfo> copy = new ArrayList<>();
        if (parameters != null) copy.addAll(parameters);
        this.parameters = Collections.unmodifiableList(copy);
    }

    public static JavaMethodInfo from(
            JavaMethodParser.MethodInfo method,
            List<JavaParameterParser.ParameterInfo> parameters) {
        if (method == null) return null;
        return new JavaMethodInfo(
                method.modifiers, method.returnType, method.methodName, parameters);
    }

    public String getModifiers() {
        return modifiers;
    }

    public String getReturnType() {
        return returnType;
    }

    public String getMethodName() {
        return methodName;
    }

    public List<JavaParameterParser.ParameterInfo> getParameters() {
        return parameters;
    }

    public boolean isStatic() {
        return containsModifier("static");
    }

    public boolean isAbstract() {
        return containsModifier("abstract");
    }

    private boolean containsModifier(String modifier) {
        for (String value : modifiers.split("\\s+")) {
            if (modifier.equals(value)) return true;
        }
        return false;
    }
}

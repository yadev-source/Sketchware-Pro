package mod.yadev.javamanager.generator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.resolver.JavaProjectClassIndex;
import mod.yadev.javamanager.types.JavaTypeInfo;
import mod.yadev.javamanager.types.JavaTypeRegistry;

/** Generates statement blocks that assign a newly constructed project object. */
public final class JavaConstructorBlockGenerator {
    private JavaConstructorBlockGenerator() {}

    public static HashMap<String, Object> generate(
            String className, String fullClassName,
            List<JavaParameterParser.ParameterInfo> parameters,
            String blockName, JavaProjectClassIndex projectIndex) {
        if (empty(className) || empty(fullClassName) || empty(blockName)
                || parameters == null) return null;
        if (JavaTypeRegistry.forProjectParameterType(fullClassName, projectIndex) == null) {
            return null;
        }

        StringBuilder spec = new StringBuilder("new %m.")
                .append(menuType(fullClassName, projectIndex));
        ArrayList<String> args = new ArrayList<>();
        int socket = 2;
        for (JavaParameterParser.ParameterInfo parameter : parameters) {
            if (parameter == null) return null;
            if (JavaTypeRegistry.isContextType(parameter.type)) {
                args.add("getApplicationContext()");
                continue;
            }
            JavaTypeInfo type = JavaTypeRegistry.forParameterType(parameter.type);
            if (type == null) {
                type = JavaTypeRegistry.forProjectParameterType(
                        parameter.type, projectIndex);
            }
            if (type == null || type.getParameterPlaceholder() == null) return null;
            spec.append(" ").append(parameter.name).append(" ")
                    .append(type.getParameterPlaceholder());
            args.add(type.formatArgument(socket++));
        }

        StringBuilder code = new StringBuilder("%1$s = new ")
                .append(className).append("(");
        for (int i = 0; i < args.size(); i++) {
            if (i > 0) code.append(", ");
            code.append(args.get(i));
        }
        code.append(");");

        HashMap<String, Object> definition = new HashMap<>();
        definition.put("name", blockName);
        definition.put("type", " ");
        definition.put("typeName", "");
        definition.put("code", code.toString());
        definition.put("color", "#7B1FA2");
        definition.put("palette", "-1");
        definition.put("spec", spec.toString());
        definition.put("javaClassName", className);
        definition.put("javaFullClassName", fullClassName);
        definition.put("javaConstructor", true);
        return definition;
    }

    private static String menuType(String fullName, JavaProjectClassIndex index) {
        int dot = fullName.lastIndexOf('.');
        String simple = dot < 0 ? fullName : fullName.substring(dot + 1);
        return index != null && index.findAllBySimpleName(simple).size() > 1
                ? fullName.replace('.', '~') : simple;
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }
}

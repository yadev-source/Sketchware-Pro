package mod.yadev.javamanager.resolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.parser.JavaSourceParser;

/**
 * Resolves source-level Java type names using imports, package scope and
 * class-level generic bounds. It deliberately resolves only types whose
 * identity is unambiguous; unknown types retain their qualified identity.
 */
public final class JavaTypeResolver {

    private static final Pattern IMPORT = Pattern.compile(
            "(?m)^\\s*import\\s+(?!static\\s+)([\\w.*]+)\\s*;");
    private static final String[] JAVA_LANG = {
            "String", "CharSequence", "Boolean", "Byte", "Short", "Integer",
            "Long", "Float", "Double", "Number", "Object"
    };
    private final String packageName;
    private final JavaProjectClassIndex projectIndex;
    private final Map<String, String> explicitImports = new HashMap<>();
    private final List<String> wildcardImports = new ArrayList<>();
    private final Map<String, String> typeVariableBounds = new HashMap<>();

    private JavaTypeResolver(String source, String packageName, String className,
            JavaProjectClassIndex projectIndex) {
        this.packageName = packageName == null ? "" : packageName;
        this.projectIndex = projectIndex;
        String code = JavaSourceParser.maskCommentsAndLiterals(source);
        Matcher imports = IMPORT.matcher(code);
        while (imports.find()) {
            String value = imports.group(1);
            if (value.endsWith(".*")) wildcardImports.add(value.substring(0, value.length() - 2));
            else {
                int dot = value.lastIndexOf('.');
                if (dot >= 0) explicitImports.put(value.substring(dot + 1), value);
            }
        }
        readClassTypeVariables(code, className);
    }

    public static JavaTypeResolver fromSource(
            String source, String packageName, String className) {
        return new JavaTypeResolver(source, packageName, className, null);
    }

    public static JavaTypeResolver fromSource(
            String source, String packageName, String className,
            JavaProjectClassIndex projectIndex) {
        return new JavaTypeResolver(source, packageName, className, projectIndex);
    }

    /** Returns true when a canonical type names a class in this project. */
    public boolean isProjectType(String canonicalType) {
        return projectIndex != null
                && canonicalType != null
                && projectIndex.containsFullName(canonicalType.replaceAll("\\s+", ""));
    }

    /** Returns all project classes in stable FQN order for palette construction. */
    public List<JavaProjectClassIndex.ClassEntry> getProjectClasses() {
        return projectIndex == null
                ? java.util.Collections.<JavaProjectClassIndex.ClassEntry>emptyList()
                : projectIndex.getAllClasses();
    }

    /** Returns whether an indexed project type is assignable to expectedType. */
    public boolean isAssignableTo(String actualType, String expectedType) {
        if (actualType == null || expectedType == null) return false;
        String actual = resolveType(actualType);
        String expected = resolveType(expectedType);
        if (actual == null || expected == null) return false;
        if (actual.equals(expected)) return true;
        return projectIndex != null && projectIndex.isAssignableTo(actual, expected);
    }

    /**
     * Returns a canonical type suitable for the type registry, or null when
     * a simple name is ambiguous between wildcard imports.
     */
    public String resolveType(String sourceType) {
        if (sourceType == null || sourceType.trim().isEmpty()) return null;
        String type = sourceType.trim().replaceAll("\\s+", "");
        int dimensions = 0;
        while (type.endsWith("[]")) {
            dimensions++;
            type = type.substring(0, type.length() - 2);
        }
        if (type.endsWith("...")) {
            dimensions++;
            type = type.substring(0, type.length() - 3);
        }

        String resolved;
        int genericStart = type.indexOf('<');
        if (genericStart >= 0 && type.endsWith(">")) {
            String rawName = type.substring(0, genericStart);
            String resolvedRaw = resolveName(rawName);
            if (resolvedRaw == null) return null;
            String inner = type.substring(genericStart + 1, type.length() - 1);
            ArrayList<String> arguments = JavaParameterParser.split(inner);
            ArrayList<String> resolvedArguments = new ArrayList<>();
            for (String argument : arguments) {
                String item = resolveType(argument);
                if (item == null) return null;
                resolvedArguments.add(item);
            }
            resolved = resolvedRaw + "<" + join(resolvedArguments) + ">";
        } else {
            resolved = resolveName(type);
        }
        if (resolved == null) return null;
        StringBuilder result = new StringBuilder(resolved);
        for (int i = 0; i < dimensions; i++) result.append("[]");
        return result.toString();
    }

    private String resolveName(String name) {
        if (name == null || name.isEmpty()) return null;
        if (isPrimitive(name) || "?".equals(name)) return name;

        String bound = typeVariableBounds.get(name);
        if (bound != null) return resolveType(bound);

        if (name.indexOf('.') >= 0) return canonicalKnownQualified(name);

        String imported = explicitImports.get(name);
        if (imported != null) return canonicalKnownQualified(imported);

        if (projectIndex != null) {
            JavaProjectClassIndex.ClassEntry samePackage =
                    projectIndex.findInPackage(packageName, name);
            if (samePackage != null) return samePackage.fullName;
        }

        ArrayList<String> candidates = new ArrayList<>();
        if (isIn(name, JAVA_LANG)) candidates.add("java.lang." + name);
        if ("Context".equals(name)) candidates.add("android.content.Context");
        for (String wildcard : wildcardImports) {
            String candidate = wildcard + "." + name;
            if (isKnownQualified(candidate) && !candidates.contains(candidate)) {
                candidates.add(candidate);
            }
            if (projectIndex != null) {
                JavaProjectClassIndex.ClassEntry projectClass =
                        projectIndex.findInPackage(wildcard, name);
                if (projectClass != null && !candidates.contains(projectClass.fullName)) {
                    candidates.add(projectClass.fullName);
                }
            }
        }
        if (candidates.size() > 1) return null;
        if (candidates.size() == 1) return canonicalKnownQualified(candidates.get(0));

        if (projectIndex != null) {
            List<JavaProjectClassIndex.ClassEntry> matches =
                    projectIndex.findAllBySimpleName(name);
            if (matches.size() == 1) return matches.get(0).fullName;
            if (matches.size() > 1) return null;
        }

        // Keep unresolved same-package names qualified for stable identity.
        return packageName.isEmpty() ? name : packageName + "." + name;
    }

    private String canonicalKnownQualified(String name) {
        if ("java.lang.String".equals(name)) return "String";
        if ("java.lang.CharSequence".equals(name)) return "CharSequence";
        if ("java.lang.Boolean".equals(name)) return "Boolean";
        if ("java.lang.Byte".equals(name)) return "Byte";
        if ("java.lang.Short".equals(name)) return "Short";
        if ("java.lang.Integer".equals(name)) return "Integer";
        if ("java.lang.Long".equals(name)) return "Long";
        if ("java.lang.Float".equals(name)) return "Float";
        if ("java.lang.Double".equals(name)) return "Double";
        if ("java.lang.Number".equals(name)) return "Number";
        if ("java.lang.Object".equals(name)) return "Object";
        if ("java.util.List".equals(name)) return "List";
        if ("java.util.ArrayList".equals(name)) return "ArrayList";
        if ("java.util.Map".equals(name)) return "Map";
        if ("java.util.HashMap".equals(name)) return "HashMap";
        if ("android.content.Context".equals(name)) return "Context";
        return name;
    }

    private boolean isKnownQualified(String name) {
        return name.startsWith("java.lang.") || name.startsWith("java.util.")
                || "android.content.Context".equals(name);
    }

    private void readClassTypeVariables(String source, String className) {
        if (className == null || className.isEmpty()) return;
        Matcher matcher = Pattern.compile("\\bclass\\s+" + Pattern.quote(className)
                + "\\s*<").matcher(source);
        if (!matcher.find()) return;
        int open = source.indexOf('<', matcher.start());
        int close = matchingAngle(source, open);
        if (close < 0) return;
        for (String declaration : JavaParameterParser.split(
                source.substring(open + 1, close))) {
            String value = declaration.trim();
            Matcher variable = Pattern.compile(
                    "^([A-Za-z_$][\\w$]*)(?:\\s+extends\\s+(.+))?$").matcher(value);
            if (!variable.matches()) continue;
            String bound = variable.group(2);
            if (bound != null) {
                int intersection = bound.indexOf('&');
                if (intersection >= 0) bound = bound.substring(0, intersection);
                typeVariableBounds.put(variable.group(1), bound.trim());
            }
        }
    }

    private static int matchingAngle(String source, int open) {
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '<') depth++;
            else if (c == '>' && --depth == 0) return i;
        }
        return -1;
    }

    private static boolean isPrimitive(String name) {
        return "void".equals(name) || "boolean".equals(name) || "byte".equals(name)
                || "short".equals(name) || "int".equals(name) || "long".equals(name)
                || "float".equals(name) || "double".equals(name) || "char".equals(name);
    }

    private static boolean isIn(String value, String[] values) {
        for (String item : values) if (item.equals(value)) return true;
        return false;
    }

    private static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) result.append(',');
            result.append(values.get(i));
        }
        return result.toString();
    }
}

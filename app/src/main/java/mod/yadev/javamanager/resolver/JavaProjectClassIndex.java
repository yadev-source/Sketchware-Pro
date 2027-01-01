package mod.yadev.javamanager.resolver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mod.yadev.javamanager.parser.JavaClassParser;
import mod.yadev.javamanager.parser.JavaCallbackInterfaceParser;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.parser.JavaSourceParser;

/**
 * Project-wide index of Java classes and their source dependencies.
 *
 * The index is built once for a project scan and shared by every per-file
 * JavaTypeResolver. It does not attempt to resolve classes from external
 * libraries or Android framework bytecode.
 */
public final class JavaProjectClassIndex {

    public static final class ClassEntry {
        public final String packageName;
        public final String simpleName;
        public final String fullName;
        public final String sourcePath;

        private ClassEntry(String packageName, String simpleName,
                String fullName, String sourcePath) {
            this.packageName = safe(packageName);
            this.simpleName = safe(simpleName);
            this.fullName = safe(fullName);
            this.sourcePath = safe(sourcePath);
        }
    }

    private final Map<String, ClassEntry> byFullName = new HashMap<>();
    private final Map<String, List<ClassEntry>> bySimpleName = new HashMap<>();
    private final Map<String, Set<String>> dependencies = new HashMap<>();
    // Direct superclass and interface edges only; dependencies also contains
    // ordinary field/method references and must not be used for assignability.
    private final Map<String, Set<String>> supertypes = new HashMap<>();
    private final Map<String, List<JavaCallbackInterfaceParser.CallbackInterface>>
            callbacksByFullName = new HashMap<>();
    private final Map<String, List<JavaCallbackInterfaceParser.CallbackInterface>>
            callbacksBySimpleName = new HashMap<>();
    private final Map<String, String> callbackSourcePaths = new HashMap<>();

    public void addClass(String packageName, String simpleName,
            String fullName, String sourcePath) {
        if (isEmpty(simpleName) || isEmpty(fullName)) return;
        ClassEntry entry = new ClassEntry(packageName, simpleName, fullName, sourcePath);
        ClassEntry previous = byFullName.put(fullName, entry);
        if (previous != null) removeSimpleEntry(previous);

        List<ClassEntry> entries = bySimpleName.get(simpleName);
        if (entries == null) {
            entries = new ArrayList<>();
            bySimpleName.put(simpleName, entries);
        }
        entries.add(entry);
    }

    public void addParsedSource(String source, String fileName, String sourcePath) {
        TypeDeclaration declaration = findTypeDeclaration(source, fileName);
        if (declaration != null) {
            addClass(declaration.packageName, declaration.simpleName,
                    declaration.fullName, sourcePath);
        }

        // Index callback declarations from every project source, not only the
        // source file that declares the method consuming the callback.
        for (JavaCallbackInterfaceParser.CallbackInterface callback
                : JavaCallbackInterfaceParser.parse(source)) {
            String fullName = callback.qualifiedName;
            List<JavaCallbackInterfaceParser.CallbackInterface> fullMatches =
                    callbacksByFullName.get(fullName);
            if (fullMatches == null) {
                fullMatches = new ArrayList<>();
                callbacksByFullName.put(fullName, fullMatches);
            }
            fullMatches.add(callback);

            List<JavaCallbackInterfaceParser.CallbackInterface> simpleMatches =
                    callbacksBySimpleName.get(callback.name);
            if (simpleMatches == null) {
                simpleMatches = new ArrayList<>();
                callbacksBySimpleName.put(callback.name, simpleMatches);
            }
            simpleMatches.add(callback);
            callbackSourcePaths.put(fullName, safe(sourcePath));
        }
    }

    public List<JavaCallbackInterfaceParser.CallbackInterface> findCallbacksByFullName(
            String fullName) {
        List<JavaCallbackInterfaceParser.CallbackInterface> values =
                callbacksByFullName.get(fullName);
        return values == null
                ? Collections.<JavaCallbackInterfaceParser.CallbackInterface>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(values));
    }

    public List<JavaCallbackInterfaceParser.CallbackInterface> findCallbacksBySimpleName(
            String simpleName) {
        List<JavaCallbackInterfaceParser.CallbackInterface> values =
                callbacksBySimpleName.get(simpleName);
        return values == null
                ? Collections.<JavaCallbackInterfaceParser.CallbackInterface>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(values));
    }

    public String getCallbackSourcePath(String fullName) {
        return callbackSourcePaths.get(fullName);
    }

    /**
     * Indexes project-local superclass and interface relationships after all
     * source classes have been registered.
     */
    public void addDeclaredRelationships(String source, String fileName) {
        TypeDeclaration info = findTypeDeclaration(source, fileName);
        if (info == null) return;

        String code = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        Pattern declaration = Pattern.compile("\\b" + info.kind + "\\s+"
                + Pattern.quote(info.simpleName) + "\\b([^\\{]*)\\{");
        Matcher headerMatcher = declaration.matcher(code);
        if (!headerMatcher.find()) return;
        String header = headerMatcher.group(1);
        JavaTypeResolver resolver = JavaTypeResolver.fromSource(
                source, info.packageName, info.simpleName, this);

        if ("class".equals(info.kind)) {
            Matcher parent = Pattern.compile(
                    "\\bextends\\s+([\\w.$]+(?:\\s*<[^{};]+>)?)").matcher(header);
            if (parent.find()) {
                String resolved = resolver.resolveType(parent.group(1));
                if (resolved != null) addSupertype(info.fullName, resolved);
            }

            Matcher interfaces = Pattern.compile(
                    "\\bimplements\\s+([\\s\\S]+)$").matcher(header);
            if (interfaces.find()) {
                addResolvedSupertypes(info.fullName, interfaces.group(1), resolver);
            }
        } else {
            Matcher parents = Pattern.compile("\\bextends\\s+([\\s\\S]+)$")
                    .matcher(header);
            if (parents.find()) {
                addResolvedSupertypes(info.fullName, parents.group(1), resolver);
            }
        }
    }

    private void addResolvedSupertypes(
            String childType, String declarations, JavaTypeResolver resolver) {
        String values = declarations;
        int permitsIndex = values.indexOf(" permits ");
        if (permitsIndex >= 0) values = values.substring(0, permitsIndex);
        for (String item : JavaParameterParser.split(values)) {
            String resolved = resolver.resolveType(item.trim());
            if (resolved != null) addSupertype(childType, resolved);
        }
    }

    private static final class TypeDeclaration {
        final String kind;
        final String packageName;
        final String simpleName;
        final String fullName;

        TypeDeclaration(String kind, String packageName, String simpleName) {
            this.kind = kind;
            this.packageName = packageName == null ? "" : packageName;
            this.simpleName = simpleName;
            this.fullName = this.packageName.isEmpty()
                    ? simpleName : this.packageName + "." + simpleName;
        }
    }

    /** Finds a top-level class or interface matching the source filename. */
    private static TypeDeclaration findTypeDeclaration(String source, String fileName) {
        if (source == null || fileName == null || !fileName.endsWith(".java")) return null;
        String simpleName = fileName.substring(0, fileName.length() - 5);
        String code = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        Pattern pattern = Pattern.compile(
                "\\b(?:(?:public|protected|private)\\s+)?"
                + "(?:(?:abstract|final|sealed|non-sealed|static)\\s+)*"
                + "(class|interface)\\s+" + Pattern.quote(simpleName) + "\\b");
        Matcher matcher = pattern.matcher(code);
        while (matcher.find()) {
            if (topLevelAt(code, matcher.start())) {
                return new TypeDeclaration(matcher.group(1),
                        JavaSourceParser.getPackageName(source), simpleName);
            }
        }
        return null;
    }

    private static boolean topLevelAt(String source, int position) {
        int depth = 0;
        for (int i = 0; i < position; i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && depth > 0) depth--;
        }
        return depth == 0;
    }

    /** Returns the class in the exact package, or null if it is not indexed. */
    public ClassEntry findInPackage(String packageName, String simpleName) {
        String fullName = isEmpty(packageName)
                ? simpleName : packageName + "." + simpleName;
        return byFullName.get(fullName);
    }

    public ClassEntry findByFullName(String fullName) {
        return byFullName.get(fullName);
    }

    /**
     * Resolves a simple name only when it identifies exactly one project class.
     * Returns null for both missing and ambiguous names.
     */
    public ClassEntry findUniqueBySimpleName(String simpleName) {
        List<ClassEntry> entries = bySimpleName.get(simpleName);
        return entries != null && entries.size() == 1 ? entries.get(0) : null;
    }

    /** Returns all indexed classes with the requested simple name. */
    public List<ClassEntry> findAllBySimpleName(String simpleName) {
        List<ClassEntry> entries = bySimpleName.get(simpleName);
        return entries == null
                ? Collections.<ClassEntry>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /** Returns all indexed project classes in stable FQN order. */
    public List<ClassEntry> getAllClasses() {
        ArrayList<ClassEntry> entries = new ArrayList<>(byFullName.values());
        entries.sort((left, right) -> left.fullName.compareTo(right.fullName));
        return Collections.unmodifiableList(entries);
    }

    public boolean containsFullName(String fullName) {
        return byFullName.containsKey(fullName);
    }

    public boolean containsProjectTypeReference(String typeExpression) {
        if (isEmpty(typeExpression)) return false;
        for (String candidate : byFullName.keySet()) {
            int offset = typeExpression.indexOf(candidate);
            while (offset >= 0) {
                int end = offset + candidate.length();
                boolean left = offset == 0
                        || !Character.isJavaIdentifierPart(typeExpression.charAt(offset - 1));
                boolean right = end == typeExpression.length()
                        || !Character.isJavaIdentifierPart(typeExpression.charAt(end));
                if (left && right) return true;
                offset = typeExpression.indexOf(candidate, offset + 1);
            }
        }
        return false;
    }

    /** Records a direct superclass or implemented project interface. */
    public void addSupertype(String childClass, String parentType) {
        if (isEmpty(childClass) || isEmpty(parentType)) return;
        String parent = parentType.replaceAll("\\s+", "");
        int genericStart = parent.indexOf('<');
        if (genericStart >= 0) parent = parent.substring(0, genericStart);
        while (parent.endsWith("[]")) {
            parent = parent.substring(0, parent.length() - 2);
        }
        if (childClass.equals(parent)
                || !byFullName.containsKey(childClass)
                || !byFullName.containsKey(parent)) return;
        Set<String> values = supertypes.get(childClass);
        if (values == null) {
            values = new LinkedHashSet<>();
            supertypes.put(childClass, values);
        }
        values.add(parent);
    }

    /**
     * Returns whether an instance of actualType can be assigned to expectedType
     * through the project's extends/implements graph. Equality is assignable.
     */
    public boolean isAssignableTo(String actualType, String expectedType) {
        if (isEmpty(actualType) || isEmpty(expectedType)) return false;
        String actual = eraseType(actualType);
        String expected = eraseType(expectedType);
        if (actual.equals(expected)) return true;
        if (!byFullName.containsKey(actual) || !byFullName.containsKey(expected)) {
            return false;
        }

        Set<String> visited = new LinkedHashSet<>();
        ArrayList<String> pending = new ArrayList<>();
        pending.add(actual);
        while (!pending.isEmpty()) {
            String current = pending.remove(pending.size() - 1);
            if (!visited.add(current)) continue;
            Set<String> parents = supertypes.get(current);
            if (parents == null) continue;
            for (String parent : parents) {
                if (expected.equals(parent)) return true;
                if (!visited.contains(parent)) pending.add(parent);
            }
        }
        return false;
    }

    private static String eraseType(String type) {
        String value = type.replaceAll("\\s+", "");
        int genericStart = value.indexOf('<');
        if (genericStart >= 0) value = value.substring(0, genericStart);
        while (value.endsWith("[]")) {
            value = value.substring(0, value.length() - 2);
        }
        return value;
    }

    /** Records a directed dependency from a source class to a project class. */
    public void addDependency(String fromClass, String toClass) {
        if (isEmpty(fromClass) || isEmpty(toClass) || fromClass.equals(toClass)
                || !byFullName.containsKey(fromClass)
                || !byFullName.containsKey(toClass)) return;
        Set<String> targets = dependencies.get(fromClass);
        if (targets == null) {
            targets = new LinkedHashSet<>();
            dependencies.put(fromClass, targets);
        }
        targets.add(toClass);
    }

    public List<String> getDependencies(String fullClassName) {
        Set<String> values = dependencies.get(fullClassName);
        if (values == null) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    /**
     * Finds project classes referenced by a resolved type expression, including
     * nested generic arguments and array component types, and records edges.
     */
    public void addTypeDependencies(String fromClass, String resolvedType) {
        if (isEmpty(fromClass) || isEmpty(resolvedType)) return;
        for (String candidate : byFullName.keySet()) {
            int offset = resolvedType.indexOf(candidate);
            while (offset >= 0) {
                int end = offset + candidate.length();
                boolean left = offset == 0
                        || !Character.isJavaIdentifierPart(resolvedType.charAt(offset - 1));
                boolean right = end == resolvedType.length()
                        || !Character.isJavaIdentifierPart(resolvedType.charAt(end));
                if (left && right) {
                    addDependency(fromClass, candidate);
                    break;
                }
                offset = resolvedType.indexOf(candidate, offset + 1);
            }
        }
    }

    public Map<String, List<String>> getDependencySnapshot() {
        Map<String, List<String>> copy = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : dependencies.entrySet()) {
            copy.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(copy);
    }

    private void removeSimpleEntry(ClassEntry entry) {
        List<ClassEntry> entries = bySimpleName.get(entry.simpleName);
        if (entries == null) return;
        entries.remove(entry);
        if (entries.isEmpty()) bySimpleName.remove(entry.simpleName);
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}

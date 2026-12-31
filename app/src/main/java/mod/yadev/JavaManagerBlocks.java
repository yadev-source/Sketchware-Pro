package mod.yadev;

import android.util.Pair;
import a.a.a.jC;

import com.besome.sketch.editor.LogicEditorActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import mod.hey.studios.editor.manage.block.ExtraBlockInfo;
import pro.sketchware.utility.FilePathUtil;
import pro.sketchware.utility.FileUtil;
import pro.sketchware.utility.CustomVariableUtil;
import mod.yadev.javamanager.parser.JavaClassParser;
import mod.yadev.javamanager.parser.JavaFieldDeclarationParser;
import mod.yadev.javamanager.parser.JavaConstructorParser;
import mod.yadev.javamanager.generator.JavaConstructorBlockGenerator;
import mod.yadev.javamanager.generator.JavaGenericListBlockGenerator;
import mod.yadev.javamanager.parser.JavaMethodParser;
import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.model.JavaMethodSignature;
import mod.yadev.javamanager.generator.JavaBlockGenerator;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.parser.JavaSourceParser;
import mod.yadev.javamanager.types.JavaTypeRegistry;
import mod.yadev.javamanager.resolver.JavaBlockDefinitionResolver;
import mod.yadev.javamanager.resolver.JavaTypeResolver;
import mod.yadev.javamanager.resolver.JavaProjectClassIndex;
import mod.yadev.javamanager.diagnostics.JavaMethodDiagnostic;
import mod.yadev.javamanager.diagnostics.JavaMethodValidator;

/**
 * Builds Logic Editor blocks from public methods in project Java source files.
 * Dynamic definitions are resolved per project by BlockLoader.
 */
public final class JavaManagerBlocks {

    private static final String BLOCK_PREFIX = "yadev_java_";
    private static final Map<String, Map<String, HashMap<String, Object>>>
            GENERIC_LIST_BLOCKS = new HashMap<>();
    private static String currentProjectId;
    private static final Map<String, ArrayList<JavaMethodDiagnostic>> DIAGNOSTICS =
            new HashMap<>();
    private static final Map<String, Map<String, java.util.List<String>>> PROJECT_DEPENDENCIES =
            new HashMap<>();

    private JavaManagerBlocks() {}

    public static synchronized void setCurrentProject(String scId) {
        currentProjectId = scId;
    }

    public static synchronized String getCurrentProjectId() {
        return currentProjectId;
    }

    /** Adds dynamic Java method definitions to the block definition list. */
    public static void addDefinitions(
            ArrayList<HashMap<String, Object>> arrayList, String scId) {
        if (arrayList != null) arrayList.addAll(getDefinitions(scId));
    }

    /** Adds class-name headers and the methods belonging to each class. */
    public static void populateJavaManagerPalette(
            LogicEditorActivity logicEditorActivity, int titleBgColor) {
        if (logicEditorActivity == null) return;

        String scId = logicEditorActivity.getIntent().getStringExtra("sc_id");
        if (scId == null || scId.isEmpty()) scId = getCurrentProjectId();
        ArrayList<HashMap<String, Object>> definitions = getDefinitions(scId);
        String currentClass = null;

        for (HashMap<String, Object> definition : definitions) {
            String className = stringValue(definition.get("javaClassName"));
            String classKey = stringValue(definition.get("javaFullClassName"));
            if (className.isEmpty()) continue;
            if (classKey.isEmpty()) classKey = className;

            if (!classKey.equals(currentClass)) {
                currentClass = classKey;
                logicEditorActivity.a(className, titleBgColor);
            }

            String type = stringValue(definition.get("type"));
            String typeName = stringValue(definition.get("typeName"));
            String name = stringValue(definition.get("name"));
            if (name.isEmpty()) continue;

            if (typeName.isEmpty()) {
                logicEditorActivity.a(type, name);
            } else {
                logicEditorActivity.a("", type, typeName, name);
            }
        }
    }

    /**
     * Creates generic-list blocks and places them in the native List palette.
     * Metadata lookup, type resolution, generation and registration are owned
     * by JavaManagerBlocks; ExtraPaletteBlock only calls this entry point.
     */
    public static void populateListPalette(
            LogicEditorActivity editor, int titleBgColor) {
        if (editor == null) return;
        String scId = editor.scId;
        String javaName = editor.M == null ? null : editor.M.getJavaName();
        ArrayList<String> customListNames = new ArrayList<>();
        if (javaName != null && !javaName.trim().isEmpty()) {
            for (Pair<Integer, String> item : jC.a(scId).j(javaName)) {
                if (item == null || item.first == 1
                        || item.first == 2 || item.first == 3) continue;
                String variableName = CustomVariableUtil.getVariableName(item.second);
                if (variableName != null && !customListNames.contains(variableName)) {
                    customListNames.add(variableName);
                }
            }
        }

        Map<String, HashMap<String, Object>> registered = new HashMap<>();
        editor.a("Custom Blocks", titleBgColor);
        if (customListNames.isEmpty()) {
            synchronized (GENERIC_LIST_BLOCKS) {
                GENERIC_LIST_BLOCKS.put(scId, registered);
            }
            return;
        }

        JavaTypeResolver resolver = createProjectTypeResolver(
                scId, editor.M.getJavaName());
        if (resolver == null) return;
        ArrayList<File> projectFiles = collectProjectJavaFiles(scId);
        JavaProjectClassIndex index = buildProjectClassIndex(projectFiles);
        Map<String, JavaFieldDeclarationParser.FieldInfo> fieldsByName = new HashMap<>();
        for (File sourceFile : projectFiles) {
            String source = FileUtil.readFileIfExist(sourceFile.getAbsolutePath());
            for (JavaFieldDeclarationParser.FieldInfo field
                    : JavaFieldDeclarationParser.parseSourceFields(source)) {
                fieldsByName.put(field.name, field);
            }
        }

        for (String listName : customListNames) {
            JavaFieldDeclarationParser.FieldInfo field = fieldsByName.get(listName);
            if (field == null) continue;
            String rawType = JavaTypeRegistry.normalize(field.type);
            int open = rawType.indexOf('<');
            int close = rawType.lastIndexOf('>');
            if (open < 0 || close <= open || close != rawType.length() - 1) continue;
            String collection = rawType.substring(0, open);
            if (!collection.endsWith("ArrayList") && !collection.endsWith("List")) continue;
            String elementType = resolver.resolveType(rawType.substring(open + 1, close));
            if (elementType == null) continue;

            List<HashMap<String, Object>> generated =
                    JavaGenericListBlockGenerator.generate(
                            listName, collection.substring(collection.lastIndexOf('.') + 1)
                                    + "<" + elementType + ">", elementType, index);
            if (generated.isEmpty()) continue;

            editor.a("List " + simpleTypeName(elementType), titleBgColor);
            for (HashMap<String, Object> definition : generated) {
                String blockName = stringValue(definition.get("name"));
                registered.put(blockName, new HashMap<>(definition));
                editor.a(stringValue(definition.get("type")), blockName);
            }
        }

        synchronized (GENERIC_LIST_BLOCKS) {
            GENERIC_LIST_BLOCKS.put(scId, registered);
        }
    }

    private static String simpleTypeName(String type) {
        int dot = type.lastIndexOf('.');
        return dot >= 0 ? type.substring(dot + 1) : type;
    }

    /** Finds one generated definition for the project's code generator. */
    public static ExtraBlockInfo findDefinition(String scId, String blockName) {
        if (blockName == null || !blockName.startsWith(BLOCK_PREFIX)) return null;

        synchronized (GENERIC_LIST_BLOCKS) {
            Map<String, HashMap<String, Object>> projectBlocks =
                    GENERIC_LIST_BLOCKS.get(scId);
            if (projectBlocks != null && projectBlocks.containsKey(blockName)) {
                return toExtraBlockInfo(projectBlocks.get(blockName));
            }
        }

        HashMap<String, Object> definition =
                JavaBlockDefinitionResolver.find(getDefinitions(scId), blockName);
        if (definition == null) return null;

        return toExtraBlockInfo(definition);
    }

    private static ExtraBlockInfo toExtraBlockInfo(
            HashMap<String, Object> definition) {
        if (definition == null) return null;
        ExtraBlockInfo info = new ExtraBlockInfo();
        info.setName(stringValue(definition.get("name")));
        info.setSpec(stringValue(definition.get("spec")));
        info.setCode(stringValue(definition.get("code")));
        info.setColor(0xff7B1FA2);
        return info;
    }

    /** Returns the number of generated Java method block definitions. */
    public static int getGeneratedBlockCount(String scId) {
        return getDefinitions(scId).size();
    }

    /** Returns validation diagnostics for the project's Java methods. */
    public static ArrayList<JavaMethodDiagnostic> getDiagnostics(String scId) {
        getDefinitions(scId);
        synchronized (DIAGNOSTICS) {
            ArrayList<JavaMethodDiagnostic> result = DIAGNOSTICS.get(scId);
            return result == null
                    ? new ArrayList<JavaMethodDiagnostic>()
                    : new ArrayList<>(result);
        }
    }

    /**
     * Creates a resolver for the currently edited Java file, backed by an index
     * of all project Java classes. Used by custom-object variable dropdowns.
     */
    public static JavaTypeResolver createProjectTypeResolver(
            String scId, String javaName) {
        if (scId == null || scId.trim().isEmpty()
                || javaName == null || javaName.trim().isEmpty()) {
            return null;
        }

        ArrayList<File> files = collectProjectJavaFiles(scId);
        JavaProjectClassIndex index = buildProjectClassIndex(files);

        String requestedJavaName = javaName.trim();
        String requestedFileName = requestedJavaName.endsWith(".java")
                ? requestedJavaName : requestedJavaName + ".java";
        File sourceFile = new File(
                new FilePathUtil().getPathJava(scId), requestedFileName);
        String source = sourceFile.isFile()
                ? FileUtil.readFileIfExist(sourceFile.getAbsolutePath()) : "";

        if (source.trim().isEmpty()) {
            for (File file : files) {
                String candidateName = file.getName();
                String candidateBaseName = candidateName.endsWith(".java")
                        ? candidateName.substring(0, candidateName.length() - 5)
                        : candidateName;
                if (requestedFileName.equals(candidateName)
                        || requestedJavaName.equals(candidateBaseName)) {
                    sourceFile = file;
                    source = FileUtil.readFileIfExist(file.getAbsolutePath());
                    if (!source.trim().isEmpty()) break;
                }
            }
        }
        if (source.trim().isEmpty()) return null;

        // Type resolution only needs the source package and the selected
        // file's declared top-level name. Do not use JavaClassParser here:
        // that parser intentionally excludes Android components and only
        // indexes public classes for Java method block generation.
        String fileName = sourceFile.getName();
        String className = fileName.substring(0, fileName.length() - ".java".length());
        String packageName = JavaSourceParser.getPackageName(source);

        return JavaTypeResolver.fromSource(
                source, packageName, className, index);
    }

    /**
     * Reads the currently edited Java source, including fields declared directly
     * in the file rather than through Sketchware's custom-variable metadata.
     */
    public static String readProjectJavaSource(String scId, String javaName) {
        if (scId == null || scId.trim().isEmpty()
                || javaName == null || javaName.trim().isEmpty()) return "";

        String requested = javaName.trim();
        String requestedFile = requested.endsWith(".java") ? requested : requested + ".java";
        File direct = new File(new FilePathUtil().getPathJava(scId), requestedFile);
        if (direct.isFile()) {
            String source = FileUtil.readFileIfExist(direct.getAbsolutePath());
            if (source != null && !source.trim().isEmpty()) return source;
        }

        for (File file : collectProjectJavaFiles(scId)) {
            if (requestedFile.equals(file.getName())) {
                String source = FileUtil.readFileIfExist(file.getAbsolutePath());
                if (source != null && !source.trim().isEmpty()) return source;
            }
        }
        return "";
    }

    /**
     * Returns the project's resolved class dependency graph.
     * Keys and values are fully-qualified project class names.
     */
    public static Map<String, java.util.List<String>> getProjectDependencies(String scId) {
        getDefinitions(scId);
        synchronized (PROJECT_DEPENDENCIES) {
            Map<String, java.util.List<String>> cached = PROJECT_DEPENDENCIES.get(scId);
            Map<String, java.util.List<String>> copy = new HashMap<>();
            if (cached != null) {
                for (Map.Entry<String, java.util.List<String>> entry : cached.entrySet()) {
                    copy.put(entry.getKey(),
                            new ArrayList<>(entry.getValue()));
                }
            }
            return copy;
        }
    }

    /** Clears cached Java block definitions and diagnostics for one project. */
    public static void invalidateProjectCache(String scId) {
        synchronized (GENERIC_LIST_BLOCKS) {
            GENERIC_LIST_BLOCKS.remove(scId);
        }
        JavaBlockDefinitionResolver.invalidate(scId);
        synchronized (DIAGNOSTICS) {
            DIAGNOSTICS.remove(scId);
        }
        synchronized (PROJECT_DEPENDENCIES) {
            PROJECT_DEPENDENCIES.remove(scId);
        }
    }

    /** Clears all cached Java block definitions. */
    public static void invalidateAllCaches() {
        synchronized (GENERIC_LIST_BLOCKS) {
            GENERIC_LIST_BLOCKS.clear();
        }
        JavaBlockDefinitionResolver.invalidateAll();
        synchronized (DIAGNOSTICS) {
            DIAGNOSTICS.clear();
        }
        synchronized (PROJECT_DEPENDENCIES) {
            PROJECT_DEPENDENCIES.clear();
        }
    }

    private static ArrayList<HashMap<String, Object>> getDefinitions(final String scId) {
        if (scId == null || scId.trim().isEmpty()) return new ArrayList<>();

        final ArrayList<File> files = collectProjectJavaFiles(scId);
        long signature = calculateSignature(files);
        return JavaBlockDefinitionResolver.resolve(
                scId,
                signature,
                new JavaBlockDefinitionResolver.DefinitionFactory() {
                    @Override
                    public ArrayList<HashMap<String, Object>> create() {
                        ArrayList<HashMap<String, Object>> definitions = new ArrayList<>();
                        ArrayList<JavaMethodDiagnostic> diagnostics = new ArrayList<>();
                        Map<String, String> addedNames = new HashMap<>();
                        JavaProjectClassIndex projectIndex = buildProjectClassIndex(files);
                        for (File file : files) {
                            addJavaFileBlocks(
                                    file, definitions, addedNames, diagnostics, projectIndex);
                        }
                        synchronized (DIAGNOSTICS) {
                            DIAGNOSTICS.put(scId, diagnostics);
                        }
                        synchronized (PROJECT_DEPENDENCIES) {
                            PROJECT_DEPENDENCIES.put(
                                    scId, projectIndex.getDependencySnapshot());
                        }
                        return definitions;
                    }
                });
    }

    /** Builds a shared class index before any method signatures are resolved. */
    private static JavaProjectClassIndex buildProjectClassIndex(ArrayList<File> files) {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        for (File file : files) {
            String source = FileUtil.readFile(file.getAbsolutePath());
            if (source == null || source.trim().isEmpty()) continue;
            index.addParsedSource(source, file.getName(), file.getAbsolutePath());
        }
        // Resolve extends/implements only after every project class is indexed.
        for (File file : files) {
            String source = FileUtil.readFile(file.getAbsolutePath());
            if (source == null || source.trim().isEmpty()) continue;
            index.addDeclaredRelationships(source, file.getName());
        }
        return index;
    }

    private static ArrayList<File> collectProjectJavaFiles(String scId) {
        ArrayList<File> files = new ArrayList<>();
        Set<String> paths = new HashSet<>();

        collectJavaFiles(SrcMainJava.getInjectJavaDir(scId), files, paths);
        collectJavaFiles(new File(new FilePathUtil().getPathJava(scId)), files, paths);

        Collections.sort(files, (a, b) -> a.getAbsolutePath().compareTo(b.getAbsolutePath()));
        return files;
    }

    private static void collectJavaFiles(File file, ArrayList<File> result, Set<String> paths) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) return;
            for (File child : children) collectJavaFiles(child, result, paths);
        } else if (file.isFile() && file.getName().endsWith(".java")) {
            String path;
            try {
                path = file.getCanonicalPath();
            } catch (Exception ignored) {
                path = file.getAbsolutePath();
            }
            if (paths.add(path)) result.add(file);
        }
    }

    private static long calculateSignature(ArrayList<File> files) {
        long value = 1125899906842597L;
        for (File file : files) {
            value = value * 31 + file.getAbsolutePath().hashCode();
            value = value * 31 + file.lastModified();
            value = value * 31 + file.length();
        }
        return value;
    }

    private static void addJavaFileBlocks(
            File file,
            ArrayList<HashMap<String, Object>> blocks,
            Map<String, String> addedNames,
            ArrayList<JavaMethodDiagnostic> diagnostics,
            JavaProjectClassIndex projectIndex) {
        String source = FileUtil.readFile(file.getAbsolutePath());
        if (source == null || source.trim().isEmpty()) {
            diagnostics.add(new JavaMethodDiagnostic(
                    JavaMethodDiagnostic.Severity.ERROR,
                    "SOURCE_READ_FAILED",
                    file.getAbsolutePath(),
                    "",
                    "",
                    "Java source is empty or could not be read."));
            return;
        }

        String clean = JavaSourceParser.maskCommentsAndLiterals(source);
        JavaClassParser.ClassInfo classInfo = JavaClassParser.parse(clean, file.getName());
        if (classInfo == null) {
            diagnostics.add(new JavaMethodDiagnostic(
                    JavaMethodDiagnostic.Severity.ERROR,
                    "CLASS_PARSE_FAILED",
                    file.getAbsolutePath(),
                    "",
                    "",
                    "No supported Java class declaration was found in this source file."));
            return;
        }

        String className = classInfo.className;
        String fullClassName = classInfo.fullClassName;
        JavaTypeResolver typeResolver = JavaTypeResolver.fromSource(
                source, classInfo.packageName, className, projectIndex);
        boolean canCreateDefaultInstance = classInfo.canCreateDefaultInstance;
        addJavaGenericListBlocks(source, typeResolver, blocks, addedNames, projectIndex);

        addJavaConstructorBlocks(source, classInfo, blocks, addedNames, projectIndex);
        boolean canCreateContextInstance = classInfo.canCreateContextInstance;

        for (JavaMethodParser.MethodInfo parsedMethod : JavaMethodParser.parse(
                clean, classInfo.bodyStart, classInfo.bodyEnd)) {
            if (parsedMethod.methodName.equals(className)) continue;

            ArrayList<JavaParameterParser.ParameterInfo> parsedParameters = new ArrayList<>();
            ArrayList<String> signatureParts = new ArrayList<>();
            boolean supported = true;

            if (!parsedMethod.parametersText.isEmpty()) {
                ArrayList<String> rawParameters =
                        JavaParameterParser.split(parsedMethod.parametersText);
                for (String rawParameter : rawParameters) {
                    JavaParameterParser.ParameterInfo parameter =
                            JavaParameterParser.parse(rawParameter);
                    if (parameter == null) {
                        diagnostics.add(JavaMethodValidator.parameterParseFailure(
                                file.getAbsolutePath(),
                                className,
                                parsedMethod.methodName,
                                parsedParameters.size() + 1,
                                rawParameter));
                        supported = false;
                        break;
                    }
                    String resolvedParameterType = typeResolver.resolveType(parameter.type);
                    if (resolvedParameterType == null) {
                        diagnostics.add(new JavaMethodDiagnostic(
                                JavaMethodDiagnostic.Severity.WARNING,
                                "TYPE_RESOLUTION_FAILED",
                                file.getAbsolutePath(),
                                className,
                                parsedMethod.methodName,
                                "Parameter '" + parameter.name
                                        + "' has an ambiguous type name '" + parameter.type
                                        + "' because of conflicting imports or multiple "
                                        + "project classes with the same simple name."));
                        supported = false;
                        break;
                    }
                    JavaParameterParser.ParameterInfo resolvedParameter =
                            new JavaParameterParser.ParameterInfo(
                                    resolvedParameterType, parameter.name);
                    parsedParameters.add(resolvedParameter);
                    projectIndex.addTypeDependencies(fullClassName, resolvedParameterType);
                    signatureParts.add(JavaTypeRegistry.isContextType(resolvedParameterType)
                            ? "Context" : resolvedParameterType);
                }
            }
            if (!supported) continue;

            String resolvedReturnType = typeResolver.resolveType(parsedMethod.returnType);
            if (resolvedReturnType == null) {
                diagnostics.add(new JavaMethodDiagnostic(
                        JavaMethodDiagnostic.Severity.WARNING,
                        "TYPE_RESOLUTION_FAILED",
                        file.getAbsolutePath(),
                        className,
                        parsedMethod.methodName,
                        "The return type '" + parsedMethod.returnType
                                + "' is ambiguous because of conflicting imports or "
                                + "multiple project classes with the same simple name."));
                continue;
            }
            projectIndex.addTypeDependencies(fullClassName, resolvedReturnType);

            boolean unsupportedProjectParameter = false;
            for (JavaParameterParser.ParameterInfo parameter : parsedParameters) {
                if (projectIndex.containsProjectTypeReference(parameter.type)
                        && JavaTypeRegistry.forParameterType(parameter.type) == null
                        && JavaTypeRegistry.forProjectParameterType(
                                parameter.type, projectIndex) == null
                        && !JavaTypeRegistry.isContextType(parameter.type)) {
                    diagnostics.add(new JavaMethodDiagnostic(
                            JavaMethodDiagnostic.Severity.WARNING,
                            "PROJECT_CLASS_PARAMETER_UNSUPPORTED",
                            file.getAbsolutePath(),
                            className,
                            parsedMethod.methodName,
                            "Parameter '" + parameter.name + "' references project type '"
                                    + parameter.type + "', but only scalar project object "
                                    + "types are supported as sockets. Generic and array "
                                    + "project-object parameters remain unsupported."));
                    unsupportedProjectParameter = true;
                    break;
                }
            }
            if (unsupportedProjectParameter) continue;

            JavaMethodInfo method = new JavaMethodInfo(
                    parsedMethod.modifiers,
                    resolvedReturnType,
                    parsedMethod.methodName,
                    parsedParameters);
            JavaMethodDiagnostic validation = JavaMethodValidator.validate(
                    file.getAbsolutePath(),
                    className,
                    method,
                    canCreateDefaultInstance,
                    canCreateContextInstance);
            if (validation != null) {
                diagnostics.add(validation);
                continue;
            }

            JavaMethodSignature signature = new JavaMethodSignature(
                    fullClassName, method.getMethodName(), signatureParts);
            String legacySignature = JavaMethodSignature.legacySuffix(signatureParts);
            String baseBlockName = (BLOCK_PREFIX + fullClassName + "_"
                    + method.getMethodName() + legacySignature)
                    .replaceAll("[^A-Za-z0-9_]", "_");

            String blockName = baseBlockName;
            String canonicalSignature = signature.getCanonicalKey();
            String existingSignature = addedNames.get(blockName);
            if (existingSignature != null) {
                // Exact duplicate declarations are ignored. Different signatures
                // receive a deterministic suffix rather than being silently dropped.
                if (existingSignature.equals(canonicalSignature)) continue;
                blockName = baseBlockName + signature.getCollisionSuffix();
                int collisionIndex = 2;
                while (addedNames.containsKey(blockName)
                        && !canonicalSignature.equals(addedNames.get(blockName))) {
                    blockName = baseBlockName + signature.getCollisionSuffix()
                            + "_" + collisionIndex++;
                }
                if (canonicalSignature.equals(addedNames.get(blockName))) continue;
            }
            HashMap<String, Object> definition = JavaBlockGenerator.generate(
                    className,
                    fullClassName,
                    method,
                    canCreateDefaultInstance,
                    canCreateContextInstance,
                    blockName,
                    signature,
                    legacySignature,
                    projectIndex);
            if (definition != null) {
                addedNames.put(blockName, canonicalSignature);
                blocks.add(definition);
            } else {
                diagnostics.add(new JavaMethodDiagnostic(
                        JavaMethodDiagnostic.Severity.WARNING,
                        "BLOCK_GENERATION_FAILED",
                        file.getAbsolutePath(),
                        className,
                        method.getMethodName(),
                        "The method passed validation but its block definition could not be generated."));
            }
        }
    }

    /** Generates operations for project fields declared as ArrayList<T> or List<T>. */
    private static void addJavaGenericListBlocks(
            String source, JavaTypeResolver resolver,
            ArrayList<HashMap<String, Object>> blocks,
            Map<String, String> addedNames, JavaProjectClassIndex projectIndex) {
        for (JavaFieldDeclarationParser.FieldInfo field
                : JavaFieldDeclarationParser.parseSourceFields(source)) {
            String rawType = JavaTypeRegistry.normalize(field.type);
            int open = rawType.indexOf('<');
            int close = rawType.lastIndexOf('>');
            if (open < 0 || close <= open || close != rawType.length() - 1) continue;
            String rawCollection = rawType.substring(0, open);
            if (!rawCollection.equals("ArrayList") && !rawCollection.equals("List")
                    && !rawCollection.equals("java.util.ArrayList")
                    && !rawCollection.equals("java.util.List")) continue;
            String rawElement = rawType.substring(open + 1, close);
            if (rawElement.contains("<") || rawElement.contains(">")) continue;

            String resolvedElement = resolver.resolveType(rawElement);
            if (resolvedElement == null) continue;
            // JavaTypeResolver canonicalizes java.util collection names to
            // their simple names, which is also what the field dropdown uses.
            String resolvedCollection = rawCollection.endsWith("ArrayList")
                    ? "ArrayList" : "List";
            String resolvedListType = resolvedCollection + "<" + resolvedElement + ">";
            String canonical = field.name + ":" + resolvedListType;
            String blockKey = "list:" + canonical;
            if (addedNames.containsKey(blockKey)) continue;

            ArrayList<HashMap<String, Object>> generated = new ArrayList<>(
                    JavaGenericListBlockGenerator.generate(
                            field.name, resolvedListType, resolvedElement, projectIndex));
            for (HashMap<String, Object> definition : generated) {
                String blockName = stringValue(definition.get("name"));
                if (!addedNames.containsKey(blockName)) {
                    addedNames.put(blockName, canonical);
                    blocks.add(definition);
                }
            }
            addedNames.put(blockKey, canonical);
        }
    }

    /** Adds constructor assignment blocks for accessible project constructors. */
    private static void addJavaConstructorBlocks(
            String source, JavaClassParser.ClassInfo classInfo,
            ArrayList<HashMap<String, Object>> blocks,
            Map<String, String> addedNames, JavaProjectClassIndex projectIndex) {
        JavaTypeResolver resolver = JavaTypeResolver.fromSource(
                source, classInfo.packageName, classInfo.className, projectIndex);
        for (JavaConstructorParser.ConstructorInfo constructor
                : JavaConstructorParser.parse(
                        source, classInfo.bodyStart, classInfo.bodyEnd,
                        classInfo.className)) {
            ArrayList<JavaParameterParser.ParameterInfo> parameters = new ArrayList<>();
            ArrayList<String> signatureParts = new ArrayList<>();
            boolean supported = true;
            if (!constructor.parametersText.isEmpty()) {
                for (String raw : JavaParameterParser.split(constructor.parametersText)) {
                    JavaParameterParser.ParameterInfo parameter =
                            JavaParameterParser.parse(raw);
                    if (parameter == null) { supported = false; break; }
                    String resolved = resolver.resolveType(parameter.type);
                    if (resolved == null) { supported = false; break; }
                    parameters.add(new JavaParameterParser.ParameterInfo(
                            resolved, parameter.name));
                    signatureParts.add(resolved);
                }
            }
            if (!supported) continue;

            String suffix = JavaMethodSignature.legacySuffix(signatureParts);
            String blockName = (BLOCK_PREFIX + "new_" + classInfo.fullClassName
                    + suffix).replaceAll("[^A-Za-z0-9_]", "_");
            String canonical = classInfo.fullClassName + "#<init>("
                    + joinConstructorSignature(signatureParts) + ")";
            String existing = addedNames.get(blockName);
            if (existing != null) {
                if (existing.equals(canonical)) continue;
                blockName += "_" + Integer.toHexString(canonical.hashCode());
                if (addedNames.containsKey(blockName)) continue;
            }
            HashMap<String, Object> definition =
                    JavaConstructorBlockGenerator.generate(
                            classInfo.className, classInfo.fullClassName,
                            parameters, blockName, projectIndex);
            if (definition != null) {
                addedNames.put(blockName, canonical);
                blocks.add(definition);
            }

            // Expression variant: returns the constructed object and can be
            // nested inside another block's custom-object input socket.
            String expressionName = blockName + "_expression";
            HashMap<String, Object> expression =
                    JavaConstructorBlockGenerator.generateExpression(
                            classInfo.className, classInfo.fullClassName,
                            parameters, expressionName, projectIndex);
            if (expression != null && !addedNames.containsKey(expressionName)) {
                addedNames.put(expressionName, canonical + "#expression");
                blocks.add(expression);
            }
        }
    }

    private static String joinConstructorSignature(ArrayList<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(",");
            result.append(value);
        }
        return result.toString();
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

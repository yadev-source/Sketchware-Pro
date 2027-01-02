package mod.yadev;

import android.util.Pair;
import a.a.a.jC;
import a.a.a.yq;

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
import mod.yadev.javamanager.types.JavaTypeInfo;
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
    private static final Map<String, Map<String, HashMap<String, Object>>>
            NUMERIC_FIELD_BLOCKS = new HashMap<>();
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
        boolean callbackHeaderAdded = false;

        for (HashMap<String, Object> definition : definitions) {
            String className = stringValue(definition.get("javaClassName"));
            String classKey = stringValue(definition.get("javaFullClassName"));
            if (className.isEmpty()) continue;
            if (classKey.isEmpty()) classKey = className;

            if (!classKey.equals(currentClass)) {
                currentClass = classKey;
                logicEditorActivity.a(className, titleBgColor);
            }

            boolean callbackBlock = Boolean.TRUE.equals(
                    definition.get("javaCallbackBlock"));
            if (callbackBlock && !callbackHeaderAdded) {
                // Keep all callback constructor and method blocks under one header.
                logicEditorActivity.a("Callback", titleBgColor);
                callbackHeaderAdded = true;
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
    /**
     * Displays generic-list definitions already generated by JavaManager's
     * project-wide definition pipeline. Palette rendering does not parse fields
     * or inspect Sketchware metadata; it only presents registered definitions.
     */
    public static void populateListPalette(
            LogicEditorActivity editor, int titleBgColor) {
        if (editor == null) return;

        String scId = editor.scId;
        ArrayList<HashMap<String, Object>> definitions = getDefinitions(scId);

        // Sketchware custom fields may not exist as ordinary Java files.
        // Generate the current Activity source through Sketchware's own
        // generator, as DesignActivity does for "Show source code".
        String activitySource = getGeneratedActivitySource(editor, scId);
        if (!activitySource.isEmpty()) {
            ArrayList<File> projectFiles = collectProjectJavaFiles(scId);
            JavaProjectClassIndex projectIndex = buildProjectClassIndex(projectFiles);
            String javaName = editor.M == null ? "" : editor.M.getJavaName();
            String className = javaName.endsWith(".java")
                    ? javaName.substring(0, javaName.length() - 5) : javaName;
            JavaTypeResolver resolver = JavaTypeResolver.fromSource(
                    activitySource,
                    JavaSourceParser.getPackageName(activitySource),
                    className,
                    projectIndex);

            ArrayList<HashMap<String, Object>> generated = new ArrayList<>();
            Map<String, String> generatedNames = new HashMap<>();
            addJavaGenericListBlocks(
                    activitySource, resolver, generated, generatedNames, projectIndex);

            Set<String> existingNames = new HashSet<>();
            for (HashMap<String, Object> definition : definitions) {
                existingNames.add(stringValue(definition.get("name")));
            }
            for (HashMap<String, Object> definition : generated) {
                String name = stringValue(definition.get("name"));
                if (!name.isEmpty() && existingNames.add(name)) {
                    definitions.add(definition);
                }
            }
        }

        Map<String, HashMap<String, Object>> registered = new HashMap<>();
        for (HashMap<String, Object> definition : definitions) {
            if (!Boolean.TRUE.equals(definition.get("javaGenericList"))) continue;

            String blockName = stringValue(definition.get("name"));
            if (blockName.isEmpty()) continue;
            registered.put(blockName, new HashMap<>(definition));
        }

        // Register definitions BEFORE creating palette views. LogicEditorActivity.a()
        // creates a block view immediately, and BlockLoader resolves its spec/code
        // during that operation. Registering afterwards produces blank blocks on
        // the first visit; revisiting the palette then appears to fix the issue.
        synchronized (GENERIC_LIST_BLOCKS) {
            GENERIC_LIST_BLOCKS.put(scId, registered);
        }

        // Group operations under a header named after each custom-list field.
        // This keeps multiple custom lists visually separate in the native List palette.
        ArrayList<String> listNames = new ArrayList<>();
        for (HashMap<String, Object> definition : registered.values()) {
            String listName = stringValue(definition.get("javaListVariable"));
            if (!listName.isEmpty() && !listNames.contains(listName)) {
                listNames.add(listName);
            }
        }
        java.util.Collections.sort(listNames);
        for (String listName : listNames) {
            editor.a("List: " + listName, titleBgColor);
            for (HashMap<String, Object> definition : registered.values()) {
                if (!listName.equals(stringValue(definition.get("javaListVariable")))) {
                    continue;
                }
                String blockName = stringValue(definition.get("name"));
                String blockType = stringValue(definition.get("type"));
                if (!blockName.isEmpty()) {
                    editor.a(blockType, blockName);
                }
            }
        }
    }

    /**
     * Adds one reusable setter block for int fields in the current Activity.
     * The %m.int socket is populated by Sketchware's custom-variable menu,
     * so the same block can target any declared int field.
     */
    public static void populateNumericFieldVariableBlocks(
            LogicEditorActivity editor, String scId,
            List<String> declarations, int titleBgColor) {
        if (editor == null || scId == null || declarations == null) return;

        boolean hasIntField = false;
        for (String declaration : declarations) {
            for (JavaFieldDeclarationParser.FieldInfo field
                    : JavaFieldDeclarationParser.parse(declaration)) {
                if ("int".equals(JavaTypeRegistry.normalize(field.type))) {
                    hasIntField = true;
                    break;
                }
            }
            if (hasIntField) break;
        }

        Map<String, HashMap<String, Object>> registered = new HashMap<>();
        if (hasIntField) {
            String blockName = BLOCK_PREFIX + "set_int_variable";
            HashMap<String, Object> definition = new HashMap<>();
            definition.put("name", blockName);
            definition.put("type", " ");
            definition.put("spec", "set %m.int to %d");
            definition.put("code", "%1$s = %2$s;");
            definition.put("javaNumericField", true);
            registered.put(blockName, definition);
        }

        synchronized (NUMERIC_FIELD_BLOCKS) {
            NUMERIC_FIELD_BLOCKS.put(scId, registered);
        }

        if (hasIntField) {
            editor.a("Integer", titleBgColor);
            editor.a(" ", BLOCK_PREFIX + "set_int_variable");
        }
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

        synchronized (NUMERIC_FIELD_BLOCKS) {
            Map<String, HashMap<String, Object>> projectBlocks =
                    NUMERIC_FIELD_BLOCKS.get(scId);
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
     * Generates the currently edited Activity source using Sketchware's own
     * source generator, matching DesignActivity.showCurrentActivitySrcCode().
     */
    private static String getGeneratedActivitySource(
            LogicEditorActivity editor, String scId) {
        if (editor == null || editor.M == null
                || scId == null || scId.trim().isEmpty()) return "";

        try {
            String javaName = editor.M.getJavaName();
            if (javaName == null || javaName.trim().isEmpty()) return "";

            return new yq(editor, scId).getFileSrc(
                    javaName,
                    jC.b(scId),
                    jC.a(scId),
                    jC.c(scId));
        } catch (Exception e) {
            android.util.Log.e(
                    "JavaManagerBlocks",
                    "Unable to generate current Activity source for List blocks",
                    e);
            return "";
        }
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
        synchronized (NUMERIC_FIELD_BLOCKS) {
            NUMERIC_FIELD_BLOCKS.remove(scId);
        }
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
        synchronized (NUMERIC_FIELD_BLOCKS) {
            NUMERIC_FIELD_BLOCKS.clear();
        }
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

        // Parse generic list fields before JavaClassParser filters source classes.
        // MainActivity and other Android components may not be eligible for
        // Java Manager method blocks, but their fields must still create List blocks.
        String sourceClassName = file.getName();
        if (sourceClassName.endsWith(".java")) {
            sourceClassName = sourceClassName.substring(0, sourceClassName.length() - 5);
        }
        String sourcePackageName = JavaSourceParser.getPackageName(source);
        JavaTypeResolver sourceTypeResolver = JavaTypeResolver.fromSource(
                source, sourcePackageName, sourceClassName, projectIndex);
        addJavaGenericListBlocks(
                source, sourceTypeResolver, blocks, addedNames, projectIndex);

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

            // These three collection element types are Sketchware's native lists.
            // They already have built-in palette operations and must not be duplicated.
            String normalizedElement = JavaTypeRegistry.normalize(rawElement);
            if ("Double".equals(normalizedElement)
                    || "java.lang.Double".equals(normalizedElement)
                    || "String".equals(normalizedElement)
                    || "java.lang.String".equals(normalizedElement)
                    || "HashMap<String,Object>".equals(normalizedElement)
                    || "java.util.HashMap<String,Object>".equals(normalizedElement)) {
                continue;
            }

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
                    String resolved;
                    // A nested interface belongs to its enclosing class. Check it
                    // before package-level resolution, which may otherwise resolve
                    // the same simple name to an incorrect top-level type.
                    if (hasNestedInterface(source, classInfo, parameter.type)) {
                        resolved = classInfo.fullClassName + "." + parameter.type;
                    } else {
                        resolved = resolver.resolveType(parameter.type);
                    }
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

            // Callback generation is independent from ordinary constructor
            // generation: generic List<T> parameters are valid callback inputs
            // even when the scalar constructor generator cannot represent them.
            addJavaCallbackConstructorBlocks(
                    source, classInfo, constructor,
                    blocks, addedNames, projectIndex);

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

    private static boolean hasNestedInterface(
            String source, JavaClassParser.ClassInfo classInfo, String interfaceName) {
        String clean = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        String body = clean.substring(classInfo.bodyStart, classInfo.bodyEnd);
        return java.util.regex.Pattern.compile(
                "\\binterface\\s+" + java.util.regex.Pattern.quote(interfaceName)
                + "\\b").matcher(body).find();
    }

    /**
     * Creates anonymous-inner-class constructor variants for constructor
     * parameters whose type is a nested interface declared by the same class.
     * Callback parameters are represented by one final statement socket.
     */
    private static void addJavaCallbackConstructorBlocks(
            String source, JavaClassParser.ClassInfo classInfo,
            JavaConstructorParser.ConstructorInfo constructor,
            ArrayList<HashMap<String, Object>> blocks,
            Map<String, String> addedNames, JavaProjectClassIndex projectIndex) {
        String clean = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        String body = clean.substring(classInfo.bodyStart, classInfo.bodyEnd);
        JavaTypeResolver resolver = JavaTypeResolver.fromSource(
                source, classInfo.packageName, classInfo.className, projectIndex);
        ArrayList<JavaParameterParser.ParameterInfo> allParameters =
                new ArrayList<>();
        if (!constructor.parametersText.isEmpty()) {
            for (String raw : JavaParameterParser.split(constructor.parametersText)) {
                JavaParameterParser.ParameterInfo parameter =
                        JavaParameterParser.parse(raw);
                if (parameter == null) return;
                String resolved;
                if (hasNestedInterface(source, classInfo, parameter.type)) {
                    resolved = classInfo.fullClassName + "." + parameter.type;
                } else {
                    resolved = resolver.resolveType(parameter.type);
                }
                if (resolved == null && parameter.type.matches(
                        "(?:java\\.util\\.)?(?:List|ArrayList)\\s*<.+>")) {
                    resolved = parameter.type.replace("java.util.", "");
                }
                if (resolved == null) return;
                allParameters.add(
                        new JavaParameterParser.ParameterInfo(resolved, parameter.name));
            }
        }

        // Search the complete source file, not only the enclosing class body:
        // callback interfaces are commonly declared in their own Java files.
        java.util.regex.Matcher interfaceMatcher = java.util.regex.Pattern.compile(
                "\\b(?:(?:public|protected|private|static|abstract)\\s+)*interface\\s+"
                + "([A-Za-z_$][\\w$]*)"
                + "(?:\\s*<([^>{}]*)>)?[^;{}]*\\{").matcher(clean);
        while (interfaceMatcher.find()) {
            String interfaceName = interfaceMatcher.group(1);
            Map<String, String> callbackTypeArguments = new HashMap<>();
            String declaredTypeParameters = interfaceMatcher.group(2);
            if (declaredTypeParameters != null) {
                ArrayList<String> declared = JavaParameterParser.split(declaredTypeParameters);
                for (JavaParameterParser.ParameterInfo candidate : allParameters) {
                    String actual = candidate.type.replaceAll("\\s+", "");
                    int genericStart = actual.indexOf('<');
                    if (genericStart < 0 || !actual.substring(0, genericStart)
                            .endsWith("." + interfaceName)
                            && !actual.substring(0, genericStart).equals(interfaceName)) {
                        continue;
                    }
                    String actualArguments = actual.substring(
                            genericStart + 1, actual.lastIndexOf('>'));
                    ArrayList<String> supplied = JavaParameterParser.split(actualArguments);
                    if (declared.size() == supplied.size()) {
                        for (int i = 0; i < declared.size(); i++) {
                            String variable = declared.get(i).trim().split("\\s+")[0];
                            callbackTypeArguments.put(variable, supplied.get(i).trim());
                        }
                    }
                    break;
                }
            }
            int open = interfaceMatcher.end() - 1;
            int close = matchingBrace(clean, open);
            if (close < 0) continue;
            String interfaceBody = clean.substring(open + 1, close);
            java.util.regex.Matcher callbackMethod = java.util.regex.Pattern.compile(
                    "\\b([A-Za-z_$][\\w.$<>\\[\\]]*)\\s+"
                    + "([A-Za-z_$][\\w$]*)\\s*\\(([^)]*)\\)"
                    + "(?:\\s+throws\\s+[A-Za-z_$][\\w.$]*(?:\\s*,\\s*[A-Za-z_$][\\w.$]*)*)?\\s*;")
                    .matcher(interfaceBody);

            ArrayList<HashMap<String, Object>> methodBlocks = new ArrayList<>();
            int callbackMethodCount = 0;
            boolean valid = true;
            while (callbackMethod.find()) {
                String methodReturn = callbackMethod.group(1).trim();
                String methodName = callbackMethod.group(2).trim();
                String methodParamsText = callbackMethod.group(3).trim();
                // Void callbacks expose a statement body. Boolean callbacks
                // expose a boolean value socket and return that value.
                boolean booleanReturn = "boolean".equals(methodReturn)
                        || "Boolean".equals(methodReturn)
                        || "java.lang.Boolean".equals(methodReturn);
                if (!"void".equals(methodReturn) && !booleanReturn) {
                    valid = false;
                    break;
                }

                ArrayList<JavaParameterParser.ParameterInfo> callbackParams =
                        new ArrayList<>();
                if (!methodParamsText.isEmpty()) {
                    for (String raw : JavaParameterParser.split(methodParamsText)) {
                        JavaParameterParser.ParameterInfo parameter =
                                JavaParameterParser.parse(raw);
                        if (parameter == null) { valid = false; break; }
                        String callbackParameterType = callbackTypeArguments.containsKey(
                                parameter.type)
                                ? callbackTypeArguments.get(parameter.type) : parameter.type;
                        String resolved = resolver.resolveType(callbackParameterType);
                        if (resolved == null) { valid = false; break; }
                        callbackParams.add(new JavaParameterParser.ParameterInfo(
                                resolved, parameter.name));
                    }
                }
                if (!valid) break;

                StringBuilder parameterDeclaration = new StringBuilder();
                StringBuilder parameterLabel = new StringBuilder();
                for (int i = 0; i < callbackParams.size(); i++) {
                    if (i > 0) {
                        parameterDeclaration.append(", ");
                        parameterLabel.append(" ");
                    }
                    JavaParameterParser.ParameterInfo parameter = callbackParams.get(i);
                    parameterDeclaration.append(parameter.type).append(" ")
                            .append(parameter.name);
                    parameterLabel.append(parameter.type).append(" ")
                            .append(parameter.name);
                }

                StringBuilder methodCode = new StringBuilder()
                        .append("@Override\\n")
                        .append("public ").append(methodReturn).append(" ")
                        .append(methodName).append("(")
                        .append(parameterDeclaration).append(") {\\n");
                if (booleanReturn) {
                    methodCode.append("    return %1$s;\\n");
                } else {
                    methodCode.append("    %1$s\\n");
                }
                methodCode.append("}");
                String methodBlockName = (BLOCK_PREFIX + "callback_"
                        + classInfo.fullClassName + "_" + interfaceName + "_"
                        + methodName).replaceAll("[^A-Za-z0-9_]", "_");
                HashMap<String, Object> methodBlock = new HashMap<>();
                methodBlock.put("name", methodBlockName);
                methodBlock.put("type", "c");
                methodBlock.put("typeName", "");
                methodBlock.put("spec", "@Override " + methodName
                        + "(" + parameterLabel + ")"
                        + (booleanReturn ? " return %b" : ""));
                methodBlock.put("code", methodCode.toString());
                methodBlock.put("javaClassName", classInfo.className);
                methodBlock.put("javaFullClassName", classInfo.fullClassName);
                methodBlock.put("javaCallbackBlock", true);
                methodBlock.put("javaCallbackInterface", interfaceName);
                methodBlock.put("javaCallbackMethod", methodName);
                methodBlocks.add(methodBlock);

                callbackMethodCount++;
            }
            if (!valid || callbackMethodCount == 0) continue;

            // Collect every callback parameter in this constructor. A constructor
            // may accept more than one nested callback interface (for example,
            // OnSuccess and OnError); all of them must become callback sockets.
            ArrayList<Integer> callbackParameterIndexes = new ArrayList<>();
            ArrayList<String> callbackInterfaceNames = new ArrayList<>();
            for (int i = 0; i < allParameters.size(); i++) {
                String type = allParameters.get(i).type.replaceAll("\\s+", "");
                int genericStart = type.indexOf('<');
                String erasedType = genericStart >= 0
                        ? type.substring(0, genericStart) : type;
                int separator = erasedType.lastIndexOf('.');
                String simpleType = separator >= 0
                        ? erasedType.substring(separator + 1) : erasedType;
                if (hasNestedInterface(source, classInfo, simpleType)) {
                    callbackParameterIndexes.add(i);
                    callbackInterfaceNames.add(simpleType);
                }
            }
            if (callbackParameterIndexes.isEmpty()
                    || !callbackInterfaceNames.contains(interfaceName)) continue;

            String blockName = (BLOCK_PREFIX + "callback_new_"
                    + classInfo.fullClassName + "_callbacks")
                    .replaceAll("[^A-Za-z0-9_]", "_");
            if (!addedNames.containsKey(blockName)) {
                StringBuilder spec = new StringBuilder("new %m.")
                        .append(classInfo.className);
                StringBuilder args = new StringBuilder();
                int socket = 2;

                // Keep constructor argument order exactly as declared.
                for (int i = 0; i < allParameters.size(); i++) {
                    JavaParameterParser.ParameterInfo parameter = allParameters.get(i);
                    int callbackIndex = callbackParameterIndexes.indexOf(i);
                    if (callbackIndex >= 0) {
                        String callbackName = callbackInterfaceNames.get(callbackIndex);
                        spec.append(" new ").append(callbackName);
                        if (args.length() > 0) args.append(",\n        ");
                        args.append("new ").append(parameter.type).append("() {\n")
                                .append("            %").append(socket++).append("$s\n")
                                .append("        }");
                        continue;
                    }

                    if (parameter.type.matches("(?:List|ArrayList)\\s*<.+>")) {
                        spec.append(" ").append(parameter.name).append(" %m.list");
                        if (args.length() > 0) args.append(",\n        ");
                        args.append("%").append(socket++).append("$s");
                        continue;
                    }
                    JavaTypeInfo type = JavaTypeRegistry.forParameterType(parameter.type);
                    if (type == null) type = JavaTypeRegistry.forProjectParameterType(
                            parameter.type, projectIndex);
                    if (type == null || type.getParameterPlaceholder() == null) {
                        valid = false;
                        break;
                    }
                    spec.append(" ").append(parameter.name).append(" ")
                            .append(type.getParameterPlaceholder());
                    if (args.length() > 0) args.append(",\n        ");
                    args.append(type.formatArgument(socket++));
                }
                if (!valid) continue;

                spec.append(";");
                StringBuilder code = new StringBuilder("%1$s = new ")
                        .append(classInfo.className).append("(");
                if (args.length() > 0) {
                    code.append("\n        ").append(args).append("\n");
                }
                code.append(");");

                HashMap<String, Object> block = new HashMap<>();
                block.put("name", blockName);
                block.put("type", "c");
                block.put("typeName", "");
                block.put("spec", spec.toString());
                block.put("code", code.toString());
                block.put("javaClassName", classInfo.className);
                block.put("javaFullClassName", classInfo.fullClassName);
                block.put("javaCallbackBlock", true);
                block.put("javaCallbackInterface", callbackInterfaceNames.toString());
                block.put("javaCallbackMethod", "");
                addedNames.put(blockName,
                        classInfo.fullClassName + "#callback#"
                                + callbackInterfaceNames.toString());
                blocks.add(block);
            }

            // Each interface contributes its own @Override statement block.
            for (HashMap<String, Object> methodBlock : methodBlocks) {
                String methodBlockName = stringValue(methodBlock.get("name"));
                if (!addedNames.containsKey(methodBlockName)) {
                    addedNames.put(methodBlockName,
                            classInfo.fullClassName + "#callback#"
                                    + interfaceName + "#"
                                    + stringValue(methodBlock.get("javaCallbackMethod")));
                    blocks.add(methodBlock);
                }
            }
        }
    }

    private static int matchingBrace(String source, int open) {
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return -1;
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

package mod.yadev;

import com.besome.sketch.editor.LogicEditorActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import mod.hey.studios.editor.manage.block.ExtraBlockInfo;
import pro.sketchware.utility.FilePathUtil;
import pro.sketchware.utility.FileUtil;
import mod.yadev.javamanager.parser.JavaClassParser;
import mod.yadev.javamanager.parser.JavaMethodParser;
import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.model.JavaMethodSignature;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.parser.JavaSourceParser;
import mod.yadev.javamanager.types.JavaTypeInfo;
import mod.yadev.javamanager.types.JavaTypeRegistry;

/**
 * Builds Logic Editor blocks from public methods in project Java source files.
 * Dynamic definitions are resolved per project by BlockLoader.
 */
public final class JavaManagerBlocks {

    private static final String BLOCK_PREFIX = "yadev_java_";
    private static final String BLOCK_COLOR = "#7B1FA2";
    private static final Map<String, CacheEntry> CACHE = new HashMap<>();
    private static String currentProjectId;

    private JavaManagerBlocks() {}

    public static synchronized void setCurrentProject(String scId) {
        currentProjectId = scId;
    }

    public static synchronized String getCurrentProjectId() {
        return currentProjectId;
    }

    private static final class CacheEntry {
        final long signature;
        final ArrayList<HashMap<String, Object>> definitions;

        CacheEntry(long signature, ArrayList<HashMap<String, Object>> definitions) {
            this.signature = signature;
            this.definitions = definitions;
        }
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

    /** Finds one generated definition for the project's code generator. */
    public static ExtraBlockInfo findDefinition(String scId, String blockName) {
        if (blockName == null || !blockName.startsWith(BLOCK_PREFIX)) return null;

        for (HashMap<String, Object> map : getDefinitions(scId)) {
            if (blockName.equals(stringValue(map.get("name")))) {
                ExtraBlockInfo info = new ExtraBlockInfo();
                info.setName(blockName);
                info.setSpec(stringValue(map.get("spec")));
                info.setCode(stringValue(map.get("code")));
                info.setColor(0xff7B1FA2);
                return info;
            }
        }
        return null;
    }

    private static synchronized ArrayList<HashMap<String, Object>> getDefinitions(String scId) {
        ArrayList<HashMap<String, Object>> empty = new ArrayList<>();
        if (scId == null || scId.trim().isEmpty()) return empty;

        ArrayList<File> files = collectProjectJavaFiles(scId);
        long signature = calculateSignature(files);
        CacheEntry cached = CACHE.get(scId);
        if (cached != null && cached.signature == signature) {
            return new ArrayList<>(cached.definitions);
        }

        ArrayList<HashMap<String, Object>> definitions = new ArrayList<>();
        Map<String, String> addedNames = new HashMap<>();
        for (File file : files) {
            addJavaFileBlocks(file, definitions, addedNames);
        }

        CACHE.put(scId, new CacheEntry(signature, definitions));
        return new ArrayList<>(definitions);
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
            Map<String, String> addedNames) {
        String source = FileUtil.readFile(file.getAbsolutePath());
        if (source == null || source.trim().isEmpty()) return;

        String clean = JavaSourceParser.maskCommentsAndLiterals(source);
        JavaClassParser.ClassInfo classInfo = JavaClassParser.parse(clean, file.getName());
        if (classInfo == null) return;

        String className = classInfo.className;
        String fullClassName = classInfo.fullClassName;
        boolean canCreateDefaultInstance = classInfo.canCreateDefaultInstance;
        boolean canCreateContextInstance = classInfo.canCreateContextInstance;

        for (JavaMethodParser.MethodInfo parsedMethod : JavaMethodParser.parse(clean)) {
            if (parsedMethod.methodName.equals(className)) continue;
            if (parsedMethod.isAbstract()) continue;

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
                        supported = false;
                        break;
                    }
                    parsedParameters.add(parameter);
                    signatureParts.add(JavaTypeRegistry.isContextType(parameter.type)
                            ? "Context" : parameter.type);
                }
            }
            if (!supported) continue;

            JavaMethodInfo method = JavaMethodInfo.from(parsedMethod, parsedParameters);
            if (method == null) continue;

            boolean isStatic = method.isStatic();
            if (!isStatic && !canCreateDefaultInstance && !canCreateContextInstance) continue;

            ArrayList<String> specParts = new ArrayList<>();
            ArrayList<String> codeArgs = new ArrayList<>();
            for (int parameterIndex = 0;
                    parameterIndex < method.getParameters().size();
                    parameterIndex++) {
                JavaParameterParser.ParameterInfo parameter =
                        method.getParameters().get(parameterIndex);

                // Context is supplied by the generated Activity; it is not a user socket.
                if (JavaTypeRegistry.isContextType(parameter.type)) {
                    codeArgs.add("getApplicationContext()");
                    continue;
                }

                JavaTypeInfo parameterType =
                        JavaTypeRegistry.forParameterType(parameter.type);
                if (parameterType == null) {
                    supported = false;
                    break;
                }

                specParts.add(parameter.name + " "
                        + parameterType.getParameterPlaceholder());
                // Preserve the original Java parameter position for Sketchware's %N$s tokens.
                codeArgs.add(parameterType.formatArgument(parameterIndex + 1));
            }
            if (!supported) continue;

            JavaTypeInfo returnTypeInfo =
                    JavaTypeRegistry.forReturnType(method.getReturnType());
            String blockType = returnTypeInfo.getBlockType();
            if (blockType == null) continue;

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
            addedNames.put(blockName, canonicalSignature);

            StringBuilder spec = new StringBuilder(className)
                    .append(".").append(method.getMethodName());
            for (String part : specParts) spec.append(" ").append(part);

            String receiver = isStatic ? fullClassName : (canCreateContextInstance
                    ? "new " + fullClassName + "(getApplicationContext())"
                    : "new " + fullClassName + "()");
            String code = receiver + "." + method.getMethodName()
                    + "(" + joinStrings(codeArgs, ", ") + ")";
            if (" ".equals(blockType)) code += ";";

            HashMap<String, Object> map = new HashMap<>();
            map.put("name", blockName);
            map.put("type", blockType);
            map.put("typeName", returnTypeInfo.getTypeName());
            map.put("code", code);
            map.put("color", BLOCK_COLOR);
            map.put("palette", "-1");
            map.put("spec", spec.toString());
            map.put("javaClassName", className);
            map.put("javaFullClassName", fullClassName);
            map.put("javaMethodName", method.getMethodName());
            map.put("javaStatic", isStatic);
            map.put("javaSignature", legacySignature);
            map.put("javaCanonicalSignature", canonicalSignature);
            blocks.add(map);
        }
    }

    private static String joinStrings(ArrayList<String> values, String separator) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) result.append(separator);
            result.append(values.get(i));
        }
        return result.toString();
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

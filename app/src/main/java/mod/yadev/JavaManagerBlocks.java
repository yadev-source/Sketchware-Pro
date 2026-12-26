package mod.yadev;

import com.besome.sketch.editor.LogicEditorActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mod.hey.studios.editor.manage.block.ExtraBlockInfo;
import pro.sketchware.utility.FilePathUtil;
import pro.sketchware.utility.FileUtil;

/**
 * Builds Logic Editor blocks from public methods in project Java source files.
 * Dynamic definitions are resolved per project by BlockLoader.
 */
public final class JavaManagerBlocks {

    private static final String BLOCK_PREFIX = "yadev_java_";
    private static final String BLOCK_COLOR = "#7B1FA2";

    private static final Map<String, CacheEntry> CACHE = new HashMap<>();

    private static String currentProjectId;

    private JavaManagerBlocks() {
    }

    public static synchronized void setCurrentProject(String scId) {
        currentProjectId = scId;
    }

    public static synchronized String getCurrentProjectId() {
        return currentProjectId;
    }

    private static final class CacheEntry {
        final long signature;
        final ArrayList<HashMap<String, Object>> definitions;

        CacheEntry(
                long signature,
                ArrayList<HashMap<String, Object>> definitions
        ) {
            this.signature = signature;
            this.definitions = definitions;
        }
    }

    /**
     * Adds dynamic Java method definitions to the block definition list.
     */
    public static void addDefinitions(
            ArrayList<HashMap<String, Object>> arrayList,
            String scId
    ) {
        if (arrayList != null) {
            arrayList.addAll(getDefinitions(scId));
        }
    }

    /**
     * Adds class-name headers and methods belonging to each class.
     */
    public static void primaryBlocksE(
            LogicEditorActivity logicEditorActivity,
            int titleBgColor
    ) {
        if (logicEditorActivity == null) {
            return;
        }

        String scId = logicEditorActivity
                .getIntent()
                .getStringExtra("sc_id");

        if (scId == null || scId.isEmpty()) {
            scId = getCurrentProjectId();
        }

        ArrayList<HashMap<String, Object>> definitions =
                getDefinitions(scId);

        String currentClass = null;

        for (HashMap<String, Object> definition : definitions) {

            String className = stringValue(
                    definition.get("javaClassName")
            );

            String classKey = stringValue(
                    definition.get("javaFullClassName")
            );

            if (className.isEmpty()) {
                continue;
            }

            if (classKey.isEmpty()) {
                classKey = className;
            }

            if (!classKey.equals(currentClass)) {
                currentClass = classKey;
                logicEditorActivity.a(className, titleBgColor);
            }

            String type = stringValue(definition.get("type"));
            String typeName = stringValue(definition.get("typeName"));
            String name = stringValue(definition.get("name"));

            if (name.isEmpty()) {
                continue;
            }

            if (typeName.isEmpty()) {
                logicEditorActivity.a(type, name);
            } else {
                logicEditorActivity.a("", type, typeName, name);
            }
        }
    }

    /**
     * Finds one generated definition for the code generator.
     */
    public static ExtraBlockInfo findDefinition(
            String scId,
            String blockName
    ) {
        if (blockName == null ||
                !blockName.startsWith(BLOCK_PREFIX)) {
            return null;
        }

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

    private static synchronized ArrayList<HashMap<String, Object>>
    getDefinitions(String scId) {

        ArrayList<HashMap<String, Object>> empty =
                new ArrayList<>();

        if (scId == null || scId.trim().isEmpty()) {
            return empty;
        }

        ArrayList<File> files = collectProjectJavaFiles(scId);

        long signature = calculateSignature(files);

        CacheEntry cached = CACHE.get(scId);

        if (cached != null && cached.signature == signature) {
            return new ArrayList<>(cached.definitions);
        }

        ArrayList<HashMap<String, Object>> definitions =
                new ArrayList<>();

        Set<String> addedNames = new HashSet<>();

        for (File file : files) {
            addJavaFileBlocks(file, definitions, addedNames);
        }

        CACHE.put(
                scId,
                new CacheEntry(signature, definitions)
        );

        return new ArrayList<>(definitions);
    }

    private static ArrayList<File> collectProjectJavaFiles(
            String scId
    ) {
        ArrayList<File> files = new ArrayList<>();

        Set<String> paths = new HashSet<>();

        collectJavaFiles(
                SrcMainJava.getInjectJavaDir(scId),
                files,
                paths
        );

        collectJavaFiles(
                new File(new FilePathUtil().getPathJava(scId)),
                files,
                paths
        );

        Collections.sort(
                files,
                (a, b) -> a.getAbsolutePath()
                        .compareTo(b.getAbsolutePath())
        );

        return files;
    }

    private static void collectJavaFiles(
            File file,
            ArrayList<File> result,
            Set<String> paths
    ) {
        if (file == null || !file.exists()) {
            return;
        }

        if (file.isDirectory()) {

            File[] children = file.listFiles();

            if (children == null) {
                return;
            }

            for (File child : children) {
                collectJavaFiles(child, result, paths);
            }

        } else if (file.isFile()
                && file.getName().endsWith(".java")) {

            String path;

            try {
                path = file.getCanonicalPath();
            } catch (Exception ignored) {
                path = file.getAbsolutePath();
            }

            if (paths.add(path)) {
                result.add(file);
            }
        }
    }

    private static long calculateSignature(
            ArrayList<File> files
    ) {
        long value = 1125899906842597L;

        for (File file : files) {

            value = value * 31
                    + file.getAbsolutePath().hashCode();

            value = value * 31
                    + file.lastModified();

            value = value * 31
                    + file.length();
        }

        return value;
    }

    private static void addJavaFileBlocks(
            File file,
            ArrayList<HashMap<String, Object>> blocks,
            Set<String> addedNames
    ) {
        String source = FileUtil.readFile(file.getAbsolutePath());

        if (source == null || source.trim().isEmpty()) {
            return;
        }

        String clean = maskCommentsAndLiterals(source);

        if (isAndroidComponent(clean)) {
            return;
        }

        String packageName = "";

        Matcher packageMatcher = Pattern.compile(
                "(?m)^\\s*package\\s+([\\w.]+)\\s*;"
        ).matcher(clean);

        if (packageMatcher.find()) {
            packageName = packageMatcher.group(1);
        }

        String className = file.getName().substring(
                0,
                file.getName().length() - 5
        );

        String fullClassName = packageName.isEmpty()
                ? className
                : packageName + "." + className;

        if (!Pattern.compile(
                "\\bpublic\\s+(?:(?:final|abstract)\\s+)*class\\s+"
                        + Pattern.quote(className)
                        + "\\b"
        ).matcher(clean).find()) {
            return;
        }

        boolean canCreateDefaultInstance =
                hasAccessibleNoArgConstructor(clean, className);

        // Public methods only. Static and instance methods are supported.
        Pattern methodPattern = Pattern.compile(
                "\\bpublic\\s+" +
                "((?:(?:static|final|synchronized|native|strictfp|abstract|default)\\s+)*)" +
                "([\\w.$<>?,\\[\\] ]+?)\\s+" +
                "(\\w+)\\s*\\(([^)]*)\\)\\s*" +
                "(?:throws\\s+[\\w.$,\\s]+)?[\\{;]"
        );

        Matcher matcher = methodPattern.matcher(clean);

        while (matcher.find()) {

            String modifiers = matcher.group(1) == null
                    ? ""
                    : matcher.group(1);

            String returnType = normalizeType(matcher.group(2));

            String methodName = matcher.group(3);

            String paramsText = matcher.group(4).trim();

            // Constructors are not methods.
            if (methodName.equals(className)) {
                continue;
            }

            if (modifiers.contains("abstract")) {
                continue;
            }

            boolean isStatic = modifiers.matches(
                    "(?s).*\\bstatic\\b.*"
            );

            if (!isStatic && !canCreateDefaultInstance) {
                continue;
            }

            ArrayList<String> specParts = new ArrayList<>();
            ArrayList<String> codeArgs = new ArrayList<>();
            ArrayList<String> signatureParts = new ArrayList<>();

            boolean supported = true;

            if (!paramsText.isEmpty()) {

                for (String rawParam : splitParams(paramsText)) {

                    ParsedParameter parameter =
                            parseParameter(rawParam);

                    if (parameter == null) {
                        supported = false;
                        break;
                    }

                    // Context diberikan otomatis oleh Activity Sketchware.
                    if (parameter.type.equals("Context")) {
                        codeArgs.add("getApplicationContext()");
                        signatureParts.add(parameter.type);
                        continue;
                    }
                    
                    String placeholder = specPlaceholderForParam(parameter.type);
                    if (placeholder == null) {
                        supported = false;
                        break;
                    }
                    
                    specParts.add(parameter.name + " " + placeholder);
                    codeArgs.add(codeArgForParam(parameter.type, codeArgs.size() + 1));
                    signatureParts.add(parameter.type);
                }
            }

            if (!supported) {
                continue;
            }

            String blockType = blockTypeForReturn(returnType);

            if (blockType == null) {
                continue;
            }

            String signature = signatureParts.isEmpty()
                    ? ""
                    : "_" + joinStrings(signatureParts, "_");

            String blockName = (
                    BLOCK_PREFIX
                            + fullClassName
                            + "_"
                            + methodName
                            + signature
            ).replaceAll("[^A-Za-z0-9_]", "_");

            if (!addedNames.add(blockName)) {
                continue;
            }

            StringBuilder spec = new StringBuilder();

            spec.append(className)
                    .append(".")
                    .append(methodName);

            for (String part : specParts) {
                spec.append(" ").append(part);
            }

            String receiver = isStatic
                    ? fullClassName
                    : "new " + fullClassName + "()";

            String code = receiver
                    + "."
                    + methodName
                    + "("
                    + joinStrings(codeArgs, ", ")
                    + ")";

            if (" ".equals(blockType)) {
                code += ";";
            }

            HashMap<String, Object> map = new HashMap<>();

            map.put("name", blockName);
            map.put("type", blockType);
            map.put("typeName", typeNameForReturn(returnType));
            map.put("code", code);
            map.put("color", BLOCK_COLOR);
            map.put("palette", "-1");
            map.put("spec", spec.toString());

            map.put("javaClassName", className);
            map.put("javaFullClassName", fullClassName);
            map.put("javaMethodName", methodName);
            map.put("javaStatic", isStatic);
            map.put("javaSignature", signature);

            blocks.add(map);
        }
    }

    private static boolean isAndroidComponent(String source) {
        return Pattern.compile(
                "\\bextends\\s+(?:[\\w.]+\\.)?"
                        + "(?:AppCompatActivity|Activity|Fragment|Service|BroadcastReceiver|ContentProvider)\\b"
        ).matcher(source).find();
    }

    private static boolean hasAccessibleNoArgConstructor(
            String source,
            String className
    ) {
        Matcher constructors = Pattern.compile(
                "(?m)\\b(public|protected|private)?\\s*"
                        + Pattern.quote(className)
                        + "\\s*\\(([^)]*)\\)\\s*"
                        + "(?:throws\\s+[\\w.$,\\s]+)?\\{"
        ).matcher(source);

        boolean foundConstructor = false;

        while (constructors.find()) {

            foundConstructor = true;

            String visibility = constructors.group(1);
            String params = constructors.group(2).trim();

            if (params.isEmpty()
                    && (visibility == null || visibility.equals("public"))) {
                return true;
            }
        }

        // Java supplies a default constructor when no constructor is declared.
        return !foundConstructor
                && !Pattern.compile(
                        "\\bpublic\\s+abstract\\s+class\\s+"
                                + Pattern.quote(className)
                                + "\\b"
                ).matcher(source).find()
                && Pattern.compile(
                        "\\bpublic\\s+(?:(?:final)\\s+)*class\\s+"
                                + Pattern.quote(className)
                                + "\\b"
                ).matcher(source).find();
    }

    private static final class ParsedParameter {

        final String type;
        final String name;

        ParsedParameter(String type, String name) {
            this.type = type;
            this.name = name;
        }
    }

    private static ParsedParameter parseParameter(String raw) {

        String parameter = raw.trim();

        parameter = parameter.replaceAll(
                "@[\\w.]+(?:\\([^)]*\\))?\\s*",
                ""
        );

        parameter = parameter.replaceFirst(
                "^final\\s+",
                ""
        ).trim();

        parameter = parameter.replace("...", "[]");

        Matcher matcher = Pattern.compile(
                "(.+?)\\s+([A-Za-z_$][\\w$]*)$"
        ).matcher(parameter);

        if (!matcher.find()) {
            return null;
        }

        String type = normalizeType(matcher.group(1));
        String name = matcher.group(2);

        if (type.isEmpty() || name.isEmpty()) {
            return null;
        }

        return new ParsedParameter(type, name);
    }

    private static String normalizeType(String type) {
        return type.replaceAll("\\s+", "")
                .replace("java.lang.", "")
                .replace("java.util.", "")
                .replace("android.content.", "")
                .replace("android.app.", "")
                .replace("android.view.", "")
                .replace("android.widget.", "");
    }   

    // =========================================================
    // LIST TYPE DETECTION
    // =========================================================

    private static boolean isStringList(String type) {

        return type.equals("List<String>")
                || type.equals("ArrayList<String>");
    }

    private static boolean isNumberList(String type) {

        return type.equals("List<Integer>")
                || type.equals("ArrayList<Integer>")
                || type.equals("List<Double>")
                || type.equals("ArrayList<Double>");
    }

    private static boolean isMapList(String type) {

        return type.equals("List<Map<String,Object>>")
                || type.equals("ArrayList<Map<String,Object>>")
                || type.equals("List<HashMap<String,Object>>")
                || type.equals("ArrayList<HashMap<String,Object>>");
    }

    // =========================================================
    // RETURN BLOCK TYPE
    // =========================================================

    private static String blockTypeForReturn(String type) {

        switch (type) {

            case "void":
                return " ";

            case "String":
            case "CharSequence":
                return "s";

            case "boolean":
            case "Boolean":
                return "b";

            case "byte":
            case "short":
            case "int":
            case "long":
            case "float":
            case "double":
            case "Byte":
            case "Short":
            case "Integer":
            case "Long":
            case "Float":
            case "Double":
            case "Number":
                return "d";

            case "HashMap<String,Object>":
            case "Map<String,Object>":
                return "a";

            default:

                if (isStringList(type)
                        || isNumberList(type)
                        || isMapList(type)) {
                    return "l";
                }

                return "v";
        }
    }

    // =========================================================
    // RETURN BLOCK TYPE NAME
    // =========================================================

    private static String typeNameForReturn(String type) {

        if (isStringList(type)) {
            return "List String";
        }

        if (isNumberList(type)) {
            return "List Number";
        }

        if (isMapList(type)) {
            return "List Map";
        }

        switch (type) {

            case "void":
            case "String":
            case "CharSequence":
            case "boolean":
            case "Boolean":
            case "byte":
            case "short":
            case "int":
            case "long":
            case "float":
            case "double":
            case "Byte":
            case "Short":
            case "Integer":
            case "Long":
            case "Float":
            case "Double":
            case "Number":
                return "";

            default:
                return type;
        }
    }

    // =========================================================
    // PARAMETER PLACEHOLDER
    // =========================================================

    private static String specPlaceholderForParam(String type) {

        switch (type) {

            case "String":
            case "CharSequence":
                return "%s";

            case "byte":
            case "short":
            case "int":
            case "long":
            case "float":
            case "double":
            case "Byte":
            case "Short":
            case "Integer":
            case "Long":
            case "Float":
            case "Double":
            case "Number":
                return "%d";

            case "boolean":
            case "Boolean":
                return "%b";

            case "HashMap<String,Object>":
            case "Map<String,Object>":
                return "%m.varMap";

            default:

                if (isStringList(type)) {
                    return "%m.listStr";
                }

                if (isNumberList(type)) {
                    return "%m.listInt";
                }

                if (isMapList(type)) {
                    return "%m.listMap";
                }

                return null;
        }
    }

    // =========================================================
    // CODE ARGUMENT
    // =========================================================

    private static String codeArgForParam(
            String type,
            int index
    ) {
        String value = "%" + index + "$s";

        switch (type) {

            case "byte":
            case "Byte":
                return "(byte)" + value;

            case "short":
            case "Short":
                return "(short)" + value;

            case "int":
            case "Integer":
                return "(int)" + value;

            case "long":
            case "Long":
                return "(long)" + value;

            case "float":
            case "Float":
                return "(float)" + value;

            case "double":
            case "Double":
            case "Number":
                return "(double)" + value;

            default:
                return value;
        }
    }

    // =========================================================
    // PARAMETER SPLITTER
    // =========================================================

    private static ArrayList<String> splitParams(String text) {

        ArrayList<String> result = new ArrayList<>();

        int angle = 0;
        int paren = 0;
        int bracket = 0;
        int start = 0;

        for (int i = 0; i < text.length(); i++) {

            char c = text.charAt(i);

            if (c == '<') {
                angle++;
            } else if (c == '>') {
                angle--;
            } else if (c == '(') {
                paren++;
            } else if (c == ')') {
                paren--;
            } else if (c == '[') {
                bracket++;
            } else if (c == ']') {
                bracket--;
            } else if (c == ','
                    && angle == 0
                    && paren == 0
                    && bracket == 0) {

                result.add(text.substring(start, i));
                start = i + 1;
            }
        }

        result.add(text.substring(start));

        return result;
    }

    // =========================================================
    // MASK COMMENTS AND LITERALS
    // =========================================================

    /**
     * Masks comments and literals while preserving source offsets
     * and line breaks.
     */
    private static String maskCommentsAndLiterals(String source) {

        StringBuilder out = new StringBuilder(source);

        final int NORMAL = 0;
        final int LINE = 1;
        final int BLOCK = 2;
        final int STRING = 3;
        final int CHAR = 4;
        final int TEXT_BLOCK = 5;

        int state = NORMAL;
        boolean escaped = false;

        for (int i = 0; i < source.length(); i++) {

            char c = source.charAt(i);

            char n = i + 1 < source.length()
                    ? source.charAt(i + 1)
                    : '\0';

            char n2 = i + 2 < source.length()
                    ? source.charAt(i + 2)
                    : '\0';

            if (state == NORMAL) {

                if (c == '/' && n == '/') {

                    out.setCharAt(i, ' ');
                    out.setCharAt(i + 1, ' ');

                    i++;
                    state = LINE;

                } else if (c == '/' && n == '*') {

                    out.setCharAt(i, ' ');
                    out.setCharAt(i + 1, ' ');

                    i++;
                    state = BLOCK;

                } else if (c == '"' && n == '"' && n2 == '"') {

                    out.setCharAt(i, ' ');
                    out.setCharAt(i + 1, ' ');
                    out.setCharAt(i + 2, ' ');

                    i += 2;
                    state = TEXT_BLOCK;

                } else if (c == '"') {

                    out.setCharAt(i, ' ');
                    state = STRING;
                    escaped = false;

                } else if (c == '\'') {

                    out.setCharAt(i, ' ');
                    state = CHAR;
                    escaped = false;
                }

            } else if (state == LINE) {

                if (c == '\n' || c == '\r') {
                    state = NORMAL;
                } else {
                    out.setCharAt(i, ' ');
                }

            } else if (state == BLOCK) {

                if (c == '*' && n == '/') {

                    out.setCharAt(i, ' ');
                    out.setCharAt(i + 1, ' ');

                    i++;
                    state = NORMAL;

                } else if (c != '\n' && c != '\r') {

                    out.setCharAt(i, ' ');
                }

            } else if (state == STRING || state == CHAR) {

                if (c != '\n' && c != '\r') {
                    out.setCharAt(i, ' ');
                }

                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if ((state == STRING && c == '"')
                        || (state == CHAR && c == '\'')) {
                    state = NORMAL;
                }

            } else if (state == TEXT_BLOCK) {

                if (c == '"' && n == '"' && n2 == '"') {

                    out.setCharAt(i, ' ');
                    out.setCharAt(i + 1, ' ');
                    out.setCharAt(i + 2, ' ');

                    i += 2;
                    state = NORMAL;

                } else if (c != '\n' && c != '\r') {

                    out.setCharAt(i, ' ');
                }
            }
        }

        return out.toString();
    }

    // =========================================================
    // STRING UTILITIES
    // =========================================================

    private static String joinStrings(
            ArrayList<String> values,
            String separator
    ) {
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < values.size(); i++) {

            if (i > 0) {
                result.append(separator);
            }

            result.append(values.get(i));
        }

        return result.toString();
    }

    private static String stringValue(Object value) {
        return value == null
                ? ""
                : String.valueOf(value);
    }
}
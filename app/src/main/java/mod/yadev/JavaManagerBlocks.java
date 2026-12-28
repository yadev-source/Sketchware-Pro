package mod.yadev;

import com.besome.sketch.editor.LogicEditorActivity;

import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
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

    private JavaManagerBlocks() {}

    public static synchronized void setCurrentProject(String scId) {
        currentProjectId = scId;
    }

    public static synchronized String getCurrentProjectId() {
        return currentProjectId;
    }

    /**
     * Invalidates cached definitions for one project.
     * Call this after creating, editing, deleting, or moving project Java files.
     */
    public static synchronized void invalidateProject(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;
        CACHE.remove(scId);
    }

    /** Invalidates every project's cached Java block definitions. */
    public static synchronized void invalidateAll() {
        CACHE.clear();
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
    public static void primaryBlocksE(
            LogicEditorActivity logicEditorActivity, int titleBgColor) {
        if (logicEditorActivity == null) return;

        String scId = null;
        if (logicEditorActivity.getIntent() != null) {
            scId = logicEditorActivity.getIntent().getStringExtra("sc_id");
        }
        if (scId == null || scId.trim().isEmpty()) scId = getCurrentProjectId();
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
        Set<String> addedNames = new HashSet<>();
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
            java.util.Arrays.sort(children,
                    (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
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

    /**
     * Calculates a content-based fingerprint. Length and lastModified alone can miss
     * edits when an editor preserves timestamps or replaces a file with same-size data.
     */
    private static long calculateSignature(ArrayList<File> files) {
        long value = 1125899906842597L;
        for (File file : files) {
            value = value * 31 + file.getAbsolutePath().hashCode();
            value = value * 31 + file.length();
            value = value * 31 + file.lastModified();
            value = value * 31 + calculateFileHash(file);
        }
        return value;
    }

    private static long calculateFileHash(File file) {
        try (FileInputStream input = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            byte[] hash = digest.digest();
            long value = 0L;
            for (int i = 0; i < Math.min(8, hash.length); i++) {
                value = (value << 8) | (hash[i] & 0xffL);
            }
            return value;
        } catch (Exception ignored) {
            // A failed read must not silently reuse a cache entry.
            return file.lastModified() ^ file.length() ^ System.nanoTime();
        }
    }

    private static void addJavaFileBlocks(
            File file,
            ArrayList<HashMap<String, Object>> blocks,
            Set<String> addedNames) {
        String source = FileUtil.readFile(file.getAbsolutePath());
        if (source == null || source.trim().isEmpty()) return;

        String clean = maskCommentsAndLiterals(source);
        if (isAndroidComponent(clean)) return;

        String packageName = "";
        Matcher packageMatcher = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(clean);
        if (packageMatcher.find()) packageName = packageMatcher.group(1);

        String className = file.getName().substring(0, file.getName().length() - 5);
        String fullClassName = packageName.isEmpty() ? className : packageName + "." + className;
        if (!Pattern.compile("\\bpublic\\s+(?:(?:final|abstract)\\s+)*class\\s+"
                + Pattern.quote(className) + "\\b").matcher(clean).find()) {
            return;
        }
        boolean canCreateDefaultInstance = hasAccessibleNoArgConstructor(clean, className);
        boolean canCreateContextInstance = hasAccessibleContextConstructor(clean, className);

        // public methods only; both static and instance methods are included.
        Pattern methodPattern = Pattern.compile(
                "\\bpublic\\s+" +
                "((?:(?:static|final|synchronized|native|strictfp|abstract|default)\\s+)*)" +
                "(?:<([^<>]+)>\\s*)?" +
                "([\\w.$<>?,\\[\\] ]+?)\\s+" +
                "(\\w+)\\s*\\(([^)]*)\\)\\s*" +
                "(?:throws\\s+[\\w.$,\\s]+)?[\\{;]"
        );
        Matcher matcher = methodPattern.matcher(clean);

        while (matcher.find()) {
            String modifiers = matcher.group(1) == null ? "" : matcher.group(1);
            String genericDeclaration = matcher.group(2);
            String returnType = normalizeType(matcher.group(3));
            String methodName = matcher.group(4);
            String paramsText = matcher.group(5).trim();

            // Constructors are not methods.
            if (methodName.equals(className)) continue;
            if (modifiers.contains("abstract")) continue;

            boolean isStatic = modifiers.matches("(?s).*\\bstatic\\b.*");
            if (!isStatic && !canCreateDefaultInstance && !canCreateContextInstance) continue;

            ArrayList<String> specParts = new ArrayList<>();
            ArrayList<String> codeArgs = new ArrayList<>();
            ArrayList<String> signatureParts = new ArrayList<>();
            int socketIndex = 0;
            boolean supported = true;

            Map<String, String> genericTypes = resolveGenericTypes(
                    genericDeclaration, returnType, paramsText);
            if (!paramsText.isEmpty()) {
                ArrayList<String> rawParameters = splitParams(paramsText);
                for (int parameterIndex = 0; parameterIndex < rawParameters.size(); parameterIndex++) {
                    ParsedParameter parameter = parseParameter(rawParameters.get(parameterIndex));
                    if (parameter == null) {
                        supported = false;
                        break;
                    }
                    parameter = resolveGenericParameter(parameter, genericTypes);

                    // Context is supplied by the generated Activity; it is not a user socket.
                    if (isContextType(parameter.type)) {
                        codeArgs.add("getApplicationContext()");
                        signatureParts.add("Context");
                        continue;
                    }

                    String placeholder = specPlaceholderForParam(parameter.type);
                    if (placeholder == null) {
                        supported = false;
                        break;
                    }
                    specParts.add(parameter.name + " " + placeholder);
                    // Keep the original Java parameter position for Sketchware's %N$s tokens.
                    socketIndex++;
                    codeArgs.add(codeArgForParam(parameter.type, socketIndex));
                    signatureParts.add(parameter.type);
                }
            }
            if (!supported) continue;

            returnType = resolveGenericType(returnType, genericTypes);
            String blockType = blockTypeForReturn(returnType);
            if (blockType == null) continue;

            // Include the normalized parameter types in the ID. Keep sanitization
            // deterministic so overloads remain distinct even with qualified/generic types.
            String signature = signatureParts.isEmpty()
                    ? "_noargs"
                    : "_" + joinStrings(signatureParts, "_");
            String blockName = (BLOCK_PREFIX + fullClassName + "_" + methodName + signature)
                    .replaceAll("[^A-Za-z0-9_]", "_");
            if (!addedNames.add(blockName)) continue;

            StringBuilder spec = new StringBuilder(className).append(".").append(methodName);
            for (String part : specParts) spec.append(" ").append(part);

            String receiver = isStatic ? fullClassName : (canCreateContextInstance
                    ? "new " + fullClassName + "(getApplicationContext())"
                    : "new " + fullClassName + "()");
            String code = receiver + "." + methodName + "(" + joinStrings(codeArgs, ", ") + ")";
            if (" ".equals(blockType)) code += ";";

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
        return Pattern.compile("\\bextends\\s+(?:[\\w.]+\\.)?"
                + "(?:AppCompatActivity|Activity|Fragment|Service|BroadcastReceiver|ContentProvider)\\b")
                .matcher(source).find();
    }

    private static boolean hasAccessibleNoArgConstructor(String source, String className) {
        Matcher constructors = Pattern.compile(
                "(?m)\\b(public|protected|private)?\\s*" + Pattern.quote(className)
                        + "\\s*\\(([^)]*)\\)\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{")
                .matcher(source);
        boolean foundConstructor = false;
        while (constructors.find()) {
            foundConstructor = true;
            String visibility = constructors.group(1);
            String params = constructors.group(2).trim();
            if (params.isEmpty() && (visibility == null || visibility.equals("public"))) {
                return true;
            }
        }
        // Java supplies a public default constructor when a public class declares none.
        return !foundConstructor
                && !Pattern.compile("\\bpublic\\s+abstract\\s+class\\s+"
                        + Pattern.quote(className) + "\\b").matcher(source).find()
                && Pattern.compile("\\bpublic\\s+(?:(?:final)\\s+)*class\\s+"
                        + Pattern.quote(className) + "\\b").matcher(source).find();
    }

    /**
     * Resolves simple method type variables from their declared parameter types.
     * Example: <T> T getValue(T value) maps T to a supported input type when possible.
     * Bounded variables are accepted only when their bound is itself supported.
     */
    private static Map<String, String> resolveGenericTypes(
            String declaration, String returnType, String paramsText) {
        Map<String, String> result = new HashMap<>();
        if (declaration == null || declaration.trim().isEmpty()) return result;

        ArrayList<String> variables = splitParams(declaration);
        ArrayList<String> parameters = paramsText == null || paramsText.trim().isEmpty()
                ? new ArrayList<String>() : splitParams(paramsText);

        for (String variable : variables) {
            String[] parts = variable.trim().split("\\s+extends\\s+", 2);
            String variableName = parts[0].trim();
            if (!variableName.matches("[A-Za-z_$][\\w$]*")) continue;

            String resolved = null;
            if (parts.length == 2) {
                String bound = normalizeType(parts[1]);
                if (isSupportedGenericType(bound)) resolved = bound;
            }

            if (resolved == null) {
                boolean usedAsParameter = false;
                for (String raw : parameters) {
                    ParsedParameter parameter = parseParameter(raw);
                    if (parameter != null && parameter.type.equals(variableName)) {
                        usedAsParameter = true;
                        break;
                    }
                }

                // An unbounded type variable has no concrete type in Java source.
                // For the common identity-style method (<T> T method(T value)),
                // expose a String socket. Java infers T=String at the generated call.
                if (usedAsParameter && normalizeType(returnType).equals(variableName)) {
                    resolved = "String";
                }
            }
            if (resolved != null) result.put(variableName, resolved);
        }
        return result;
    }

    private static ParsedParameter resolveGenericParameter(
            ParsedParameter parameter, Map<String, String> genericTypes) {
        String resolved = resolveGenericType(parameter.type, genericTypes);
        return resolved.equals(parameter.type)
                ? parameter : new ParsedParameter(resolved, parameter.name);
    }

    private static String resolveGenericType(String type, Map<String, String> genericTypes) {
        String resolved = genericTypes.get(type);
        return resolved == null ? type : resolved;
    }

    private static boolean isSupportedGenericType(String type) {
        return specPlaceholderForParam(type) != null && blockTypeForReturn(type) != null;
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
        parameter = parameter.replaceAll("@[\\w.]+(?:\\([^)]*\\))?\\s*", "");
        parameter = parameter.replaceFirst("^final\\s+", "").trim();
        parameter = parameter.replace("...", "[]");
        Matcher matcher = Pattern.compile("(.+?)\\s+([A-Za-z_$][\\w$]*)$").matcher(parameter);
        if (!matcher.find()) return null;
        String type = normalizeType(matcher.group(1));
        String name = matcher.group(2);
        if (type.isEmpty() || name.isEmpty()) return null;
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

    private static boolean isContextType(String type) {
        return "Context".equals(type);
    }

    private static boolean hasAccessibleContextConstructor(String source, String className) {
        Matcher constructors = Pattern.compile(
                "(?m)\\bpublic\\s*" + Pattern.quote(className)
                        + "\\s*\\(\\s*(?:final\\s+)?(?:[\\w.$]+\\.)?Context\\s+[\\w$]+\\s*\\)"
                        + "\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{")
                .matcher(source);
        return constructors.find();
    }

    private static String blockTypeForReturn(String type) {
        switch (type) {
            case "void": return " ";
            case "String":
            case "CharSequence": return "s";
            case "boolean":
            case "Boolean": return "b";
    
            case "byte": case "short": case "int": case "long":
            case "float": case "double": case "Byte": case "Short":
            case "Integer": case "Long": case "Float": case "Double":
            case "Number": return "d";
    
            case "HashMap<String,Object>":
            case "Map<String,Object>": return "a";
    
            case "List<String>":
            case "ArrayList<String>":
            case "List<Double>":
            case "ArrayList<Double>":
            case "List<HashMap<String,Object>>":
            case "ArrayList<HashMap<String,Object>>":
                return "l";
    
            default: return null;
        }
    }

    private static String typeNameForReturn(String type) {
        switch (type) {
            case "List<String>":
            case "ArrayList<String>":
                return "List String";
    
            case "List<Double>":
            case "ArrayList<Double>":
                return "List Number";
    
            case "List<HashMap<String,Object>>":
            case "ArrayList<HashMap<String,Object>>":
                return "List Map";
    
            default:
                return type.equals("void") || type.equals("String")
                        || type.equals("CharSequence")
                        || type.equals("boolean")
                        || type.equals("Boolean")
                        || type.matches("(byte|short|int|long|float|double|Byte|Short|Integer|Long|Float|Double|Number)")
                        ? "" : type;
        }
    }

    private static String specPlaceholderForParam(String type) {
        switch (type) {
            case "String":
            case "CharSequence":
                return "%s";
    
            case "byte": case "short": case "int": case "long":
            case "float": case "double": case "Byte": case "Short":
            case "Integer": case "Long": case "Float": case "Double":
            case "Number":
                return "%d";
    
            case "boolean":
            case "Boolean":
                return "%b";
    
            case "HashMap<String,Object>":
            case "Map<String,Object>":
                return "%m.varMap";
    
            case "List<String>":
            case "ArrayList<String>":
                return "%m.listStr";
    
            case "List<Double>":
            case "ArrayList<Double>":
                return "%m.listInt";
    
            case "List<HashMap<String,Object>>":
            case "ArrayList<HashMap<String,Object>>":
                return "%m.listMap";
    
            default:
                return null;
        }
    }

    private static String codeArgForParam(String type, int index) {
        String value = "%" + index + "$s";
        switch (type) {
            case "byte": case "Byte": return "(byte)" + value;
            case "short": case "Short": return "(short)" + value;
            case "int": case "Integer": return "(int)" + value;
            case "long": case "Long": return "(long)" + value;
            case "float": case "Float": return "(float)" + value;
            case "double": case "Double": case "Number": return "(double)" + value;
            default: return value;
        }
    }

    private static ArrayList<String> splitParams(String text) {
        ArrayList<String> result = new ArrayList<>();
        int angle = 0, paren = 0, bracket = 0, start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') angle++;
            else if (c == '>') angle--;
            else if (c == '(') paren++;
            else if (c == ')') paren--;
            else if (c == '[') bracket++;
            else if (c == ']') bracket--;
            else if (c == ',' && angle == 0 && paren == 0 && bracket == 0) {
                result.add(text.substring(start, i));
                start = i + 1;
            }
        }
        result.add(text.substring(start));
        return result;
    }

    /** Masks comments and literals while preserving source offsets and line breaks. */
    private static String maskCommentsAndLiterals(String source) {
        StringBuilder out = new StringBuilder(source);
        final int NORMAL = 0, LINE = 1, BLOCK = 2, STRING = 3, CHAR = 4, TEXT_BLOCK = 5;
        int state = NORMAL;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            char n = i + 1 < source.length() ? source.charAt(i + 1) : '\0';
            char n2 = i + 2 < source.length() ? source.charAt(i + 2) : '\0';

            if (state == NORMAL) {
                if (c == '/' && n == '/') { out.setCharAt(i, ' '); out.setCharAt(i + 1, ' '); i++; state = LINE; }
                else if (c == '/' && n == '*') { out.setCharAt(i, ' '); out.setCharAt(i + 1, ' '); i++; state = BLOCK; }
                else if (c == '"' && n == '"' && n2 == '"') { out.setCharAt(i, ' '); out.setCharAt(i + 1, ' '); out.setCharAt(i + 2, ' '); i += 2; state = TEXT_BLOCK; }
                else if (c == '"') { out.setCharAt(i, ' '); state = STRING; escaped = false; }
                else if (c == '\'') { out.setCharAt(i, ' '); state = CHAR; escaped = false; }
            } else if (state == LINE) {
                if (c == '\n' || c == '\r') state = NORMAL;
                else out.setCharAt(i, ' ');
            } else if (state == BLOCK) {
                if (c == '*' && n == '/') { out.setCharAt(i, ' '); out.setCharAt(i + 1, ' '); i++; state = NORMAL; }
                else if (c != '\n' && c != '\r') out.setCharAt(i, ' ');
            } else if (state == STRING || state == CHAR) {
                if (c != '\n' && c != '\r') out.setCharAt(i, ' ');
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if ((state == STRING && c == '"') || (state == CHAR && c == '\'')) state = NORMAL;
            } else if (state == TEXT_BLOCK) {
                if (c == '"' && n == '"' && n2 == '"') {
                    out.setCharAt(i, ' '); out.setCharAt(i + 1, ' '); out.setCharAt(i + 2, ' '); i += 2; state = NORMAL;
                } else if (c != '\n' && c != '\r') out.setCharAt(i, ' ');
            }
        }
        return out.toString();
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

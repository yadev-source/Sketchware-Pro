package mod.yadev;

import com.besome.sketch.editor.LogicEditorActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pro.sketchware.utility.FilePathUtil;
import pro.sketchware.utility.FileUtil;

public class JavaManagerBlocks {

    // Register dynamic blocks from Java files in Java/Kotlin Manager.
    public static void addDefinitions(
            ArrayList<HashMap<String, Object>> arrayList, String scId) {
        arrayList.addAll(javaManagerBlocks(scId));
    }

    public static void primaryBlocksE(
            LogicEditorActivity logicEditorActivity, int titleBgColor) {
        String scId = logicEditorActivity.getIntent().getStringExtra("sc_id");
        ArrayList<HashMap<String, Object>> blocks = javaManagerBlocks(scId);
        if (blocks.isEmpty()) return;

        logicEditorActivity.a("Java/Kotlin Manager", titleBgColor);
        for (HashMap<String, Object> block : blocks) {
            String type = String.valueOf(block.get("type"));
            String typeName = String.valueOf(block.get("typeName"));
            String name = String.valueOf(block.get("name"));
            if (typeName.isEmpty()) {
                logicEditorActivity.a(type, name);
            } else {
                logicEditorActivity.a("", type, typeName, name);
            }
        }
    }

    private static ArrayList<HashMap<String, Object>> javaManagerBlocks(String scId) {
        ArrayList<HashMap<String, Object>> blocks = new ArrayList<>();
        if (scId == null || scId.isEmpty()) return blocks;

        ArrayList<File> files = new ArrayList<>();
        collectJavaFiles(SrcMainJava.getInjectJavaDir(scId), files);
        collectJavaFiles(new File(new FilePathUtil().getPathJava(scId)), files);
        Collections.sort(files,
                (first, second) -> first.getAbsolutePath().compareTo(second.getAbsolutePath()));

        Set<String> addedNames = new HashSet<>();
        for (File file : files) {
            addJavaFileBlocks(file, blocks, addedNames);
        }
        return blocks;
    }

    private static void collectJavaFiles(File file, ArrayList<File> result) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) return;
            for (File child : children) {
                collectJavaFiles(child, result);
            }
        } else if (file.getName().endsWith(".java")) {
            result.add(file);
        }
    }

    private static void addJavaFileBlocks(
            File file,
            ArrayList<HashMap<String, Object>> blocks,
            Set<String> addedNames) {
        String content = FileUtil.readFile(file.getAbsolutePath());
        if (content == null || content.isEmpty()) return;
        String clean = stripCommentsAndStrings(content);

        // Skip Android components, their methods are not plain helper blocks.
        if (Pattern.compile(
                        "\\bextends\\s+(?:[\\w.]+\\.)?"
                                + "(?:AppCompatActivity|Activity|Fragment|Service"
                                + "|BroadcastReceiver|ContentProvider)\\b")
                .matcher(clean)
                .find()) {
            return;
        }

        String packageName = "";
        Matcher packageMatcher =
                Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(clean);
        if (packageMatcher.find()) {
            packageName = packageMatcher.group(1);
        }

        String className = file.getName().substring(0, file.getName().length() - ".java".length());
        String fullClassName = packageName.isEmpty() ? className : packageName + "." + className;

        Matcher methodMatcher = Pattern.compile(
                        "\\b(?:public\\s+static|static\\s+public)\\s+"
                                + "(?:(?:final|synchronized)\\s+)*"
                                + "([\\w.]+(?:\\s*<[^;{}()]*>)?(?:\\[\\])*)\\s+"
                                + "(\\w+)\\s*\\(([^)]*)\\)\\s*"
                                + "(?:throws\\s+[\\w.,\\s]+)?[{;]")
                .matcher(clean);

        while (methodMatcher.find()) {
            String returnType = normalizeType(methodMatcher.group(1));
            String methodName = methodMatcher.group(2);
            String paramsText = methodMatcher.group(3).trim();

            String blockType = blockTypeForReturn(returnType);
            if (blockType == null) continue;

            ArrayList<String> specParts = new ArrayList<>();
            ArrayList<String> codeArgs = new ArrayList<>();
            ArrayList<String> signatureParts = new ArrayList<>();
            boolean supported = true;

            if (!paramsText.isEmpty()) {
                ArrayList<String> params = splitParams(paramsText);
                for (int i = 0; i < params.size(); i++) {
                    String param = params.get(i).trim()
                            .replaceAll("@\\w+(?:\\([^)]*\\))?\\s*", "")
                            .replaceFirst("^final\\s+", "");
                    int split = param.lastIndexOf(' ');
                    if (split <= 0) {
                        supported = false;
                        break;
                    }
                    String paramType = normalizeType(param.substring(0, split).trim());
                    String paramName = param.substring(split + 1).trim();
                    String specPlaceholder = specPlaceholderForParam(paramType);
                    if (specPlaceholder == null || !paramName.matches("\\w+")) {
                        supported = false;
                        break;
                    }
                    specParts.add(paramName + " " + specPlaceholder);
                    codeArgs.add(codeArgForParam(paramType, i + 1));
                    signatureParts.add(paramType);
                }
            }
            if (!supported) continue;

            String signature = signatureParts.isEmpty()
                    ? ""
                    : "_" + joinStrings(signatureParts, "_");
            String blockName = "yadev_" + (fullClassName + "_" + methodName + signature)
                    .replaceAll("[^A-Za-z0-9_]", "_");
            if (!addedNames.add(blockName)) continue;

            StringBuilder spec = new StringBuilder(className).append(".").append(methodName);
            for (String part : specParts) {
                spec.append(" ").append(part);
            }

            String code = fullClassName + "." + methodName
                    + "(" + joinStrings(codeArgs, ", ") + ")"
                    + (" ".equals(blockType) ? ";" : "");

            HashMap<String, Object> hashMap = new HashMap<>();
            hashMap.put("name", blockName);
            hashMap.put("type", blockType);
            hashMap.put("typeName", typeNameForReturn(returnType));
            hashMap.put("code", code);
            hashMap.put("color", "#7B1FA2");
            hashMap.put("palette", "-1");
            hashMap.put("spec", spec.toString());
            blocks.add(hashMap);
        }
    }

    private static String normalizeType(String type) {
        return type.replaceAll("\\s+", "")
                .replace("java.lang.", "")
                .replace("java.util.", "");
    }

    private static String blockTypeForReturn(String returnType) {
        switch (returnType) {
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
            case "ArrayList<String>":
            case "ArrayList<Double>":
            case "ArrayList<HashMap<String,Object>>":
                return "l";
            default:
                return null;
        }
    }

    private static String typeNameForReturn(String returnType) {
        switch (returnType) {
            case "ArrayList<String>":
                return "List String";
            case "ArrayList<Double>":
                return "List Number";
            case "ArrayList<HashMap<String,Object>>":
                return "List Map";
            default:
                return "";
        }
    }

    private static String specPlaceholderForParam(String paramType) {
        switch (paramType) {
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
            case "ArrayList<String>":
                return "%m.listStr";
            case "ArrayList<Double>":
                return "%m.listInt";
            case "ArrayList<HashMap<String,Object>>":
                return "%m.listMap";
            default:
                return null;
        }
    }

    private static String codeArgForParam(String paramType, int index) {
        String placeholder = "%" + index + "$s";
        switch (paramType) {
            case "byte":
            case "Byte":
                return "(byte)" + placeholder;
            case "short":
            case "Short":
                return "(short)" + placeholder;
            case "int":
            case "Integer":
                return "(int)" + placeholder;
            case "long":
            case "Long":
                return "(long)" + placeholder;
            case "float":
            case "Float":
                return "(float)" + placeholder;
            case "double":
            case "Double":
            case "Number":
                return "(double)" + placeholder;
            default:
                return placeholder;
        }
    }

    private static ArrayList<String> splitParams(String paramsText) {
        ArrayList<String> params = new ArrayList<>();
        int angleDepth = 0;
        int parenDepth = 0;
        int start = 0;
        for (int i = 0; i < paramsText.length(); i++) {
            char c = paramsText.charAt(i);
            if (c == '<') angleDepth++;
            else if (c == '>') angleDepth--;
            else if (c == '(') parenDepth++;
            else if (c == ')') parenDepth--;
            else if (c == ',' && angleDepth == 0 && parenDepth == 0) {
                params.add(paramsText.substring(start, i));
                start = i + 1;
            }
        }
        params.add(paramsText.substring(start));
        return params;
    }

    private static String stripCommentsAndStrings(String content) {
        return content
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)//.*$", " ")
                .replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "\"\"")
                .replaceAll("'(?:\\\\.|[^'\\\\])*'", "''");
    }

    private static String joinStrings(ArrayList<String> parts, String separator) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) result.append(separator);
            result.append(parts.get(i));
        }
        return result.toString();
    }
}
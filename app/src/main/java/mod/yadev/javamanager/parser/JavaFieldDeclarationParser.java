package mod.yadev.javamanager.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Java field declarations stored by Sketchware's custom-field system.
 *
 * This parser intentionally handles field declarations rather than arbitrary
 * Java statements. It supports modifiers, annotations, qualified/generic types,
 * array declarators, initializers and comma-separated fields.
 */
public final class JavaFieldDeclarationParser {

    private static final Pattern MODIFIER = Pattern.compile(
            "^(?:(?:public|protected|private|static|final|transient|volatile)\\s+)+");
    private static final Pattern SIMPLE_DECLARATOR = Pattern.compile(
            "^([A-Za-z_$][\\w$]*)(\\s*(?:\\[\\s*\\])*)$");

    private JavaFieldDeclarationParser() {}

    public static final class FieldInfo {
        public final String type;
        public final String name;

        private FieldInfo(String type, String name) {
            this.type = type;
            this.name = name;
        }
    }

    /**
     * Parses one declaration, returning an empty list for unsupported syntax.
     * A declaration such as "private User first, second;" produces two entries.
     */
    public static List<FieldInfo> parse(String declaration) {
        if (declaration == null || declaration.trim().isEmpty()) {
            return Collections.emptyList();
        }

        String source = JavaSourceParser.maskCommentsAndLiterals(declaration);
        source = JavaSourceParser.maskAnnotations(source).trim();
        if (source.endsWith(";")) {
            source = source.substring(0, source.length() - 1).trim();
        }
        if (source.isEmpty()) return Collections.emptyList();

        ArrayList<String> declarators = splitDeclarators(source);
        if (declarators.isEmpty()) return Collections.emptyList();

        ArrayList<FieldInfo> result = new ArrayList<>();
        String declaredType = null;

        for (int i = 0; i < declarators.size(); i++) {
            String item = stripInitializer(declarators.get(i)).trim();
            if (item.isEmpty()) continue;

            if (i == 0) {
                item = stripModifiers(item);
                JavaParameterParser.ParameterInfo parsed =
                        JavaParameterParser.parse(item);
                if (parsed == null) return Collections.emptyList();
                declaredType = parsed.type;
                result.add(new FieldInfo(declaredType, parsed.name));
            } else {
                Matcher matcher = SIMPLE_DECLARATOR.matcher(item);
                if (!matcher.matches() || declaredType == null) {
                    return Collections.emptyList();
                }
                String type = declaredType
                        + matcher.group(2).replaceAll("\\s+", "");
                result.add(new FieldInfo(type, matcher.group(1)));
            }
        }
        return result.isEmpty()
                ? Collections.<FieldInfo>emptyList()
                : Collections.unmodifiableList(result);
    }

    /**
     * Extracts field declarations from the top-level class body of a Java source.
     * This also sees ordinary fields written directly in MainActivity.java.
     */
    public static List<FieldInfo> parseSourceFields(String source) {
        if (source == null || source.trim().isEmpty()) return Collections.emptyList();

        String code = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        ArrayList<FieldInfo> result = new ArrayList<>();
        int depth = 0;
        int classBodyDepth = -1;
        int statementStart = -1;

        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '{') {
                if (depth == 0 && classBodyDepth < 0) {
                    classBodyDepth = 1;
                    statementStart = i + 1;
                } else if (classBodyDepth > 0 && depth == classBodyDepth) {
                    String prefix = statementStart >= 0
                            ? code.substring(statementStart, i) : "";
                    if (prefix.indexOf('=') < 0) statementStart = i + 1;
                }
                depth++;
            } else if (c == '}') {
                if (classBodyDepth > 0 && depth == classBodyDepth + 1) {
                    String prefix = statementStart >= 0
                            ? code.substring(statementStart, i) : "";
                    if (prefix.indexOf('=') < 0) statementStart = i + 1;
                }
                depth--;
                if (depth <= 0 && classBodyDepth > 0) break;
            } else if (c == ';' && classBodyDepth > 0 && depth == classBodyDepth) {
                if (statementStart >= 0 && statementStart < i) {
                    result.addAll(parse(code.substring(statementStart, i + 1)));
                }
                statementStart = i + 1;
            }
        }
        return Collections.unmodifiableList(result);
    }

    private static String stripModifiers(String value) {
        String result = value;
        while (true) {
            Matcher matcher = MODIFIER.matcher(result);
            if (!matcher.find()) return result;
            result = result.substring(matcher.end()).trim();
        }
    }

    private static String stripInitializer(String value) {
        int angle = 0, paren = 0, bracket = 0, brace = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '<') angle++;
            else if (c == '>' && angle > 0) angle--;
            else if (c == '(') paren++;
            else if (c == ')' && paren > 0) paren--;
            else if (c == '[') bracket++;
            else if (c == ']' && bracket > 0) bracket--;
            else if (c == '{') brace++;
            else if (c == '}' && brace > 0) brace--;
            else if (c == '=' && angle == 0 && paren == 0
                    && bracket == 0 && brace == 0) {
                return value.substring(0, i);
            }
        }
        return value;
    }

    private static ArrayList<String> splitDeclarators(String value) {
        ArrayList<String> result = new ArrayList<>();
        int angle = 0, paren = 0, bracket = 0, brace = 0;
        int start = 0;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '<') angle++;
            else if (c == '>' && angle > 0) angle--;
            else if (c == '(') paren++;
            else if (c == ')' && paren > 0) paren--;
            else if (c == '[') bracket++;
            else if (c == ']' && bracket > 0) bracket--;
            else if (c == '{') brace++;
            else if (c == '}' && brace > 0) brace--;
            else if (c == ',' && angle == 0 && paren == 0
                    && bracket == 0 && brace == 0) {
                result.add(value.substring(start, i).trim());
                start = i + 1;
            }
        }
        result.add(value.substring(start).trim());
        return result;
    }
}

package mod.yadev.javamanager.parser;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits and parses Java method parameter declarations. */
public final class JavaParameterParser {

    private static final Pattern PARAMETER =
            Pattern.compile("(.+?)\\s+([A-Za-z_$][\\w$]*)(\\s*(?:\\[\\s*\\])*)$");

    private JavaParameterParser() {}

    public static final class ParameterInfo {
        public final String type;
        public final String name;

        private ParameterInfo(String type, String name) {
            this.type = type;
            this.name = name;
        }
    }

    /**
     * Parses ordinary, annotated, final, array, and varargs parameters.
     * Annotation arguments are balanced, so nested calls and array values
     * do not leave fragments in the resolved Java type.
     */
    public static ParameterInfo parse(String raw) {
        if (raw == null) return null;

        String value = stripAnnotations(raw).trim();
        value = value.replaceFirst("^final\\s+", "").trim();
        value = value.replaceFirst("^volatile\\s+", "").trim();

        // Java varargs are represented as array types by the block type system.
        value = value.replace("...", "[]").trim();

        Matcher matcher = PARAMETER.matcher(value);
        if (!matcher.matches()) return null;

        String type = normalizeParameterType(matcher.group(1) + matcher.group(3));
        String name = matcher.group(2);
        if (type.isEmpty() || name.isEmpty()) return null;

        return new ParameterInfo(type, name);
    }

    /** Splits a parameter list without splitting nested generic/annotation values. */
    public static ArrayList<String> split(String text) {
        ArrayList<String> result = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return result;

        int angle = 0;
        int paren = 0;
        int bracket = 0;
        int brace = 0;
        int start = 0;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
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
                result.add(text.substring(start, i).trim());
                start = i + 1;
            }
        }

        result.add(text.substring(start).trim());
        return result;
    }

    private static String stripAnnotations(String value) {
        StringBuilder result = new StringBuilder();
        int cursor = 0;

        while (cursor < value.length()) {
            char c = value.charAt(cursor);
            if (c != '@') {
                result.append(c);
                cursor++;
                continue;
            }

            int end = annotationEnd(value, cursor);
            if (end < 0) {
                // Leave malformed annotation text intact so parsing fails visibly.
                result.append(c);
                cursor++;
            } else {
                result.append(' ');
                cursor = end;
            }
        }
        return result.toString();
    }

    private static int annotationEnd(String value, int at) {
        int cursor = at + 1;
        int nameStart = cursor;
        while (cursor < value.length()) {
            char c = value.charAt(cursor);
            if (Character.isJavaIdentifierPart(c) || c == '.') cursor++;
            else break;
        }
        if (cursor == nameStart) return -1;

        while (cursor < value.length() && Character.isWhitespace(value.charAt(cursor))) {
            cursor++;
        }

        if (cursor < value.length() && value.charAt(cursor) == '(') {
            int depth = 0;
            for (int i = cursor; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c == '(') depth++;
                else if (c == ')' && --depth == 0) return i + 1;
            }
            return -1;
        }
        return cursor;
    }

    private static String normalizeParameterType(String value) {
        String type = value == null ? "" : value.trim();
        type = type.replaceAll("\\s*\\[\\s*\\]", "[]");
        type = type.replaceAll("\\s+", " ");
        // Preserve package qualification until JavaTypeResolver has inspected imports.
        return type.replace("...", "[]");
    }
}

package mod.yadev.javamanager.parser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared lexical and source utilities for Java Manager parsing. */
public final class JavaSourceParser {
    private static final Pattern PACKAGE =
            Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");

    private JavaSourceParser() {}

    public static String getPackageName(String source) {
        Matcher matcher = PACKAGE.matcher(source == null ? "" : source);
        return matcher.find() ? matcher.group(1) : "";
    }

    public static String normalizeType(String type) {
        if (type == null) return "";
        return type.replaceAll("\\s+", "")
                .replace("java.lang.", "")
                .replace("java.util.", "")
                .replace("android.content.", "")
                .replace("android.app.", "")
                .replace("android.view.", "")
                .replace("android.widget.", "");
    }

    /**
     * Masks annotation names and argument expressions while preserving offsets.
     * Intended for declaration matching where annotations are metadata, not
     * part of the class or method signature.
     */
    public static String maskAnnotations(String source) {
        if (source == null || source.isEmpty()) return source == null ? "" : source;
        StringBuilder out = new StringBuilder(source);
        for (int i = 0; i < source.length(); i++) {
            if (source.charAt(i) != '@') continue;
            int end = i + 1;
            if (end >= source.length()
                    || !Character.isJavaIdentifierStart(source.charAt(end))) continue;

            end++;
            while (end < source.length()) {
                char c = source.charAt(end);
                if (Character.isJavaIdentifierPart(c) || c == '.') end++;
                else break;
            }
            while (end < source.length() && Character.isWhitespace(source.charAt(end))) end++;

            if (end < source.length() && source.charAt(end) == '(') {
                int depth = 0;
                for (int j = end; j < source.length(); j++) {
                    char c = source.charAt(j);
                    if (c == '(') depth++;
                    else if (c == ')' && --depth == 0) {
                        end = j + 1;
                        break;
                    }
                }
            }

            for (int j = i; j < end; j++) {
                char c = source.charAt(j);
                if (c != '\\n' && c != '\\r') out.setCharAt(j, ' ');
            }
            i = end - 1;
        }
        return out.toString();
    }

    /** Masks comments and literals while preserving offsets and line breaks. */
    public static String maskCommentsAndLiterals(String source) {
        if (source == null || source.isEmpty()) return source == null ? "" : source;

        StringBuilder out = new StringBuilder(source);
        final int NORMAL = 0, LINE = 1, BLOCK = 2, STRING = 3, CHAR = 4, TEXT_BLOCK = 5;
        int state = NORMAL;
        boolean escaped = false;

        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            char n = i + 1 < source.length() ? source.charAt(i + 1) : '\0';
            char n2 = i + 2 < source.length() ? source.charAt(i + 2) : '\0';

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
                if (c == '\n' || c == '\r') state = NORMAL;
                else out.setCharAt(i, ' ');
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
                if (c != '\n' && c != '\r') out.setCharAt(i, ' ');
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if ((state == STRING && c == '"') || (state == CHAR && c == '\'')) {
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
}

package mod.yadev.javamanager.parser;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts public Java method declarations from comment- and literal-masked source.
 *
 * Unlike the previous declaration regex, this parser balances parentheses and
 * generic brackets. It supports method type parameters, annotations between
 * modifiers, qualified/generic return types, arrays, and throws clauses.
 */
public final class JavaMethodParser {

    private static final Pattern IDENTIFIER =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    private static final String[] MODIFIERS = {
            "static", "final", "synchronized", "native",
            "strictfp", "abstract", "default"
    };

    private JavaMethodParser() {}

    public static final class MethodInfo {
        public final String modifiers;
        public final String returnType;
        public final String methodName;
        public final String parametersText;

        private MethodInfo(String modifiers, String returnType,
                String methodName, String parametersText) {
            this.modifiers = modifiers;
            this.returnType = returnType;
            this.methodName = methodName;
            this.parametersText = parametersText;
        }

        public boolean isStatic() {
            return hasModifier(modifiers, "static");
        }

        public boolean isAbstract() {
            return hasModifier(modifiers, "abstract");
        }
    }

    /**
     * Compatibility parser for callers without class-body offsets.
     * JavaManagerBlocks uses the scoped overload below.
     */
    public static ArrayList<MethodInfo> parse(String source) {
        ArrayList<MethodInfo> result = new ArrayList<>();
        if (source == null || source.isEmpty()) return result;

        String code = JavaSourceParser.maskCommentsAndLiterals(source);
        int cursor = 0;
        while (cursor < code.length()) {
            int publicIndex = findPublicKeyword(code, cursor);
            if (publicIndex < 0) break;
            MethodInfo method = parseDeclarationAt(code, publicIndex);
            cursor = publicIndex + "public".length();
            if (method != null) result.add(method);
        }
        return result;
    }

    /**
     * Parses direct members of the supplied class body only. Nested classes,
     * anonymous classes, and method bodies are skipped as balanced blocks so
     * their methods are never incorrectly attributed to the enclosing class.
     */
    public static ArrayList<MethodInfo> parse(
            String source, int bodyStart, int bodyEnd) {
        ArrayList<MethodInfo> result = new ArrayList<>();
        if (source == null || source.isEmpty()) return result;

        String code = JavaSourceParser.maskCommentsAndLiterals(source);
        int start = Math.max(0, Math.min(bodyStart, code.length()));
        int limit = Math.max(start, Math.min(bodyEnd, code.length()));
        int cursor = start;

        while (cursor < limit) {
            cursor = skipWhitespace(code, cursor);
            if (cursor >= limit) break;

            int terminator = findMemberTerminator(code, cursor, limit);
            if (terminator < 0) break;

            int publicIndex = findPublicKeyword(code, cursor);
            if (publicIndex >= 0 && publicIndex < terminator) {
                MethodInfo method = parseDeclarationAt(code, publicIndex);
                if (method != null) result.add(method);
            }

            char end = code.charAt(terminator);
            if (end == '{') {
                int close = findMatching(code, terminator, '{', '}');
                if (close < 0 || close >= limit) break;
                cursor = close + 1;
            } else {
                cursor = terminator + 1;
            }
        }
        return result;
    }

    private static int findMemberTerminator(String source, int from, int limit) {
        int paren = 0;
        int angle = 0;
        int bracket = 0;
        boolean initializer = false;
        for (int i = from; i < limit; i++) {
            char c = source.charAt(i);
            if (c == '(') paren++;
            else if (c == ')' && paren > 0) paren--;
            else if (c == '=' && paren == 0) initializer = true;
            else if (c == '<' && paren == 0 && !initializer) angle++;
            else if (c == '>' && paren == 0 && !initializer && angle > 0) angle--;
            else if (c == '[') bracket++;
            else if (c == ']' && bracket > 0) bracket--;
            else if ((c == '{' || c == ';') && paren == 0
                    && angle == 0 && bracket == 0) return i;
        }
        return -1;
    }

    private static MethodInfo parseDeclarationAt(String source, int publicIndex) {
        // Annotation text is metadata; masking it keeps offsets stable while
        // preventing annotation argument parentheses from looking like method
        // parameter lists or return-type tokens.
        source = JavaSourceParser.maskAnnotations(source);
        int cursor = publicIndex + "public".length();
        StringBuilder modifiers = new StringBuilder("public");

        cursor = skipWhitespace(source, cursor);
        while (cursor < source.length()) {
            if (source.charAt(cursor) == '@') {
                cursor = skipAnnotation(source, cursor);
                if (cursor < 0) return null;
                cursor = skipWhitespace(source, cursor);
                continue;
            }

            String token = readIdentifier(source, cursor);
            if (token != null && isModifier(token)) {
                modifiers.append(' ').append(token);
                cursor = skipWhitespace(source, cursor + token.length());
                continue;
            }
            break;
        }

        // Generic method declaration: public <T extends Base> T method(...)
        if (cursor < source.length() && source.charAt(cursor) == '<') {
            int genericEnd = findMatching(source, cursor, '<', '>');
            if (genericEnd < 0) return null;
            cursor = skipWhitespace(source, genericEnd + 1);
        }

        int openParen = findDeclarationOpenParen(source, cursor);
        if (openParen < 0) return null;

        String header = source.substring(cursor, openParen).trim();
        if (header.isEmpty() || header.indexOf('=') >= 0) return null;

        Matcher nameMatcher = Pattern.compile("([A-Za-z_$][A-Za-z0-9_$]*)\\s*$")
                .matcher(header);
        if (!nameMatcher.find()) return null;

        String methodName = nameMatcher.group(1);
        String returnType = header.substring(0, nameMatcher.start()).trim();
        if (returnType.isEmpty() || containsDeclarationKeyword(returnType)) return null;

        int closeParen = findMatching(source, openParen, '(', ')');
        if (closeParen < 0) return null;

        int suffix = skipWhitespace(source, closeParen + 1);
        StringBuilder resolvedReturnType = new StringBuilder(returnType);
        while (suffix < source.length() && source.charAt(suffix) == '[') {
            int arrayClose = skipWhitespace(source, suffix + 1);
            if (arrayClose >= source.length() || source.charAt(arrayClose) != ']') break;
            resolvedReturnType.append("[]");
            suffix = skipWhitespace(source, arrayClose + 1);
        }
        if (startsWithWord(source, suffix, "throws")) {
            suffix = skipThrowsClause(source, suffix + "throws".length());
            if (suffix < 0) return null;
            suffix = skipWhitespace(source, suffix);
        }

        if (suffix >= source.length()
                || (source.charAt(suffix) != '{' && source.charAt(suffix) != ';')) {
            return null;
        }

        String parameters = source.substring(openParen + 1, closeParen).trim();
        return new MethodInfo(modifiers.toString(),
                JavaSourceParser.normalizeType(resolvedReturnType.toString()), methodName, parameters);
    }

    private static int findPublicKeyword(String source, int from) {
        int index = from;
        while ((index = source.indexOf("public", index)) >= 0) {
            int end = index + 6;
            boolean left = index == 0 || !Character.isJavaIdentifierPart(source.charAt(index - 1));
            boolean right = end >= source.length()
                    || !Character.isJavaIdentifierPart(source.charAt(end));
            if (left && right) return index;
            index = end;
        }
        return -1;
    }

    private static int findDeclarationOpenParen(String source, int from) {
        int angle = 0;
        for (int i = from; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '(' && angle == 0) return i;
            if (c == '<') angle++;
            else if (c == '>' && angle > 0) angle--;
            else if ((c == ';' || c == '{' || c == '}') && angle == 0) return -1;
        }
        return -1;
    }

    private static int skipThrowsClause(String source, int from) {
        int angle = 0;
        int cursor = from;
        while (cursor < source.length()) {
            char c = source.charAt(cursor);
            if (c == '<') angle++;
            else if (c == '>' && angle > 0) angle--;
            else if ((c == '{' || c == ';') && angle == 0) return cursor;
            else if (c == ')' || c == '}') return -1;
            cursor++;
        }
        return -1;
    }

    private static int skipAnnotation(String source, int at) {
        int cursor = at + 1;
        if (cursor >= source.length()) return -1;
        String first = readIdentifier(source, cursor);
        if (first == null) return -1;
        cursor += first.length();

        while (cursor < source.length() && source.charAt(cursor) == '.') {
            cursor++;
            String part = readIdentifier(source, cursor);
            if (part == null) return -1;
            cursor += part.length();
        }

        cursor = skipWhitespace(source, cursor);
        if (cursor < source.length() && source.charAt(cursor) == '(') {
            int end = findMatching(source, cursor, '(', ')');
            if (end < 0) return -1;
            cursor = end + 1;
        }
        return cursor;
    }

    private static int findMatching(String source, int start, char open, char close) {
        int depth = 0;
        for (int i = start; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == open) depth++;
            else if (c == close && --depth == 0) return i;
        }
        return -1;
    }

    private static int skipWhitespace(String source, int from) {
        int cursor = from;
        while (cursor < source.length() && Character.isWhitespace(source.charAt(cursor))) {
            cursor++;
        }
        return cursor;
    }

    private static String readIdentifier(String source, int from) {
        Matcher matcher = IDENTIFIER.matcher(source);
        matcher.region(from, source.length());
        return matcher.lookingAt() ? matcher.group() : null;
    }

    private static boolean isModifier(String value) {
        for (String modifier : MODIFIERS) {
            if (modifier.equals(value)) return true;
        }
        return false;
    }

    private static boolean hasModifier(String modifiers, String expected) {
        for (String value : modifiers.split("\\s+")) {
            if (expected.equals(value)) return true;
        }
        return false;
    }

    private static boolean startsWithWord(String source, int from, String word) {
        if (from < 0 || from + word.length() > source.length()
                || !source.regionMatches(from, word, 0, word.length())) return false;
        int end = from + word.length();
        return end >= source.length()
                || !Character.isJavaIdentifierPart(source.charAt(end));
    }

    private static boolean containsDeclarationKeyword(String value) {
        return value.indexOf('=') >= 0 || value.indexOf(';') >= 0
                || value.indexOf('{') >= 0 || value.indexOf('}') >= 0;
    }
}

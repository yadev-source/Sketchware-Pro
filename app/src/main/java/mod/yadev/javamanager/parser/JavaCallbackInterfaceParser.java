package mod.yadev.javamanager.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts callback interface declarations and their abstract method signatures.
 * The parser accepts top-level and nested interfaces and preserves source offsets
 * by masking comments, literals and annotations before matching declarations.
 */
public final class JavaCallbackInterfaceParser {

    private static final Pattern INTERFACE = Pattern.compile(
            "\\b(?:(?:public|protected|private|static|abstract)\\s+)*interface\\s+"
            + "([A-Za-z_$][A-Za-z0-9_$]*)"
            + "(?:\\s*<([^>{}]*)>)?[^;{}]*\\{");

    private static final Pattern METHOD = Pattern.compile(
            "(?m)((?:(?:public|protected|private|static|default|abstract|final)\\s+)*)"
            + "(?:<[^>{}]+>\\s*)?"
            + "([A-Za-z_$][\\w.$]*(?:\\s*<[^;{}()]+>)?(?:\\s*\\[\\])*)"
            + "\\s+([A-Za-z_$][\\w$]*)\\s*\\(([^;{}]*)\\)"
            + "(?:\\s+throws\\s+[A-Za-z_$][\\w.$]*(?:\\s*,\\s*[A-Za-z_$][\\w.$]*)*)?\\s*;");

    private JavaCallbackInterfaceParser() {}

    public static final class CallbackMethod {
        public final String returnType;
        public final String methodName;
        public final String parametersText;

        private CallbackMethod(String returnType, String methodName, String parametersText) {
            this.returnType = returnType;
            this.methodName = methodName;
            this.parametersText = parametersText;
        }
    }

    public static final class CallbackInterface {
        public final String name;
        public final String typeParameters;
        public final String qualifiedName;
        public final List<CallbackMethod> methods;
        public final int bodyStart;
        public final int bodyEnd;

        private CallbackInterface(String name, String typeParameters, String qualifiedName,
                List<CallbackMethod> methods, int bodyStart, int bodyEnd) {
            this.name = name;
            this.typeParameters = typeParameters;
            this.qualifiedName = qualifiedName;
            this.methods = Collections.unmodifiableList(new ArrayList<>(methods));
            this.bodyStart = bodyStart;
            this.bodyEnd = bodyEnd;
        }
    }

    public static ArrayList<CallbackInterface> parse(String source) {
        ArrayList<CallbackInterface> result = new ArrayList<>();
        if (source == null || source.trim().isEmpty()) return result;

        String clean = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(source));
        Matcher matcher = INTERFACE.matcher(clean);
        while (matcher.find()) {
            int open = clean.indexOf('{', matcher.start());
            int close = matchingBrace(clean, open);
            if (open < 0 || close < 0) continue;

            String name = matcher.group(1);
            String typeParameters = matcher.group(2) == null ? "" : matcher.group(2).trim();
            String body = clean.substring(open + 1, close);
            ArrayList<CallbackMethod> methods = new ArrayList<>();
            Matcher methodMatcher = METHOD.matcher(body);
            while (methodMatcher.find()) {
                String modifiers = methodMatcher.group(1);
                if (hasModifier(modifiers, "default")
                        || hasModifier(modifiers, "static")
                        || hasModifier(modifiers, "private")) continue;
                methods.add(new CallbackMethod(
                        methodMatcher.group(2).replaceAll("\\s+", ""),
                        methodMatcher.group(3),
                        methodMatcher.group(4).trim()));
            }

            String packageName = JavaSourceParser.getPackageName(source);
            String qualifiedName = packageName.isEmpty()
                    ? name : packageName + "." + name;
            result.add(new CallbackInterface(name, typeParameters, qualifiedName,
                    methods, open + 1, close));
            matcher.region(close + 1, clean.length());
        }
        return result;
    }

    private static boolean hasModifier(String modifiers, String expected) {
        if (modifiers == null || modifiers.trim().isEmpty()) return false;
        for (String modifier : modifiers.trim().split("\\s+")) {
            if (expected.equals(modifier)) return true;
        }
        return false;
    }

    private static int matchingBrace(String source, int open) {
        if (open < 0) return -1;
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return -1;
    }
}

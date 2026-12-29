package mod.yadev.javamanager.parser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts the public top-level class and its constructor capabilities. */
public final class JavaClassParser {

    private JavaClassParser() {}

    public static final class ClassInfo {
        public final String packageName;
        public final String className;
        public final String fullClassName;
        public final boolean canCreateDefaultInstance;
        public final boolean canCreateContextInstance;
        /** Offset immediately after the class opening brace. */
        public final int bodyStart;
        /** Offset of the matching class closing brace. */
        public final int bodyEnd;

        private ClassInfo(String packageName, String className, String fullClassName,
                boolean canCreateDefaultInstance, boolean canCreateContextInstance,
                int bodyStart, int bodyEnd) {
            this.packageName = packageName;
            this.className = className;
            this.fullClassName = fullClassName;
            this.canCreateDefaultInstance = canCreateDefaultInstance;
            this.canCreateContextInstance = canCreateContextInstance;
            this.bodyStart = bodyStart;
            this.bodyEnd = bodyEnd;
        }
    }

    public static ClassInfo parse(String source, String fileName) {
        if (source == null || source.trim().isEmpty()
                || fileName == null || !fileName.endsWith(".java")) return null;

        String code = JavaSourceParser.maskCommentsAndLiterals(source);
        String declarationCode = JavaSourceParser.maskAnnotations(code);
        String className = fileName.substring(0, fileName.length() - 5);
        Pattern declaration = Pattern.compile(
                "\\bpublic\\s+(?:(?:final|abstract|sealed|non-sealed)\\s+)*class\\s+"
                + Pattern.quote(className) + "\\b");

        Matcher matcher = declaration.matcher(declarationCode);
        int declarationStart = -1;
        int declarationEnd = -1;
        while (matcher.find()) {
            if (braceDepthAt(declarationCode, matcher.start()) == 0) {
                declarationStart = matcher.start();
                declarationEnd = matcher.end();
                break;
            }
        }
        if (declarationStart < 0 || isAndroidComponent(code)) return null;

        int openBrace = declarationCode.indexOf('{', declarationEnd);
        if (openBrace < 0) return null;
        int closeBrace = findMatchingBrace(declarationCode, openBrace);
        if (closeBrace < 0) return null;

        String packageName = JavaSourceParser.getPackageName(source);
        String fullName = packageName.isEmpty()
                ? className : packageName + "." + className;

        return new ClassInfo(packageName, className, fullName,
                hasAccessibleNoArgConstructor(declarationCode, className),
                hasAccessibleContextConstructor(declarationCode, className),
                openBrace + 1, closeBrace);
    }

    public static boolean isAndroidComponent(String source) {
        return Pattern.compile("\\bextends\\s+(?:[\\w.]+\\.)?"
                + "(?:AppCompatActivity|Activity|Fragment|Service|BroadcastReceiver|ContentProvider)\\b")
                .matcher(source == null ? "" : source).find();
    }

    private static boolean hasAccessibleNoArgConstructor(String source, String className) {
        Matcher matcher = Pattern.compile(
                "(?m)\\b(public|protected|private)?\\s*(?:<[^>{}]*>\\s*)?"
                + Pattern.quote(className)
                + "\\s*(?:<[^>{}]*>\\s*)?\\(([^)]*)\\)"
                + "\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{")
                .matcher(source);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            String visibility = matcher.group(1);
            if (matcher.group(2).trim().isEmpty()
                    && (visibility == null || "public".equals(visibility))) return true;
        }
        return !found
                && !Pattern.compile("\\babstract\\s+class\\s+"
                        + Pattern.quote(className) + "\\b").matcher(source).find();
    }

    private static boolean hasAccessibleContextConstructor(String source, String className) {
        Matcher matcher = Pattern.compile(
                "(?m)\\b(public|protected)?\\s*(?:<[^>{}]*>\\s*)?" + Pattern.quote(className)
                + "\\s*(?:<[^>{}]*>\\s*)?\\(\\s*(?:final\\s+)?"
                + "(?:[\\w.$]+\\.)?Context\\s+[\\w$]+\\s*\\)"
                + "\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{")
                .matcher(source);
        return matcher.find();
    }

    private static int braceDepthAt(String source, int position) {
        int depth = 0;
        for (int i = 0; i < position; i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && depth > 0) depth--;
        }
        return depth;
    }

    private static int findMatchingBrace(String source, int openBrace) {
        int depth = 0;
        for (int i = openBrace; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return -1;
    }
}

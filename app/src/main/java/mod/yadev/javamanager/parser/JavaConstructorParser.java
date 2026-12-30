package mod.yadev.javamanager.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses accessible constructors declared directly in a project Java class. */
public final class JavaConstructorParser {
    private JavaConstructorParser() {}

    public static final class ConstructorInfo {
        public final String modifiers;
        public final String parametersText;

        public ConstructorInfo(String modifiers, String parametersText) {
            this.modifiers = modifiers == null ? "" : modifiers.trim();
            this.parametersText = parametersText == null ? "" : parametersText.trim();
        }
    }

    public static List<ConstructorInfo> parse(
            String source, int bodyStart, int bodyEnd, String className) {
        if (source == null || className == null || className.trim().isEmpty()
                || bodyStart < 0 || bodyEnd > source.length() || bodyStart >= bodyEnd) {
            return Collections.emptyList();
        }
        String body = source.substring(bodyStart, bodyEnd);
        String code = JavaSourceParser.maskAnnotations(
                JavaSourceParser.maskCommentsAndLiterals(body));
        Pattern pattern = Pattern.compile(
                "(?m)(^|[;{}]\\s*)(public|protected)\\s+"
                + Pattern.quote(className)
                + "\\s*\\(([^)]*)\\)\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{");
        Matcher matcher = pattern.matcher(code);
        ArrayList<ConstructorInfo> result = new ArrayList<>();
        while (matcher.find()) {
            result.add(new ConstructorInfo(matcher.group(2), matcher.group(3)));
        }
        return Collections.unmodifiableList(result);
    }
}

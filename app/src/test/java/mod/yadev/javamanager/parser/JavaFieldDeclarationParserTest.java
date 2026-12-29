package mod.yadev.javamanager.parser;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public class JavaFieldDeclarationParserTest {

    @Test
    public void parsesQualifiedTypeAndModifiers() {
        List<JavaFieldDeclarationParser.FieldInfo> fields =
                JavaFieldDeclarationParser.parse(
                        "private final com.example.User user = new com.example.User();");

        assertEquals(1, fields.size());
        assertEquals("com.example.User", fields.get(0).type);
        assertEquals("user", fields.get(0).name);
    }

    @Test
    public void parsesMultipleDeclarators() {
        List<JavaFieldDeclarationParser.FieldInfo> fields =
                JavaFieldDeclarationParser.parse(
                        "public com.example.User first, second;");

        assertEquals(2, fields.size());
        assertEquals("first", fields.get(0).name);
        assertEquals("second", fields.get(1).name);
        assertEquals("com.example.User", fields.get(1).type);
    }

    @Test
    public void parsesGenericAndArrayFieldTypes() {
        List<JavaFieldDeclarationParser.FieldInfo> generic =
                JavaFieldDeclarationParser.parse(
                        "private java.util.List<com.example.User> users;");
        List<JavaFieldDeclarationParser.FieldInfo> array =
                JavaFieldDeclarationParser.parse(
                        "private com.example.User[] users;");

        assertEquals("java.util.List<com.example.User>", generic.get(0).type);
        assertEquals("com.example.User[]", array.get(0).type);
    }

    @Test
    public void parsesAnnotatedField() {
        List<JavaFieldDeclarationParser.FieldInfo> fields =
                JavaFieldDeclarationParser.parse(
                        "@androidx.annotation.Nullable private com.example.User user;");

        assertEquals(1, fields.size());
        assertEquals("com.example.User", fields.get(0).type);
        assertEquals("user", fields.get(0).name);
    }
}

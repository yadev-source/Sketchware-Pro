package mod.yadev.javamanager.parser;

import org.junit.Test;

import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class JavaCallbackInterfaceParserTest {

    @Test
    public void parsesTopLevelInterfaceWithMultipleMethods() {
        String source =
                "package sample;\n"
                + "public interface DownloadListener {\n"
                + "  void onStart();\n"
                + "  void onProgress(int percent);\n"
                + "  void onComplete(String path);\n"
                + "  static void utility();\n"
                + "}\n";

        ArrayList<JavaCallbackInterfaceParser.CallbackInterface> parsed =
                JavaCallbackInterfaceParser.parse(source);

        assertEquals(1, parsed.size());
        assertEquals("DownloadListener", parsed.get(0).name);
        assertEquals(3, parsed.get(0).methods.size());
        assertEquals("onProgress", parsed.get(0).methods.get(1).methodName);
        assertEquals("int percent", parsed.get(0).methods.get(1).parametersText);
    }

    @Test
    public void parsesNestedGenericCallbackInterface() {
        String source =
                "public class Task {\n"
                + "  public interface Callback<T> {\n"
                + "    void onResult(T value);\n"
                + "    void onError(String message);\n"
                + "  }\n"
                + "  public void run(Callback<String> callback) {}\n"
                + "}";

        ArrayList<JavaCallbackInterfaceParser.CallbackInterface> parsed =
                JavaCallbackInterfaceParser.parse(source);

        assertEquals(1, parsed.size());
        assertEquals("Callback", parsed.get(0).name);
        assertEquals("T", parsed.get(0).typeParameters);
        assertEquals(2, parsed.get(0).methods.size());
        assertEquals("onResult", parsed.get(0).methods.get(0).methodName);
        assertEquals("T value", parsed.get(0).methods.get(0).parametersText);
    }

    @Test
    public void ignoresInterfaceTextInsideCommentsAndStringLiterals() {
        String source =
                "public class Example {\n"
                + "  // public interface Fake { void ignored(); }\n"
                + "  String text = \"interface AlsoFake { void ignored(); }\";\n"
                + "  public interface Real { void onEvent(); }\n"
                + "}";

        ArrayList<JavaCallbackInterfaceParser.CallbackInterface> parsed =
                JavaCallbackInterfaceParser.parse(source);

        assertEquals(1, parsed.size());
        assertEquals("Real", parsed.get(0).name);
        assertTrue(parsed.get(0).methods.size() == 1);
    }
}
